package com.sensorsdata.analytics.sso.api.qq;

import com.sensorsdata.analytics.sso.api.sso.AbstractOAuth2SsoProvider;
import com.sensorsdata.analytics.sso.api.sso.OAuthTokenRequest;
import com.sensorsdata.analytics.sso.api.sso.OAuthTokenResponse;
import com.sensorsdata.analytics.sso.api.sso.SsoIdentityProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProtocol;
import com.sensorsdata.analytics.sso.config.SsoConfig;
import com.sensorsdata.analytics.sso.utils.SsoLogUtils;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

/**
 * QQ Connect OAuth2 授权码登录。
 */
@Slf4j
@Component
public class OAuth2QqSsoProvider extends AbstractOAuth2SsoProvider {
    public OAuth2QqSsoProvider(SsoConfig config) {
        super(config);
    }

    @Override
    public SsoIdentityProvider identityProvider() {
        return SsoIdentityProvider.QQ;
    }

    @Override
    public SsoProtocol protocol() {
        return SsoProtocol.OAUTH2;
    }

    @Override
    public AuthorizationRedirect createAuthorizationRequest(
            String redirectUri, String responseType) {
        requireRedirectUri(redirectUri);
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put("client_id", requireAppId());
        parameters.put("response_type",
                StringUtils.defaultIfBlank(responseType, "code"));
        parameters.put("redirect_uri", requireCallback());
        parameters.put("scope", defaultScope());
        parameters.put("state", encryptState(redirectUri));
        String authorizationUrl = requireAuthorizationUrl();
        log.info("SSO_QQ_AUTHORIZE_REQUEST endpoint={}, scope={}",
                SsoLogUtils.safeUri(authorizationUrl), defaultScope());
        return new AuthorizationRedirect(authorizationUrl, parameters);
    }

    @Override
    protected String clientId() {
        return requireAppId();
    }

    @Override
    protected String clientSecret() {
        return requireAppKey();
    }

    @Override
    protected String baseUrl() {
        return requireAuthorizationUrl();
    }

    @Override
    protected String defaultScope() {
        return StringUtils.defaultIfBlank(
                config.getQq().getOauth().getScope(), "get_user_info");
    }

    @Override
    protected OAuthTokenResponse requestToken(
            String baseUrl, OAuthTokenRequest request) {
        return QqApi.token(config.getQq().getOauth().getTokenUrl(), request);
    }

    @Override
    public Map<String, Object> loadUserInfo(String accessToken) {
        String openIdUrl = config.getQq().getOauth().getOpenIdUrl();
        String userInfoUrl = config.getQq().getOauth().getUserInfoUrl();
        log.info("SSO_QQ_USERINFO_START openIdEndpoint={}, userInfoEndpoint={}",
                SsoLogUtils.safeUri(openIdUrl),
                SsoLogUtils.safeUri(userInfoUrl));
        try {
            QqOpenIdResponse identity = QqApi.openId(openIdUrl, accessToken);
            QqUserInfoResponse user = QqApi.userInfo(
                    userInfoUrl, requireAppId(), accessToken, identity.getOpenId());
            Map<String, Object> attributes = attributes(
                    requireAppId(),
                    identity.getOpenId(),
                    user,
                    config.getQq().getOauth().getUsernameAttribute());
            log.info("SSO_QQ_USERINFO_SUCCESS username={}",
                    SsoLogUtils.maskUsername(
                            attributes.get("username") == null
                                    ? null
                                    : String.valueOf(attributes.get("username"))));
            return attributes;
        } catch (RuntimeException e) {
            log.error("SSO_QQ_USERINFO_FAILED openIdEndpoint={}, userInfoEndpoint={}",
                    SsoLogUtils.safeUri(openIdUrl),
                    SsoLogUtils.safeUri(userInfoUrl), e);
            throw e;
        }
    }

    static Map<String, Object> attributes(
            String appId,
            String openId,
            QqUserInfoResponse user,
            String usernameAttribute) {
        String username = username(
                openId,
                user == null ? null : user.getNickname(),
                usernameAttribute);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sub", "qq:" + appId + ":" + openId);
        result.put("username", username);
        result.put("preferred_username", username);
        result.put("user_cname", firstNonBlank(
                user == null ? null : user.getNickname(), username));
        return result;
    }

    static String username(String openId, String nickname, String attribute) {
        return switch (normalize(attribute)) {
            case "nickname" -> StringUtils.defaultIfBlank(nickname, openId);
            default -> openId;
        };
    }

    private String requireAppId() {
        String appId = config.getQq().getAppId();
        if (StringUtils.isBlank(appId)) {
            throw new IllegalStateException("sso.qq.app_id is required");
        }
        return appId;
    }

    private String requireAppKey() {
        String appKey = config.getQq().getAppKey();
        if (StringUtils.isBlank(appKey)) {
            throw new IllegalStateException("sso.qq.app_key is required");
        }
        return appKey;
    }

    private String requireCallback() {
        if (StringUtils.isBlank(config.getCallback())) {
            throw new IllegalStateException("sso.callback is required");
        }
        return config.getCallback();
    }

    private String requireAuthorizationUrl() {
        String url = config.getQq().getOauth().getAuthorizationUrl();
        if (StringUtils.isBlank(url)) {
            throw new IllegalStateException("sso.qq.oauth.authorization_url is required");
        }
        return url;
    }

    private static String normalize(String value) {
        return StringUtils.defaultString(value)
                .trim()
                .toLowerCase()
                .replace('-', '_');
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
