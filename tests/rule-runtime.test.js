import assert from 'node:assert/strict';
import test from 'node:test';

await import('../mao/assets/rules/runtime.js');
await import('../mao/assets/rules/dk_data_report_spring_boot_2.runtime.js');
await import('../mao/assets/rules/dk_java_web_spring_boot_2.runtime.js');
await import('../mao/assets/rules/dk_java_web_spring_boot_3.runtime.js');
await import('../mao/assets/rules/dk_java_web_spring_boot_4.runtime.js');
await import('../mao/assets/rules/dk_segment_manager_spring_boot_2.runtime.js');
await import('../mao/assets/rules/dk_segment_manager_spring_boot_3.runtime.js');
await import('../mao/assets/rules/dk_sso.runtime.js');
await import('../mao/assets/rules/dk_webhook.runtime.js');
await import('../mao/assets/rules/dk_data_report_spring_boot_2.process.js');
await import('../mao/assets/rules/dk_java_web_spring_boot_2.process.js');
await import('../mao/assets/rules/dk_java_web_spring_boot_3.process.js');
await import('../mao/assets/rules/dk_java_web_spring_boot_4.process.js');
await import('../mao/assets/rules/dk_segment_manager_spring_boot_2.process.js');
await import('../mao/assets/rules/dk_segment_manager_spring_boot_3.process.js');
await import('../mao/assets/rules/dk_sso.process.js');
await import('../mao/assets/rules/dk_webhook.process.js');
await import('../mao/assets/rules/dk_java_web_spring_boot_2.render.js');
await import('../mao/assets/rules/dk_java_web_spring_boot_3.render.js');
await import('../mao/assets/rules/dk_java_web_spring_boot_4.render.js');
await import('../mao/assets/rules/dk_segment_manager_spring_boot_2.render.js');
await import('../mao/assets/rules/dk_segment_manager_spring_boot_3.render.js');

const ruleRuntime = globalThis.__gendk_rule_runtime;

/**
 * @param {string} ruleFileName
 * @param {object} request
 * @returns {any}
 */
function runHook(ruleFileName, request) {
	return JSON.parse(ruleRuntime.runRender(ruleFileName, JSON.stringify(request)));
}

/**
 * @param {string} ruleFileName
 * @param {Record<string, any>} values
 * @returns {Record<string, any>}
 */
function runProcess(ruleFileName, values) {
	return JSON.parse(
		ruleRuntime.runProcess(ruleFileName, JSON.stringify({ ruleFileName, values, rule: {} }))
	).values;
}

test('Java 规则由 Go 在渲染前生成最终 JDK 字段', () => {
	for (const ruleFileName of [
		'dk_data_report_spring_boot_2',
		'dk_java_web_spring_boot_2',
		'dk_java_web_spring_boot_3',
		'dk_java_web_spring_boot_4',
		'dk_segment_manager_spring_boot_2',
		'dk_segment_manager_spring_boot_3'
	]) {
		const values = runProcess(ruleFileName, { JdkVersion: '21' });
		assert.equal(values.JdkVersion, 'VERSION_21');
		assert.equal(values.JdkVersionNumber, '21');
	}
});

test('Webhook 规则支持 Spring Boot 3/4 与 JDK 17/21 组合', () => {
	const boot3 = runProcess('dk_webhook', { SpringBootVersion: '3', JdkVersion: 'JDK 17' });
	assert.equal(boot3.SpringBootVersion, '3.5.16');
	assert.equal(boot3.SpringBootMajorVersion, '3');
	assert.equal(boot3.JdkVersion, 'VERSION_17');
	assert.equal(boot3.JdkVersionNumber, '17');

	const boot4 = runProcess('dk_webhook', { SpringBootVersion: '4', JdkVersion: 'JDK 21' });
	assert.equal(boot4.SpringBootVersion, '4.2.0');
	assert.equal(boot4.SpringBootMajorVersion, '4');
	assert.equal(boot4.JdkVersion, 'VERSION_21');
	assert.equal(boot4.JdkVersionNumber, '21');

	const invalidCombination = JSON.parse(
		ruleRuntime.runProcess(
			'dk_webhook',
			JSON.stringify({
				ruleFileName: 'dk_webhook',
				values: { SpringBootVersion: '3', JdkVersion: '21' },
				rule: {}
			})
		)
	);
	assert.match(invalidCombination.error, /Spring Boot 3 的 Webhook 模板只支持 JDK 17/);
});

