(() => {
	const runtime = globalThis.__gendk_rule_runtime;
	if (!runtime) {
		throw new Error('Go 规则运行时未加载');
	}

	const fieldText = runtime.helpers.fieldText;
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

	function unwrapValue(value) {
		return typeof value === 'object' && value !== null && 'type' in value && 'value' in value
			? value.value
			: value;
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

	function processValues(values) {
		const version = normalizeJavaVersion(values.JdkVersion);
		return {
			...values,
			JdkVersion: version,
			JdkVersionNumber: version === 'VERSION_21' ? '21' : version === 'VERSION_17' ? '17' : '8'
		};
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

	function renderGradleDependencies(content, values) {
		const markerPattern = new RegExp(
			`^[\\t ]*${GRADLE_DEPENDENCIES_MARKER.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}[\\t ]*$`,
			'm'
		);
		if (!markerPattern.test(content)) {
			throw new Error(`build.gradle.kts 缺少依赖锚点 ${GRADLE_DEPENDENCIES_MARKER}`);
		}
		const jdkVersion = values.JdkVersionNumber ?? values.JdkVersion;
		return content.replace(markerPattern, gradleDependencies(jdkVersion, values.Libs).trimEnd());
	}

	runtime.registerRuntime('dk_segment_manager_spring_boot_3', {
		processValues,
		renderGradleDependencies
	});
})();
