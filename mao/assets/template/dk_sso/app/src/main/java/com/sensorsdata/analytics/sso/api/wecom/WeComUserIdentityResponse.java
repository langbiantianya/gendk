package com.sensorsdata.analytics.sso.api.wecom;

import lombok.Data;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * 企业微信授权码对应的成员身份。
 */
@Data
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class WeComUserIdentityResponse {
    private Integer errCode;
    private String errMsg;
    private String userId;
    private String userTicket;
    private String openId;
    private String externalUserId;
}
