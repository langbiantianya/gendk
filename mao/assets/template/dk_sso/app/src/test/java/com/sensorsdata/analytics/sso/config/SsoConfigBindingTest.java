package com.sensorsdata.analytics.sso.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.sensorsdata.analytics.sso.api.sso.SsoIdentityProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProtocol;
import com.sensorsdata.analytics.sso.api.wecom.WeComAuthorizationMode;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.mock.env.MockEnvironment;

class SsoConfigBindingTest {

    @Test
    void bindsProtocolAndMicrosoftSettings() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("sso.provider", "okta")
                .withProperty("sso.protocol", "oidc")
                .withProperty("sso.callback", "https://sso.example.com/sso/login")
                .withProperty("sso.microsoft.tenant_id", "tenant")
                .withProperty("sso.microsoft.oidc.client_id", "client")
                .withProperty("sso.microsoft.oidc.scope", "openid profile email")
                .withProperty("sso.microsoft.saml.entity_id", "sso-entity")
                .withProperty("sso.microsoft.saml.replay_ttl_seconds", "120")
                .withProperty("sso.microsoft.saml.decrypt_encrypted_assertion", "true")
                .withProperty("sso.microsoft.saml.decryption_private_key", "test-key")
                .withProperty("sso.okta.org_url", "https://example.okta.com")
                .withProperty("sso.okta.oidc.client_id", "okta-client")
                .withProperty("sso.okta.saml.sso_url", "https://example.okta.com/app/sso")
                .withProperty(
                        "sso.okta.saml.identity_provider_entity_id",
                        "http://www.okta.com/test")
                .withProperty("sso.wecom.corp_id", "ww-test-corp")
                .withProperty("sso.wecom.agent_id", "1000002")
                .withProperty("sso.wecom.oauth.corp_secret", "corp-secret")
                .withProperty("sso.wecom.oauth.authorization_mode", "qr")
                .withProperty("sso.feishu.app_id", "cli-test-app")
                .withProperty("sso.feishu.app_secret", "feishu-test-secret")
                .withProperty("sso.feishu.oauth.username_attribute", "enterprise_email")
                .withProperty(
                        "sso.feishu.oauth.authorization_url",
                        "https://accounts.feishu.cn/open-apis/authen/v1/authorize")
                .withProperty("sso.google.oidc.client_id", "google-client")
                .withProperty("sso.google.oidc.client_secret", "google-secret")
                .withProperty("sso.generic.client_id", "generic-client")
                .withProperty("sso.generic.client_secret", "generic-secret")
                .withProperty("sso.generic.authorization_url", "https://idp.example.com/authorize")
                .withProperty("sso.generic.token_url", "https://idp.example.com/token")
                .withProperty("sso.generic.user_info_url", "https://idp.example.com/userinfo")
                .withProperty("sso.generic.scope", "profile email")
                .withProperty("sso.generic.subject_claim", "data.user.id")
                .withProperty("sso.generic.username_claim", "data.user.login")
                .withProperty("sso.generic.display_name_claim", "data.user.name")
                .withProperty("sso.generic.email_claim", "data.user.email")
                .withProperty("sso.qq.app_id", "qq-test-app")
                .withProperty("sso.qq.app_key", "qq-test-key")
                .withProperty("sso.qq.oauth.username_attribute", "nickname")
                .withProperty("sso.wechat.app_id", "wx-test-app")
                .withProperty("sso.wechat.app_secret", "wx-test-secret")
                .withProperty("sso.wechat.oauth.username_attribute", "unionid");

        SsoConfig config = Binder.get(environment)
                .bind("sso", Bindable.of(SsoConfig.class))
                .get();

