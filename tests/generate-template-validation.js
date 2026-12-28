import { spawnSync } from 'node:child_process';
import {
	existsSync,
	mkdirSync,
	readFileSync,
	readdirSync,
	rmSync,
	statSync,
	writeFileSync
} from 'node:fs';
import { join } from 'node:path';

import Go from '../src/lib/wsam/wasm_exec.js';

const rulesDirectory = new URL('../mao/assets/rules/', import.meta.url);
const wasmPath = new URL('../static/wasm/app.wasm', import.meta.url);
const outputDirectory = '/tmp/gendk-template-validation';

const ruleFiles = readdirSync(rulesDirectory)
	.filter((fileName) => fileName.endsWith('.json'))
	.sort();
const rules = new Map(
	ruleFiles.map((fileName) => [
		fileName.replace(/\.json$/, ''),
		JSON.parse(readFileSync(new URL(fileName, rulesDirectory), 'utf8'))
	])
);
const springBanner = readFileSync(
	new URL('../mao/assets/template/dk_webhook/app/src/main/resources/banner.txt', import.meta.url)
);
const springBannerPaths = new Map([
	['dk_data_report_spring_boot_2', 'app/src/main/resources/banner.txt'],
	['dk_java_web_spring_boot_2', 'src/main/resources/banner.txt'],
	['dk_java_web_spring_boot_3', 'src/main/resources/banner.txt'],
	['dk_java_web_spring_boot_4', 'src/main/resources/banner.txt'],
	['dk_segment_manager_spring_boot_2', 'src/main/resources/banner.txt'],
	['dk_segment_manager_spring_boot_3', 'src/main/resources/banner.txt'],
	['dk_sso', 'app/src/main/resources/banner.txt'],
	['dk_webhook', 'app/src/main/resources/banner.txt']
]);

function text(value) {
	return { type: 'text', value };
}

function baseValues(caseName) {
	return {
		ProjectName: `dk_validation_${caseName.replaceAll('-', '_')}`,
		ModuleName: 'demo',
		ServerPort: '9750',
		EnableNginx: 'true'
	};
}

function javaValues(caseName, jdkVersion) {
	return {
		...baseValues(caseName),
		JdkVersion: jdkVersion,
		Libs: ['MySQL Connector/J', 'Microsoft JDBC Driver For SQL Server', 'Oracle JDBC Driver']
	};
}

function webhookValues(caseName, springBootVersion, jdkVersion) {
	return {
		ProjectName: `dk_validation_${caseName.replaceAll('-', '_')}`,
		ModuleName: 'demo',
		ServerPort: '9750',
		SpringBootVersion: springBootVersion,
		JdkVersion: jdkVersion
	};
}

function segmentValues(caseName, jdkVersion) {
	return {
		ProjectName: `dk_validation_${caseName.replaceAll('-', '_')}`,
		ModuleName: 'demo',
		JdkVersion: jdkVersion,
		Libs: ['MySQL Connector/J', 'Microsoft JDBC Driver For SQL Server', 'Oracle JDBC Driver']
	};
}

function ssoValues(caseName, provider, protocol, extra = {}) {
	const environmentField = (/** @type {string} */ key) => {
		for (const [prefix, replacement] of [
			['WeCom', 'wecom'],
			['WeChat', 'wechat'],
			['Microsoft', 'microsoft'],
			['Google', 'google'],
			['Feishu', 'feishu'],
			['SAML', 'saml'],
			['SSO', 'sso'],
			['QQ', 'qq']
		]) {
			if (key.startsWith(prefix)) {
				return replacement + key.slice(prefix.length);
			}
		}
		return key[0].toLowerCase() + key.slice(1);
	};
	const providerFields = Object.fromEntries(
		Object.entries(extra).map(([key, value]) => [environmentField(key), value])
	);
	const environment = (/** @type {string} */ name, /** @type {string} */ host) => ({
		name,
		provider,
		protocol,
		publicBaseURL: `https://${host}.sso.example.com/`,
		sendMetrics: name === 'local' ? 'false' : 'true',
		...providerFields
	});
	return {
		ProjectName: `dk_validation_${caseName.replaceAll('-', '_')}`,
		SSOEnvironments: JSON.stringify([
			environment('local', 'local'),
			environment('poc', 'poc'),
			environment('staging', 'staging')
		])
	};
}

