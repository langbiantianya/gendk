# 飞书 OAuth2 单点登录接入文档

## 1. 文档说明

本文档描述当前项目接入飞书（Feishu / Lark）单点登录的完整流程，包含：

- 飞书开放平台应用配置。
- OAuth2 授权码登录。
- 授权码兑换 access token。
- 获取飞书成员资料。
- 飞书用户字段到神策平台账号的映射。
- 神策平台 OAuth2 兼容接口配置和故障排查。

项目通过 `sso.provider: feishu` 和 `sso.protocol: oauth2` 启用飞书实现。
飞书认证完成后，当前项目继续复用 `ssocommon` 的 `LoginService` 完成账号校验、
项目权限判断和最终跳转。

> 文档中的域名、App ID、App Secret、授权码、Token 和用户资料均为占位符。
> 请勿把真实凭据、Token 或用户隐私数据提交到仓库。

## 2. 能力说明

| 能力 | 支持情况 |
|------|----------|
| 飞书 OAuth2 授权码登录 | 支持 |
| 浏览器登录页 / 飞书扫码登录 | 飞书授权页自动支持 |
| 飞书成员资料读取 | 支持 |
| 用户名按飞书字段映射 | 支持 |
| 使用 access token 直接读取用户资料 | 支持 `/api/sso/userinfo` |
| 用户名密码登录 | 不支持 |

项目默认使用飞书 v2 OAuth token 接口，并兼容根节点和 `data` 子节点两种 token
响应结构。

## 3. 登录流程

```text
浏览器
  -> GET /api/sso/authorize?redirect_uri=<平台回调地址>
  -> 302 飞书 OAuth2 授权页
  -> 飞书完成身份认证
  -> GET /api/sso/login?code=<一次性授权码>&state=<加密状态>
  -> POST 飞书 /authen/v2/oauth/token 兑换 access token
  -> GET 飞书 /authen/v1/user_info 获取成员资料
  -> ssocommon LoginService 校验账号并完成平台登录
  -> 返回神策平台
```

`/api/sso/authorize` 是登录起点，`/api/sso/login` 是飞书认证回调地址，二者不能混用。

## 4. 飞书开放平台配置

### 4.1 创建企业自建应用

1. 登录飞书开放平台开发者后台。
2. 创建或选择企业自建应用。
3. 记录应用的 App ID 和 App Secret。
4. 在权限管理中开通 `contact:user.base:readonly`。
5. 如果用户名使用企业邮箱、个人邮箱、工号或手机号，开通对应字段的读取权限。
6. 创建并发布应用版本，确保权限对目标用户生效。

App Secret 只通过环境变量或密钥管理系统注入，不应写入配置文件、日志或 Git 仓库。

### 4.2 配置重定向 URL

在飞书应用的安全设置或登录配置中，加入：

```text
${SSO_PUBLIC_BASE_URL}/api/sso/login
```

重定向 URL 必须与 `sso.callback` 完全一致，包括协议、域名、端口和路径。

### 4.3 配置成员可用范围

确保需要登录的成员处于应用可用范围内。成员不在可用范围、应用版本未发布或权限未生效
时，授权可能成功但用户资料读取失败。

## 5. 应用配置

### 5.1 完整配置示例

```yaml
sso:
  provider: feishu
  protocol: oauth2
  callback: "${SSO_PUBLIC_BASE_URL}/api/sso/login"
  feishu:
    app_id: "${FEISHU_APP_ID:}"
    app_secret: "${FEISHU_APP_SECRET:}"
    oauth:
      scope: "${FEISHU_OAUTH_SCOPE:contact:user.base:readonly}"
      authorization_url: "${FEISHU_AUTHORIZATION_URL:https://accounts.feishu.cn/open-apis/authen/v1/authorize}"
      token_url: "${FEISHU_TOKEN_URL:https://open.feishu.cn/open-apis/authen/v2/oauth/token}"
      user_info_url: "${FEISHU_USER_INFO_URL:https://open.feishu.cn/open-apis/authen/v1/user_info}"
      username_attribute: "${FEISHU_USERNAME_ATTRIBUTE:user_id}"
```

### 5.2 配置项说明

| 配置项 | 必填 | 说明 |
|--------|------|------|
| `sso.provider` | 是 | 固定为 `feishu` |
| `sso.protocol` | 是 | 固定为 `oauth2` |
| `sso.callback` | 是 | 飞书授权完成后的回调地址 |
| `sso.feishu.app_id` | 是 | 飞书应用 App ID |
| `sso.feishu.app_secret` | 是 | 飞书应用 App Secret |
| `sso.feishu.oauth.scope` | 否 | 默认 `contact:user.base:readonly` |
| `sso.feishu.oauth.authorization_url` | 否 | 飞书授权地址 |
| `sso.feishu.oauth.token_url` | 否 | 飞书 OAuth token 地址 |
| `sso.feishu.oauth.user_info_url` | 否 | 飞书用户信息地址 |
| `sso.feishu.oauth.username_attribute` | 否 | 平台用户名映射字段，默认 `user_id` |

