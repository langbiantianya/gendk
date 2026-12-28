package com.sensorsdata.analytics.sso.api.generic;

import com.sensorsdata.analytics.sso.api.sso.SsoProtocol;
import com.sensorsdata.analytics.sso.config.SsoConfig;
import org.springframework.stereotype.Component;

/**
 * 通用 OIDC 授权码登录。
 */
@Component
public class OidcGenericSsoProvider extends AbstractGenericSsoProvider {
    public OidcGenericSsoProvider(SsoConfig config) {
        super(config);
    }

    @Override
    public SsoProtocol protocol() {
        return SsoProtocol.OIDC;
    }
}
