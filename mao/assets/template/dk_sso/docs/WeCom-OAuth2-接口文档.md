# 企业微信 OAuth2 单点登录接入文档

## 1. 文档说明

本文档描述当前项目接入企业微信（WeCom）单点登录的完整流程，适用于：

- 企业微信客户端或微信内置浏览器中的网页授权登录。
- 普通桌面浏览器中的企业微信扫码登录。
- 企业微信成员身份到神策平台用户名的映射。
- 神策平台通过 OAuth2 兼容接口完成最终登录。

项目通过 `sso.provider: wecom` 和 `sso.protocol: oauth2` 启用企业微信实现。
身份提供商认证成功后，项目继续复用 `ssocommon` 的 `LoginService` 完成账号、
项目权限和最终跳转处理。

> 文档中的域名、企业 ID、应用 ID、Secret、授权码和成员信息均为占位符。
> 请勿把真实凭据、access token 或用户隐私数据提交到仓库。

## 2. 能力说明

| 能力 | 支持情况 |
|------|----------|
| 企业微信内置浏览器网页授权 | 支持，`authorization_mode: web` |
| 普通浏览器桌面扫码 | 支持，`authorization_mode: qr` |
| 企业成员 `userid` 登录 | 支持 |
| 成员姓名、邮箱等资料读取 | 支持 |
| 外部联系人登录 | 不支持 |
| 从企业微信 access token 直接读取用户资料 | 不支持，必须通过登录回调中的一次性 `code` |
| 用户名密码登录 | 不支持 |

企业微信的授权码只能交给企业微信 API 换取成员身份，不能像标准 OIDC 一样直接
通过 UserInfo 接口读取用户信息。因此当前实现统一在 `/api/sso/login` 回调中完成：

```text
授权 code
  -> 企业微信企业级 access token
  -> auth/getuserinfo 获取成员 userid
  -> user/get 获取成员资料
  -> ssocommon LoginService
```

## 3. 登录流程

```text
浏览器
  -> GET /api/sso/authorize?redirect_uri=<平台回调地址>
  -> 302 企业微信网页授权页或扫码页
  -> 企业微信认证
  -> GET /api/sso/login?code=<一次性授权码>&state=<加密状态>
  -> 当前 SSO 服务调用企业微信 API
  -> ssocommon LoginService 校验账号并完成平台登录
  -> 返回神策平台
```

`/api/sso/authorize` 是登录起点，`/api/sso/login` 是企业微信认证回调地址，
不要混用。

## 4. 前置准备

### 4.1 创建企业微信自建应用

1. 登录企业微信管理后台。
2. 进入“应用管理 > 应用 > 自建”，创建或选择现有应用。
3. 记录企业 ID（`corp_id`）。
4. 记录应用 AgentId（`agent_id`）。
5. 在应用 Secret 页面获取应用 Secret（`corp_secret`）。

Secret 只通过环境变量或密钥管理系统注入，不要写入 YAML、README、日志或工单。

### 4.2 配置可信域名

在应用的“网页授权及 JS-SDK”设置中，添加 SSO 服务对外域名。例如：

```text
SSO_PUBLIC_BASE_URL=https://sso.example.com
可信域名=sso.example.com
```

同时确认登录成员在当前应用的可见范围内。成员不可见时，认证成功也可能无法读取
成员资料。

### 4.3 约定登录地址

| 用途 | 地址 |
|------|------|
| SSO 登录入口 | `${SSO_PUBLIC_BASE_URL}/api/sso/authorize` |
| 企业微信认证回调 | `${SSO_PUBLIC_BASE_URL}/api/sso/login` |
| 健康检查 | `${SSO_PUBLIC_BASE_URL}/api/sso/ping` |

## 5. 应用配置

### 5.1 完整配置示例

```yaml
sso:
  provider: wecom
  protocol: oauth2
  callback: "${SSO_PUBLIC_BASE_URL}/api/sso/login"
  wecom:
    corp_id: "${WECOM_CORP_ID:}"
    agent_id: "${WECOM_AGENT_ID:}"
    oauth:
      corp_secret: "${WECOM_CORP_SECRET:}"
      scope: "snsapi_base"
      authorization_mode: "web"   # web | qr
      authorization_url: ""
      api_base_url: "https://qyapi.weixin.qq.com/cgi-bin"
```

### 5.2 配置项说明

| 配置项 | 必填 | 说明 |
|--------|------|------|
| `sso.provider` | 是 | 固定为 `wecom` |
| `sso.protocol` | 是 | 固定为 `oauth2` |
| `sso.callback` | 是 | 企业微信认证完成后的回调地址 |
| `sso.wecom.corp_id` | 是 | 企业微信企业 ID |
| `sso.wecom.agent_id` | 是 | 自建应用 AgentId |
| `sso.wecom.oauth.corp_secret` | 是 | 自建应用 Secret |
| `sso.wecom.oauth.scope` | 否 | 网页授权 scope，默认 `snsapi_base` |
| `sso.wecom.oauth.authorization_mode` | 否 | `web` 或 `qr`，默认 `web` |
| `sso.wecom.oauth.authorization_url` | 否 | 覆盖默认企业微信授权地址，通常留空 |
| `sso.wecom.oauth.api_base_url` | 否 | 企业微信 API 地址，默认官方地址 |

