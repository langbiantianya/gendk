package com.sensorsdata.analytics.sso.api.wecom;

import static org.assertj.core.api.Assertions.assertThat;

import com.sensorsdata.analytics.sso.api.sso.SsoIdentityProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProviderRegistry;
import com.sensorsdata.analytics.sso.api.sso.SsoProtocol;
import com.sensorsdata.analytics.sso.api.sso.SsoUserProfile;
import com.sensorsdata.analytics.sso.config.SsoConfig;
import com.sensorsdata.analytics.sso.util.AesUtil;
import java.util.List;
import org.junit.jupiter.api.Test;

class WeComSsoProviderTest {

    @Test
    void registrySelectsWeComAndBuildsWebAuthorizationUrl() throws Exception {
        SsoConfig config = config();
        OAuth2WeComSsoProvider provider = new OAuth2WeComSsoProvider(config);
        SsoProviderRegistry registry = new SsoProviderRegistry(config, List.of(provider));

        SsoProvider.AuthorizationRedirect redirect = registry.current()
                .createAuthorizationRequest(
                        "https://platform.example.com/oauth/callback", "code");

        assertThat(registry.current().identityProvider())
                .isEqualTo(SsoIdentityProvider.WECOM);
        assertThat(registry.current().protocol()).isEqualTo(SsoProtocol.OAUTH2);
        assertThat(redirect.url()).isEqualTo(
                "https://open.weixin.qq.com/connect/oauth2/authorize#wechat_redirect");
        assertThat(redirect.parameters())
                .containsEntry("appid", "ww-test-corp")
                .containsEntry("agentid", "1000002")
                .containsEntry("response_type", "code")
                .containsEntry("scope", "snsapi_base")
                .containsEntry("redirect_uri", config.getCallback());
        assertThat(AesUtil.decrypt(redirect.parameters().get("state")))
                .isEqualTo("https://platform.example.com/oauth/callback");
    }

    @Test
    void buildsDesktopQrLoginUrl() {
        SsoConfig config = config();
        config.getWecom().getOauth().setAuthorizationMode(WeComAuthorizationMode.QR);
        OAuth2WeComSsoProvider provider = new OAuth2WeComSsoProvider(config);

        SsoProvider.AuthorizationRedirect redirect =
                provider.createAuthorizationRequest(
                        "https://platform.example.com/oauth/callback", "code");

        assertThat(redirect.url()).isEqualTo(
                "https://login.work.weixin.qq.com/wwlogin/sso/login");
        assertThat(redirect.parameters())
                .containsEntry("login_type", "CorpApp")
                .containsEntry("appid", "ww-test-corp")
                .containsEntry("agentid", "1000002")
                .doesNotContainKeys("response_type", "scope");
    }

    @Test
    void mapsMemberUseridAndProfileAttributes() {
        WeComUserInfoResponse user = new WeComUserInfoResponse();
        user.setUserId("zhangsan");
        user.setName("张三");
        user.setEmail("zhangsan@example.com");

        SsoUserProfile profile =
                OAuth2WeComSsoProvider.mapUserProfile("ww-test-corp", "zhangsan", user);

        assertThat(profile.subject()).isEqualTo("wecom:ww-test-corp:zhangsan");
        assertThat(profile.username()).isEqualTo("zhangsan");
        assertThat(profile.displayName()).isEqualTo("张三");
        assertThat(profile.email()).isEqualTo("zhangsan@example.com");
    }

    private static SsoConfig config() {
        SsoConfig config = new SsoConfig();
        config.setProvider(SsoIdentityProvider.WECOM);
        config.setProtocol(SsoProtocol.OAUTH2);
        config.setCallback("https://sso.example.com/api/sso/login");
        config.getWecom().setCorpId("ww-test-corp");
        config.getWecom().setAgentId("1000002");
        config.getWecom().getOauth().setCorpSecret("corp-secret");
        return config;
    }
}
