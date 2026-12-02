package com.sensorsdata.analytics.sso.service;

import com.sensorsdata.analytics.sso.model.CheckPasswordResult;
import com.sensorsdata.analytics.sso.model.CheckTokenResult;
import com.sensorsdata.analytics.sso.model.LoginServerUserInfo;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

public interface SsoVerifier {
    default CheckTokenResult startAuthorization(
            HttpServletRequest var1, HttpServletResponse var2) {
        return getUserInformation(var1, var2);
    }

    public CheckTokenResult getUserInformation(HttpServletRequest var1, HttpServletResponse var2);

    public CheckPasswordResult checkPassword(LoginServerUserInfo var1, String var2);
}
