package com.sensorsdata.analytics.sso.utils;

import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

@Slf4j
@UtilityClass
public final class HttpUtils {
    private static final RestClient REST_CLIENT = RestClient.create();

    public static <T> ResponseEntity<T> post(String url, Object body, Class<T> responseClass, int retry, long interval) throws InterruptedException {
        log.info("SSO_PLATFORM_HTTP_POST_START target={}, requestType={}, retry={}",
                SsoLogUtils.safeUri(url),
                body == null ? "none" : body.getClass().getSimpleName(),
                retry);
        try {
            ResponseEntity<T> response = REST_CLIENT.post()
                    .uri(url)
                    .body(body)
                    .retrieve()
                    .toEntity(responseClass);
            log.info("SSO_PLATFORM_HTTP_POST_SUCCESS target={}, status={}",
                    SsoLogUtils.safeUri(url), response.getStatusCode());
            return response;
        }
        catch (HttpClientErrorException e) {
            if (retry > 0) {
                log.warn("SSO_PLATFORM_HTTP_POST_RETRY target={}, status={}, retry={}, responseBody={}",
                        SsoLogUtils.safeUri(url), e.getStatusCode(), retry, e.getResponseBodyAsString());
                Thread.sleep(interval);
                return HttpUtils.post(url, body, responseClass, retry - 1, interval);
            }
            log.error("SSO_PLATFORM_HTTP_POST_FAILED target={}, status={}, responseBody={}",
                    SsoLogUtils.safeUri(url), e.getStatusCode(), e.getResponseBodyAsString());
            throw e;
        }
        catch (Exception e) {
            log.error("SSO_PLATFORM_HTTP_POST_ERROR target={}, errorType={}",
                    SsoLogUtils.safeUri(url), e.getClass().getSimpleName());
            throw e;
        }
    }

    public static <T> ResponseEntity<T> get(String url, Class<T> responseClass, int retry, long interval) throws InterruptedException {
        log.info("SSO_PLATFORM_HTTP_GET_START target={}, retry={}",
                SsoLogUtils.safeUri(url), retry);
        try {
            ResponseEntity<T> response = REST_CLIENT.get()
                    .uri(url)
                    .retrieve()
                    .toEntity(responseClass);
            log.info("SSO_PLATFORM_HTTP_GET_SUCCESS target={}, status={}",
                    SsoLogUtils.safeUri(url), response.getStatusCode());
            return response;
        }
        catch (HttpClientErrorException e) {
            if (retry > 0) {
                log.warn("SSO_PLATFORM_HTTP_GET_RETRY target={}, status={}, retry={}, responseBody={}",
                        SsoLogUtils.safeUri(url), e.getStatusCode(), retry, e.getResponseBodyAsString());
                Thread.sleep(interval);
                return HttpUtils.get(url, responseClass, retry - 1, interval);
            }
            log.error("SSO_PLATFORM_HTTP_GET_FAILED target={}, status={}, responseBody={}",
                    SsoLogUtils.safeUri(url), e.getStatusCode(), e.getResponseBodyAsString());
            throw e;
        }
        catch (Exception e) {
            log.error("SSO_PLATFORM_HTTP_GET_ERROR target={}, errorType={}",
                    SsoLogUtils.safeUri(url), e.getClass().getSimpleName());
            throw e;
        }
    }

    public static <T> T getForBody(String url, Class<T> responseClass, int retry, long interval) throws InterruptedException {
        ResponseEntity<T> tResponseEntity = HttpUtils.get(url, responseClass, retry, interval);
        return (T)tResponseEntity.getBody();
    }
}
