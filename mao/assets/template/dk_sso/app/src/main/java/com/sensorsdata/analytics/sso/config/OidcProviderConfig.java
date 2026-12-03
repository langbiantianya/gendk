package com.sensorsdata.analytics.sso.config;

/**
 * Microsoft、Okta、Google 等标准 OIDC 提供商共享的配置契约。
 */
public interface OidcProviderConfig {

    SsoConfig.Oidc oidc();

    String resolveBaseUrl();

    default String resolveAuthorizationUrl() {
        return resolveBaseUrl() + "/authorize";
    }

    default String resolveTokenUrl() {
        return resolveBaseUrl() + "/token";
    }

    String resolveScope();

    String resolveUserInfoUrl();
}
