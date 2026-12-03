package com.sensorsdata.analytics.sso.metrics;

import com.sensorsdata.analytics.sso.config.JobConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import io.prometheus.metrics.config.PrometheusProperties;
import io.prometheus.metrics.exporter.pushgateway.Format;
import io.prometheus.metrics.exporter.pushgateway.PushGateway;
import io.prometheus.metrics.exporter.pushgateway.Scheme;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/**
 * 读取 /etc/hosts 并向其中所有可用的 Pushgateway 节点推送指标。
 */
@Slf4j
@Component
public class MultiNodePushgatewayExporter implements SmartLifecycle {
    private static final PrometheusProperties PUSH_PROPERTIES =
            PrometheusProperties.builder().build();

    private final PrometheusMeterRegistry registry;
    private final SsoMetricsPushProperties properties;
    private final HostsFileResolver hostsFileResolver;
    private final JobConfig jobConfig;
    private final AtomicBoolean running = new AtomicBoolean();

    private volatile ScheduledExecutorService executor;
    private volatile Set<String> lastReachableNodes = Set.of();
    private volatile Set<String> lastFailedNodes = Set.of();

    public MultiNodePushgatewayExporter(
            PrometheusMeterRegistry registry,
            SsoMetricsPushProperties properties,
            HostsFileResolver hostsFileResolver,
            JobConfig jobConfig) {
        this.registry = registry;
        this.properties = properties;
        this.hostsFileResolver = hostsFileResolver;
        this.jobConfig = jobConfig;
    }

    @Override
    public void start() {
        if (!jobConfig.isSendMetrics()) {
            log.info("Multi-node Prometheus metrics push is disabled");
            return;
        }
        if (!running.compareAndSet(false, true)) {
            return;
        }

        long pushRateMillis = Math.max(1_000L, properties.getPushRate().toMillis());
        ThreadFactory threadFactory = task -> {
            Thread thread = new Thread(task, "sso-pushgateway-exporter");
            thread.setDaemon(true);
            return thread;
        };
        executor = Executors.newSingleThreadScheduledExecutor(threadFactory);
        executor.scheduleWithFixedDelay(
                this::pushSafely, 0L, pushRateMillis, TimeUnit.MILLISECONDS);
        log.info(
                "Started multi-node Prometheus push, hostsFile={}, port={}, pushRate={}s",
                properties.getHostsFile(),
                properties.getPort(),
                pushRateMillis / 1000);
    }

    private void pushSafely() {
        try {
            PushResult result = pushOnce();
            Set<String> reachableNodes = Set.copyOf(result.reachableNodes());
            Set<String> failedNodes = Set.copyOf(result.failedNodes());
            if (!reachableNodes.equals(lastReachableNodes)
                    || !failedNodes.equals(lastFailedNodes)) {
                if (reachableNodes.isEmpty()) {
                    log.warn(
                            "No Pushgateway node is reachable, hostsFile={}, failedNodes={}",
                            properties.getHostsFile(),
                            failedNodes);
                } else if (failedNodes.isEmpty()) {
                    log.info("Metrics pushed to all Pushgateway nodes: {}", reachableNodes);
                } else {
                    log.warn(
                            "Metrics pushed to reachable Pushgateway nodes: {}, failedNodes={}",
                            reachableNodes,
                            failedNodes);
                }
                lastReachableNodes = reachableNodes;
                lastFailedNodes = failedNodes;
            }
        } catch (Throwable e) {
            log.warn(
                    "Failed to push metrics from hosts file {}",
                    properties.getHostsFile(),
                    e);
        }
    }

    PushResult pushOnce() throws IOException {
        List<String> nodes = hostsFileResolver.resolve(Path.of(properties.getHostsFile()));
        List<String> reachableNodes = new ArrayList<>();
        List<String> failedNodes = new ArrayList<>();

        for (String node : nodes) {
            try {
                createPushGateway(node).pushAdd();
                reachableNodes.add(node);
            } catch (IOException | RuntimeException e) {
                failedNodes.add(node);
                log.debug(
                        "Failed to push metrics to Pushgateway node {}:{}",
                        node,
                        properties.getPort(),
                        e);
            }
        }
        return new PushResult(reachableNodes, failedNodes);
    }

    private PushGateway createPushGateway(String node) {
        PushGateway.Builder builder = PushGateway.builder(PUSH_PROPERTIES)
                .format(Format.PROMETHEUS_TEXT)
                .address(address(node))
                .scheme(
                        "https".equalsIgnoreCase(properties.getScheme())
                                ? Scheme.HTTPS
                                : Scheme.HTTP)
                .job(properties.getJob())
                .registry(registry.getPrometheusRegistry())
                .connectionTimeout(properties.getConnectTimeout())
                .readTimeout(properties.getReadTimeout());
        properties.getGroupingKey().forEach(builder::groupingKey);
        return builder.build();
    }

    String address(String node) {
        String normalized = node.trim();
        if (normalized.startsWith("[") || !normalized.contains(":")) {
            return normalized + ":" + properties.getPort();
        }
        return "[" + normalized + "]:" + properties.getPort();
    }

    @Override
    public void stop() {
        stop(() -> {
        });
    }

    @Override
    public void stop(Runnable callback) {
        running.set(false);
        ScheduledExecutorService currentExecutor = executor;
        if (currentExecutor != null) {
            currentExecutor.shutdownNow();
        }
        callback.run();
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    @Override
    public boolean isAutoStartup() {
        return true;
    }

    @Override
    public int getPhase() {
        return Integer.MAX_VALUE - 100;
    }

    record PushResult(List<String> reachableNodes, List<String> failedNodes) {
    }
}
