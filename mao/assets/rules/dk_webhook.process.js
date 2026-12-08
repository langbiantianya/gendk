(() => {
	const runtime = globalThis.__gendk_rule_runtime;
	if (!runtime) {
		throw new Error('Go 规则运行时未加载');
	}
	const ruleRuntime = runtime.getRuntime('dk_webhook');
	runtime.registerProcess('dk_webhook', ({ values }) => ruleRuntime.processValues(values));
})();
