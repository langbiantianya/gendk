package com.sensorsdata.analytics.sso.api;

/**
 * 平台账号密码校验接口调用异常。
 */
public class LoginApiException extends Exception {
    private static final long serialVersionUID = 1L;

    public LoginApiException(String message) {
        super(message);
    }

    public LoginApiException(String message, Throwable cause) {
        super(message, cause);
    }
}
