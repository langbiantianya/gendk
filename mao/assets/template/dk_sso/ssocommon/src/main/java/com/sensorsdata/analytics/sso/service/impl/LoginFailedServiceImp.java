package com.sensorsdata.analytics.sso.service.impl;

import com.sensorsdata.analytics.sso.config.LoginFailedConfig;
import com.sensorsdata.analytics.sso.exceptions.NoProjectAccessPermissionException;
import com.sensorsdata.analytics.sso.model.CheckTokenResult;
import com.sensorsdata.analytics.sso.model.LoginResult;
import com.sensorsdata.analytics.sso.service.LoginFailedService;
import com.sensorsdata.analytics.sso.utils.LoginServiceUtil;
import com.sensorsdata.analytics.sso.utils.SsoLogUtils;
import com.sensorsdata.analytics.sso.utils.UrlUtil;
import java.net.URISyntaxException;
import java.text.MessageFormat;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class LoginFailedServiceImp
implements LoginFailedService {
    private final LoginFailedConfig loginFailedConfig;

    @Override
    public ResponseEntity<String> errorFailed() {
        log.info("SSO_LOGIN_FAILED_EXCEPTION_FLOW");
        ResponseEntity<String> redirection = this.redirection(this.loginFailedConfig.getExceptionUrl());
        if (redirection != null) {
            return redirection;
        }
        return LoginServiceUtil.messageResponse(this.loginFailedConfig.getExceptionMsg(), HttpStatus.INTERNAL_SERVER_ERROR);
    }

    @Override
    public ResponseEntity<String> checkFailed(CheckTokenResult result) {
        ResponseEntity<String> redirection;
        log.info("SSO_LOGIN_FAILED_CHECK_FLOW hasResult={}, errorRedirectPresent={}, errorMessagePresent={}",
                result != null,
                result != null && result.getErrorRedirectUri() != null,
                result != null && result.getErrorMessage() != null);
        if (result != null) {
            String url = result.getErrorRedirectUri();
            if (url != null && !url.isEmpty()) {
                return this.redirection(url);
            }
            String message = result.getErrorMessage();
            if (message != null && !message.isEmpty()) {
                return LoginServiceUtil.messageResponse(message, HttpStatus.UNAUTHORIZED);
            }
        }
        if ((redirection = this.redirection(this.loginFailedConfig.getCheckFailedUrl())) != null) {
            return redirection;
        }
        return LoginServiceUtil.messageResponse(this.loginFailedConfig.getCheckFailedMsg(), HttpStatus.UNAUTHORIZED);
    }

    @Override
    public ResponseEntity<String> apiFailed(ResponseEntity<LoginResult> response) {
        log.info("SSO_LOGIN_FAILED_PLATFORM_API_FLOW status={}",
                response == null ? "none" : response.getStatusCode());
        if (response != null && response.getStatusCode().is4xxClientError()) {
            ResponseEntity<String> redirection = this.redirection(this.loginFailedConfig.getApi4xxUrl());
            if (redirection != null) {
                return redirection;
            }
            return LoginServiceUtil.messageResponse(this.loginFailedConfig.getApi4xxMsg(), HttpStatus.UNAUTHORIZED);
        }
        if (response != null && response.getStatusCode().is5xxServerError()) {
            ResponseEntity<String> redirection = this.redirection(this.loginFailedConfig.getApi5xxUrl());
            if (redirection != null) {
                return redirection;
            }
            return LoginServiceUtil.messageResponse(this.loginFailedConfig.getApi5xxMsg(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
        ResponseEntity<String> redirection = this.redirection(this.loginFailedConfig.getApiFailedUrl());
        if (redirection != null) {
            return redirection;
        }
        return LoginServiceUtil.messageResponse(this.loginFailedConfig.getApiFailedMsg(), HttpStatus.INTERNAL_SERVER_ERROR);
    }

    @Override
    public ResponseEntity<String> noProjectAccess(NoProjectAccessPermissionException exception) {
        String project = exception.getProject() == null ? "" : exception.getProject();
        log.warn("SSO_LOGIN_FAILED_PROJECT_ACCESS_FLOW project={}", project);
        ResponseEntity<String> redirection = this.redirection(this.loginFailedConfig.getNoProjectAccessUrl());
        if (redirection != null) {
            return redirection;
        }
        return LoginServiceUtil.messageResponse(MessageFormat.format(this.loginFailedConfig.getNoProjectAccessMsg(), project), HttpStatus.UNAUTHORIZED);
    }

    private ResponseEntity<String> redirection(String url) {
        if (url == null || url.isEmpty()) {
            url = this.loginFailedConfig.getErrorUrl();
        }
        if (url == null || url.isEmpty()) {
            return null;
        }
        try {
            return LoginServiceUtil.getRedirectionResponse(new UrlUtil(url).toString());
        }
        catch (URISyntaxException e) {
            log.error("SSO_REDIRECT_URI_INVALID target={}",
                    SsoLogUtils.safeUri(url));
            return new ResponseEntity((Object)this.loginFailedConfig.getRedirectionError(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}
