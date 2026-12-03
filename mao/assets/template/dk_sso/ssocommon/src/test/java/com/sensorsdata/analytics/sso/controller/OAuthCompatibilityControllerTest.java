package com.sensorsdata.analytics.sso.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hazelcast.core.HazelcastInstance;
import com.sensorsdata.analytics.sso.config.LoginConfig;
import com.sensorsdata.analytics.sso.model.CheckPasswordResult;
import com.sensorsdata.analytics.sso.model.CheckTokenResult;
import com.sensorsdata.analytics.sso.model.OAuthTokenResponse;
import com.sensorsdata.analytics.sso.service.LoginService;
import com.sensorsdata.analytics.sso.service.SendMetricsService;
import com.sensorsdata.analytics.sso.service.SsoVerifier;
import com.sensorsdata.analytics.sso.service.UserInfoService;
import com.sensorsdata.analytics.sso.service.impl.OAuthCompatibilityTokenStore;
import java.net.URI;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;

class OAuthCompatibilityControllerTest {

    @Test
    void exchangesCodeForTokenAndReturnsSensorsUserInfo() {
        @SuppressWarnings("unchecked")
        ObjectProvider<HazelcastInstance> hazelcastProvider = mock(ObjectProvider.class);
        when(hazelcastProvider.getIfAvailable()).thenReturn(null);
        OAuthCompatibilityTokenStore tokenStore =
                new OAuthCompatibilityTokenStore(hazelcastProvider);
        OAuthCompatibilityController controller =
                new OAuthCompatibilityController(
                        tokenStore, new LoginConfig(), mock(SendMetricsService.class));
        SsoLoginController ssoLoginController = new SsoLoginController(
                mock(LoginService.class),
                mock(SsoVerifier.class),
                mock(UserInfoService.class),
                tokenStore,
                mock(ObjectMapper.class),
                mock(SendMetricsService.class));

        CheckTokenResult userInfo = new CheckTokenResult("alice@example.com");
        userInfo.setUserCname("Alice");
        userInfo.setUserAttributes(Map.of(
                "username", "alice@example.com",
                "preferred_username", "alice@example.com",
                "user_cname", "Alice",
                "email", "alice@example.com",
                "sub", "subject"));
        String code = tokenStore.issueCode(userInfo, 300);

        OAuthTokenResponse token = controller.token(
                "authorization_code", code, "client", "secret", "callback");
        MockHttpServletRequest userInfoRequest = new MockHttpServletRequest();
        userInfoRequest.addParameter("access_token", token.getAccessToken());
        CheckPasswordResult profile = ssoLoginController.userInfo(userInfoRequest);

        assertThat(token.getTokenType()).isEqualTo("Bearer");
        assertThat(profile)
                .extracting(
                        CheckPasswordResult::getUsername,
                        CheckPasswordResult::getUserCname)
                .containsExactly("alice@example.com", "Alice");
    }

    @Test
    void appendsCompatibilityCodeToRedirect() {
        @SuppressWarnings("unchecked")
        ObjectProvider<HazelcastInstance> hazelcastProvider = mock(ObjectProvider.class);
        when(hazelcastProvider.getIfAvailable()).thenReturn(null);
        OAuthCompatibilityTokenStore tokenStore =
                new OAuthCompatibilityTokenStore(hazelcastProvider);
        ResponseEntity<String> response = ResponseEntity
                .status(HttpStatus.FOUND)
                .location(URI.create("https://platform.example.com/callback?project=default"))
                .build();

        ResponseEntity<String> modified = tokenStore.appendCode(response, "one-time-code");

        assertThat(modified.getHeaders().getLocation().toString())
                .isEqualTo("https://platform.example.com/callback?project=default"
                        + "&code=one-time-code");
    }

