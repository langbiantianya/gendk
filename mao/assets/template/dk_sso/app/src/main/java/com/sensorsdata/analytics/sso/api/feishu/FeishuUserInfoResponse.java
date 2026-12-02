package com.sensorsdata.analytics.sso.api.feishu;

import lombok.Data;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * 飞书用户信息响应。
 */
@Data
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class FeishuUserInfoResponse {
    private Integer code;
    private String msg;
    private UserData data;

    @Data
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class UserData {
        private String name;
        private String enName;
        private String avatarUrl;
        private String avatarThumb;
        private String avatarMiddle;
        private String avatarBig;
        private String openId;
        private String unionId;
        private String email;
        private String enterpriseEmail;
        private String userId;
        private String mobile;
        private String tenantKey;
        private String employeeNo;
    }
}
