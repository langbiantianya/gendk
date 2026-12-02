# Microsoft Entra ID SAML2 接入文档

## 1. 文档说明

本文档描述当前项目以 SAML2 Service Provider（SP）身份接入 Microsoft Entra ID
（原 Azure AD）的完整流程。

项目使用 `provider: microsoft` + `protocol: saml2`，通过 HTTP-Redirect 发送
AuthnRequest，通过 HTTP-POST 接收 SAMLResponse。认证成功后复用 `ssocommon` 的
`LoginService` 完成神策账号校验、项目权限判断和最终跳转。

Microsoft OIDC 接入参考 [Microsoft OIDC 接入文档](Microsoft-OIDC-接入文档.md)。

> 文档中的域名、Entity ID、证书、私钥和用户信息均为占位符。请勿提交真实凭据、
> 私钥、完整 SAMLResponse 或用户隐私数据。

## 2. 登录流程

```text
浏览器
  -> GET /api/sso/authorize?redirect_uri=<平台回调地址>
  -> 生成 AuthnRequest 和加密 RelayState
  -> Microsoft Entra SingleSignOnService
  -> 用户在 Entra 完成认证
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
  provider: microsoft
  protocol: saml2
  callback: "${SSO_CALLBACK_URL}"
  microsoft:
    tenant_id: "${MICROSOFT_TENANT_ID:}"
    saml:
      sso_url: "${MICROSOFT_SAML_SSO_URL:}"
      identity_provider_entity_id: "${MICROSOFT_SAML_IDP_ENTITY_ID:}"
      entity_id: "${SSO_ENTITY_ID:}"
      audience: "${SSO_AUDIENCE:}"
      certificate: "${MICROSOFT_SAML_CERTIFICATE:}"
      username_attribute: "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/name"
      display_name_attribute: "http://schemas.microsoft.com/identity/claims/displayname"
      clock_skew_seconds: 120
      replay_ttl_seconds: 300
      decrypt_encrypted_assertion: "${SAML_DECRYPT_ENCRYPTED_ASSERTION:false}"
      decryption_private_key: "${SAML_DECRYPTION_PRIVATE_KEY:}"
```

### 配置项

| 配置项 | 必填 | 默认值 | 说明 |
|--------|------|--------|------|
| `sso.provider` | 是 | `microsoft` | 固定为 `microsoft` |
| `sso.protocol` | 是 | `oidc` | SAML2 必须设置为 `saml2` |
| `sso.callback` | 是 | 无 | Entra Reply URL / ACS URL |
| `microsoft.tenant_id` | 推荐 | 无 | Microsoft Directory ID |
| `saml.sso_url` | 否 | 按 tenant 推导 | Entra Login URL |
| `saml.identity_provider_entity_id` | 否 | 按 tenant 推导 | Microsoft Entra Identifier |
| `saml.entity_id` | 否 | `sso.callback` | SP Entity ID / Identifier |
| `saml.audience` | 否 | `saml.entity_id` | Assertion Audience |
| `saml.certificate` | 是 | 无 | Entra SAML 签名证书 |
| `saml.username_attribute` | 否 | Name Claim | 平台用户名 Attribute |
| `saml.display_name_attribute` | 否 | Microsoft displayname Claim | 显示名称 Attribute |
| `saml.clock_skew_seconds` | 否 | `120` | 时间校验容差 |
| `saml.replay_ttl_seconds` | 否 | `300` | 防重放保留时间，最小 60 秒 |
| `saml.decrypt_encrypted_assertion` | 否 | `false` | 是否解密加密断言 |
| `saml.decryption_private_key` | 启用解密时必填 | 无 | SP RSA 私钥 PEM |

如果 `sso_url` 为空，使用：

```text
https://login.microsoftonline.com/<tenant_id>/saml2
```

如果 `identity_provider_entity_id` 为空，使用：

```text
https://sts.windows.net/<tenant_id>/
```

因此必须配置 `tenant_id`，或者显式配置这两个 SAML 地址。

### 环境变量

