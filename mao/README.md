# mao

本模块为实际的模板渲染引擎，借助webassembly在浏览器中提供支持，也可编译为可执行文件在其他地方使用。

完整规则格式和渲染顺序见 [Rules.md](../Rules.md)。

## TODO

- [x] 基础模板渲染
- [x] 提供接口给 js 调用
- [x] 文件以二进制的方式保存而不是文本

## JS 如何传递数据到引擎

`window.genZip` 接收以下 JSON 字符串：

```json
{
  "name": "模板名称",
  "data": {
    "组件key": {
      "type": "text",
      "value": "字段值或字符串数组"
    },
    "文件组件key": {
      "type": "file",
      "value": "文件内容的 Base64"
    }
  }
}
```

返回值是 JSON 字符串：

```json
{
  "fileName": "项目名.zip",
  "data": "ZIP 内容的 Base64"
}
```

失败时返回 `{ "error": "错误信息" }`。