const cases = [
	{
		name: 'data-report-jdk8',
		ruleFileName: 'dk_data_report_spring_boot_2',
		kind: 'gradle',
		jdkVersion: '8',
		values: {
			ProjectName: 'dk_validation_data_report_jdk8',
			ModuleName: 'demo',
			JdkVersion: '8',
			EnableNginx: 'true'
		}
	},
	{
		name: 'data-report-jdk17',
		ruleFileName: 'dk_data_report_spring_boot_2',
		kind: 'gradle',
		jdkVersion: '17',
		values: {
			ProjectName: 'dk_validation_data_report_jdk17',
			ModuleName: 'demo',
			JdkVersion: '17',
			EnableNginx: 'true'
		}
	},
	{
		name: 'go-gin',
		ruleFileName: 'dk_go_web',
		kind: 'go',
		values: baseValues('go-gin')
	},
	{
		name: 'java2-jdk8',
		ruleFileName: 'dk_java_web_spring_boot_2',
		kind: 'gradle',
		jdkVersion: '8',
		values: javaValues('java2-jdk8', '8')
	},
	{
		name: 'java2-jdk17',
		ruleFileName: 'dk_java_web_spring_boot_2',
		kind: 'gradle',
		jdkVersion: '17',
		values: javaValues('java2-jdk17', '17')
	},
	{
		name: 'java3-jdk17',
		ruleFileName: 'dk_java_web_spring_boot_3',
		kind: 'gradle',
		jdkVersion: '17',
		values: javaValues('java3-jdk17', '17')
	},
	{
		name: 'java4-jdk17',
		ruleFileName: 'dk_java_web_spring_boot_4',
		kind: 'gradle',
		jdkVersion: '17',
		values: javaValues('java4-jdk17', '17')
	},
	{
		name: 'java4-jdk21',
		ruleFileName: 'dk_java_web_spring_boot_4',
		kind: 'gradle',
		jdkVersion: '21',
		values: javaValues('java4-jdk21', '21')
	},
	{
		name: 'segment2-jdk8',
		ruleFileName: 'dk_segment_manager_spring_boot_2',
		kind: 'gradle',
		jdkVersion: '8',
		values: segmentValues('segment2-jdk8', '8')
	},
	{
		name: 'segment2-jdk17',
		ruleFileName: 'dk_segment_manager_spring_boot_2',
		kind: 'gradle',
		jdkVersion: '17',
		values: segmentValues('segment2-jdk17', '17')
	},
	{
		name: 'segment3-jdk17',
		ruleFileName: 'dk_segment_manager_spring_boot_3',
		kind: 'gradle',
		jdkVersion: '17',
		values: segmentValues('segment3-jdk17', '17')
	},
	{
		name: 'segment-plugin',
		ruleFileName: 'dk_segment_plugin',
		kind: 'maven',
		values: {
			ProjectName: 'dk_validation_segment_plugin',
			PluginCName: '验证分群推送插件',
			PluginName: 'segment-plugin-validation',
			WebServerUrl: 'http://localhost:8107/api/demo/acceptMessage'
		}
	},
	{
		name: 'webhook-boot3-jdk17',
		ruleFileName: 'dk_webhook',
		kind: 'gradle',
		jdkVersion: '17',
		springBootVersion: '3.5.16',
		webhook: true,
		values: webhookValues('webhook-boot3-jdk17', '3', '17')
	},
	{
		name: 'webhook-boot4-jdk17',
		ruleFileName: 'dk_webhook',
		kind: 'gradle',
		jdkVersion: '17',
		springBootVersion: '4.2.0',
		webhook: true,
		values: webhookValues('webhook-boot4-jdk17', '4', '17')
	},
	{
		name: 'webhook-boot4-jdk21',
		ruleFileName: 'dk_webhook',
		kind: 'gradle',
		jdkVersion: '21',
		springBootVersion: '4.2.0',
		webhook: true,
		values: webhookValues('webhook-boot4-jdk21', '4', '21')
	},
	{
		name: 'sso-microsoft-oidc',
		ruleFileName: 'dk_sso',
		kind: 'gradle',
		jdkVersion: '17',
		values: ssoValues('sso-microsoft-oidc', 'microsoft', 'oidc', {
			MicrosoftTenantID: 'tenant-id',
			MicrosoftClientID: 'microsoft-client-id',
			MicrosoftClientSecret: 'microsoft-client-secret'
		})
	},
	{
		name: 'sso-microsoft-saml2',
		ruleFileName: 'dk_sso',
		kind: 'gradle',
		jdkVersion: '17',
		values: ssoValues('sso-microsoft-saml2', 'microsoft', 'saml2', {
			MicrosoftTenantID: 'tenant-id',
			MicrosoftSAMLSSOURL: '',
			MicrosoftSAMLIDPEntityID: '',
			SSOEntityID: '',
			SSOAudience: '',
			SAMLCertificate: 'CERTIFICATE',
			SAMLDecryptEncryptedAssertion: 'false'
		})
	},
	{
		name: 'sso-okta-oidc',
		ruleFileName: 'dk_sso',
		kind: 'gradle',
		jdkVersion: '17',
		values: ssoValues('sso-okta-oidc', 'okta', 'oidc', {
			OktaOrgURL: 'https://example.okta.com/',
			OktaOIDCBaseURL: '',
			OktaClientID: 'okta-client-id',
			OktaClientSecret: 'okta-client-secret'
		})
	},
	{
		name: 'sso-okta-saml2',
		ruleFileName: 'dk_sso',
		kind: 'gradle',
		jdkVersion: '17',
		values: ssoValues('sso-okta-saml2', 'okta', 'saml2', {
			OktaSAMLSSOURL: 'https://example.okta.com/app/sso',
			OktaSAMLIDPEntityID: 'okta-idp-entity-id',
			SSOEntityID: '',
			SSOAudience: '',
			SAMLCertificate: 'CERTIFICATE',
			SAMLDecryptEncryptedAssertion: 'false'
		})
	},
	{
		name: 'sso-google-oidc',
		ruleFileName: 'dk_sso',
		kind: 'gradle',
		jdkVersion: '17',
		values: ssoValues('sso-google-oidc', 'google', 'oidc', {
			GoogleClientID: 'google-client-id',
			GoogleClientSecret: 'google-client-secret'
		})
	},
	{
		name: 'sso-generic-oidc',
		ruleFileName: 'dk_sso',
		kind: 'gradle',
		jdkVersion: '17',
		values: ssoValues('sso-generic-oidc', 'generic', 'oidc', {
			GenericAuthorizationURL: 'https://idp.example.com/oauth2/authorize',
			GenericTokenURL: 'https://idp.example.com/oauth2/token',
			GenericUserInfoURL: 'https://idp.example.com/oauth2/userinfo',
			GenericClientID: 'generic-oidc-client',
			GenericClientSecret: 'generic-oidc-secret'
		})
	},
	{
		name: 'sso-generic-oauth2',
		ruleFileName: 'dk_sso',
		kind: 'gradle',
		jdkVersion: '17',
		values: ssoValues('sso-generic-oauth2', 'generic', 'oauth2', {
			GenericAuthorizationURL: 'https://idp.example.com/oauth2/authorize',
			GenericTokenURL: 'https://idp.example.com/oauth2/token',
			GenericUserInfoURL: 'https://idp.example.com/api/userinfo',
			GenericClientID: 'generic-oauth2-client',
			GenericClientSecret: 'generic-oauth2-secret',
			GenericScope: 'profile email',
			GenericSubjectClaim: 'data.user.id',
			GenericUsernameClaim: 'data.user.login',
			GenericDisplayNameClaim: 'data.user.name',
			GenericEmailClaim: 'data.user.email'
		})
	},
	{
		name: 'sso-wecom-web',
		ruleFileName: 'dk_sso',
		kind: 'gradle',
		jdkVersion: '17',
		values: ssoValues('sso-wecom-web', 'wecom', 'oauth2', {
			WeComCorpID: 'wecom-corp-id',
			WeComAgentID: 'wecom-agent-id',
			WeComCorpSecret: 'wecom-corp-secret',
			WeComAuthorizationMode: 'web'
		})
	},
	{
		name: 'sso-wecom-qr',
		ruleFileName: 'dk_sso',
		kind: 'gradle',
		jdkVersion: '17',
		values: ssoValues('sso-wecom-qr', 'wecom', 'oauth2', {
			WeComCorpID: 'wecom-corp-id',
			WeComAgentID: 'wecom-agent-id',
			WeComCorpSecret: 'wecom-corp-secret',
			WeComAuthorizationMode: 'qr'
		})
	},
	{
		name: 'sso-feishu-oauth2',
		ruleFileName: 'dk_sso',
		kind: 'gradle',
		jdkVersion: '17',
		values: ssoValues('sso-feishu-oauth2', 'feishu', 'oauth2', {
			FeishuAppID: 'feishu-app-id',
			FeishuAppSecret: 'feishu-app-secret',
			FeishuUsernameAttribute: 'user_id'
		})
	},
	{
		name: 'sso-qq-oauth2',
		ruleFileName: 'dk_sso',
		kind: 'gradle',
		jdkVersion: '17',
		values: ssoValues('sso-qq-oauth2', 'qq', 'oauth2', {
			QQAppID: 'qq-app-id',
			QQAppKey: 'qq-app-key',
			QQUsernameAttribute: 'openid'
		})
	},
	{
		name: 'sso-wechat-oauth2',
		ruleFileName: 'dk_sso',
		kind: 'gradle',
		jdkVersion: '17',
		values: ssoValues('sso-wechat-oauth2', 'wechat', 'oauth2', {
			WeChatAppID: 'wechat-app-id',
			WeChatAppSecret: 'wechat-app-secret',
			WeChatUsernameAttribute: 'openid'
		})
	},
	{
		name: 'sso-nginx-cookie',
		ruleFileName: 'dk_sso_cros_change_cookie_nginx',
		kind: 'static',
		values: {
			ProjectName: 'dk_validation_sso_nginx_cookie',
			Redirect: 'redirect'
		}
	}
];

