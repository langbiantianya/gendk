package com.sensorsdata.analytics.sso.service.impl;

import com.sensorsdata.analytics.sso.config.LoginConfig;
import com.sensorsdata.analytics.sso.exceptions.NoProjectAccessPermissionException;
import com.sensorsdata.analytics.sso.model.CheckTokenResult;
import com.sensorsdata.analytics.sso.model.LoginResult;
import com.sensorsdata.analytics.sso.service.ApiService;
import com.sensorsdata.analytics.sso.service.LoginFailedService;
import com.sensorsdata.analytics.sso.service.LoginService;
import com.sensorsdata.analytics.sso.service.SendMetricsService;
import com.sensorsdata.analytics.sso.service.SsoVerifier;
import com.sensorsdata.analytics.sso.utils.JsonUtil;
import com.sensorsdata.analytics.sso.utils.LoginServiceUtil;
import com.sensorsdata.analytics.sso.utils.SsoLogUtils;
import com.sensorsdata.analytics.sso.utils.UrlUtil;
import java.net.URISyntaxException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class LoginServiceImp
implements LoginService {
    private final SsoVerifier ssoVerifier;
    private final LoginFailedService loginFailedService;
    private final ApiService apiService;
    private final LoginConfig loginConfig;
    private final SendMetricsService sendMetricsService;
    private final OAuthCompatibilityTokenStore oauthCompatibilityTokenStore;

    @Override
    public ResponseEntity<String> login(HttpServletRequest request, HttpServletResponse response) {
        log.info("SSO_LOGIN_START method={}, path={}, checkToken={}, checkPassword={}",
                request.getMethod(),
                request.getRequestURI(),
                this.loginConfig.isCheckToken(),
                this.loginConfig.isCheckPassword());
        CheckTokenResult result;
        if (!this.loginConfig.isCheckToken()) {
            log.warn("SSO_LOGIN_DISABLED checkToken=false");
            return null;
        }
        try {
            log.info("SSO_VERIFIER_START");
            result = this.ssoVerifier.getUserInformation(request, response);
            log.info("SSO_VERIFIER_END hasResult={}, username={}",
                    result != null,
                    result == null
                            ? "<missing>"
                            : SsoLogUtils.maskUsername(result.getUsername()));
        }
        catch (Exception e) {
            log.error("SSO_VERIFIER_FAILED", (Throwable)e);
            this.sendMetricsService.send("callback", "verifier_error");
            return this.loginFailedService.errorFailed();
        }
        if (result.getResponse() != null) {
            log.info("SSO_LOGIN_CUSTOM_RESPONSE status={}",
                    result.getResponse().getStatusCode());
            return result.getResponse();
        }
        if (!this.check(result)) {
            log.warn("SSO_LOGIN_USERNAME_MISSING");
            this.sendMetricsService.send("callback", "username_missing");
            return this.loginFailedService.checkFailed(result);
        }
        CheckTokenResult userInfo = this.fillUserInfo(result);
        log.info("SSO_LOGIN_PROFILE_READY username={}, project={}, redirectUriPresent={}",
                SsoLogUtils.maskUsername(userInfo.getUsername()),
                userInfo.getProjectName(),
                userInfo.getRedirectUri() != null && !userInfo.getRedirectUri().isEmpty());
        log.info("SSO_ACCOUNT_LOGIN_API_START username={}, project={}",
                SsoLogUtils.maskUsername(userInfo.getUsername()),
                userInfo.getProjectName());
        ResponseEntity<LoginResult> httpResponse = this.apiService.loginApi(userInfo);
        if (null == httpResponse || httpResponse.getStatusCode() != HttpStatus.OK) {
            log.error("SSO_ACCOUNT_LOGIN_API_FAILED status={}",
                    httpResponse == null ? "none" : httpResponse.getStatusCode());
            this.sendMetricsService.send("callback", "platform_login_api_error");
            return this.loginFailedService.apiFailed(httpResponse);
        }
        log.info("SSO_ACCOUNT_LOGIN_API_SUCCESS status={}", httpResponse.getStatusCode());
        String project = null;
        try {
            log.info("SSO_PROJECT_RESOLVE_START requestedProject={}",
                    userInfo.getProjectName());
            project = this.apiService.getProject((LoginResult)httpResponse.getBody(), userInfo.getProjectName());
            log.info("SSO_PROJECT_RESOLVE_SUCCESS project={}", project);
        }
        catch (NoProjectAccessPermissionException e) {
            log.warn("SSO_PROJECT_RESOLVE_FAILED requestedProject={}",
                    userInfo.getProjectName());
            this.sendMetricsService.send("callback", "project_access_denied");
            return this.loginFailedService.noProjectAccess(e);
        }
        HttpHeaders apiResponseHeaders = LoginServiceUtil.getApiResponseHeaders(httpResponse);
        String redirectUri = userInfo.getRedirectUri();
        ResponseEntity<String> successResponse;
        if (redirectUri != null && !redirectUri.isEmpty()) {
            try {
                log.info("SSO_FINAL_REDIRECT_BUILD target={}",
                        SsoLogUtils.safeUri(redirectUri));
                successResponse = LoginServiceUtil.getRedirectionResponse(new UrlUtil(redirectUri, project).toString(), apiResponseHeaders);
            } catch (URISyntaxException e) {
                log.error("SSO_FINAL_REDIRECT_FAILED target={}",
                        SsoLogUtils.safeUri(redirectUri), e);
                this.sendMetricsService.send("callback", "redirect_uri_invalid");
                return this.loginFailedService.errorFailed();
            }
        } else {
            successResponse = ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).headers(apiResponseHeaders).body(JsonUtil.toJsonSting(httpResponse.getBody()));
        }
        if (result.getAfterLoginSuccess() != null) {
            try {
                log.info("SSO_AFTER_LOGIN_HOOK_START");
                successResponse = result.getAfterLoginSuccess().modifyResults(successResponse);
                log.info("SSO_AFTER_LOGIN_HOOK_SUCCESS");
            }
            catch (Exception e) {
                log.error("SSO_AFTER_LOGIN_HOOK_FAILED", (Throwable)e);
                this.sendMetricsService.send("callback", "after_login_hook_error");
                return this.loginFailedService.errorFailed();
            }
        }
        if (this.loginConfig.isOauthCompatibilityEnabled()
                && successResponse.getHeaders().getLocation() != null) {
            String code = this.oauthCompatibilityTokenStore.issueCode(
                    userInfo,
                    Math.max(1, this.loginConfig.getOauthCompatibilityCodeTtlSeconds()));
            successResponse = this.oauthCompatibilityTokenStore.appendCode(successResponse, code);
            log.info("SSO_COMPATIBILITY_CODE_ISSUED");
        }
        log.info("SSO_LOGIN_SUCCESS status={}, redirectUriPresent={}",
                successResponse.getStatusCode(),
                successResponse.getHeaders().getLocation() != null);
        return successResponse;
    }

    private boolean check(CheckTokenResult result) {
        return result != null && result.getUsername() != null && !result.getUsername().isEmpty();
    }

    private CheckTokenResult fillUserInfo(CheckTokenResult userInfo) {
        String projectName = userInfo.getProjectName();
        if (projectName == null || projectName.isEmpty()) {
            projectName = this.loginConfig.getDefaultProjectName();
        }
        userInfo.setProjectName(projectName);
        if (userInfo.getExpiredInterval() == 0L && this.loginConfig.getExpiredInterval() != null && this.loginConfig.getExpiredInterval() != 0L) {
            userInfo.setExpiredInterval(this.loginConfig.getExpiredInterval());
        }
        if (userInfo.getRedirectUri() == null || userInfo.getRedirectUri().isEmpty()) {
            userInfo.setRedirectUri(this.loginConfig.getSuccessUrl());
        }
        return userInfo;
    }
}
