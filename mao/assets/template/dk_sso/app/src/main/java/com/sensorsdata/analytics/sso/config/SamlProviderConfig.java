package com.sensorsdata.analytics.sso.config;

/**
 * Microsoft、Okta 等 SAML2 提供商共享的配置契约。
 */
public interface SamlProviderConfig {

    SsoConfig.Saml saml();

    String resolveSsoUrl();

    String resolveIdentityProviderEntityId();
}
