package com.sensorsdata.analytics.sso.api.microsoft;

import com.sensorsdata.analytics.sso.api.sso.AbstractSaml2SsoProvider;
import com.sensorsdata.analytics.sso.api.sso.Saml2ResponseValidator;
import com.sensorsdata.analytics.sso.api.sso.SsoIdentityProvider;
import com.sensorsdata.analytics.sso.config.SamlProviderConfig;
import com.sensorsdata.analytics.sso.config.SsoConfig;
import org.springframework.stereotype.Component;

/**
 * Microsoft Entra ID SAML2 SP-Initiated SSO。
 */
@Component
public class Saml2MicrosoftSsoProvider extends AbstractSaml2SsoProvider {
    public Saml2MicrosoftSsoProvider(
            SsoConfig config,
            Saml2ResponseValidator validator) {
        super(config, validator);
    }

    @Override
    public SsoIdentityProvider identityProvider() {
        return SsoIdentityProvider.MICROSOFT;
    }

    @Override
    protected SamlProviderConfig providerConfig() {
        return config.getMicrosoft();
    }
}
