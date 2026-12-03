package template

import (
	"archive/zip"
	"bytes"
	"encoding/base64"
	"fmt"
	"io/fs"
	"log/slog"
	"mao/assets"
	"mao/cmd/rules"
	"mao/lib"
	"path"
	"path/filepath"
	"strings"
	"text/template"
)

type DefaultTemplate struct {
	data map[string]any
	rule rules.RuleData
}

func NewTemplate(data map[string]any, rule rules.RuleData) Template {
	return DefaultTemplate{
		data: data,
		rule: rule,
	}
}

// NewTempate 保留旧调用名，避免迁移期间破坏已有调用方。
func NewTempate(data map[string]any, rule rules.RuleData) Template {
	return NewTemplate(data, rule)
}

func stringValue(value any) string {
	switch typed := value.(type) {
	case nil:
		return ""
	case string:
		return typed
	case fmt.Stringer:
		return typed.String()
	default:
		return fmt.Sprint(typed)
	}
}

func stringSlice(value any) []string {
	switch typed := value.(type) {
	case []string:
		return typed
	case []any:
		values := make([]string, 0, len(typed))
		for _, item := range typed {
			values = append(values, stringValue(item))
		}
		return values
	case nil:
		return nil
	default:
		return []string{stringValue(typed)}
	}
}

func javaVersion(value any) string {
	switch stringValue(value) {
	case "21", "JDK 21", "VERSION_21":
		return "VERSION_21"
	case "17", "JDK 17", "VERSION_17":
		return "VERSION_17"
	default:
		return "VERSION_1_8"
	}
}

func javaVersionNumber(value any) string {
	switch javaVersion(value) {
	case "VERSION_21":
		return "21"
	case "VERSION_17":
		return "17"
	default:
		return "8"
	}
}

func gradleDependencies(jdkVersion, selected any) string {
	return lib.GradleDependencyBlock(javaVersion(jdkVersion), stringSlice(selected))
}

func samlMetadata(pemCA, entityID, endpoint, logoutEndpoint any) (string, error) {
	pem, err := fileBytes(pemCA)
	if err != nil {
		return "", fmt.Errorf("读取 pem 证书失败: %w", err)
	}
	return lib.GenerateSAMLMetadata(
		string(pem),
		stringValue(entityID),
		stringValue(endpoint),
		stringValue(logoutEndpoint),
	)
}

func lastPathSegment(value any) string {
	return lib.LastPathSegment(stringValue(value))
}

func trimTrailingSlash(value any) string {
	return strings.TrimRight(stringValue(value), "/")
}

func coalesce(values ...any) string {
	for _, value := range values {
		if result := strings.TrimSpace(stringValue(value)); result != "" {
			return result
		}
	}
	return ""
}

func templateFuncMap() template.FuncMap {
	return template.FuncMap{
		"coalesce":           coalesce,
		"gradleDependencies": gradleDependencies,
		"javaVersion":        javaVersion,
		"javaVersionNumber":  javaVersionNumber,
		"lastPathSegment":    lastPathSegment,
		"samlMetadata":       samlMetadata,
		"trimTrailingSlash":  trimTrailingSlash,
	}
}

func renderTemplateString(name, source string, data map[string]any) (string, error) {
	parsed, err := template.New(name).
		Funcs(templateFuncMap()).
		Option("missingkey=error").
		Parse(source)
	if err != nil {
		return "", err
	}
	var result strings.Builder
	if err := parsed.Execute(&result, data); err != nil {
		return "", err
	}
	return result.String(), nil
}

func (t DefaultTemplate) prepareData() (map[string]any, error) {
	data := make(map[string]any, len(t.data)+8)
	for key, value := range t.data {
		data[key] = value
	}

	for _, derived := range t.rule.Derived {
		if derived.Key == "" || derived.Template == "" {
			return nil, fmt.Errorf("派生字段的 key 和 template 不能为空")
		}
		value, err := renderTemplateString("derived:"+derived.Key, derived.Template, data)
		if err != nil {
			return nil, fmt.Errorf("计算派生字段 %s 失败: %w", derived.Key, err)
		}
		data[derived.Key] = value
	}

	return data, nil
}

