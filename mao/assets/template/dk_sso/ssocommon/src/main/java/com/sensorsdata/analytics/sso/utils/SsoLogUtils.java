package com.sensorsdata.analytics.sso.utils;

import java.net.URI;
import lombok.experimental.UtilityClass;
import org.apache.commons.lang3.StringUtils;

/**
 * SSO 日志脱敏工具。
 */
@UtilityClass
public final class SsoLogUtils {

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
            return value.substring(0, 1) + "***" + value.substring(at);
        }
        return value.substring(0, 1) + "***";
    }
}
