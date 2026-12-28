const rawReadmes = /** @type {Record<string, string>} */ (
	import.meta.glob('/mao/assets/template/*/README.md', {
		eager: true,
		query: '?raw',
		import: 'default'
	})
);

/**
 * @typedef {import('./markdown.js').MarkdownDocument} MarkdownDocument
 */

/** @type {Map<string, MarkdownDocument>} */
const documentsByKey = new Map();

for (const [path, markdown] of Object.entries(rawReadmes)) {
	const templateName = path.split('/').at(-2) ?? '';
	if (!templateName) {
		continue;
	}
	const key = `template:${templateName}`;
	documentsByKey.set(key, {
		key,
		title: templateName,
		markdown,
		label: '模板 README'
	});
}

/**
 * @param {{ fileName: string, data: { name: string } }} rule
 */
export function getTemplateDocument(rule) {
	const document = documentsByKey.get(`template:${rule.fileName}`);
	return document ? { ...document, title: rule.data.name } : undefined;
}

/**
 * @param {string} key
 */
export function getTemplateDocumentByKey(key) {
	return documentsByKey.get(key);
}
