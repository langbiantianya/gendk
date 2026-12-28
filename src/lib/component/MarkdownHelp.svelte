<script>
	import { onDestroy } from 'svelte';
	import { renderMarkdown } from '$lib/markdown.js';

	/**
	 * @type {{
	 *   doc: import('$lib/markdown.js').MarkdownDocument,
	 *   resolveLink?: (href: string) => import('$lib/markdown.js').MarkdownDocument | undefined,
	 *   resolveDocumentKey?: (key: string) => import('$lib/markdown.js').MarkdownDocument | undefined,
	 *   panelWidth?: number
	 * }}
	 */
	let { doc, resolveLink, resolveDocumentKey, panelWidth = 46 * 16 } = $props();

	const helpId = $props.id();
	const CLOSE_DELAY = 180;

	/** @type {HTMLButtonElement | undefined} */
	let trigger = $state();
	/** @type {HTMLDivElement | undefined} */
	let panel = $state();
	/** @type {HTMLDivElement | undefined} */
	let documentBody = $state();
	/** @type {ReturnType<typeof setTimeout> | undefined} */
	let closeTimer;

	let isOpen = $state(false);
	let pinned = $state(false);
	let ignoreNextFocus = false;
	/** @type {string | undefined} */
	let linkedDocumentKey = $state(undefined);
	/** @type {string} */
	let panelStyle = $state('');

	let lastDocumentKey = '';
	let displayedDocument = $derived.by(() => {
		if (linkedDocumentKey) {
			return resolveDocumentKey?.(linkedDocumentKey) ?? doc;
		}
		return doc;
	});
	let renderedDocument = $derived(
		renderMarkdown(displayedDocument.markdown, {
			resolveLink: (href) => resolveLink?.(href)?.key,
			removeTitle: true
		})
	);

	$effect(() => {
		const nextKey = doc.key;
		if (nextKey !== lastDocumentKey) {
			lastDocumentKey = nextKey;
			linkedDocumentKey = undefined;
		}
	});

	function clearCloseTimer() {
		if (closeTimer !== undefined) {
			clearTimeout(closeTimer);
			closeTimer = undefined;
		}
	}

	function positionPanel() {
		if (!trigger || typeof window === 'undefined') {
			return;
		}

		const rect = trigger.getBoundingClientRect();
		const edgeGap = 16;
		const anchorGap = 8;
		const width = Math.min(panelWidth, window.innerWidth - edgeGap * 2);
		const left = Math.min(
			Math.max(rect.right - width, edgeGap),
			window.innerWidth - width - edgeGap
		);
		const maxPanelHeight = Math.min(window.innerHeight * 0.72, 42 * 16);
		const spaceBelow = window.innerHeight - rect.bottom - anchorGap - edgeGap;
		const spaceAbove = rect.top - anchorGap - edgeGap;
		const openAbove = spaceBelow < 260 && spaceAbove > spaceBelow;

		if (openAbove) {
			const maxHeight = Math.max(160, Math.min(maxPanelHeight, spaceAbove));
			const bottom = window.innerHeight - rect.top + anchorGap;
			panelStyle = `left: ${left}px; bottom: ${bottom}px; width: ${width}px; max-height: ${maxHeight}px;`;
			return;
		}

		const top = rect.bottom + anchorGap;
		const maxHeight = Math.max(160, Math.min(maxPanelHeight, spaceBelow));
		panelStyle = `left: ${left}px; top: ${top}px; width: ${width}px; max-height: ${maxHeight}px;`;
	}

	function openHelp() {
		clearCloseTimer();
		positionPanel();
		isOpen = true;
	}

	/** @param {number} delay */
	function scheduleClose(delay = CLOSE_DELAY) {
		if (pinned) {
			return;
		}
		clearCloseTimer();
		closeTimer = setTimeout(() => {
			closeTimer = undefined;
			if (!pinned) {
				closeHelp();
			}
		}, delay);
	}

	/** @param {{ restoreFocus?: boolean }} options */
	function closeHelp({ restoreFocus = false } = {}) {
		clearCloseTimer();
		pinned = false;
		isOpen = false;
		linkedDocumentKey = undefined;
		if (restoreFocus && trigger) {
			ignoreNextFocus = true;
			trigger.focus({ preventScroll: true });
		}
	}

	function handleTriggerFocus() {
		if (ignoreNextFocus) {
			ignoreNextFocus = false;
			return;
		}
		openHelp();
	}

	/** @param {FocusEvent} event */
	function handleTriggerBlur(event) {
		if (event.relatedTarget instanceof Node && panel?.contains(event.relatedTarget)) {
			return;
		}
		pinned = false;
		scheduleClose();
	}

	function handleTriggerClick() {
		clearCloseTimer();
		if (pinned) {
			closeHelp();
			return;
		}
		pinned = true;
		openHelp();
	}

	/** @param {FocusEvent} event */
	function handlePanelFocusOut(event) {
		if (
			event.relatedTarget instanceof Node &&
			(panel?.contains(event.relatedTarget) || trigger?.contains(event.relatedTarget))
		) {
			return;
		}
		closeHelp();
	}

	/** @param {KeyboardEvent} event */
	function handleWindowKeydown(event) {
		if (event.key !== 'Escape' || !isOpen) {
			return;
		}
		const activeElement = typeof document === 'undefined' ? null : document.activeElement;
		const focusInPanel = activeElement instanceof Node && panel?.contains(activeElement);
		event.preventDefault();
		closeHelp({ restoreFocus: Boolean(focusInPanel) });
	}

	/** @param {PointerEvent} event */
	function handleWindowPointerDown(event) {
		if (!isOpen || !(event.target instanceof Node)) {
			return;
		}
		if (trigger?.contains(event.target) || panel?.contains(event.target)) {
			return;
		}
		closeHelp();
	}

	function handleViewportChange() {
		if (isOpen) {
			positionPanel();
		}
	}

	/** @param {MouseEvent} event */
	function handleDocumentClick(event) {
		if (!(event.target instanceof Element)) {
			return;
		}
		const anchorLink = event.target.closest('[data-markdown-anchor]');
		if (anchorLink instanceof HTMLElement) {
			const anchorId = anchorLink.dataset.markdownAnchor;
			const target = anchorId ? documentBody?.querySelector(`#${anchorId}`) : null;
			if (target) {
				event.preventDefault();
				target.scrollIntoView({ block: 'start' });
			}
			return;
		}

		const link = event.target.closest('[data-markdown-doc]');
		if (!(link instanceof HTMLElement)) {
			return;
		}
		const key = link.dataset.markdownDoc;
		const nextDocument = key ? resolveDocumentKey?.(key) : undefined;
		if (!nextDocument) {
			return;
		}
		event.preventDefault();
		clearCloseTimer();
		linkedDocumentKey = nextDocument.key;
		documentBody?.scrollTo({ top: 0 });
		panel?.focus({ preventScroll: true });
	}

	onDestroy(clearCloseTimer);
