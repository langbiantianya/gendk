package com.sensorsdata.analytics.sso.controller;

import com.sensorsdata.analytics.sso.model.CheckTokenResult;
import com.sensorsdata.analytics.sso.model.CheckPasswordResult;
import com.sensorsdata.analytics.sso.model.LoginServerUserInfo;
import com.sensorsdata.analytics.sso.service.LoginService;
import com.sensorsdata.analytics.sso.service.SendMetricsService;
import com.sensorsdata.analytics.sso.service.SsoVerifier;
import com.sensorsdata.analytics.sso.service.UserInfoService;
import com.sensorsdata.analytics.sso.service.impl.OAuthCompatibilityTokenStore;
import com.sensorsdata.analytics.sso.utils.SsoLogUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

@Slf4j
@RestController
@RequiredArgsConstructor
public class SsoLoginController {

    private final LoginService loginService;
    private final SsoVerifier ssoVerifier;
    private final UserInfoService userInfoService;
    private final OAuthCompatibilityTokenStore tokenStore;
    private final ObjectMapper objectMapper;
    private final SendMetricsService sendMetricsService;

    @RequestMapping("/sso/login")
    public ResponseEntity<String> login(
            HttpServletRequest request, HttpServletResponse response) {
        log.info("SSO_ENDPOINT_LOGIN_START parameterNames={}",
                request.getParameterMap().keySet());
        try {
            ResponseEntity<String> result = loginService.login(request, response);
            log.info("SSO_ENDPOINT_LOGIN_END status={}",
                    result == null ? "none" : result.getStatusCode());
            return result;
        } catch (IllegalArgumentException e) {
            log.warn("SSO_ENDPOINT_LOGIN_BAD_REQUEST", e);
            throw e;
        } catch (RuntimeException e) {
            log.error("SSO_ENDPOINT_LOGIN_FAILED", e);
            sendMetricsService.send("callback", "login_unexpected_error");
            throw e;
        }
    }

    @RequestMapping("/sso/authorize")
    public ResponseEntity<String> authorize(
            HttpServletRequest request, HttpServletResponse response) {
        log.info("SSO_ENDPOINT_AUTHORIZE_START redirectUriPresent={}, responseType={}",
                StringUtils.isNotBlank(request.getParameter("redirect_uri")),
                request.getParameter("response_type"));
        CheckTokenResult result;
        try {
            result = ssoVerifier.startAuthorization(request, response);
            if (result == null || result.getResponse() == null) {
                throw new IllegalStateException("SSO verifier did not return a redirect response");
            }
        } catch (IllegalArgumentException e) {
            log.warn("SSO_ENDPOINT_AUTHORIZE_BAD_REQUEST", e);
            throw e;
        } catch (RuntimeException e) {
            log.error("SSO_ENDPOINT_AUTHORIZE_FAILED", e);
            sendMetricsService.send("authorize", "authorize_fail");
            throw e;
        }
        log.info("SSO_ENDPOINT_AUTHORIZE_END target={}",
                result.getResponse().getHeaders().getLocation() == null
                        ? "-"
                        : SsoLogUtils.safeUri(
                                result.getResponse().getHeaders().getLocation().toString()));
        return result.getResponse();
    }

