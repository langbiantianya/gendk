package com.sensorsdata.analytics.sso.service;

import com.sensorsdata.analytics.sso.exceptions.NoProjectAccessPermissionException;
import com.sensorsdata.analytics.sso.model.CheckPasswordResult;
import com.sensorsdata.analytics.sso.model.CheckTokenResult;
import com.sensorsdata.analytics.sso.model.LoginResult;
import java.util.List;
import org.springframework.http.ResponseEntity;

public interface ApiService {
    public ResponseEntity<LoginResult> loginApi(CheckTokenResult var1);

    public List<String> getProjectList(LoginResult var1);

    public String getProject(LoginResult var1, String var2) throws NoProjectAccessPermissionException;

    public boolean checkPasswordPrefix(String var1);

    public CheckPasswordResult checkPassword(String var1, String var2);
}
