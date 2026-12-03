package com.sensorsdata.analytics.sso.model;

import lombok.Data;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * 平台 OAuth access token 兼容响应。
 */
@Data
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class OAuthTokenResponse {
    private String tokenType;
    private Integer expiresIn;
    private String accessToken;
    private String scope;
}
