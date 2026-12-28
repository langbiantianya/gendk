package com.sensorsdata.analytics.sso.api.generic;

import com.sensorsdata.analytics.sso.api.sso.SsoProtocol;
import com.sensorsdata.analytics.sso.config.SsoConfig;
import org.springframework.stereotype.Component;

/**
 * 通用 OAuth2 授权码登录。
 */
@Component
public class OAuth2GenericSsoProvider extends AbstractGenericSsoProvider {
    public OAuth2GenericSsoProvider(SsoConfig config) {
        super(config);
    }

    @Override
    public SsoProtocol protocol() {
        return SsoProtocol.OAUTH2;
    }
}
