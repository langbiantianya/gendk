# 微信开放平台 OAuth2 单点登录接入文档

## 1. 文档说明

本文档描述通过微信开放平台网站应用实现微信扫码登录。项目通过以下配置启用：

```yaml
sso:
  provider: wechat
  protocol: oauth2
```

该实现面向微信开放平台“网站应用”，不是微信公众号网页授权，也不是企业微信。
微信认证成功后，项目继续复用 `ssocommon` 的 `LoginService` 完成神策账号登录。

> App Secret、授权码、access token、openid、unionid 和用户资料不得写入日志或提交到仓库。

## 2. 能力说明

| 能力 | 支持情况 |
|------|----------|
| 微信开放平台扫码登录 | 支持 |
| 微信用户资料读取 | 支持 |
| openid / unionid / 昵称用户名映射 | 支持 |
| 用户名密码登录 | 不支持 |

默认使用 `openid`。同一微信开放平台账号下需要跨应用识别用户时，可以改用 `unionid`；
不是所有用户都会返回 unionid。

## 3. 登录流程

```text
浏览器
  -> GET /api/sso/authorize?redirect_uri=<平台回调地址>
  -> 微信开放平台扫码页
  -> 微信用户扫码确认
  -> GET /api/sso/login?code=<一次性授权码>&state=<加密状态>
  -> 微信 access_token 接口，同时取得 openid
  -> 微信 userinfo 接口获取昵称和 unionid
  -> ssocommon LoginService 完成神策账号登录
  -> 返回神策平台
```

## 4. 微信开放平台应用配置

1. 登录微信开放平台，创建或选择网站应用。
2. 获取 App ID 和 App Secret。
3. 在授权回调域中配置 SSO 服务域名。
4. 确认应用已通过审核并具备微信登录能力。

回调地址配置为：

```text
${SSO_PUBLIC_BASE_URL}/api/sso/login
```

`sso.callback` 必须与开放平台允许的回调地址一致。

## 5. 应用配置

```yaml
sso:
  provider: wechat
  protocol: oauth2
  callback: "https://sso.example.com/api/sso/login"
  wechat:
    app_id: "${WECHAT_APP_ID:}"
    app_secret: "${WECHAT_APP_SECRET:}"
    oauth:
      scope: "snsapi_login"
      authorization_url: "https://open.weixin.qq.com/connect/qrconnect#wechat_redirect"
      token_url: "https://api.weixin.qq.com/sns/oauth2/access_token"
      user_info_url: "https://api.weixin.qq.com/sns/userinfo"
      username_attribute: "openid"
```

| 配置项 | 必填 | 说明 |
|--------|------|------|
| `sso.callback` | 是 | 微信授权完成后的回调地址 |
| `sso.wechat.app_id` | 是 | 网站应用 App ID |
| `sso.wechat.app_secret` | 是 | 网站应用 App Secret |
| `sso.wechat.oauth.scope` | 否 | 默认 `snsapi_login` |
| `sso.wechat.oauth.authorization_url` | 否 | 微信扫码授权地址 |
| `sso.wechat.oauth.token_url` | 否 | access token 地址 |
| `sso.wechat.oauth.user_info_url` | 否 | 用户资料地址 |
| `sso.wechat.oauth.username_attribute` | 否 | `openid`、`unionid` 或 `nickname` |

## 6. 接口说明

### 6.1 发起扫码授权

服务跳转到：

```text
https://open.weixin.qq.com/connect/qrconnect
```

主要参数如下：

| 参数 | 说明 |
|------|------|
| `appid` | 微信网站应用 App ID |
| `redirect_uri` | 当前服务的 `sso.callback` |
| `response_type` | 固定为 `code` |
| `scope` | 默认 `snsapi_login` |
| `state` | 加密后的神策平台回调地址 |

### 6.2 换取 access token

```http
GET https://api.weixin.qq.com/sns/oauth2/access_token
```

服务使用 `appid`、`secret`、`code` 和 `grant_type=authorization_code` 调用接口。
响应中必须包含 `access_token` 和 `openid`。

### 6.3 获取用户资料

```http
GET https://api.weixin.qq.com/sns/userinfo?access_token=<token>&openid=<openid>&lang=zh_CN
```

可能返回 `nickname`、`headimgurl`、`unionid` 等字段。当前登录只使用身份和用户名相关
字段，不依赖头像。

## 7. 用户字段映射

| 神策用户字段 | 微信来源 | 说明 |
|--------------|----------|------|
| `subject` | `wechat:<app_id>:<unionid 或 openid>` | 微信身份标识 |
| `username` | `username_attribute` | 默认 `openid` |
| `user_cname` | `nickname` | 为空时回退到用户名 |
| `email` | 无 | 微信登录接口不返回邮箱 |

`username_attribute` 支持：

| 配置值 | 行为 |
|--------|------|
| `openid` | 使用应用内 openid，默认值 |
| `unionid` | 优先使用 unionid，缺失时回退到 openid |
| `nickname` | 使用微信昵称，缺失时回退到 openid |

昵称不是稳定且唯一的账号标识，生产环境推荐使用 `openid` 或具备条件时的 `unionid`。

## 8. 验证与排错

1. 确认 `/api/sso/authorize` 显示微信扫码页。
2. 扫码后确认微信回调到 `/api/sso/login`。
3. 检查日志中的 `SSO_WECHAT_TOKEN_*` 和 `SSO_WECHAT_USERINFO_*` 阶段。
4. 确认最终用户名符合神策账号映射规则。

| 现象 | 排查方向 |
|------|----------|
| `sso.wechat.app_id is required` | 检查 `WECHAT_APP_ID` |
| `sso.wechat.app_secret is required` | 检查 `WECHAT_APP_SECRET` |
| 扫码页提示 redirect_uri 错误 | 检查开放平台授权回调域和 `sso.callback` |
| Token 接口返回 errcode | 检查 App Secret、授权码和网站应用状态 |
| Token 响应没有 openid | 检查应用类型和微信接口响应 |
| 用户资料接口返回 errcode | 检查 access token 是否过期以及接口权限 |
| unionid 为空 | 用户可能未关注同主体公众号，改用 `openid` |

## 9. 安全要求

- `WECHAT_APP_SECRET` 必须保密并定期轮换。
- 不要记录 App Secret、access token、授权码、openid 或完整用户资料。
- 生产环境必须使用 HTTPS，并严格校验授权回调域。
- 不要将企业微信与微信开放平台配置混用，两者的账号体系和接口不同。
