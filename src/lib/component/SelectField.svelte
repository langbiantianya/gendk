<script>
	let { data } = $props();
</script>

<label class="block w-full">
	<span class="mb-2 block text-sm font-semibold">{data.label}</span>
	<select
		name={data.key}
		class="select validator w-full"
		required={data?.validate?.required}
	>
		{#each data.options ?? [] as option}
			<option value={option.value} selected={option.default}>
				{option.label}
			</option>
		{/each}
	</select>
	<span class="validator-hint">{data?.validate?.required && '必填'}</span>
</label>
