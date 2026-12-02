package com.sensorsdata.analytics.sso.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

@Data
@Component
@Configuration
@ConfigurationProperties(prefix = "sensors.api")
public class ApiConfig {
    private String url;
    private String version = "1.18";
    private boolean isGlobal = true;
    private String passwordPrefix = "sdd\u0001\u0003";
    private String userIdKey = "account_id";
    private String tokenKey = "session_id";
    private String projectName = "default";
    private boolean notSetProjectName = true;
    private int retry = 0;
    private long retryInterval = 1000L;
    private boolean projectSensitive = false;
}
