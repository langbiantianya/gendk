package com.sensorsdata.analytics.sso.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

/**
 * SSO 指标门面。指标异常只降级，不影响登录业务。
 */
@Component
public class SsoBizMetrics {
    static final String BIZ_EXCEPTION = "sdd_sso_biz_exception_count";
    static final String SSO_ERROR = "dingkai_sso_error";
    static final String UPSTREAM_DURATION = "dingkai_sso_upstream_duration";
    static final String UPSTREAM_STATUS = "dingkai_sso_upstream_status";
    static final String APPLICATION = "dk_sso";

    private final MeterRegistry registry;
    private final Map<String, Counter> bizCounters = new ConcurrentHashMap<>();
    private final Map<String, Counter> errorCounters = new ConcurrentHashMap<>();
    private final Map<String, Counter> upstreamStatusCounters = new ConcurrentHashMap<>();
    private final Map<String, Timer> upstreamTimers = new ConcurrentHashMap<>();

    public SsoBizMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    /**
     * 一次业务失败同时增加平台指标和扩展错误指标。
     *
     * @param flow authorize / callback / token / userinfo
     * @param errorType 低基数错误类型
     */
    public void error(String flow, String errorType) {
        try {
            bizCounters.computeIfAbsent(errorType, source -> Counter.builder(BIZ_EXCEPTION)
                    .description("单点登录业务异常次数")
                    .tag("source", source)
                    .register(registry)).increment();
            errorCounters.computeIfAbsent(
                    flow + "|" + errorType,
                    key -> Counter.builder(SSO_ERROR)
                            .description("单点登录业务错误次数")
                            .tag("application", APPLICATION)
                            .tag("flow", flow)
                            .tag("error_type", errorType)
                            .register(registry)).increment();
        } catch (RuntimeException ignore) {
            // 指标永远不能影响业务
        }
    }

    /**
     * 记录外部身份提供商调用耗时和 HTTP 状态；非 HTTP 异常状态传 0。
     */
    public void upstream(String upstream, long startNanos, int status) {
        try {
            long durationNanos = System.nanoTime() - startNanos;
            upstreamTimers.computeIfAbsent(upstream, name -> Timer.builder(UPSTREAM_DURATION)
                    .description("单点登录身份提供商接口耗时")
                    .tag("application", APPLICATION)
                    .tag("upstream", name)
                    .publishPercentileHistogram()
                    .serviceLevelObjectives(
                            Duration.ofMillis(10),
                            Duration.ofMillis(25),
                            Duration.ofMillis(50),
                            Duration.ofMillis(100),
                            Duration.ofMillis(200),
                            Duration.ofMillis(500),
                            Duration.ofSeconds(1),
                            Duration.ofSeconds(2),
                            Duration.ofSeconds(5),
                            Duration.ofSeconds(10),
                            Duration.ofSeconds(30))
                    .register(registry)).record(durationNanos, TimeUnit.NANOSECONDS);
            upstreamStatusCounters.computeIfAbsent(
                    upstream + "|" + status,
                    key -> Counter.builder(UPSTREAM_STATUS)
                            .description("单点登录身份提供商接口 HTTP 状态次数")
                            .tag("application", APPLICATION)
                            .tag("upstream", upstream)
                            .tag("http_status", String.valueOf(status))
                            .register(registry)).increment();
        } catch (RuntimeException ignore) {
            // 指标永远不能影响业务
        }
    }
}
