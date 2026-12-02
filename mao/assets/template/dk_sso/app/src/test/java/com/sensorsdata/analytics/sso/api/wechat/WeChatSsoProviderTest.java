package com.sensorsdata.analytics.sso.api.wechat;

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

class WeChatSsoProviderTest {

    @Test
    void registrySelectsWeChatAndBuildsQrAuthorizationRequest() throws Exception {
        SsoConfig config = config();
        OAuth2WeChatSsoProvider provider = new OAuth2WeChatSsoProvider(config);
        SsoProviderRegistry registry = new SsoProviderRegistry(config, List.of(provider));

        SsoProvider.AuthorizationRedirect redirect = registry.current()
                .createAuthorizationRequest(
                        "https://platform.example.com/oauth/callback", "code");

        assertThat(registry.current().identityProvider())
                .isEqualTo(SsoIdentityProvider.WECHAT);
        assertThat(registry.current().protocol()).isEqualTo(SsoProtocol.OAUTH2);
        assertThat(redirect.url())
                .isEqualTo("https://open.weixin.qq.com/connect/qrconnect#wechat_redirect");
        assertThat(redirect.parameters())
                .containsEntry("appid", "wx-test-app")
                .containsEntry("response_type", "code")
                .containsEntry("redirect_uri", config.getCallback())
                .containsEntry("scope", "snsapi_login");
        assertThat(AesUtil.decrypt(redirect.parameters().get("state")))
                .isEqualTo("https://platform.example.com/oauth/callback");
    }

    @Test
    void mapsWeChatTokenResponse() {
        WeChatTokenResponse response = new WeChatTokenResponse();
        response.setAccessToken("access-token");
        response.setExpiresIn(7200);
        response.setOpenId("openid-123");
        response.setUnionId("unionid-456");

        assertThat(response.isSuccessful()).isTrue();
        assertThat(response.toOAuthTokenResponse())
                .satisfies(token -> {
                    assertThat(token.getAccessToken()).isEqualTo("access-token");
                    assertThat(token.getOpenId()).isEqualTo("openid-123");
                    assertThat(token.getUnionId()).isEqualTo("unionid-456");
                });
    }

    @Test
    void mapsWeChatUserAttributes() {
        WeChatUserInfoResponse user = new WeChatUserInfoResponse();
        user.setOpenId("openid-123");
        user.setUnionId("unionid-456");
        user.setNickname("微信用户");

        Map<String, Object> attributes = OAuth2WeChatSsoProvider.attributes(
                "wx-test-app", "openid-123", "unionid-456", user, "unionid");

        assertThat(attributes)
                .containsEntry("sub", "wechat:wx-test-app:unionid-456")
                .containsEntry("username", "unionid-456")
                .containsEntry("user_cname", "微信用户");
    }

    @Test
    void parsesWeChatTencentFieldNames() throws Exception {
        WeChatTokenResponse token = new ObjectMapper().readValue(
                """
                {
                  "access_token":"access-token",
                  "expires_in":7200,
                  "openid":"openid-123",
                  "unionid":"unionid-456"
                }
                """,
                WeChatTokenResponse.class);
        WeChatUserInfoResponse user = new ObjectMapper().readValue(
                """
                {
                  "errcode":0,
                  "errmsg":"ok",
                  "openid":"openid-123",
                  "unionid":"unionid-456",
                  "nickname":"微信用户",
                  "headimgurl":"https://example.com/avatar.png"
                }
                """,
                WeChatUserInfoResponse.class);

        assertThat(token.getOpenId()).isEqualTo("openid-123");
        assertThat(token.getUnionId()).isEqualTo("unionid-456");
        assertThat(user.getErrCode()).isZero();
        assertThat(user.getErrMsg()).isEqualTo("ok");
        assertThat(user.getOpenId()).isEqualTo("openid-123");
        assertThat(user.getUnionId()).isEqualTo("unionid-456");
        assertThat(user.getHeadImgUrl())
                .isEqualTo("https://example.com/avatar.png");
    }

    private static SsoConfig config() {
        SsoConfig config = new SsoConfig();
        config.setProvider(SsoIdentityProvider.WECHAT);
        config.setProtocol(SsoProtocol.OAUTH2);
        config.setCallback("https://sso.example.com/api/sso/login");
        config.getWechat().setAppId("wx-test-app");
        config.getWechat().setAppSecret("wx-test-secret");
        return config;
    }
}
