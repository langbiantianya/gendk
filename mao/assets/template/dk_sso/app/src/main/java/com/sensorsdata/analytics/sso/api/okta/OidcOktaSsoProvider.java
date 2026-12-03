package com.sensorsdata.analytics.sso.api.okta;

import com.sensorsdata.analytics.sso.api.sso.SsoProtocol;
import com.sensorsdata.analytics.sso.config.SsoConfig;
import org.springframework.stereotype.Component;

/**
 * Okta OpenID Connect 授权码模式。
 */
@Component
public class OidcOktaSsoProvider extends AbstractOktaOidcSsoProvider {
    public OidcOktaSsoProvider(SsoConfig config) {
        super(config);
    }

    @Override
    public SsoProtocol protocol() {
        return SsoProtocol.OIDC;
    }
}
