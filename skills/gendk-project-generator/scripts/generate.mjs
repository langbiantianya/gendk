#!/usr/bin/env node

import { existsSync, statSync } from 'node:fs';
import { mkdir, readFile, readdir, writeFile } from 'node:fs/promises';
import { basename, dirname, join, resolve } from 'node:path';

const rulesDirectory = new URL('../assets/rules/', import.meta.url);
const wasmUrl = new URL('../assets/generator.wasm', import.meta.url);

if (!globalThis.crypto?.getRandomValues) {
	const { webcrypto } = await import('node:crypto');
	Object.defineProperty(globalThis, 'crypto', { value: webcrypto, configurable: true });
}

const { default: Go } = await import('../assets/wasm_exec.js');

// Go/WASM writes runtime logs through globalThis.fs. Keep CLI stdout machine-readable.
if (globalThis.fs?.writeSync) {
	globalThis.fs.writeSync = (_fd, buffer) => buffer.length;
}

const PROVIDER_DEFAULT_PROTOCOL = {
	microsoft: 'oidc',
	okta: 'oidc',
	google: 'oidc',
	generic: 'oidc',
	wecom: 'oauth2',
	feishu: 'oauth2',
	qq: 'oauth2',
	wechat: 'oauth2'
};

function createSsoEnvironment(index) {
	return {
		name: index === 0 ? 'local' : `env${index + 1}`,
		provider: 'microsoft',
		protocol: 'oidc',
		publicBaseURL: '',
		sendMetrics: index === 0 ? 'false' : 'true',
		microsoftTenantID: '',
		microsoftClientID: '',
		microsoftClientSecret: '',
		microsoftSAMLSSOURL: '',
		microsoftSAMLIDPEntityID: '',
		oktaOrgURL: '',
		oktaOIDCBaseURL: '',
		oktaClientID: '',
		oktaClientSecret: '',
		oktaSAMLSSOURL: '',
		oktaSAMLIDPEntityID: '',
		googleClientID: '',
		googleClientSecret: '',
		genericAuthorizationURL: '',
		genericTokenURL: '',
		genericUserInfoURL: '',
		genericClientID: '',
		genericClientSecret: '',
		genericScope: '',
		genericSubjectClaim: 'sub',
		genericUsernameClaim: 'preferred_username',
		genericDisplayNameClaim: 'name',
		genericEmailClaim: 'email',
		wecomCorpID: '',
		wecomAgentID: '',
		wecomCorpSecret: '',
		wecomAuthorizationMode: 'web',
		feishuAppID: '',
		feishuAppSecret: '',
		feishuUsernameAttribute: 'user_id',
		qqAppID: '',
		qqAppKey: '',
		qqUsernameAttribute: 'openid',
		wechatAppID: '',
		wechatAppSecret: '',
		wechatUsernameAttribute: 'openid',
		ssoEntityID: '',
		ssoAudience: '',
		samlCertificate: '',
		samlDecryptEncryptedAssertion: 'false',
		samlDecryptionPrivateKey: ''
	};
}

function scalarText(value, label) {
	if (value === undefined || value === null) {
		return '';
	}
	if (typeof value === 'string' || typeof value === 'number' || typeof value === 'boolean') {
		return String(value);
	}
	throw new Error(`字段 ${label} 必须是字符串、数字或布尔值`);
}

function conditionsMatch(conditions, values) {
	return (
		!conditions?.length ||
		conditions.every((condition) =>
			(condition.equals ?? []).includes(String(values[condition.key] ?? ''))
		)
	);
}

function availableOptions(component, values) {
	return (component.options ?? []).filter((option) => conditionsMatch(option.when, values));
}

