package template

import (
	"mao/assets"
	"mao/cmd/rules"
	"strings"
	"testing"
)

func assertRepositoryBlock(t *testing.T, blockName, block string) {
	t.Helper()
	repositories := []string{
		`maven("https://maven.aliyun.com/repository/central")`,
		`maven("https://jfrog-internal.sensorsdata.cn/artifactory/maven-public/")`,
		`maven("https://maven.aliyun.com/repository/gradle-plugin")`,
		`gradlePluginPortal()`,
		`mavenCentral()`,
	}
	previousIndex := -1
	for _, repository := range repositories {
		if strings.Count(block, repository) != 1 {
			t.Errorf("%s 中仓库 %s 应出现一次:\n%s", blockName, repository, block)
			continue
		}
		index := strings.Index(block, repository)
		if index < previousIndex {
			t.Errorf("%s 中仓库顺序不正确，%s 位置过早:\n%s", blockName, repository, block)
		}
		previousIndex = index
	}
}

func TestGeneratedGradleSettings(t *testing.T) {
	testCases := []struct {
		ruleName      string
		jdkVersion    string
		foojayVersion string
	}{
		{ruleName: "java spring boot 2", jdkVersion: "8", foojayVersion: "0.10.0"},
		{ruleName: "java spring boot 2", jdkVersion: "17", foojayVersion: "1.0.0"},
		{ruleName: "spring boot 2 分群推送服务", jdkVersion: "8", foojayVersion: "0.10.0"},
		{ruleName: "spring boot 2 分群推送服务", jdkVersion: "17", foojayVersion: "1.0.0"},
		{ruleName: "spring boot 2 数据上报", jdkVersion: "8", foojayVersion: "0.10.0"},
		{ruleName: "spring boot 2 数据上报", jdkVersion: "17", foojayVersion: "1.0.0"},
		{ruleName: "java spring boot 3", jdkVersion: "17", foojayVersion: "1.0.0"},
		{ruleName: "spring boot 3 分群推送服务", jdkVersion: "17", foojayVersion: "1.0.0"},
		{ruleName: "java spring boot 4", jdkVersion: "21", foojayVersion: "1.0.0"},
		{ruleName: "SSO 接入服务", jdkVersion: "21", foojayVersion: "1.0.0"},
	}

	for _, testCase := range testCases {
		t.Run(testCase.ruleName+"-JDK"+testCase.jdkVersion, func(t *testing.T) {
			rule, err := rules.MaoRules.GetRules(testCase.ruleName)
			if err != nil {
				t.Fatal(err)
			}
			data := sampleData(rule)
			setJavaVersion(data, testCase.jdkVersion)
			files := zipFiles(t, mustGenerate(t, NewTemplate(data, rule)))
			settings := string(files["settings.gradle.kts"])
			if strings.Contains(settings, "urlMaps") || strings.Contains(settings, "enableMirror") {
				t.Errorf("%s 仍包含旧镜像逻辑", testCase.ruleName)
			}
			expectedVersion := `version "` + testCase.foojayVersion + `"`
			if !strings.Contains(settings, expectedVersion) {
				t.Errorf("%s JDK %s 的 Foojay 版本不是 %s:\n%s", testCase.ruleName, testCase.jdkVersion, testCase.foojayVersion, settings)
			}

			allProjectsIndex := strings.Index(settings, "gradle.allprojects")
			pluginsIndex := strings.Index(settings, "plugins {")
			if allProjectsIndex < 0 || pluginsIndex < allProjectsIndex {
				t.Fatalf("%s 的 settings.gradle.kts 结构不正确:\n%s", testCase.ruleName, settings)
			}
			assertRepositoryBlock(t, "pluginManagement", settings[:allProjectsIndex])
			assertRepositoryBlock(t, "gradle.allprojects", settings[allProjectsIndex:pluginsIndex])
		})
	}
}

func TestGradleSettingsAndWrapperFiles(t *testing.T) {
	settingsPaths := []string{
		"template/dk_data_report_spring_boot_2/buildSrc/settings.gradle.kts",
		"template/dk_data_report_spring_boot_2/settings.gradle.kts",
		"template/dk_java_web_spring_boot_2/settings.gradle.kts",
		"template/dk_java_web_spring_boot_3/settings.gradle.kts",
		"template/dk_java_web_spring_boot_4/settings.gradle.kts",
		"template/dk_segment_manager_spring_boot_2/settings.gradle.kts",
		"template/dk_segment_manager_spring_boot_3/settings.gradle.kts",
		"template/dk_sso/settings.gradle.kts",
	}
	for _, settingsPath := range settingsPaths {
		content, err := assets.StaticFs.ReadFile(settingsPath)
		if err != nil {
			t.Fatal(err)
		}
		settings := string(content)
		if strings.Contains(settings, "urlMaps") || strings.Contains(settings, "enableMirror") {
			t.Errorf("%s 仍包含旧镜像逻辑", settingsPath)
		}

		secondBlock := ""
		if strings.Contains(settings, "gradle.allprojects") {
			parts := strings.SplitN(settings, "gradle.allprojects", 2)
			assertRepositoryBlock(t, settingsPath+" pluginManagement", parts[0])
			secondBlock = parts[1]
		} else if strings.Contains(settings, "dependencyResolutionManagement") {
			parts := strings.SplitN(settings, "dependencyResolutionManagement", 2)
			assertRepositoryBlock(t, settingsPath+" pluginManagement", parts[0])
			secondBlock = parts[1]
		}
		if secondBlock != "" {
			assertRepositoryBlock(t, settingsPath+" repositories", secondBlock)
		}
	}

	wrapperVersions := map[string]string{
		"template/dk_data_report_spring_boot_2/gradle/wrapper/gradle-wrapper.properties":     "8.14.8",
		"template/dk_java_web_spring_boot_2/gradle/wrapper/gradle-wrapper.properties":        "8.14.8",
		"template/dk_java_web_spring_boot_3/gradle/wrapper/gradle-wrapper.properties":        "9.9.3",
		"template/dk_java_web_spring_boot_4/gradle/wrapper/gradle-wrapper.properties":        "9.9.3",
		"template/dk_segment_manager_spring_boot_2/gradle/wrapper/gradle-wrapper.properties": "8.14.8",
		"template/dk_segment_manager_spring_boot_3/gradle/wrapper/gradle-wrapper.properties": "9.9.3",
		"template/dk_sso/gradle/wrapper/gradle-wrapper.properties":                           "9.9.3",
	}
	for wrapperPath, expectedVersion := range wrapperVersions {
		content, err := assets.StaticFs.ReadFile(wrapperPath)
		if err != nil {
			t.Fatal(err)
		}
		if !strings.Contains(string(content), "gradle-"+expectedVersion+"-all.zip") {
			t.Errorf("%s 未使用 Gradle %s", wrapperPath, expectedVersion)
		}
	}
}
