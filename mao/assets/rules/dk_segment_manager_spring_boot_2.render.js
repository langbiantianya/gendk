(() => {
	const runtime = globalThis.__gendk_rule_runtime;
	if (!runtime) {
		throw new Error('Go 渲染 Hook 运行时未加载');
	}
	runtime.registerRender('dk_segment_manager_spring_boot_2', {
		'build.gradle.kts': ({ content, values }) => ({
			content: runtime.helpers.renderGradleDependencies(content, values)
		})
	});
})();