function normalizeSsoEnvironments(environments) {
	return environments.map((environment, index) => {
		if (!environment || typeof environment !== 'object' || Array.isArray(environment)) {
			throw new Error(`SSO 环境配置第 ${index + 1} 项必须是对象`);
		}

		const base = createSsoEnvironment(index);
		const provider =
			environment.provider === undefined ||
			environment.provider === null ||
			environment.provider === ''
				? base.provider
				: scalarText(environment.provider, `SSOEnvironments[${index}].provider`);
		const defaultProtocol = PROVIDER_DEFAULT_PROTOCOL[provider] ?? '';
		const protocol =
			environment.protocol === undefined ||
			environment.protocol === null ||
			environment.protocol === ''
				? defaultProtocol
				: scalarText(environment.protocol, `SSOEnvironments[${index}].protocol`);
		const normalized = {
			...base,
			...environment,
			name:
				environment.name === undefined || environment.name === null || environment.name === ''
					? base.name
					: scalarText(environment.name, `SSOEnvironments[${index}].name`),
			provider,
			protocol
		};

		for (const key of Object.keys(base)) {
			const value = normalized[key];
			if (value === undefined || value === null) {
				normalized[key] = '';
			} else if (typeof value !== 'string') {
				normalized[key] = String(value);
			}
		}
		return normalized;
	});
}

async function buildRequest(rule, input) {
	if (!input || typeof input !== 'object' || Array.isArray(input)) {
		throw new Error('values JSON 必须是一个对象');
	}

	const components = rule.components ?? [];
	const componentKeys = new Set(components.map((component) => component.key));
	for (const key of Object.keys(input)) {
		if (!componentKeys.has(key)) {
			throw new Error(`模板 ${rule.fileName} 不存在字段 ${key}`);
		}
	}

	const values = {};
	const requestData = {};
	for (const component of components) {
		const key = component.key;
		const raw = input[key];
		const supplied = Object.hasOwn(input, key);

		if (!conditionsMatch(component.when, values)) {
			if (supplied) {
				throw new Error(`字段 ${key} 在当前选择下不可用`);
			}
			continue;
		}

		if (
			component.type === 'text' ||
			component.type === 'password' ||
			component.type === 'textarea'
		) {
			const value = scalarText(raw, key);
			if (component.validate?.required && value.trim() === '') {
				throw new Error(`缺少必填字段 ${key}（${component.label}）`);
			}
			const validator = component.validate?.validatorExpr;
			if (
				validator?.type === 'pattern' &&
				value !== '' &&
				!new RegExp(validator.rule).test(value)
			) {
				throw new Error(validator.message || `字段 ${key} 格式不正确`);
			}
			values[key] = value;
			requestData[key] = { type: 'text', value };
			continue;
		}

		if (component.type === 'select') {
			const options = availableOptions(component, values);
			if (options.length === 0) {
				throw new Error(`字段 ${key} 当前没有可用选项`);
			}
			const value =
				raw === undefined || raw === null
					? (options.find((option) => option.default)?.value ?? options[0].value)
					: scalarText(raw, key);
			if (!options.some((option) => option.value === value)) {
				throw new Error(
					`字段 ${key} 的值无效，可选值：${options.map((option) => option.value).join('、')}`
				);
			}
			values[key] = value;
			requestData[key] = { type: 'text', value };
			continue;
		}

		if (component.type === 'checkbox') {
			const options = availableOptions(component, values);
			let selected;
			if (raw === undefined || raw === null) {
				selected = options.filter((option) => option.default).map((option) => option.value);
			} else {
				if (!Array.isArray(raw)) {
					throw new Error(`字段 ${key} 必须是选项值数组`);
				}
				selected = raw.map((value) => scalarText(value, key));
			}
			const allowed = new Set(options.map((option) => option.value));
			const invalid = selected.filter((value) => !allowed.has(value));
			if (invalid.length > 0) {
				throw new Error(`字段 ${key} 包含无效选项：${invalid.join('、')}`);
			}
			if (new Set(selected).size !== selected.length) {
				throw new Error(`字段 ${key} 不能包含重复选项`);
			}
			if (component.validate?.required && selected.length === 0) {
				throw new Error(`请至少选择一个 ${component.label}`);
			}
			values[key] = selected;
			requestData[key] = { type: 'text', value: selected };
			continue;
		}

		if (component.type === 'file') {
			if (raw === undefined || raw === null || raw === '') {
				if (component.validate?.required) {
					throw new Error(`缺少必填文件字段 ${key}（${component.label}）`);
				}
				continue;
			}
			if (typeof raw !== 'string') {
				throw new Error(`文件字段 ${key} 必须是本地文件路径`);
			}
			const filePath = resolve(process.cwd(), raw);
			let data;
			try {
				data = await readFile(filePath);
			} catch (error) {
				throw new Error(`读取文件字段 ${key} 失败：${filePath}（${error.message}）`);
			}
			const base64 = data.toString('base64');
			values[key] = base64;
			requestData[key] = { type: 'file', value: base64 };
			continue;
		}

		if (component.type === 'sso-environments') {
			if (raw === undefined || raw === null || raw === '') {
				if (component.validate?.required) {
					throw new Error(`缺少必填字段 ${key}（${component.label}）`);
				}
				continue;
			}
			let environments = raw;
			if (typeof environments === 'string') {
				try {
					environments = JSON.parse(environments);
				} catch {
					throw new Error(`字段 ${key} 不是有效的环境配置 JSON`);
				}
			}
			if (!Array.isArray(environments) || environments.length === 0) {
				throw new Error(`字段 ${key} 至少需要配置一个环境`);
			}
			const serialized = JSON.stringify(normalizeSsoEnvironments(environments));
			values[key] = serialized;
			requestData[key] = { type: 'text', value: serialized };
			continue;
		}

		throw new Error(`字段 ${key} 使用了不支持的组件类型 ${component.type}`);
	}

	return { name: rule.name, data: requestData };
}

