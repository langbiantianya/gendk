package com.sensorsdata.analytics.sso.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import com.sensorsdata.analytics.sso.config.JobConfig;
import com.sun.net.httpserver.HttpServer;
import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MultiNodePushgatewayExporterTest {
    @TempDir
    Path tempDir;

    @Test
    void pushesToEveryReachableHostsFileNodeAndSkipsUnavailableNodes() throws Exception {
        AtomicReference<String> requestPath = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/metrics/", exchange -> {
            requestPath.set(exchange.getRequestURI().getPath());
            requestBody.set(
                    new String(
                            exchange.getRequestBody().readAllBytes(),
                            StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();

        try {
            Path hostsFile = tempDir.resolve("hosts");
            Files.writeString(hostsFile, "127.0.0.1 reachable\n127.0.0.2 unavailable\n");

            SsoMetricsPushProperties properties = new SsoMetricsPushProperties();
            properties.setHostsFile(hostsFile.toString());
            properties.setPort(server.getAddress().getPort());
            properties.setConnectTimeout(Duration.ofMillis(300));
            properties.setReadTimeout(Duration.ofMillis(300));
            properties.getGroupingKey().put("product_component", "sdd");
            properties.getGroupingKey().put("dingkai_product_component", "dk_sso");
            properties.getGroupingKey().put("module", "sso");
            properties.getGroupingKey().put("module_role", "sso");
            properties.getGroupingKey().put("instance", "host-1:8112");

            PrometheusMeterRegistry registry =
                    new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
            new SsoBizMetrics(registry).error("callback", "verifier_error");
            MultiNodePushgatewayExporter exporter =
                    new MultiNodePushgatewayExporter(
                            registry,
                            properties,
                            new HostsFileResolver(),
                            new JobConfig());

            MultiNodePushgatewayExporter.PushResult result = exporter.pushOnce();

            assertThat(result.reachableNodes()).containsExactly("127.0.0.1");
            assertThat(result.failedNodes()).containsExactly("127.0.0.2");
            assertThat(requestPath.get())
                    .contains("/job/dk_sso")
                    .contains("/product_component/sdd")
                    .contains("/dingkai_product_component/dk_sso")
                    .contains("/module/sso")
                    .contains("/module_role/sso")
                    .contains("/instance/host-1:8112");
            assertThat(requestBody.get())
                    .contains("# TYPE sdd_sso_biz_exception_count_total counter")
                    .endsWith("\n");
        } finally {
            server.stop(0);
        }
    }
}
