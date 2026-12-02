<script>
	let { data } = $props();
</script>

<div class="w-full">
	<div class="mb-2 text-sm font-semibold">{data.label}</div>
	<div class="grid gap-2 sm:grid-cols-2">
	{#each data.options ?? [] as option}
		<label class="flex cursor-pointer items-center gap-2 rounded-lg border border-base-300 px-3 py-2 text-sm">
			<input
				name={data.key}
				class="checkbox validator"
				type="checkbox"
				value={option.value}
				checked={option.default}
				placeholder={data.tips}
			/>
			<span>{option.label}</span>
		</label>
	{/each}
	</div>
</div>
