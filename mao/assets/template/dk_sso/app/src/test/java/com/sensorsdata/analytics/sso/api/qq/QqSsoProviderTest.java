package com.sensorsdata.analytics.sso.api.qq;

import static org.assertj.core.api.Assertions.assertThat;

import com.sensorsdata.analytics.sso.api.sso.SsoIdentityProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProviderRegistry;
import com.sensorsdata.analytics.sso.api.sso.SsoProtocol;
import com.sensorsdata.analytics.sso.config.SsoConfig;
import com.sensorsdata.analytics.sso.util.AesUtil;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class QqSsoProviderTest {

    @Test
    void registrySelectsQqAndBuildsAuthorizationRequest() throws Exception {
        SsoConfig config = config();
        OAuth2QqSsoProvider provider = new OAuth2QqSsoProvider(config);
        SsoProviderRegistry registry = new SsoProviderRegistry(config, List.of(provider));

        SsoProvider.AuthorizationRedirect redirect = registry.current()
                .createAuthorizationRequest(
                        "https://platform.example.com/oauth/callback", "code");

        assertThat(registry.current().identityProvider())
                .isEqualTo(SsoIdentityProvider.QQ);
        assertThat(registry.current().protocol()).isEqualTo(SsoProtocol.OAUTH2);
        assertThat(redirect.url())
                .isEqualTo("https://graph.qq.com/oauth2.0/authorize");
        assertThat(redirect.parameters())
                .containsEntry("client_id", "qq-test-app")
                .containsEntry("response_type", "code")
                .containsEntry("redirect_uri", config.getCallback())
                .containsEntry("scope", "get_user_info");
        assertThat(AesUtil.decrypt(redirect.parameters().get("state")))
                .isEqualTo("https://platform.example.com/oauth/callback");
    }

    @Test
    void mapsQqNicknameAndFallsBackToOpenId() {
        QqUserInfoResponse user = new QqUserInfoResponse();
        user.setRet(0);
        user.setNickname("张三");

        Map<String, Object> byNickname = OAuth2QqSsoProvider.attributes(
                "qq-test-app", "openid-123", user, "nickname");
        Map<String, Object> byOpenId = OAuth2QqSsoProvider.attributes(
                "qq-test-app", "openid-123", user, "openid");

        assertThat(byNickname)
                .containsEntry("sub", "qq:qq-test-app:openid-123")
                .containsEntry("username", "张三")
                .containsEntry("user_cname", "张三");
        assertThat(byOpenId)
                .containsEntry("username", "openid-123")
                .containsEntry("user_cname", "张三");
    }

    @Test
    void parsesQqOpenIdResponse() throws Exception {
        QqOpenIdResponse response = new ObjectMapper().readValue(
                """
                {"client_id":"qq-test-app","openid":"openid-123"}
                """,
                QqOpenIdResponse.class);

        assertThat(response.getClientId()).isEqualTo("qq-test-app");
        assertThat(response.getOpenId()).isEqualTo("openid-123");
    }

    private static SsoConfig config() {
        SsoConfig config = new SsoConfig();
        config.setProvider(SsoIdentityProvider.QQ);
        config.setProtocol(SsoProtocol.OAUTH2);
        config.setCallback("https://sso.example.com/api/sso/login");
        config.getQq().setAppId("qq-test-app");
        config.getQq().setAppKey("qq-test-key");
        return config;
    }
}
