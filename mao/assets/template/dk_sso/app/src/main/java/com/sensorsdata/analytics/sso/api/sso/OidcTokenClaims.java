package com.sensorsdata.analytics.sso.api.sso;

import com.sensorsdata.analytics.sso.utils.JsonUtil;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.apache.commons.lang3.StringUtils;
import tools.jackson.databind.JsonNode;

/**
 * 从 token 响应中补充 OIDC UserInfo 可能未返回的账号字段。
 */
final class OidcTokenClaims {
    private static final String[] EMAIL_CLAIMS = {
            "email", "preferred_username", "upn", "unique_name", "mail", "userPrincipalName"
    };

    private OidcTokenClaims() {
    }

    static void enrich(OidcUserInfoResp user, OAuthTokenResponse token) {
        if (user == null || token == null) {
            return;
        }
        JsonNode claims = tokenClaims(token.getIdToken());
        if (claims == null) {
            claims = tokenClaims(token.getAccessToken());
        }
        if (claims == null) {
            return;
        }

        String email = firstEmailClaim(claims);
        if (email != null) {
            if (!isEmail(user.getEmail())) {
                user.setEmail(email);
            }
            if (!isEmail(user.getPreferredUsername())) {
                user.setPreferredUsername(email);
            }
        }
        if (StringUtils.isBlank(user.getName())) {
            user.setName(firstTextClaim(claims, "name", "display_name"));
        }
    }

    private static String firstEmailClaim(JsonNode claims) {
        for (String field : EMAIL_CLAIMS) {
            String value = textClaim(claims, field);
            if (isEmail(value)) {
                return value;
            }
        }
        return null;
    }

    private static String firstTextClaim(JsonNode claims, String... fields) {
        for (String field : fields) {
            String value = textClaim(claims, field);
            if (StringUtils.isNotBlank(value)) {
                return value;
            }
        }
        return null;
    }

    private static String textClaim(JsonNode claims, String field) {
        JsonNode value = claims.get(field);
        return value != null && value.isString() ? value.stringValue() : null;
    }

    private static boolean isEmail(String value) {
        int at = value == null ? -1 : value.indexOf('@');
        return at > 0 && at < value.length() - 1;
    }

    private static JsonNode tokenClaims(String token) {
        if (StringUtils.isBlank(token)) {
            return null;
        }
        String[] parts = token.split("\\.");
        if (parts.length < 2) {
            return null;
        }
        try {
            String payload = new String(
                    Base64.getUrlDecoder().decode(parts[1]),
                    StandardCharsets.UTF_8);
            JsonNode claims = JsonUtil.toJsonNode(payload);
            return claims != null && claims.isObject() ? claims : null;
        } catch (RuntimeException | java.io.IOException e) {
            return null;
        }
    }
}
