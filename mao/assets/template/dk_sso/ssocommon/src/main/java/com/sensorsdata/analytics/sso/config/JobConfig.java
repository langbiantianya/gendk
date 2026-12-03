package com.sensorsdata.analytics.sso.config;

import java.util.List;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

@Data
@Component
@Configuration
@ConfigurationProperties(prefix = "sensors.conf")
public class JobConfig {
    private boolean highAvailability = false;
    private String product = "sdd";
    private String module = "sso";
    private String role = "sso";
    private boolean sendMetrics = true;
    private List<String> hostList = null;
    private int hazelcastPort = 9720;
}
