package com.sensorsdata.analytics.sso.api.microsoft;

import com.sensorsdata.analytics.sso.api.sso.SsoProtocol;
import com.sensorsdata.analytics.sso.config.SsoConfig;
import org.springframework.stereotype.Component;

/**
 * OpenID Connect 授权码模式，用户信息通过 OIDC UserInfo 获取。
 */
@Component
public class OidcMicrosoftSsoProvider extends AbstractMicrosoftOidcSsoProvider {
    public OidcMicrosoftSsoProvider(SsoConfig config) {
        super(config);
    }

    @Override
    public SsoProtocol protocol() {
        return SsoProtocol.OIDC;
    }
}
