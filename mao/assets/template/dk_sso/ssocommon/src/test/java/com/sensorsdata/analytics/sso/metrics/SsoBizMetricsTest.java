package com.sensorsdata.analytics.sso.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

class SsoBizMetricsTest {

    @Test
    void recordsPlatformAndExtendedErrorMetricsWithTheSameValue() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        SsoBizMetrics metrics = new SsoBizMetrics(registry);

        metrics.error("token", "token_missing");
        metrics.error("token", "token_missing");
        metrics.error("userinfo", "idp_error");

        Counter platformTokenMissing = registry.find(SsoBizMetrics.BIZ_EXCEPTION)
                .tag("source", "token_missing")
                .counter();
        Counter platformUserInfoError = registry.find(SsoBizMetrics.BIZ_EXCEPTION)
                .tag("source", "idp_error")
                .counter();
        Counter extendedTokenMissing = registry.find(SsoBizMetrics.SSO_ERROR)
                .tag("application", SsoBizMetrics.APPLICATION)
                .tag("flow", "token")
                .tag("error_type", "token_missing")
                .counter();

        assertThat(platformTokenMissing).isNotNull();
        assertThat(platformUserInfoError).isNotNull();
        assertThat(extendedTokenMissing).isNotNull();
        assertThat(platformTokenMissing.count()).isEqualTo(2.0);
        assertThat(platformUserInfoError.count()).isEqualTo(1.0);
        assertThat(extendedTokenMissing.count()).isEqualTo(2.0);
    }

    @Test
    void recordsUpstreamDurationAndStatus() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        SsoBizMetrics metrics = new SsoBizMetrics(registry);
        long start = System.nanoTime();

        metrics.upstream("token", start, 200);
        metrics.upstream("token", start, 500);

        assertThat(registry.find(SsoBizMetrics.UPSTREAM_STATUS)
                .tag("upstream", "token")
                .tag("http_status", "200")
                .counter().count()).isEqualTo(1.0);
        assertThat(registry.find(SsoBizMetrics.UPSTREAM_STATUS)
                .tag("upstream", "token")
                .tag("http_status", "500")
                .counter().count()).isEqualTo(1.0);
        Timer timer = registry.find(SsoBizMetrics.UPSTREAM_DURATION)
                .tag("upstream", "token")
                .timer();
        assertThat(timer).isNotNull();
        assertThat(timer.count()).isEqualTo(2);
    }
}
