package com.sensorsdata.analytics.sso.controller;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * SSO 服务健康检查。
 */
@RestController
public class SsoController {

    @RequestMapping("sso/ping")
    public String ping() {
        return "pong...";
    }
}
