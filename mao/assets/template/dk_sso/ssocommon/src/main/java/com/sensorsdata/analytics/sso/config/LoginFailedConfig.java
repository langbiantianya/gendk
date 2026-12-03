package com.sensorsdata.analytics.sso.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

@Data
@Component
@Configuration
@ConfigurationProperties(prefix = "sensors.failed.login")
public class LoginFailedConfig {
    private String errorUrl = null;
    private String exceptionUrl = null;
    private String exceptionMsg = "校验用户时出现服务端异常!";
    private String checkFailedUrl = null;
    private String checkFailedMsg = "检验用户失败!";
    private String apiFailedUrl = null;
    private String apiFailedMsg = "服务端未知异常!";
    private String api4xxUrl = null;
    private String api4xxMsg = "无权访问!";
    private String api5xxUrl = null;
    private String api5xxMsg = "服务端异常!";
    private String redirectionError = "调用 api 时,出现服务端异常!";
    private String noProjectAccessUrl = null;
    private String noProjectAccessMsg = "您没有{0}项目访问权限";
}
