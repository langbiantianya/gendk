(() => {
	const runtime = globalThis.__gendk_rule_runtime;
	if (!runtime) {
		throw new Error('Go 规则运行时未加载');
	}

	const fieldText = runtime.helpers.fieldText;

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

	runtime.registerRuntime('dk_data_report_spring_boot_2', { processValues });
})();
