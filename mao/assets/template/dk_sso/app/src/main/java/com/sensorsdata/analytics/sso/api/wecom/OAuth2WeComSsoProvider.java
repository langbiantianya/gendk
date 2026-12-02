package com.sensorsdata.analytics.sso.api.wecom;

import com.sensorsdata.analytics.sso.api.sso.OAuthTokenResponse;
import com.sensorsdata.analytics.sso.api.sso.SsoIdentityProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProtocol;
import com.sensorsdata.analytics.sso.api.sso.SsoProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoUserProfile;
import com.sensorsdata.analytics.sso.config.SsoConfig;
import com.sensorsdata.analytics.sso.util.AesUtil;
import com.sensorsdata.analytics.sso.utils.SsoLogUtils;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

/**
 * 企业微信 OAuth2 网页授权和扫码登录。
 */
@Component
@Slf4j
public class OAuth2WeComSsoProvider implements SsoProvider {
    private static final String WEB_AUTHORIZATION_URL =
            "https://open.weixin.qq.com/connect/oauth2/authorize#wechat_redirect";
    private static final String QR_AUTHORIZATION_URL =
            "https://login.work.weixin.qq.com/wwlogin/sso/login";

    private final SsoConfig config;
    private volatile WeComTokenResponse cachedAccessToken;
    private volatile long cachedAccessTokenExpiresAt;

    public OAuth2WeComSsoProvider(SsoConfig config) {
        this.config = config;
    }

    @Override
    public SsoIdentityProvider identityProvider() {
        return SsoIdentityProvider.WECOM;
    }

    @Override
    public SsoProtocol protocol() {
        return SsoProtocol.OAUTH2;
    }

    @Override
    public AuthorizationRedirect createAuthorizationRequest(
            String redirectUri, String responseType) {
        if (StringUtils.isBlank(redirectUri)) {
            throw new IllegalArgumentException("redirect_uri is required");
        }
        String corpId = requireCorpId();
        String agentId = requireAgentId();
        SsoConfig.WeComOAuth oauth = config.getWecom().getOauth();
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put("appid", corpId);
        parameters.put("agentid", agentId);
        parameters.put("redirect_uri", requireCallback());
        parameters.put("state", encryptState(redirectUri));

        WeComAuthorizationMode mode = oauth.getAuthorizationMode() == null
                ? WeComAuthorizationMode.WEB
                : oauth.getAuthorizationMode();
        log.info("SSO_WECOM_AUTHORIZE_REQUEST mode={}, scope={}",
                mode,
                StringUtils.defaultIfBlank(oauth.getScope(), "snsapi_base"));
        if (mode == WeComAuthorizationMode.QR) {
            parameters.put("login_type", "CorpApp");
            return new AuthorizationRedirect(
                    StringUtils.defaultIfBlank(
                            oauth.getAuthorizationUrl(), QR_AUTHORIZATION_URL),
                    parameters);
        }

        parameters.put("response_type",
                StringUtils.defaultIfBlank(responseType, "code"));
        parameters.put("scope",
                StringUtils.defaultIfBlank(oauth.getScope(), "snsapi_base"));
        return new AuthorizationRedirect(
                StringUtils.defaultIfBlank(
                        oauth.getAuthorizationUrl(), WEB_AUTHORIZATION_URL),
                parameters);
    }

    @Override
    public AuthenticationResult authenticateCallback(CallbackRequest request) {
        log.info("SSO_WECOM_CALLBACK_START codePresent={}, statePresent={}",
                StringUtils.isNotBlank(request.code()),
                StringUtils.isNotBlank(request.state()));
        try {
            String redirectUri = decryptState(request.state());
            log.info("SSO_WECOM_STATE_DECRYPTED");
            if (StringUtils.isNotBlank(request.error())) {
                throw new IllegalArgumentException(
                        "identity provider returned an error: " + request.error());
            }
            if (StringUtils.isBlank(request.code())) {
                throw new IllegalArgumentException("authorization code is missing");
            }

            String apiBaseUrl = config.getWecom().getOauth().getApiBaseUrl();
            WeComTokenResponse token = accessToken(apiBaseUrl);
            log.info("SSO_WECOM_USER_IDENTITY_START");
            WeComUserIdentityResponse identity = WeComApi.userIdentity(
                    apiBaseUrl, token.getAccessToken(), request.code());
            log.info("SSO_WECOM_USER_IDENTITY_SUCCESS userid={}",
                    SsoLogUtils.maskUsername(identity.getUserId()));
            log.info("SSO_WECOM_USER_DETAIL_START");
            WeComUserInfoResponse user = WeComApi.userInfo(
                    apiBaseUrl, token.getAccessToken(), identity.getUserId());
            SsoUserProfile profile =
                    mapUserProfile(requireCorpId(), identity.getUserId(), user);
            log.info("SSO_WECOM_CALLBACK_SUCCESS username={}",
                    SsoLogUtils.maskUsername(profile.username()));
            return new AuthenticationResult(profile, redirectUri);
        } catch (RuntimeException e) {
            log.error("SSO_WECOM_CALLBACK_FAILED", e);
            throw e;
        }
    }

