package com.sensorsdata.analytics.sso.api;

import com.sensorsdata.analytics.sso.model.LoginServerUserInfo;
import com.sensorsdata.analytics.sso.utils.Constants;
import com.sensorsdata.analytics.sso.utils.SsoLogUtils;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * 调用神策平台账号密码校验接口。
 */
@Component
@Slf4j
public class LoginApi {
    static final String LOGIN_API_URI = "/api/v2/sbp/auth/login/simple";

    private final RestClient restClient;

    public LoginApi() {
        this(RestClient.create());
    }

    LoginApi(RestClient restClient) {
        this.restClient = restClient;
    }

    public LoginApiResponse postApi(
            LoginServerUserInfo userInfo,
            String project,
            boolean isGlobal,
            String url) throws LoginApiException {
        String apiUri = getLoginApiUri(project, isGlobal, url);
        String target = SsoLogUtils.safeUri(apiUri);
        LoginApiRequest request = LoginApiRequest.builder()
                .accountName(userInfo.getUsername())
                .password(userInfo.getPassword())
                .build();
        log.info("SSO_PASSWORD_PLATFORM_API_START target={}, username={}, isGlobal={}, project={}",
                target,
                SsoLogUtils.maskUsername(userInfo.getUsername()),
                isGlobal,
                project);
        try {
            LoginApiResponse response = restClient.post()
                    .uri(apiUri)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(LoginApiResponse.class);
            log.info("SSO_PASSWORD_PLATFORM_API_SUCCESS target={}", target);
            return response;
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().is4xxClientError()) {
                log.info("SSO_PASSWORD_PLATFORM_API_REJECTED target={}, status={}",
                        target, e.getStatusCode());
                return null;
            }
            log.error("SSO_PASSWORD_PLATFORM_API_FAILED target={}, status={}",
                    target, e.getStatusCode());
            throw new LoginApiException(
                    "platform password login API failed with status "
                            + e.getStatusCode(),
                    e);
        } catch (RuntimeException e) {
            log.error("SSO_PASSWORD_PLATFORM_API_FAILED target={}, errorType={}",
                    target, e.getClass().getSimpleName());
            throw new LoginApiException("platform password login API failed", e);
        }
    }

    static String getLoginApiUri(String project, boolean isGlobal, String url) {
        String baseUrl = StringUtils.isBlank(url)
                ? "http://" + Constants.IP + ":8107"
                : StringUtils.stripEnd(url.trim(), "/");
        StringBuilder target = new StringBuilder(baseUrl)
                .append(LOGIN_API_URI)
                .append("?is_global=")
                .append(isGlobal);
        if (!isGlobal) {
            target.append("&project=")
                    .append(URLEncoder.encode(
                            StringUtils.defaultString(project),
                            StandardCharsets.UTF_8));
        }
        return target.toString();
    }
}
