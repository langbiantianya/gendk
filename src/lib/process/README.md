# 表单数据钩子

可选文件 `src/lib/process/<规则文件名>.js` 会在提交给 WASM 前执行。

默认导出对象的 `process<字段Key>` 处理单个字段，`processGlobal` 处理完整表单。
详细约定见仓库根目录的 `Rules.md`。
