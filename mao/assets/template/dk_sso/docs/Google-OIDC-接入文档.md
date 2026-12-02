# Google OIDC 单点登录接入文档

## 1. 文档说明

本文档描述通过 Google OpenID Connect 授权码模式接入神策平台 SSO。项目通过以下配置启用：

```yaml
sso:
  provider: google
  protocol: oidc
```

Google 完成认证后，项目使用统一 OIDC UserInfo 获取用户资料，并继续复用 `ssocommon`
的 `LoginService` 完成账号校验、项目权限判断和最终跳转。

> Client Secret、授权码、access token、ID Token 和用户资料不得写入日志或提交到仓库。

## 2. 能力说明

| 能力 | 支持情况 |
|------|----------|
| Google 账号 OIDC 登录 | 支持 |
| Google Workspace 账号登录 | 支持 |
| Google UserInfo 读取 | 支持 |
| 邮箱、姓名、稳定 subject 映射 | 支持 |
| 用户名密码登录 | 不支持 |

默认用户名按 `preferred_username`、`email`、`name` 的顺序回退。Google UserInfo 通常不返回
`preferred_username`，因此实际通常使用邮箱作为神策用户名。

## 3. 登录流程

```text
浏览器
  -> GET /api/sso/authorize?redirect_uri=<平台回调地址>
  -> Google OAuth2/OIDC 授权页
  -> GET /api/sso/login?code=<一次性授权码>&state=<加密状态>
  -> POST oauth2.googleapis.com/token 兑换 access token
  -> GET openidconnect.googleapis.com/v1/userinfo
  -> ssocommon LoginService 完成神策账号登录
  -> 返回神策平台
```

## 4. Google Cloud 配置

1. 登录 Google Cloud Console。
2. 选择或创建项目，进入“API 和服务 > OAuth 同意屏幕”。
3. 配置 User Type、应用名称、支持邮箱和授权范围。
4. 进入“凭据 > 创建凭据 > OAuth 客户端 ID”。
5. 应用类型选择“Web 应用”。
6. 在“已获授权的重定向 URI”中添加：

   ```text
   ${SSO_PUBLIC_BASE_URL}/api/sso/login
   ```

7. 记录 Client ID 和 Client Secret。

回调地址必须与 `sso.callback` 完全一致。Google Workspace 管理员还应确认应用允许目标
组织用户登录。

## 5. 应用配置

```yaml
sso:
  provider: google
  protocol: oidc
  callback: "https://sso.example.com/api/sso/login"
  google:
    oidc:
      client_id: "${GOOGLE_CLIENT_ID:}"
      client_secret: "${GOOGLE_CLIENT_SECRET:}"
      scope: "openid profile email"
      authorization_url: "https://accounts.google.com/o/oauth2/v2/auth"
      token_url: "https://oauth2.googleapis.com/token"
      user_info_url: "https://openidconnect.googleapis.com/v1/userinfo"
```

| 配置项 | 必填 | 说明 |
|--------|------|------|
| `sso.callback` | 是 | Google 授权完成后的回调地址 |
| `sso.google.oidc.client_id` | 是 | OAuth Web 客户端 Client ID |
| `sso.google.oidc.client_secret` | 是 | OAuth Web 客户端 Client Secret |
| `sso.google.oidc.scope` | 否 | 默认 `openid profile email` |
| `sso.google.oidc.authorization_url` | 否 | Google 授权地址 |
| `sso.google.oidc.token_url` | 否 | Google Token 地址 |
| `sso.google.oidc.user_info_url` | 否 | Google UserInfo 地址 |

## 6. OIDC 接口

### 6.1 授权

```http
GET https://accounts.google.com/o/oauth2/v2/auth
```

当前服务使用以下主要参数：

| 参数 | 说明 |
|------|------|
| `client_id` | Google Client ID |
| `response_type` | 固定为 `code` |
| `redirect_uri` | 当前服务的 `sso.callback` |
| `scope` | 默认 `openid profile email` |
| `state` | 加密后的神策平台回调地址 |

### 6.2 兑换 Token

```http
POST https://oauth2.googleapis.com/token
Content-Type: application/x-www-form-urlencoded
```

服务使用授权码、Client ID、Client Secret 和回调地址完成兑换。

### 6.3 获取用户信息

```http
GET https://openidconnect.googleapis.com/v1/userinfo
Authorization: Bearer <access_token>
```

常用响应字段：

```json
{
  "sub": "1234567890",
  "name": "Alice",
  "email": "alice@example.com",
  "email_verified": true,
  "picture": "https://example.com/avatar.png"
}
```

## 7. 用户字段映射

| 神策用户字段 | Google 来源 | 说明 |
|--------------|-------------|------|
| `subject` | `sub` | Google 账号稳定唯一标识 |
| `username` | `preferred_username` / `email` / `name` | 按顺序回退 |
| `user_cname` | `name` | 用户显示名称 |
| `email` | `email` | Google 返回的邮箱 |

生产环境建议使用企业邮箱作为平台用户名，并确保 Google Workspace 邮箱与神策账号一致。
如果使用个人 Gmail，应确认邮箱不会因账号变更而失去稳定映射关系。

## 8. 验证与排错

1. 确认 `/api/sso/authorize` 跳转到 Google 授权页。
2. 确认 Google 回调到 `/api/sso/login`。
3. 检查日志中的 `SSO_OIDC_TOKEN_*` 和 `SSO_OIDC_USERINFO_*` 阶段。
4. 检查最终用户名是否与神策账号一致。

| 现象 | 排查方向 |
|------|----------|
| Google 提示 `redirect_uri_mismatch` | 检查 Cloud Console 重定向 URI 和 `sso.callback` |
| `client_secret` 错误 | 重新复制并轮换 Client Secret |
| Token 接口返回 `invalid_grant` | 授权码已过期、重复使用或回调地址不一致 |
| UserInfo 返回 401 | access token 无效、过期或 scope 缺少 `openid` |
| 用户名为空 | 检查 UserInfo 是否返回 `email`、`name` 等字段 |
| 平台找不到用户 | 检查邮箱映射和平台账号命名规则 |
| Workspace 用户被拒绝 | 检查 OAuth 同意屏幕、应用状态和组织访问策略 |

## 9. 安全要求

- `GOOGLE_CLIENT_SECRET` 必须保密并定期轮换。
- 不要记录 Client Secret、access token、授权码或完整用户资料。
- 生产环境必须使用 HTTPS，并严格校验回调地址。
- 需要限制组织范围时，应结合 Google Workspace 策略或平台账号白名单实施。
