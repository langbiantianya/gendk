package template

import (
	"mao/cmd/rules"
	"strings"
	"testing"
)

func TestRenderFileHookCanCustomizeAndSkipFiles(t *testing.T) {
	rule, err := rules.MaoRules.GetRules("java spring boot 2")
	if err != nil {
		t.Fatal(err)
	}
	data := sampleData(rule)

	previousRunner := fileHookRunner
	defer func() {
		fileHookRunner = previousRunner
	}()
	fileHookRunner = func(request renderFileHookRequest) (renderFileHookResponse, error) {
		if request.RuleFileName != rule.FileName {
			t.Errorf("钩子收到的规则名不正确: %s", request.RuleFileName)
		}
		switch request.SourcePath {
		case "build.gradle.kts":
			return renderFileHookResponse{
				Content: strings.Replace(request.Content, "spring-boot-starter-web", "custom-web", 1),
				Path:    "hooked/build.gradle.kts",
			}, nil
		case "README.md":
			return renderFileHookResponse{Skip: true}, nil
		case "src/main/resources/application.yaml":
			return renderFileHookResponse{Content: "", Path: request.TargetPath}, nil
		default:
			return defaultRenderFileHookResponse(request), nil
		}
	}

	files := zipFiles(t, mustGenerate(t, NewTemplate(data, rule)))
	build, ok := files["hooked/build.gradle.kts"]
	if !ok {
		t.Fatal("JavaScript 文件钩子没有修改目标路径")
	}
	if !strings.Contains(string(build), "custom-web") {
		t.Fatalf("JavaScript 文件钩子没有修改文件内容:\n%s", build)
	}
	if _, exists := files["README.md"]; exists {
		t.Fatal("JavaScript 文件钩子没有跳过 README.md")
	}
	if content := files["src/main/resources/application.yaml"]; len(content) != 0 {
		t.Fatalf("JavaScript 文件钩子不能把内容清空: %q", content)
	}
}
