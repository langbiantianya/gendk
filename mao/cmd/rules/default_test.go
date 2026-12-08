package rules

import (
	"regexp"
	"testing"
)

func validRule() RuleData {
	return RuleData{
		Version:    1,
		Name:       "test",
		Group:      "test",
		FileName:   "test",
		OutputName: "{{.ProjectName}}.zip",
		Components: []Component{
			{
				Label: "项目名称",
				Type:  "text",
				Key:   "ProjectName",
			},
		},
		Variable: []VariableRule{
			{FilePath: "README.md"},
		},
	}
}

func TestValidateRuleData(t *testing.T) {
	if err := validateRuleData(validRule()); err != nil {
		t.Fatalf("合法规则校验失败: %v", err)
	}

	duplicateKey := validRule()
	duplicateKey.Components = append(duplicateKey.Components, duplicateKey.Components[0])
	if err := validateRuleData(duplicateKey); err == nil {
		t.Fatal("重复组件 key 应该校验失败")
	}

	wildcardFile := validRule()
	wildcardFile.Variable = []VariableRule{
		{FilePath: "assets/*", Key: "Upload", Type: TypeFile},
	}
	if err := validateRuleData(wildcardFile); err == nil {
		t.Fatal("file 类型使用通配符应该校验失败")
	}

	invalidGlob := validRule()
	invalidGlob.Variable = []VariableRule{
		{FilePath: "docs/[", Type: TypeText},
	}
	if err := validateRuleData(invalidGlob); err == nil {
		t.Fatal("无效通配符应该校验失败")
	}

	dynamicRule := validRule()
	dynamicRule.FileName = "dk_sso"
	dynamicRule.Components = append(dynamicRule.Components, Component{
		Label: "SSO 环境配置",
		Type:  "sso-environments",
		Key:   "SSOEnvironments",
	})
	dynamicRule.DynamicFiles = []DynamicFileRule{
		{
			Template:     "app/src/main/resources/application-environment.yml.tpl",
			ItemsKey:     "SSOEnvironments",
			PathTemplate: "app/src/main/resources/application-{{.Env.Name}}.yml",
		},
	}
	if err := validateRuleData(dynamicRule); err != nil {
		t.Fatalf("合法动态文件规则校验失败: %v", err)
	}
	invalidDynamic := dynamicRule
	invalidDynamic.DynamicFiles = []DynamicFileRule{
		{Template: "missing.yml.tpl", ItemsKey: "SSOEnvironments", PathTemplate: "output.yml"},
	}
	if err := validateRuleData(invalidDynamic); err == nil {
		t.Fatal("不存在的动态文件模板应该校验失败")
	}
}

func TestDingkaiWebServerPortValidationRange(t *testing.T) {
	testCases := []struct {
		port  string
		valid bool
	}{
		{port: "9700", valid: true},
		{port: "9750", valid: true},
		{port: "9800", valid: true},
		{port: "9699", valid: false},
		{port: "9801", valid: false},
		{port: "65535", valid: false},
	}

	ruleCount := 0
	portCount := 0
	for _, rule := range MaoRules.GetAllRules() {
		if rule.Group != "定开web" {
			continue
		}
		ruleCount++
		portFound := false
		for _, component := range rule.Components {
			if component.Key != "ServerPort" {
				continue
			}
			portFound = true
			portCount++
			if component.Validate.ValidatorExpr == nil {
				t.Fatalf("%s 的 ServerPort 缺少校验规则", rule.Name)
			}
			if component.Tips != "9700-9800" || component.Validate.ValidatorExpr.Message != "请输入 9700-9800 之间的端口号" {
				t.Errorf("%s 的端口提示或校验消息不正确", rule.Name)
			}
			pattern, err := regexp.Compile(component.Validate.ValidatorExpr.Rule)
			if err != nil {
				t.Fatalf("%s 的端口正则无效: %v", rule.Name, err)
			}
			for _, testCase := range testCases {
				if got := pattern.MatchString(testCase.port); got != testCase.valid {
					t.Errorf("%s 端口 %s 校验结果为 %v，期望 %v", rule.Name, testCase.port, got, testCase.valid)
				}
			}
		}
		if !portFound {
			t.Errorf("%s 缺少 ServerPort 组件", rule.Name)
		}
	}
	if ruleCount != 4 || portCount != 4 {
		t.Fatalf("定开web 规则数量为 %d、端口组件数量为 %d，均期望 4", ruleCount, portCount)
	}
}

func TestWebhookUsesIndependentGroup(t *testing.T) {
	rule, err := MaoRules.GetRules("Webhook")
	if err != nil {
		t.Fatal(err)
	}
	if rule.Group != "定开webhook" {
		t.Fatalf("Webhook 分组为 %q，期望 定开webhook", rule.Group)
	}
}
