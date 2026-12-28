# 通用 OIDC / OAuth2 接入文档

本文档描述如何通过 `provider: generic` 接入不绑定具体供应商的标准 OIDC 或 OAuth2
身份提供商，例如自建 Keycloak、Auth0、Authentik、Casdoor 或其他兼容协议的服务。

## 1. 适用场景

| 场景                   | `protocol` | 用户信息来源                                 |
| ---------------------- | ---------- | -------------------------------------------- |
| 标准 OIDC 授权码登录   | `oidc`     | OIDC UserInfo，可使用标准 Claim              |
| 标准 OAuth2 授权码登录 | `oauth2`   | OAuth2 UserInfo，可按实际响应配置 Claim 路径 |

通用模式只依赖协议本身，不要求提供商是内置的 Microsoft、Okta、Google、企业微信、
飞书、QQ 或微信。它使用授权码模式，不包含前端 PKCE 流程。

## 2. 配置示例

OIDC：

```yaml
sso:
  provider: generic
  protocol: oidc
  callback: ${SSO_PUBLIC_BASE_URL}/api/sso/login
  generic:
    client_id: ${SSO_CLIENT_ID}
    client_secret: ${SSO_CLIENT_SECRET}
    authorization_url: https://idp.example.com/oauth2/authorize
    token_url: https://idp.example.com/oauth2/token
    user_info_url: https://idp.example.com/oauth2/userinfo
    scope: openid profile email
    subject_claim: sub
    username_claim: preferred_username
    display_name_claim: name
    email_claim: email
```

OAuth2：

```yaml
sso:
  provider: generic
  protocol: oauth2
  callback: ${SSO_PUBLIC_BASE_URL}/api/sso/login
  generic:
    client_id: ${SSO_CLIENT_ID}
    client_secret: ${SSO_CLIENT_SECRET}
    authorization_url: https://idp.example.com/oauth2/authorize
    token_url: https://idp.example.com/oauth2/token
    user_info_url: https://idp.example.com/api/userinfo
    scope: profile email
    subject_claim: data.user.id
    username_claim: data.user.login
    display_name_claim: data.user.name
    email_claim: data.user.email
```

生成器会在前端选择“通用 OIDC / OAuth2”后将上述字段写入对应环境的
`application-<环境名>.yml`，每个环境可以填写不同的端点、凭据和 Claim。

## 3. 配置字段

| 字段                         | 必填 | 说明                                                                                                               |
| ---------------------------- | ---- | ------------------------------------------------------------------------------------------------------------------ |
| `generic.client_id`          | 是   | IdP 分配的客户端 ID                                                                                                |
| `generic.client_secret`      | 是   | 客户端密钥，只写入当前环境的配置文件                                                                               |
| `generic.authorization_url`  | 是   | 浏览器跳转的授权端点                                                                                               |
| `generic.token_url`          | 是   | 使用授权码兑换 Token 的端点                                                                                        |
| `generic.user_info_url`      | 是   | 使用 Bearer access token 读取用户信息的端点                                                                        |
| `generic.scope`              | 否   | OIDC 留空时默认 `openid profile email`；OAuth2 留空时不发送 `scope` 参数                                           |
| `generic.subject_claim`      | 否   | IdP UserInfo JSON 中的用户唯一标识字段路径；映射为内部 `sub`，不用于匹配神策登录账号。默认 `sub`                   |
| `generic.username_claim`     | 否   | IdP UserInfo JSON 中的字段路径；读取值映射为神策登录用户名 `username`，用于匹配神策账号。默认 `preferred_username` |
| `generic.display_name_claim` | 否   | IdP UserInfo JSON 中的显示名称字段路径；映射为神策用户姓名 `user_cname`。默认 `name`                               |
| `generic.email_claim`        | 否   | IdP UserInfo JSON 中的邮箱字段路径；映射为神策用户邮箱 `email`。默认 `email`                                       |

