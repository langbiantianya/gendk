<script>
	import { onMount } from 'svelte';
	import Go from '$lib/wsam/wasm_exec';
	import CheckboxField from '$lib/component/CheckboxField.svelte';
	import FileInputField from '$lib/component/FileInputField.svelte';
	import InputField from '$lib/component/InputField.svelte';
	import MarkdownHelp from '$lib/component/MarkdownHelp.svelte';
	import SelectField from '$lib/component/SelectField.svelte';
	import SsoEnvironmentsField from '$lib/component/SsoEnvironmentsField.svelte';
	import TextareaField from '$lib/component/TextareaField.svelte';
	import { componentVisible, defaultFormValues, normalizeSelectValues } from '$lib/form';
	import { getSsoDocumentByKey, resolveSsoDocumentLink } from '$lib/ssoDocs.js';
	import { SKILL_DOWNLOAD_PATH, SKILL_PACKAGE_NAME } from '$lib/skillPackage.js';
	import { getTemplateDocument, getTemplateDocumentByKey } from '$lib/templateDocs.js';
	import { getGroupDocument } from '$lib/templateGroups.js';

	/** @type {{ data: { rulesData?: any[] } }} */
	let { data } = $props();
	const { rulesData = [] } = data;

	const groups = [...new Set(rulesData.map((item) => item.data.group))];
	const backgrounds = ['/web/683017.jpg', '/web/689357.jpg'];
	let selectedGroup = $state(groups[0] ?? '');
	let selectedRuleId = $state('');
	let backgroundIndex = $state(0);

	let groupRules = $derived(rulesData.filter((item) => item.data.group === selectedGroup));
	let groupDocument = $derived(getGroupDocument(selectedGroup));
	let selectedRule = $derived(
		groupRules.find((item) => item.fileName === selectedRuleId) ?? groupRules[0]
	);
	let templateDocument = $derived(selectedRule ? getTemplateDocument(selectedRule) : undefined);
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

	/** @param {string} key */
	function resolveHelpDocumentKey(key) {
		return getTemplateDocumentByKey(key) ?? getSsoDocumentByKey(key);
	}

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
		for (const component of components) {
			if (component.type !== 'sso-environments') {
				continue;
			}
			const environmentValue = formValues[component.key];
			if (component.validate?.required && !environmentValue) {
				throw new Error(`请配置 ${component.label}`);
			}
			values[component.key] = {
				type: 'text',
				value: String(environmentValue ?? '')
			};
		}
		return values;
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
	<div
		class={`w-full self-start rounded-2xl bg-base-100 p-6 shadow-xl ${selectedRule?.fileName === 'dk_sso' ? 'max-w-3xl' : 'max-w-lg'}`}
	>
		<section
			class="mb-6 overflow-hidden rounded-xl border border-primary/30 bg-gradient-to-br from-primary/15 via-base-200 to-secondary/15 shadow-sm"
			aria-labelledby="offline-skill-title"
		>
			<div class="flex flex-col gap-4 p-4 sm:flex-row sm:items-center sm:justify-between">
				<div class="flex min-w-0 items-start gap-3">
					<div
						class="grid size-10 shrink-0 place-items-center rounded-lg bg-primary text-primary-content shadow-sm"
						aria-hidden="true"
					>
						<svg
							xmlns="http://www.w3.org/2000/svg"
							viewBox="0 0 24 24"
							fill="none"
							stroke="currentColor"
							stroke-width="2"
							stroke-linecap="round"
							stroke-linejoin="round"
							class="size-5"
						>
							<path d="m4 17 6-6-6-6" />
							<path d="M12 19h8" />
						</svg>
					</div>
					<div class="min-w-0">
						<div class="flex flex-wrap items-center gap-2">
							<span id="offline-skill-title" class="font-semibold">离线 Agent Skill</span>
							<span class="badge badge-primary badge-sm">离线可用</span>
						</div>
						<p class="mt-1 text-xs leading-5 opacity-75">
							下载并解压到 Agent 的 skills 目录，通过对话选择模板、填写参数并生成项目。需要 Node.js
							18+，生成过程无需联网。
						</p>
					</div>
				</div>
				<!-- Static build artifact, not a SvelteKit route. -->
				<!-- eslint-disable svelte/no-navigation-without-resolve -->
				<a
					class="btn btn-primary btn-sm w-full shrink-0 shadow-sm sm:w-auto"
					href={SKILL_DOWNLOAD_PATH}
					download={`${SKILL_PACKAGE_NAME}.zip`}
				>
					<svg
						xmlns="http://www.w3.org/2000/svg"
						viewBox="0 0 24 24"
						fill="none"
						stroke="currentColor"
						stroke-width="2"
						stroke-linecap="round"
						stroke-linejoin="round"
						class="size-4"
						aria-hidden="true"
					>
						<path d="M12 3v12" />
						<path d="m7 10 5 5 5-5" />
						<path d="M5 21h14" />
					</svg>
					下载 Skill
				</a>
				<!-- eslint-enable svelte/no-navigation-without-resolve -->
			</div>
			<div
				class="flex items-center gap-2 border-t border-primary/15 bg-base-100/60 px-4 py-2 text-xs"
			>
				<span class="shrink-0 opacity-60">下载地址</span>
				<code class="min-w-0 overflow-x-auto font-mono opacity-80">{SKILL_DOWNLOAD_PATH}</code>
			</div>
		</section>

		<h1 class="mb-6 text-2xl font-bold sm:text-3xl">application initializr</h1>

		<div class="mb-6 grid gap-4">
			<div class="block">
				<div class="mb-2 flex items-center gap-1.5">
					<label class="text-sm font-semibold" for="group-select">选择分组</label>
					{#if groupDocument}
						<MarkdownHelp doc={groupDocument} panelWidth={22 * 16} />
					{/if}
				</div>
				<select id="group-select" class="select w-full" bind:value={selectedGroup}>
					{#each groups as group (group)}
						<option value={group}>{group}</option>
					{/each}
				</select>
			</div>

			<div class="block">
				<div class="mb-2 flex items-center gap-1.5">
					<label class="text-sm font-semibold" for="template-select">选择模板</label>
					{#if templateDocument}
						<MarkdownHelp
							doc={templateDocument}
							resolveLink={resolveSsoDocumentLink}
							resolveDocumentKey={resolveHelpDocumentKey}
						/>
					{/if}
				</div>
				<select id="template-select" class="select w-full" bind:value={selectedRuleId}>
					{#each groupRules as rule (rule.fileName)}
						<option value={rule.fileName}>{rule.data.name}</option>
					{/each}
				</select>
			</div>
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
							const request = JSON.stringify({
								name: selectedRule.data.name,
								data: rawFormValues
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
								{:else if component.type === 'sso-environments'}
									<SsoEnvironmentsField
										data={component}
										value={formValues[component.key] ?? ''}
										onchange={(value) => updateFormValue(component.key, value)}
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
