package com.sensorsdata.analytics.sso.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.io.Serializable;
import lombok.Data;

@Data
public class LoginServerUserInfo implements Serializable {
    private static final long serialVersionUID = -9185306485413203716L;

    @JsonProperty("username")
    private String username;

    @JsonProperty("password")
    private String password;

    @JsonProperty("expired_interval")
    private long expiredInterval;

    @JsonProperty("valid_code")
    private String validCode;
}