func pathMatches(filePath, rulePath string) bool {
	filePath = strings.TrimPrefix(filepath.ToSlash(filePath), "/")
	rulePath = strings.TrimPrefix(filepath.ToSlash(rulePath), "/")
	if rulePath == "" {
		return false
	}
	if filePath == rulePath {
		return true
	}
	matched, err := path.Match(rulePath, filePath)
	return err == nil && matched
}

func (t DefaultTemplate) renderText(fileData []byte, filePath string, data map[string]any) ([]byte, bool, error) {
	matched := false
	for _, variable := range t.rule.Variable {
		if (variable.Type != "" && variable.Type != rules.TypeText) || !pathMatches(filePath, variable.FilePath) {
			continue
		}
		parsed, err := template.New(variable.FilePath).
			Funcs(templateFuncMap()).
			Option("missingkey=error").
			Parse(string(fileData))
		if err != nil {
			return nil, true, fmt.Errorf("解析模板 %s 失败: %w", filePath, err)
		}
		var result strings.Builder
		if err := parsed.Execute(&result, data); err != nil {
			return nil, true, fmt.Errorf("渲染模板 %s 失败: %w", filePath, err)
		}
		fileData = []byte(result.String())
		matched = true
	}
	return fileData, matched, nil
}

func fileBytes(value any) ([]byte, error) {
	valueString := stringValue(value)
	if index := strings.Index(valueString, ","); strings.HasPrefix(valueString, "data:") && index >= 0 {
		valueString = valueString[index+1:]
	}
	decoded, err := base64.StdEncoding.DecodeString(strings.TrimSpace(valueString))
	if err != nil {
		return nil, err
	}
	return decoded, nil
}

func generatedFileRule(rule rules.RuleData, filePath string) *rules.VariableRule {
	for index := range rule.Variable {
		variable := &rule.Variable[index]
		if variable.Type == rules.TypeGenerated && pathMatches(filePath, variable.FilePath) {
			return variable
		}
	}
	return nil
}

func inputFileRule(rule rules.RuleData, filePath string) *rules.VariableRule {
	for index := range rule.Variable {
		variable := &rule.Variable[index]
		if variable.Type == rules.TypeFile && pathMatches(filePath, variable.FilePath) {
			return variable
		}
	}
	return nil
}

func conditionMatches(rule rules.PathRule, data map[string]any) bool {
	if rule.WhenKey == "" {
		return true
	}
	value := stringValue(data[rule.WhenKey])
	for _, allowed := range rule.WhenValues {
		if value == allowed {
			return true
		}
	}
	return false
}

func (t DefaultTemplate) applyPathRule(relPath string, data map[string]any) (string, bool, error) {
	for _, pathRule := range t.rule.Path {
		if pathRule.Source == "" || !strings.Contains(relPath, pathRule.Source) {
			continue
		}
		if !conditionMatches(pathRule, data) {
			return "", false, nil
		}
		// 只带 whenKey/whenValues 的规则用于过滤路径，命中条件后保留原路径。
		if pathRule.Target == "" && pathRule.ValueKey == "" {
			continue
		}
		replacement := pathRule.Target
		if pathRule.ValueKey != "" {
			replacement = stringValue(data[pathRule.ValueKey])
			if replacement == "" {
				return "", false, fmt.Errorf("路径变量 %s 不能为空", pathRule.ValueKey)
			}
		}
		relPath = strings.ReplaceAll(relPath, pathRule.Source, replacement)
	}
	return relPath, true, nil
}

func cleanZipPath(relPath string) (string, error) {
	relPath = strings.ReplaceAll(relPath, "\\", "/")
	relPath = path.Clean(relPath)
	if relPath == "." {
		return "", nil
	}
	if strings.HasPrefix(relPath, "../") || relPath == ".." || strings.HasPrefix(relPath, "/") {
		return "", fmt.Errorf("非法 ZIP 路径: %s", relPath)
	}
	return relPath, nil
}

