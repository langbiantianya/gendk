package com.sensorsdata.analytics.sso.context;

import com.sensorsdata.analytics.sso.context.ApplicationStartListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ListenerConfig {
    @Bean
    public ApplicationStartListener applicationStartListener() {
        return new ApplicationStartListener();
    }
}
