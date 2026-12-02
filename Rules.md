# 模板规则约定

本文档定义 `mao/assets/rules/*.json` 与 `mao/assets/template/*` 的契约。规则的消费方是
`mao/cmd/rules`、`mao/cmd/template` 和 Svelte 前端。

## 1. 目录与命名

规则文件和模板目录一一对应：

```text
mao/assets/rules/<模板名称>.json
mao/assets/template/<模板名称>/
```

- `<模板名称>` 必须相同。
- 规则文件名同时是前端预处理钩子的查找名称。
- 模板目录名称不包含扩展名和额外后缀。
- 所有模板文件都位于模板目录内，渲染后的路径相对于模板目录根节点。
- 模板中如果包含 `go.mod`，打包时 Go 会忽略其上级目录，因此源文件需要改名，并在
  `path` 中改回 `go.mod`。当前约定使用 `gosss.mod`。

## 2. 规则文件基本结构

```json
{
	"version": 1,
	"name": "java spring boot 2",
	"group": "定开web",
	"outputName": "{{.ProjectName}}.zip",
	"components": [],
	"derived": [],
	"variable": [],
	"path": []
}
```

| 字段         | 必填 | 说明                                       |
| ------------ | ---- | ------------------------------------------ |
| `version`    | 是   | 规则协议版本，当前只支持 `1`。             |
| `name`       | 是   | 前端展示名称，也是后端查找规则的唯一键。   |
| `group`      | 是   | 前端分组名称。                             |
| `outputName` | 是   | ZIP 下载文件名模板，使用 `text/template`。 |
| `components` | 是   | 前端表单组件，不能为空。                   |
| `derived`    | 否   | 按数组顺序计算的派生字段。                 |
| `variable`   | 否   | 文件内容渲染和文件替换规则。               |
| `path`       | 否   | ZIP 内路径、文件名和条件写入规则。         |

规则在应用启动时加载和校验。以下情况会直接判定规则无效：

- `version` 不是 `1`。
- 模板目录不存在。
- `name`、`group`、`outputName` 或 `components` 为空。
- 组件 `key` 重复，或使用未知组件类型。
- 选择组件的 `options` 为空，或 `option.label`、`option.value` 为空。
- `select` 组件配置了多个默认选项。
- 组件的 `when` 条件为空，或 `condition.key`、`condition.equals` 为空。
- 某个 `option.when` 条件为空。
- `file`、`generated` 类型的变量没有 `key`。
- 派生字段没有 `key`、没有 `template`，或派生字段 `key` 重复。
- 路径规则没有可执行的 `target`、`valueKey` 或条件。

## 3. 表单组件

组件按 `components` 数组顺序展示。`key` 在单个规则内必须唯一，并作为字段传给后端。

目前支持以下类型：

- `text`：单行文本输入。
- `password`：密码输入，前端使用密码框遮罩内容。
- `textarea`：多行文本输入，适合证书、私钥等较长内容。
- `file`：文件输入，前端读取为 Base64。
- `select`：下拉选择。
- `checkbox`：多选，提交时为字符串数组。

```json
{
	"label": "Java 版本",
	"tips": "选择项目使用的 JDK",
	"type": "select",
	"key": "JdkVersion",
	"options": [
		{ "label": "JDK 1.8", "value": "8", "default": true },
		{ "label": "JDK 17", "value": "17" }
	],
	"validate": {
		"required": true
	}
}
```

`options[].default` 用于指定默认选项。`select` 最多只能有一个默认项；没有默认项时，
浏览器默认选中第一项。

### 条件显示

组件可通过 `when` 根据其他字段的当前值决定是否显示。多个条件之间是“且”关系，
每个条件内部的 `equals` 数组是“或”关系：

```json
{
	"label": "SAML 解密私钥",
	"type": "textarea",
	"key": "SAMLDecryptionPrivateKey",
	"when": [
		{ "key": "SSOProtocol", "equals": ["saml2"] },
		{ "key": "SAMLDecryptEncryptedAssertion", "equals": ["true"] }
	],
	"validate": { "required": true }
}
```

上例只有在协议为 SAML 2.0 且启用了加密断言时才显示并校验私钥。条件的 `key`
应指向同一规则中排在当前组件之前的字段。选择变化后，前端会重新计算可见组件和选项；
不再可见的字段不会出现在提交给生成器的数据中，因此后端 `derived`、`variable` 和
`path` 不应依赖被隐藏的字段。

选项也可以使用 `when` 条件，从同一下拉框中过滤不适用于当前场景的协议或模式：