func writeZipBytes(zw *zip.Writer, header *zip.FileHeader, data []byte) error {
	writer, err := zw.CreateHeader(header)
	if err != nil {
		return err
	}
	_, err = writer.Write(data)
	return err
}

func (t DefaultTemplate) GenZip() ([]byte, error) {
	data, err := t.prepareData()
	if err != nil {
		return nil, err
	}

	var buffer bytes.Buffer
	zw := zip.NewWriter(&buffer)
	templateRoot := fmt.Sprintf("template/%s", t.rule.FileName)
	writtenInputFiles := make(map[string]bool)

	err = fs.WalkDir(assets.StaticFs, templateRoot, func(filePath string, entry fs.DirEntry, walkErr error) error {
		if walkErr != nil {
			return walkErr
		}

		sourceRelPath := strings.TrimPrefix(filePath, templateRoot+"/")
		if sourceRelPath == filePath {
			sourceRelPath = ""
		}
		relPath, include, err := t.applyPathRule(sourceRelPath, data)
		if err != nil {
			return err
		}
		if !include {
			return nil
		}

		if entry.IsDir() {
			relPath, err = cleanZipPath(relPath)
			if err != nil {
				return err
			}
			if relPath != "" {
				_, err = zw.Create(relPath + "/")
			}
			return err
		}

		relPath, err = cleanZipPath(relPath)
		if err != nil {
			return err
		}

		fileData, err := assets.StaticFs.ReadFile(filePath)
		if err != nil {
			return err
		}

		if variable := generatedFileRule(t.rule, sourceRelPath); variable != nil {
			fileData = []byte(stringValue(data[variable.Key]))
		} else if variable := inputFileRule(t.rule, sourceRelPath); variable != nil {
			fileData, err = fileBytes(data[variable.Key])
			if err != nil {
				return fmt.Errorf("读取文件 %s 失败: %w", variable.Key, err)
			}
			writtenInputFiles[variable.FilePath] = true
		} else {
			fileData, _, err = t.renderText(fileData, sourceRelPath, data)
			if err != nil {
				return err
			}
		}

		info, err := entry.Info()
		if err != nil {
			return err
		}
		header, err := zip.FileInfoHeader(info)
		if err != nil {
			return err
		}
		header.Name = relPath
		header.Method = zip.Deflate
		slog.Default().Debug("GenZip", "file", relPath)
		return writeZipBytes(zw, header, fileData)
	})
	if err != nil {
		_ = zw.Close()
		return nil, err
	}

	for _, variable := range t.rule.Variable {
		if variable.Type != rules.TypeFile || writtenInputFiles[variable.FilePath] {
			continue
		}
		relPath, include, err := t.applyPathRule(variable.FilePath, data)
		if err != nil {
			_ = zw.Close()
			return nil, err
		}
		if !include {
			continue
		}
		relPath, err = cleanZipPath(relPath)
		if err != nil {
			_ = zw.Close()
			return nil, err
		}
		fileData, err := fileBytes(data[variable.Key])
		if err != nil {
			_ = zw.Close()
			return nil, fmt.Errorf("读取文件 %s 失败: %w", variable.Key, err)
		}
		header := &zip.FileHeader{
			Name:   relPath,
			Method: zip.Deflate,
		}
		if err := writeZipBytes(zw, header, fileData); err != nil {
			_ = zw.Close()
			return nil, err
		}
	}

	if err := zw.Close(); err != nil {
		return nil, err
	}
	return buffer.Bytes(), nil
}

func (t DefaultTemplate) FileName() (string, error) {
	outputName := t.rule.OutputName
	if outputName == "" {
		outputName = "{{.ProjectName}}.zip"
	}
	data, err := t.prepareData()
	if err != nil {
		return "", err
	}
	result, err := renderTemplateString("output-name", outputName, data)
	if err != nil {
		return "", err
	}
	return result, nil
}

func (t DefaultTemplate) B64Zip() (string, error) {
	zipData, err := t.GenZip()
	if err != nil {
		return "", err
	}
	return base64.StdEncoding.EncodeToString(zipData), nil
}
