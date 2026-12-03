package com.sensorsdata.analytics.sso.api.wechat;

import com.sensorsdata.analytics.sso.api.sso.OAuthTokenResponse;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * 微信开放平台 OAuth2 token 响应。
 */
@Data
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class WeChatTokenResponse {
    @JsonProperty("errcode")
    private Integer errCode;
    @JsonProperty("errmsg")
    private String errMsg;
    private String accessToken;
    private Integer expiresIn;
    private String refreshToken;
    @JsonProperty("openid")
    private String openId;
    private String scope;
    @JsonProperty("unionid")
    private String unionId;

    public boolean isSuccessful() {
        return errCode == null || errCode == 0;
    }

    public OAuthTokenResponse toOAuthTokenResponse() {
        OAuthTokenResponse token = new OAuthTokenResponse();
        token.setTokenType("Bearer");
        token.setAccessToken(accessToken);
        token.setExpiresIn(expiresIn);
        token.setRefreshToken(refreshToken);
        token.setOpenId(openId);
        token.setUnionId(unionId);
        token.setScope(scope);
        if (!isSuccessful()) {
            token.setError(String.valueOf(errCode));
            token.setErrorDescription(errMsg);
        }
        return token;
    }
}