```json
{
	"label": "接入方式",
	"type": "select",
	"key": "SSOProtocol",
	"options": [
		{
			"label": "OIDC",
			"value": "oidc",
			"default": true,
			"when": [{ "key": "SSOProvider", "equals": ["microsoft", "okta", "google"] }]
		},
		{
			"label": "SAML 2.0",
			"value": "saml2",
			"when": [{ "key": "SSOProvider", "equals": ["microsoft", "okta"] }]
		},
		{
			"label": "OAuth 2.0",
			"value": "oauth2",
			"when": [{ "key": "SSOProvider", "equals": ["wecom", "feishu", "qq", "wechat"] }]
		}
	]
}
```

当上游选择变化导致当前选项不再可用时，前端会切换到当前可用选项中第一个带
`default` 的选项；没有默认选项时切换到第一项。切换模板时，表单恢复为新规则的默认值。

`text`、`password`、`textarea`、`file`、`select`、`checkbox` 都支持 `when`，
`select` 和 `checkbox` 的 `options` 还支持选项级 `when`。

### 校验

`validate.required` 表示必填。`validate.validatorExpr` 目前只支持正则表达式：

```json
{
	"validate": {
		"required": true,
		"validatorExpr": {
			"type": "pattern",
			"rule": "^[A-Za-z][A-Za-z0-9_-]*$",
			"message": "只能使用字母、数字、下划线和中划线，且必须以字母开头"
		}
	}
}
```

旧规则中的 `ValidatorExpr` 仍兼容，但新规则必须使用 `validatorExpr`。

## 4. 派生字段

`derived` 在表单数据经过前端钩子处理后、文件渲染前执行。数组顺序就是执行顺序，后面的
表达式可以读取前面刚刚生成的字段。

```json
"derived": [
  { "key": "JdkVersion", "template": "{{ javaVersion .JdkVersion }}" },
  { "key": "JdkVersionNumber", "template": "{{ javaVersionNumber .JdkVersion }}" },
  { "key": "Libs", "template": "{{ gradleDependencies .JdkVersion .Libs }}" }
]
```

派生表达式使用 Go `text/template` 语法，并在 `missingkey=error` 模式下执行。表达式结果
会覆盖同名的输入字段，或新增一个渲染字段。

内置函数：

| 函数                 | 说明                                                                           |
| -------------------- | ------------------------------------------------------------------------------ |
| `javaVersion`        | 将 `8`、`17`、`JDK 1.8`、`JDK 17` 转换为 `VERSION_1_8` 或 `VERSION_17`。       |
| `javaVersionNumber`  | 将 JDK 选择转换为 `8` 或 `17`。                                                |
| `gradleDependencies` | 将复选框依赖名称转换为 `build.gradle.kts` 依赖块。第一个参数是 JDK 值。        |
| `samlMetadata`       | 使用 `(pemCA, entityID, endpoint, logoutEndpoint)` 生成 SAML SP metadata XML。 |
| `lastPathSegment`    | 返回 URL 路径的最后一个非空片段。                                              |

例如，SAML 规则可以用以下派生字段替换旧版生成器中的专用代码：

```json
{
	"key": "Sp",
	"template": "{{ samlMetadata .pemCA .EntityID .endpoint .logoutEndpoint }}"
}
```

## 5. 文件渲染

`variable` 控制模板文件内容；`path` 只控制 ZIP 内路径，不改变源文件查找路径。

```json
"variable": [
  { "filePath": "main.go", "type": "text" },
  { "filePath": "src/main/resources/saml/idp_metadata.xml", "key": "idpXml", "type": "file" },
  { "filePath": "src/main/resources/saml/sp_metadata.xml", "key": "Sp", "type": "generated" }
]
```

### 文件匹配

`filePath` 是相对于模板目录的路径，不允许以 `/` 开头。

- 普通字符串按完整路径匹配。
- `text` 类型可使用 Go `path.Match` 单段通配符，例如 `docs/*.md`。
- `file` 和 `generated` 类型必须使用具体路径，不能包含 `*`、`?` 或字符组。
- 匹配成功后才能应用对应的 `text`、`file` 或 `generated` 规则。

### 类型

| `type`      | 行为                                                                                              |
| ----------- | ------------------------------------------------------------------------------------------------- |
| `text`      | 用 Go `text/template` 渲染文件内容。省略 `type` 时默认为 `text`。                                 |
| `file`      | 将表单 `key` 对应的 Base64 文件解码后写入 `filePath`。如果 ZIP 中已有同名文件，则替换；否则追加。 |
| `generated` | 将派生字段或表单字段 `key` 的字符串内容写入 `filePath`，用于替换模板中的占位文件。                |

`text/template` 使用 `missingkey=error`，因此模板中的字段必须存在。需要输出字面量
`{{hosts}}` 时，应写成 `{{"{{hosts}}"}}`，不能依赖渲染器特殊处理。

`file` 和 `generated` 类型必须提供 `key`。

## 6. 路径规则

`path` 按数组顺序应用。`source` 是相对于模板目录的完整路径或路径中的关键字，所有出现
位置都会被替换。

