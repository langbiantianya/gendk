package com.sensorsdata.analytics.sso.api.qq;

import lombok.Data;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * QQ Connect 用户资料响应。
 */
@Data
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class QqUserInfoResponse {
    private Integer ret;
    private String msg;
    private String nickname;
    private String figureurl;
    private String figureurl1;
    private String figureurl2;
    private String figureurlQq1;
    private String figureurlQq2;
    private String gender;
    private String province;
    private String city;
    private String year;
}
