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
 * @typedef {{
 *   key: string,
 *   title: string,
 *   markdown: string,
 *   label?: string
 * }} MarkdownDocument
 */

/**
 * Render repository Markdown as HTML for the document help panel.
 *
 * Raw HTML in the source is escaped, while HTML comments and explicit anchor
 * tags are converted to in-document navigation markers. Links to known
 * documents are returned as in-panel anchors through `resolveLink`.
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
			return `<a href="#markdown-doc-${safeKey}" data-markdown-doc="${safeKey}">${label}</a>`;
		}

		if (href?.startsWith('#')) {
			const anchor = href.slice(1);
			if (/^[A-Za-z][\w:-]*$/.test(anchor)) {
				return `<a href="#markdown-anchor-${anchor}" data-markdown-anchor="markdown-anchor-${anchor}">${label}</a>`;
			}
		}

		if (href && /^(https?:|mailto:)/i.test(href)) {
			const titleAttribute = title ? ` title="${escapeAttribute(title)}"` : '';
			return `<a href="${escapeAttribute(href)}"${titleAttribute} target="_blank" rel="noopener noreferrer">${label}</a>`;
		}

		return label;
	};

	renderer.html = function ({ text }) {
		const trimmed = text.trim();
		if (trimmed.startsWith('<!--') && trimmed.endsWith('-->')) {
			return '';
		}
		const anchor = trimmed.match(/^<a\s+(?:id|name)=["']([A-Za-z][\w:-]*)["']\s*>$/i);
		if (anchor) {
			return `<span id="markdown-anchor-${anchor[1]}"></span>`;
		}
		if (/^<\/a>$/i.test(trimmed)) {
			return '';
		}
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
