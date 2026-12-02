<script>
	let { data } = $props();
	const validator = $derived(data?.validate?.validatorExpr ?? data?.validate?.ValidatorExpr);
</script>

<label class="block w-full">
	<span class="mb-2 block text-sm font-semibold">{data.label}</span>
	<input
		name={data.key}
		type="text"
		class="input validator w-full"
		required={data?.validate?.required}
		placeholder={data?.tips}
		pattern={validator?.rule || undefined}
	/>
	<span class="validator-hint">
		{data?.validate?.required && '必填。'}
		{validator?.message}
	</span>
</label>
