package com.sensorsdata.analytics.sso.utils;

import java.net.URI;
import java.util.regex.Pattern;
import lombok.experimental.UtilityClass;
import org.apache.commons.lang3.StringUtils;

/**
 * SSO 日志脱敏工具。
 */
@UtilityClass
public final class SsoLogUtils {
    private static final Pattern JSON_PASSWORD_PATTERN = Pattern.compile(
            "(\"password\"\\s*:\\s*\")(?:\\\\.|[^\"\\\\])*(\")");
    private static final Pattern FORM_PASSWORD_PATTERN = Pattern.compile(
            "((?:^|&|\\?)password=)[^&]*");

    /**
     * 仅保留 URL 的协议、主机、端口和路径，移除 query、fragment 与 userInfo。
     */
    public static String safeUri(String value) {
        if (StringUtils.isBlank(value)) {
            return "-";
        }
        try {
            URI uri = URI.create(value);
            StringBuilder result = new StringBuilder();
            if (StringUtils.isNotBlank(uri.getScheme())) {
                result.append(uri.getScheme()).append("://");
            }
            if (StringUtils.isNotBlank(uri.getRawAuthority())) {
                result.append(uri.getRawAuthority());
            }
            if (uri.getRawPath() != null) {
                result.append(uri.getRawPath());
            }
            return result.isEmpty() ? "-" : result.toString();
        } catch (IllegalArgumentException e) {
            return "<invalid-uri>";
        }
    }

    /**
     * 用户名仅保留足够定位问题的前缀。
     */
    public static String maskUsername(String value) {
        if (StringUtils.isBlank(value)) {
            return "<missing>";
        }
        int at = value.indexOf('@');
        if (at > 0) {
            return value.charAt(0) + "***" + value.substring(at);
        }
        return value.charAt(0) + "***";
    }

    /**
     * 隐藏 JSON 或表单请求体中的密码，保留其他字段用于排查。
     */
    public static String maskPassword(String body) {
        if (StringUtils.isBlank(body)) {
            return body;
        }
        String masked = JSON_PASSWORD_PATTERN.matcher(body)
                .replaceAll("$1******$2");
        return FORM_PASSWORD_PATTERN.matcher(masked)
                .replaceAll("$1******");
    }
}
