(() => {
	const runtime = globalThis.__gendk_rule_runtime;
	if (!runtime) {
		throw new Error('Go 规则运行时未加载');
	}
	runtime.registerProcess('dk_sso', ({ values }) => runtime.helpers.processSsoValues(values));
})();
