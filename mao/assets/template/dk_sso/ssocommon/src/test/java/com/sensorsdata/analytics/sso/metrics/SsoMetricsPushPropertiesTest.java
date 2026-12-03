package com.sensorsdata.analytics.sso.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class SsoMetricsPushPropertiesTest {
    @Test
    void bindsHostsFilePortAndGroupingKeys() {
        MapConfigurationPropertySource source = new MapConfigurationPropertySource();
        source.put("sensors.metrics.pushgateway.hosts-file", "/etc/hosts");
        source.put("sensors.metrics.pushgateway.port", "8315");
        source.put("sensors.metrics.pushgateway.push-rate", "15s");
        source.put("sensors.metrics.pushgateway.grouping-key.product_component", "sdd");
        source.put("sensors.metrics.pushgateway.grouping-key.module", "sso");

        Binder binder = new Binder(source);
        SsoMetricsPushProperties bound =
                binder.bind("sensors.metrics.pushgateway", SsoMetricsPushProperties.class)
                        .orElseThrow(IllegalStateException::new);

        assertThat(bound.getHostsFile()).isEqualTo(Path.of("/etc/hosts").toString());
        assertThat(bound.getPort()).isEqualTo(8315);
        assertThat(bound.getPushRate()).isEqualTo(Duration.ofSeconds(15));
        assertThat(bound.getGroupingKey())
                .containsEntry("product_component", "sdd")
                .containsEntry("module", "sso");
    }
}
