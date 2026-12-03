package com.sensorsdata.analytics.sso.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HostsFileResolverTest {
    @TempDir
    Path tempDir;

    private final HostsFileResolver resolver = new HostsFileResolver();

    @Test
    void readsOneAddressPerHostsEntryAndIgnoresComments() throws Exception {
        Path hostsFile = tempDir.resolve("hosts");
        Files.writeString(
                hostsFile,
                """
                # cluster nodes
                10.0.0.1 pushgateway-01.example pushgateway-01
                10.0.0.2   pushgateway-02.example
                10.0.0.1 duplicate.example

                ::1 localhost
                """);

        assertThat(resolver.resolve(hostsFile))
                .containsExactly("10.0.0.1", "10.0.0.2", "::1");
    }
}