function wrapValues(values) {
	return Object.fromEntries(
		Object.entries(values).map(([key, value]) => [
			key,
			Array.isArray(value) ? text([...value]) : text(String(value))
		])
	);
}

function validateSsoProject(caseName, projectDirectory, files) {
	const requiredFiles = [
		'.gitignore',
		'app/src/main/resources/application-local.yml',
		'app/src/main/resources/application-poc.yml',
		'app/src/main/resources/application-staging.yml',
		'ssocommon/src/main/java/com/sensorsdata/analytics/sso/metrics/SsoBizMetrics.java',
		'ssocommon/src/main/java/com/sensorsdata/analytics/sso/metrics/HostsFileResolver.java',
		'ssocommon/src/main/java/com/sensorsdata/analytics/sso/metrics/MultiNodePushgatewayExporter.java',
		'ssocommon/src/main/java/com/sensorsdata/analytics/sso/metrics/SsoMetricsPushProperties.java',
		'ssocommon/src/main/resources/application-ssocommon.yml',
		'ssocommon/src/main/resources/monitoring/rules/dk-sso.rules.yml',
		'ssocommon/src/main/resources/monitoring/grafana/dk-sso-overview.json',
		'ssocommon/docs/SSO-Prometheus监控接入.md'
	];
	for (const fileName of requiredFiles) {
		if (!files.includes(fileName)) {
			throw new Error(`${caseName}: SSO 监控文件缺失: ${fileName}`);
		}
	}
	if (
		files.includes('app/src/main/resources/application-environment.yml.tpl') ||
		files.includes('app/src/main/resources/application-dev.yml') ||
		files.includes('app/src/main/resources/application-prod.yml')
	) {
		throw new Error(`${caseName}: SSO 模板生成了固定或不完整的配置文件`);
	}

	const localConfig = readFileSync(
		join(projectDirectory, 'app/src/main/resources/application-local.yml'),
		'utf8'
	);
	const pocConfig = readFileSync(
		join(projectDirectory, 'app/src/main/resources/application-poc.yml'),
		'utf8'
	);
	const stagingConfig = readFileSync(
		join(projectDirectory, 'app/src/main/resources/application-staging.yml'),
		'utf8'
	);
	if (!localConfig.includes('callback: "https://local.sso.example.com/api/sso/login"')) {
		throw new Error(`${caseName}: application-local.yml 没有使用 local 环境回调地址`);
	}
	if (!pocConfig.includes('callback: "https://poc.sso.example.com/api/sso/login"')) {
		throw new Error(`${caseName}: application-poc.yml 没有使用 poc 环境回调地址`);
	}
	if (!stagingConfig.includes('callback: "https://staging.sso.example.com/api/sso/login"')) {
		throw new Error(`${caseName}: application-staging.yml 没有使用 staging 环境回调地址`);
	}
	if (
		!pocConfig.includes('send_metrics: "${SEND_METRICS:true}"') ||
		!stagingConfig.includes('send_metrics: "${SEND_METRICS:true}"') ||
		localConfig.includes('send_metrics:')
	) {
		throw new Error(`${caseName}: SSO 环境监控开关没有按环境生成`);
	}

	const gitignore = readFileSync(join(projectDirectory, '.gitignore'), 'utf8');
	for (const expected of ['build/', '.gradle', '*.log', 'dingkai/*.tar', 'dingkai/azul17']) {
		if (!gitignore.includes(expected)) {
			throw new Error(`${caseName}: SSO .gitignore 缺少 ${expected}`);
		}
	}

	const monitorConfig = readFileSync(
		join(projectDirectory, 'ssocommon/src/main/resources/application-ssocommon.yml'),
		'utf8'
	);
	for (const expected of [
		'sdd_sso_biz_exception_count: true',
		'dingkai_product_component: dk_sso',
		'module_role: sso',
		'push-rate: 15s',
		'hosts-file:',
		'port: 8315',
		'enabled: false'
	]) {
		if (!monitorConfig.includes(expected)) {
			throw new Error(`${caseName}: SSO 监控配置缺少 ${expected}`);
		}
	}

	const dashboard = JSON.parse(
		readFileSync(
			join(
				projectDirectory,
				'ssocommon/src/main/resources/monitoring/grafana/dk-sso-overview.json'
			),
			'utf8'
		)
	);
	if (dashboard.title !== '定开 SSO 监控' || !Array.isArray(dashboard.panels)) {
		throw new Error(`${caseName}: SSO Grafana 看板无效`);
	}
	for (const obsolete of [
		'ApplicationStartListener.java',
		'ListenerConfig.java',
		'SsoMetricsUtil.java'
	]) {
		if (files.some((fileName) => fileName.endsWith(obsolete))) {
			throw new Error(`${caseName}: SSO 模板仍包含废弃文件 ${obsolete}`);
		}
	}
}

