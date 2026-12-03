package com.sensorsdata.analytics.sso.api.wechat;

import com.sensorsdata.analytics.sso.utils.SsoLogUtils;
import java.net.http.HttpClient;
import java.time.Duration;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * 微信开放平台网站应用 OAuth2 接口客户端。
 */
@Slf4j
@UtilityClass
public class WeChatApi {
    private final int CONNECT_TIMEOUT_MS = 5_000;
    private final int READ_TIMEOUT_MS = 10_000;
    private final RestClient REST_CLIENT = buildRestClient();

    private RestClient buildRestClient() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(CONNECT_TIMEOUT_MS))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofMillis(READ_TIMEOUT_MS));
        return RestClient.builder()
                .requestFactory(factory)
                .build();
    }

    public WeChatTokenResponse token(
            String tokenUrl,
            String appId,
            String appSecret,
            String code) {
        requireUrl(tokenUrl, "sso.wechat.oauth.token_url");
        log.info("SSO_WECHAT_TOKEN_REQUEST endpoint={}",
                SsoLogUtils.safeUri(tokenUrl));
        try {
            ResponseEntity<WeChatTokenResponse> response = REST_CLIENT.get()
                    .uri(tokenUrl
                                    + "?appid={appId}&secret={appSecret}"
                                    + "&code={code}&grant_type=authorization_code",
                            appId, appSecret, code)
                    .retrieve()
                    .toEntity(WeChatTokenResponse.class);
            WeChatTokenResponse token = response.getBody();
            if (token == null) {
                throw new IllegalArgumentException("WeChat token response is empty");
            }
            validate(token.getErrCode(), token.getErrMsg(), "get token");
            if (StringUtils.isBlank(token.getAccessToken())
                    || StringUtils.isBlank(token.getOpenId())) {
                throw new IllegalArgumentException(
                        "WeChat token response has no access_token or openid");
            }
            log.info("SSO_WECHAT_TOKEN_RESPONSE status={}, expiresIn={}",
                    response.getStatusCode(), token.getExpiresIn());
            return token;
        } catch (RuntimeException e) {
            log.error("SSO_WECHAT_TOKEN_REQUEST_FAILED endpoint={}",
                    SsoLogUtils.safeUri(tokenUrl), e);
            throw e;
        }
    }

    public WeChatUserInfoResponse userInfo(
            String userInfoUrl,
            String accessToken,
            String openId) {
        requireUrl(userInfoUrl, "sso.wechat.oauth.user_info_url");
        log.info("SSO_WECHAT_USERINFO_REQUEST endpoint={}",
                SsoLogUtils.safeUri(userInfoUrl));
        try {
            ResponseEntity<WeChatUserInfoResponse> response = REST_CLIENT.get()
                    .uri(userInfoUrl
                                    + "?access_token={accessToken}"
                                    + "&openid={openId}&lang=zh_CN",
                            accessToken, openId)
                    .retrieve()
                    .toEntity(WeChatUserInfoResponse.class);
            WeChatUserInfoResponse user = response.getBody();
            if (user == null) {
                throw new IllegalArgumentException("WeChat userinfo response is empty");
            }
            validate(user.getErrCode(), user.getErrMsg(), "get user info");
            if (StringUtils.isBlank(user.getOpenId())) {
                throw new IllegalArgumentException(
                        "WeChat userinfo response has no openid");
            }
            log.info("SSO_WECHAT_USERINFO_RESPONSE status={}",
                    response.getStatusCode());
            return user;
        } catch (RuntimeException e) {
            log.error("SSO_WECHAT_USERINFO_REQUEST_FAILED endpoint={}",
                    SsoLogUtils.safeUri(userInfoUrl), e);
            throw e;
        }
    }

    private static void validate(Integer errCode, String errMsg, String operation) {
        if (errCode != null && errCode != 0) {
            throw new IllegalArgumentException(
                    "WeChat " + operation + " failed: errcode=" + errCode
                            + ", errmsg=" + StringUtils.defaultString(errMsg));
        }
    }

    private static void requireUrl(String url, String property) {
        if (StringUtils.isBlank(url)) {
            throw new IllegalStateException(property + " is required");
        }
    }
}
