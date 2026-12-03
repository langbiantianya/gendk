package com.sensorsdata.analytics.sso.api.feishu;

import com.sensorsdata.analytics.sso.api.sso.OAuthTokenResponse;
import lombok.Data;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * 飞书 OAuth2 token 响应，兼容根节点和 data 子节点两种返回结构。
 */
@Data
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class FeishuTokenResponse {
    private Integer code;
    private String msg;
    private String error;
    private String errorDescription;
    private String tokenType;
    private Integer expiresIn;
    private Integer refreshTokenExpiresIn;
    private String accessToken;
    private String refreshToken;
    private String scope;
    private TokenData data;

    public boolean isSuccessful() {
        return (code == null || code == 0) && (error == null || error.isBlank());
    }

    public OAuthTokenResponse toOAuthTokenResponse() {
        TokenData nested = data;
        OAuthTokenResponse token = new OAuthTokenResponse();
        token.setTokenType(firstNonBlank(
                tokenType, nested == null ? null : nested.getTokenType()));
        token.setExpiresIn(firstNonNull(
                expiresIn, nested == null ? null : nested.getExpiresIn()));
        token.setAccessToken(firstNonBlank(
                accessToken, nested == null ? null : nested.getAccessToken()));
        token.setRefreshToken(firstNonBlank(
                refreshToken, nested == null ? null : nested.getRefreshToken()));
        token.setScope(firstNonBlank(
                scope, nested == null ? null : nested.getScope()));
        token.setError(error);
        token.setErrorDescription(errorDescription);
        return token;
    }

    @Data
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class TokenData {
        private String tokenType;
        private Integer expiresIn;
        private Integer refreshTokenExpiresIn;
        private String accessToken;
        private String refreshToken;
        private String scope;
    }

    private static Integer firstNonNull(Integer first, Integer second) {
        return first == null ? second : first;
    }

    private static String firstNonBlank(String first, String second) {
        return first != null && !first.isBlank() ? first : second;
    }
}