### 5.3 环境变量

```bash
export SSO_PUBLIC_BASE_URL="https://sso.example.com"
export SSO_INTERNAL_BASE_URL="http://127.0.0.1:8107"
export SENSORS_PUBLIC_BASE_URL="https://sensors.example.com"

export FEISHU_APP_ID="<feishu-app-id>"
export FEISHU_APP_SECRET="<feishu-app-secret>"
export FEISHU_USERNAME_ATTRIBUTE="user_id"
```

### 5.4 地址覆盖

飞书中国区默认地址：

```text
https://accounts.feishu.cn/open-apis/authen/v1/authorize
https://open.feishu.cn/open-apis/authen/v2/oauth/token
https://open.feishu.cn/open-apis/authen/v1/user_info
```

Lark 国际版或代理环境应使用对应区域的官方地址覆盖
`authorization_url`、`token_url` 和 `user_info_url`，三个地址必须属于同一环境。

## 6. 接口调用说明

### 6.1 发起登录

```http
GET ${SSO_PUBLIC_BASE_URL}/api/sso/authorize?redirect_uri=<url-encoded-callback>
```

参数：

| 参数 | 必填 | 说明 |
|------|------|------|
| `redirect_uri` | 是 | 神策平台登录完成后的回调地址，需要 URL 编码 |

当前服务跳转到飞书授权地址，主要参数如下：

| 参数 | 说明 |
|------|------|
| `client_id` | 飞书 App ID |
| `response_type` | 固定为 `code` |
| `redirect_uri` | 当前项目配置的 `sso.callback` |
| `scope` | 飞书用户信息权限 |
| `state` | 加密后的神策平台回调地址 |

`state` 是不透明状态值，浏览器和网关不得解析、截断或重写。

### 6.2 接收飞书回调

```http
GET ${SSO_PUBLIC_BASE_URL}/api/sso/login?code=<code>&state=<state>
```

| 参数 | 说明 |
|------|------|
| `code` | 飞书一次性授权码 |
| `state` | 当前服务生成的不透明状态值 |

授权码只能使用一次，过期或重复使用都会导致 token 兑换失败。

### 6.3 使用授权码兑换 Token

当前服务调用：

```http
POST https://open.feishu.cn/open-apis/authen/v2/oauth/token
Content-Type: application/json
```

请求示例：

```json
{
  "grant_type": "authorization_code",
  "client_id": "<feishu-app-id>",
  "client_secret": "<feishu-app-secret>",
  "code": "<authorization-code>",
  "redirect_uri": "https://sso.example.com/api/sso/login"
}
```

响应示例：

```json
{
  "code": 0,
  "access_token": "{access_token}",
  "token_type": "Bearer",
  "expires_in": 7200,
  "refresh_token": "{refresh_token}",
  "scope": "contact:user.base:readonly"
}
```

当前实现也兼容 token 数据位于 `data` 子节点的响应结构。

### 6.4 获取用户信息

```http
GET https://open.feishu.cn/open-apis/authen/v1/user_info
Authorization: Bearer <access_token>
```

响应示例：

```json
{
  "code": 0,
  "msg": "success",
  "data": {
    "name": "张三",
    "en_name": "Zhang San",
    "open_id": "ou_xxx",
    "union_id": "on_xxx",
    "user_id": "zhangsan",
    "enterprise_email": "zhangsan@example.com",
    "email": "zhangsan@personal.example.com",
    "mobile": "13800000000",
    "tenant_key": "tenant-key",
    "employee_no": "E1001"
  }
}
```

## 7. 用户身份映射

| 神策用户字段 | 飞书来源 | 说明 |
|--------------|----------|------|
| `subject` | `tenant_key` + `union_id` / `open_id` | 飞书用户的稳定唯一标识 |
| `preferred_username` / `username` | `username_attribute` | 用于匹配神策平台账号 |
| `display_name` | `name` / `en_name` / 用户名 | 按顺序回退 |
| `email` | 企业邮箱 / 个人邮箱 | 按顺序回退 |

`username_attribute` 支持：

| 配置值 | 对应字段 |
|--------|----------|
| `user_id` | `user_id` |
| `enterprise_email` | `enterprise_email` |
| `email` | `email` |
| `employee_no` | `employee_no` |
| `open_id` | `open_id` |
| `union_id` | `union_id` |
| `mobile` | `mobile` |
| `name` | `name` |
| `en_name` | `en_name` |

