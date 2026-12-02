package com.sensorsdata.analytics.sso.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CheckPasswordResult implements Serializable {
    private static final long serialVersionUID = -8271527862607167151L;

    private String username;
    private String role;

    @JsonProperty("user_cname")
    private String userCname;

    @JsonProperty("error_message")
    private String errorMessage;

    public CheckPasswordResult(String username) {
        this.username = username;
    }

    public CheckPasswordResult(String username, String role) {
        this.username = username;
        this.role = role;
    }

    public String getErrorMessage() {
        return errorMessage == null || errorMessage.isEmpty() ? null : errorMessage;
    }
}
