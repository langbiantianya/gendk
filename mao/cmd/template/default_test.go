package template

import (
	"archive/zip"
	"bytes"
	"io"
	"mao/cmd/rules"
	"strings"
	"testing"
)

func sampleData(rule rules.RuleData) map[string]any {
	data := map[string]any{
		"ProjectName": "dk_test",
		"ModuleName":  "demo",
		"ServerPort":  "19090",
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
	case "dk_sso":
		data = ssoSampleData("microsoft", "oidc")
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
	if len(allRules) != 9 {
		t.Fatalf("规则数量为 %d，期望 9", len(allRules))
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

	ssoRule, err := rules.MaoRules.GetRules("SSO 接入服务")
	if err != nil {
		t.Fatal(err)
	}
	ssoFiles := zipFiles(t, mustGenerate(t, NewTemplate(ssoVisibleSampleData("microsoft", "saml2"), ssoRule)))
	config := string(ssoFiles["app/src/main/resources/application-local.yml"])
	for _, expected := range []string{`provider: "microsoft"`, `protocol: "saml2"`, "tenant-id", "CERTIFICATE"} {
		if !strings.Contains(config, expected) {
			t.Errorf("SAML 配置缺少 %q:\n%s", expected, config)
		}
	}
	if strings.Contains(config, `provider: "okta"`) {
		t.Errorf("SAML 配置包含未选择的 Okta 配置:\n%s", config)
	}
	product := string(ssoFiles["dingkai/construction_blueprint/blueprint_2_1/declarative_desc/dk_product_component.yaml.j2"])
	if !strings.Contains(product, "name: dk_test") || !strings.Contains(product, "program/dk_test/sso/bin/run.sh") {
		t.Errorf("产品组件没有使用输入的项目名称:\n%s", product)
	}
}

func TestSpringBootServerPortRendering(t *testing.T) {
	configPaths := []string{
		"src/main/resources/application.yaml",
		"src/main/resources/application-dev.yaml",
		"src/main/resources/application-prod.yaml",
		"src/main/resources/application-test.yaml",
		"dingkai/construction_blueprint/blueprint_2_1/config.yaml",
		"dingkai/construction_blueprint/blueprint_2_1/declarative_desc/dk_product_component.yaml.j2",
	}

	for _, ruleName := range []string{"java spring boot 2", "java spring boot 3"} {
		t.Run(ruleName, func(t *testing.T) {
			rule, err := rules.MaoRules.GetRules(ruleName)
			if err != nil {
				t.Fatal(err)
			}
			files := zipFiles(t, mustGenerate(t, NewTemplate(sampleData(rule), rule)))

			for _, configPath := range configPaths {
				config, ok := files[configPath]
				if !ok {
					t.Fatalf("缺少配置或蓝图文件: %s", configPath)
				}
				if !strings.Contains(string(config), "port: 19090") {
					t.Errorf("%s 没有使用输入的端口:\n%s", configPath, config)
				}
			}

			for name, content := range files {
				if !strings.HasPrefix(name, "dingkai/") {
					continue
				}
				for _, oldPort := range []string{"9783", "8112", "9701"} {
					if strings.Contains(string(content), oldPort) {
						t.Errorf("%s 仍包含旧端口 %s", name, oldPort)
					}
				}
			}
		})
	}
}

func TestGoWebServerPortRendering(t *testing.T) {
	rule, err := rules.MaoRules.GetRules("go gin")
	if err != nil {
		t.Fatal(err)
	}
	files := zipFiles(t, mustGenerate(t, NewTemplate(sampleData(rule), rule)))
	configPaths := []string{
		"application.toml",
		"config/config.go",
		"dingkai/construction_blueprint/blueprint_2_1/config.yaml",
		"dingkai/construction_blueprint/blueprint_2_1/declarative_desc/dk_product_component.yaml.j2",
	}

	for _, configPath := range configPaths {
		config, ok := files[configPath]
		if !ok {
			t.Fatalf("缺少配置或蓝图文件: %s", configPath)
		}
		if !strings.Contains(string(config), "19090") {
			t.Errorf("%s 没有使用输入的端口:\n%s", configPath, config)
		}
	}

	for name, content := range files {
		if !strings.HasPrefix(name, "dingkai/") {
			continue
		}
		for _, oldPort := range []string{"9730", "9783", "8112", "9701"} {
			if strings.Contains(string(content), oldPort) {
				t.Errorf("%s 仍包含旧端口 %s", name, oldPort)
			}
		}
	}
}

func ssoSampleData(provider, protocol string) map[string]any {
	return map[string]any{
		"ProjectName":                   "dk_test",
		"SSOProvider":                   provider,
		"SSOProtocol":                   protocol,
		"SSOPublicBaseURL":              "https://sso.example.com",
		"MicrosoftTenantID":             "tenant-id",
		"MicrosoftClientID":             "microsoft-client-id",
		"MicrosoftClientSecret":         "microsoft-client-secret",
		"MicrosoftSAMLSSOURL":           "",
		"MicrosoftSAMLIDPEntityID":      "",
		"OktaOrgURL":                    "https://example.okta.com",
		"OktaOIDCBaseURL":               "",
		"OktaClientID":                  "okta-client-id",
		"OktaClientSecret":              "okta-client-secret",
		"OktaSAMLSSOURL":                "https://example.okta.com/app/sso",
		"OktaSAMLIDPEntityID":           "okta-idp-entity-id",
		"GoogleClientID":                "google-client-id",
		"GoogleClientSecret":            "google-client-secret",
		"WeComCorpID":                   "wecom-corp-id",
		"WeComAgentID":                  "wecom-agent-id",
		"WeComCorpSecret":               "wecom-corp-secret",
		"WeComAuthorizationMode":        "web",
		"FeishuAppID":                   "feishu-app-id",
		"FeishuAppSecret":               "feishu-app-secret",
		"FeishuUsernameAttribute":       "user_id",
		"QQAppID":                       "qq-app-id",
		"QQAppKey":                      "qq-app-key",
		"QQUsernameAttribute":           "openid",
		"WeChatAppID":                   "wechat-app-id",
		"WeChatAppSecret":               "wechat-app-secret",
		"WeChatUsernameAttribute":       "openid",
		"SSOEntityID":                   "",
		"SSOAudience":                   "",
		"SAMLCertificate":               "CERTIFICATE",
		"SAMLDecryptEncryptedAssertion": "false",
		"SAMLDecryptionPrivateKey":      "",
	}
}

func ssoVisibleSampleData(provider, protocol string) map[string]any {
	data := map[string]any{
		"ProjectName":      "dk_test",
		"SSOProvider":      provider,
		"SSOProtocol":      protocol,
		"SSOPublicBaseURL": "https://sso.example.com",
	}
	switch provider {
	case "microsoft":
		data["MicrosoftTenantID"] = "tenant-id"
		if protocol == "oidc" {
			data["MicrosoftClientID"] = "microsoft-client-id"
			data["MicrosoftClientSecret"] = "microsoft-client-secret"
		} else {
			data["MicrosoftSAMLSSOURL"] = ""
			data["MicrosoftSAMLIDPEntityID"] = ""
			data["SAMLCertificate"] = "CERTIFICATE"
			data["SAMLDecryptEncryptedAssertion"] = "false"
		}
	case "okta":
		if protocol == "oidc" {
			data["OktaOrgURL"] = "https://example.okta.com"
			data["OktaOIDCBaseURL"] = ""
			data["OktaClientID"] = "okta-client-id"
			data["OktaClientSecret"] = "okta-client-secret"
		} else {
			data["OktaSAMLSSOURL"] = "https://example.okta.com/app/sso"
			data["OktaSAMLIDPEntityID"] = "okta-idp-entity-id"
			data["SAMLCertificate"] = "CERTIFICATE"
			data["SAMLDecryptEncryptedAssertion"] = "false"
		}
	case "google":
		data["GoogleClientID"] = "google-client-id"
		data["GoogleClientSecret"] = "google-client-secret"
	case "wecom":
		data["WeComCorpID"] = "wecom-corp-id"
		data["WeComAgentID"] = "wecom-agent-id"
		data["WeComCorpSecret"] = "wecom-corp-secret"
		data["WeComAuthorizationMode"] = "web"
	case "feishu":
		data["FeishuAppID"] = "feishu-app-id"
		data["FeishuAppSecret"] = "feishu-app-secret"
		data["FeishuUsernameAttribute"] = "user_id"
	case "qq":
		data["QQAppID"] = "qq-app-id"
		data["QQAppKey"] = "qq-app-key"
		data["QQUsernameAttribute"] = "openid"
	case "wechat":
		data["WeChatAppID"] = "wechat-app-id"
		data["WeChatAppSecret"] = "wechat-app-secret"
		data["WeChatUsernameAttribute"] = "openid"
	}
	return data
}

func TestSSOProviderConfigurations(t *testing.T) {
	rule, err := rules.MaoRules.GetRules("SSO 接入服务")
	if err != nil {
		t.Fatal(err)
	}
	combinations := [][2]string{
		{"microsoft", "oidc"},
		{"microsoft", "saml2"},
		{"okta", "oidc"},
		{"okta", "saml2"},
		{"google", "oidc"},
		{"wecom", "oauth2"},
		{"feishu", "oauth2"},
		{"qq", "oauth2"},
		{"wechat", "oauth2"},
	}
	for _, combination := range combinations {
		t.Run(combination[0]+"-"+combination[1], func(t *testing.T) {
			files := zipFiles(t, mustGenerate(t, NewTemplate(ssoVisibleSampleData(combination[0], combination[1]), rule)))
			config := string(files["app/src/main/resources/application-prod.yml"])
			if !strings.Contains(config, `provider: "`+combination[0]+`"`) ||
				!strings.Contains(config, `protocol: "`+combination[1]+`"`) {
				t.Fatalf("配置中的 provider/protocol 不正确:\n%s", config)
			}
			if !strings.Contains(config, `callback: "https://sso.example.com/api/sso/login"`) {
				t.Fatalf("配置中的 callback 不正确:\n%s", config)
			}
			for _, provider := range []string{"microsoft", "okta", "google", "wecom", "feishu", "qq", "wechat"} {
				if provider != combination[0] && strings.Contains(config, "\n  "+provider+":") {
					t.Fatalf("配置包含未选择的 %s 提供商配置:\n%s", provider, config)
				}
			}
		})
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