test('SSO 规则根据用户输入动态生成任意环境地址字段', () => {
	const values = runProcess('dk_sso', {
		SSOEnvironments: JSON.stringify([
			{
				name: 'local',
				provider: 'okta',
				protocol: 'oidc',
				publicBaseURL: 'http://localhost:8112/',
				sendMetrics: 'false',
				oktaOrgURL: 'https://local.example.okta.com/',
				oktaOIDCBaseURL: '',
				oktaClientID: 'local-client-id',
				oktaClientSecret: 'local-client-secret'
			},
			{
				name: 'poc',
				provider: 'okta',
				protocol: 'oidc',
				publicBaseURL: 'https://poc-sso.example.com/',
				sendMetrics: 'true',
				oktaOrgURL: 'https://poc.example.okta.com/',
				oktaOIDCBaseURL: '',
				oktaClientID: 'poc-client-id',
				oktaClientSecret: 'poc-client-secret'
			}
		])
	});
	assert.equal(values.SSOEnvironments.length, 2);
	assert.equal(values.SSOEnvironments[0].Name, 'local');
	assert.equal(values.SSOEnvironments[0].SSOCallbackURL, 'http://localhost:8112/api/sso/login');
	assert.equal(
		values.SSOEnvironments[0].OktaOIDCBaseURL,
		'https://local.example.okta.com/oauth2/default/v1'
	);
	assert.equal(values.SSOEnvironments[0].SendMetrics, false);
	assert.equal(values.SSOEnvironments[1].Name, 'poc');
	assert.equal(
		values.SSOEnvironments[1].SSOCallbackURL,
		'https://poc-sso.example.com/api/sso/login'
	);
	assert.equal(
		values.SSOEnvironments[1].OktaOIDCBaseURL,
		'https://poc.example.okta.com/oauth2/default/v1'
	);
	assert.equal(values.SSOEnvironments[1].SendMetrics, true);
});

test('SSO 规则拒绝重复的任意环境名称', () => {
	const result = JSON.parse(
		ruleRuntime.runProcess(
			'dk_sso',
			JSON.stringify({
				ruleFileName: 'dk_sso',
				rule: {},
				values: {
					SSOEnvironments: JSON.stringify([
						{
							name: 'local',
							provider: 'google',
							protocol: 'oidc',
							publicBaseURL: 'https://local.example.com',
							sendMetrics: 'false',
							googleClientID: 'client-id',
							googleClientSecret: 'client-secret'
						},
						{
							name: 'LOCAL',
							provider: 'google',
							protocol: 'oidc',
							publicBaseURL: 'https://local-2.example.com',
							sendMetrics: 'true',
							googleClientID: 'client-id',
							googleClientSecret: 'client-secret'
						}
					])
				}
			})
		)
	);
	assert.match(result.error, /SSO 环境名称 LOCAL 重复/);
});

test('Gradle 依赖由 Go 渲染 Hook 在 build.gradle.kts 原位置生成', () => {
	const content = 'dependencies {\n    // __GENDK_GRADLE_DEPENDENCIES__\n}';
	const values = {
		JdkVersionNumber: { type: 'text', value: '21' },
		Libs: { type: 'text', value: ['Oracle JDBC Driver'] }
	};

	for (const ruleFileName of [
		'dk_java_web_spring_boot_2',
		'dk_java_web_spring_boot_3',
		'dk_java_web_spring_boot_4',
		'dk_segment_manager_spring_boot_2',
		'dk_segment_manager_spring_boot_3'
	]) {
		const result = runHook(ruleFileName, {
			sourcePath: 'build.gradle.kts',
			targetPath: 'build.gradle.kts',
			content,
			values,
			rule: {}
		});
		assert.equal(
			result.content,
			[
				'dependencies {',
				'    implementation("com.oracle.database.jdbc:ojdbc11:23.9.0.25.07")',
				'}'
			].join('\n')
		);
	}
});

test('Go 渲染 Hook 支持内容、路径、跳过、通配符和兜底处理', () => {
	ruleRuntime.registerRender('demo', {
		'build.gradle.kts': (/** @type {any} */ request) => ({
			content: request.content.replace('old', 'new'),
			path: 'renamed.gradle.kts'
		}),
		'**/*.md': (/** @type {any} */ request) => ({ ...request, skip: true })
	});
	const baseRequest = {
		sourcePath: 'build.gradle.kts',
		targetPath: 'build.gradle.kts',
		content: 'old',
		values: {},
		rule: {}
	};

	assert.deepEqual(runHook('demo', baseRequest), {
		content: 'new',
		path: 'renamed.gradle.kts',
		skip: false
	});
	assert.deepEqual(
		runHook('demo', {
			...baseRequest,
			sourcePath: 'docs/nested/README.md',
			targetPath: 'docs/nested/README.md'
		}),
		{
			content: 'old',
			path: 'docs/nested/README.md',
			skip: true
		}
	);
	assert.deepEqual(runHook('missing', baseRequest), {
		content: 'old',
		path: 'build.gradle.kts',
		skip: false
	});
});

test('没有匹配的规则 Hook 时保持文件内容不变', () => {
	assert.deepEqual(
		runHook('dk_go_web', {
			sourcePath: 'main.go',
			targetPath: 'main.go',
			content: 'package main',
			values: {},
			rule: {}
		}),
		{
			content: 'package main',
			path: 'main.go',
			skip: false
		}
	);
});
