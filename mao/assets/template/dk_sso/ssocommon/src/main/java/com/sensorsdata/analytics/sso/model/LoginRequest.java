package com.sensorsdata.analytics.sso.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class LoginRequest {
    @JsonProperty("account_name")
    private String accountName;

    private String password;

    @JsonProperty("expired_interval")
    private Long expiredInterval;
}