以上四个 Claim 配置的都是 **IdP UserInfo 响应中的字段路径**，不是神策平台字段名。它们
的读取来源和映射结果如下：

| 配置项                       | 从 IdP UserInfo 读取                | 映射结果                                          | 是否用于神策登录 |
| ---------------------------- | ----------------------------------- | ------------------------------------------------- | ---------------- |
| `generic.subject_claim`      | 用户唯一标识，默认 `sub`            | 内部用户标识 `sub`                                | 否               |
| `generic.username_claim`     | 登录账号，默认 `preferred_username` | 神策登录用户名 `username` 和 `preferred_username` | 是               |
| `generic.display_name_claim` | 用户显示名，默认 `name`             | 神策用户姓名 `user_cname`                         | 否               |
| `generic.email_claim`        | 用户邮箱，默认 `email`              | 神策用户邮箱 `email`                              | 否               |

`subject_claim` 只用于标识 IdP 用户；需要转换为神策登录用户名的是 `username_claim`。
使用 OAuth2 接入时，请根据 IdP UserInfo 的实际响应设置 `username_claim`，确保该字段的值
对应神策平台中已存在或允许自动创建的账号。

Claim 支持点号访问嵌套字段，例如 `data.user.login`。未命中配置的 Claim 时，服务会依次
尝试 IdP UserInfo 中的常见字段：

- 用户唯一标识（内部 `sub`）：`sub`、`id`、`user_id`、`uid`
- 登录用户名（神策 `username`）：`preferred_username`、`username`、`login`、`email`、用户唯一标识
- 显示名（神策 `user_cname`）：`name`、`display_name`、`displayName`、`nickname`、登录用户名
- 邮箱（神策 `email`）：`email`、`mail`

## 4. 协议流程

1. 平台请求 `/api/sso/authorize`，SSO 服务生成并加密 `state`。
2. 浏览器跳转到 `generic.authorization_url`，携带 `client_id`、`response_type=code`、
   `redirect_uri`、`state`，以及非空时的 `scope`。
3. IdP 回调 `${SSO_PUBLIC_BASE_URL}/api/sso/login`。
4. SSO 服务向 `generic.token_url` 发送表单请求，携带授权码、回调地址和客户端凭据。
5. SSO 服务使用 `Authorization: Bearer <access_token>` 请求
   `generic.user_info_url`，并按 Claim 配置生成统一用户资料。
6. 后续账号校验、项目权限判断和跳转继续复用 `ssocommon` 的登录流程。

## 5. 接入检查

1. 在 IdP 中把 `${SSO_PUBLIC_BASE_URL}/api/sso/login` 配置为授权回调地址。
2. 确认 `authorization_url`、`token_url`、`user_info_url` 从 SSO 服务所在网络可访问。
3. 确认 Token 接口返回 JSON，并包含 `access_token` 字段。
4. 使用浏览器完成一次授权码登录，确认 UserInfo 中至少存在配置的用户名字段。
5. 查看日志中的 `SSO_GENERIC_AUTHORIZE_REQUEST`、`SSO_PROVIDER_TOKEN_EXCHANGE_*`
   和 `SSO_GENERIC_USERINFO_*` 阶段定位问题。

## 6. 常见问题

| 现象                            | 检查项                                                              |
| ------------------------------- | ------------------------------------------------------------------- |
| 授权页提示 `client_id` 无效     | 检查 `generic.client_id` 与 IdP 应用是否一致                        |
| Token 兑换返回 `invalid_grant`  | 检查回调地址是否完全一致、授权码是否过期或被重复使用                |
| Token 兑换返回 `invalid_client` | 检查客户端密钥，以及 IdP 是否允许表单方式提交 `client_secret`       |
| 登录提示找不到可用用户名        | 检查 `generic.username_claim` 是否为 UserInfo JSON 中实际存在的字段 |
| 嵌套用户信息读取不到            | 使用点号路径配置 Claim，例如 `data.user.login`                      |