function validateJdkModule(caseName, projectDirectory, jdkVersion) {
	const componentPath =
		'dingkai/construction_blueprint/blueprint_2_1/declarative_desc/dk_product_component.yaml.j2';
	const component = readFileSync(join(projectDirectory, componentPath), 'utf8');
	const moduleName = jdkVersion === '17' || jdkVersion === '21' ? `azul${jdkVersion}` : undefined;

	if (!moduleName) {
		if (/^\s+azul\d+:/m.test(component)) {
			throw new Error(`${caseName}: JDK 8 不应声明 JRE 模块`);
		}
		return;
	}

	const modulePattern = new RegExp(`^    ${moduleName}:\\n      simple_module: True$`, 'm');
	if (!modulePattern.test(component)) {
		throw new Error(`${caseName}: 蓝图缺少 JRE 模块 ${moduleName}`);
	}
}

function validateWebhookProject(testCase, projectDirectory, files) {
	const caseName = testCase.name;
	const projectName = testCase.values.ProjectName;
	const jdkVersion = testCase.jdkVersion;
	const springBootVersion = testCase.springBootVersion;
	const requiredFiles = [
		'.gitignore',
		'app/build.gradle.kts',
		'app/src/main/java/com/sensorsdata/processor/WebhookProcessor.java',
		'webhook/build.gradle.kts',
		'app/src/main/resources/application.yaml',
		'dingkai/demo/bin/run.sh',
		'dingkai/demo/bin/start_web.sh',
		'dingkai/construction_blueprint/blueprint_2_1/config.yaml',
		'dingkai/construction_blueprint/blueprint_2_1/declarative_desc/dk_product_component.yaml.j2',
		`dingkai/construction_blueprint/blueprint_2_1/data/template/nginx/dingkai_${projectName}-api-backend-conf.j2`,
		`dingkai/construction_blueprint/blueprint_2_1/data/template/nginx/dingkai_${projectName}-nginx-conf.j2`,
		`dingkai/construction_blueprint/blueprint_2_1/data/template/nginx/dingkai_${projectName}.py`
	];
	for (const fileName of requiredFiles) {
		if (!files.includes(fileName)) {
			throw new Error(`${caseName}: Webhook 文件缺失: ${fileName}`);
		}
	}
	for (const fileName of files) {
		if (
			fileName.includes('/build/') ||
			fileName.includes('/.gradle/') ||
			fileName.startsWith('appserver/') ||
			/\.(tar|gz|log|docx)$/.test(fileName)
		) {
			throw new Error(`${caseName}: Webhook 模板包含构建产物: ${fileName}`);
		}
		if (fileName.endsWith('.jar') && fileName !== 'gradle/wrapper/gradle-wrapper.jar') {
			throw new Error(`${caseName}: Webhook 模板包含 JAR: ${fileName}`);
		}
	}

	const appConfig = readFileSync(
		join(projectDirectory, 'app/src/main/resources/application.yaml'),
		'utf8'
	);
	const buildScript = readFileSync(join(projectDirectory, 'app/build.gradle.kts'), 'utf8');
	const versions = readFileSync(join(projectDirectory, 'gradle/libs.versions.toml'), 'utf8');
	const settings = readFileSync(join(projectDirectory, 'settings.gradle.kts'), 'utf8');
	const gitignore = readFileSync(join(projectDirectory, '.gitignore'), 'utf8');
	const component = readFileSync(
		join(
			projectDirectory,
			'dingkai/construction_blueprint/blueprint_2_1/declarative_desc/dk_product_component.yaml.j2'
		),
		'utf8'
	);
	for (const [fileName, content] of [
		['application.yaml', appConfig],
		['app/build.gradle.kts', buildScript],
		['gradle/libs.versions.toml', versions]
	]) {
		if (/宝兰德|\bbes\b/i.test(content)) {
			throw new Error(`${caseName}: ${fileName} 仍包含宝兰德 BES 配置`);
		}
		if (/springKafka|rxJava3|mybatis|mysql/i.test(content)) {
			throw new Error(`${caseName}: ${fileName} 仍包含项目业务依赖`);
		}
	}
	if (!appConfig.includes('port: 9750') || !appConfig.includes('name: demo')) {
		throw new Error(`${caseName}: 端口或模块名称未写入 application.yaml`);
	}
	if (!settings.includes('rootProject.name = "demo"')) {
		throw new Error(`${caseName}: settings.gradle.kts 项目名称未替换`);
	}
	if (!component.includes(`name: ${projectName}`) || !component.includes(`azul${jdkVersion}:`)) {
		throw new Error(`${caseName}: 产品组件蓝图变量未替换`);
	}
	if (!versions.includes(`springBoot = "${springBootVersion}"`)) {
		throw new Error(`${caseName}: Spring Boot 版本未写入版本目录`);
	}
	if (springBootVersion.startsWith('4')) {
		if (!buildScript.includes('org.springframework.boot:spring-boot-starter-webmvc')) {
			throw new Error(`${caseName}: Spring Boot 4 缺少 spring-boot-starter-webmvc`);
		}
	} else if (!buildScript.includes('libs.springBootStarterWeb')) {
		throw new Error(`${caseName}: Spring Boot 3 缺少 springBootStarterWeb`);
	}
	const runScript = readFileSync(join(projectDirectory, 'dingkai/demo/bin/run.sh'), 'utf8');
	if (
		!runScript.includes(`required_java_version=${jdkVersion}`) ||
		!runScript.includes(`azul${jdkVersion}`)
	) {
		throw new Error(`${caseName}: 启动脚本 JDK 版本不正确`);
	}
	const nginxLocation = readFileSync(
		join(
			projectDirectory,
			`dingkai/construction_blueprint/blueprint_2_1/data/template/nginx/dingkai_${projectName}-nginx-conf.j2`
		),
		'utf8'
	);
	if (
		!nginxLocation.includes('location ^~ /api/demo/webhook') ||
		!nginxLocation.includes('proxy_pass http://demo/demo')
	) {
		throw new Error(`${caseName}: Webhook nginx 配置未正确渲染`);
	}
	if (!gitignore.includes('build/') || !gitignore.includes('dingkai/azul17')) {
		throw new Error(`${caseName}: .gitignore 缺少构建产物规则`);
	}
}

