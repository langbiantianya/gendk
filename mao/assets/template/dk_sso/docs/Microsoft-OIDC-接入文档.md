# Microsoft Entra ID OIDC 接入文档

## 1. 文档说明

本文档描述当前项目接入 Microsoft Entra ID（原 Azure AD）的标准 OIDC 流程。

OIDC 的授权码获取和 Token 兑换使用 OAuth2 授权码机制，但项目统一使用 OIDC
UserInfo 获取用户信息，不再维护单独的 Microsoft OAuth2 Provider 或 Graph `/me`
用户信息路径。

Microsoft SAML2 接入参考 [Microsoft SAML2 接入文档](Microsoft-SAML2-接入文档.md)。

## 2. 认证流程

```text
浏览器
  -> GET /api/sso/authorize?redirect_uri=<平台回调地址>
  -> Microsoft /authorize
  -> Microsoft 登录
  -> GET /api/sso/login?code=<code>&state=<state>
  -> POST Microsoft /token
  -> GET Microsoft OIDC /userinfo
  -> ssocommon LoginService
  -> 返回神策平台
```

## 3. 项目配置

```yaml
sso:
  provider: microsoft
  protocol: oidc
  callback: "${SSO_PUBLIC_BASE_URL}/api/sso/login"
  microsoft:
    tenant_id: "${MICROSOFT_TENANT_ID:}"
    oidc:
      base_url: "https://login.microsoftonline.com/{tenant_id}/oauth2/v2.0"
      client_id: "${MICROSOFT_CLIENT_ID:}"
      client_secret: "${MICROSOFT_CLIENT_SECRET:}"
      scope: "openid profile email User.Read"
      user_info_url: "https://graph.microsoft.com/oidc/userinfo"
```

### 配置项

| 配置项 | 必填 | 说明 |
|--------|------|------|
| `sso.provider` | 是 | 固定为 `microsoft` |
| `sso.protocol` | 是 | 固定为 `oidc` |
| `sso.callback` | 是 | Entra 应用的 Web 重定向 URI |
| `microsoft.tenant_id` | 是 | Directory ID；`common` 仅用于明确的多租户场景 |
| `microsoft.oidc.base_url` | 是 | Microsoft v2.0 OIDC Base URL |
| `microsoft.oidc.client_id` | 是 | Application (client) ID |
| `microsoft.oidc.client_secret` | 是 | 客户端密钥 Value |
| `microsoft.oidc.scope` | 否 | 默认 `openid profile email User.Read` |
| `microsoft.oidc.user_info_url` | 否 | 默认 Microsoft OIDC UserInfo 地址 |

### 环境变量

```bash
export SSO_PUBLIC_BASE_URL="https://sso.example.com"
export SSO_PROVIDER="microsoft"
export SSO_PROTOCOL="oidc"
export SSO_CALLBACK_URL="${SSO_PUBLIC_BASE_URL}/api/sso/login"

export MICROSOFT_TENANT_ID="<microsoft-tenant-id>"
export MICROSOFT_CLIENT_ID="<microsoft-client-id>"
export MICROSOFT_CLIENT_SECRET="<microsoft-client-secret>"
```

`SENSORS_OAUTH_CLIENT_ID` 和 `SENSORS_OAUTH_CLIENT_SECRET` 是神策平台访问当前 SSO
服务的兼容凭据，不是 Microsoft Client ID 或 Client Secret。

## 4. Microsoft Entra 应用配置

1. 登录 Microsoft Entra 管理后台。
2. 创建应用注册并选择支持的账户类型。
3. 在“身份验证”中添加 Web 平台重定向 URI：
   `${SSO_PUBLIC_BASE_URL}/api/sso/login`。
4. 在“API 权限”中授予 `openid`、`profile`、`email` 委托权限。
5. 在“令牌配置”中添加 `email`、`preferred_username` 等平台需要的可选声明。
6. 创建客户端密钥，并记录 `Value`、Application ID 和 Directory ID。

## 5. OIDC 接口

### 5.1 授权

```http
GET https://login.microsoftonline.com/{tenant_id}/oauth2/v2.0/authorize
```

主要参数：

| 参数 | 说明 |
|------|------|
| `client_id` | Microsoft Application ID |
| `response_type` | `code` |
| `redirect_uri` | `sso.callback` |
| `scope` | `openid profile email User.Read` |
| `state` | 加密后的神策平台回调地址 |

### 5.2 Token

```http
POST https://login.microsoftonline.com/{tenant_id}/oauth2/v2.0/token
Content-Type: application/x-www-form-urlencoded
```

请求包含 `grant_type=authorization_code`、`code`、`redirect_uri`、`client_id`、
`client_secret` 和 `scope`。

### 5.3 UserInfo

```http
GET https://graph.microsoft.com/oidc/userinfo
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
| `unsupported SSO implementation: MICROSOFT/OAUTH2` | 把 `sso.protocol` 改为 `oidc` |
| Microsoft 提示重定向地址不合法 | 检查应用注册中的 Web Redirect URI |
| Token 获取失败 | 检查 Tenant ID、Client ID、Client Secret 和 code 是否过期 |
| UserInfo 权限不足 | 检查 `openid profile email User.Read` 权限和用户同意状态 |
| 平台用户名为空 | 检查 `preferred_username`、`email` 可选声明 |
| 平台找不到用户 | 检查用户名映射与神策账号是否一致 |

## 7. 安全要求

- Client Secret 通过环境变量或密钥管理系统注入。
- 不要在日志或文档中记录授权码、Access Token、Refresh Token 或用户资料。
- 生产环境使用 HTTPS，并确保回调地址与 Entra 配置完全一致。
