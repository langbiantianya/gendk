package template

import (
	"archive/zip"
	"bytes"
	"encoding/base64"
	"io"
	"mao/cmd/rules"
	"strings"
	"testing"
)

func sampleData(rule rules.RuleData) map[string]any {
	data := map[string]any{
		"ProjectName": "dk_test",
		"ModuleName":  "demo",
		"JdkVersion":  "17",
		"EnableNginx": "true",
		"Libs":        []string{"MySQL Connector/J"},
	}

	switch rule.FileName {
	case "dk_data_report_spring_boot_2":
		data["EnableNginx"] = "false"
	case "dk_go_web":
		delete(data, "JdkVersion")
		delete(data, "EnableNginx")
		delete(data, "Libs")
	case "dk_segment_plugin":
		data = map[string]any{
			"ProjectName":  "segment-demo-plugin",
			"PluginCName":  "Demo 分群推送",
			"PluginName":   "segment-plugin-demo",
			"WebServerUrl": "http://localhost:8107/api/demo/acceptMessage",
		}
	case "dk_sso_cros_change_cookie_nginx":
		data = map[string]any{
			"ProjectName": "dk_sso_nginx",
			"Redirect":    "redirect",
		}
	case "dk_sso_spring_boot_2":
		pem := "-----BEGIN CERTIFICATE-----\nQUJD\n-----END CERTIFICATE-----"
		data = map[string]any{
			"ProjectName":    "dk_sso",
			"JdkVersion":     "17",
			"EntityID":       "sso.example.com",
			"endpoint":       "https://sso.example.com/login/saml2/sso/demo",
			"logoutEndpoint": "https://sso.example.com/logout/saml2/slo",
			"idpXml":         base64.StdEncoding.EncodeToString([]byte("<EntityDescriptor/>")),
			"pemCA":          base64.StdEncoding.EncodeToString([]byte(pem)),
		}
	}
	return data
}

func zipFiles(t *testing.T, data []byte) map[string][]byte {
	t.Helper()
	reader, err := zip.NewReader(bytes.NewReader(data), int64(len(data)))
	if err != nil {
		t.Fatalf("读取 ZIP 失败: %v", err)
	}
	files := make(map[string][]byte, len(reader.File))
	for _, file := range reader.File {
		if file.FileInfo().IsDir() {
			continue
		}
		opened, err := file.Open()
		if err != nil {
			t.Fatalf("打开 ZIP 文件 %s 失败: %v", file.Name, err)
		}
		content, err := io.ReadAll(opened)
		_ = opened.Close()
		if err != nil {
			t.Fatalf("读取 ZIP 文件 %s 失败: %v", file.Name, err)
		}
		files[file.Name] = content
	}
	return files
}

func TestAllRulesGenerateZip(t *testing.T) {
	allRules := rules.MaoRules.GetAllRules()
	if len(allRules) != 11 {
		t.Fatalf("规则数量为 %d，期望 11", len(allRules))
	}

	for _, rule := range allRules {
		t.Run(rule.FileName, func(t *testing.T) {
			renderer := NewTemplate(sampleData(rule), rule)
			zipData, err := renderer.GenZip()
			if err != nil {
				t.Fatalf("生成 ZIP 失败: %v", err)
			}
			fileName, err := renderer.FileName()
			if err != nil {
				t.Fatalf("生成文件名失败: %v", err)
			}
			if !strings.HasSuffix(fileName, ".zip") {
				t.Fatalf("下载文件名不正确: %s", fileName)
			}

			files := zipFiles(t, zipData)
			if len(files) == 0 {
				t.Fatal("ZIP 中没有文件")
			}
			for name, content := range files {
				if strings.Contains(name, "moduleName") || strings.Contains(name, "ProjectName") {
					t.Errorf("ZIP 路径未替换: %s", name)
				}
				if name == "public/banner.txt" {
					continue
				}
				if bytes.Contains(content, []byte("{{.")) {
					t.Errorf("文件 %s 仍有未替换的模板变量", name)
				}
			}
		})
	}
}

func TestConditionalNginxAndGeneratedFiles(t *testing.T) {
	javaRule, err := rules.MaoRules.GetRules("java spring boot 2")
	if err != nil {
		t.Fatal(err)
	}
	data := sampleData(javaRule)
	data["EnableNginx"] = "false"
	withoutNginx := zipFiles(t, mustGenerate(t, NewTemplate(data, javaRule)))
	for name := range withoutNginx {
		if strings.Contains(name, "blueprint_2_1/data/template/nginx") {
			t.Fatalf("关闭 nginx 后仍生成文件: %s", name)
		}
	}

	data["EnableNginx"] = "true"
	withNginx := zipFiles(t, mustGenerate(t, NewTemplate(data, javaRule)))
	build := string(withNginx["build.gradle.kts"])
	if !strings.Contains(build, "JavaVersion.VERSION_17") || !strings.Contains(build, "JavaLanguageVersion.of(17)") {
		t.Fatalf("JDK 17 没有写入 build.gradle.kts:\n%s", build)
	}
	if !strings.Contains(build, "mysql-connector-j") {
		t.Fatalf("额外依赖没有写入 build.gradle.kts:\n%s", build)
	}

	ssoRule, err := rules.MaoRules.GetRules("saml2 sso")
	if err != nil {
		t.Fatal(err)
	}
	ssoFiles := zipFiles(t, mustGenerate(t, NewTemplate(sampleData(ssoRule), ssoRule)))
	metadata := string(ssoFiles["src/main/resources/saml/sp_metadata.xml"])
	for _, expected := range []string{"sso.example.com", "QUJD", "login/saml2/sso/demo", "logout/saml2/slo"} {
		if !strings.Contains(metadata, expected) {
			t.Errorf("SP metadata 缺少 %q:\n%s", expected, metadata)
		}
	}
	if string(ssoFiles["src/main/resources/saml/idp_metadata.xml"]) != "<EntityDescriptor/>" {
		t.Error("IdP XML 文件没有被替换")
	}
}

func TestVariableTypeDefaultsToText(t *testing.T) {
	rule := rules.RuleData{
		Version:    1,
		Name:       "default text",
		FileName:   "dk_go_web",
		OutputName: "{{.ProjectName}}.zip",
		Variable: []rules.VariableRule{
			{FilePath: "README.md"},
		},
	}
	renderer := NewTemplate(map[string]any{
		"ProjectName": "dk_default_text",
		"ModuleName":  "demo",
	}, rule)
	files := zipFiles(t, mustGenerate(t, renderer))
	readme := string(files["README.md"])
	if !strings.Contains(readme, "dk_default_text") {
		t.Fatalf("省略 type 时没有按 text 渲染:\n%s", readme)
	}
}

func TestPathMatchesSupportsExactAndGlob(t *testing.T) {
	if !pathMatches("docs/readme.md", "docs/readme.md") {
		t.Fatal("完整路径匹配失败")
	}
	if !pathMatches("docs/readme.md", "docs/*.md") {
		t.Fatal("通配符路径匹配失败")
	}
	if pathMatches("docs/nested/readme.md", "docs/*.md") {
		t.Fatal("单段通配符不应跨目录")
	}
}

func mustGenerate(t *testing.T, renderer Template) []byte {
	t.Helper()
	data, err := renderer.GenZip()
	if err != nil {
		t.Fatal(err)
	}
	return data
}
