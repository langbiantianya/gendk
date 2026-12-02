package com.sensorsdata.analytics.sso.api.sso;

import com.sensorsdata.analytics.sso.config.SsoConfig;
import com.sensorsdata.analytics.sso.util.AesUtil;
import com.sensorsdata.analytics.sso.utils.SsoLogUtils;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

/**
 * 各身份提供商共用的 OAuth2/OIDC 授权码流程。
 */
@Slf4j
public abstract class AbstractOAuth2SsoProvider implements SsoProvider {
    protected final SsoConfig config;

    protected AbstractOAuth2SsoProvider(SsoConfig config) {
        this.config = config;
    }

    protected abstract String clientId();

    protected abstract String clientSecret();

    protected abstract String baseUrl();

    protected abstract String defaultScope();

    protected abstract OAuthTokenResponse requestToken(
            String baseUrl, OAuthTokenRequest request);

    @Override
    public AuthorizationRedirect createAuthorizationRequest(
            String redirectUri, String responseType) {
        requireRedirectUri(redirectUri);
        String state = encryptState(redirectUri);

        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put("client_id", clientId());
        parameters.put("response_type", StringUtils.defaultIfBlank(responseType, "code"));
        parameters.put("redirect_uri", config.getCallback());
        parameters.put("response_mode", "query");
        parameters.put("scope", defaultScope());
        parameters.put("state", state);
        log.info("SSO_PROVIDER_AUTHORIZE_REQUEST provider={}, protocol={}, endpoint={}, scope={}",
                identityProvider(),
                protocol(),
                SsoLogUtils.safeUri(authorizationEndpoint()),
                defaultScope());
        return new AuthorizationRedirect(authorizationEndpoint(), parameters);
    }

    @Override
    public AuthenticationResult authenticateCallback(CallbackRequest request) {
        log.info("SSO_PROVIDER_CALLBACK_START provider={}, protocol={}, codePresent={}, statePresent={}",
                identityProvider(),
                protocol(),
                StringUtils.isNotBlank(request.code()),
                StringUtils.isNotBlank(request.state()));
        String redirectUri = decryptState(request.state());
        log.info("SSO_PROVIDER_STATE_DECRYPTED provider={}, protocol={}",
                identityProvider(), protocol());
        if (StringUtils.isNotBlank(request.error())) {
            throw new IllegalArgumentException(
                    "identity provider returned an error: " + request.error());
        }
        if (StringUtils.isBlank(request.code())) {
            throw new IllegalArgumentException("authorization code is missing");
        }
        OAuthTokenResponse token = exchangeCode(new TokenExchangeRequest(
                "authorization_code",
                request.code(),
                null,
                null,
                config.getCallback(),
                null));
        if (token == null || StringUtils.isBlank(token.getAccessToken())) {
            throw new IllegalArgumentException("identity provider did not return an access token");
        }
        Map<String, Object> user = loadUserInfo(token);
        SsoUserProfile profile = new SsoUserProfile(
                value(user, "sub"),
                firstNonBlank(value(user, "username"), value(user, "preferred_username")),
                value(user, "user_cname"),
                value(user, "email"));
        log.info("SSO_PROVIDER_CALLBACK_SUCCESS provider={}, protocol={}, username={}",
                identityProvider(),
                protocol(),
                SsoLogUtils.maskUsername(profile.username()));
        return new AuthenticationResult(profile, redirectUri);
    }

    @Override
    public OAuthTokenResponse exchangeCode(TokenExchangeRequest request) {
        log.info("SSO_PROVIDER_TOKEN_EXCHANGE_START provider={}, protocol={}, grantType={}",
                identityProvider(),
                protocol(),
                StringUtils.defaultIfBlank(request.grantType(), "authorization_code"));
        OAuthTokenRequest tokenRequest = OAuthTokenRequest.builder()
                .grantType(StringUtils.defaultIfBlank(request.grantType(), "authorization_code"))
                .code(request.code())
                .clientId(StringUtils.defaultIfBlank(request.clientId(), clientId()))
                .clientSecret(StringUtils.defaultIfBlank(request.clientSecret(), clientSecret()))
                .redirectUri(config.getCallback())
                .scope(StringUtils.defaultIfBlank(request.scope(), defaultScope()))
                .build();
        try {
            OAuthTokenResponse response = requestToken(requireBaseUrl(), tokenRequest);
            log.info("SSO_PROVIDER_TOKEN_EXCHANGE_SUCCESS provider={}, protocol={}, tokenPresent={}",
                    identityProvider(),
                    protocol(),
                    response != null && StringUtils.isNotBlank(response.getAccessToken()));
            return response;
        } catch (RuntimeException e) {
            log.error("SSO_PROVIDER_TOKEN_EXCHANGE_FAILED provider={}, protocol={}",
                    identityProvider(), protocol(), e);
            throw e;
        }
    }

    /**
     * 部分 OAuth2 提供商的用户信息查询除了 access token 外还需要 token 响应中的 openid 等信息。
     */
    protected Map<String, Object> loadUserInfo(OAuthTokenResponse token) {
        return loadUserInfo(token.getAccessToken());
    }

    protected String requireBaseUrl() {
        String baseUrl = baseUrl();
        if (StringUtils.isBlank(baseUrl)) {
            throw new IllegalStateException("OAuth2/OIDC base_url is required");
        }
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    protected String authorizationEndpoint() {
        return requireBaseUrl() + "/authorize";
    }

    protected static void requireRedirectUri(String redirectUri) {
        if (StringUtils.isBlank(redirectUri)) {
            throw new IllegalArgumentException("redirect_uri is required");
        }
    }

    protected static String encryptState(String value) {
        try {
            return AesUtil.encrypt(value);
        } catch (Exception e) {
            throw new IllegalStateException("failed to encrypt SSO state", e);
        }
    }

    protected static String decryptState(String state) {
        if (StringUtils.isBlank(state)) {
            throw new IllegalArgumentException("SSO state is missing");
        }
        try {
            return AesUtil.decrypt(state);
        } catch (Exception e) {
            throw new IllegalArgumentException("invalid SSO state", e);
        }
    }

    private static String value(Map<String, Object> values, String key) {
        Object value = values.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (StringUtils.isNotBlank(value)) {
                return value;
            }
        }
        return null;
    }
}
