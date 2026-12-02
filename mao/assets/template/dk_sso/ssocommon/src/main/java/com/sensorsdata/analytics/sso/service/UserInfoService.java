package com.sensorsdata.analytics.sso.service;

import com.sensorsdata.analytics.sso.model.CheckPasswordResult;
import com.sensorsdata.analytics.sso.model.LoginServerUserInfo;

public interface UserInfoService {
    public CheckPasswordResult userInfo(LoginServerUserInfo var1, String var2);
}
