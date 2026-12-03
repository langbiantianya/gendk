package com.sensorsdata.analytics.sso.api.feishu;

import com.sensorsdata.analytics.sso.api.sso.OAuthTokenRequest;
import com.sensorsdata.analytics.sso.api.sso.OAuthTokenResponse;
import com.sensorsdata.analytics.sso.utils.SsoLogUtils;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * 飞书 OAuth2 接口客户端。
 */
@Slf4j
@UtilityClass
public class FeishuApi {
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

    public OAuthTokenResponse token(String tokenUrl, OAuthTokenRequest request) {
        if (StringUtils.isBlank(tokenUrl)) {
            throw new IllegalStateException("sso.feishu.oauth.token_url is required");
        }

        Map<String, String> body = new LinkedHashMap<>();
        body.put("grant_type", request.getGrantType());
        body.put("client_id", request.getClientId());
        body.put("client_secret", request.getClientSecret());
        body.put("code", request.getCode());
        body.put("redirect_uri", request.getRedirectUri());

        log.info("SSO_FEISHU_TOKEN_REQUEST endpoint={}",
                SsoLogUtils.safeUri(tokenUrl));
        try {
            ResponseEntity<FeishuTokenResponse> response = REST_CLIENT.post()
                    .uri(tokenUrl)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toEntity(FeishuTokenResponse.class);
            FeishuTokenResponse token = response.getBody();
            if (token == null) {
                throw new IllegalArgumentException("Feishu token response is empty");
            }
            if (!token.isSuccessful()) {
                throw new IllegalArgumentException(
                        "Feishu token exchange failed: code=" + token.getCode()
                                + ", error=" + StringUtils.defaultString(token.getError())
                                + ", msg=" + StringUtils.defaultString(token.getMsg()));
            }
            OAuthTokenResponse result = token.toOAuthTokenResponse();
            if (StringUtils.isBlank(result.getAccessToken())) {
                throw new IllegalArgumentException(
                        "Feishu token response has no access_token");
            }
            log.info("SSO_FEISHU_TOKEN_RESPONSE status={}, expiresIn={}",
                    response.getStatusCode(), result.getExpiresIn());
            return result;
        } catch (RuntimeException e) {
            log.error("SSO_FEISHU_TOKEN_REQUEST_FAILED endpoint={}",
                    SsoLogUtils.safeUri(tokenUrl), e);
            throw e;
        }
    }

    public FeishuUserInfoResponse userInfo(String userInfoUrl, String accessToken) {
        if (StringUtils.isBlank(userInfoUrl)) {
            throw new IllegalStateException("sso.feishu.oauth.user_info_url is required");
        }
        log.info("SSO_FEISHU_USERINFO_REQUEST endpoint={}",
                SsoLogUtils.safeUri(userInfoUrl));
        try {
            ResponseEntity<FeishuUserInfoResponse> response = REST_CLIENT.get()
                    .uri(userInfoUrl)
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .retrieve()
                    .toEntity(FeishuUserInfoResponse.class);
            FeishuUserInfoResponse user = response.getBody();
            if (user == null) {
                throw new IllegalArgumentException("Feishu userinfo response is empty");
            }
            if (user.getCode() != null && user.getCode() != 0) {
                throw new IllegalArgumentException(
                        "Feishu userinfo request failed: code=" + user.getCode()
                                + ", msg=" + StringUtils.defaultString(user.getMsg()));
            }
            if (user.getData() == null) {
                throw new IllegalArgumentException("Feishu userinfo response has no data");
            }
            log.info("SSO_FEISHU_USERINFO_RESPONSE status={}",
                    response.getStatusCode());
            return user;
        } catch (RuntimeException e) {
            log.error("SSO_FEISHU_USERINFO_REQUEST_FAILED endpoint={}",
                    SsoLogUtils.safeUri(userInfoUrl), e);
            throw e;
        }
    }
}