配置字段为空时，按 `user_id`、企业邮箱、个人邮箱、`open_id` 的顺序回退。所有账号必须
唯一映射到神策平台用户，禁止多个飞书成员共享同一用户名。

## 8. 神策平台配置

飞书登录与其他身份提供商共用以下 OAuth2 兼容接口：

```bash
sbpadmin business_config set -p sbp -k oauth_authorize_url -v "${SSO_PUBLIC_BASE_URL}/api/sso/authorize"
sbpadmin business_config set -p sbp -k oauth_client_id -v "${SENSORS_OAUTH_CLIENT_ID}"
sbpadmin business_config set -p sbp -k oauth_client_secret -v "${SENSORS_OAUTH_CLIENT_SECRET}"
sbpadmin business_config set -p sbp -k oauth_redirect_uri -v "${SENSORS_PUBLIC_BASE_URL}/"
sbpadmin business_config set -p sbp -k oauth_access_token_request_uri -v "${SSO_INTERNAL_BASE_URL}/api/sso/token"
sbpadmin business_config set -p sbp -k default_fetcher_request_uri -v "${SSO_INTERNAL_BASE_URL}/api/sso/userinfo"
sbpadmin business_config set -p sbp -k use_open_id_user_info_fetcher -v false
```

`SENSORS_OAUTH_CLIENT_ID` 和 `SENSORS_OAUTH_CLIENT_SECRET` 是神策平台访问当前 SSO
服务的本地兼容凭据，不是飞书 App ID 或 App Secret：

```bash
export SENSORS_OAUTH_CLIENT_ID="sensorsdata-sso"
export SENSORS_OAUTH_CLIENT_SECRET="<使用密码管理器生成的高强度随机字符串>"
```

`checkPassword` 控制启用飞书 SSO 后是否仍允许平台内账号密码登录：

```yaml
sensors:
  login:
    checkToken: true
    checkPassword: true
```

| 配置值 | 登录方式 |
|--------|----------|
| `true` | 同时支持飞书 SSO 和平台内账号密码登录 |
| `false` | 仅支持飞书 SSO，关闭平台内账号密码登录 |

该配置不是飞书应用凭据，也不会影响飞书 App ID、App Secret 或用户字段映射。

修改平台配置后重启 web：

```bash
spadmin restart -m web -p sbp
```

## 9. 验证步骤

1. 确认 `${SSO_PUBLIC_BASE_URL}/api/sso/ping` 可以正常访问。
2. 在浏览器打开 `/api/sso/authorize`，并传入 URL 编码后的 `redirect_uri`。
3. 确认页面跳转到飞书授权页。
4. 完成飞书认证，确认飞书回调到 `${SSO_PUBLIC_BASE_URL}/api/sso/login`。
5. 检查服务日志，确认 token 兑换和用户信息请求成功。
6. 检查返回的用户名与神策平台账号一致。
7. 确认最终能够返回神策平台并进入目标项目。

## 10. 常见问题

| 现象 | 排查方向 |
|------|----------|
| `sso.feishu.app_id is required` | 检查 `FEISHU_APP_ID` 是否注入 |
| `sso.feishu.app_secret is required` | 检查 `FEISHU_APP_SECRET` 是否注入 |
| `sso.feishu.oauth.token_url is required` | 检查 token URL 配置 |
| `Feishu token exchange failed` | 检查 App ID、Secret、授权码和重定向 URL |
| `invalid SSO state` | 检查回调参数是否被网关截断或重写 |
| 重定向地址不合法 | 检查飞书应用中的重定向 URL 与 `sso.callback` 是否完全一致 |
| 用户信息权限不足 | 检查 `contact:user.base:readonly` 是否申请并发布 |
| 没有 `user_id` | 检查成员权限，或改用企业邮箱、个人邮箱等映射字段 |
| 平台找不到用户 | 检查 `username_attribute` 与平台账号命名是否一致 |
| 自定义域名请求失败 | 检查三个飞书地址是否属于同一区域环境 |

## 11. 安全要求

- `FEISHU_APP_SECRET` 和 `SENSORS_OAUTH_CLIENT_SECRET` 必须保密并定期轮换。
- 不要在日志中输出 App Secret、access token、完整授权码或成员敏感信息。
- 生产环境使用 HTTPS，并确保回调地址与飞书应用配置完全一致。
- 选择稳定且唯一的用户名映射字段，避免账号碰撞。
- 使用 Lark 国际版时，所有飞书地址必须指向对应的国际版环境。
