#!/usr/bin/env node

import { mkdir, readFile, readdir, rename, stat, writeFile } from 'node:fs/promises';
import { dirname, join, relative, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { deflateRawSync } from 'node:zlib';

import { SKILL_DOWNLOAD_PATH, SKILL_PACKAGE_NAME } from '../src/lib/skillPackage.js';

const repoRoot = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const sourceRoot = join(repoRoot, 'skills', SKILL_PACKAGE_NAME);

function crc32(buffer) {
	let crc = 0xffffffff;
	for (const byte of buffer) {
		crc = CRC_TABLE[(crc ^ byte) & 0xff] ^ (crc >>> 8);
	}
	return (crc ^ 0xffffffff) >>> 0;
}

const CRC_TABLE = new Uint32Array(256);
for (let index = 0; index < 256; index++) {
	let value = index;
	for (let bit = 0; bit < 8; bit++) {
		value = value & 1 ? 0xedb88320 ^ (value >>> 1) : value >>> 1;
	}
	CRC_TABLE[index] = value >>> 0;
}

const ZIP_FLAG_UTF8 = 0x0800;
const ZIP_VERSION = 20;
const ZIP_TIME = 0;
const ZIP_DATE = ((2025 - 1980) << 9) | (1 << 5) | 1;

function createZip(entries) {
	if (entries.length > 0xffff) {
		throw new Error('ZIP 文件数量过多');
	}

	const localParts = [];
	const centralParts = [];
	let localOffset = 0;
	let centralSize = 0;

	for (const entry of entries) {
		const name = Buffer.from(entry.name, 'utf8');
		const data = Buffer.isBuffer(entry.data) ? entry.data : Buffer.from(entry.data);
		const compressed = deflateRawSync(data, { level: 9 });
		const shouldCompress = compressed.length < data.length;
		const payload = shouldCompress ? compressed : data;
		const method = shouldCompress ? 8 : 0;
		const checksum = crc32(data);

		const localHeader = Buffer.alloc(30);
		localHeader.writeUInt32LE(0x04034b50, 0);
		localHeader.writeUInt16LE(ZIP_VERSION, 4);
		localHeader.writeUInt16LE(ZIP_FLAG_UTF8, 6);
		localHeader.writeUInt16LE(method, 8);
		localHeader.writeUInt16LE(ZIP_TIME, 10);
		localHeader.writeUInt16LE(ZIP_DATE, 12);
		localHeader.writeUInt32LE(checksum, 14);
		localHeader.writeUInt32LE(payload.length, 18);
		localHeader.writeUInt32LE(data.length, 22);
		localHeader.writeUInt16LE(name.length, 26);
		localHeader.writeUInt16LE(0, 28);

		localParts.push(localHeader, name, payload);

		const centralHeader = Buffer.alloc(46);
		centralHeader.writeUInt32LE(0x02014b50, 0);
		centralHeader.writeUInt16LE((3 << 8) | ZIP_VERSION, 4);
		centralHeader.writeUInt16LE(ZIP_VERSION, 6);
		centralHeader.writeUInt16LE(ZIP_FLAG_UTF8, 8);
		centralHeader.writeUInt16LE(method, 10);
		centralHeader.writeUInt16LE(ZIP_TIME, 12);
		centralHeader.writeUInt16LE(ZIP_DATE, 14);
		centralHeader.writeUInt32LE(checksum, 16);
		centralHeader.writeUInt32LE(payload.length, 20);
		centralHeader.writeUInt32LE(data.length, 24);
		centralHeader.writeUInt16LE(name.length, 28);
		centralHeader.writeUInt16LE(0, 30);
		centralHeader.writeUInt16LE(0, 32);
		centralHeader.writeUInt16LE(0, 34);
		centralHeader.writeUInt16LE(0, 36);
		centralHeader.writeUInt32LE(((0o100000 | entry.mode) << 16) >>> 0, 38);
		centralHeader.writeUInt32LE(localOffset, 42);
		centralParts.push(centralHeader, name);

		localOffset += localHeader.length + name.length + payload.length;
		centralSize += centralHeader.length + name.length;
	}

	const centralOffset = localOffset;
	const end = Buffer.alloc(22);
	end.writeUInt32LE(0x06054b50, 0);
	end.writeUInt16LE(0, 4);
	end.writeUInt16LE(0, 6);
	end.writeUInt16LE(entries.length, 8);
	end.writeUInt16LE(entries.length, 10);
	end.writeUInt32LE(centralSize, 12);
	end.writeUInt32LE(centralOffset, 16);
	end.writeUInt16LE(0, 20);

	return Buffer.concat([...localParts, ...centralParts, end]);
}

async function collectSourceFiles(directory, relativeDirectory = '', files = new Map()) {
	const entries = await readdir(directory, { withFileTypes: true });
	entries.sort((left, right) => left.name.localeCompare(right.name, 'en'));
	for (const entry of entries) {
		const relativePath = relativeDirectory ? `${relativeDirectory}/${entry.name}` : entry.name;
		const fullPath = join(directory, entry.name);
		if (entry.isDirectory()) {
			await collectSourceFiles(fullPath, relativePath, files);
		} else if (entry.isFile()) {
			const info = await stat(fullPath);
			files.set(relativePath, {
				data: await readFile(fullPath),
				mode: info.mode & 0o777
			});
		}
	}
	return files;
}

async function listFiles(directory, extension) {
	const entries = await readdir(directory, { withFileTypes: true });
	return entries
		.filter((entry) => entry.isFile() && entry.name.endsWith(extension))
		.map((entry) => entry.name)
		.sort((left, right) => left.localeCompare(right, 'en'));
}

async function buildSkill() {
	const files = await collectSourceFiles(sourceRoot);
	if (!files.has('SKILL.md')) {
		throw new Error(`Skill 源目录缺少 SKILL.md: ${sourceRoot}`);
	}

	const addGeneratedFile = (relativePath, data, mode = 0o644) => {
		if (files.has(relativePath)) {
			throw new Error(`Skill 生成文件与源文件冲突：${relativePath}`);
		}
		files.set(relativePath, { data, mode });
	};

	const wasm = await readFile(join(repoRoot, 'static', 'wasm', 'app.wasm'));
	if (wasm.length < 8 || wasm.readUInt32LE(0) !== 0x6d736100) {
		throw new Error('static/wasm/app.wasm 不存在或不是有效的 WebAssembly 文件');
	}
	addGeneratedFile('assets/generator.wasm', wasm);
	addGeneratedFile(
		'assets/wasm_exec.js',
		await readFile(join(repoRoot, 'src', 'lib', 'wsam', 'wasm_exec.js'))
	);

	const rulesDirectory = join(repoRoot, 'mao', 'assets', 'rules');
	const ruleFiles = await listFiles(rulesDirectory, '.json');
	if (ruleFiles.length === 0) {
		throw new Error('mao/assets/rules 中没有可打包的规则');
	}
	for (const ruleFile of ruleFiles) {
		const ruleData = await readFile(join(rulesDirectory, ruleFile));
		const rule = JSON.parse(ruleData.toString('utf8'));
		if (!rule.name || !rule.group || !Array.isArray(rule.components)) {
			throw new Error(`规则 ${ruleFile} 缺少 name、group 或 components`);
		}
		const fileName = ruleFile.slice(0, -'.json'.length);
		addGeneratedFile(`assets/rules/${ruleFile}`, ruleData);
		const readmePath = join(repoRoot, 'mao', 'assets', 'template', fileName, 'README.md');
		addGeneratedFile(`references/templates/${fileName}/README.md`, await readFile(readmePath));
	}

	const ssoDocsDirectory = join(repoRoot, 'mao', 'assets', 'template', 'dk_sso', 'docs');
	for (const docFile of await listFiles(ssoDocsDirectory, '.md')) {
		addGeneratedFile(
			`references/templates/dk_sso/docs/${docFile}`,
			await readFile(join(ssoDocsDirectory, docFile))
		);
	}

	const entries = [...files.entries()]
		.sort(([left], [right]) => left.localeCompare(right, 'en'))
		.map(([relativePath, file]) => ({
			name: `${SKILL_PACKAGE_NAME}/${relativePath}`,
			data: file.data,
			mode: file.mode
		}));
	const zip = createZip(entries);
	const outputPath = join(repoRoot, 'static', SKILL_DOWNLOAD_PATH.replace(/^\/+/, ''));
	await mkdir(dirname(outputPath), { recursive: true });
	const temporaryPath = `${outputPath}.tmp-${process.pid}`;
	await writeFile(temporaryPath, zip);
	await rename(temporaryPath, outputPath);

	console.log(
		`已构建离线 Agent Skill：${relative(repoRoot, outputPath)}（${entries.length} 个文件，${zip.length} 字节）`
	);
}

await buildSkill();
