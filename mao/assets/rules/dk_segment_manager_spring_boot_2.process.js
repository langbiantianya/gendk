(() => {
	const runtime = globalThis.__gendk_rule_runtime;
	if (!runtime) {
		throw new Error('Go 规则运行时未加载');
	}
	const ruleRuntime = runtime.getRuntime('dk_segment_manager_spring_boot_2');
	runtime.registerProcess('dk_segment_manager_spring_boot_2', ({ values }) =>
		ruleRuntime.processValues(values)
	);
})();
