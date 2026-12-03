package com.sensorsdata.analytics.sso.metrics;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/**
 * 从标准 hosts 文件提取节点地址。
 */
@Component
public class HostsFileResolver {

    /**
     * hosts 文件每行格式为 {@code address canonical_hostname [alias...]}。
     * 这里取每行第一个字段作为节点地址，忽略空行和注释。
     */
    public List<String> resolve(Path hostsFile) throws IOException {
        Set<String> nodes = new LinkedHashSet<>();
        try (Stream<String> lines = Files.lines(hostsFile, StandardCharsets.UTF_8)) {
            lines.map(this::extractAddress)
                    .filter(address -> !address.isEmpty())
                    .forEach(nodes::add);
        }
        return List.copyOf(nodes);
    }

    private String extractAddress(String line) {
        int commentIndex = line.indexOf('#');
        String content = commentIndex >= 0 ? line.substring(0, commentIndex) : line;
        String[] fields = content.trim().split("\\s+");
        return fields.length == 0 ? "" : fields[0];
    }
}
