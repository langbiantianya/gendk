package com.sensorsdata.conf;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;

/**
 * 绑定 {@code webhook.*} 配置。
 */
@Data
@Validated
@ConfigurationProperties(prefix = "webhook")
@Configuration
public class WebhookProperties {

    /**
     * 神策 Webhook 签名校验 token；为空时不校验签名。
     */
    private String secretToken;

    private ServerConfig server;

    @Data
    public static class ServerConfig {
        /**
         * Webhook Servlet 映射路径，支持多个路径。
         */
        private String[] urlMappings;
    }
}
