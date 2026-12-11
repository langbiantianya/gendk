package com.sensorsdata.analytics.sso.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.sensorsdata.analytics.sso.model.CheckPasswordResult;
import com.sensorsdata.analytics.sso.model.LoginServerUserInfo;
import com.sensorsdata.analytics.sso.service.LoginService;
import com.sensorsdata.analytics.sso.service.SendMetricsService;
import com.sensorsdata.analytics.sso.service.SsoVerifier;
import com.sensorsdata.analytics.sso.service.UserInfoService;
import com.sensorsdata.analytics.sso.service.impl.OAuthCompatibilityTokenStore;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import tools.jackson.databind.ObjectMapper;

class SsoLoginControllerUserInfoTest {

    @Test
    void acceptsAccountNameCredentialField() {
        assertCredentialField("account_name");
    }

    @Test
    void acceptsCamelCaseAccountNameCredentialField() {
        assertCredentialField("accountName");
    }

    private void assertCredentialField(String accountField) {
        UserInfoService userInfoService = mock(UserInfoService.class);
        CheckPasswordResult expected = new CheckPasswordResult("user@example.com");
        when(userInfoService.userInfo(
                any(LoginServerUserInfo.class),
                isNull()))
                .thenReturn(expected);
        SsoLoginController controller = new SsoLoginController(
                mock(LoginService.class),
                mock(SsoVerifier.class),
                userInfoService,
                mock(OAuthCompatibilityTokenStore.class),
                new ObjectMapper(),
                mock(SendMetricsService.class));
        MockHttpServletRequest request =
                new MockHttpServletRequest("POST", "/sso/userinfo");
        request.setContentType("application/json");
        request.setContent(("""
                {
                  "%s": "user@example.com",
                  "password": "sso-generated-password",
                  "expired_interval": null,
                  "valid_code": null
                }
                """.formatted(accountField)).getBytes(StandardCharsets.UTF_8));

        assertThat(controller.userInfo(request)).isSameAs(expected);
        ArgumentCaptor<LoginServerUserInfo> credentials =
                ArgumentCaptor.forClass(LoginServerUserInfo.class);
        verify(userInfoService)
                .userInfo(credentials.capture(), isNull());
        assertThat(credentials.getValue().getUsername()).isEqualTo("user@example.com");
    }
}
