package com.sensorsdata.analytics.sso.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.sensorsdata.analytics.sso.api.LoginApi;
import com.sensorsdata.analytics.sso.api.LoginApiException;
import com.sensorsdata.analytics.sso.api.LoginApiResponse;
import com.sensorsdata.analytics.sso.api.microsoft.OidcMicrosoftSsoProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoIdentityProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProtocol;
import com.sensorsdata.analytics.sso.api.sso.SsoProviderRegistry;
import com.sensorsdata.analytics.sso.api.sso.SsoUserProfile;
import com.sensorsdata.analytics.sso.api.wechat.OAuth2WeChatSsoProvider;
import com.sensorsdata.analytics.sso.api.wecom.OAuth2WeComSsoProvider;
import com.sensorsdata.analytics.sso.config.ApiConfig;
import com.sensorsdata.analytics.sso.config.SsoConfig;
import com.sensorsdata.analytics.sso.metrics.SsoBizMetrics;
import com.sensorsdata.analytics.sso.model.CheckPasswordResult;
import com.sensorsdata.analytics.sso.model.CheckTokenResult;
import com.sensorsdata.analytics.sso.model.LoginServerUserInfo;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class SsoServerImplTest {

    @Test
    void verifierBuildsAuthorizeRedirect() {
        SsoConfig config = config();
        SsoProviderRegistry registry = new SsoProviderRegistry(
                config, List.of(new OidcMicrosoftSsoProvider(config)));
        SsoServerImpl verifier = new SsoServerImpl(
                registry, metrics(), new ApiConfig(), mock(LoginApi.class));

        MockHttpServletRequest authorize = new MockHttpServletRequest(
                "GET", "/sso/authorize");
        authorize.addParameter(
                "redirect_uri", "https://platform.example.com/oauth/callback");
        authorize.addParameter("response_type", "code");
        CheckTokenResult authorizeResult = verifier.startAuthorization(
                authorize, new MockHttpServletResponse());
        assertThat(authorizeResult.getResponse()).isNotNull();
        assertThat(authorizeResult.getResponse().getStatusCode().value()).isEqualTo(302);
        assertThat(authorizeResult.getResponse().getHeaders().getLocation().toString())
                .startsWith("https://login.microsoftonline.com/test-tenant/"
                        + "oauth2/v2.0/authorize");

    }

    @Test
    void verifierKeepsWeComWechatRedirectFragment() {
        SsoConfig config = new SsoConfig();
        config.setProvider(SsoIdentityProvider.WECOM);
        config.setProtocol(SsoProtocol.OAUTH2);
        config.setCallback("https://sso.example.com/sso/login");
        config.getWecom().setCorpId("ww-test-corp");
        config.getWecom().setAgentId("1000002");
        config.getWecom().getOauth().setCorpSecret("corp-secret");
        SsoServerImpl verifier = new SsoServerImpl(
                new SsoProviderRegistry(config, List.of(new OAuth2WeComSsoProvider(config))),
                metrics(),
                new ApiConfig(),
                mock(LoginApi.class));
        MockHttpServletRequest authorize = new MockHttpServletRequest(
                "GET", "/sso/authorize");
        authorize.addParameter(
                "redirect_uri", "https://platform.example.com/oauth/callback");

        CheckTokenResult result = verifier.startAuthorization(
                authorize, new MockHttpServletResponse());
        String location = result.getResponse().getHeaders().getLocation().toString();

        assertThat(location)
                .startsWith("https://open.weixin.qq.com/connect/oauth2/authorize?")
                .contains("appid=ww-test-corp")
                .contains("agentid=1000002")
                .endsWith("#wechat_redirect");
    }

    @Test
    void verifierKeepsWeChatQrRedirectFragment() {
        SsoConfig config = new SsoConfig();
        config.setProvider(SsoIdentityProvider.WECHAT);
        config.setProtocol(SsoProtocol.OAUTH2);
        config.setCallback("https://sso.example.com/sso/login");
        config.getWechat().setAppId("wx-test-app");
        config.getWechat().setAppSecret("wx-test-secret");
        SsoServerImpl verifier = new SsoServerImpl(
                new SsoProviderRegistry(config, List.of(new OAuth2WeChatSsoProvider(config))),
                metrics(),
                new ApiConfig(),
                mock(LoginApi.class));
        MockHttpServletRequest authorize = new MockHttpServletRequest(
                "GET", "/sso/authorize");
        authorize.addParameter(
                "redirect_uri", "https://platform.example.com/oauth/callback");

        CheckTokenResult result = verifier.startAuthorization(
                authorize, new MockHttpServletResponse());
        String location = result.getResponse().getHeaders().getLocation().toString();

        assertThat(location)
                .startsWith("https://open.weixin.qq.com/connect/qrconnect?")
                .contains("appid=wx-test-app")
                .contains("scope=snsapi_login")
                .endsWith("#wechat_redirect");
    }

    @Test
    void verifierMapsProtocolCallbackToCheckTokenResult() {
        SsoConfig config = config();
        SsoProvider provider = mock(SsoProvider.class);
        when(provider.identityProvider()).thenReturn(SsoIdentityProvider.MICROSOFT);
        when(provider.protocol()).thenReturn(SsoProtocol.OIDC);
        when(provider.authenticateCallback(any())).thenReturn(
                new SsoProvider.AuthenticationResult(
                        new SsoUserProfile(
                                "subject", "alice@example.com", "Alice", "alice@example.com"),
                        "https://platform.example.com/success"));
        SsoServerImpl verifier = new SsoServerImpl(
                new SsoProviderRegistry(config, List.of(provider)),
                metrics(),
                new ApiConfig(),
                mock(LoginApi.class));

        MockHttpServletRequest callback = new MockHttpServletRequest(
                "GET", "/sso/login");
        callback.addParameter("code", "authorization-code");
        callback.addParameter("state", "state");

        CheckTokenResult result = verifier.getUserInformation(
                callback, new MockHttpServletResponse());
        assertThat(result.getUsername()).isEqualTo("alice@example.com");
        assertThat(result.getUserCname()).isEqualTo("Alice");
        assertThat(result.getRedirectUri()).isEqualTo("https://platform.example.com/success");
        assertThat(result.getUserAttributes())
                .containsEntry("email", "alice@example.com");
    }

    @Test
    void passwordLoginReturnsPlatformUser() throws Exception {
        SsoConfig config = config();
        SsoProviderRegistry registry = new SsoProviderRegistry(
                config, List.of(new OidcMicrosoftSsoProvider(config)));
        ApiConfig apiConfig = new ApiConfig();
        apiConfig.setUrl("http://127.0.0.1:8107");
        LoginApi loginApi = mock(LoginApi.class);
        LoginApiResponse response = new LoginApiResponse();
        response.setUsername("alice@example.com");
        response.setUserCname("Alice");
        LoginServerUserInfo credentials = new LoginServerUserInfo();
        credentials.setUsername("alice@example.com");
        credentials.setPassword("secret");
        when(loginApi.postApi(
                eq(credentials),
                eq("default"),
                eq(true),
                eq("http://127.0.0.1:8107")))
                .thenReturn(response);
        SsoServerImpl verifier = new SsoServerImpl(
                registry, metrics(), apiConfig, loginApi);

        CheckPasswordResult result = verifier.checkPassword(credentials, "default");

        assertThat(result.getUsername()).isEqualTo("alice@example.com");
        assertThat(result.getUserCname()).isEqualTo("Alice");
        assertThat(result.getErrorMessage()).isNull();
    }

    @Test
    void passwordLoginReturnsNullWhenPlatformRejectsCredentials() throws Exception {
        SsoConfig config = config();
        SsoProviderRegistry registry = new SsoProviderRegistry(
                config, List.of(new OidcMicrosoftSsoProvider(config)));
        LoginApi loginApi = mock(LoginApi.class);
        LoginServerUserInfo credentials = new LoginServerUserInfo();
        credentials.setUsername("alice@example.com");
        credentials.setPassword("wrong-password");
        when(loginApi.postApi(any(), any(), eq(true), any())).thenReturn(null);
        SsoServerImpl verifier = new SsoServerImpl(
                registry, metrics(), new ApiConfig(), loginApi);

        assertThat(verifier.checkPassword(credentials, "default")).isNull();
    }

    @Test
    void passwordLoginReturnsErrorMessageWhenPlatformCheckFails() throws Exception {
        SsoConfig config = config();
        SsoProviderRegistry registry = new SsoProviderRegistry(
                config, List.of(new OidcMicrosoftSsoProvider(config)));
        LoginApi loginApi = mock(LoginApi.class);
        doThrow(new LoginApiException("platform unavailable"))
                .when(loginApi)
                .postApi(any(), any(), eq(true), any());
        LoginServerUserInfo credentials = new LoginServerUserInfo();
        credentials.setUsername("alice@example.com");
        credentials.setPassword("secret");
        SsoServerImpl verifier = new SsoServerImpl(
                registry, metrics(), new ApiConfig(), loginApi);

        CheckPasswordResult result = verifier.checkPassword(credentials, "default");

        assertThat(result.getErrorMessage()).isEqualTo("校验用户时出现服务端异常!");
    }

    private static SsoConfig config() {
        SsoConfig config = new SsoConfig();
        config.setProvider(SsoIdentityProvider.MICROSOFT);
        config.setProtocol(SsoProtocol.OIDC);
        config.setCallback("https://sso.example.com/sso/login");
        config.getMicrosoft().setTenantId("test-tenant");
        config.getMicrosoft().getOidc().setBaseUrl(
                "https://login.microsoftonline.com/{tenant_id}/oauth2/v2.0");
        config.getMicrosoft().getOidc().setClientId("client-id");
        return config;
    }

    private static SsoBizMetrics metrics() {
        return new SsoBizMetrics(new SimpleMeterRegistry());
    }
}
