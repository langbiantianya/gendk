package com.sensorsdata.analytics.sso.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import lombok.Data;

/**
 * 神策平台账号密码校验响应。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class LoginApiResponse {
    @JsonProperty("user_cname")
    private String userCname;

    @JsonProperty("username")
    private String username;

    @JsonProperty("phone")
    private String phone;

    @JsonProperty("email")
    private String email;

    @JsonProperty("roles")
    private List<String> roles;
}
