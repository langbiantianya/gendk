package com.sensorsdata.analytics.sso.api.feishu;

import com.sensorsdata.analytics.sso.api.sso.AbstractOAuth2SsoProvider;
import com.sensorsdata.analytics.sso.api.sso.OAuthTokenRequest;
import com.sensorsdata.analytics.sso.api.sso.OAuthTokenResponse;
import com.sensorsdata.analytics.sso.api.sso.SsoIdentityProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProtocol;
import com.sensorsdata.analytics.sso.api.sso.SsoProvider;
import com.sensorsdata.analytics.sso.config.SsoConfig;
import com.sensorsdata.analytics.sso.utils.SsoLogUtils;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

/**
 * 飞书 OAuth2 授权码单点登录。
 */
@Slf4j
@Component
public class OAuth2FeishuSsoProvider extends AbstractOAuth2SsoProvider {
    public OAuth2FeishuSsoProvider(SsoConfig config) {
        super(config);
    }

    @Override
    public SsoIdentityProvider identityProvider() {
        return SsoIdentityProvider.FEISHU;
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
        log.info("SSO_FEISHU_AUTHORIZE_REQUEST endpoint={}, scope={}",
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
                config.getFeishu().getOauth().getScope(),
                "contact:user.base:readonly");
    }

    @Override
    protected OAuthTokenResponse requestToken(
            String baseUrl, OAuthTokenRequest request) {
        return FeishuApi.token(requireTokenUrl(), request);
    }

    @Override
    public Map<String, Object> loadUserInfo(String accessToken) {
        String userInfoUrl = requireUserInfoUrl();
        log.info("SSO_FEISHU_USERINFO_START endpoint={}",
                SsoLogUtils.safeUri(userInfoUrl));
        try {
            FeishuUserInfoResponse user = FeishuApi.userInfo(
                    userInfoUrl, accessToken);
            String username = username(user.getData());
            if (StringUtils.isBlank(username)) {
                throw new IllegalArgumentException(
                        "Feishu userinfo has no usable username attribute");
            }
            String displayName = firstNonBlank(
                    user.getData().getName(),
                    user.getData().getEnName(),
                    username);
            String email = firstNonBlank(
                    user.getData().getEnterpriseEmail(),
                    user.getData().getEmail());

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("sub", subject(user.getData(), username));
            result.put("username", username);
            result.put("preferred_username", username);
            result.put("user_cname", displayName);
            result.put("email", email);
            log.info("SSO_FEISHU_USERINFO_SUCCESS username={}, emailPresent={}",
                    SsoLogUtils.maskUsername(username),
                    StringUtils.isNotBlank(email));
            return result;
        } catch (RuntimeException e) {
            log.error("SSO_FEISHU_USERINFO_FAILED endpoint={}",
                    SsoLogUtils.safeUri(userInfoUrl), e);
            throw e;
        }
    }

    static String username(FeishuUserInfoResponse.UserData user, String attribute) {
        if (user == null) {
            return null;
        }
        String configured = switch (normalize(attribute)) {
            case "open_id" -> user.getOpenId();
            case "union_id" -> user.getUnionId();
            case "email" -> user.getEmail();
            case "enterprise_email" -> user.getEnterpriseEmail();
            case "mobile" -> user.getMobile();
            case "employee_no" -> user.getEmployeeNo();
            case "name" -> user.getName();
            case "en_name" -> user.getEnName();
            default -> user.getUserId();
        };
        return firstNonBlank(
                configured,
                user.getUserId(),
                user.getEnterpriseEmail(),
                user.getEmail(),
                user.getOpenId());
    }

    private String username(FeishuUserInfoResponse.UserData user) {
        return username(user, config.getFeishu().getOauth().getUsernameAttribute());
    }

    private static String subject(FeishuUserInfoResponse.UserData user, String username) {
        String identity = firstNonBlank(
                user.getUnionId(),
                user.getOpenId(),
                user.getUserId(),
                username);
        String tenant = firstNonBlank(user.getTenantKey());
        return StringUtils.isBlank(tenant)
                ? "feishu:" + identity
                : "feishu:" + tenant + ":" + identity;
    }

    private String requireAppId() {
        String appId = config.getFeishu().getAppId();
        if (StringUtils.isBlank(appId)) {
            throw new IllegalStateException("sso.feishu.app_id is required");
        }
        return appId;
    }

    private String requireAppSecret() {
        String appSecret = config.getFeishu().getAppSecret();
        if (StringUtils.isBlank(appSecret)) {
            throw new IllegalStateException("sso.feishu.app_secret is required");
        }
        return appSecret;
    }

    private String requireAuthorizationUrl() {
        String url = config.getFeishu().getOauth().getAuthorizationUrl();
        if (StringUtils.isBlank(url)) {
            throw new IllegalStateException(
                    "sso.feishu.oauth.authorization_url is required");
        }
        return url;
    }

    private String requireTokenUrl() {
        String url = config.getFeishu().getOauth().getTokenUrl();
        if (StringUtils.isBlank(url)) {
            throw new IllegalStateException("sso.feishu.oauth.token_url is required");
        }
        return url;
    }

    private String requireUserInfoUrl() {
        String url = config.getFeishu().getOauth().getUserInfoUrl();
        if (StringUtils.isBlank(url)) {
            throw new IllegalStateException(
                    "sso.feishu.oauth.user_info_url is required");
        }
        return url;
    }

    private String requireCallback() {
        if (StringUtils.isBlank(config.getCallback())) {
            throw new IllegalStateException("sso.callback is required");
        }
        return config.getCallback();
    }

    private static String normalize(String attribute) {
        return StringUtils.defaultIfBlank(attribute, "user_id")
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
