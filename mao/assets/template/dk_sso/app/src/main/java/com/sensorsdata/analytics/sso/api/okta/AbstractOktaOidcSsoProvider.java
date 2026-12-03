package com.sensorsdata.analytics.sso.api.okta;

import com.sensorsdata.analytics.sso.api.sso.AbstractOidcSsoProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoIdentityProvider;
import com.sensorsdata.analytics.sso.config.OidcProviderConfig;
import com.sensorsdata.analytics.sso.config.SsoConfig;

/**
 * Okta OIDC 公共实现。
 */
abstract class AbstractOktaOidcSsoProvider extends AbstractOidcSsoProvider {
    protected AbstractOktaOidcSsoProvider(SsoConfig config) {
        super(config);
    }

    @Override
    public SsoIdentityProvider identityProvider() {
        return SsoIdentityProvider.OKTA;
    }

    @Override
    protected OidcProviderConfig oidcConfig() {
        return config.getOkta();
    }
}
