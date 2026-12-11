package com.sensorsdata.analytics.sso.api.microsoft;

import com.sensorsdata.analytics.sso.api.sso.AbstractOidcSsoProvider;
import com.sensorsdata.analytics.sso.api.sso.OAuthTokenResponse;
import com.sensorsdata.analytics.sso.api.sso.SsoIdentityProvider;
import com.sensorsdata.analytics.sso.config.OidcProviderConfig;
import com.sensorsdata.analytics.sso.config.SsoConfig;
import com.sensorsdata.analytics.sso.utils.SsoLogUtils;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

/**
 * Microsoft OIDC 公共实现。
 */
@Slf4j
abstract class AbstractMicrosoftOidcSsoProvider extends AbstractOidcSsoProvider {
    protected AbstractMicrosoftOidcSsoProvider(SsoConfig config) {
        super(config);
    }

    @Override
    public SsoIdentityProvider identityProvider() {
        return SsoIdentityProvider.MICROSOFT;
    }

    @Override
    protected OidcProviderConfig oidcConfig() {
        return config.getMicrosoft();
    }

    @Override
    public Map<String, Object> loadUserInfo(String accessToken) {
        log.info("SSO_MICROSOFT_USERINFO_START endpoint={}",
                SsoLogUtils.safeUri("https://graph.microsoft.com/v1.0/me"));
        try {
            MicrosoftUserInfoResp user = MicrosoftApi.userInfo(accessToken);
            Map<String, Object> attributes = toAttributes(user);
            String username = (String) attributes.get("username");
            log.info("SSO_MICROSOFT_USERINFO_SUCCESS username={}, emailPresent={}",
                    SsoLogUtils.maskUsername(username),
                    StringUtils.isNotBlank((String) attributes.get("email")));
            return attributes;
        } catch (RuntimeException e) {
            log.error("SSO_MICROSOFT_USERINFO_FAILED endpoint={}",
                    SsoLogUtils.safeUri("https://graph.microsoft.com/v1.0/me"), e);
            throw e;
        }
    }

    @Override
    protected Map<String, Object> loadUserInfo(OAuthTokenResponse token) {
        return loadUserInfo(token == null ? null : token.getAccessToken());
    }

    Map<String, Object> toAttributes(MicrosoftUserInfoResp user) {
        String email = resolveEmail(user);
        String username = StringUtils.defaultIfBlank(
                email, user.getUserPrincipalName());
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put("sub", user.getId());
        attributes.put("username", username);
        attributes.put("preferred_username", username);
        attributes.put("user_cname", user.getDisplayName());
        attributes.put("email", email);
        return attributes;
    }

    private String resolveEmail(MicrosoftUserInfoResp user) {
        String email = firstEmail(user.getMail());
        if (email == null) {
            email = firstEmail(user.getOtherMails());
        }
        if (email == null && user.getIdentities() != null) {
            for (MicrosoftUserInfoResp.Identity identity : user.getIdentities()) {
                if ("emailAddress".equals(identity.getSignInType())) {
                    email = firstEmail(identity.getIssuerAssignedId());
                    if (email != null) {
                        break;
                    }
                }
            }
        }
        return email;
    }

    private String firstEmail(List<String> values) {
        if (values != null) {
            for (String value : values) {
                String email = firstEmail(value);
                if (email != null) {
                    return email;
                }
            }
        }
        return null;
    }

    private String firstEmail(String value) {
        int at = value == null ? -1 : value.indexOf('@');
        return at > 0 && at < value.length() - 1 ? value : null;
    }
}