```bash
export SSO_PUBLIC_BASE_URL="https://sso.example.com"
export SSO_INTERNAL_BASE_URL="http://127.0.0.1:8107"
export SENSORS_PUBLIC_BASE_URL="https://sensors.example.com"
export SSO_PROVIDER="microsoft"
export SSO_PROTOCOL="saml2"
export SSO_CALLBACK_URL="${SSO_PUBLIC_BASE_URL}/api/sso/login"

export MICROSOFT_TENANT_ID="<microsoft-tenant-id>"
export SSO_ENTITY_ID="${SSO_PUBLIC_BASE_URL}/api/sso/login"
export SSO_AUDIENCE="${SSO_ENTITY_ID}"
export MICROSOFT_SAML_CERTIFICATE="<microsoft-signing-certificate>"
```

## 4. Microsoft Entra 应用配置

1. 进入“企业应用程序”，创建或选择非库应用。
2. 选择“单一登录 > SAML”。
3. 把 `${SSO_PUBLIC_BASE_URL}/api/sso/login` 配置为 Reply URL/ACS URL。
4. 把 `SSO_ENTITY_ID` 配置为 Identifier/Audience URI。
5. 从“SAML 签名证书”下载 Base64 证书。
6. 从“设置单一登录”记录 Login URL 和 Microsoft Entra Identifier。
7. 配置 NameID 或用户名 claim，使其返回唯一神策账号。

证书可配置为纯 Base64 或完整 PEM，项目会忽略头尾和空白。

### metadata 映射

| Microsoft metadata | 项目配置 |
|--------------------|----------|
| `EntityDescriptor.entityID` | `microsoft.saml.identity_provider_entity_id` |
| HTTP-Redirect `SingleSignOnService.Location` | `microsoft.saml.sso_url` |
| `X509Certificate` | `microsoft.saml.certificate` |

## 5. 用户字段映射

| 神策用户字段 | Microsoft SAML 来源 | 回退规则 |
|--------------|----------------------|----------|
| `preferred_username` | `saml.username_attribute` | `Subject/NameID` |
| `display_name` | `saml.display_name_attribute` | Name Claim，最后回退用户名 |
| `email` | `claims/emailaddress` | `claims/name` |
| `subject` | `claims/nameidentifier` | NameID |

只读取每个 Attribute 的第一个 `AttributeValue`，Attribute Name 精确匹配且区分大小写。

## 6. 签名与安全校验

项目拒绝未签名或字段降级校验。SAMLResponse 必须满足：

1. 根节点是 SAML2 `Response`。
2. Response 或唯一 Assertion 上有一个直接 `ds:Signature`。
3. 使用配置的 Entra X.509 证书验证签名。
4. 签名元素 ID 唯一，防止 XML Signature Wrapping。
5. 只有一个 Reference，且引用当前签名元素。
6. 签名算法为 RSA-SHA256/384/512，摘要为 SHA-256/384/512。
7. Status 为 Success。
8. Issuer 与 Entra Entity ID 一致。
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
  microsoft:
    saml:
      decrypt_encrypted_assertion: true
      decryption_private_key: "${SAML_DECRYPTION_PRIVATE_KEY}"
```

密钥要求：

- 与 Entra 中配置的 SP 加密证书匹配的 RSA 私钥。
- 支持未加密的 PKCS#8 或 PKCS#1 PEM。
- 不支持带密码的 PEM。
- 推荐 Entra 使用 RSA-OAEP + AES-GCM。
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
3. 确认跳转到 Entra Login URL。
4. 确认 Entra 通过 HTTP-POST 回调 ACS URL。
5. 确认用户名与神策平台账号一致。
6. 重复提交同一断言，确认触发防重放拒绝。

| 错误 | 排查方向 |
|------|----------|
| `SAML issuer does not match configuration` | 检查 Entra Identifier 与 `identity_provider_entity_id` |
| `SAML audience does not match configuration` | 检查 Identifier/Audience URI 与 `entity_id` |
| `SAML destination does not match ACS URL` | 检查 Reply URL 与 `sso.callback` |
| `unsupported SAML signature algorithm` | 改用 RSA-SHA256 或更高版本 |
| 签名校验失败 | 更新 Entra 当前签名证书 |
| 断言已过期 | 检查时间同步和 `clock_skew_seconds` |
| `encrypted assertion is not enabled` | 启用解密并配置 SP 私钥 |

## 10. 限制与安全要求

- 只支持 SP-Initiated 流程，不支持 SP 签名 AuthnRequest。
- 不支持 JKS、Keystore、密码私钥和外部 EncryptedKey。
- 证书轮换前必须更新 `MICROSOFT_SAML_CERTIFICATE`。
- 生产环境必须使用 HTTPS。
- 私钥和 Secret 必须通过密钥管理系统注入。
