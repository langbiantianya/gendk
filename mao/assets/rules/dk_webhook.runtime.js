(() => {
	const runtime = globalThis.__gendk_rule_runtime;
	if (!runtime) {
		throw new Error('Go 规则运行时未加载');
	}

	const fieldText = runtime.helpers.fieldText;

	function processValues(values) {
		const springBootInput = fieldText(values.SpringBootVersion).trim().toUpperCase();
		const springBootMajorVersion = springBootInput.startsWith('4')
			? '4'
			: springBootInput.startsWith('3')
				? '3'
				: '';
		if (!springBootMajorVersion) {
			throw new Error('Webhook 模板只支持 Spring Boot 3 或 Spring Boot 4');
		}

		const jdkVersion = fieldText(values.JdkVersion).trim().toUpperCase();
		const jdkVersionNumber = ['21', 'JDK 21', 'JDK21', 'VERSION_21'].includes(jdkVersion)
			? '21'
			: ['17', 'JDK 17', 'JDK17', 'VERSION_17'].includes(jdkVersion)
				? '17'
				: '';
		if (!jdkVersionNumber) {
			throw new Error('Webhook 模板只支持 JDK 17 或 JDK 21');
		}
		if (springBootMajorVersion === '3' && jdkVersionNumber === '21') {
			throw new Error('Spring Boot 3 的 Webhook 模板只支持 JDK 17');
		}

		return {
			...values,
			SpringBootVersion: springBootMajorVersion === '4' ? '4.2.0' : '3.5.16',
			SpringBootMajorVersion: springBootMajorVersion,
			JdkVersion: `VERSION_${jdkVersionNumber}`,
			JdkVersionNumber: jdkVersionNumber
		};
	}

	runtime.registerRuntime('dk_webhook', { processValues });
})();
