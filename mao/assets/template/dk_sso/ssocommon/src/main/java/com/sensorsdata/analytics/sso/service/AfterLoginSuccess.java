package com.sensorsdata.analytics.sso.service;

import org.springframework.http.ResponseEntity;

public interface AfterLoginSuccess {
    public ResponseEntity<String> modifyResults(ResponseEntity<String> var1);
}
