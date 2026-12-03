package com.sensorsdata.analytics.sso.service;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ResponseEntity;

public interface LoginService {
    public ResponseEntity<String> login(HttpServletRequest var1, HttpServletResponse var2);
}