```json
"path": [
  { "source": "moduleName", "valueKey": "ModuleName" },
  { "source": "gosss.mod", "target": "go.mod" },
  { "source": "vscode", "target": ".vscode" }
]
```

- 固定替换使用 `source` + `target`。
- 动态替换使用 `source` + `valueKey`，替换值来自表单或派生字段。
- `valueKey` 的值为空时生成失败。
- 目录和文件都会执行同一组路径规则。
- 生成后的路径不得是绝对路径，也不得包含 `..`。

### 条件路径

可以为路径规则增加条件。只有当路径包含 `source` 时才判断条件；条件不满足时，该目录或
文件不会写入 ZIP。

```json
{
	"source": "blueprint_2_1/data/template/nginx",
	"whenKey": "EnableNginx",
	"whenValues": ["true"]
}
```

上例中，`EnableNginx` 不是 `true` 时，所有包含该目录片段的路径都会被跳过。条件规则可以
不设置 `target`。

## 7. 前端数据钩子

可选的提交前处理放在：

```text
src/lib/process/<规则文件名>.js
```

默认导出对象可以包含两种函数：

- `process<字段Key>(value, allValues, ruleData)`：处理单个字段。
- `processGlobal(allValues, ruleData)`：处理完整表单，最后执行。

函数可以返回普通值或 `Promise`。处理结果必须保持以下格式：

```js
{
  type: 'text' | 'file',
  value: any
}
```

示例：

```js
export function processLibs(value, allValues, ruleData) {
	return {
		type: 'text',
		value: Array.isArray(value.value) ? value.value.join(',') : value.value
	};
}

export function processGlobal(allValues) {
	return allValues;
}

export default {
	processLibs,
	processGlobal
};
```

钩子不是必需的。没有钩子文件时，原始表单数据直接提交。

## 8. 完整渲染顺序

一次生成严格按以下顺序执行：

1. 浏览器读取 `components` 并生成表单。
2. 根据当前表单值计算组件级和选项级 `when`，只展示匹配的字段和选项。
3. `file` 字段读取为 Base64；`checkbox` 字段读取为字符串数组；隐藏字段不提交。
4. 执行可选的 `process<Key>` 和 `processGlobal` 钩子。
5. 校验每个字段仍为合法的 `{ type, value }`。
6. 后端加载规则并执行 `derived`，每项都能读取前面生成的字段。
7. 遍历模板目录，对每个路径应用 `path`。条件不满足则跳过。
8. 根据 `variable` 替换文件内容；没有内容规则的二进制文件原样写入。
9. 追加模板目录中不存在、但由 `file` 规则提供的新文件。
10. 使用 `outputName` 渲染下载文件名并生成 ZIP。

## 9. 完整规则示例

```json
{
	"version": 1,
	"name": "java spring boot 2",
	"group": "定开web",
	"outputName": "{{.ProjectName}}.zip",
	"derived": [
		{ "key": "JdkVersion", "template": "{{ javaVersion .JdkVersion }}" },
		{ "key": "JdkVersionNumber", "template": "{{ javaVersionNumber .JdkVersion }}" },
		{ "key": "Libs", "template": "{{ gradleDependencies .JdkVersion .Libs }}" }
	],
	"components": [
		{
			"label": "项目名称",
			"tips": "dk_demo",
			"type": "text",
			"key": "ProjectName",
			"validate": { "required": true }
		},
		{
			"label": "模块名称",
			"tips": "demo",
			"type": "text",
			"key": "ModuleName",
			"validate": { "required": true }
		},
		{
			"label": "Java 版本",
			"tips": "Java version",
			"type": "select",
			"key": "JdkVersion",
			"options": [
				{ "label": "JDK 1.8", "value": "8", "default": true },
				{ "label": "JDK 17", "value": "17" }
			],
			"validate": { "required": true }
		},
		{
			"label": "nginx渲染模板",
			"tips": "是否生成 nginx 蓝图文件",
			"type": "select",
			"key": "EnableNginx",
			"options": [
				{ "label": "是", "value": "true" },
				{ "label": "否", "value": "false", "default": true }
			],
			"validate": { "required": true }
		}
	],
	"variable": [
		{ "filePath": "README.md", "type": "text" },
		{ "filePath": "build.gradle.kts", "type": "text" },
		{ "filePath": "settings.gradle.kts", "type": "text" },
		{ "filePath": "src/main/resources/application.yaml", "type": "text" }
	],
	"path": [
		{ "source": "moduleName", "valueKey": "ModuleName" },
		{ "source": "ProjectName", "valueKey": "ProjectName" },
		{ "source": "gitignore", "target": ".gitignore" },
		{
			"source": "blueprint_2_1/data/template/nginx",
			"whenKey": "EnableNginx",
			"whenValues": ["true"]
		}
	]
}
```
