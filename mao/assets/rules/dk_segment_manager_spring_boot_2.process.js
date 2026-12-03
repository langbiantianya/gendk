(() => {
	const runtime = globalThis.__gendk_rule_runtime;
	if (!runtime) {
		throw new Error('Go 规则运行时未加载');
	}
	runtime.registerProcess('dk_segment_manager_spring_boot_2', ({ values }) =>
		runtime.helpers.processJavaValues(values)
	);
})();