    /**
     * 同时支持用户名密码登录和平台 OAuth access token 用户信息查询。
     */
    @PostMapping({"/userinfo", "/sso/userinfo"})
    public CheckPasswordResult userInfo(HttpServletRequest request) {
        String token = StringUtils.defaultIfBlank(
                request.getParameter("access_token"), resolveBearerToken(request));
        if (StringUtils.isNotBlank(token)) {
            log.info("SSO_ENDPOINT_USERINFO_START mode=access_token");
            Map<String, Object> attributes = tokenStore.findAccessToken(token);
            if (attributes == null) {
                log.warn("SSO_ENDPOINT_USERINFO_ACCESS_TOKEN_INVALID");
                throw new IllegalArgumentException("access token is invalid or expired");
            }
            CheckPasswordResult result = toSensorUserInfo(attributes);
            log.info("SSO_ENDPOINT_USERINFO_SUCCESS mode=access_token, username={}",
                    SsoLogUtils.maskUsername(result.getUsername()));
            return result;
        }
        log.info("SSO_ENDPOINT_USERINFO_START mode=username_password");
        LoginServerUserInfo loginUserInfo = readLoginUserInfo(request);
        if (loginUserInfo == null) {
            throw new IllegalArgumentException("user credentials are required");
        }
        CheckPasswordResult result = userInfoService.userInfo(
                loginUserInfo, request.getParameter("project"));
        log.info("SSO_ENDPOINT_USERINFO_END mode=username_password");
        return result;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, Object> badRequest(
            HttpServletRequest request,
            IllegalArgumentException exception) {
        log.warn("SSO_ENDPOINT_BAD_REQUEST message={}", exception.getMessage());
        recordBadRequestMetric(request);
        return Map.of(
                "error", "invalid_request",
                "error_description", exception.getMessage());
    }

    private void recordBadRequestMetric(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path.endsWith("/authorize")) {
            sendMetricsService.send("authorize", "authorize_fail");
        } else if (path.endsWith("/login")) {
            sendMetricsService.send("callback", "login_invalid_request");
        } else {
            sendMetricsService.send("userinfo", "sso_userinfo_invalid_request");
        }
    }

    private static String resolveBearerToken(HttpServletRequest request) {
        String authorization = request.getHeader("Authorization");
        if (StringUtils.isBlank(authorization)
                || !authorization.regionMatches(true, 0, "Bearer ", 0, "Bearer ".length())) {
            return null;
        }
        return authorization.substring("Bearer ".length()).trim();
    }

    private static CheckPasswordResult toSensorUserInfo(Map<String, Object> attributes) {
        CheckPasswordResult result = new CheckPasswordResult();
        result.setUsername(firstNonBlank(
                stringAttribute(attributes, "username"),
                stringAttribute(attributes, "preferred_username")));
        result.setUserCname(stringAttribute(attributes, "user_cname"));
        result.setRole(stringAttribute(attributes, "role"));
        return result;
    }

    private static String stringAttribute(Map<String, Object> attributes, String key) {
        Object value = attributes.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (StringUtils.isNotBlank(value)) {
                return value;
            }
        }
        return null;
    }

    private LoginServerUserInfo readLoginUserInfo(HttpServletRequest request) {
        String username = firstNonBlank(
                request.getParameter("username"),
                request.getParameter("account_name"),
                request.getParameter("accountName"));
        String password = request.getParameter("password");
        if (StringUtils.isNotBlank(username) || StringUtils.isNotBlank(password)) {
            LoginServerUserInfo userInfo = new LoginServerUserInfo();
            userInfo.setUsername(username);
            userInfo.setPassword(password);
            return userInfo;
        }
        try {
            String body = new String(
                    request.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8);
            log.info("SSO_USERINFO_FULL_REQUEST_BODY body={}",
                    SsoLogUtils.maskPassword(body));
            if (StringUtils.isBlank(body)) {
                return null;
            }
            try {
                return objectMapper.readValue(body, LoginServerUserInfo.class);
            } catch (Exception jsonException) {
                return parseFormCredentials(body, jsonException);
            }
        } catch (Exception e) {
            log.warn("SSO_USERINFO_CREDENTIAL_PARSE_FAILED contentType={}, contentLength={}",
                    request.getContentType(), request.getContentLengthLong(), e);
            throw new IllegalArgumentException("failed to read login credentials", e);
        }
    }

    private LoginServerUserInfo parseFormCredentials(
            String body, Exception jsonException) {
        Map<String, String> values = new LinkedHashMap<>();
        for (String pair : body.split("&")) {
            String[] parts = pair.split("=", 2);
            if (parts.length == 2) {
                values.put(
                        URLDecoder.decode(parts[0], StandardCharsets.UTF_8),
                        URLDecoder.decode(parts[1], StandardCharsets.UTF_8));
            }
        }
        String username = firstNonBlank(
                values.get("username"),
                values.get("account_name"),
                values.get("accountName"));
        if (StringUtils.isBlank(username) && StringUtils.isBlank(values.get("password"))) {
            throw new IllegalArgumentException(
                    "failed to read login credentials", jsonException);
        }
        LoginServerUserInfo userInfo = new LoginServerUserInfo();
        userInfo.setUsername(username);
        userInfo.setPassword(values.get("password"));
        return userInfo;
    }
}
