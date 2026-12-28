/** @type {Record<string, string>} */
const groupDescriptions = {
	定开web:
		'生成业务 Web 服务工程，可选 Go Gin 或 Java Spring Boot 2、3、4，并按需附带额外依赖和 Nginx 蓝图。',
	定开webhook: '生成基于 Spring Boot 3 或 4 的通用 Webhook 接收与处理服务，可选择 JDK 17 或 21。',
	分群推送: '生成分群推送相关工程，包括 Spring Boot 2、3 分群推送服务和分群推送插件。',
	数据上报: '生成基于 Spring Boot 2 的数据上报服务，可选 JDK 8 或 17，并按需附带 Nginx 蓝图。',
	sso: '生成单点登录相关工程，包括 Nginx Cookie 登录跳转配置，以及支持 OIDC、OAuth2、SAML 2.0 的统一 SSO 接入服务。'
};

/**
 * @param {string} group
 * @returns {import('./markdown.js').MarkdownDocument | undefined}
 */
export function getGroupDocument(group) {
	const markdown = groupDescriptions[group];
	if (!markdown) {
		return undefined;
	}
	return {
		key: `group:${group}`,
		title: group,
		markdown,
		label: '分组说明'
	};
}
