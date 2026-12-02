package rules

import "testing"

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
}