</script>

<svelte:window
	onkeydown={handleWindowKeydown}
	onpointerdown={handleWindowPointerDown}
	onresize={handleViewportChange}
	onscroll={handleViewportChange}
/>

<div class="inline-flex shrink-0">
	<button
		bind:this={trigger}
		type="button"
		class="inline-flex h-5 w-5 cursor-help items-center justify-center rounded-full border border-base-content/30 bg-base-200/70 text-xs font-bold text-base-content/70 transition-colors hover:border-primary hover:bg-primary hover:text-primary-content focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary"
		aria-label={`查看${doc.label ?? '文档'}：${doc.title}`}
		aria-expanded={isOpen}
		aria-controls={helpId}
		aria-haspopup="dialog"
		onmouseenter={openHelp}
		onmouseleave={() => scheduleClose()}
		onfocus={handleTriggerFocus}
		onblur={handleTriggerBlur}
		onclick={handleTriggerClick}
	>
		?
	</button>

	{#if isOpen}
		<div
			bind:this={panel}
			id={helpId}
			role="dialog"
			aria-label={displayedDocument.title}
			tabindex="-1"
			style={panelStyle}
			class="fixed z-[100] flex flex-col overflow-hidden rounded-box border border-base-300 bg-base-100 text-base-content shadow-2xl outline-none"
			onmouseenter={clearCloseTimer}
			onmouseleave={() => scheduleClose()}
			onfocusin={clearCloseTimer}
			onfocusout={handlePanelFocusOut}
		>
			<div
				class="flex shrink-0 items-center justify-between gap-3 border-b border-base-300 bg-base-200/70 px-4 py-3"
			>
				<div class="min-w-0">
					<span class="block text-[0.6875rem] font-semibold tracking-wider opacity-60">
						{displayedDocument.label ?? '文档'}
					</span>
					<strong class="mt-0.5 block text-sm">{displayedDocument.title}</strong>
				</div>
				<button
					type="button"
					class="btn btn-ghost btn-square btn-xs shrink-0"
					aria-label={`关闭${displayedDocument.label ?? '文档'}`}
					onclick={() => closeHelp({ restoreFocus: true })}
				>
					✕
				</button>
			</div>

			<!-- svelte-ignore a11y_click_events_have_key_events, a11y_no_static_element_interactions -->
			<div
				bind:this={documentBody}
				class="markdown-doc prose prose-sm max-w-none overflow-y-auto overscroll-contain px-4 py-3"
				onclick={handleDocumentClick}
			>
				<!-- eslint-disable-next-line svelte/no-at-html-tags -- 仓库内静态 Markdown 经 marked 渲染，原始 HTML 已转义 -->
				{@html renderedDocument}
			</div>
		</div>
	{/if}
</div>

<style>
	.markdown-doc {
		--tw-prose-body: var(--color-base-content);
		--tw-prose-headings: var(--color-base-content);
		--tw-prose-lead: color-mix(in oklab, var(--color-base-content) 80%, transparent);
		--tw-prose-links: var(--color-primary);
		--tw-prose-bold: var(--color-base-content);
		--tw-prose-counters: color-mix(in oklab, var(--color-base-content) 65%, transparent);
		--tw-prose-bullets: color-mix(in oklab, var(--color-base-content) 45%, transparent);
		--tw-prose-hr: var(--color-base-300);
		--tw-prose-quotes: var(--color-base-content);
		--tw-prose-quote-borders: var(--color-primary);
		--tw-prose-captions: color-mix(in oklab, var(--color-base-content) 65%, transparent);
		--tw-prose-kbd: var(--color-base-content);
		--tw-prose-code: var(--color-base-content);
		--tw-prose-pre-code: var(--color-base-content);
		--tw-prose-pre-bg: var(--color-base-200);
		--tw-prose-th-borders: var(--color-base-300);
		--tw-prose-td-borders: var(--color-base-300);
		scrollbar-gutter: stable;
	}

	.markdown-doc :global(h1),
	.markdown-doc :global(h2),
	.markdown-doc :global(h3),
	.markdown-doc :global(h4) {
		letter-spacing: -0.01em;
	}

	.markdown-doc :global(a) {
		text-underline-offset: 2px;
	}

	.markdown-doc :global(:not(pre) > code) {
		border-radius: 0.3rem;
		background: color-mix(in oklab, var(--color-base-content) 8%, transparent);
		padding: 0.1rem 0.3rem;
		font-weight: 500;
	}

	.markdown-doc :global(:not(pre) > code::before),
	.markdown-doc :global(:not(pre) > code::after) {
		content: none;
	}

	.markdown-doc :global(pre) {
		border: 1px solid var(--color-base-300);
		border-radius: 0.5rem;
		font-size: 0.75rem;
		line-height: 1.55;
	}

	.markdown-doc :global(blockquote) {
		border-radius: 0 0.4rem 0.4rem 0;
		background: color-mix(in oklab, var(--color-base-content) 5%, transparent);
		padding: 0.35rem 0.8rem;
		font-style: normal;
	}

	.markdown-doc :global(blockquote p::before),
	.markdown-doc :global(blockquote p::after) {
		content: none;
	}

	.markdown-doc :global(.markdown-table-wrap) {
		overflow-x: auto;
		margin: 0.9em 0;
		border: 1px solid var(--color-base-300);
		border-radius: 0.5rem;
	}

	.markdown-doc :global(.markdown-table-wrap > table) {
		width: 100%;
		margin: 0;
		font-size: 0.8125rem;
	}

	.markdown-doc :global(.markdown-table-wrap th),
	.markdown-doc :global(.markdown-table-wrap td) {
		padding: 0.45rem 0.65rem;
		vertical-align: top;
	}

	.markdown-doc :global(.markdown-table-wrap th) {
		background: color-mix(in oklab, var(--color-base-content) 5%, transparent);
	}
</style>
