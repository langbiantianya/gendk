package com.sensorsdata.analytics.sso.config;

import com.sensorsdata.analytics.sso.api.sso.SsoIdentityProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProtocol;
import com.sensorsdata.analytics.sso.api.wecom.WeComAuthorizationMode;
import lombok.Data;
import lombok.ToString;
import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 读取 sso.* 配置项。
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "sso")
public class SsoConfig {
    private String callback;
    private SsoIdentityProvider provider = SsoIdentityProvider.MICROSOFT;
    private SsoProtocol protocol = SsoProtocol.OIDC;
    private Microsoft microsoft = new Microsoft();
    private Okta okta = new Okta();
    private WeCom wecom = new WeCom();
    private Feishu feishu = new Feishu();
    private Google google = new Google();
    private Generic generic = new Generic();
    private Qq qq = new Qq();
    private WeChat wechat = new WeChat();

    @Data
    public static class Microsoft implements OidcProviderConfig, SamlProviderConfig {
        private String tenantId;
        private Oidc oidc = new Oidc();
        private Saml saml = new Saml();

        @Override
        public Oidc oidc() {
            return oidc;
        }

        @Override
        public String resolveBaseUrl() {
            return resolveBaseUrl(tenantId);
        }

        public String resolveBaseUrl(String tenantId) {
            if (StringUtils.isBlank(tenantId)) {
                return null;
            }
            return StringUtils.defaultIfBlank(
                            oidc.getBaseUrl(),
                            "https://login.microsoftonline.com/{tenant_id}/oauth2/v2.0")
                    .replace("{tenant_id}", tenantId);
        }

        @Override
        public String resolveScope() {
            return StringUtils.defaultIfBlank(
                    oidc.getScope(), "openid profile email User.Read");
        }

        @Override
        public String resolveUserInfoUrl() {
            return StringUtils.defaultIfBlank(
                    oidc.getUserInfoUrl(),
                    "https://graph.microsoft.com/oidc/userinfo");
        }

        @Override
        public Saml saml() {
            return saml;
        }

        @Override
        public String resolveSsoUrl() {
            if (StringUtils.isNotBlank(saml.getSsoUrl())) {
                return saml.getSsoUrl();
            }
            if (StringUtils.isBlank(tenantId)) {
                throw new IllegalStateException(
                        "sso.microsoft.tenant_id is required for SAML2");
            }
            return "https://login.microsoftonline.com/" + tenantId + "/saml2";
        }

        @Override
        public String resolveIdentityProviderEntityId() {
            if (StringUtils.isNotBlank(saml.getIdentityProviderEntityId())) {
                return saml.getIdentityProviderEntityId();
            }
            if (StringUtils.isBlank(tenantId)) {
                throw new IllegalStateException(
                        "sso.microsoft.tenant_id is required for SAML2");
            }
            return "https://sts.windows.net/" + tenantId + "/";
        }
    }

    @Data
    public static class Oidc {
        private String baseUrl;
        private String authorizationUrl;
        private String tokenUrl;
        private String clientId;
        @ToString.Exclude
        private String clientSecret;
        private String scope;
        private String userInfoUrl;
    }

    @Data
    public static class Google implements OidcProviderConfig {
        private Oidc oidc = new Oidc();

        @Override
        public Oidc oidc() {
            return oidc;
        }

        @Override
        public String resolveBaseUrl() {
            return "https://oauth2.googleapis.com";
        }

        @Override
        public String resolveAuthorizationUrl() {
            return StringUtils.defaultIfBlank(
                    oidc.getAuthorizationUrl(),
                    "https://accounts.google.com/o/oauth2/v2/auth");
        }

        @Override
        public String resolveTokenUrl() {
            return StringUtils.defaultIfBlank(
                    oidc.getTokenUrl(),
                    "https://oauth2.googleapis.com/token");
        }

        @Override
        public String resolveScope() {
            return StringUtils.defaultIfBlank(
                    oidc.getScope(), "openid profile email");
        }

        @Override
        public String resolveUserInfoUrl() {
            return StringUtils.defaultIfBlank(
                    oidc.getUserInfoUrl(),
                    "https://openidconnect.googleapis.com/v1/userinfo");
        }
    }

    @Data
    public static class Generic {
        private String clientId;
        @ToString.Exclude
        private String clientSecret;
        private String authorizationUrl;
        private String tokenUrl;
        private String userInfoUrl;
        private String scope;
        /** IdP UserInfo JSON path mapped to the internal subject. */
        private String subjectClaim = "sub";
        /** IdP UserInfo JSON path whose value is mapped to the Sensors login username. */
        private String usernameClaim = "preferred_username";
        /** IdP UserInfo JSON path mapped to the Sensors display name. */
        private String displayNameClaim = "name";
        /** IdP UserInfo JSON path mapped to the Sensors email. */
        private String emailClaim = "email";
    }

