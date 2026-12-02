package com.sensorsdata.analytics.sso.api.microsoft;

import com.sensorsdata.analytics.sso.api.sso.AbstractOidcSsoProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoIdentityProvider;
import com.sensorsdata.analytics.sso.config.OidcProviderConfig;
import com.sensorsdata.analytics.sso.config.SsoConfig;

/**
 * Microsoft OIDC 公共实现。
 */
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
}
