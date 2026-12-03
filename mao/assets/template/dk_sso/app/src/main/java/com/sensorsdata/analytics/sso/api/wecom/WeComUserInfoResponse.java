package com.sensorsdata.analytics.sso.api.wecom;

import lombok.Data;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * 企业微信成员详情。
 */
@Data
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class WeComUserInfoResponse {
    private Integer errCode;
    private String errMsg;
    private String userId;
    private String name;
    private String alias;
    private String mobile;
    private String email;
    private String avatar;
    private String position;
}
