package com.sensorsdata.analytics.sso.api.google;

import com.sensorsdata.analytics.sso.api.sso.AbstractOidcSsoProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoIdentityProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProtocol;
import com.sensorsdata.analytics.sso.config.OidcProviderConfig;
import com.sensorsdata.analytics.sso.config.SsoConfig;
import org.springframework.stereotype.Component;

/**
 * Google OpenID Connect 授权码登录。
 */
@Component
public class OidcGoogleSsoProvider extends AbstractOidcSsoProvider {
    public OidcGoogleSsoProvider(SsoConfig config) {
        super(config);
    }

    @Override
    public SsoIdentityProvider identityProvider() {
        return SsoIdentityProvider.GOOGLE;
    }

    @Override
    public SsoProtocol protocol() {
        return SsoProtocol.OIDC;
    }

    @Override
    protected OidcProviderConfig oidcConfig() {
        return config.getGoogle();
    }
}
