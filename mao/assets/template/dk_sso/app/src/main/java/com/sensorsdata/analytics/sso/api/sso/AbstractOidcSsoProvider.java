package com.sensorsdata.analytics.sso.api.sso;

import com.sensorsdata.analytics.sso.config.OidcProviderConfig;
import com.sensorsdata.analytics.sso.config.SsoConfig;
import com.sensorsdata.analytics.sso.utils.SsoLogUtils;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;

/**
 * 基于统一提供商配置的 OIDC 实现基类。
 */
@Slf4j
public abstract class AbstractOidcSsoProvider
        extends AbstractOAuth2SsoProvider {
    protected AbstractOidcSsoProvider(SsoConfig config) {
        super(config);
    }

    protected abstract OidcProviderConfig oidcConfig();

    @Override
    protected String clientId() {
        return oidcConfig().oidc().getClientId();
    }

    @Override
    protected String clientSecret() {
        return oidcConfig().oidc().getClientSecret();
    }

    @Override
    protected String baseUrl() {
        return oidcConfig().resolveBaseUrl();
    }

    @Override
    protected String defaultScope() {
        return oidcConfig().resolveScope();
    }

    protected String userInfoUrl() {
        return oidcConfig().resolveUserInfoUrl();
    }

    @Override
    protected String authorizationEndpoint() {
        return oidcConfig().resolveAuthorizationUrl();
    }

    @Override
    public Map<String, Object> loadUserInfo(String accessToken) {
        return loadUserInfo(accessToken, null);
    }

    @Override
    protected Map<String, Object> loadUserInfo(OAuthTokenResponse token) {
        return loadUserInfo(
                token == null ? null : token.getAccessToken(),
                token);
    }

    private Map<String, Object> loadUserInfo(
            String accessToken, OAuthTokenResponse token) {
        String url = userInfoUrl();
        log.info("SSO_OIDC_USERINFO_START provider={}, endpoint={}",
                identityProvider(), SsoLogUtils.safeUri(url));
        try {
            OidcUserInfoResp user = OidcApi.userInfo(url, accessToken);
            if (token != null) {
                OidcTokenClaims.enrich(user, token);
            }
            Map<String, Object> attributes = OidcProfileMapper.toAttributes(user);
            log.info("SSO_OIDC_USERINFO_SUCCESS provider={}, username={}",
                    identityProvider(),
                    SsoLogUtils.maskUsername(
                            attributes.get("username") == null
                                    ? null
                                    : String.valueOf(attributes.get("username"))));
            return attributes;
        } catch (RuntimeException e) {
            log.error("SSO_OIDC_USERINFO_FAILED provider={}, endpoint={}",
                    identityProvider(), SsoLogUtils.safeUri(url), e);
            throw e;
        }
    }

    @Override
    protected OAuthTokenResponse requestToken(
            String baseUrl, OAuthTokenRequest request) {
        return OidcApi.token(oidcConfig().resolveTokenUrl(), request);
    }
}
