package com.sensorsdata.analytics.sso.api.wecom;

import lombok.Data;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * 企业微信企业级 access token 响应。
 */
@Data
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class WeComTokenResponse {
    private Integer errCode;
    private String errMsg;
    private String accessToken;
    private Integer expiresIn;
}
