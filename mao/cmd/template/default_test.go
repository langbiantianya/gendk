package template

import (
	"archive/zip"
	"bytes"
	"io"
	"mao/assets"
	"mao/cmd/rules"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"testing"
	"time"
)

func sampleData(rule rules.RuleData) map[string]any {
	data := map[string]any{
		"ProjectName":      "dk_test",
		"ModuleName":       "demo",
		"ServerPort":       "9750",
		"JdkVersion":       "VERSION_17",
		"JdkVersionNumber": "17",
		"EnableNginx":      "true",
		"Libs":             []string{"MySQL Connector/J"},
	}

	switch rule.FileName {
	case "dk_data_report_spring_boot_2":
		data["EnableNginx"] = "false"
	case "dk_go_web":
		delete(data, "JdkVersion")
		delete(data, "JdkVersionNumber")
		delete(data, "Libs")
	case "dk_webhook":
		data["SpringBootVersion"] = "3.5.16"
		data["SpringBootMajorVersion"] = "3"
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

func setJavaVersion(data map[string]any, jdkVersion string) {
	switch jdkVersion {
	case "21":
		data["JdkVersion"] = "VERSION_21"
	case "17":
		data["JdkVersion"] = "VERSION_17"
	default:
		data["JdkVersion"] = "VERSION_1_8"
		jdkVersion = "8"
	}
	data["JdkVersionNumber"] = jdkVersion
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

func assertJreModule(t *testing.T, files map[string][]byte, moduleName string) {
	t.Helper()
	component := string(files["dingkai/construction_blueprint/blueprint_2_1/declarative_desc/dk_product_component.yaml.j2"])
	if moduleName == "" {
		if strings.Contains(component, "azul17:") || strings.Contains(component, "azul21:") {
			t.Errorf("JDK 8 不应声明 JRE 模块:\n%s", component)
		}
		return
	}
	expected := "    " + moduleName + ":\n      simple_module: True"
	if !strings.Contains(component, expected) {
		t.Errorf("蓝图缺少 JRE 模块 %s:\n%s", moduleName, component)
	}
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

func TestGeneratedFilesHaveWritableAndExecutableModes(t *testing.T) {
	rule, err := rules.MaoRules.GetRules("java spring boot 2")
	if err != nil {
		t.Fatal(err)
	}
	zipData := mustGenerate(t, NewTemplate(sampleData(rule), rule))
	reader, err := zip.NewReader(bytes.NewReader(zipData), int64(len(zipData)))
	if err != nil {
		t.Fatalf("读取 ZIP 失败: %v", err)
	}

	for _, file := range reader.File {
		if file.FileInfo().IsDir() {
			continue
		}
		if file.Modified.After(time.Now().Add(time.Minute)) {
			t.Errorf("生成文件时间位于未来: %s (%s)", file.Name, file.Modified)
		}
		mode := file.Mode().Perm()
		if mode&0o200 == 0 {
			t.Errorf("生成文件不可写: %s (%o)", file.Name, mode)
		}
		baseName := filepath.Base(file.Name)
		extension := filepath.Ext(baseName)
		if (baseName == "gradlew" || extension == ".sh" || extension == ".py") && mode&0o100 == 0 {
			t.Errorf("生成脚本不可执行: %s (%o)", file.Name, mode)
		}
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
	if _, ok := withNginx["dingkai/construction_blueprint/blueprint_2_1/data/template/nginx/dingkai_dk_test-api-backend-conf.j2"]; !ok {
		t.Error("启用 nginx 后蓝图路径不正确")
	}
	build := string(withNginx["build.gradle.kts"])
	if !strings.Contains(build, "JavaVersion.VERSION_17") || !strings.Contains(build, "JavaLanguageVersion.of(17)") {
		t.Fatalf("JDK 17 没有写入 build.gradle.kts:\n%s", build)
	}
	if !strings.Contains(build, "__GENDK_GRADLE_DEPENDENCIES__") {
		t.Fatalf("build.gradle.kts 缺少 JavaScript 依赖锚点:\n%s", build)
	}

	ssoRule, err := rules.MaoRules.GetRules("SSO 接入服务")
	if err != nil {
		t.Fatal(err)
	}
	ssoFiles := zipFiles(t, mustGenerate(t, NewTemplate(ssoVisibleSampleData("microsoft", "saml2"), ssoRule)))
	config := string(ssoFiles["app/src/main/resources/application-local.yml"])
	for _, expected := range []string{
		`provider: "microsoft"`,
		`protocol: "saml2"`,
		"tenant-id",
		"CERTIFICATE",
		`display_name_attribute: "http://schemas.microsoft.com/identity/claims/displayname"`,
	} {
		if !strings.Contains(config, expected) {
			t.Errorf("SAML 配置缺少 %q:\n%s", expected, config)
		}
	}
	if strings.Contains(config, `provider: "okta"`) {
		t.Errorf("SAML 配置包含未选择的 Okta 配置:\n%s", config)
	}
	if _, ok := ssoFiles["app/src/main/resources/application-environment.yml.tpl"]; ok {
		t.Error("SSO 模板不应把动态配置模板写入 ZIP")
	}
	product := string(ssoFiles["dingkai/construction_blueprint/blueprint_2_1/declarative_desc/dk_product_component.yaml.j2"])
	if !strings.Contains(product, "name: dk_test") || !strings.Contains(product, "program/dk_test/sso/bin/run.sh") {
		t.Errorf("产品组件没有使用输入的项目名称:\n%s", product)
	}
	assertJreModule(t, ssoFiles, "azul17")

	appConfig := string(ssoFiles["app/src/main/resources/application.yml"])
	for _, expected := range []string{
		"import: classpath:application-ssocommon.yml",
		"product: sdd",
		"module: sso",
		"role: sso",
	} {
		if !strings.Contains(appConfig, expected) {
			t.Errorf("SSO 主配置缺少 %q:\n%s", expected, appConfig)
		}
	}

	pocConfig := string(ssoFiles["app/src/main/resources/application-poc.yml"])
	if !strings.Contains(pocConfig, `send_metrics: "${SEND_METRICS:true}"`) {
		t.Errorf("SSO poc 环境监控未按配置启用:\n%s", pocConfig)
	}

	commonConfig := string(ssoFiles["ssocommon/src/main/resources/application-ssocommon.yml"])
	for _, expected := range []string{
		"enabled: false",
		"PUSHGATEWAY_HOSTS_FILE:/etc/hosts",
		"port: 8315",
		"push-rate: 15s",
	} {
		if !strings.Contains(commonConfig, expected) {
			t.Errorf("SSO 多节点监控配置缺少 %q:\n%s", expected, commonConfig)
		}
	}

	gitignore, ok := ssoFiles[".gitignore"]
	if !ok {
		t.Fatal("SSO 项目缺少 .gitignore")
	}
	for _, expected := range []string{
		"build/",
		".gradle",
		"*.log",
		"dingkai/*.tar",
		"dingkai/azul17",
	} {
		if !strings.Contains(string(gitignore), expected) {
			t.Errorf("SSO .gitignore 缺少 %q:\n%s", expected, gitignore)
		}
	}
}

func TestSpringBootServerPortRendering(t *testing.T) {
	configPaths := []string{
		"src/main/resources/application.yaml",
		"src/main/resources/application-local.yaml",
		"src/main/resources/application-prod.yaml",
		"src/main/resources/application-test.yaml",
		"dingkai/construction_blueprint/blueprint_2_1/config.yaml",
		"dingkai/construction_blueprint/blueprint_2_1/declarative_desc/dk_product_component.yaml.j2",
	}

	for _, ruleName := range []string{"java spring boot 2", "java spring boot 3", "java spring boot 4"} {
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
				if !strings.Contains(string(config), "port: 9750") {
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
		if !strings.Contains(string(config), "9750") {
			t.Errorf("%s 没有使用输入的端口:\n%s", configPath, config)
		}
	}

	runScript := string(files["dingkai/demo/bin/run.sh"])
	startScript := string(files["dingkai/demo/bin/start_web.sh"])
	if !strings.Contains(runScript, `config_file="${DINGKAI_BASE}/program/${PRODUCT_NAME}`) ||
		!strings.Contains(runScript, `export ACTIVITE_PROFILE="${activite_profile}"`) {
		t.Error("Go Web 启动脚本没有动态识别部署 Profile")
	}
	if !strings.Contains(startScript, `export PROFILE_ACTIVE="${ACTIVITE_PROFILE:-prod}"`) {
		t.Error("Go Web 启动脚本没有将动态 Profile 传给 PROFILE_ACTIVE")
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

func TestGoWebNginxRendering(t *testing.T) {
	rule, err := rules.MaoRules.GetRules("go gin")
	if err != nil {
		t.Fatal(err)
	}

	withoutNginxData := sampleData(rule)
	withoutNginxData["EnableNginx"] = "false"
	withoutNginx := zipFiles(t, mustGenerate(t, NewTemplate(withoutNginxData, rule)))
	for name := range withoutNginx {
		if strings.Contains(name, "blueprint_2_1/data/template/nginx") {
			t.Fatalf("关闭 nginx 后仍生成文件: %s", name)
		}
	}

	withNginxData := sampleData(rule)
	withNginxData["EnableNginx"] = "true"
	withNginx := zipFiles(t, mustGenerate(t, NewTemplate(withNginxData, rule)))
	upstream := string(withNginx["dingkai/construction_blueprint/blueprint_2_1/data/template/nginx/dingkai_dk_test-api-backend-conf.j2"])
	location := string(withNginx["dingkai/construction_blueprint/blueprint_2_1/data/template/nginx/dingkai_dk_test-nginx-conf.j2"])
	if !strings.Contains(upstream, "upstream demo") || !strings.Contains(upstream, "{{hosts}}") {
		t.Errorf("Go Web nginx upstream 配置不正确:\n%s", upstream)
	}
	if !strings.Contains(location, "location ^~ /api/demo/") ||
		!strings.Contains(location, "proxy_pass http://demo/api/v1/") {
		t.Errorf("Go Web nginx location 配置不正确:\n%s", location)
	}
	if _, ok := withNginx["dingkai/construction_blueprint/blueprint_2_1/data/template/nginx/dingkai_dk_test.py"]; !ok {
		t.Error("Go Web 没有生成 nginx 动态上游脚本")
	}
}

func TestGenericWebhookTemplate(t *testing.T) {
	rule, err := rules.MaoRules.GetRules("Webhook")
	if err != nil {
		t.Fatal(err)
	}
	for _, component := range rule.Components {
		if component.Key == "EnableNginx" {
			t.Fatal("Webhook 模板不应提供 nginx 开关")
		}
	}

	files := zipFiles(t, mustGenerate(t, NewTemplate(sampleData(rule), rule)))
	requiredFiles := []string{
		".gitignore",
		"README.md",
		"settings.gradle.kts",
		"app/build.gradle.kts",
		"app/src/main/java/com/sensorsdata/processor/WebhookProcessor.java",
		"app/src/main/resources/application.yaml",
		"webhook/build.gradle.kts",
		"dingkai/demo/bin/run.sh",
		"dingkai/demo/bin/start_web.sh",
		"dingkai/construction_blueprint/blueprint_2_1/config.yaml",
		"dingkai/construction_blueprint/blueprint_2_1/declarative_desc/dk_product_component.yaml.j2",
		"dingkai/construction_blueprint/blueprint_2_1/data/template/nginx/dingkai_dk_test-api-backend-conf.j2",
		"dingkai/construction_blueprint/blueprint_2_1/data/template/nginx/dingkai_dk_test-nginx-conf.j2",
		"dingkai/construction_blueprint/blueprint_2_1/data/template/nginx/dingkai_dk_test.py",
	}
	for _, fileName := range requiredFiles {
		if _, ok := files[fileName]; !ok {
			t.Errorf("通用 Webhook 模板缺少文件: %s", fileName)
		}
	}

	for name := range files {
		if strings.Contains(name, "/build/") || strings.Contains(name, "/.gradle/") {
			t.Errorf("模板包含构建目录: %s", name)
		}
		if strings.HasSuffix(name, ".jar") && name != "gradle/wrapper/gradle-wrapper.jar" {
			t.Errorf("模板包含多余 JAR: %s", name)
		}
	}

	appConfig := string(files["app/src/main/resources/application.yaml"])
	for _, expected := range []string{
		"port: 9750",
		"name: demo",
		"url-mappings: /demo/*",
		"WEBHOOK_SECRET_TOKEN",
	} {
		if !strings.Contains(appConfig, expected) {
			t.Errorf("application.yaml 缺少 %q:\n%s", expected, appConfig)
		}
	}

	settings := string(files["settings.gradle.kts"])
	if !strings.Contains(settings, `rootProject.name = "demo"`) ||
		!strings.Contains(settings, `id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"`) {
		t.Errorf("settings.gradle.kts 未正确渲染:\n%s", settings)
	}

	versions := string(files["gradle/libs.versions.toml"])
	buildScript := string(files["app/build.gradle.kts"])
	for name, content := range map[string]string{
		"gradle/libs.versions.toml": versions,
		"app/build.gradle.kts":      buildScript,
	} {
		if strings.Contains(strings.ToLower(content), "bes") || strings.Contains(content, "宝兰德") {
			t.Errorf("%s 仍包含宝兰德 BES 配置", name)
		}
	}
	if strings.Contains(versions, "springKafka") ||
		strings.Contains(versions, "rxJava3") ||
		strings.Contains(buildScript, "spring-boot-starter-tomcat") {
		t.Error("通用 Webhook 模板仍包含业务依赖或 Tomcat 排除配置")
	}
	if !strings.Contains(buildScript, `tasks.register("downloadJre")`) ||
		!strings.Contains(buildScript, `tasks.register("打包")`) ||
		!strings.Contains(buildScript, `"Gradle-Version"`) {
		t.Error("Webhook 定开打包配置不完整")
	}

	nginxUpstream := string(files["dingkai/construction_blueprint/blueprint_2_1/data/template/nginx/dingkai_dk_test-api-backend-conf.j2"])
	nginxLocation := string(files["dingkai/construction_blueprint/blueprint_2_1/data/template/nginx/dingkai_dk_test-nginx-conf.j2"])
	if !strings.Contains(nginxUpstream, "upstream demo") || !strings.Contains(nginxUpstream, "{{hosts}}") {
		t.Errorf("Webhook nginx upstream 配置不正确:\n%s", nginxUpstream)
	}
	if !strings.Contains(nginxLocation, "location ^~ /api/demo/webhook") ||
		!strings.Contains(nginxLocation, "proxy_pass http://demo/demo") {
		t.Errorf("Webhook nginx location 配置不正确:\n%s", nginxLocation)
	}

	runScript := string(files["dingkai/demo/bin/run.sh"])
	if !strings.Contains(runScript, "azul17") ||
		!strings.Contains(runScript, "ACTIVITE_PROFILE") {
		t.Error("Webhook 启动脚本缺少 JDK 17 或动态 Profile 支持")
	}
	assertJreModule(t, files, "azul17")
}

func TestGeneratedWebhookScriptsShellSyntax(t *testing.T) {
	if _, err := exec.LookPath("bash"); err != nil {
		t.Skip("bash 不可用，跳过启动脚本语法检查")
	}

	rule, err := rules.MaoRules.GetRules("Webhook")
	if err != nil {
		t.Fatal(err)
	}
	files := zipFiles(t, mustGenerate(t, NewTemplate(sampleData(rule), rule)))
	for _, scriptName := range []string{"run.sh", "start_web.sh"} {
		scriptPath := filepath.Join(t.TempDir(), scriptName)
		if err := os.WriteFile(scriptPath, files["dingkai/demo/bin/"+scriptName], 0o755); err != nil {
			t.Fatal(err)
		}
		if output, err := exec.Command("bash", "-n", scriptPath).CombinedOutput(); err != nil {
			t.Fatalf("%s 语法错误: %v\n%s", scriptName, err, output)
		}
	}
}

func TestGenericWebhookSpringBoot4AndJdk21(t *testing.T) {
	rule, err := rules.MaoRules.GetRules("Webhook")
	if err != nil {
		t.Fatal(err)
	}

	var jdk21OptionFound bool
	for _, component := range rule.Components {
		if component.Key != "JdkVersion" {
			continue
		}
		if len(component.Options) != 2 {
			t.Fatalf("Webhook JDK 选项数量为 %d，期望 2", len(component.Options))
		}
		for _, option := range component.Options {
			if option.Value == "21" {
				jdk21OptionFound = true
				if len(option.When) != 1 ||
					option.When[0].Key != "SpringBootVersion" ||
					len(option.When[0].Equals) != 1 ||
					option.When[0].Equals[0] != "4" {
					t.Error("JDK 21 应在 Spring Boot 4 下显示")
				}
			}
		}
	}
	if !jdk21OptionFound {
		t.Fatal("Webhook 规则缺少 JDK 21 选项")
	}

	data := sampleData(rule)
	data["SpringBootVersion"] = "4.2.0"
	data["SpringBootMajorVersion"] = "4"
	data["JdkVersion"] = "VERSION_21"
	data["JdkVersionNumber"] = "21"
	files := zipFiles(t, mustGenerate(t, NewTemplate(data, rule)))

	versions := string(files["gradle/libs.versions.toml"])
	if !strings.Contains(versions, `springBoot = "4.2.0"`) {
		t.Errorf("Spring Boot 4 版本未写入版本目录:\n%s", versions)
	}
	buildScript := string(files["app/build.gradle.kts"])
	for _, expected := range []string{
		`implementation("org.springframework.boot:spring-boot-starter-webmvc")`,
		`"Spring-Boot-Version" to "4.2.0"`,
		`val jreVersion = "21"`,
		`zulu21.54.201-ca-jre21.0.13.1`,
		`azul${jreVersion}`,
	} {
		if !strings.Contains(buildScript, expected) {
			t.Errorf("Spring Boot 4 JDK 21 构建配置缺少 %q:\n%s", expected, buildScript)
		}
	}
	if strings.Contains(buildScript, "libs.springBootStarterWeb") {
		t.Error("Spring Boot 4 不应使用旧的 spring-boot-starter-web 依赖别名")
	}

	runScript := string(files["dingkai/demo/bin/run.sh"])
	for _, expected := range []string{"required_java_version=21", "azul21"} {
		if !strings.Contains(runScript, expected) {
			t.Errorf("Spring Boot 4 JDK 21 启动脚本缺少 %q:\n%s", expected, runScript)
		}
	}
	assertJreModule(t, files, "azul21")
}

func TestSpringTemplatesShareBanner(t *testing.T) {
	expected, err := assets.StaticFs.ReadFile("template/dk_webhook/app/src/main/resources/banner.txt")
	if err != nil {
		t.Fatal(err)
	}

	springTemplates := map[string]string{
		"spring boot 2 数据上报":   "app/src/main/resources/banner.txt",
		"java spring boot 2":   "src/main/resources/banner.txt",
		"java spring boot 3":   "src/main/resources/banner.txt",
		"java spring boot 4":   "src/main/resources/banner.txt",
		"spring boot 2 分群推送服务": "src/main/resources/banner.txt",
		"spring boot 3 分群推送服务": "src/main/resources/banner.txt",
		"SSO 接入服务":             "app/src/main/resources/banner.txt",
		"Webhook":              "app/src/main/resources/banner.txt",
	}
	for ruleName, bannerPath := range springTemplates {
		t.Run(ruleName, func(t *testing.T) {
			rule, err := rules.MaoRules.GetRules(ruleName)
			if err != nil {
				t.Fatal(err)
			}
			data := sampleData(rule)
			if rule.FileName == "dk_sso" {
				data = ssoSampleData("microsoft", "oidc")
			}
			files := zipFiles(t, mustGenerate(t, NewTemplate(data, rule)))
			actual, ok := files[bannerPath]
			if !ok {
				t.Fatalf("Spring 模板缺少 banner: %s", bannerPath)
			}
			if !bytes.Equal(actual, expected) {
				t.Errorf("Spring 模板 banner 与 Webhook banner 不一致: %s", bannerPath)
			}
		})
	}
}

func TestSpringBootJdk17ConditionalPackaging(t *testing.T) {
	boot2Cases := []struct {
		name      string
		buildFile string
	}{
		{name: "java spring boot 2", buildFile: "build.gradle.kts"},
		{name: "spring boot 2 分群推送服务", buildFile: "build.gradle.kts"},
		{name: "spring boot 2 数据上报", buildFile: "app/build.gradle.kts"},
	}
	for _, testCase := range boot2Cases {
		t.Run(testCase.name, func(t *testing.T) {
			rule, err := rules.MaoRules.GetRules(testCase.name)
			if err != nil {
				t.Fatal(err)
			}

			jdk8Data := sampleData(rule)
			setJavaVersion(jdk8Data, "8")
			jdk8Files := zipFiles(t, mustGenerate(t, NewTemplate(jdk8Data, rule)))
			runScript := string(jdk8Files["dingkai/demo/bin/run.sh"])
			buildScript := string(jdk8Files[testCase.buildFile])
			if strings.Contains(runScript, "java_version=") {
				t.Error("JDK 8 不应生成 JDK 版本判断")
			}
			if strings.Contains(buildScript, "downloadJre") {
				t.Error("JDK 8 不应生成 JDK17 下载任务")
			}
			assertJreModule(t, jdk8Files, "")
			if !strings.Contains(buildScript, `tasks.register("打包")`) {
				t.Error("定开打包任务没有生成")
			}
			if testCase.name == "spring boot 2 数据上报" {
				buildSrc := string(jdk8Files["buildSrc/build.gradle.kts"])
				if !strings.Contains(buildSrc, "jvmToolchain(8)") {
					t.Error("数据上报 JDK 8 没有写入 buildSrc toolchain")
				}
			}

			jdk17Data := sampleData(rule)
			setJavaVersion(jdk17Data, "17")
			jdk17Files := zipFiles(t, mustGenerate(t, NewTemplate(jdk17Data, rule)))
			runScript = string(jdk17Files["dingkai/demo/bin/run.sh"])
			buildScript = string(jdk17Files[testCase.buildFile])
			if !strings.Contains(runScript, "java_version=") || !strings.Contains(runScript, "azul17") {
				t.Error("JDK 17 没有生成 JDK 版本判断和随包路径")
			}
			if !strings.Contains(buildScript, `tasks.register("downloadJre")`) {
				t.Error("JDK 17 没有生成 JRE 下载任务")
			}
			assertJreModule(t, jdk17Files, "azul17")
			if testCase.name == "spring boot 2 数据上报" {
				buildSrc := string(jdk17Files["buildSrc/build.gradle.kts"])
				if !strings.Contains(buildSrc, "jvmToolchain(17)") {
					t.Error("数据上报 JDK 17 没有写入 buildSrc toolchain")
				}
			}
		})
	}

	for _, ruleName := range []string{"java spring boot 3", "spring boot 3 分群推送服务"} {
		t.Run(ruleName, func(t *testing.T) {
			rule, err := rules.MaoRules.GetRules(ruleName)
			if err != nil {
				t.Fatal(err)
			}
			for _, component := range rule.Components {
				if component.Key != "JdkVersion" {
					continue
				}
				if len(component.Options) != 1 || component.Options[0].Value != "17" {
					t.Fatalf("Spring Boot 3 的 JDK 选项应固定为 17: %#v", component.Options)
				}
			}

			files := zipFiles(t, mustGenerate(t, NewTemplate(sampleData(rule), rule)))
			runScript := string(files["dingkai/demo/bin/run.sh"])
			buildScript := string(files["build.gradle.kts"])
			if !strings.Contains(runScript, "java_version=") || !strings.Contains(runScript, "azul17") {
				t.Error("Spring Boot 3 没有生成 JDK17 版本判断")
			}
			if !strings.Contains(buildScript, `tasks.register("downloadJre")`) {
				t.Error("Spring Boot 3 没有生成 JRE 下载任务")
			}
			assertJreModule(t, files, "azul17")
			if !strings.Contains(buildScript, `tasks.register("打包")`) {
				t.Error("Spring Boot 3 没有生成定开打包任务")
			}
		})
	}
}

func TestSpringBoot4JdkOptionsAndPackaging(t *testing.T) {
	rule, err := rules.MaoRules.GetRules("java spring boot 4")
	if err != nil {
		t.Fatal(err)
	}

	jdkOptions := map[string]bool{}
	for _, component := range rule.Components {
		if component.Key != "JdkVersion" {
			continue
		}
		for _, option := range component.Options {
			jdkOptions[option.Value] = option.Default
		}
	}
	if !jdkOptions["17"] {
		t.Error("Spring Boot 4 应默认选择 JDK 17")
	}
	if _, ok := jdkOptions["21"]; !ok {
		t.Error("Spring Boot 4 缺少 JDK 21 选项")
	}

	for _, jdkVersion := range []string{"17", "21"} {
		t.Run("JDK"+jdkVersion, func(t *testing.T) {
			data := sampleData(rule)
			setJavaVersion(data, jdkVersion)
			files := zipFiles(t, mustGenerate(t, NewTemplate(data, rule)))

			build := string(files["build.gradle.kts"])
			for _, expected := range []string{
				`id("org.springframework.boot").version("4.2.0")`,
				`implementation("org.springframework.boot:spring-boot-starter-webmvc")`,
				`JavaLanguageVersion.of(` + jdkVersion + `)`,
				`JavaVersion.VERSION_` + jdkVersion,
				`tasks.register("downloadJre")`,
				`tasks.register("打包")`,
				`__GENDK_GRADLE_DEPENDENCIES__`,
				`val jreVersion = "` + jdkVersion + `"`,
				`azul${jreVersion}`,
				`zulu${jreVersion}.tar.gz`,
			} {
				if !strings.Contains(build, expected) {
					t.Errorf("Spring Boot 4 JDK %s 构建配置缺少 %q", jdkVersion, expected)
				}
			}
			if jdkVersion == "21" && !strings.Contains(build, "zulu21.54.201-ca-jre21.0.13.1") {
				t.Error("Spring Boot 4 JDK 21 缺少 Azul JRE 21 下载地址")
			}
			buildTarStart := strings.Index(build, `tasks.register<Tar>("buildTar")`)
			if buildTarStart < 0 {
				t.Fatal("Spring Boot 4 缺少 buildTar 任务")
			}
			buildTarEnd := strings.Index(build[buildTarStart:], "\n}")
			if buildTarEnd < 0 {
				t.Fatal("Spring Boot 4 buildTar 任务结构不正确")
			}
			buildTar := build[buildTarStart : buildTarStart+buildTarEnd]
			if !strings.Contains(buildTar, `"downloadJre"`) {
				t.Errorf("Spring Boot 4 JDK %s 的 buildTar 没有依赖 downloadJre", jdkVersion)
			}
			assertJreModule(t, files, "azul"+jdkVersion)

			runScript := string(files["dingkai/demo/bin/run.sh"])
			for _, expected := range []string{
				`required_java_version=` + jdkVersion,
				`azul` + jdkVersion,
			} {
				if !strings.Contains(runScript, expected) {
					t.Errorf("Spring Boot 4 JDK %s 启动脚本缺少 %q", jdkVersion, expected)
				}
			}
		})
	}
}

func TestGeneratedSpringBootScriptsShellSyntax(t *testing.T) {
	if _, err := exec.LookPath("bash"); err != nil {
		t.Skip("bash 不可用，跳过启动脚本语法检查")
	}

	rule, err := rules.MaoRules.GetRules("java spring boot 2")
	if err != nil {
		t.Fatal(err)
	}
	for _, jdkVersion := range []string{"8", "17"} {
		t.Run("JDK"+jdkVersion, func(t *testing.T) {
			data := sampleData(rule)
			setJavaVersion(data, jdkVersion)
			files := zipFiles(t, mustGenerate(t, NewTemplate(data, rule)))
			for _, scriptName := range []string{"run.sh", "start_web.sh"} {
				scriptPath := filepath.Join(t.TempDir(), scriptName)
				if err := os.WriteFile(scriptPath, files["dingkai/demo/bin/"+scriptName], 0o755); err != nil {
					t.Fatal(err)
				}
				if output, err := exec.Command("bash", "-n", scriptPath).CombinedOutput(); err != nil {
					t.Fatalf("%s 语法错误: %v\n%s", scriptName, err, output)
				}
			}
		})
	}
}

func TestGeneratedSpringBoot4ScriptsShellSyntax(t *testing.T) {
	if _, err := exec.LookPath("bash"); err != nil {
		t.Skip("bash 不可用，跳过启动脚本语法检查")
	}

	rule, err := rules.MaoRules.GetRules("java spring boot 4")
	if err != nil {
		t.Fatal(err)
	}
	for _, jdkVersion := range []string{"17", "21"} {
		t.Run("JDK"+jdkVersion, func(t *testing.T) {
			data := sampleData(rule)
			setJavaVersion(data, jdkVersion)
			files := zipFiles(t, mustGenerate(t, NewTemplate(data, rule)))
			for _, scriptName := range []string{"run.sh", "start_web.sh"} {
				scriptPath := filepath.Join(t.TempDir(), scriptName)
				if err := os.WriteFile(scriptPath, files["dingkai/demo/bin/"+scriptName], 0o755); err != nil {
					t.Fatal(err)
				}
				if output, err := exec.Command("bash", "-n", scriptPath).CombinedOutput(); err != nil {
					t.Fatalf("%s 语法错误: %v\n%s", scriptName, err, output)
				}
			}
		})
	}
}

func TestGeneratedGoWebScriptsShellSyntax(t *testing.T) {
	if _, err := exec.LookPath("bash"); err != nil {
		t.Skip("bash 不可用，跳过启动脚本语法检查")
	}

	rule, err := rules.MaoRules.GetRules("go gin")
	if err != nil {
		t.Fatal(err)
	}
	files := zipFiles(t, mustGenerate(t, NewTemplate(sampleData(rule), rule)))
	for _, scriptName := range []string{"run.sh", "start_web.sh"} {
		scriptPath := filepath.Join(t.TempDir(), scriptName)
		if err := os.WriteFile(scriptPath, files["dingkai/demo/bin/"+scriptName], 0o755); err != nil {
			t.Fatal(err)
		}
		if output, err := exec.Command("bash", "-n", scriptPath).CombinedOutput(); err != nil {
			t.Fatalf("%s 语法错误: %v\n%s", scriptName, err, output)
		}
	}
}

func ssoEnvironmentData(name string, data map[string]any, sendMetrics bool) map[string]any {
	environment := make(map[string]any, len(data)+2)
	for key, value := range data {
		switch key {
		case "ProjectName", "SSOProvider", "SSOProtocol":
			continue
		}
		environment[key] = value
	}
	environment["Name"] = name
	environment["Provider"] = data["SSOProvider"]
	environment["Protocol"] = data["SSOProtocol"]
	environment["SendMetrics"] = sendMetrics
	return environment
}

func ssoEnvironmentSampleData(data map[string]any) map[string]any {
	return map[string]any{
		"ProjectName": data["ProjectName"],
		"SSOEnvironments": []any{
			ssoEnvironmentData("local", data, false),
			ssoEnvironmentData("poc", data, true),
		},
	}
}

func ssoSampleData(provider, protocol string) map[string]any {
	return ssoEnvironmentSampleData(map[string]any{
		"ProjectName":                   "dk_test",
		"SSOProvider":                   provider,
		"SSOProtocol":                   protocol,
		"SSOPublicBaseURL":              "https://sso.example.com",
		"SSOCallbackURL":                "https://sso.example.com/api/sso/login",
		"MicrosoftTenantID":             "tenant-id",
		"MicrosoftClientID":             "microsoft-client-id",
		"MicrosoftClientSecret":         "microsoft-client-secret",
		"MicrosoftSAMLSSOURL":           "",
		"MicrosoftSAMLIDPEntityID":      "",
		"OktaOrgURL":                    "https://example.okta.com",
		"OktaOIDCBaseURL":               "https://example.okta.com/oauth2/default/v1",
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
		"SSOEntityID":                   "https://sso.example.com/api/sso/login",
		"SSOAudience":                   "https://sso.example.com/api/sso/login",
		"SAMLCertificate":               "CERTIFICATE",
		"SAMLDecryptEncryptedAssertion": "false",
		"SAMLDecryptionPrivateKey":      "",
	})
}

func ssoVisibleSampleData(provider, protocol string) map[string]any {
	data := map[string]any{
		"ProjectName":      "dk_test",
		"SSOProvider":      provider,
		"SSOProtocol":      protocol,
		"SSOPublicBaseURL": "https://sso.example.com",
		"SSOCallbackURL":   "https://sso.example.com/api/sso/login",
		"SSOEntityID":      "https://sso.example.com/api/sso/login",
		"SSOAudience":      "https://sso.example.com/api/sso/login",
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
			data["OktaOIDCBaseURL"] = "https://example.okta.com/oauth2/default/v1"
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
	case "generic":
		data["GenericAuthorizationURL"] = "https://idp.example.com/oauth2/authorize"
		data["GenericTokenURL"] = "https://idp.example.com/oauth2/token"
		data["GenericUserInfoURL"] = "https://idp.example.com/oauth2/userinfo"
		data["GenericClientID"] = "generic-client-id"
		data["GenericClientSecret"] = "generic-client-secret"
		data["GenericScope"] = "openid profile email"
		data["GenericSubjectClaim"] = "sub"
		data["GenericUsernameClaim"] = "preferred_username"
		data["GenericDisplayNameClaim"] = "name"
		data["GenericEmailClaim"] = "email"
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
	return ssoEnvironmentSampleData(data)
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
		{"generic", "oidc"},
		{"generic", "oauth2"},
		{"wecom", "oauth2"},
		{"feishu", "oauth2"},
		{"qq", "oauth2"},
		{"wechat", "oauth2"},
	}
	for _, combination := range combinations {
		t.Run(combination[0]+"-"+combination[1], func(t *testing.T) {
			files := zipFiles(t, mustGenerate(t, NewTemplate(ssoVisibleSampleData(combination[0], combination[1]), rule)))
			for _, environment := range []string{"local", "poc"} {
				config := string(files["app/src/main/resources/application-"+environment+".yml"])
				if !strings.Contains(config, `provider: "`+combination[0]+`"`) ||
					!strings.Contains(config, `protocol: "`+combination[1]+`"`) {
					t.Fatalf("%s 配置中的 provider/protocol 不正确:\n%s", environment, config)
				}
				if !strings.Contains(config, `callback: "https://sso.example.com/api/sso/login"`) {
					t.Fatalf("%s 配置中的 callback 不正确:\n%s", environment, config)
				}
				for _, provider := range []string{"microsoft", "okta", "google", "generic", "wecom", "feishu", "qq", "wechat"} {
					if provider != combination[0] && strings.Contains(config, "\n  "+provider+":") {
						t.Fatalf("%s 配置包含未选择的 %s 提供商配置:\n%s", environment, provider, config)
					}
				}
			}
		})
	}
}

func TestSSOGenericProviderConfiguration(t *testing.T) {
	rule, err := rules.MaoRules.GetRules("SSO 接入服务")
	if err != nil {
		t.Fatal(err)
	}
	data := ssoVisibleSampleData("generic", "oauth2")
	environments := data["SSOEnvironments"].([]any)
	environment := environments[0].(map[string]any)
	environment["GenericScope"] = "profile email"
	environment["GenericSubjectClaim"] = "data.user.id"
	environment["GenericUsernameClaim"] = "data.user.login"
	environment["GenericDisplayNameClaim"] = "data.user.name"
	environment["GenericEmailClaim"] = "data.user.email"

	files := zipFiles(t, mustGenerate(t, NewTemplate(data, rule)))
	config := string(files["app/src/main/resources/application-local.yml"])
	for _, expected := range []string{
		`provider: "generic"`,
		`protocol: "oauth2"`,
		`client_id: "generic-client-id"`,
		`client_secret: "generic-client-secret"`,
		`authorization_url: "https://idp.example.com/oauth2/authorize"`,
		`token_url: "https://idp.example.com/oauth2/token"`,
		`user_info_url: "https://idp.example.com/oauth2/userinfo"`,
		`scope: "profile email"`,
		`subject_claim: "data.user.id"`,
		`username_claim: "data.user.login"`,
		`display_name_claim: "data.user.name"`,
		`email_claim: "data.user.email"`,
	} {
		if !strings.Contains(config, expected) {
			t.Errorf("通用 OAuth2 配置缺少 %q:\n%s", expected, config)
		}
	}
	if strings.Count(config, "client_secret:") != 1 {
		t.Errorf("通用配置不应生成其他供应商配置:\n%s", config)
	}
}

func TestSSOMultiEnvironmentConfigurations(t *testing.T) {
	rule, err := rules.MaoRules.GetRules("SSO 接入服务")
	if err != nil {
		t.Fatal(err)
	}
	data := ssoVisibleSampleData("microsoft", "oidc")
	environments := data["SSOEnvironments"].([]any)
	local := environments[0].(map[string]any)
	local["SSOCallbackURL"] = "https://local-sso.example.com/api/sso/login"
	local["MicrosoftClientID"] = "local-client-id"
	local["MicrosoftClientSecret"] = "local-client-secret"
	poc := environments[1].(map[string]any)
	poc["SSOCallbackURL"] = "https://poc-sso.example.com/api/sso/login"
	poc["MicrosoftClientID"] = "poc-client-id"
	poc["MicrosoftClientSecret"] = "poc-client-secret"

	files := zipFiles(t, mustGenerate(t, NewTemplate(data, rule)))
	localConfig := string(files["app/src/main/resources/application-local.yml"])
	pocConfig := string(files["app/src/main/resources/application-poc.yml"])

	for _, expected := range []string{
		`callback: "https://local-sso.example.com/api/sso/login"`,
		`client_id: "local-client-id"`,
		`client_secret: "local-client-secret"`,
	} {
		if !strings.Contains(localConfig, expected) {
			t.Errorf("local 环境配置缺少 %q:\n%s", expected, localConfig)
		}
	}
	for _, expected := range []string{
		`callback: "https://poc-sso.example.com/api/sso/login"`,
		`client_id: "poc-client-id"`,
		`client_secret: "poc-client-secret"`,
	} {
		if !strings.Contains(pocConfig, expected) {
			t.Errorf("poc 环境配置缺少 %q:\n%s", expected, pocConfig)
		}
	}
	if strings.Contains(localConfig, "poc-client") || strings.Contains(pocConfig, "local-client") {
		t.Error("local 和 poc 环境凭据发生串用")
	}
}

func TestSSOReadmeFillsPublicBaseURLFromFrontendInput(t *testing.T) {
	rule, err := rules.MaoRules.GetRules("SSO 接入服务")
	if err != nil {
		t.Fatal(err)
	}
	data := ssoVisibleSampleData("microsoft", "oidc")
	environments := data["SSOEnvironments"].([]any)
	publicBaseURL := "https://sso.customer.example.com"
	environments[0].(map[string]any)["SSOPublicBaseURL"] = publicBaseURL

	files := zipFiles(t, mustGenerate(t, NewTemplate(data, rule)))
	readme := string(files["README.md"])
	for _, variable := range []string{"SSO_PUBLIC_BASE_URL", "SENSORS_PUBLIC_BASE_URL"} {
		expected := `export ` + variable + `="` + publicBaseURL + `"`
		if !strings.Contains(readme, expected) {
			t.Errorf("README.md 缺少前端输入值 %q", expected)
		}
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
