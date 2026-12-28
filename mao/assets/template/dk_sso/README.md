# SSO 接入与部署

本项目是神策平台的 SSO 适配服务，统一支持 Microsoft Entra ID、Okta、Google、
企业微信、飞书、QQ 和微信开放平台，也支持通过通用模式接入任意标准 OIDC/OAuth2
身份提供商。
身份提供商认证完成后，由 `ssocommon` 的 `LoginService` 完成神策账号校验、项目权限判断
和最终登录跳转。

## 快速导航

| 接入需求               | 身份提供商         | 协议            | 配置文档                                                            |
| ---------------------- | ------------------ | --------------- | ------------------------------------------------------------------- |
| OIDC 登录              | Microsoft Entra ID | `oidc`          | [Microsoft OIDC 接入文档](docs/Microsoft-OIDC-接入文档.md)          |
| OIDC 登录              | Okta               | `oidc`          | [Okta OIDC 接入文档](docs/Okta-OIDC-接入文档.md)                    |
| Google 账号登录        | Google             | `oidc`          | [Google OIDC 接入文档](docs/Google-OIDC-接入文档.md)                |
| 任意标准 OIDC 登录     | 通用模式           | `oidc`          | [通用 OIDC / OAuth2 接入文档](docs/Generic-OIDC-OAuth2-接入文档.md) |
| 任意标准 OAuth2 登录   | 通用模式           | `oauth2`        | [通用 OIDC / OAuth2 接入文档](docs/Generic-OIDC-OAuth2-接入文档.md) |
| Microsoft 企业应用登录 | Microsoft Entra ID | `saml2`         | [Microsoft SAML2 接入文档](docs/Microsoft-SAML2-接入文档.md)        |
| Okta 企业应用登录      | Okta               | `saml2`         | [Okta SAML2 接入文档](docs/Okta-SAML2-接入文档.md)                  |
| 网页或扫码登录         | 企业微信           | `oauth2`        | [企业微信接入文档](docs/WeCom-OAuth2-接口文档.md)                   |
| 企业成员登录           | 飞书               | `oauth2`        | [飞书接入文档](docs/Feishu-OAuth2-接口文档.md)                      |
| QQ 互联登录            | QQ                 | `oauth2`        | [QQ 接入文档](docs/QQ-OAuth2-接口文档.md)                           |
| 微信扫码登录           | 微信开放平台       | `oauth2`        | [微信接入文档](docs/WeChat-OAuth2-接口文档.md)                      |
| 部署、平台配置与排障   | 全部               | OAuth2 兼容接口 | [部署](#deploy) / [常见问题](#troubleshooting)                      |

## 选择接入模式

| 场景                               | 推荐模式                                  |
| ---------------------------------- | ----------------------------------------- |
| Microsoft 365 / Entra ID OIDC 应用 | `provider: microsoft` + `protocol: oidc`  |
| Okta OIDC 应用                     | `provider: okta` + `protocol: oidc`       |
| Google Workspace / Google 账号     | `provider: google` + `protocol: oidc`     |
| 其他标准 OIDC 身份提供商           | `provider: generic` + `protocol: oidc`    |
| 其他标准 OAuth2 身份提供商         | `provider: generic` + `protocol: oauth2`  |
| Microsoft 客户要求 SAML2           | `provider: microsoft` + `protocol: saml2` |
| Okta 客户要求 SAML2                | `provider: okta` + `protocol: saml2`      |
| 企业微信成员登录                   | `provider: wecom` + `protocol: oauth2`    |
| 飞书企业成员登录                   | `provider: feishu` + `protocol: oauth2`   |
| QQ 互联登录                        | `provider: qq` + `protocol: oauth2`       |
| 微信开放平台扫码登录               | `provider: wechat` + `protocol: oauth2`   |

具体提供商参数、控制台操作和用户字段映射统一维护在 `docs/` 下的接入文档中。README
只描述通用运行契约，避免在多处复制提供商配置。

## 服务入口

所有身份提供商和协议使用相同入口：

```text
GET       /api/sso/authorize   # 发起登录，重定向到 IdP
GET/POST  /api/sso/login       # IdP 回调，不是登录入口
POST      /api/sso/token       # 平台 OAuth2 兼容接口
POST      /api/sso/userinfo    # 平台用户信息兼容接口
GET       /api/sso/ping        # 健康检查
```

## 登录时序图

```mermaid
sequenceDiagram
    autonumber
    actor USER as 用户浏览器
    participant PLATFORM as 神策平台
    participant SSO as SSO 服务
    participant IDP as 身份提供商
    participant API as 神策登录 API

    USER->>PLATFORM: 访问登录页
    PLATFORM-->>USER: 302 /api/sso/authorize
    USER->>SSO: GET /api/sso/authorize
    SSO-->>USER: 302 IdP 授权地址
    USER->>IDP: 完成身份认证
    IDP-->>USER: 回调 /api/sso/login
    USER->>SSO: GET/POST /api/sso/login<br/>code/state 或 SAMLResponse/RelayState

    alt OIDC / OAuth2
        SSO->>IDP: 交换 Token 并读取 UserInfo
        IDP-->>SSO: 用户资料
    else SAML2
        SSO->>SSO: 校验并解析 SAML Assertion
    end

    SSO->>API: 账号登录和项目权限校验
    API-->>SSO: 登录结果
    SSO-->>USER: 302 返回平台

    opt 平台 OAuth2 兼容模式
        PLATFORM->>SSO: POST /api/sso/token
        SSO-->>PLATFORM: access_token
        PLATFORM->>SSO: POST /api/sso/userinfo
        SSO-->>PLATFORM: CheckPasswordResult
    end

    PLATFORM-->>USER: 进入目标项目
```

`/api/sso/authorize` 是登录起点，`/api/sso/login` 只接收 IdP 回调。`平台 OAuth2 兼容模式`
分支用于交换 access token 并获取用户信息，最终统一返回神策平台的 `CheckPasswordResult`。

认证适配层只负责把身份提供商返回的授权码或 SAML 断言转换为统一用户信息，后续账号、
项目和跳转逻辑全部复用 `ssocommon`。

## 通用配置

运行时公共配置位于 `app/src/main/resources/application.yml`。生成器允许添加任意数量的
SSO 环境，并为每个环境生成独立的 `application-<环境名>.yml`，例如
`application-local.yml`、`application-poc.yml`、`application-prod.yml`。每个环境可分别
选择 IdP 提供商、接入方式，并填写公网地址、客户端凭据和 SAML 材料。

```yaml
sso:
  provider: microsoft
  protocol: oidc
  callback: https://sso.example.com/api/sso/login
```

部署时 `dingkai/*/bin/run.sh` 根据 `config.yaml` 的 `hosts.host_name` 识别环境键，
并通过 `--spring.profiles.active` 加载同名 `application-<环境名>.yml`。

| 配置           | 用途                                                                                                                       |
| -------------- | -------------------------------------------------------------------------------------------------------------------------- |
| `sso.provider` | `microsoft`、`okta`、`google`、`wecom`、`feishu`、`qq`、`wechat` 或 `generic`                                              |
| `sso.protocol` | Microsoft/Okta/Google 使用 `oidc`；企业微信/飞书/QQ/微信使用 `oauth2`；通用模式支持 `oidc`/`oauth2`；SAML 应用使用 `saml2` |
| `sso.callback` | IdP 回调当前服务的 ACS/Redirect URL                                                                                        |

## 监控

生产环境通过 Micrometer 每 15 秒向 Pushgateway 推送指标，并上报
`sdd_sso_biz_exception_count_total`。生产环境默认开启，可通过 `SEND_METRICS=false` 关闭，
程序会读取 `/etc/hosts`，对其中每个节点以固定端口 `8315` 尝试推送，只将指标写入
推送成功的节点，并在下一轮自动重试失败节点。hosts 文件路径可通过
`PUSHGATEWAY_HOSTS_FILE` 覆盖。

固定分组标签为 `product_component=sdd`、`dingkai_product_component=dk_sso`、
`module=sso`、`module_role=sso`。监控配置、规则和看板统一定义在 `ssocommon`：
[SSO Prometheus 监控接入](ssocommon/docs/SSO-Prometheus监控接入.md)，
[Grafana 看板](ssocommon/src/main/resources/monitoring/grafana/dk-sso-overview.json)。

<a id="sensors-platform"></a>
<a id="deploy"></a>

## 部署

`checkPassword` 控制启用 SSO 后是否仍保留平台内账号密码登录：

```yaml
sensors:
  login:
    checkToken: true
    checkPassword: true
```

| 配置值  | 登录方式                               |
| ------- | -------------------------------------- |
| `true`  | 同时支持外部 SSO 和平台内账号密码登录  |
| `false` | 仅支持外部 SSO，关闭平台内账号密码登录 |

该配置与任何 IdP 的客户端凭据无关。如需强制所有用户仅通过外部身份提供商登录，设置为
`false`；如需保留管理员或存量用户的平台密码登录入口，设置为 `true`。

首次部署：

```bash
dingkai install -p {{.ProjectName}} -m sso -f {{.ProjectName}}.tar --default --detail
```

更新部署：

```bash
dingkai install -p {{.ProjectName}} -m sso -f {{.ProjectName}}.tar --default --detail --reinstall
```

### 平台接入配置

安装完成后，在同一终端执行以下命令。地址和兼容凭据需要按当前环境替换。

```bash
export SSO_PUBLIC_BASE_URL="{{ (index .SSOEnvironments 0).SSOPublicBaseURL }}"
export SSO_INTERNAL_BASE_URL="http://127.0.0.1:8107"
export SENSORS_PUBLIC_BASE_URL="{{ (index .SSOEnvironments 0).SSOPublicBaseURL }}"

# export SENSORS_OAUTH_CLIENT_ID="sensorsdata-sso"
# export SENSORS_OAUTH_CLIENT_SECRET="<随机字符串>"
# sbpadmin business_config set -p sbp -k oauth_client_id -v "${SENSORS_OAUTH_CLIENT_ID}"
# sbpadmin business_config set -p sbp -k oauth_client_secret -v "${SENSORS_OAUTH_CLIENT_SECRET}"


sbpadmin business_config set -p sbp -k oauth_authorize_url -v "${SSO_PUBLIC_BASE_URL}/api/sso/authorize"

sbpadmin business_config set -p sbp -k oauth_redirect_uri -v "${SENSORS_PUBLIC_BASE_URL}/"
sbpadmin business_config set -p sbp -k oauth_access_token_request_uri -v "${SSO_INTERNAL_BASE_URL}/api/sso/token"
sbpadmin business_config set -p sbp -k default_fetcher_request_uri -v "${SSO_INTERNAL_BASE_URL}/api/sso/userinfo"
sbpadmin business_config -a set -p sbp -k login_user_info_api -v "${SSO_INTERNAL_BASE_URL}/api/sso/userinfo"
# 不使用标准的oauth https://manual.sensorsdata.cn/sa/docs/tech_super_three_oauth/v0300#%E4%BD%BF%E7%94%A8_OpenID_%E6%A0%87%E5%87%86_UserInfo_%E6%8E%A5%E5%8F%A3%E6%A0%BC%E5%BC%8F
sbpadmin business_config set -p sbp -k use_open_id_user_info_fetcher -v false

# 可选：自动创建账号
sbpadmin business_config set -p sbp -k enable_oauth_auto_create_user -v true
# 可选：关联全部项目、
sbpadmin business_config set -p sbp -k enable_oauth_auto_login_all_projects -v true
# 可选：登录后选择项目
sbpadmin business_config set -p sbp -k enable_oauth_login_choose_project -v true
sbpadmin business_config -a set -p sbp -k oauth_custom_redirect_uri -v "${SENSORS_PUBLIC_BASE_URL}/login/index.html?identity=sensors"

# 自动跳转sso登入
sbpadmin business_config set -p sbp -k front_auto_logout_config -v "{\"redirect_type\":\"URL\",\"redirect_value\":\"${SSO_PUBLIC_BASE_URL}/api/sso/authorize?redirect_uri=${SSO_PUBLIC_BASE_URL}/api/oauth/auth?project=default&oauth_type=oauth\"}"


# 重启sbp生效配置
aradmin restart -m web -p sbp
```

`SENSORS_OAUTH_CLIENT_ID` 和 `SENSORS_OAUTH_CLIENT_SECRET` 是平台访问当前 SSO 服务的兼容凭据，
不是 IdP 凭据。`/api/sso/login` 只作为 IdP 回调地址；自动登出后重新发起 SSO 时，
`front_auto_logout_config.redirect_value` 应指向 `${SSO_PUBLIC_BASE_URL}/api/sso/authorize`。

部署后按顺序验证：

1. 访问 `${SSO_PUBLIC_BASE_URL}/api/sso/ping`，确认服务可访问。
2. 访问 `${SSO_PUBLIC_BASE_URL}/api/sso/authorize?redirect_uri=<url-encoded-callback>`。
3. 确认浏览器跳转到正确的 IdP。
4. 完成认证后，确认 IdP 回调到 `${SSO_PUBLIC_BASE_URL}/api/sso/login`。
5. 确认最终返回神策平台并能进入目标项目。

### 关闭 SSO

```bash
sbpadmin business_config set -p sbp -k oauth_authorize_url -v ''
sbpadmin business_config -a set -p sbp -k oauth_custom_redirect_uri -v ''
sbpadmin business_config set -p sbp -k front_auto_logout_config -v ''
sbpadmin business_config -a set -p sbp -k login_user_info_api -v ''
aradmin restart -m web -p sbp
```

<a id="troubleshooting"></a>

## 常见问题

### 通用

| 现象                            | 检查项                                                             |
| ------------------------------- | ------------------------------------------------------------------ |
| 没有 SSO 登录入口               | 检查 `oauth_authorize_url` 和平台缓存，修改配置后重启 web          |
| `/api/sso/authorize` 返回 400   | 检查 `redirect_uri` 是否存在并完成 URL 编码                        |
| IdP 回调后登录失败              | 检查 `sso.callback`、平台 `oauth_redirect_uri`、Sensors API 连通性 |
| `/api/sso/token` 返回 code 无效 | 一次性 code 已过期或重复使用，默认有效期 300 秒                    |
| 用户名不存在或无项目权限        | 检查 `preferred_username`、项目配置和自动创建账号策略              |

### 提供商文档

- Microsoft OIDC：[Microsoft OIDC 接入文档](docs/Microsoft-OIDC-接入文档.md)
- Okta OIDC：[Okta OIDC 接入文档](docs/Okta-OIDC-接入文档.md)
- Google OIDC：[Google OIDC 接入文档](docs/Google-OIDC-接入文档.md)
- 通用 OIDC / OAuth2：[通用 OIDC / OAuth2 接入文档](docs/Generic-OIDC-OAuth2-接入文档.md)
- Microsoft SAML2：[Microsoft SAML2 接入文档](docs/Microsoft-SAML2-接入文档.md)
- Okta SAML2：[Okta SAML2 接入文档](docs/Okta-SAML2-接入文档.md)
- 企业微信：[企业微信接入文档](docs/WeCom-OAuth2-接口文档.md)
- 飞书：[飞书接入文档](docs/Feishu-OAuth2-接口文档.md)
- QQ：[QQ 接入文档](docs/QQ-OAuth2-接口文档.md)
- 微信：[微信接入文档](docs/WeChat-OAuth2-接口文档.md)

## 安全要求

- 敏感凭据只写入对应环境的配置文件或密钥管理系统，并限制文件访问权限。
- 不要使用 IdP 的 Client Secret、私钥或证书作为神策兼容凭据。
- 不要在日志、工单或文档中输出 access token、refresh token、完整 SAMLResponse 或用户隐私数据。
- 当前工作区清理敏感信息不会改变 Git 历史；发生过泄露的凭据必须立即轮换。
