package com.sensorsdata.analytics.sso.api.sso;

import java.util.LinkedHashMap;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;

/**
 * 将标准 OIDC UserInfo 转换为内部用户属性。
 */
public final class OidcProfileMapper {
    private OidcProfileMapper() {
    }

    public static Map<String, Object> toAttributes(OidcUserInfoResp user) {
        String email = firstNonBlank(
                emailValue(user.getEmail()),
                emailValue(user.getMail()),
                emailValue(user.getUserPrincipalName()),
                emailValue(user.getPreferredUsername()));
        String username = firstNonBlank(email, user.getPreferredUsername());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("username", username);
        result.put("preferred_username", username);
        result.put("user_cname", user.getName());
        result.put("email", email);
        result.put("sub", user.getSub());
        return result;
    }

    private static String emailValue(String value) {
        int at = value == null ? -1 : value.indexOf('@');
        return at > 0 && at < value.length() - 1 ? value : null;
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