let genZipPromise;

async function getGenZip() {
	if (!genZipPromise) {
		genZipPromise = (async () => {
			const go = new Go();
			const wasm = await readFile(wasmUrl);
			const { instance } = await WebAssembly.instantiate(wasm, go.importObject);
			let runtimeError;
			go.run(instance).catch((error) => {
				runtimeError = error;
			});

			const deadline = Date.now() + 15_000;
			while (Date.now() < deadline) {
				if (typeof globalThis.genZip === 'function') {
					return globalThis.genZip;
				}
				if (runtimeError) {
					throw runtimeError;
				}
				await new Promise((resolvePromise) => setTimeout(resolvePromise, 10));
			}
			throw new Error('离线生成器初始化超时');
		})();
	}
	return genZipPromise;
}

async function loadRules() {
	const entries = await readdir(rulesDirectory, { withFileTypes: true });
	const rules = [];
	for (const entry of entries) {
		if (!entry.isFile() || !entry.name.endsWith('.json')) {
			continue;
		}
		const fileName = entry.name.slice(0, -'.json'.length);
		const rule = JSON.parse(await readFile(new URL(entry.name, rulesDirectory), 'utf8'));
		rules.push({ fileName, ...rule });
	}
	rules.sort((left, right) => {
		return (
			left.group.localeCompare(right.group, 'zh-CN') ||
			left.name.localeCompare(right.name, 'zh-CN') ||
			left.fileName.localeCompare(right.fileName, 'en')
		);
	});
	return rules;
}

function findRule(rules, query) {
	if (!query) {
		throw new Error('请指定模板文件名或显示名称');
	}
	const normalized = query.toLowerCase();
	const rule = rules.find(
		(entry) =>
			entry.fileName.toLowerCase() === normalized || entry.name.toLowerCase() === normalized
	);
	if (!rule) {
		throw new Error(`未找到模板 ${query}，请先运行 list 查看可用模板`);
	}
	return rule;
}

