package com.sensorsdata.analytics.sso.api.generic;

import com.sensorsdata.analytics.sso.config.SsoConfig;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;

/**
 * 按可配置 Claim 路径将通用 OAuth2/OIDC UserInfo 映射为内部用户属性。
 */
final class GenericProfileMapper {
    private GenericProfileMapper() {
    }

    static Map<String, Object> toAttributes(
            Map<String, Object> claims, SsoConfig.Generic config) {
        if (claims == null) {
            throw new IllegalArgumentException("OAuth2 userinfo response is empty");
        }
        String email = firstNonBlank(
                claim(claims, config.getEmailClaim()),
                claim(claims, "email"),
                claim(claims, "mail"));
        String subject = firstNonBlank(
                claim(claims, config.getSubjectClaim()),
                claim(claims, "sub"),
                claim(claims, "id"),
                claim(claims, "user_id"),
                claim(claims, "uid"));
        String username = firstNonBlank(
                claim(claims, config.getUsernameClaim()),
                claim(claims, "preferred_username"),
                claim(claims, "username"),
                claim(claims, "login"),
                email,
                subject);
        if (StringUtils.isBlank(username)) {
            throw new IllegalArgumentException(
                    "Generic userinfo has no usable username; check sso.generic.username_claim");
        }
        if (StringUtils.isBlank(subject)) {
            subject = username;
        }
        String displayName = firstNonBlank(
                claim(claims, config.getDisplayNameClaim()),
                claim(claims, "name"),
                claim(claims, "display_name"),
                claim(claims, "displayName"),
                claim(claims, "nickname"),
                username);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sub", subject);
        result.put("username", username);
        result.put("preferred_username", username);
        result.put("user_cname", displayName);
        result.put("email", email);
        return result;
    }

    private static String claim(Map<String, Object> claims, String path) {
        if (claims == null || StringUtils.isBlank(path)) {
            return null;
        }
        Object current = claims;
        for (String segment : path.trim().split("\\.")) {
            if (!(current instanceof Map<?, ?> map)) {
                return null;
            }
            current = map.get(segment);
            if (current == null) {
                return null;
            }
        }
        if (current instanceof Map
                || current instanceof Collection
                || current.getClass().isArray()) {
            return null;
        }
        return StringUtils.trimToNull(String.valueOf(current));
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (StringUtils.isNotBlank(value)) {
                return value;
            }
        }
        return null;
    }
}