    @Data
    public static class Okta implements OidcProviderConfig, SamlProviderConfig {
        private String orgUrl;
        private Oidc oidc = new Oidc();
        private Saml saml = new Saml();

        @Override
        public Oidc oidc() {
            return oidc;
        }

        @Override
        public String resolveBaseUrl() {
            return resolveBaseUrl(orgUrl);
        }

        public String resolveBaseUrl(String orgUrl) {
            if (StringUtils.isNotBlank(oidc.getBaseUrl())) {
                return stripTrailingSlash(oidc.getBaseUrl());
            }
            if (StringUtils.isBlank(orgUrl)) {
                return null;
            }
            return stripTrailingSlash(orgUrl) + "/oauth2/default/v1";
        }

        @Override
        public String resolveScope() {
            return StringUtils.defaultIfBlank(
                    oidc.getScope(), "openid profile email");
        }

        public String resolveUserInfoUrl(String resolvedBaseUrl) {
            return StringUtils.defaultIfBlank(
                    oidc.getUserInfoUrl(), resolvedBaseUrl + "/userinfo");
        }

        @Override
        public String resolveUserInfoUrl() {
            return resolveUserInfoUrl(resolveBaseUrl());
        }

        @Override
        public Saml saml() {
            return saml;
        }

        @Override
        public String resolveSsoUrl() {
            if (StringUtils.isBlank(saml.getSsoUrl())) {
                throw new IllegalStateException("sso.okta.saml.sso_url is required");
            }
            return saml.getSsoUrl();
        }

        @Override
        public String resolveIdentityProviderEntityId() {
            if (StringUtils.isBlank(saml.getIdentityProviderEntityId())) {
                throw new IllegalStateException(
                        "sso.okta.saml.identity_provider_entity_id is required");
            }
            return saml.getIdentityProviderEntityId();
        }

        private static String stripTrailingSlash(String value) {
            return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
        }
    }

    @Data
    public static class WeCom {
        private String corpId;
        private String agentId;
        private WeComOAuth oauth = new WeComOAuth();
    }

    @Data
    public static class WeComOAuth {
        private String corpSecret;
        private String scope = "snsapi_base";
        private WeComAuthorizationMode authorizationMode = WeComAuthorizationMode.WEB;
        private String authorizationUrl;
        private String apiBaseUrl = "https://qyapi.weixin.qq.com/cgi-bin";
    }

    @Data
    public static class Feishu {
        private String appId;
        @ToString.Exclude
        private String appSecret;
        private FeishuOAuth oauth = new FeishuOAuth();
    }

    @Data
    public static class FeishuOAuth {
        private String scope = "contact:user.base:readonly";
        private String authorizationUrl =
                "https://accounts.feishu.cn/open-apis/authen/v1/authorize";
        private String tokenUrl =
                "https://open.feishu.cn/open-apis/authen/v2/oauth/token";
        private String userInfoUrl =
                "https://open.feishu.cn/open-apis/authen/v1/user_info";
        private String usernameAttribute = "user_id";
    }

    @Data
    public static class Qq {
        private String appId;
        @ToString.Exclude
        private String appKey;
        private QqOAuth oauth = new QqOAuth();
    }

    @Data
    public static class QqOAuth {
        private String scope = "get_user_info";
        private String authorizationUrl = "https://graph.qq.com/oauth2.0/authorize";
        private String tokenUrl = "https://graph.qq.com/oauth2.0/token";
        private String openIdUrl = "https://graph.qq.com/oauth2.0/me";
        private String userInfoUrl = "https://graph.qq.com/user/get_user_info";
        private String usernameAttribute = "openid";
    }

    @Data
    public static class WeChat {
        private String appId;
        @ToString.Exclude
        private String appSecret;
        private WeChatOAuth oauth = new WeChatOAuth();
    }

    @Data
    public static class WeChatOAuth {
        private String scope = "snsapi_login";
        private String authorizationUrl =
                "https://open.weixin.qq.com/connect/qrconnect#wechat_redirect";
        private String tokenUrl =
                "https://api.weixin.qq.com/sns/oauth2/access_token";
        private String userInfoUrl =
                "https://api.weixin.qq.com/sns/userinfo";
        private String usernameAttribute = "openid";
    }

    @Data
    public static class Saml {
        private String ssoUrl;
        private String entityId;
        private String audience;
        private String identityProviderEntityId;
        private String certificate;
        private String usernameAttribute =
                "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/name";
        private String displayNameAttribute =
                "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/name";
        private int clockSkewSeconds = 120;
        private int replayTtlSeconds = 300;
        private boolean decryptEncryptedAssertion = false;
        @ToString.Exclude
        private String decryptionPrivateKey;
    }
}
