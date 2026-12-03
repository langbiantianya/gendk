package com.sensorsdata.analytics.sso.api.feishu;

import static org.assertj.core.api.Assertions.assertThat;

import com.sensorsdata.analytics.sso.api.sso.SsoIdentityProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProviderRegistry;
import com.sensorsdata.analytics.sso.api.sso.SsoProtocol;
import com.sensorsdata.analytics.sso.config.SsoConfig;
import com.sensorsdata.analytics.sso.util.AesUtil;
import java.util.List;
import org.junit.jupiter.api.Test;

class FeishuSsoProviderTest {

    @Test
    void buildsFeishuAuthorizationRequestWithEncryptedRedirectState() throws Exception {
        SsoConfig config = config();
        OAuth2FeishuSsoProvider provider = new OAuth2FeishuSsoProvider(config);

        SsoProvider.AuthorizationRedirect redirect =
                provider.createAuthorizationRequest(
                        "https://platform.example.com/oauth/callback", "code");

        assertThat(redirect.url()).isEqualTo(
                "https://accounts.feishu.cn/open-apis/authen/v1/authorize");
        assertThat(redirect.parameters())
                .containsEntry("client_id", "cli-test-app")
                .containsEntry("response_type", "code")
                .containsEntry("redirect_uri", config.getCallback())
                .containsEntry("scope", "contact:user.base:readonly");
        assertThat(AesUtil.decrypt(redirect.parameters().get("state")))
                .isEqualTo("https://platform.example.com/oauth/callback");
    }

    @Test
    void registrySelectsFeishuProvider() {
        SsoConfig config = config();
        SsoProviderRegistry registry = new SsoProviderRegistry(
                config, List.of(new OAuth2FeishuSsoProvider(config)));

        assertThat(registry.current().identityProvider())
                .isEqualTo(SsoIdentityProvider.FEISHU);
        assertThat(registry.current().protocol()).isEqualTo(SsoProtocol.OAUTH2);
    }

    @Test
    void resolvesConfiguredUsernameAttributeAndFallback() {
        FeishuUserInfoResponse.UserData user = new FeishuUserInfoResponse.UserData();
        user.setUserId("zhangsan");
        user.setEnterpriseEmail("zhangsan@example.com");
        user.setOpenId("ou_test");

        assertThat(OAuth2FeishuSsoProvider.username(user, "user_id"))
                .isEqualTo("zhangsan");
        assertThat(OAuth2FeishuSsoProvider.username(user, "enterprise-email"))
                .isEqualTo("zhangsan@example.com");
        assertThat(OAuth2FeishuSsoProvider.username(user, "unknown"))
                .isEqualTo("zhangsan");
    }

    @Test
    void mapsNestedFeishuTokenResponse() {
        FeishuTokenResponse.TokenData data = new FeishuTokenResponse.TokenData();
        data.setAccessToken("u-test-token");
        data.setTokenType("Bearer");
        data.setExpiresIn(7200);
        FeishuTokenResponse response = new FeishuTokenResponse();
        response.setCode(0);
        response.setData(data);

        assertThat(response.isSuccessful()).isTrue();
        assertThat(response.toOAuthTokenResponse().getAccessToken())
                .isEqualTo("u-test-token");
        assertThat(response.toOAuthTokenResponse().getExpiresIn()).isEqualTo(7200);
    }

    private static SsoConfig config() {
        SsoConfig config = new SsoConfig();
        config.setProvider(SsoIdentityProvider.FEISHU);
        config.setProtocol(SsoProtocol.OAUTH2);
        config.setCallback("https://sso.example.com/api/sso/login");
        config.getFeishu().setAppId("cli-test-app");
        config.getFeishu().setAppSecret("feishu-test-secret");
        return config;
    }
}
