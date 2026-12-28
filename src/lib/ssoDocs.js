import { renderMarkdown } from './markdown.js';

const rawDocuments = /** @type {Record<string, string>} */ (
	import.meta.glob('/mao/assets/template/dk_sso/docs/*.md', {
		eager: true,
		query: '?raw',
		import: 'default'
	})
);

/**
 * @typedef {{
 *   key: string,
 *   fileName: string,
 *   title: string,
 *   markdown: string,
 *   routes: Array<[provider: string, protocol: string]>
 * }} SsoDocument
 */

/** @type {Array<{ key: string, fileName: string, routes: Array<[string, string]> }>} */
const documentDefinitions = [
	{
		key: 'microsoft-oidc',
		fileName: 'Microsoft-OIDC-接入文档.md',
		routes: [['microsoft', 'oidc']]
	},
	{
		key: 'microsoft-saml2',
		fileName: 'Microsoft-SAML2-接入文档.md',
		routes: [['microsoft', 'saml2']]
	},
	{
		key: 'okta-oidc',
		fileName: 'Okta-OIDC-接入文档.md',
		routes: [['okta', 'oidc']]
	},
	{
		key: 'okta-saml2',
		fileName: 'Okta-SAML2-接入文档.md',
		routes: [['okta', 'saml2']]
	},
	{
		key: 'google-oidc',
		fileName: 'Google-OIDC-接入文档.md',
		routes: [['google', 'oidc']]
	},
	{
		key: 'generic-oidc-oauth2',
		fileName: 'Generic-OIDC-OAuth2-接入文档.md',
		routes: [
			['generic', 'oidc'],
			['generic', 'oauth2']
		]
	},
	{
		key: 'feishu-oauth2',
		fileName: 'Feishu-OAuth2-接口文档.md',
		routes: [['feishu', 'oauth2']]
	},
	{
		key: 'qq-oauth2',
		fileName: 'QQ-OAuth2-接口文档.md',
		routes: [['qq', 'oauth2']]
	},
	{
		key: 'wechat-oauth2',
		fileName: 'WeChat-OAuth2-接口文档.md',
		routes: [['wechat', 'oauth2']]
	},
	{
		key: 'wecom-oauth2',
		fileName: 'WeCom-OAuth2-接口文档.md',
		routes: [['wecom', 'oauth2']]
	}
];

/** @type {Map<string, SsoDocument>} */
const documentsByKey = new Map();
/** @type {Map<string, SsoDocument>} */
const documentsByFileName = new Map();
/** @type {Map<string, SsoDocument>} */
const documentsByRoute = new Map();

for (const definition of documentDefinitions) {
	const markdown = rawDocuments[`/mao/assets/template/dk_sso/docs/${definition.fileName}`] ?? '';
	const title = markdown.match(/^#\s+(.+?)\s*$/m)?.[1] ?? definition.fileName.replace(/\.md$/i, '');
	/** @type {SsoDocument} */
	const item = { ...definition, title, markdown };

	documentsByKey.set(item.key, item);
	documentsByFileName.set(item.fileName, item);
	for (const [provider, protocol] of item.routes) {
		documentsByRoute.set(`${provider}:${protocol}`, item);
	}
}

/**
 * @param {string | undefined} provider
 * @param {string | undefined} protocol
 */
export function getSsoDocument(provider, protocol) {
	return documentsByRoute.get(`${provider}:${protocol}`);
}

/**
 * @param {string} key
 */
export function getSsoDocumentByKey(key) {
	return documentsByKey.get(key);
}

/**
 * @param {string} href
 */
function resolveDocumentLink(href) {
	const path = href.split(/[?#]/, 1)[0] ?? '';
	let fileName = path.split('/').pop() ?? '';
	try {
		fileName = decodeURIComponent(fileName);
	} catch {
		// 保留原始文件名用于匹配
	}
	return documentsByFileName.get(fileName)?.key;
}

/**
 * @param {SsoDocument} document
 */
export function renderSsoDocument(document) {
	return renderMarkdown(document.markdown, {
		resolveLink: resolveDocumentLink,
		removeTitle: true
	});
}