function describeRule(rule) {
	return {
		fileName: rule.fileName,
		name: rule.name,
		group: rule.group,
		outputName: rule.outputName,
		reference: `references/templates/${rule.fileName}/README.md`,
		fields: (rule.components ?? []).map((component) => ({
			key: component.key,
			label: component.label,
			type: component.type,
			required: Boolean(component.validate?.required),
			tips: component.tips || '',
			when: component.when?.length ? component.when : undefined,
			validator: component.validate?.validatorExpr ?? undefined,
			options: (component.options ?? []).map((option) => ({
				value: option.value,
				label: option.label,
				default: Boolean(option.default),
				when: option.when?.length ? option.when : undefined
			})),
			reference:
				component.type === 'sso-environments' ? 'references/sso-environments.md' : undefined
		}))
	};
}

function formatConditions(conditions) {
	return (conditions ?? [])
		.map((condition) => `${condition.key} = ${(condition.equals ?? []).join(' | ')}`)
		.join(' 且 ');
}

function formatDescribe(rule) {
	const lines = [
		`模板：${rule.name} (${rule.fileName})`,
		`分组：${rule.group}`,
		`输出：${rule.outputName}`,
		`参考文档：references/templates/${rule.fileName}/README.md`,
		'',
		'字段：'
	];
	for (const component of rule.components ?? []) {
		const requirements = [component.type, component.validate?.required ? '必填' : '可选'];
		if (component.when?.length) {
			requirements.push(`仅当 ${formatConditions(component.when)}`);
		}
		lines.push(`- ${component.key}：${component.label}（${requirements.join('，')}）`);
		if (component.tips) {
			lines.push(`  提示：${component.tips}`);
		}
		if (component.validate?.validatorExpr) {
			lines.push(`  校验：${component.validate.validatorExpr.message}`);
		}
		if (component.type === 'sso-environments') {
			lines.push('  结构：数组形式的环境对象，详见 references/sso-environments.md');
		}
		for (const option of component.options ?? []) {
			const notes = [`${option.value} = ${option.label}`];
			if (option.default) {
				notes.push('默认');
			}
			if (option.when?.length) {
				notes.push(`仅当 ${formatConditions(option.when)}`);
			}
			lines.push(`  - ${notes.join('，')}`);
		}
	}
	return `${lines.join('\n')}\n`;
}

function formatList(rules) {
	const lines = [];
	let currentGroup = '';
	for (const rule of rules) {
		if (rule.group !== currentGroup) {
			if (currentGroup) {
				lines.push('');
			}
			currentGroup = rule.group;
			lines.push(`分组：${currentGroup}`);
		}
		lines.push(`- ${rule.fileName}：${rule.name}`);
	}
	return `${lines.join('\n')}\n`;
}

function parseArgs(args) {
	const options = {};
	const positional = [];
	for (let index = 0; index < args.length; index++) {
		const arg = args[index];
		if (arg === '--json' || arg === '--help' || arg === '-h') {
			options[arg === '-h' ? 'help' : arg.slice(2)] = true;
			continue;
		}
		if (arg.startsWith('--')) {
			const key = arg.slice(2);
			const value = args[index + 1];
			if (!key || value === undefined || value.startsWith('--')) {
				throw new Error(`选项 ${arg} 缺少参数`);
			}
			options[key] = value;
			index++;
			continue;
		}
		positional.push(arg);
	}
	return { command: positional.shift() ?? '', positional, options };
}

function printUsage() {
	process.stdout.write(
		`用法：\n` +
			`  node scripts/generate.mjs list [--json]\n` +
			`  node scripts/generate.mjs describe <模板> [--json]\n` +
			`  node scripts/generate.mjs generate <模板> --values <values.json|-> [--output <file.zip|目录>] [--json]\n\n` +
			`模板可以是规则文件名（如 dk_go_web）或显示名称（如 "go gin"）。\n` +
			`values.json 使用字段 key 映射原始值；文件字段填写本地路径，SSOEnvironments 使用环境对象数组。\n`
	);
}

async function readStdin() {
	let content = '';
	process.stdin.setEncoding('utf8');
	for await (const chunk of process.stdin) {
		content += chunk;
	}
	return content;
}