        assertThat(config.getProvider()).isEqualTo(SsoIdentityProvider.OKTA);
        assertThat(config.getProtocol()).isEqualTo(SsoProtocol.OIDC);
        assertThat(config.getMicrosoft().getTenantId()).isEqualTo("tenant");
        assertThat(config.getMicrosoft().resolveScope())
                .isEqualTo("openid profile email");
        assertThat(config.getMicrosoft().resolveBaseUrl())
                .isEqualTo("https://login.microsoftonline.com/tenant/oauth2/v2.0");
        assertThat(config.getMicrosoft().resolveUserInfoUrl())
                .isEqualTo("https://graph.microsoft.com/oidc/userinfo");
        assertThat(config.getMicrosoft().getSaml().getEntityId()).isEqualTo("sso-entity");
        assertThat(config.getMicrosoft().getSaml().getReplayTtlSeconds()).isEqualTo(120);
        assertThat(config.getMicrosoft().getSaml().isDecryptEncryptedAssertion()).isTrue();
        assertThat(config.getMicrosoft().getSaml().getDecryptionPrivateKey())
                .isEqualTo("test-key");
        assertThat(config.toString()).doesNotContain("test-key");
        assertThat(config.getOkta().resolveBaseUrl())
                .isEqualTo("https://example.okta.com/oauth2/default/v1");
        assertThat(config.getOkta().resolveUserInfoUrl())
                .isEqualTo("https://example.okta.com/oauth2/default/v1/userinfo");
        assertThat(config.getOkta().getSaml().getSsoUrl())
                .isEqualTo("https://example.okta.com/app/sso");
        assertThat(config.getOkta().resolveIdentityProviderEntityId())
                .isEqualTo("http://www.okta.com/test");
        assertThat(config.getWecom().getCorpId()).isEqualTo("ww-test-corp");
        assertThat(config.getWecom().getAgentId()).isEqualTo("1000002");
        assertThat(config.getWecom().getOauth().getCorpSecret()).isEqualTo("corp-secret");
        assertThat(config.getWecom().getOauth().getAuthorizationMode())
                .isEqualTo(WeComAuthorizationMode.QR);
        assertThat(config.getFeishu().getAppId()).isEqualTo("cli-test-app");
        assertThat(config.getFeishu().getAppSecret()).isEqualTo("feishu-test-secret");
        assertThat(config.getFeishu().getOauth().getUsernameAttribute())
                .isEqualTo("enterprise_email");
        assertThat(config.getFeishu().getOauth().getTokenUrl())
                .isEqualTo("https://open.feishu.cn/open-apis/authen/v2/oauth/token");
        assertThat(config.toString()).doesNotContain("feishu-test-secret");
        assertThat(config.getGoogle().getOidc().getClientId())
                .isEqualTo("google-client");
        assertThat(config.getGoogle().resolveAuthorizationUrl())
                .isEqualTo("https://accounts.google.com/o/oauth2/v2/auth");
        assertThat(config.getGoogle().resolveTokenUrl())
                .isEqualTo("https://oauth2.googleapis.com/token");
        assertThat(config.getGoogle().resolveUserInfoUrl())
                .isEqualTo("https://openidconnect.googleapis.com/v1/userinfo");
        assertThat(config.getGeneric().getClientId()).isEqualTo("generic-client");
        assertThat(config.getGeneric().getClientSecret()).isEqualTo("generic-secret");
        assertThat(config.getGeneric().getAuthorizationUrl())
                .isEqualTo("https://idp.example.com/authorize");
        assertThat(config.getGeneric().getTokenUrl()).isEqualTo("https://idp.example.com/token");
        assertThat(config.getGeneric().getUserInfoUrl())
                .isEqualTo("https://idp.example.com/userinfo");
        assertThat(config.getGeneric().getScope()).isEqualTo("profile email");
        assertThat(config.getGeneric().getSubjectClaim()).isEqualTo("data.user.id");
        assertThat(config.getGeneric().getUsernameClaim()).isEqualTo("data.user.login");
        assertThat(config.getGeneric().getDisplayNameClaim()).isEqualTo("data.user.name");
        assertThat(config.getGeneric().getEmailClaim()).isEqualTo("data.user.email");
        assertThat(config.getQq().getAppId()).isEqualTo("qq-test-app");
        assertThat(config.getQq().getAppKey()).isEqualTo("qq-test-key");
        assertThat(config.getQq().getOauth().getUsernameAttribute())
                .isEqualTo("nickname");
        assertThat(config.getWechat().getAppId()).isEqualTo("wx-test-app");
        assertThat(config.getWechat().getAppSecret()).isEqualTo("wx-test-secret");
        assertThat(config.getWechat().getOauth().getUsernameAttribute())
                .isEqualTo("unionid");
        assertThat(config.toString())
                .doesNotContain(
                        "google-secret", "generic-secret", "qq-test-key", "wx-test-secret");
    }
}
