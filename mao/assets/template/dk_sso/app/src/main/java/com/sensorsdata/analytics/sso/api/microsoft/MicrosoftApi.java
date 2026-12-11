package com.sensorsdata.analytics.sso.api.microsoft;

import com.sensorsdata.analytics.sso.utils.JsonUtil;
import com.sensorsdata.analytics.sso.utils.SsoLogUtils;
import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Duration;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Microsoft Graph API。
 */
@Slf4j
@UtilityClass
public class MicrosoftApi {
    private static final String USER_INFO_URL =
            "https://graph.microsoft.com/v1.0/me?$select="
                    + "id,displayName,givenName,surname,mail,userPrincipalName,"
                    + "otherMails,identities";
    private static final int CONNECT_TIMEOUT_MS = 5_000;
    private static final int READ_TIMEOUT_MS = 10_000;
    private static final RestClient REST_CLIENT = buildRestClient();

    public MicrosoftUserInfoResp userInfo(String accessToken) {
        log.info("SSO_MICROSOFT_GRAPH_USERINFO_REQUEST endpoint={}",
                SsoLogUtils.safeUri(USER_INFO_URL));
        try {
            ResponseEntity<String> response = REST_CLIENT.get()
                    .uri(USER_INFO_URL)
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .retrieve()
                    .toEntity(String.class);
            log.info("SSO_MICROSOFT_GRAPH_USERINFO_RESPONSE status={}, body={}",
                    response.getStatusCode(), response.getBody());
            try {
                return JsonUtil.fromBean(
                        response.getBody(), MicrosoftUserInfoResp.class);
            } catch (IOException e) {
                throw new IllegalArgumentException(
                        "Microsoft Graph userinfo response is not valid JSON", e);
            }
        } catch (RuntimeException e) {
            log.error("SSO_MICROSOFT_GRAPH_USERINFO_FAILED endpoint={}",
                    SsoLogUtils.safeUri(USER_INFO_URL), e);
            throw e;
        }
    }

    private RestClient buildRestClient() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(CONNECT_TIMEOUT_MS))
                .build();
        JdkClientHttpRequestFactory factory =
                new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofMillis(READ_TIMEOUT_MS));
        return RestClient.builder()
                .requestFactory(factory)
                .build();
    }
}
