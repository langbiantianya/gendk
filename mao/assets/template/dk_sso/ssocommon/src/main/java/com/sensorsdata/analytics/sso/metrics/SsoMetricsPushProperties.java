package com.sensorsdata.analytics.sso.metrics;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 多节点 Pushgateway 推送配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "sensors.metrics.pushgateway")
public class SsoMetricsPushProperties {
    private String hostsFile = "/etc/hosts";
    private int port = 8315;
    private String scheme = "http";
    private String job = "dk_sso";
    private Duration pushRate = Duration.ofSeconds(15);
    private Duration connectTimeout = Duration.ofSeconds(2);
    private Duration readTimeout = Duration.ofSeconds(5);
    private Map<String, String> groupingKey = new LinkedHashMap<>();
}