### 5.3 环境变量

```bash
export SSO_PUBLIC_BASE_URL="https://sso.example.com"
export SSO_INTERNAL_BASE_URL="http://127.0.0.1:8107"
export SENSORS_PUBLIC_BASE_URL="https://sensors.example.com"

export WECOM_CORP_ID="<wecom-corp-id>"
export WECOM_AGENT_ID="<wecom-agent-id>"
export WECOM_CORP_SECRET="<wecom-corp-secret>"
```

## 6. 授权入口模式

### 6.1 企业微信网页授权

```yaml
sso:
  wecom:
    oauth:
      authorization_mode: web
```

适用于企业微信客户端或微信内置浏览器。项目生成企业微信 OAuth2 授权请求，主要
参数如下：

| 参数 | 说明 |
|------|------|
| `appid` | 企业微信 `corp_id` |
| `agentid` | 企业微信应用 `agent_id` |
| `redirect_uri` | 当前项目配置的 `sso.callback` |
| `response_type` | 默认 `code` |
| `scope` | 默认 `snsapi_base` |
| `state` | 加密后的神策平台回调地址 |

默认授权地址：

```text
https://open.weixin.qq.com/connect/oauth2/authorize#wechat_redirect
```

### 6.2 桌面浏览器扫码

```yaml
sso:
  wecom:
    oauth:
      authorization_mode: qr
```

适用于普通桌面浏览器。项目跳转到企业微信扫码登录页，并携带 `login_type=CorpApp`、
`appid`、`agentid`、`redirect_uri` 和加密后的 `state`。

默认扫码登录地址：

```text
https://login.work.weixin.qq.com/wwlogin/sso/login
```

如果企业使用代理或测试环境，可以通过 `authorization_url` 覆盖默认地址；生产环境
通常不需要配置。

## 7. 接口调用说明

### 7.1 发起登录

```http
GET ${SSO_PUBLIC_BASE_URL}/api/sso/authorize?redirect_uri=<url-encoded-callback>
```

参数：

| 参数 | 必填 | 说明 |
|------|------|------|
| `redirect_uri` | 是 | 神策平台登录完成后的回调地址，需要 URL 编码 |

该接口根据 `authorization_mode` 跳转到企业微信网页授权页或扫码页。浏览器不应
解析或修改企业微信回调中的 `state`。

### 7.2 接收企业微信回调

```http
GET ${SSO_PUBLIC_BASE_URL}/api/sso/login?code=<code>&state=<state>
```

参数由企业微信返回：

| 参数 | 说明 |
|------|------|
| `code` | 一次性成员授权码 |
| `state` | 当前服务生成的不透明状态值，用于恢复神策平台回调地址 |

失败时企业微信可能返回 `error`。这种情况下当前服务会拒绝登录并返回明确错误。

### 7.3 获取企业级 access token

当前服务在回调中调用：

```http
GET ${WECOM_API_BASE_URL}/gettoken?corpid=<corp_id>&corpsecret=<corp_secret>
```

响应示例：

```json
{
  "errcode": 0,
  "errmsg": "ok",
  "access_token": "{access_token}",
  "expires_in": 7200
}
```

access token 由当前服务实例缓存，并在到期前约 60 秒刷新。多实例部署时每个实例
独立维护缓存。

### 7.4 获取授权码对应的成员身份

```http
GET ${WECOM_API_BASE_URL}/auth/getuserinfo?access_token=<token>&code=<code>
```

响应示例：

```json
{
  "errcode": 0,
  "errmsg": "ok",
  "userid": "zhangsan",
  "user_ticket": "{user_ticket}"
}
```

当前登录只接受成员 `userid`。如果企业微信返回的是外部联系人标识而没有成员
`userid`，当前实现会拒绝登录。

### 7.5 获取成员资料

```http
GET ${WECOM_API_BASE_URL}/user/get?access_token=<token>&userid=<userid>
```

响应示例：

```json
{
  "errcode": 0,
  "errmsg": "ok",
  "userid": "zhangsan",
  "name": "张三",
  "alias": "zhangsan",
  "mobile": "13800000000",
  "email": "zhangsan@example.com",
  "avatar": "https://example.com/avatar.png",
  "position": "工程师"
}
```

姓名优先使用 `name`，其次使用 `alias`，最后回退到 `userid`。邮箱仅在 `user/get`
返回时使用。

## 8. 用户身份映射

