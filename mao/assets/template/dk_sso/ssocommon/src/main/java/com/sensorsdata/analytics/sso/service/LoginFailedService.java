package com.sensorsdata.analytics.sso.service;

import com.sensorsdata.analytics.sso.exceptions.NoProjectAccessPermissionException;
import com.sensorsdata.analytics.sso.model.CheckTokenResult;
import com.sensorsdata.analytics.sso.model.LoginResult;
import org.springframework.http.ResponseEntity;

public interface LoginFailedService {
    public ResponseEntity<String> errorFailed();

    public ResponseEntity<String> checkFailed(CheckTokenResult var1);

    public ResponseEntity<String> apiFailed(ResponseEntity<LoginResult> var1);

    public ResponseEntity<String> noProjectAccess(NoProjectAccessPermissionException var1);
}
