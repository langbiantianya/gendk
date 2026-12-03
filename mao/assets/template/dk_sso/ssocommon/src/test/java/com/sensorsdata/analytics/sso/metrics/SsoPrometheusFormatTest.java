package com.sensorsdata.analytics.sso.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import org.junit.jupiter.api.Test;

class SsoPrometheusFormatTest {

    @Test
    void exportsPlatformMetricWithTypeAndWithoutDoubleTotalSuffix() {
        PrometheusMeterRegistry registry =
                new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
        SsoBizMetrics metrics = new SsoBizMetrics(registry);

        metrics.error("callback", "verifier_error");
        metrics.upstream("token", System.nanoTime(), 200);
        String payload = registry.scrape();

        assertThat(payload)
                .contains("# TYPE sdd_sso_biz_exception_count_total counter")
                .contains("sdd_sso_biz_exception_count_total{source=\"verifier_error\"} 1.0")
                .doesNotContain("sdd_sso_biz_exception_count_total_total")
                .contains("dingkai_sso_upstream_duration_seconds_bucket")
                .contains("le=\"+Inf\"");
    }
}
