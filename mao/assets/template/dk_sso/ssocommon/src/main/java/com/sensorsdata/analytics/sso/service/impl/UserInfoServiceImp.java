package com.sensorsdata.analytics.sso.service.impl;

import com.sensorsdata.analytics.sso.config.LoginConfig;
import com.sensorsdata.analytics.sso.config.UserInfoFailedConfig;
import com.sensorsdata.analytics.sso.model.CheckPasswordResult;
import com.sensorsdata.analytics.sso.model.LoginServerUserInfo;
import com.sensorsdata.analytics.sso.service.SendMetricsService;
import com.sensorsdata.analytics.sso.service.SsoVerifier;
import com.sensorsdata.analytics.sso.service.UserInfoService;
import com.sensorsdata.analytics.sso.service.impl.ApiServiceImp;
import com.sensorsdata.analytics.sso.utils.SsoLogUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class UserInfoServiceImp
implements UserInfoService {
    private final SsoVerifier ssoVerifier;
    private final LoginConfig loginConfig;
    private final UserInfoFailedConfig userInfoFailedConfig;
    private final ApiServiceImp apiServiceImp;
    private final SendMetricsService sendMetricsService;

    @Override
    public CheckPasswordResult userInfo(LoginServerUserInfo userInfo, String project) {
        String userKey = userInfo.getUsername();
        String password = userInfo.getPassword();
        log.info("SSO_PASSWORD_USERINFO_START username={}, project={}, passwordPresent={}",
                SsoLogUtils.maskUsername(userKey),
                project,
                password != null && !password.isEmpty());
        CheckPasswordResult user = null;
        if (this.loginConfig.isCheckToken() && this.apiServiceImp.checkPasswordPrefix(password)) {
            log.info("SSO_PASSWORD_USERINFO_MODE=compatibility_code");
            try {
                user = this.apiServiceImp.checkPassword(userKey, password);
            }
            catch (Exception e) {
                log.error("SSO_PASSWORD_COMPATIBILITY_CODE_FAILED username={}",
                        SsoLogUtils.maskUsername(userKey), e);
                this.sendMetricsService.send("userinfo", "compatibility_code_error");
                CheckPasswordResult checkPasswordResult = new CheckPasswordResult();
                checkPasswordResult.setErrorMessage(this.userInfoFailedConfig.getGetPassWordCodeError());
                return checkPasswordResult;
            }
        } else if (this.loginConfig.isCheckPassword()) {
            log.info("SSO_PASSWORD_USERINFO_MODE=platform_password");
            try {
                user = this.ssoVerifier.checkPassword(userInfo, project);
            }
            catch (Exception e) {
                log.error("SSO_PASSWORD_PLATFORM_CHECK_FAILED username={}",
                        SsoLogUtils.maskUsername(userKey), e);
                this.sendMetricsService.send("userinfo", "platform_password_error");
                CheckPasswordResult checkPasswordResult = new CheckPasswordResult();
                checkPasswordResult.setErrorMessage(this.userInfoFailedConfig.getExceptionMsg());
                return checkPasswordResult;
            }
        } else {
            log.error("SSO_PASSWORD_USERINFO_NO_ENABLED_MODE username={}",
                    SsoLogUtils.maskUsername(userKey));
            this.sendMetricsService.send("userinfo", "password_login_disabled");
            CheckPasswordResult checkPasswordResult = new CheckPasswordResult();
            checkPasswordResult.setErrorMessage(this.userInfoFailedConfig.getUnexpectedBranch());
            return checkPasswordResult;
        }
        CheckPasswordResult newUser = this.fillUserInfo(user);
        log.info("SSO_PASSWORD_USERINFO_END success={}, username={}",
                newUser != null && newUser.getErrorMessage() == null,
                SsoLogUtils.maskUsername(
                        newUser == null ? null : newUser.getUsername()));
        return newUser;
    }

    public CheckPasswordResult fillUserInfo(CheckPasswordResult userInfo) {
        if (userInfo != null && userInfo.getErrorMessage() != null && !userInfo.getErrorMessage().isEmpty()) {
            return userInfo;
        }
        if (userInfo == null || userInfo.getUsername() == null || userInfo.getUsername().isEmpty()) {
            CheckPasswordResult checkPasswordResult = new CheckPasswordResult();
            checkPasswordResult.setErrorMessage(this.userInfoFailedConfig.getVerificationFailed());
            return checkPasswordResult;
        }
        if (userInfo.getUserCname() == null || userInfo.getUserCname().isEmpty()) {
            log.debug("userInfo.cname is null");
            userInfo.setUserCname(null);
        }
        if (userInfo.getRole() == null || userInfo.getRole().isEmpty()) {
            log.debug("userInfo.role is null");
            if (this.loginConfig.getDefaultRole() == null || this.loginConfig.getDefaultRole().isEmpty()) {
                log.debug("not set default role!");
                userInfo.setRole(null);
            } else {
                userInfo.setRole(this.loginConfig.getDefaultRole());
            }
        }
        userInfo.setErrorMessage(null);
        return userInfo;
    }
}
