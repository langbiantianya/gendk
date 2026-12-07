(() => {
	const runtime = globalThis.__gendk_rule_runtime;
	if (!runtime) {
		throw new Error('Go 渲染 Hook 运行时未加载');
	}
	const ruleRuntime = runtime.getRuntime('dk_java_web_spring_boot_4');
	runtime.registerRender('dk_java_web_spring_boot_4', {
		'build.gradle.kts': ({ content, values }) => ({
			content: ruleRuntime.renderGradleDependencies(content, values)
		})
	});
})();
