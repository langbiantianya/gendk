<script>
	import { onMount } from 'svelte';
	import Go from '$lib/wsam/wasm_exec';
	import CheckboxField from '$lib/component/CheckboxField.svelte';
	import FileInputField from '$lib/component/FileInputField.svelte';
	import InputField from '$lib/component/InputField.svelte';
	import SelectField from '$lib/component/SelectField.svelte';
	import TextareaField from '$lib/component/TextareaField.svelte';
	import { componentVisible, defaultFormValues, normalizeSelectValues } from '$lib/form';

	/** @type {{ data: { rulesData?: any[] } }} */
	let { data } = $props();
	const { rulesData = [] } = data;
	/** @type {Record<string, { default?: Record<string, Function> }>} */
	const processModules = import.meta.glob('/src/lib/process/*.js', { eager: true });

	const groups = [...new Set(rulesData.map((item) => item.data.group))];
	const backgrounds = ['/web/683017.jpg', '/web/689357.jpg'];
	let selectedGroup = $state(groups[0] ?? '');
	let selectedRuleId = $state('');
	let backgroundIndex = $state(0);

	let groupRules = $derived(rulesData.filter((item) => item.data.group === selectedGroup));
	let selectedRule = $derived(
		groupRules.find((item) => item.fileName === selectedRuleId) ?? groupRules[0]
	);
	/** @type {any[]} */
	let formComponents = $derived(selectedRule?.data.components ?? []);
	/** @type {Record<string, any>} */
	let formValues = $state({});
	let visibleComponents = $derived(
		formComponents.filter((component) => componentVisible(component, formValues))
	);
	let previousRuleFileName = '';

	$effect(() => {
		if (!groupRules.some((item) => item.fileName === selectedRuleId)) {
			selectedRuleId = groupRules[0]?.fileName ?? '';
		}
	});
	$effect(() => {
		const currentRuleFileName = selectedRule?.fileName ?? '';
		if (currentRuleFileName !== previousRuleFileName) {
			previousRuleFileName = currentRuleFileName;
			formValues = defaultFormValues(selectedRule);
		}
	});

	let wasmReady = $state(false);
	let wasmError = $state('');
	let generating = $state(false);

	/**
	 * @param {string} key
	 * @param {any} value
	 */
	function updateFormValue(key, value) {
		formValues[key] = value;
		normalizeSelectValues(
			formComponents.filter((component) => componentVisible(component, formValues)),
			formValues
		);
		for (const component of formComponents) {
			if (!componentVisible(component, formValues)) {
				delete formValues[component.key];
			}
		}
	}

	/**
	 * @param {File} file
	 * @returns {Promise<string>}
	 */
	function fileToBase64(file) {
		return new Promise((resolve, reject) => {
			const reader = new FileReader();
			reader.addEventListener('load', () => {
				const result = String(reader.result ?? '');
				resolve(result.includes(',') ? result.slice(result.indexOf(',') + 1) : result);
			});
			reader.addEventListener('error', () => reject(reader.error));
			reader.readAsDataURL(file);
		});
	}

	/**
	 * @param {string} base64
	 * @param {string} fileName
	 */
	function downloadZip(base64, fileName) {
		const binary = atob(base64);
		const bytes = new Uint8Array(binary.length);
		for (let index = 0; index < binary.length; index++) {
			bytes[index] = binary.charCodeAt(index);
		}
		const objectUrl = URL.createObjectURL(new Blob([bytes], { type: 'application/zip' }));
		const link = document.createElement('a');
		link.href = objectUrl;
		link.download = fileName;
		link.style.display = 'none';
		document.body.appendChild(link);
		link.click();
		link.remove();
		window.setTimeout(() => URL.revokeObjectURL(objectUrl), 1_000);
	}

	/**
	 * @param {HTMLFormElement} form
	 * @param {any[]} components
	 */
	async function collectFormData(form, components) {
		const formData = new FormData(form);
		const checkboxKeys = new Set(
			components
				.filter((component) => component.type === 'checkbox')
				.map((component) => component.key)
		);
		/** @type {Record<string, { type: 'text' | 'file', value: any }>} */
		const values = {};

		for (const key of checkboxKeys) {
			const selected = formData.getAll(key).map(String);
			const component = components.find((item) => item.key === key);
			if (component?.validate?.required && selected.length === 0) {
				throw new Error(`请选择 ${component.label}`);
			}
			values[key] = {
				type: 'text',
				value: selected
			};
		}

		for (const [key, value] of formData.entries()) {
			if (checkboxKeys.has(key)) {
				continue;
			}
			if (value instanceof File) {
				if (value.size > 0) {
					values[key] = { type: 'file', value: await fileToBase64(value) };
				}
			} else {
				values[key] = { type: 'text', value: String(value) };
			}
		}
		return values;
	}

	/**
	 * @param {Record<string, { type: 'text' | 'file', value: any }>} values
	 * @param {{ fileName: string, data: any }} rule
	 */
	async function processFormData(values, rule) {
		const processorEntry = Object.entries(processModules).find(([path]) =>
			path.endsWith(`/${rule.fileName}.js`)
		);
		if (!processorEntry) {
			return values;
		}

		const processor = processorEntry[1].default ?? {};
		const processed = { ...values };
		for (const [key, value] of Object.entries(values)) {
			const hook = processor[`process${key}`];
			if (typeof hook === 'function') {
				processed[key] = await hook(value, values, rule.data);
			}
		}
		if (typeof processor.processGlobal === 'function') {
			return await processor.processGlobal(processed, rule.data);
		}
		return processed;
	}

	/**
	 * @param {Record<string, { type: 'text' | 'file', value: any }>} values
	 */
	function validateFormValues(values) {
		if (!values || typeof values !== 'object' || Array.isArray(values)) {
			throw new Error('processGlobal 必须返回字段对象');
		}
		for (const [key, value] of Object.entries(values)) {
			if (!value || (value.type !== 'text' && value.type !== 'file') || !('value' in value)) {
				throw new Error(`字段 ${key} 的处理结果必须包含 type 和 value`);
			}
		}
	}

	onMount(() => {
		for (const src of backgrounds) {
			const image = new Image();
			image.src = src;
		}
		const backgroundTimer = window.setInterval(() => {
			backgroundIndex = (backgroundIndex + 1) % backgrounds.length;
		}, 30_000);
		const runtime = new Go();
		let instance;

		const start = async () => {
			const imports = runtime.importObject;
			if (!WebAssembly.instantiateStreaming) {
				WebAssembly.instantiateStreaming = async (response, importObject) => {
					const source = await (await response).arrayBuffer();
					return WebAssembly.instantiate(source, importObject);
				};
			}
			const result = await WebAssembly.instantiateStreaming(fetch('wasm/app.wasm'), imports);
			instance = result.instance;
			runtime.run(instance);
			wasmReady = true;
		};

		start().catch((error) => {
			wasmError = error instanceof Error ? error.message : String(error);
			console.error(error);
		});

		return () => window.clearInterval(backgroundTimer);
	});
