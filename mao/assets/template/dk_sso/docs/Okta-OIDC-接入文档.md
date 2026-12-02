# Okta OIDC 接入文档

## 1. 文档说明

本文档描述当前项目接入 Okta 标准 OIDC 的配置和流程。

OIDC 使用 OAuth2 授权码机制获取 Token，用户信息统一通过标准 OIDC UserInfo
接口读取。项目不再维护单独的 Okta OAuth2 Provider。

Okta SAML2 接入参考 [Okta SAML2 接入文档](Okta-SAML2-接入文档.md)。

## 2. 认证流程

```text
浏览器
  -> GET /api/sso/authorize?redirect_uri=<平台回调地址>
  -> Okta /authorize
  -> Okta 登录
  -> GET /api/sso/login?code=<code>&state=<state>
  -> POST Okta /token
  -> GET Okta /userinfo
  -> ssocommon LoginService
  -> 返回神策平台
```

## 3. 项目配置

```yaml
sso:
  provider: okta
  protocol: oidc
  callback: "${SSO_PUBLIC_BASE_URL}/api/sso/login"
  okta:
    org_url: "${OKTA_ORG_URL:}"
    oidc:
      base_url: "${OKTA_OIDC_BASE_URL:}"
      client_id: "${OKTA_CLIENT_ID:}"
      client_secret: "${OKTA_CLIENT_SECRET:}"
      scope: "openid profile email"
      user_info_url: ""
```

### 配置项

| 配置项 | 必填 | 说明 |
|--------|------|------|
| `sso.provider` | 是 | 固定为 `okta` |
| `sso.protocol` | 是 | 固定为 `oidc` |
| `sso.callback` | 是 | Okta Sign-in redirect URI |
| `okta.org_url` | 是 | Okta 组织地址 |
| `okta.oidc.base_url` | 否 | 留空时使用 `{org_url}/oauth2/default/v1` |
| `okta.oidc.client_id` | 是 | Okta Client ID |
| `okta.oidc.client_secret` | 是 | Okta Client Secret |
| `okta.oidc.scope` | 否 | 默认 `openid profile email` |
| `okta.oidc.user_info_url` | 否 | 留空时使用 `{base_url}/userinfo` |

### 环境变量

```bash
export SSO_PUBLIC_BASE_URL="https://sso.example.com"
export SSO_PROVIDER="okta"
export SSO_PROTOCOL="oidc"
export SSO_CALLBACK_URL="${SSO_PUBLIC_BASE_URL}/api/sso/login"

export OKTA_ORG_URL="https://example.okta.com"
export OKTA_OIDC_BASE_URL="https://example.okta.com/oauth2/default/v1"
export OKTA_CLIENT_ID="<okta-client-id>"
export OKTA_CLIENT_SECRET="<okta-client-secret>"
```

`SENSORS_OAUTH_CLIENT_ID` 和 `SENSORS_OAUTH_CLIENT_SECRET` 是神策平台访问当前 SSO
服务的兼容凭据，不是 Okta Client ID 或 Client Secret。

## 4. Okta 应用配置

1. 在 Okta 创建 OIDC Web Application。
2. 在 Sign-in redirect URI 中加入 `${SSO_PUBLIC_BASE_URL}/api/sso/login`。
3. 授权类型启用 Authorization Code。
4. 配置 `openid`、`profile`、`email` scope。
5. 确保 `preferred_username`、`email` 等用户声明可用。
6. 记录 Client ID、Client Secret 和授权服务器 Base URL。

## 5. OIDC 接口

### 5.1 授权

```http
GET {OKTA_OIDC_BASE_URL}/authorize
```

主要参数：

| 参数 | 说明 |
|------|------|
| `client_id` | Okta Client ID |
| `response_type` | `code` |
| `redirect_uri` | `sso.callback` |
| `scope` | `openid profile email` |
| `state` | 加密后的神策平台回调地址 |

### 5.2 Token

```http
POST {OKTA_OIDC_BASE_URL}/token
Content-Type: application/x-www-form-urlencoded
```

请求包含 `grant_type=authorization_code`、`code`、`redirect_uri`、`client_id`、
`client_secret` 和 `scope`。

### 5.3 UserInfo

```http
GET {OKTA_OIDC_BASE_URL}/userinfo
Authorization: Bearer <access_token>
```

用户映射：

- 用户名优先使用 `preferred_username`，回退到 `email`、`name`。
- 显示名称使用 `name`。
- 邮箱使用 `email`，回退到 `preferred_username`。
- 唯一标识使用 `sub`。

## 6. 常见问题

| 现象 | 排查方向 |
|------|----------|
| `unsupported SSO implementation: OKTA/OAUTH2` | 把 `sso.protocol` 改为 `oidc` |
| Okta 提示 redirect URI 不匹配 | 检查应用 Sign-in redirect URI |
| Token 获取失败 | 检查 Client ID、Secret、授权服务器和 code |
| UserInfo 返回 401 | 检查 Token scope、授权服务器和用户声明 |
| 平台用户名为空 | 检查 `preferred_username` 和 `email` claim |
| 平台找不到用户 | 检查用户名映射与神策账号是否一致 |

## 7. 安全要求

- Client Secret 通过环境变量或密钥管理系统注入。
- 不要在日志或文档中记录授权码、Access Token、Refresh Token 或用户资料。
- 生产环境使用 HTTPS，并确保回调地址与 Okta 配置完全一致。
