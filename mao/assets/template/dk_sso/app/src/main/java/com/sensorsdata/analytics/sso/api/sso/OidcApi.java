package com.sensorsdata.analytics.sso.api.sso;

import com.sensorsdata.analytics.sso.utils.SsoLogUtils;
import com.sensorsdata.analytics.sso.utils.JsonUtil;
import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Duration;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * 标准 OIDC 提供商共享的 HTTP 接口。
 */
@Slf4j
@UtilityClass
public class OidcApi {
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
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("client_id", request.getClientId());
        body.add("client_secret", request.getClientSecret());
        body.add("grant_type", request.getGrantType());
        body.add("redirect_uri", request.getRedirectUri());
        body.add("code", request.getCode());
        body.add("scope", request.getScope());

        log.info("SSO_OIDC_TOKEN_REQUEST endpoint={}",
                SsoLogUtils.safeUri(tokenUrl));
        try {
            ResponseEntity<OAuthTokenResponse> response = REST_CLIENT.post()
                    .uri(tokenUrl)
                    .headers(httpHeaders -> httpHeaders.addAll(headers))
                    .body(body)
                    .retrieve()
                    .toEntity(OAuthTokenResponse.class);
            log.info("SSO_OIDC_TOKEN_RESPONSE status={}", response.getStatusCode());
            return response.getBody();
        } catch (RuntimeException e) {
            log.error("SSO_OIDC_TOKEN_REQUEST_FAILED endpoint={}",
                    SsoLogUtils.safeUri(tokenUrl), e);
            throw e;
        }
    }

    public OidcUserInfoResp userInfo(String userInfoUrl, String accessToken) {
        log.info("SSO_OIDC_USERINFO_REQUEST endpoint={}",
                SsoLogUtils.safeUri(userInfoUrl));
        try {
            ResponseEntity<String> response = REST_CLIENT.get()
                    .uri(userInfoUrl)
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .retrieve()
                    .toEntity(String.class);
            log.info("SSO_OIDC_USERINFO_RESPONSE status={}, body={}",
                    response.getStatusCode(), response.getBody());
            try {
                return JsonUtil.fromBean(response.getBody(), OidcUserInfoResp.class);
            } catch (IOException e) {
                throw new IllegalArgumentException(
                        "OIDC userinfo response is not valid JSON", e);
            }
        } catch (RuntimeException e) {
            log.error("SSO_OIDC_USERINFO_REQUEST_FAILED endpoint={}",
                    SsoLogUtils.safeUri(userInfoUrl), e);
            throw e;
        }
    }
}
