package com.sensorsdata.analytics.sso.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.io.Serializable;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class LoginServerUserInfo implements Serializable {
    private static final long serialVersionUID = -9185306485413203716L;

    @JsonProperty("username")
    @JsonAlias({"account_name", "accountName"})
    private String username;

    @JsonProperty("password")
    private String password;

    @JsonProperty("expired_interval")
    private Long expiredInterval;

    @JsonProperty("valid_code")
    private String validCode;
}
