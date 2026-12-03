import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import test from 'node:test';

import Go from '../src/lib/wsam/wasm_exec.js';

async function waitForGlobal(name) {
	for (let attempt = 0; attempt < 100; attempt++) {
		if (typeof globalThis[name] === 'function') {
			return;
		}
		await new Promise((resolve) => setTimeout(resolve, 10));
	}
	throw new Error(`WASM 未注册全局函数 ${name}`);
}

test('Go/WASM 在渲染前后自行加载 process 与 render Hook', async () => {
	assert.equal(globalThis.__gendk_rule_runtime, undefined);

	const go = new Go();
	const wasm = await readFile(new URL('../static/wasm/app.wasm', import.meta.url));
	const { instance } = await WebAssembly.instantiate(wasm, go.importObject);
	void go.run(instance);
	await waitForGlobal('genZip');

	const request = {
		name: 'java spring boot 2',
		data: {
			ProjectName: { type: 'text', value: 'dk_test' },
			ModuleName: { type: 'text', value: 'demo' },
			ServerPort: { type: 'text', value: '19090' },
			JdkVersion: { type: 'text', value: '17' },
			EnableNginx: { type: 'text', value: 'false' },
			Libs: { type: 'text', value: ['Oracle JDBC Driver'] }
		}
	};
	const result = JSON.parse(globalThis.genZip(JSON.stringify(request)));
	assert.equal(result.error, undefined);
	assert.equal(typeof result.data, 'string');

	const runtime = globalThis.__gendk_rule_runtime;
	assert.equal(typeof runtime?.runProcess, 'function');
	assert.equal(typeof runtime?.runRender, 'function');
	const processed = JSON.parse(
		runtime.runProcess(
			'dk_java_web_spring_boot_2',
			JSON.stringify({ values: { JdkVersion: '21' }, rule: {} })
		)
	);
	assert.equal(processed.values.JdkVersion, 'VERSION_21');
	assert.equal(processed.values.JdkVersionNumber, '21');
	const hookResult = JSON.parse(
		runtime.runRender(
			'dk_java_web_spring_boot_2',
			JSON.stringify({
				sourcePath: 'build.gradle.kts',
				targetPath: 'build.gradle.kts',
				content: 'dependencies {\n    // __GENDK_GRADLE_DEPENDENCIES__\n}',
				values: request.data,
				rule: {}
			})
		)
	);
	assert.match(hookResult.content, /ojdbc11:23\.9\.0\.25\.07/);
});
