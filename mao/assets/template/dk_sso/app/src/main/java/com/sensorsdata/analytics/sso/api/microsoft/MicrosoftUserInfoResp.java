package com.sensorsdata.analytics.sso.api.microsoft;

import java.util.List;
import lombok.Data;

/**
 * Microsoft Graph /me 接口响应。
 */
@Data
public class MicrosoftUserInfoResp {
    private String id;
    private String displayName;
    private String givenName;
    private String surname;
    private String mail;
    private String userPrincipalName;
    private List<String> otherMails;
    private List<Identity> identities;

    @Data
    public static class Identity {
        private String signInType;
        private String issuer;
        private String issuerAssignedId;
    }
}
