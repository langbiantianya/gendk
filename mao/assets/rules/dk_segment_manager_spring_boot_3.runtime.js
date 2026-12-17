(() => {
	const runtime = globalThis.__gendk_rule_runtime;
	if (!runtime) {
		throw new Error('Go 规则运行时未加载');
	}

	const fieldText = runtime.helpers.fieldText;
	const COMMON_DEPENDENCIES = {
		'Hutool All': 'cn.hutool:hutool-all:5.8.48',
		'Apache Commons IO': 'commons-io:commons-io:2.22.0',
		'Apache Commons Lang': 'org.apache.commons:commons-lang3:3.22.0',
		'Apache Commons Codec': 'commons-codec:commons-codec:1.23.0',
		OkHttp: 'com.squareup.okhttp3:okhttp:5.5.1',
		'Spring Boot Starter JDBC': 'org.springframework.boot:spring-boot-starter-jdbc',
		'Spring Boot Starter Data JPA': 'org.springframework.boot:spring-boot-starter-data-jpa',
		MyBatis: 'org.mybatis.spring.boot:mybatis-spring-boot-starter:3.0.5',
		'MyBatis Plus': 'com.baomidou:mybatis-plus-spring-boot3-starter:3.5.19',
		'Java ORM Bee': 'org.teasoft:bee-all:3.0.0',
		'MySQL Connector/J': 'com.mysql:mysql-connector-j:26.10.0',
		'PostgreSQL JDBC Driver': 'org.postgresql:postgresql:42.7.15'
	};
	const JDK_DRIVER_DEPENDENCIES = {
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

	function normalizeJdkVersionNumber(jdkVersion) {
		const normalized = fieldText(jdkVersion).trim().replace(/\s+/g, ' ').toUpperCase();
		if (['21', 'VERSION_21', 'JDK 21'].includes(normalized)) {
			return '21';
		}
		if (['17', 'VERSION_17', 'JDK 17'].includes(normalized)) {
			return '17';
		}
		return '8';
	}

	function gradleDependencies(jdkVersion, selected) {
		const dependencies = {
			...COMMON_DEPENDENCIES,
			...JDK_DRIVER_DEPENDENCIES[normalizeJdkVersionNumber(jdkVersion)]
		};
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