| 神策用户字段 | 企业微信来源 | 说明 |
|--------------|--------------|------|
| `subject` | `wecom:<corp_id>:<userid>` | 企业范围内稳定的唯一标识 |
| `preferred_username` / `username` | `userid` | 用于匹配神策平台账号 |
| `display_name` | `name` / `alias` / `userid` | 按顺序回退 |
| `email` | `email` | 可能为空 |

神策平台账号的用户名必须与企业微信成员 `userid` 一致，或者通过现有账号关联策略
完成映射。仅配置姓名或邮箱不会自动替换 `userid` 映射。

## 9. 神策平台配置

企业微信登录与 Microsoft、Okta 共用 OAuth2 兼容接口：

```bash
sbpadmin business_config set -p sbp -k oauth_authorize_url -v "${SSO_PUBLIC_BASE_URL}/api/sso/authorize"
sbpadmin business_config set -p sbp -k oauth_client_id -v "${SENSORS_OAUTH_CLIENT_ID}"
sbpadmin business_config set -p sbp -k oauth_client_secret -v "${SENSORS_OAUTH_CLIENT_SECRET}"
sbpadmin business_config set -p sbp -k oauth_redirect_uri -v "${SENSORS_PUBLIC_BASE_URL}/"
sbpadmin business_config set -p sbp -k oauth_access_token_request_uri -v "${SSO_INTERNAL_BASE_URL}/api/sso/token"
sbpadmin business_config set -p sbp -k default_fetcher_request_uri -v "${SSO_INTERNAL_BASE_URL}/api/sso/userinfo"
sbpadmin business_config set -p sbp -k use_open_id_user_info_fetcher -v false
```

`SENSORS_OAUTH_CLIENT_ID` 和 `SENSORS_OAUTH_CLIENT_SECRET` 是神策平台访问当前
SSO 服务的本地兼容凭据，不是企业微信 `corp_id` 或 `corp_secret`：

```bash
export SENSORS_OAUTH_CLIENT_ID="sensorsdata-sso"
export SENSORS_OAUTH_CLIENT_SECRET="<使用密码管理器生成的高强度随机字符串>"
```

`checkPassword` 控制启用企业微信 SSO 后是否仍允许平台内账号密码登录：

```yaml
sensors:
  login:
    checkToken: true
    checkPassword: true
```

| 配置值 | 登录方式 |
|--------|----------|
| `true` | 同时支持企业微信 SSO 和平台内账号密码登录 |
| `false` | 仅支持企业微信 SSO，关闭平台内账号密码登录 |

该配置不是企业微信 `corp_id`、`agent_id` 或 `corp_secret`，不会影响企业微信授权流程。

修改平台配置后重启 web：

```bash
spadmin restart -m web -p sbp
```

## 10. 验证步骤

1. 确认 `${SSO_PUBLIC_BASE_URL}/api/sso/ping` 可以正常访问。
2. 在浏览器打开 `/api/sso/authorize`，并传入 URL 编码后的 `redirect_uri`。
3. 确认页面跳转到正确的企业微信网页授权页或扫码页。
4. 完成认证，确认企业微信回调到 `${SSO_PUBLIC_BASE_URL}/api/sso/login`。
5. 检查服务日志，确认获取 access token、成员身份和成员资料均成功。
6. 确认神策平台收到企业微信成员 `userid`，并能够完成账号校验和最终跳转。
7. 分别验证企业微信客户端和普通浏览器是否符合配置的授权模式。

## 11. 常见问题

| 现象 | 排查方向 |
|------|----------|
| 提示 `sso.wecom.corp_id is required` | 检查 `WECOM_CORP_ID` 是否注入 |
| 提示 `sso.wecom.agent_id is required` | 检查 `WECOM_AGENT_ID` 是否注入 |
| 提示 `sso.wecom.oauth.corp_secret is required` | 检查 `WECOM_CORP_SECRET` 是否注入 |
| `invalid SSO state` | 检查是否直接访问 `/api/sso/login`、回调地址是否被网关改写 |
| 企业微信返回 `invalid code` | 授权码可能过期、重复使用或回调参数被修改 |
| 一直跳不到企业微信 | 检查 `authorization_mode`、可信域名和对外回调地址 |
| 无法获取成员资料 | 检查应用 Secret、成员可见范围、AgentId 和企业 ID |
| 提示外部联系人不支持 | 使用企业成员账号登录 |
| 登录成功但平台找不到用户 | 检查平台账号用户名是否与企业微信 `userid` 一致 |
| 扫码页正常但网页授权失败 | 检查是否在正确客户端中使用了 `web` 模式 |

## 12. 安全要求

- `WECOM_CORP_SECRET` 和 `SENSORS_OAUTH_CLIENT_SECRET` 必须保密并定期轮换。
- 不要在日志中输出 access token、完整授权码、Secret 或成员敏感信息。
- 不要让网关丢弃查询参数、重写 `state` 或修改企业微信回调地址。
- 生产环境使用 HTTPS，对外地址必须与企业微信可信域名一致。
- SSO 服务部署多个实例时，需要保证每个实例使用相同的应用配置和密钥材料。