</script>

<main
	class="flex min-h-dvh w-full justify-center bg-cover bg-center bg-fixed bg-no-repeat px-4 py-8"
	style:background-image={`linear-gradient(rgba(15, 23, 42, 0.58), rgba(15, 23, 42, 0.58)), url("${backgrounds[backgroundIndex]}")`}
>
	<div class="w-full max-w-lg self-start rounded-2xl bg-base-100 p-6 shadow-xl">
		<h1 class="mb-6 text-2xl font-bold sm:text-3xl">application initializr</h1>

		<div class="mb-6 grid gap-4">
			<label class="block">
				<span class="mb-2 block text-sm font-semibold">选择分组</span>
				<select class="select w-full" bind:value={selectedGroup}>
					{#each groups as group (group)}
						<option value={group}>{group}</option>
					{/each}
				</select>
			</label>

			<label class="block">
				<span class="mb-2 block text-sm font-semibold">选择模板</span>
				<select class="select w-full" bind:value={selectedRuleId}>
					{#each groupRules as rule (rule.fileName)}
						<option value={rule.fileName}>{rule.data.name}</option>
					{/each}
				</select>
			</label>
		</div>

		{#if wasmError}
			<div class="alert alert-error">{wasmError}</div>
		{/if}

		{#if selectedRule}
			{#key selectedRule.fileName}
				<form
					class="space-y-4"
					onsubmit={async (event) => {
						event.preventDefault();
						if (!wasmReady || generating) {
							return;
						}
						generating = true;
						try {
							const form = event.currentTarget;
							const rawFormValues = await collectFormData(form, visibleComponents);
							const processedFormValues = await processFormData(rawFormValues, selectedRule);
							validateFormValues(processedFormValues);
							const request = JSON.stringify({
								name: selectedRule.data.name,
								data: processedFormValues
							});
							const genZip = /** @type {((value: string) => string) | undefined} */ (
								/** @type {any} */ (window).genZip
							);
							if (typeof genZip !== 'function') {
								throw new Error('WASM 生成器尚未就绪');
							}
							const rawResult = genZip(request);
							const result = JSON.parse(rawResult);
							if (result.error) {
								window.alert(result.error);
								return;
							}

							downloadZip(result.data, result.fileName);
						} catch (error) {
							window.alert(error instanceof Error ? error.message : String(error));
						} finally {
							generating = false;
						}
					}}
				>
					<div class="space-y-5">
						{#each visibleComponents as component (component.key)}
							<div class="w-full min-w-0">
								{#if component.type === 'text' || component.type === 'password'}
									<InputField
										data={component}
										value={formValues[component.key] ?? ''}
										onchange={(value) => updateFormValue(component.key, value)}
									/>
								{:else if component.type === 'textarea'}
									<TextareaField
										data={component}
										value={formValues[component.key] ?? ''}
										onchange={(value) => updateFormValue(component.key, value)}
									/>
								{:else if component.type === 'file'}
									<FileInputField data={component} />
								{:else if component.type === 'select'}
									<SelectField
										data={component}
										value={formValues[component.key] ?? ''}
										{formValues}
										onchange={(value) => updateFormValue(component.key, value)}
									/>
								{:else if component.type === 'checkbox'}
									<CheckboxField
										data={component}
										values={formValues[component.key] ?? []}
										{formValues}
										onchange={(values) => updateFormValue(component.key, values)}
									/>
								{/if}
							</div>
						{/each}
						<button
							class="btn btn-primary mt-2 w-full"
							type="submit"
							disabled={!wasmReady || generating}
						>
							{generating ? '生成中...' : '生成项目'}
						</button>
					</div>
				</form>
			{/key}
		{/if}
	</div>
</main>
