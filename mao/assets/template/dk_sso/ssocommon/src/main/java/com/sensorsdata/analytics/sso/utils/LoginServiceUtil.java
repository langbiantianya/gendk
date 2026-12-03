package com.sensorsdata.analytics.sso.utils;

import com.sensorsdata.analytics.sso.model.LoginResult;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Map;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@Slf4j
@UtilityClass
public final class LoginServiceUtil {
    public static HttpHeaders getApiResponseHeaders(ResponseEntity<LoginResult> httpResponse) {
        HttpHeaders headers = httpResponse.getHeaders();
        HttpHeaders newHeaders = new HttpHeaders();
        for (Map.Entry<String, List<String>> entry : headers.headerSet()) {
            String headerName = entry.getKey();
            if (!"Set-Cookie".equals(headerName)) continue;
            List<String> values = entry.getValue();
            for (String value : values) {
                newHeaders.add(headerName, value);
            }
        }
        return newHeaders;
    }

    public static ResponseEntity<String> getRedirectionResponse(String url) throws URISyntaxException {
        return LoginServiceUtil.getRedirectionResponse(url, null);
    }

    public static ResponseEntity<String> getRedirectionResponse(String url, HttpHeaders headers) throws URISyntaxException {
        log.info("SSO_REDIRECT_RESPONSE target={}", SsoLogUtils.safeUri(url));
        if (headers != null) {
            return ((ResponseEntity.BodyBuilder)((ResponseEntity.BodyBuilder)ResponseEntity.status((HttpStatus)HttpStatus.FOUND).headers(headers)).location(new URI(url))).build();
        }
        return ((ResponseEntity.BodyBuilder)ResponseEntity.status((HttpStatus)HttpStatus.FOUND).location(new URI(url))).build();
    }

    public static ResponseEntity<String> messageResponse(String message, HttpStatus httpStatus) {
        log.info("SSO_MESSAGE_RESPONSE status={}, messagePresent={}",
                httpStatus, message != null && !message.isEmpty());
        return new ResponseEntity((Object)message, httpStatus);
    }
}
