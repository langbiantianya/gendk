package com.sensorsdata.analytics.sso.api.generic;

import com.sensorsdata.analytics.sso.api.sso.AbstractOAuth2SsoProvider;
import com.sensorsdata.analytics.sso.api.sso.OAuthTokenRequest;
import com.sensorsdata.analytics.sso.api.sso.OAuthTokenResponse;
import com.sensorsdata.analytics.sso.api.sso.OidcApi;
import com.sensorsdata.analytics.sso.api.sso.SsoIdentityProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProtocol;
import com.sensorsdata.analytics.sso.config.SsoConfig;
import com.sensorsdata.analytics.sso.utils.SsoLogUtils;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

/**
 * 不绑定具体供应商的标准 OIDC/OAuth2 授权码实现。
 */
@Slf4j
public abstract class AbstractGenericSsoProvider extends AbstractOAuth2SsoProvider {
    protected AbstractGenericSsoProvider(SsoConfig config) {
        super(config);
    }

    @Override
    public SsoIdentityProvider identityProvider() {
        return SsoIdentityProvider.GENERIC;
    }

    protected SsoConfig.Generic genericConfig() {
        return config.getGeneric();
    }

    @Override
    protected String clientId() {
        return requireValue(
                genericConfig().getClientId(), "sso.generic.client_id is required");
    }

    @Override
    protected String clientSecret() {
        return requirePresent(
                genericConfig().getClientSecret(), "sso.generic.client_secret is required");
    }

    @Override
    protected String baseUrl() {
        return requireValue(
                genericConfig().getTokenUrl(), "sso.generic.token_url is required");
    }

    @Override
    protected String defaultScope() {
        String scope = StringUtils.trimToNull(genericConfig().getScope());
        if (scope != null) {
            return scope;
        }
        return protocol() == SsoProtocol.OIDC ? "openid profile email" : "";
    }

    @Override
    protected String authorizationEndpoint() {
        return requireValue(
                genericConfig().getAuthorizationUrl(),
                "sso.generic.authorization_url is required");
    }

    @Override
    public AuthorizationRedirect createAuthorizationRequest(
            String redirectUri, String responseType) {
        requireRedirectUri(redirectUri);
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put("client_id", clientId());
        parameters.put("response_type", StringUtils.defaultIfBlank(responseType, "code"));
        parameters.put(
                "redirect_uri",
                requireValue(config.getCallback(), "sso.callback is required"));
        String scope = defaultScope();
        if (StringUtils.isNotBlank(scope)) {
            parameters.put("scope", scope);
        }
        parameters.put("state", encryptState(redirectUri));
        log.info("SSO_GENERIC_AUTHORIZE_REQUEST provider={}, protocol={}, endpoint={}, scope={}",
                identityProvider(),
                protocol(),
                SsoLogUtils.safeUri(authorizationEndpoint()),
                scope);
        return new AuthorizationRedirect(authorizationEndpoint(), parameters);
    }

    @Override
    protected OAuthTokenResponse requestToken(
            String baseUrl, OAuthTokenRequest request) {
        return OidcApi.token(baseUrl, request);
    }

    @Override
    public Map<String, Object> loadUserInfo(String accessToken) {
        String endpoint = requireValue(
                genericConfig().getUserInfoUrl(), "sso.generic.user_info_url is required");
        log.info("SSO_GENERIC_USERINFO_START provider={}, protocol={}, endpoint={}",
                identityProvider(), protocol(), SsoLogUtils.safeUri(endpoint));
        try {
            Map<String, Object> claims = OidcApi.userInfoClaims(endpoint, accessToken);
            Map<String, Object> attributes = GenericProfileMapper.toAttributes(claims, genericConfig());
            log.info("SSO_GENERIC_USERINFO_SUCCESS provider={}, protocol={}, username={}",
                    identityProvider(),
                    protocol(),
                    SsoLogUtils.maskUsername(String.valueOf(attributes.get("username"))));
            return attributes;
        } catch (RuntimeException e) {
            log.error("SSO_GENERIC_USERINFO_FAILED provider={}, protocol={}, endpoint={}",
                    identityProvider(), protocol(), SsoLogUtils.safeUri(endpoint), e);
            throw e;
        }
    }

    private static String requireValue(String value, String message) {
        if (StringUtils.isBlank(value)) {
            throw new IllegalStateException(message);
        }
        return value.trim();
    }

    private static String requirePresent(String value, String message) {
        if (StringUtils.isBlank(value)) {
            throw new IllegalStateException(message);
        }
        return value;
    }
}
