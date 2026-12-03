package com.sensorsdata.analytics.sso.api.okta;

import com.sensorsdata.analytics.sso.api.sso.AbstractSaml2SsoProvider;
import com.sensorsdata.analytics.sso.api.sso.Saml2ResponseValidator;
import com.sensorsdata.analytics.sso.api.sso.SsoIdentityProvider;
import com.sensorsdata.analytics.sso.config.SamlProviderConfig;
import com.sensorsdata.analytics.sso.config.SsoConfig;
import org.springframework.stereotype.Component;

/**
 * Okta SAML2 SP-Initiated SSO。
 */
@Component
public class Saml2OktaSsoProvider extends AbstractSaml2SsoProvider {
    public Saml2OktaSsoProvider(
            SsoConfig config,
            Saml2ResponseValidator validator) {
        super(config, validator);
    }

    @Override
    public SsoIdentityProvider identityProvider() {
        return SsoIdentityProvider.OKTA;
    }

    @Override
    protected SamlProviderConfig providerConfig() {
        return config.getOkta();
    }
}