    @Test
    void fallsBackToPasswordUserInfoWhenTokenIsAbsent() {
        LoginService loginService = mock(LoginService.class);
        UserInfoService userInfoService = mock(UserInfoService.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<HazelcastInstance> hazelcastProvider = mock(ObjectProvider.class);
        when(hazelcastProvider.getIfAvailable()).thenReturn(null);
        OAuthCompatibilityTokenStore tokenStore =
                new OAuthCompatibilityTokenStore(hazelcastProvider);
        SsoLoginController controller =
                new SsoLoginController(
                        loginService,
                        mock(SsoVerifier.class),
                        userInfoService,
                        tokenStore,
                        mock(ObjectMapper.class),
                        mock(SendMetricsService.class));
        CheckPasswordResult expected = new CheckPasswordResult("alice@example.com");
        when(userInfoService.userInfo(
                org.mockito.ArgumentMatchers.argThat(user ->
                        "alice@example.com".equals(user.getUsername())
                                && "password".equals(user.getPassword())),
                org.mockito.ArgumentMatchers.eq("default"))).thenReturn(expected);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addParameter("username", "alice@example.com");
        request.addParameter("password", "password");
        request.addParameter("project", "default");

        CheckPasswordResult result = controller.userInfo(request);

        assertThat(result).isSameAs(expected);
    }

    @Test
    void delegatesAuthorizationToVerifier() {
        SsoVerifier verifier = mock(SsoVerifier.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<HazelcastInstance> hazelcastProvider = mock(ObjectProvider.class);
        when(hazelcastProvider.getIfAvailable()).thenReturn(null);
        OAuthCompatibilityTokenStore tokenStore =
                new OAuthCompatibilityTokenStore(hazelcastProvider);
        SsoLoginController controller = new SsoLoginController(
                mock(LoginService.class),
                verifier,
                mock(UserInfoService.class),
                tokenStore,
                mock(ObjectMapper.class),
                mock(SendMetricsService.class));
        MockHttpServletRequest request = new MockHttpServletRequest(
                "GET", "/sso/authorize");
        MockHttpServletResponse response = new MockHttpServletResponse();
        CheckTokenResult expected = new CheckTokenResult();
        ResponseEntity<String> redirect = ResponseEntity
                .status(HttpStatus.FOUND)
                .location(URI.create("https://idp.example.com/authorize"))
                .build();
        expected.setResponse(redirect);
        when(verifier.startAuthorization(request, response)).thenReturn(expected);

        ResponseEntity<String> result = controller.authorize(request, response);

        assertThat(result).isSameAs(redirect);
        verify(verifier).startAuthorization(request, response);
    }

    @Test
    void recordsInvalidTokenRequestAsBusinessFailure() {
        SendMetricsService metrics = mock(SendMetricsService.class);
        OAuthCompatibilityController controller = new OAuthCompatibilityController(
                mock(OAuthCompatibilityTokenStore.class),
                new LoginConfig(),
                metrics);

        controller.badRequest(new IllegalArgumentException("invalid code"));

        verify(metrics).send("token", "oauth_token_invalid_grant");
    }

    @Test
    void recordsInvalidUserInfoRequestAsBusinessFailure() {
        SendMetricsService metrics = mock(SendMetricsService.class);
        SsoLoginController controller = new SsoLoginController(
                mock(LoginService.class),
                mock(SsoVerifier.class),
                mock(UserInfoService.class),
                mock(OAuthCompatibilityTokenStore.class),
                mock(ObjectMapper.class),
                metrics);

        MockHttpServletRequest request = new MockHttpServletRequest(
                "POST", "/sso/userinfo");

        controller.badRequest(request, new IllegalArgumentException("invalid token"));

        verify(metrics).send("userinfo", "sso_userinfo_invalid_request");
    }

    @Test
    void classifiesAuthorizeBadRequestWithoutCountingUserInfo() {
        SendMetricsService metrics = mock(SendMetricsService.class);
        SsoLoginController controller = new SsoLoginController(
                mock(LoginService.class),
                mock(SsoVerifier.class),
                mock(UserInfoService.class),
                mock(OAuthCompatibilityTokenStore.class),
                mock(ObjectMapper.class),
                metrics);
        MockHttpServletRequest request = new MockHttpServletRequest(
                "GET", "/sso/authorize");

        controller.badRequest(request, new IllegalArgumentException("missing redirect_uri"));

        verify(metrics).send("authorize", "authorize_fail");
        org.mockito.Mockito.verifyNoMoreInteractions(metrics);
    }
}
