package com.sensorsdata.analytics.sso.api.qq;

import com.sensorsdata.analytics.sso.api.sso.OAuthTokenRequest;
import com.sensorsdata.analytics.sso.api.sso.OAuthTokenResponse;
import com.sensorsdata.analytics.sso.utils.SsoLogUtils;
import java.net.http.HttpClient;
import java.time.Duration;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * QQ Connect OAuth2 接口客户端。
 */
@Slf4j
@UtilityClass
public class QqApi {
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
        requireUrl(tokenUrl, "sso.qq.oauth.token_url");
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("grant_type", request.getGrantType());
        body.add("client_id", request.getClientId());
        body.add("client_secret", request.getClientSecret());
        body.add("code", request.getCode());
        body.add("redirect_uri", request.getRedirectUri());

        log.info("SSO_QQ_TOKEN_REQUEST endpoint={}", SsoLogUtils.safeUri(tokenUrl));
        try {
            ResponseEntity<OAuthTokenResponse> response = REST_CLIENT.post()
                    .uri(tokenUrl + "?fmt=json")
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(body)
                    .retrieve()
                    .toEntity(OAuthTokenResponse.class);
            OAuthTokenResponse token = response.getBody();
            if (token == null) {
                throw new IllegalArgumentException("QQ token response is empty");
            }
            if (StringUtils.isNotBlank(token.getError())) {
                throw new IllegalArgumentException(
                        "QQ token exchange failed: error="
                                + token.getError()
                                + ", description="
                                + StringUtils.defaultString(token.getErrorDescription()));
            }
            if (StringUtils.isBlank(token.getAccessToken())) {
                throw new IllegalArgumentException(
                        "QQ token response has no access_token");
            }
            log.info("SSO_QQ_TOKEN_RESPONSE status={}, expiresIn={}",
                    response.getStatusCode(), token.getExpiresIn());
            return token;
        } catch (RuntimeException e) {
            log.error("SSO_QQ_TOKEN_REQUEST_FAILED endpoint={}",
                    SsoLogUtils.safeUri(tokenUrl), e);
            throw e;
        }
    }

    public QqOpenIdResponse openId(String openIdUrl, String accessToken) {
        requireUrl(openIdUrl, "sso.qq.oauth.open_id_url");
        log.info("SSO_QQ_OPENID_REQUEST endpoint={}",
                SsoLogUtils.safeUri(openIdUrl));
        try {
            ResponseEntity<QqOpenIdResponse> response = REST_CLIENT.get()
                    .uri(openIdUrl + "?access_token={accessToken}&fmt=json", accessToken)
                    .retrieve()
                    .toEntity(QqOpenIdResponse.class);
            QqOpenIdResponse identity = response.getBody();
            if (identity == null) {
                throw new IllegalArgumentException("QQ openid response is empty");
            }
            if (StringUtils.isNotBlank(identity.getError())
                    || StringUtils.isBlank(identity.getOpenId())) {
                throw new IllegalArgumentException(
                        "QQ openid response is invalid: "
                                + StringUtils.defaultIfBlank(
                                        identity.getError(), "openid is missing"));
            }
            log.info("SSO_QQ_OPENID_RESPONSE status={}", response.getStatusCode());
            return identity;
        } catch (RuntimeException e) {
            log.error("SSO_QQ_OPENID_REQUEST_FAILED endpoint={}",
                    SsoLogUtils.safeUri(openIdUrl), e);
            throw e;
        }
    }

    public QqUserInfoResponse userInfo(
            String userInfoUrl,
            String appId,
            String accessToken,
            String openId) {
        requireUrl(userInfoUrl, "sso.qq.oauth.user_info_url");
        log.info("SSO_QQ_USERINFO_REQUEST endpoint={}",
                SsoLogUtils.safeUri(userInfoUrl));
        try {
            ResponseEntity<QqUserInfoResponse> response = REST_CLIENT.get()
                    .uri(userInfoUrl
                                    + "?access_token={accessToken}"
                                    + "&oauth_consumer_key={appId}"
                                    + "&openid={openId}&fmt=json",
                            accessToken, appId, openId)
                    .retrieve()
                    .toEntity(QqUserInfoResponse.class);
            QqUserInfoResponse user = response.getBody();
            if (user == null) {
                throw new IllegalArgumentException("QQ userinfo response is empty");
            }
            if (user.getRet() != null && user.getRet() != 0) {
                throw new IllegalArgumentException(
                        "QQ userinfo request failed: ret="
                                + user.getRet()
                                + ", msg="
                                + StringUtils.defaultString(user.getMsg()));
            }
            log.info("SSO_QQ_USERINFO_RESPONSE status={}", response.getStatusCode());
            return user;
        } catch (RuntimeException e) {
            log.error("SSO_QQ_USERINFO_REQUEST_FAILED endpoint={}",
                    SsoLogUtils.safeUri(userInfoUrl), e);
            throw e;
        }
    }

    private static void requireUrl(String url, String property) {
        if (StringUtils.isBlank(url)) {
            throw new IllegalStateException(property + " is required");
        }
    }
}
