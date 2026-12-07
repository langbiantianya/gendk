(() => {
	const runtime = globalThis.__gendk_rule_runtime;
	if (!runtime) {
		throw new Error('Go 规则运行时未加载');
	}
	const ruleRuntime = runtime.getRuntime('dk_sso');
	runtime.registerProcess('dk_sso', ({ values }) => ruleRuntime.processValues(values));
})();
