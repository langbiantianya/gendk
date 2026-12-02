package com.sensorsdata.analytics.sso.api.sso;

import java.util.Map;

/**
 * SSO 身份提供商协议适配器。控制器通过 provider + protocol 配置选择实现。
 */
public interface SsoProvider {

    SsoIdentityProvider identityProvider();

    SsoProtocol protocol();

    AuthorizationRedirect createAuthorizationRequest(String redirectUri, String responseType);

    AuthenticationResult authenticateCallback(CallbackRequest request);

    OAuthTokenResponse exchangeCode(TokenExchangeRequest request);

    Map<String, Object> loadUserInfo(String accessToken);

    record AuthorizationRedirect(String url, Map<String, String> parameters) {
    }

    record CallbackRequest(
            String code,
            String state,
            String error,
            String errorDescription,
            String samlResponse,
            String relayState) {
    }

    record AuthenticationResult(SsoUserProfile profile, String redirectUri) {
    }

    record TokenExchangeRequest(
            String grantType,
            String code,
            String clientId,
            String clientSecret,
            String redirectUri,
            String scope) {
    }
}