    @Override
    public OAuthTokenResponse exchangeCode(TokenExchangeRequest request) {
        log.warn("SSO_WECOM_CODE_EXCHANGE_UNSUPPORTED");
        throw new IllegalArgumentException(
                "WeCom authorization codes must be processed through the SSO callback");
    }

    @Override
    public Map<String, Object> loadUserInfo(String accessToken) {
        log.warn("SSO_WECOM_USERINFO_UNSUPPORTED");
        throw new IllegalArgumentException(
                "WeCom user information requires a callback code and member userid");
    }

    static SsoUserProfile mapUserProfile(
            String corpId, String identityUserId, WeComUserInfoResponse user) {
        String userId = firstNonBlank(
                user == null ? null : user.getUserId(),
                identityUserId);
        if (StringUtils.isBlank(userId)) {
            throw new IllegalArgumentException("WeCom userid is missing");
        }
        String displayName = user == null
                ? null
                : firstNonBlank(user.getName(), user.getAlias(), userId);
        String email = user == null ? null : user.getEmail();
        return new SsoUserProfile(
                "wecom:" + corpId + ":" + userId,
                userId,
                displayName,
                email);
    }

    private String requireCorpId() {
        String corpId = config.getWecom().getCorpId();
        if (StringUtils.isBlank(corpId)) {
            throw new IllegalStateException("sso.wecom.corp_id is required");
        }
        return corpId;
    }

    private String requireAgentId() {
        String agentId = config.getWecom().getAgentId();
        if (StringUtils.isBlank(agentId)) {
            throw new IllegalStateException("sso.wecom.agent_id is required");
        }
        return agentId;
    }

    private String requireCorpSecret() {
        String corpSecret = config.getWecom().getOauth().getCorpSecret();
        if (StringUtils.isBlank(corpSecret)) {
            throw new IllegalStateException("sso.wecom.oauth.corp_secret is required");
        }
        return corpSecret;
    }

    private WeComTokenResponse accessToken(String apiBaseUrl) {
        long now = System.currentTimeMillis();
        WeComTokenResponse token = cachedAccessToken;
        if (token != null && now < cachedAccessTokenExpiresAt) {
            log.info("SSO_WECOM_ACCESS_TOKEN_CACHE_HIT");
            return token;
        }
        synchronized (this) {
            if (cachedAccessToken != null && now < cachedAccessTokenExpiresAt) {
                log.info("SSO_WECOM_ACCESS_TOKEN_CACHE_HIT");
                return cachedAccessToken;
            }
            log.info("SSO_WECOM_ACCESS_TOKEN_REFRESH_START");
            WeComTokenResponse refreshed = WeComApi.accessToken(
                    apiBaseUrl,
                    requireCorpId(),
                    requireCorpSecret());
            int expiresIn = refreshed.getExpiresIn() == null
                    ? 7_200
                    : Math.max(1, refreshed.getExpiresIn());
            long refreshAfterSeconds = Math.max(1, expiresIn - 60);
            cachedAccessToken = refreshed;
            cachedAccessTokenExpiresAt =
                    System.currentTimeMillis() + refreshAfterSeconds * 1_000;
            log.info("SSO_WECOM_ACCESS_TOKEN_REFRESH_SUCCESS expiresIn={}", expiresIn);
            return refreshed;
        }
    }

    private String requireCallback() {
        if (StringUtils.isBlank(config.getCallback())) {
            throw new IllegalStateException("sso.callback is required");
        }
        return config.getCallback();
    }

    private static String encryptState(String value) {
        try {
            return AesUtil.encrypt(value);
        } catch (Exception e) {
            throw new IllegalStateException("failed to encrypt SSO state", e);
        }
    }

    private static String decryptState(String state) {
        if (StringUtils.isBlank(state)) {
            throw new IllegalArgumentException("SSO state is missing");
        }
        try {
            return AesUtil.decrypt(state);
        } catch (Exception e) {
            throw new IllegalArgumentException("invalid SSO state", e);
        }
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
