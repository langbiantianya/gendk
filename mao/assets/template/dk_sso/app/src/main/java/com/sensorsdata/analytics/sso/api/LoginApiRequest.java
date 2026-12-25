package com.sensorsdata.analytics.sso.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 神策平台账号密码校验请求。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoginApiRequest {
    @JsonProperty("account_name")
    private String accountName;

    @JsonProperty("password")
    private String password;

    @Override
    public String toString() {
        return "LoginApiRequest(accountName="
                + accountName
                + ", password=******)";
    }
}
