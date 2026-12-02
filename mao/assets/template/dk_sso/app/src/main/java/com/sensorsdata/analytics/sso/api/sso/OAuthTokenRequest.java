package com.sensorsdata.analytics.sso.api.sso;

import lombok.Builder;
import lombok.Data;

/**
 * OAuth2/OIDC token 接口的表单请求。
 */
@Data
@Builder
public class OAuthTokenRequest {
    private String clientId;
    private String clientSecret;
    private String grantType;
    private String redirectUri;
    private String code;
    private String scope;
}
