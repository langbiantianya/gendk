package com.sensorsdata.analytics.sso.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

@Data
@Component
@Configuration
@ConfigurationProperties(prefix = "sensors.failed.userinfo")
public class UserInfoFailedConfig {
    private String verificationFailed = "账号或密码不对";
    private String unexpectedBranch = "账号密码登录被禁止!";
    private String getPassWordCodeError = "遇到不可预知问题，请联系神策解决!";
    private String exceptionMsg = "校验用户时出现服务端异常!";
}
