package com.sensorsdata.analytics.sso.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class LoginResult {
    @JsonProperty("account_name")
    private String accountName;

    @JsonProperty("account_id")
    private int accountId;

    @JsonProperty("session_id")
    private String sessionId;
}
