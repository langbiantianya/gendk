import { Marked, Renderer } from 'marked';

/**
 * @param {string} value
 */
function escapeAttribute(value) {
	return value.replace(
		/[&<>"']/g,
		(character) =>
			({
				'&': '&amp;',
				'<': '&lt;',
				'>': '&gt;',
				'"': '&quot;',
				"'": '&#39;'
			})[character] ?? character
	);
}

/**
 * Render repository Markdown as HTML for the SSO help panel.
 *
 * Raw HTML in the source is escaped. Links to known documents are returned as
 * in-panel anchors through `resolveLink`.
 *
 * @param {string} markdown
 * @param {{ resolveLink?: (href: string) => string | undefined, removeTitle?: boolean }} options
 */
export function renderMarkdown(markdown, { resolveLink, removeTitle = false } = {}) {
	const source = removeTitle ? markdown.replace(/^#\s+[^\r\n]+(?:\r?\n)+/, '') : markdown;
	const renderer = new Renderer();
	const defaultTable = Renderer.prototype.table;

	renderer.link = function ({ href, title, tokens }) {
		const label = this.parser.parseInline(tokens);
		const documentKey = href ? resolveLink?.(href) : undefined;

		if (documentKey) {
			const safeKey = escapeAttribute(documentKey);
			return `<a href="#sso-doc-${safeKey}" data-sso-doc="${safeKey}">${label}</a>`;
		}

		if (href && /^(https?:|mailto:)/i.test(href)) {
			const titleAttribute = title ? ` title="${escapeAttribute(title)}"` : '';
			return `<a href="${escapeAttribute(href)}"${titleAttribute} target="_blank" rel="noopener noreferrer">${label}</a>`;
		}

		return label;
	};

	renderer.html = function ({ text }) {
		return escapeAttribute(text);
	};

	renderer.table = function (token) {
		return `<div class="markdown-table-wrap">${defaultTable.call(this, token)}</div>`;
	};

	const parser = new Marked({
		gfm: true,
		breaks: false,
		renderer
	});

	return parser.parse(source);
}
