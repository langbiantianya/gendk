package com.sensorsdata.analytics.sso.api.qq;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * QQ Connect openid 响应。
 */
@Data
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class QqOpenIdResponse {
    private String clientId;
    @JsonProperty("openid")
    private String openId;
    private String error;
    private String errorDescription;
}
