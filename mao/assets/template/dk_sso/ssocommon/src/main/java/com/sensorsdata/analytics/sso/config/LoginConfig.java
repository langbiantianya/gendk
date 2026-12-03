package com.sensorsdata.analytics.sso.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

@Data
@Component
@Configuration
@ConfigurationProperties(prefix = "sensors.login")
public class LoginConfig {
    private boolean checkToken = true;
    /**
     * 启用 SSO 后是否仍允许使用平台内账号密码登录。
     */
    private boolean checkPassword = true;
    private String successUrl = "/";
    private String defaultProjectName = null;
    private Long expiredInterval = null;
    private String defaultRole = null;
    private boolean oauthCompatibilityEnabled = true;
    private int oauthCompatibilityCodeTtlSeconds = 300;
    private int oauthCompatibilityAccessTokenTtlSeconds = 600;
}