async function waitForGlobal(name) {
	for (let attempt = 0; attempt < 100; attempt++) {
		if (typeof globalThis[name] === 'function') {
			return;
		}
		await new Promise((resolve) => setTimeout(resolve, 10));
	}
	throw new Error(`WASM 未注册全局函数 ${name}`);
}

if (existsSync(outputDirectory)) {
	rmSync(outputDirectory, { recursive: true, force: true });
}
mkdirSync(outputDirectory, { recursive: true });

const go = new Go();
const wasm = readFileSync(wasmPath);
const { instance } = await WebAssembly.instantiate(wasm, go.importObject);
void go.run(instance);
await waitForGlobal('genZip');

const originalLog = console.log;
const originalError = console.error;
console.log = () => {};
console.error = () => {};

const manifest = [];
try {
	for (const testCase of cases) {
		const rule = rules.get(testCase.ruleFileName);
		if (!rule) {
			throw new Error(`规则不存在: ${testCase.ruleFileName}`);
		}
		const response = JSON.parse(
			globalThis.genZip(
				JSON.stringify({
					name: rule.name,
					data: wrapValues(testCase.values)
				})
			)
		);
		if (response.error) {
			throw new Error(`${testCase.name}: ${response.error}`);
		}
		const caseDirectory = join(outputDirectory, testCase.name);
		mkdirSync(caseDirectory, { recursive: true });
		const zipPath = join(caseDirectory, response.fileName);
		writeFileSync(zipPath, Buffer.from(response.data, 'base64'));
		const list = spawnSync('unzip', ['-Z1', zipPath], { encoding: 'utf8' });
		if (list.status !== 0) {
			throw new Error(`${testCase.name}: 无法读取 ZIP: ${list.stderr}`);
		}
		const files = list.stdout.trim().split('\n').filter(Boolean);
		const projectDirectory = join(caseDirectory, 'project');
		mkdirSync(projectDirectory, { recursive: true });
		const extract = spawnSync('unzip', ['-q', zipPath, '-d', projectDirectory], {
			encoding: 'utf8'
		});
		if (extract.status !== 0) {
			throw new Error(`${testCase.name}: 无法解压 ZIP: ${extract.stderr}`);
		}
		for (const fileName of files) {
			if (fileName.endsWith('/')) {
				continue;
			}
			const mode = statSync(join(projectDirectory, fileName)).mode;
			if ((mode & 0o200) === 0) {
				throw new Error(`${testCase.name}: 生成文件不可写: ${fileName}`);
			}
			const baseName = fileName.split('/').at(-1);
			if ((baseName === 'gradlew' || /\.(sh|py)$/.test(baseName)) && (mode & 0o100) === 0) {
				throw new Error(`${testCase.name}: 可执行脚本缺少执行权限: ${fileName}`);
			}
		}
		const springBannerPath = springBannerPaths.get(testCase.ruleFileName);
		if (springBannerPath) {
			const actualBanner = readFileSync(join(projectDirectory, springBannerPath));
			if (!actualBanner.equals(springBanner)) {
				throw new Error(`${testCase.name}: banner.txt 与其他 Spring 模板不一致`);
			}
		}
		if (testCase.ruleFileName === 'dk_sso') {
			validateSsoProject(testCase.name, projectDirectory, files);
		}
		if (testCase.webhook) {
			validateWebhookProject(testCase, projectDirectory, files);
		}
		if (testCase.kind === 'gradle') {
			validateJdkModule(testCase.name, projectDirectory, testCase.jdkVersion);
		}
		manifest.push({
			...testCase,
			fileName: response.fileName,
			zipPath,
			projectDirectory,
			files
		});
	}
} finally {
	console.log = originalLog;
	console.error = originalError;
}

writeFileSync(join(outputDirectory, 'manifest.json'), `${JSON.stringify(manifest, null, 2)}\n`);
console.log(`已生成 ${manifest.length} 个验证项目: ${outputDirectory}`);
