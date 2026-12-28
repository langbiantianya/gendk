---
# 环境 {{ .Env.Name }} 的 SSO 配置，由生成器动态生成。
{{ if .Env.SendMetrics }}
sensors:
  conf:
    send_metrics: "${SEND_METRICS:true}"
{{ end }}
sso:
  provider: {{ printf "%q" .Env.Provider }}
  protocol: {{ printf "%q" .Env.Protocol }}
  callback: {{ printf "%q" .Env.SSOCallbackURL }}
{{ if eq .Env.Provider "microsoft" }}
  microsoft:
    tenant_id: {{ printf "%q" .Env.MicrosoftTenantID }}
{{ if eq .Env.Protocol "oidc" }}
    oidc:
      base_url: {{ printf "%q" (printf "https://login.microsoftonline.com/%s/oauth2/v2.0" .Env.MicrosoftTenantID) }}
      client_id: {{ printf "%q" .Env.MicrosoftClientID }}
      client_secret: {{ printf "%q" .Env.MicrosoftClientSecret }}
      scope: "openid profile email User.Read"
      user_info_url: "https://graph.microsoft.com/oidc/userinfo"
{{ else }}
    saml:
      sso_url: {{ printf "%q" .Env.MicrosoftSAMLSSOURL }}
      identity_provider_entity_id: {{ printf "%q" .Env.MicrosoftSAMLIDPEntityID }}
      entity_id: {{ printf "%q" .Env.SSOEntityID }}
      audience: {{ printf "%q" .Env.SSOAudience }}
      certificate: {{ printf "%q" .Env.SAMLCertificate }}
      username_attribute: "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/name"
      display_name_attribute: "http://schemas.microsoft.com/identity/claims/displayname"
      clock_skew_seconds: 120
      replay_ttl_seconds: 300
{{ if eq .Env.SAMLDecryptEncryptedAssertion "true" }}
      decrypt_encrypted_assertion: true
      decryption_private_key: {{ printf "%q" .Env.SAMLDecryptionPrivateKey }}
{{ else }}
      decrypt_encrypted_assertion: false
{{ end }}
{{ end }}
{{ else if eq .Env.Provider "okta" }}
  okta:
{{ if eq .Env.Protocol "oidc" }}
    org_url: {{ printf "%q" .Env.OktaOrgURL }}
    oidc:
      base_url: {{ printf "%q" .Env.OktaOIDCBaseURL }}
      client_id: {{ printf "%q" .Env.OktaClientID }}
      client_secret: {{ printf "%q" .Env.OktaClientSecret }}
      scope: "openid profile email"
{{ else }}
    saml:
      sso_url: {{ printf "%q" .Env.OktaSAMLSSOURL }}
      identity_provider_entity_id: {{ printf "%q" .Env.OktaSAMLIDPEntityID }}
      entity_id: {{ printf "%q" .Env.SSOEntityID }}
      audience: {{ printf "%q" .Env.SSOAudience }}
      certificate: {{ printf "%q" .Env.SAMLCertificate }}
      username_attribute: "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/name"
      display_name_attribute: "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/name"
      clock_skew_seconds: 120
      replay_ttl_seconds: 300
{{ if eq .Env.SAMLDecryptEncryptedAssertion "true" }}
      decrypt_encrypted_assertion: true
      decryption_private_key: {{ printf "%q" .Env.SAMLDecryptionPrivateKey }}
{{ else }}
      decrypt_encrypted_assertion: false
{{ end }}
{{ end }}
{{ else if eq .Env.Provider "google" }}
  google:
    oidc:
      client_id: {{ printf "%q" .Env.GoogleClientID }}
      client_secret: {{ printf "%q" .Env.GoogleClientSecret }}
      scope: "openid profile email"
      authorization_url: "https://accounts.google.com/o/oauth2/v2/auth"
      token_url: "https://oauth2.googleapis.com/token"
      user_info_url: "https://openidconnect.googleapis.com/v1/userinfo"
{{ else if eq .Env.Provider "generic" }}
  generic:
    client_id: {{ printf "%q" .Env.GenericClientID }}
    client_secret: {{ printf "%q" .Env.GenericClientSecret }}
    authorization_url: {{ printf "%q" .Env.GenericAuthorizationURL }}
    token_url: {{ printf "%q" .Env.GenericTokenURL }}
    user_info_url: {{ printf "%q" .Env.GenericUserInfoURL }}
    scope: {{ printf "%q" .Env.GenericScope }}
    subject_claim: {{ printf "%q" .Env.GenericSubjectClaim }}
    username_claim: {{ printf "%q" .Env.GenericUsernameClaim }}
    display_name_claim: {{ printf "%q" .Env.GenericDisplayNameClaim }}
    email_claim: {{ printf "%q" .Env.GenericEmailClaim }}
{{ else if eq .Env.Provider "wecom" }}
  wecom:
    corp_id: {{ printf "%q" .Env.WeComCorpID }}
    agent_id: {{ printf "%q" .Env.WeComAgentID }}
    oauth:
      corp_secret: {{ printf "%q" .Env.WeComCorpSecret }}
      scope: "snsapi_base"
      authorization_mode: {{ printf "%q" .Env.WeComAuthorizationMode }}
      authorization_url: ""
      api_base_url: "https://qyapi.weixin.qq.com/cgi-bin"
{{ else if eq .Env.Provider "feishu" }}
  feishu:
    app_id: {{ printf "%q" .Env.FeishuAppID }}
    app_secret: {{ printf "%q" .Env.FeishuAppSecret }}
    oauth:
      scope: "contact:user.base:readonly"
      authorization_url: "https://accounts.feishu.cn/open-apis/authen/v1/authorize"
      token_url: "https://open.feishu.cn/open-apis/authen/v2/oauth/token"
      user_info_url: "https://open.feishu.cn/open-apis/authen/v1/user_info"
      username_attribute: {{ printf "%q" .Env.FeishuUsernameAttribute }}
{{ else if eq .Env.Provider "qq" }}
  qq:
    app_id: {{ printf "%q" .Env.QQAppID }}
    app_key: {{ printf "%q" .Env.QQAppKey }}
    oauth:
      scope: "get_user_info"
      authorization_url: "https://graph.qq.com/oauth2.0/authorize"
      token_url: "https://graph.qq.com/oauth2.0/token"
      open_id_url: "https://graph.qq.com/oauth2.0/me"
      user_info_url: "https://graph.qq.com/user/get_user_info"
      username_attribute: {{ printf "%q" .Env.QQUsernameAttribute }}
{{ else if eq .Env.Provider "wechat" }}
  wechat:
    app_id: {{ printf "%q" .Env.WeChatAppID }}
    app_secret: {{ printf "%q" .Env.WeChatAppSecret }}
    oauth:
      scope: "snsapi_login"
      authorization_url: "https://open.weixin.qq.com/connect/qrconnect#wechat_redirect"
      token_url: "https://api.weixin.qq.com/sns/oauth2/access_token"
      user_info_url: "https://api.weixin.qq.com/sns/userinfo"
      username_attribute: {{ printf "%q" .Env.WeChatUsernameAttribute }}
{{ end }}
