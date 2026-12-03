package com.sensorsdata.analytics.sso.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.mock.env.MockEnvironment;

class JobConfigBindingTest {

    @Test
    void bindsPlatformMetricLabelsFromConfiguration() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("sensors.conf.send_metrics", "true")
                .withProperty("sensors.conf.product", "sdd")
                .withProperty("sensors.conf.module", "sso")
                .withProperty("sensors.conf.role", "sso");

        JobConfig config = Binder.get(environment)
                .bind("sensors.conf", Bindable.of(JobConfig.class))
                .get();

        assertThat(config.isSendMetrics()).isTrue();
        assertThat(config.getProduct()).isEqualTo("sdd");
        assertThat(config.getModule()).isEqualTo("sso");
        assertThat(config.getRole()).isEqualTo("sso");
    }
}
