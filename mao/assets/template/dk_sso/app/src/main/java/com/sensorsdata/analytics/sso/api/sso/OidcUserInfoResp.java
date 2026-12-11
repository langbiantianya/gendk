package com.sensorsdata.analytics.sso.api.sso;

import lombok.Data;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * 标准 OIDC UserInfo 响应。
 */
@Data
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class OidcUserInfoResp {
    private String sub;
    private String name;
    private String email;
    private String mail;
    private String userPrincipalName;
    private String preferredUsername;
    private String givenName;
    private String familyName;
    private String locale;
}
