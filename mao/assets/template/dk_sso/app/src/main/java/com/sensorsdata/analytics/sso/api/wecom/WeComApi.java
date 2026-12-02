package com.sensorsdata.analytics.sso.api.wecom;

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
 * 企业微信 OAuth2 网页授权接口客户端。
 */
@Slf4j
@UtilityClass
public class WeComApi {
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

    public WeComTokenResponse accessToken(
            String apiBaseUrl, String corpId, String corpSecret) {
        String tokenUrl = endpoint(apiBaseUrl, "gettoken");
        log.info("SSO_WECOM_TOKEN_REQUEST endpoint={}",
                SsoLogUtils.safeUri(tokenUrl));
        try {
            ResponseEntity<WeComTokenResponse> response = REST_CLIENT.get()
                    .uri(tokenUrl + "?corpid={corpId}&corpsecret={corpSecret}",
                            corpId, corpSecret)
                    .retrieve()
                    .toEntity(WeComTokenResponse.class);
            WeComTokenResponse token = response.getBody();
            if (token == null) {
                throw new IllegalArgumentException("WeCom get token response is empty");
            }
            validate(token.getErrCode(), token.getErrMsg(), "get token");
            if (StringUtils.isBlank(token.getAccessToken())) {
                throw new IllegalArgumentException(
                        "WeCom get token response has no access_token");
            }
            log.info("SSO_WECOM_TOKEN_RESPONSE status={}, expiresIn={}",
                    response.getStatusCode(), token.getExpiresIn());
            return token;
        } catch (RuntimeException e) {
            log.error("SSO_WECOM_TOKEN_REQUEST_FAILED endpoint={}",
                    SsoLogUtils.safeUri(tokenUrl), e);
            throw e;
        }
    }

    public WeComUserIdentityResponse userIdentity(
            String apiBaseUrl, String accessToken, String code) {
        String userInfoUrl = endpoint(apiBaseUrl, "auth/getuserinfo");
        log.info("SSO_WECOM_USER_IDENTITY_REQUEST endpoint={}",
                SsoLogUtils.safeUri(userInfoUrl));
        try {
            ResponseEntity<WeComUserIdentityResponse> response = REST_CLIENT.get()
                    .uri(userInfoUrl + "?access_token={accessToken}&code={code}",
                            accessToken, code)
                    .retrieve()
                    .toEntity(WeComUserIdentityResponse.class);
            WeComUserIdentityResponse identity = response.getBody();
            if (identity == null) {
                throw new IllegalArgumentException(
                        "WeCom user identity response is empty");
            }
            validate(identity.getErrCode(), identity.getErrMsg(), "get user identity");
            if (StringUtils.isBlank(identity.getUserId())) {
                throw new IllegalArgumentException(
                        "WeCom did not return a member userid; external contacts are not supported");
            }
            log.info("SSO_WECOM_USER_IDENTITY_RESPONSE status={}",
                    response.getStatusCode());
            return identity;
        } catch (RuntimeException e) {
            log.error("SSO_WECOM_USER_IDENTITY_REQUEST_FAILED endpoint={}",
                    SsoLogUtils.safeUri(userInfoUrl), e);
            throw e;
        }
    }

    public WeComUserInfoResponse userInfo(
            String apiBaseUrl, String accessToken, String userId) {
        String userInfoUrl = endpoint(apiBaseUrl, "user/get");
        log.info("SSO_WECOM_USER_DETAIL_REQUEST endpoint={}",
                SsoLogUtils.safeUri(userInfoUrl));
        try {
            ResponseEntity<WeComUserInfoResponse> response = REST_CLIENT.get()
                    .uri(userInfoUrl + "?access_token={accessToken}&userid={userId}",
                            accessToken, userId)
                    .retrieve()
                    .toEntity(WeComUserInfoResponse.class);
            WeComUserInfoResponse user = response.getBody();
            if (user == null) {
                throw new IllegalArgumentException(
                        "WeCom user detail response is empty");
            }
            validate(user.getErrCode(), user.getErrMsg(), "get user detail");
            log.info("SSO_WECOM_USER_DETAIL_RESPONSE status={}",
                    response.getStatusCode());
            return user;
        } catch (RuntimeException e) {
            log.error("SSO_WECOM_USER_DETAIL_REQUEST_FAILED endpoint={}",
                    SsoLogUtils.safeUri(userInfoUrl), e);
            throw e;
        }
    }

    private static String endpoint(String apiBaseUrl, String path) {
        if (StringUtils.isBlank(apiBaseUrl)) {
            throw new IllegalStateException("sso.wecom.oauth.api_base_url is required");
        }
        String baseUrl = apiBaseUrl.endsWith("/")
                ? apiBaseUrl.substring(0, apiBaseUrl.length() - 1)
                : apiBaseUrl;
        return baseUrl + "/" + path;
    }

    private static void validate(Integer errCode, String errMsg, String operation) {
        if (errCode != null && errCode != 0) {
            throw new IllegalArgumentException(
                    "WeCom " + operation + " failed: errcode=" + errCode
                            + ", errmsg=" + StringUtils.defaultString(errMsg));
        }
    }
}
