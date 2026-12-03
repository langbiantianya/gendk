# QQ OAuth2 单点登录接入文档

## 1. 文档说明

本文档描述通过 QQ 互联（QQ Connect）OAuth2 授权码接入神策平台 SSO 的配置方式。
项目通过以下配置启用 QQ：

```yaml
sso:
  provider: qq
  protocol: oauth2
```

QQ 认证成功后，项目继续复用 `ssocommon` 的 `LoginService` 完成神策账号校验、项目权限
判断和最终跳转。

> App Key、授权码、access token、openid 和用户资料均不得写入日志或提交到仓库。

## 2. 能力说明

| 能力 | 支持情况 |
|------|----------|
| QQ 授权码登录 | 支持 |
| QQ 用户资料读取 | 支持 |
| openid / 昵称用户名映射 | 支持 |
| 用户名密码登录 | 不支持 |

QQ 用户资料接口不返回邮箱，默认使用 `openid` 作为神策用户名。只有确认昵称在目标用户
范围内唯一时，才应配置 `username_attribute: nickname`。

## 3. 登录流程

```text
浏览器
  -> GET /api/sso/authorize?redirect_uri=<平台回调地址>
  -> QQ 授权页
  -> GET /api/sso/login?code=<一次性授权码>&state=<加密状态>
  -> POST graph.qq.com/oauth2.0/token 兑换 access token
  -> GET graph.qq.com/oauth2.0/me 获取 openid
  -> GET graph.qq.com/user/get_user_info 获取昵称
  -> ssocommon LoginService 完成神策账号登录
  -> 返回神策平台
```

## 4. QQ 互联应用配置

1. 登录 QQ 互联管理中心，创建或选择网站应用。
2. 获取应用的 App ID 和 App Key。
3. 在回调地址中配置：

   ```text
   ${SSO_PUBLIC_BASE_URL}/api/sso/login
   ```

4. 申请 `get_user_info` 权限。
5. 确保应用审核通过，并且登录域名与回调域名符合 QQ 互联要求。

回调地址必须与配置中的 `sso.callback` 完全一致。

## 5. 应用配置

```yaml
sso:
  provider: qq
  protocol: oauth2
  callback: "https://sso.example.com/api/sso/login"
  qq:
    app_id: "${QQ_APP_ID:}"
    app_key: "${QQ_APP_KEY:}"
    oauth:
      scope: "get_user_info"
      authorization_url: "https://graph.qq.com/oauth2.0/authorize"
      token_url: "https://graph.qq.com/oauth2.0/token"
      open_id_url: "https://graph.qq.com/oauth2.0/me"
      user_info_url: "https://graph.qq.com/user/get_user_info"
      username_attribute: "openid"
```

| 配置项 | 必填 | 说明 |
|--------|------|------|
| `sso.callback` | 是 | QQ 授权完成后的回调地址 |
| `sso.qq.app_id` | 是 | QQ 互联 App ID |
| `sso.qq.app_key` | 是 | QQ 互联 App Key |
| `sso.qq.oauth.scope` | 否 | 默认 `get_user_info` |
| `sso.qq.oauth.authorization_url` | 否 | QQ 授权地址 |
| `sso.qq.oauth.token_url` | 否 | QQ token 地址 |
| `sso.qq.oauth.open_id_url` | 否 | QQ openid 地址 |
| `sso.qq.oauth.user_info_url` | 否 | QQ 用户资料地址 |
| `sso.qq.oauth.username_attribute` | 否 | `openid` 或 `nickname`，默认 `openid` |

## 6. 接口说明

### 6.1 发起授权

服务跳转到 QQ 授权地址，主要参数如下：

| 参数 | 说明 |
|------|------|
| `client_id` | QQ App ID |
| `response_type` | 固定为 `code` |
| `redirect_uri` | 当前服务的 `sso.callback` |
| `scope` | 默认 `get_user_info` |
| `state` | 加密后的神策平台回调地址 |

### 6.2 兑换 Token

```http
POST https://graph.qq.com/oauth2.0/token?fmt=json
Content-Type: application/x-www-form-urlencoded
```

服务使用 `client_id`、`client_secret`、`code`、`redirect_uri` 和
`grant_type=authorization_code` 完成兑换。

### 6.3 获取 openid 和用户资料

```http
GET https://graph.qq.com/oauth2.0/me?access_token=<token>&fmt=json
GET https://graph.qq.com/user/get_user_info?access_token=<token>&oauth_consumer_key=<app-id>&openid=<openid>&fmt=json
```

## 7. 用户字段映射

| 神策用户字段 | QQ 来源 | 说明 |
|--------------|---------|------|
| `subject` | `qq:<app_id>:<openid>` | 应用范围内的稳定身份 |
| `username` | `username_attribute` | 默认 `openid` |
| `user_cname` | `nickname` | 为空时回退到用户名 |
| `email` | 无 | QQ 用户资料不提供邮箱 |

生产环境建议使用 `openid`，通过神策账号关联或账号创建策略建立平台用户。昵称可能重复
或被用户修改，不适合作为默认账号标识。

## 8. 验证与排错

1. 确认 `/api/sso/authorize` 能跳转到 QQ 授权页。
2. 确认 QQ 回调到 `/api/sso/login`，且回调地址与 `sso.callback` 一致。
3. 检查日志中的 `SSO_QQ_TOKEN_*`、`SSO_QQ_OPENID_*` 和 `SSO_QQ_USERINFO_*` 阶段。
4. 确认最终用户名符合平台账号映射规则。

| 现象 | 排查方向 |
|------|----------|
| `sso.qq.app_id is required` | 检查 `QQ_APP_ID` |
| `sso.qq.app_key is required` | 检查 `QQ_APP_KEY` |
| Token 兑换失败 | 检查 App ID、App Key、回调地址和授权码是否重复使用 |
| openid 为空 | 检查授权 scope、应用审核状态和 QQ 接口响应 |
| 用户资料读取失败 | 检查 `get_user_info` 权限和应用可用范围 |
| 平台找不到用户 | 检查 `username_attribute` 与平台账号是否一致 |

## 9. 安全要求

- `QQ_APP_KEY` 必须保密并定期轮换。
- 不要记录 App Key、access token、授权码或完整用户资料。
- 生产环境必须使用 HTTPS，并严格校验回调地址。
- 不建议使用昵称作为唯一用户名。
