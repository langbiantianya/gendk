# Okta SAML2 接入文档

## 1. 文档说明

本文档描述当前项目以 SAML2 Service Provider（SP）身份接入 Okta 的完整流程。

项目使用 `provider: okta` + `protocol: saml2`，通过 HTTP-Redirect 发送
AuthnRequest，通过 HTTP-POST 接收 SAMLResponse。认证成功后复用 `ssocommon` 的
`LoginService` 完成神策账号校验、项目权限判断和最终跳转。

Okta OIDC 接入参考 [Okta OIDC 接入文档](Okta-OIDC-接入文档.md)。

> 文档中的域名、Entity ID、证书、私钥和用户信息均为占位符。请勿提交真实凭据、
> 私钥、完整 SAMLResponse 或用户隐私数据。

## 2. 登录流程

```text
浏览器
  -> GET /api/sso/authorize?redirect_uri=<平台回调地址>
  -> 生成 AuthnRequest 和加密 RelayState
  -> Okta SingleSignOnService
  -> 用户在 Okta 完成认证
  -> POST /api/sso/login
     SAMLResponse=<Base64 XML>
     RelayState=<加密状态>
  -> 校验签名、Issuer、Audience、时效、SubjectConfirmation 和防重放
  -> ssocommon LoginService
  -> 返回神策平台
```

`/api/sso/authorize` 是登录起点，`/api/sso/login` 是 ACS/Reply URL。

项目生成的 AuthnRequest 使用 HTTP-POST ProtocolBinding、SP Entity ID 作为
Issuer，并在 RelayState 中保存加密后的平台回调和请求 ID。当前不支持 SP 签名
AuthnRequest。

## 3. 项目配置

```yaml
sso:
  provider: okta
  protocol: saml2
  callback: "${SSO_CALLBACK_URL}"
  okta:
    saml:
      sso_url: "${OKTA_SAML_SSO_URL:}"
      identity_provider_entity_id: "${OKTA_SAML_IDP_ENTITY_ID:}"
      entity_id: "${SSO_ENTITY_ID:}"
      audience: "${SSO_AUDIENCE:}"
      certificate: "${OKTA_SAML_CERTIFICATE:}"
      username_attribute: "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/name"
      display_name_attribute: "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/name"
      clock_skew_seconds: 120
      replay_ttl_seconds: 300
      decrypt_encrypted_assertion: "${SAML_DECRYPT_ENCRYPTED_ASSERTION:false}"
      decryption_private_key: "${SAML_DECRYPTION_PRIVATE_KEY:}"
```

### 配置项

| 配置项 | 必填 | 默认值 | 说明 |
|--------|------|--------|------|
| `sso.provider` | 是 | `microsoft` | 固定为 `okta` |
| `sso.protocol` | 是 | `oidc` | SAML2 必须设置为 `saml2` |
| `sso.callback` | 是 | 无 | Okta ACS URL |
| `okta.saml.sso_url` | 是 | 无 | Okta IdP Single Sign-On URL |
| `okta.saml.identity_provider_entity_id` | 是 | 无 | Okta IdP Entity ID |
| `okta.saml.entity_id` | 否 | `sso.callback` | SP Entity ID / Audience URI |
| `okta.saml.audience` | 否 | `entity_id` | Assertion Audience |
| `okta.saml.certificate` | 是 | 无 | Okta SAML 签名证书 |
| `okta.saml.username_attribute` | 否 | Name Claim | 平台用户名 Attribute |
| `okta.saml.display_name_attribute` | 否 | Name Claim | 显示名称 Attribute |
| `okta.saml.clock_skew_seconds` | 否 | `120` | 时间校验容差 |
| `okta.saml.replay_ttl_seconds` | 否 | `300` | 防重放保留时间，最小 60 秒 |
| `okta.saml.decrypt_encrypted_assertion` | 否 | `false` | 是否解密加密断言 |
| `okta.saml.decryption_private_key` | 启用解密时必填 | 无 | SP RSA 私钥 PEM |

Okta 不能像 Microsoft 一样根据 tenant 自动推导 `sso_url` 和
`identity_provider_entity_id`，这两项必须配置。

### 环境变量

```bash
export SSO_PUBLIC_BASE_URL="https://sso.example.com"
export SSO_INTERNAL_BASE_URL="http://127.0.0.1:8107"
export SENSORS_PUBLIC_BASE_URL="https://sensors.example.com"
export SSO_PROVIDER="okta"
export SSO_PROTOCOL="saml2"
export SSO_CALLBACK_URL="${SSO_PUBLIC_BASE_URL}/api/sso/login"

export SSO_ENTITY_ID="${SSO_PUBLIC_BASE_URL}/api/sso/login"
export SSO_AUDIENCE="${SSO_ENTITY_ID}"
export OKTA_SAML_SSO_URL="<okta-single-sign-on-url>"
export OKTA_SAML_IDP_ENTITY_ID="<okta-idp-entity-id>"
export OKTA_SAML_CERTIFICATE="<okta-signing-certificate>"
```

## 4. Okta 应用配置

1. 在 Okta 创建 SAML 2.0 应用。
2. 把 Single Sign-On URL 设置为 Okta 应用中的 ACS URL：
   `${SSO_PUBLIC_BASE_URL}/api/sso/login`。
3. 把 Audience URI/SP Entity ID 设置为 `SSO_ENTITY_ID`。
4. 从 Okta IdP metadata 复制 SingleSignOnService URL。
5. 从 metadata 复制 IdP Entity ID 和签名证书。
6. 配置 NameID 或 Attribute Statement，使其返回唯一用户名。

