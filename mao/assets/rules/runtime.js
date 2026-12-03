(() => {
	const globalScope = globalThis;
	if (globalScope.__gendk_rule_runtime) {
		return;
	}

	const processModules = Object.create(null);
	const renderModules = Object.create(null);
	const JDK8_DEPENDENCIES = {
		'Hutool All': 'cn.hutool:hutool-all:5.8.40',
		'Apache Commons IO': 'commons-io:commons-io:2.20.0',
		'Apache Commons Lang': 'org.apache.commons:commons-lang3:3.19.0',
		'Apache Commons Codec': 'commons-codec:commons-codec:1.19.0',
		OkHttp: 'com.squareup.okhttp3:okhttp:4.12.0',
		'Spring Boot Starter JDBC': 'org.springframework.boot:spring-boot-starter-jdbc',
		'Spring Boot Starter Data JPA': 'org.springframework.boot:spring-boot-starter-data-jpa',
		MyBatis: 'org.mybatis.spring.boot:mybatis-spring-boot-starter:3.0.5',
		'MyBatis Plus': 'com.baomidou:mybatis-plus-boot-starter:3.5.14',
		'Java ORM Bee': 'org.teasoft:bee-all:2.5.2',
		'Hive JDBC': 'org.apache.hive:hive-jdbc:4.1.0',
		'MySQL Connector/J': 'com.mysql:mysql-connector-j:8.4.0',
		'Microsoft JDBC Driver For SQL Server': 'com.microsoft.sqlserver:mssql-jdbc:12.10.0.jre8',
		'PostgreSQL JDBC Driver': 'org.postgresql:postgresql:42.7.6',
		'Oracle JDBC Driver': 'com.oracle.database.jdbc:ojdbc8:23.9.0.25.07'
	};
	const MODERN_DEPENDENCIES = {
		...JDK8_DEPENDENCIES,
		'Microsoft JDBC Driver For SQL Server': 'com.microsoft.sqlserver:mssql-jdbc:12.10.0.jre11',
		'Oracle JDBC Driver': 'com.oracle.database.jdbc:ojdbc11:23.9.0.25.07'
	};
	const GRADLE_DEPENDENCIES_MARKER = '// __GENDK_GRADLE_DEPENDENCIES__';

	function isFormValue(value) {
		return (
			typeof value === 'object' &&
			value !== null &&
			!Array.isArray(value) &&
			'type' in value &&
			'value' in value
		);
	}

	function unwrapValue(value) {
		return isFormValue(value) ? value.value : value;
	}

	function fieldText(value) {
		const unwrapped = unwrapValue(value);
		return unwrapped === null || unwrapped === undefined ? '' : String(unwrapped);
	}

	function normalizeJavaVersion(jdkVersion) {
		const normalized = fieldText(jdkVersion).trim().toUpperCase();
		if (['21', 'JDK 21', 'VERSION_21'].includes(normalized)) {
			return 'VERSION_21';
		}
		if (['17', 'JDK 17', 'VERSION_17'].includes(normalized)) {
			return 'VERSION_17';
		}
		return 'VERSION_1_8';
	}

	function javaVersionNumber(jdkVersion) {
		switch (normalizeJavaVersion(jdkVersion)) {
			case 'VERSION_21':
				return '21';
			case 'VERSION_17':
				return '17';
			default:
				return '8';
		}
	}

	function processJavaValues(values) {
		return {
			...values,
			JdkVersion: normalizeJavaVersion(values.JdkVersion),
			JdkVersionNumber: javaVersionNumber(values.JdkVersion)
		};
	}

	function decodeBase64Text(content) {
		const commaIndex = content.indexOf(',');
		const encoded = (
			content.startsWith('data:') && commaIndex >= 0 ? content.slice(commaIndex + 1) : content
		).replace(/\s/g, '');
		if (!encoded) {
			return '';
		}
		const binary = atob(encoded);
		const bytes = Uint8Array.from(binary, (character) => character.charCodeAt(0));
		return new TextDecoder('utf-8').decode(bytes);
	}

	function fieldContent(value) {
		if (isFormValue(value) && value.type === 'file') {
			return decodeBase64Text(fieldText(value));
		}
		return fieldText(value);
	}

	function useModernJdbcDrivers(jdkVersion) {
		const normalized = fieldText(jdkVersion).trim().replace(/\s+/g, ' ').toUpperCase();
		return ['17', '21', 'VERSION_17', 'VERSION_21', 'JDK 17', 'JDK 21'].includes(normalized);
	}

	function gradleDependencies(jdkVersion, selected) {
		const dependencies = useModernJdbcDrivers(jdkVersion) ? MODERN_DEPENDENCIES : JDK8_DEPENDENCIES;
		const values = unwrapValue(selected);
		const names = Array.isArray(values)
			? values.map((value) => fieldText(value))
			: values === null || values === undefined || values === ''
				? []
				: [fieldText(values)];

		return names
			.flatMap((name) => {
				const dependency = dependencies[name];
				return dependency ? [`    implementation("${dependency}")`, ''] : [];
			})
			.join('\n');
	}

	function escapeRegularExpression(value) {
		return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
	}

	function renderGradleDependencies(content, values, marker = GRADLE_DEPENDENCIES_MARKER) {
		const markerPattern = new RegExp(`^[\\t ]*${escapeRegularExpression(marker)}[\\t ]*$`, 'm');
		if (!markerPattern.test(content)) {
			throw new Error(`build.gradle.kts 缺少依赖锚点 ${marker}`);
		}
		const jdkVersion = values.JdkVersionNumber ?? values.JdkVersion;
		const dependencyBlock = gradleDependencies(jdkVersion, values.Libs).trimEnd();
		return content.replace(markerPattern, dependencyBlock);
	}

	function trimTrailingSlash(value) {
		return fieldText(value).replace(/\/+$/, '');
	}

	function coalesce(...values) {
		for (const value of values) {
			const text = fieldText(value);
			if (text.trim() !== '') {
				return text;
			}
		}
		return '';
	}

	function processSsoValues(values) {
		const callbackURL = `${trimTrailingSlash(values.SSOPublicBaseURL)}/api/sso/login`;
		const entityID = coalesce(values.SSOEntityID, callbackURL);
		const audience = coalesce(values.SSOAudience, entityID);
		const oktaOrgURL = trimTrailingSlash(values.OktaOrgURL);
		const oktaOIDCBaseURL = coalesce(
			values.OktaOIDCBaseURL,
			oktaOrgURL ? `${oktaOrgURL}/oauth2/default/v1` : ''
		);
		return {
			...values,
			SSOCallbackURL: callbackURL,
			SSOEntityID: entityID,
			SSOAudience: audience,
			OktaOIDCBaseURL: oktaOIDCBaseURL
		};
	}

	function globMatches(filePath, pattern) {
		let expression = '^';
		for (let index = 0; index < pattern.length; index++) {
			const character = pattern[index];
			if (character === '*') {
				if (pattern[index + 1] === '*') {
					expression += '.*';
					index++;
				} else {
					expression += '[^/]*';
				}
			} else if (character === '?') {
				expression += '[^/]';
			} else {
				expression += escapeRegularExpression(character);
			}
		}
		return new RegExp(`${expression}$`).test(filePath);
	}

	function findFileHook(module, sourcePath) {
		if (!module) {
			return undefined;
		}
		if (typeof module[sourcePath] === 'function') {
			return module[sourcePath];
		}
		for (const [pattern, hook] of Object.entries(module)) {
			if (
				pattern !== 'renderFile' &&
				typeof hook === 'function' &&
				globMatches(sourcePath, pattern)
			) {
				return hook;
			}
		}
		return typeof module.renderFile === 'function' ? module.renderFile : undefined;
	}

	function normalizeResult(result, request) {
		if (result === undefined || result === null) {
			return { content: request.content, path: request.targetPath, skip: false };
		}
		if (typeof result === 'string') {
			return { content: result, path: request.targetPath, skip: false };
		}
		if (typeof result !== 'object' || Array.isArray(result)) {
			throw new Error('渲染文件钩子必须返回字符串、对象、null 或 undefined');
		}
		if ('then' in result && typeof result.then === 'function') {
			throw new Error('渲染文件钩子不支持异步 Promise');
		}
		if (result.content !== undefined && typeof result.content !== 'string') {
			throw new Error('渲染文件钩子的 content 必须是字符串');
		}
		if (result.path !== undefined && typeof result.path !== 'string') {
			throw new Error('渲染文件钩子的 path 必须是字符串');
		}
		if (result.skip !== undefined && typeof result.skip !== 'boolean') {
			throw new Error('渲染文件钩子的 skip 必须是布尔值');
		}
		return {
			content: result.content ?? request.content,
			path: result.path ?? request.targetPath,
			skip: result.skip ?? false
		};
	}

	function registerProcess(ruleFileName, hook) {
		processModules[ruleFileName] = hook;
	}

	function registerRender(ruleFileName, hooks) {
		renderModules[ruleFileName] = hooks;
	}

	function runProcess(ruleFileName, requestJSON) {
		try {
			const request = JSON.parse(String(requestJSON));
			const hook = processModules[ruleFileName];
			const values = hook ? hook(request) : request.values;
			if (!values || typeof values !== 'object' || Array.isArray(values)) {
				throw new Error('process Hook 必须返回字段对象');
			}
			return JSON.stringify({ values });
		} catch (error) {
			return JSON.stringify({
				error: error instanceof Error ? error.message : String(error)
			});
		}
	}

	function runRender(ruleFileName, requestJSON) {
		try {
			const request = JSON.parse(String(requestJSON));
			const hook = findFileHook(renderModules[ruleFileName], request.sourcePath);
			if (!hook) {
				return JSON.stringify({
					content: request.content,
					path: request.targetPath,
					skip: false
				});
			}
			return JSON.stringify(normalizeResult(hook(request), request));
		} catch (error) {
			return JSON.stringify({
				error: error instanceof Error ? error.message : String(error)
			});
		}
	}

	globalScope.__gendk_rule_runtime = {
		registerProcess,
		registerRender,
		runProcess,
		runRender,
		helpers: {
			fieldContent,
			fieldText,
			processJavaValues,
			processSsoValues,
			renderGradleDependencies
		}
	};
})();
