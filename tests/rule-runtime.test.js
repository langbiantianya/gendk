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

test('SSO 规则支持不绑定供应商的通用 OIDC/OAuth2 配置', () => {
	const values = runProcess('dk_sso', {
		SSOEnvironments: JSON.stringify([
			{
				name: 'oidc',
				provider: 'generic',
				protocol: 'oidc',
				publicBaseURL: 'https://sso.example.com',
				genericAuthorizationURL: 'https://idp.example.com/authorize',
				genericTokenURL: 'https://idp.example.com/token',
				genericUserInfoURL: 'https://idp.example.com/userinfo',
				genericClientID: 'oidc-client',
				genericClientSecret: 'oidc-secret'
			},
			{
				name: 'oauth2',
				provider: 'generic',
				protocol: 'oauth2',
				publicBaseURL: 'https://sso.example.com',
				genericAuthorizationURL: 'https://idp.example.com/authorize',
				genericTokenURL: 'https://idp.example.com/token',
				genericUserInfoURL: 'https://idp.example.com/userinfo',
				genericClientID: 'oauth2-client',
				genericClientSecret: 'oauth2-secret',
				genericScope: 'profile email',
				genericSubjectClaim: 'data.user.id',
				genericUsernameClaim: 'data.user.login',
				genericDisplayNameClaim: 'data.user.name',
				genericEmailClaim: 'data.user.email'
			}
		])
	});
	assert.equal(values.SSOEnvironments[0].Provider, 'generic');
	assert.equal(values.SSOEnvironments[0].Protocol, 'oidc');
	assert.equal(values.SSOEnvironments[0].GenericScope, 'openid profile email');
	assert.equal(values.SSOEnvironments[0].GenericSubjectClaim, 'sub');
	assert.equal(values.SSOEnvironments[0].GenericUsernameClaim, 'preferred_username');
	assert.equal(values.SSOEnvironments[0].GenericDisplayNameClaim, 'name');
	assert.equal(values.SSOEnvironments[0].GenericEmailClaim, 'email');
	assert.equal(values.SSOEnvironments[1].Protocol, 'oauth2');
	assert.equal(values.SSOEnvironments[1].GenericScope, 'profile email');
	assert.equal(values.SSOEnvironments[1].GenericUsernameClaim, 'data.user.login');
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
				'    implementation("com.oracle.database.jdbc:ojdbc11:23.26.4.0.0")',
				'}'
			].join('\n')
		);
	}
});

test('Gradle 可选依赖按 Spring Boot 与 JDK 选择最高兼容稳定版本', () => {
	const sharedDependencies = {
		'Apache Commons IO': 'commons-io:commons-io:2.22.0',
		'Spring Boot Starter JDBC': 'org.springframework.boot:spring-boot-starter-jdbc',
		'Spring Boot Starter Data JPA': 'org.springframework.boot:spring-boot-starter-data-jpa',
		'Java ORM Bee': 'org.teasoft:bee-all:3.0.0',
		'MySQL Connector/J': 'com.mysql:mysql-connector-j:26.10.0',
		'PostgreSQL JDBC Driver': 'org.postgresql:postgresql:42.7.15'
	};
	const webDependencies = {
		'Hutool All': 'cn.hutool:hutool-all:5.8.48',
		'Apache Commons Lang': 'org.apache.commons:commons-lang3:3.22.0',
		'Apache Commons Codec': 'commons-codec:commons-codec:1.23.0'
	};
	const bootDependencies = {
		2: {
			OkHttp: 'com.squareup.okhttp3:okhttp:4.12.1',
			MyBatis: 'org.mybatis.spring.boot:mybatis-spring-boot-starter:2.3.2',
			'MyBatis Plus': 'com.baomidou:mybatis-plus-boot-starter:3.5.19'
		},
		3: {
			OkHttp: 'com.squareup.okhttp3:okhttp:5.5.1',
			MyBatis: 'org.mybatis.spring.boot:mybatis-spring-boot-starter:3.0.5',
			'MyBatis Plus': 'com.baomidou:mybatis-plus-spring-boot3-starter:3.5.19'
		},
		4: {
			OkHttp: 'com.squareup.okhttp3:okhttp:5.5.1',
			MyBatis: 'org.mybatis.spring.boot:mybatis-spring-boot-starter:4.1.0',
			'MyBatis Plus': 'com.baomidou:mybatis-plus-spring-boot4-starter:3.5.19'
		}
	};
	const jdkDependencies = {
		8: {
			'Hive JDBC': 'org.apache.hive:hive-jdbc:4.0.1',
			'Microsoft JDBC Driver For SQL Server': 'com.microsoft.sqlserver:mssql-jdbc:13.6.3.jre8',
			'Oracle JDBC Driver': 'com.oracle.database.jdbc:ojdbc8:23.26.4.0.0'
		},
		17: {
			'Hive JDBC': 'org.apache.hive:hive-jdbc:4.1.0',
			'Microsoft JDBC Driver For SQL Server': 'com.microsoft.sqlserver:mssql-jdbc:13.6.3.jre11',
			'Oracle JDBC Driver': 'com.oracle.database.jdbc:ojdbc11:23.26.4.0.0'
		},
		21: {
			'Hive JDBC': 'org.apache.hive:hive-jdbc:4.2.1',
			'Microsoft JDBC Driver For SQL Server': 'com.microsoft.sqlserver:mssql-jdbc:13.6.3.jre11',
			'Oracle JDBC Driver': 'com.oracle.database.jdbc:ojdbc11:23.26.4.0.0'
		}
	};
	const scenarios = [
		{
			rules: ['dk_java_web_spring_boot_2', 'dk_segment_manager_spring_boot_2'],
			bootMajor: 2,
			jdkVersion: '8'
		},
		{
			rules: ['dk_java_web_spring_boot_2', 'dk_segment_manager_spring_boot_2'],
			bootMajor: 2,
			jdkVersion: '17'
		},
		{
			rules: ['dk_java_web_spring_boot_3', 'dk_segment_manager_spring_boot_3'],
			bootMajor: 3,
			jdkVersion: '17'
		},
		{ rules: ['dk_java_web_spring_boot_4'], bootMajor: 4, jdkVersion: '17' },
		{ rules: ['dk_java_web_spring_boot_4'], bootMajor: 4, jdkVersion: '21' }
	];
	const content = 'dependencies {\n    // __GENDK_GRADLE_DEPENDENCIES__\n}';

	for (const { rules, bootMajor, jdkVersion } of scenarios) {
		for (const ruleFileName of rules) {
			const isWebRule = ruleFileName.startsWith('dk_java_web_');
			const expected = {
				...sharedDependencies,
				...bootDependencies[bootMajor],
				...jdkDependencies[jdkVersion],
				...(isWebRule ? webDependencies : {})
			};
			for (const [name, coordinate] of Object.entries(expected)) {
				const result = runHook(ruleFileName, {
					sourcePath: 'build.gradle.kts',
					targetPath: 'build.gradle.kts',
					content,
					values: {
						JdkVersionNumber: { type: 'text', value: jdkVersion },
						Libs: { type: 'text', value: [name] }
					},
					rule: {}
				});
				assert.equal(
					result.content,
					['dependencies {', `    implementation("${coordinate}")`, '}'].join('\n'),
					`${ruleFileName} JDK ${jdkVersion} 的 ${name} 版本不符合预期`
				);
			}
		}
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