### metadata 映射

| Okta metadata | 项目配置 |
|---------------|----------|
| `EntityDescriptor.entityID` | `okta.saml.identity_provider_entity_id` |
| HTTP-Redirect `SingleSignOnService.Location` | `okta.saml.sso_url` |
| `X509Certificate` | `okta.saml.certificate` |

Okta Audience URI、SP Entity ID 和 `okta.saml.entity_id` 必须一致，除非显式配置
`okta.saml.audience`。

## 5. 用户字段映射

| 神策用户字段 | Okta SAML 来源 | 回退规则 |
|--------------|----------------|----------|
| `preferred_username` | `okta.saml.username_attribute` | `Subject/NameID` |
| `display_name` | `okta.saml.display_name_attribute` | Name Claim，最后回退用户名 |
| `email` | `claims/emailaddress` | `claims/name` |
| `subject` | `claims/nameidentifier` | NameID |

只读取每个 Attribute 的第一个 `AttributeValue`，Attribute Name 精确匹配且区分大小写。

## 6. 签名与安全校验

项目拒绝未签名或字段降级校验。SAMLResponse 必须满足：

1. 根节点是 SAML2 `Response`。
2. Response 或唯一 Assertion 上有一个直接 `ds:Signature`。
3. 使用配置的 Okta X.509 证书验证签名。
4. 签名元素 ID 唯一，防止 XML Signature Wrapping。
5. 只有一个 Reference，且引用当前签名元素。
6. 签名算法为 RSA-SHA256/384/512，摘要为 SHA-256/384/512。
7. Status 为 Success。
8. Issuer 与 Okta IdP Entity ID 一致。
9. Destination 与 ACS URL 一致。
10. InResponseTo 与 AuthnRequest ID 一致。
11. Conditions 和 SubjectConfirmationData 在有效时间内。
12. SubjectConfirmation 使用 Bearer，Recipient 为 ACS URL。
13. Audience 与配置一致。
14. Assertion ID 未被防重放存储消费。

多实例部署应保证 Hazelcast 连通，否则防重放状态无法共享。

## 7. 加密断言

```yaml
sso:
  okta:
    saml:
      decrypt_encrypted_assertion: true
      decryption_private_key: "${SAML_DECRYPTION_PRIVATE_KEY}"
```

密钥要求：

- 与 Okta 中配置的 SP 加密证书匹配的 RSA 私钥。
- 支持未加密的 PKCS#8 或 PKCS#1 PEM。
- 不支持带密码的 PEM。
- 推荐 Okta 使用 RSA-OAEP + AES-GCM。
- 支持 AES-GCM、AES-CBC、TripleDES-CBC，以及 RSA-OAEP 2001/2009。

解密后仍执行签名、Issuer、Audience、时效、SubjectConfirmation 和防重放校验。

## 8. 神策平台配置

```bash
sbpadmin business_config set -p sbp -k oauth_authorize_url -v "${SSO_PUBLIC_BASE_URL}/api/sso/authorize"
sbpadmin business_config set -p sbp -k oauth_client_id -v "${SENSORS_OAUTH_CLIENT_ID}"
sbpadmin business_config set -p sbp -k oauth_client_secret -v "${SENSORS_OAUTH_CLIENT_SECRET}"
sbpadmin business_config set -p sbp -k oauth_redirect_uri -v "${SENSORS_PUBLIC_BASE_URL}/"
sbpadmin business_config set -p sbp -k oauth_access_token_request_uri -v "${SSO_INTERNAL_BASE_URL}/api/sso/token"
sbpadmin business_config set -p sbp -k default_fetcher_request_uri -v "${SSO_INTERNAL_BASE_URL}/api/sso/userinfo"
```

`checkPassword: true` 表示 SAML2 启用后仍允许平台内账号密码登录；
`checkPassword: false` 表示仅允许 SAML2 登录。

## 9. 验证与排障

1. 确认 `/api/sso/ping` 可访问。
2. 打开 `/api/sso/authorize` 并传入 URL 编码后的 `redirect_uri`。
3. 确认跳转到 Okta SingleSignOnService。
4. 确认 Okta 通过 HTTP-POST 回调 ACS URL。
5. 确认用户名与神策平台账号一致。
6. 重复提交同一断言，确认触发防重放拒绝。

| 错误 | 排查方向 |
|------|----------|
| `sso.okta.saml.sso_url is required` | 配置 Okta IdP Single Sign-On URL |
| `sso.okta.saml.identity_provider_entity_id is required` | 配置 Okta IdP Entity ID |
| `SAML issuer does not match configuration` | 检查 Okta IdP Entity ID |
| `SAML audience does not match configuration` | 检查 Audience URI 与 `entity_id` |
| `SAML destination does not match ACS URL` | 检查 Okta ACS URL 与 `sso.callback` |
| `unsupported SAML signature algorithm` | 改用 RSA-SHA256 或更高版本 |
| 签名校验失败 | 更新 Okta 当前签名证书 |
| 断言已过期 | 检查时间同步和 `clock_skew_seconds` |
| `encrypted assertion is not enabled` | 启用解密并配置 SP 私钥 |

## 10. 限制与安全要求

- 只支持 SP-Initiated 流程，不支持 SP 签名 AuthnRequest。
- 不支持 JKS、Keystore、密码私钥和外部 EncryptedKey。
- 证书轮换前必须更新 `OKTA_SAML_CERTIFICATE`。
- 生产环境必须使用 HTTPS。
- 私钥和 Secret 必须通过密钥管理系统注入。