async function readValuesFile(file) {
	let content;
	try {
		content =
			file === '-' ? await readStdin() : await readFile(resolve(process.cwd(), file), 'utf8');
	} catch (error) {
		throw new Error(`读取 values 文件失败：${error.message}`);
	}
	try {
		return JSON.parse(content);
	} catch (error) {
		throw new Error(`values 文件不是有效的 JSON：${error.message}`);
	}
}

function resolveOutputPath(output, generatedFileName) {
	const safeName = basename(generatedFileName || 'project.zip');
	if (!output) {
		return resolve(process.cwd(), safeName);
	}
	const candidate = resolve(process.cwd(), output);
	const pointsToDirectory =
		/[\\/]$/.test(output) || (existsSync(candidate) && statSync(candidate).isDirectory());
	return pointsToDirectory ? join(candidate, safeName) : candidate;
}

async function run() {
	const { command, positional, options } = parseArgs(process.argv.slice(2));
	if (options.help || command === 'help' || !command) {
		printUsage();
		return;
	}

	if (command === 'list') {
		const rules = await loadRules();
		if (options.json) {
			const groups = [];
			for (const rule of rules) {
				let group = groups.find((item) => item.name === rule.group);
				if (!group) {
					group = { name: rule.group, templates: [] };
					groups.push(group);
				}
				group.templates.push({
					fileName: rule.fileName,
					name: rule.name,
					reference: `references/templates/${rule.fileName}/README.md`
				});
			}
			process.stdout.write(`${JSON.stringify({ groups }, null, 2)}\n`);
		} else {
			process.stdout.write(formatList(rules));
		}
		return;
	}

	if (command === 'describe') {
		const rule = findRule(await loadRules(), options.template ?? positional[0]);
		if (positional.length > (options.template ? 0 : 1)) {
			throw new Error('describe 一次只能查看一个模板');
		}
		process.stdout.write(
			options.json ? `${JSON.stringify(describeRule(rule), null, 2)}\n` : formatDescribe(rule)
		);
		return;
	}

	if (command === 'generate') {
		if (positional.length > (options.template ? 0 : 1)) {
			throw new Error('generate 一次只能生成一个模板');
		}
		const rule = findRule(await loadRules(), options.template ?? positional[0]);
		if (!options.values) {
			throw new Error('generate 需要 --values <values.json|->');
		}
		const input = await readValuesFile(options.values);
		const request = await buildRequest(rule, input);
		const genZip = await getGenZip();
		let result;
		try {
			result = JSON.parse(genZip(JSON.stringify(request)));
		} catch (error) {
			throw new Error(`离线生成器返回了无法解析的结果：${error.message}`);
		}
		if (result.error) {
			throw new Error(result.error);
		}
		const zip = Buffer.from(result.data ?? '', 'base64');
		if (zip.length < 4 || zip.readUInt32LE(0) !== 0x04034b50) {
			throw new Error('离线生成器返回的 ZIP 数据无效');
		}
		const outputPath = resolveOutputPath(options.output, result.fileName);
		await mkdir(dirname(outputPath), { recursive: true });
		await writeFile(outputPath, zip);

		const summary = {
			output: outputPath,
			fileName: basename(result.fileName || outputPath),
			bytes: zip.length,
			template: { fileName: rule.fileName, name: rule.name, group: rule.group }
		};
		if (options.json) {
			process.stdout.write(`${JSON.stringify(summary, null, 2)}\n`);
		} else {
			process.stdout.write(
				`已生成项目：${summary.output}\n模板：${rule.name} (${rule.fileName})\n大小：${summary.bytes} 字节\n`
			);
		}
		return;
	}

	throw new Error(`未知命令 ${command}`);
}

run().catch((error) => {
	const message = error instanceof Error ? error.message : String(error);
	if (process.argv.includes('--json')) {
		process.stderr.write(`${JSON.stringify({ error: message })}\n`);
	} else {
		process.stderr.write(`错误：${message}\n`);
	}
	process.exitCode = 1;
});
