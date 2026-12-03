package com.sensorsdata.analytics.sso.api.wechat;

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
 * 微信开放平台网站应用扫码登录。
 */
@Slf4j
@Component
public class OAuth2WeChatSsoProvider extends AbstractOAuth2SsoProvider {
    public OAuth2WeChatSsoProvider(SsoConfig config) {
        super(config);
    }

    @Override
    public SsoIdentityProvider identityProvider() {
        return SsoIdentityProvider.WECHAT;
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
        parameters.put("appid", requireAppId());
        parameters.put("redirect_uri", requireCallback());
        parameters.put("response_type",
                StringUtils.defaultIfBlank(responseType, "code"));
        parameters.put("scope", defaultScope());
        parameters.put("state", encryptState(redirectUri));
        String authorizationUrl = requireAuthorizationUrl();
        log.info("SSO_WECHAT_AUTHORIZE_REQUEST endpoint={}, scope={}",
                SsoLogUtils.safeUri(authorizationUrl), defaultScope());
        return new AuthorizationRedirect(authorizationUrl, parameters);
    }

    @Override
    protected String clientId() {
        return requireAppId();
    }

    @Override
    protected String clientSecret() {
        return requireAppSecret();
    }

    @Override
    protected String baseUrl() {
        return requireAuthorizationUrl();
    }

    @Override
    protected String defaultScope() {
        return StringUtils.defaultIfBlank(
                config.getWechat().getOauth().getScope(), "snsapi_login");
    }

    @Override
    protected OAuthTokenResponse requestToken(
            String baseUrl, OAuthTokenRequest request) {
        WeChatTokenResponse token = WeChatApi.token(
                config.getWechat().getOauth().getTokenUrl(),
                requireAppId(),
                requireAppSecret(),
                request.getCode());
        return token.toOAuthTokenResponse();
    }

    @Override
    public Map<String, Object> loadUserInfo(String accessToken) {
        throw new IllegalArgumentException(
                "WeChat user information requires a callback code");
    }

    @Override
    protected Map<String, Object> loadUserInfo(OAuthTokenResponse token) {
        if (StringUtils.isBlank(token.getOpenId())) {
            throw new IllegalArgumentException(
                    "WeChat token response has no openid");
        }
        String userInfoUrl = config.getWechat().getOauth().getUserInfoUrl();
        log.info("SSO_WECHAT_USERINFO_START endpoint={}",
                SsoLogUtils.safeUri(userInfoUrl));
        try {
            WeChatUserInfoResponse user = WeChatApi.userInfo(
                    userInfoUrl, token.getAccessToken(), token.getOpenId());
            Map<String, Object> attributes = attributes(
                    requireAppId(),
                    token.getOpenId(),
                    firstNonBlank(token.getUnionId(), user.getUnionId()),
                    user,
                    config.getWechat().getOauth().getUsernameAttribute());
            log.info("SSO_WECHAT_USERINFO_SUCCESS username={}",
                    SsoLogUtils.maskUsername(
                            attributes.get("username") == null
                                    ? null
                                    : String.valueOf(attributes.get("username"))));
            return attributes;
        } catch (RuntimeException e) {
            log.error("SSO_WECHAT_USERINFO_FAILED endpoint={}",
                    SsoLogUtils.safeUri(userInfoUrl), e);
            throw e;
        }
    }

    static Map<String, Object> attributes(
            String appId,
            String openId,
            String unionId,
            WeChatUserInfoResponse user,
            String usernameAttribute) {
        String username = username(
                openId, unionId, user == null ? null : user.getNickname(),
                usernameAttribute);
        String identity = StringUtils.defaultIfBlank(unionId, openId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sub", "wechat:" + appId + ":" + identity);
        result.put("username", username);
        result.put("preferred_username", username);
        result.put("user_cname", firstNonBlank(
                user == null ? null : user.getNickname(), username));
        return result;
    }

    static String username(
            String openId,
            String unionId,
            String nickname,
            String attribute) {
        return switch (normalize(attribute)) {
            case "unionid" -> firstNonBlank(unionId, openId);
            case "nickname" -> firstNonBlank(nickname, openId);
            default -> openId;
        };
    }

    private String requireAppId() {
        String appId = config.getWechat().getAppId();
        if (StringUtils.isBlank(appId)) {
            throw new IllegalStateException("sso.wechat.app_id is required");
        }
        return appId;
    }

    private String requireAppSecret() {
        String appSecret = config.getWechat().getAppSecret();
        if (StringUtils.isBlank(appSecret)) {
            throw new IllegalStateException("sso.wechat.app_secret is required");
        }
        return appSecret;
    }

    private String requireCallback() {
        if (StringUtils.isBlank(config.getCallback())) {
            throw new IllegalStateException("sso.callback is required");
        }
        return config.getCallback();
    }

    private String requireAuthorizationUrl() {
        String url = config.getWechat().getOauth().getAuthorizationUrl();
        if (StringUtils.isBlank(url)) {
            throw new IllegalStateException(
                    "sso.wechat.oauth.authorization_url is required");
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
