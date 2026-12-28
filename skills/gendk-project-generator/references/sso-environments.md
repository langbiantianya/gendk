# SSO 环境配置

`dk_sso` 模板的 `SSOEnvironments` 字段是一个非空数组，每个元素对应一个环境，并生成一份 `application-<环境名>.yml`。在传给 `scripts/generate.mjs` 的原始值 JSON 中，可以直接写数组，也可以写数组的 JSON 字符串；命令行会自动补齐未填写的公共默认值，并将数组序列化后交给生成器。

## 公共字段

| 字段            | 说明                                                                                                                                        |
| --------------- | ------------------------------------------------------------------------------------------------------------------------------------------- |
| `name`          | 环境名，仅允许字母、数字、下划线、中划线和点，且不能重复。省略时第一个环境为 `local`，后续为 `env2`、`env3` 等。                            |
| `provider`      | `microsoft`、`okta`、`google`、`generic`、`wecom`、`feishu`、`qq`、`wechat` 之一，默认 `microsoft`。                                        |
| `protocol`      | 接入协议。省略时按提供商选择默认协议，见下表。                                                                                              |
| `publicBaseURL` | SSO 服务的浏览器可访问公网地址，例如 `https://sso.example.com`。该值同时用于神策平台的 `SSO_PUBLIC_BASE_URL` 和 `SENSORS_PUBLIC_BASE_URL`。 |
| `sendMetrics`   | 是否上报 Prometheus 指标，`true` 或 `false`。省略时第一个环境为 `false`，后续环境为 `true`。                                                |

## 提供商与协议

| `provider`  | 可选 `protocol`  | 默认协议 | 必填的提供商字段                                                                                                          |
| ----------- | ---------------- | -------- | ------------------------------------------------------------------------------------------------------------------------- |
| `microsoft` | `oidc`、`saml2`  | `oidc`   | OIDC：`microsoftTenantID`、`microsoftClientID`、`microsoftClientSecret`；SAML2：`microsoftTenantID`、`samlCertificate`    |
| `okta`      | `oidc`、`saml2`  | `oidc`   | OIDC：`oktaOrgURL`、`oktaClientID`、`oktaClientSecret`；SAML2：`oktaSAMLSSOURL`、`oktaSAMLIDPEntityID`、`samlCertificate` |
| `google`    | `oidc`           | `oidc`   | `googleClientID`、`googleClientSecret`                                                                                    |
| `generic`   | `oidc`、`oauth2` | `oidc`   | `genericAuthorizationURL`、`genericTokenURL`、`genericUserInfoURL`、`genericClientID`、`genericClientSecret`              |
| `wecom`     | `oauth2`         | `oauth2` | `wecomCorpID`、`wecomAgentID`、`wecomCorpSecret`、`wecomAuthorizationMode`（`web` 或 `qr`）                               |
| `feishu`    | `oauth2`         | `oauth2` | `feishuAppID`、`feishuAppSecret`、`feishuUsernameAttribute`                                                               |
| `qq`        | `oauth2`         | `oauth2` | `qqAppID`、`qqAppKey`、`qqUsernameAttribute`                                                                              |
| `wechat`    | `oauth2`         | `oauth2` | `wechatAppID`、`wechatAppSecret`、`wechatUsernameAttribute`                                                               |

其他可用字段：

- Okta OIDC：`oktaOIDCBaseURL` 可覆盖默认的 `<orgURL>/oauth2/default/v1`。
- Microsoft SAML2：`microsoftSAMLSSOURL`、`microsoftSAMLIDPEntityID` 可按 IdP 元数据覆盖。
- SAML2：`ssoEntityID` 省略时使用 SSO 回调地址，`ssoAudience` 省略时使用 Entity ID；`samlDecryptEncryptedAssertion` 为 `true` 时必须同时提供 `samlDecryptionPrivateKey`。
- 通用 OIDC/OAuth2：`genericScope` 在 OIDC 下省略时使用 `openid profile email`，在 OAuth2 下省略时不发送。

通用 OIDC/OAuth2 的 Claim 字段填写的是 **IdP UserInfo JSON 中的字段路径**，支持点号访问嵌套字段：

| 字段                      | 默认值               | 含义                                                                                    |
| ------------------------- | -------------------- | --------------------------------------------------------------------------------------- |
| `genericSubjectClaim`     | `sub`                | 从 IdP UserInfo 读取用户唯一标识，映射为内部属性 `sub`，不用于匹配神策登录账号。        |
| `genericUsernameClaim`    | `preferred_username` | 从 IdP UserInfo 读取登录用户名，该值转换为神策登录用户名 `username`，用于匹配神策账号。 |
| `genericDisplayNameClaim` | `name`               | 从 IdP UserInfo 读取显示名称，转换为神策用户姓名 `user_cname`。                         |
| `genericEmailClaim`       | `email`              | 从 IdP UserInfo 读取邮箱，转换为神策用户邮箱 `email`。                                  |

具体凭据位置、回调地址和提供商控制台配置，以 `references/templates/dk_sso/docs/` 下对应文档为准。

## 示例

```json
{
	"ProjectName": "dk_demo_sso",
	"SSOEnvironments": [
		{
			"name": "local",
			"provider": "generic",
			"protocol": "oidc",
			"publicBaseURL": "https://sso.example.com",
			"genericAuthorizationURL": "https://idp.example.com/oauth2/authorize",
			"genericTokenURL": "https://idp.example.com/oauth2/token",
			"genericUserInfoURL": "https://idp.example.com/oauth2/userinfo",
			"genericClientID": "example-client-id",
			"genericClientSecret": "example-client-secret"
		}
	]
}
```
