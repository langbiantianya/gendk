package com.sensorsdata.analytics.sso.api.sso;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * OAuth2/OIDC token 接口响应。
 */
@Data
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class OAuthTokenResponse {
    private String tokenType;
    private Integer expiresIn;
    private Integer extExpiresIn;
    private String accessToken;
    private String refreshToken;
    private String scope;
    private String idToken;
    @JsonProperty("openid")
    private String openId;
    @JsonProperty("unionid")
    private String unionId;
    private String error;
    private String errorDescription;
}
