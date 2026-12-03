package com.sensorsdata.analytics.sso.controller;

import com.sensorsdata.analytics.sso.config.LoginConfig;
import com.sensorsdata.analytics.sso.model.OAuthTokenResponse;
import com.sensorsdata.analytics.sso.service.SendMetricsService;
import com.sensorsdata.analytics.sso.service.impl.OAuthCompatibilityTokenStore;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台 OAuth 配置所需的 token 兼容接口。
 *
 * <p>userinfo 与框架原有用户信息入口统一由 {@link SsoLoginController} 提供。</p>
 */
@RestController
@Slf4j
@RequiredArgsConstructor
public class OAuthCompatibilityController {
    private final OAuthCompatibilityTokenStore tokenStore;
    private final LoginConfig loginConfig;
    private final SendMetricsService sendMetricsService;

    @PostMapping("/sso/token")
    public OAuthTokenResponse token(
            @RequestParam(value = "grant_type", required = false) String grantType,
            @RequestParam("code") String code,
            @RequestParam(value = "client_id", required = false) String clientId,
            @RequestParam(value = "client_secret", required = false) String clientSecret,
            @RequestParam(value = "redirect_uri", required = false) String redirectUri) {
        log.info("SSO_ENDPOINT_TOKEN_START grantType={}, clientIdPresent={}, clientSecretPresent={}",
                grantType,
                clientId != null && !clientId.isBlank(),
                clientSecret != null && !clientSecret.isBlank());
        Map<String, Object> attributes = tokenStore.exchangeCode(code);
        log.info("SSO_ENDPOINT_TOKEN_CODE_EXCHANGED");
        String accessToken = tokenStore.issueAccessToken(
                attributes,
                Math.max(1, loginConfig.getOauthCompatibilityAccessTokenTtlSeconds()));

        OAuthTokenResponse response = new OAuthTokenResponse();
        response.setTokenType("Bearer");
        response.setExpiresIn(Math.max(
                1, loginConfig.getOauthCompatibilityAccessTokenTtlSeconds()));
        response.setAccessToken(accessToken);
        response.setScope("openid profile email");
        log.info("SSO_ENDPOINT_TOKEN_SUCCESS expiresIn={}", response.getExpiresIn());
        return response;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, Object> badRequest(IllegalArgumentException exception) {
        log.warn("SSO_ENDPOINT_TOKEN_FAILED message={}", exception.getMessage());
        sendMetricsService.send("token", "oauth_token_invalid_grant");
        return Map.of(
                "error", "invalid_grant",
                "error_description", exception.getMessage());
    }
}
