package com.sensorsdata.analytics.sso.api.generic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sensorsdata.analytics.sso.api.sso.SsoIdentityProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProviderRegistry;
import com.sensorsdata.analytics.sso.api.sso.SsoProtocol;
import com.sensorsdata.analytics.sso.config.SsoConfig;
import com.sensorsdata.analytics.sso.util.AesUtil;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GenericSsoProviderTest {

    @Test
    void registrySelectsGenericOidcAndOAuth2ByProtocol() {
        SsoConfig config = config(SsoProtocol.OIDC);
        OAuth2GenericSsoProvider oauth2 = new OAuth2GenericSsoProvider(config);
        OidcGenericSsoProvider oidc = new OidcGenericSsoProvider(config);
        SsoProviderRegistry registry = new SsoProviderRegistry(config, List.of(oauth2, oidc));

        assertThat(registry.current().identityProvider()).isEqualTo(SsoIdentityProvider.GENERIC);
        assertThat(registry.current().protocol()).isEqualTo(SsoProtocol.OIDC);

        config.setProtocol(SsoProtocol.OAUTH2);
        assertThat(registry.current().identityProvider()).isEqualTo(SsoIdentityProvider.GENERIC);
        assertThat(registry.current().protocol()).isEqualTo(SsoProtocol.OAUTH2);
    }

    @Test
    void genericOidcUsesConfiguredEndpointsAndDefaultScope() throws Exception {
        SsoConfig config = config(SsoProtocol.OIDC);
        OidcGenericSsoProvider provider = new OidcGenericSsoProvider(config);

        SsoProvider.AuthorizationRedirect redirect = provider.createAuthorizationRequest(
                "https://platform.example.com/oauth/callback", "code");

        assertThat(redirect.url()).isEqualTo("https://idp.example.com/authorize");
        assertThat(redirect.parameters())
                .containsEntry("client_id", "generic-client")
                .containsEntry("response_type", "code")
                .containsEntry("redirect_uri", config.getCallback())
                .containsEntry("scope", "openid profile email")
                .doesNotContainKey("response_mode");
        assertThat(AesUtil.decrypt(redirect.parameters().get("state")))
                .isEqualTo("https://platform.example.com/oauth/callback");
    }

    @Test
    void genericOAuth2OmitsBlankScope() {
        SsoConfig config = config(SsoProtocol.OAUTH2);
        OAuth2GenericSsoProvider provider = new OAuth2GenericSsoProvider(config);

        SsoProvider.AuthorizationRedirect redirect = provider.createAuthorizationRequest(
                "https://platform.example.com/oauth/callback", null);

        assertThat(redirect.parameters())
                .containsEntry("response_type", "code")
                .doesNotContainKeys("scope", "response_mode");
    }

    @Test
    void mapsConfiguredNestedClaims() {
        SsoConfig.Generic config = new SsoConfig.Generic();
        config.setSubjectClaim("data.user.id");
        config.setUsernameClaim("data.user.login");
        config.setDisplayNameClaim("data.user.name");
        config.setEmailClaim("data.user.email");
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("id", 42);
        user.put("login", "alice");
        user.put("name", "Alice");
        user.put("email", "alice@example.com");
        Map<String, Object> result = GenericProfileMapper.toAttributes(
                Map.of("data", Map.of("user", user)), config);

        assertThat(result)
                .containsEntry("sub", "42")
                .containsEntry("username", "alice")
                .containsEntry("preferred_username", "alice")
                .containsEntry("user_cname", "Alice")
                .containsEntry("email", "alice@example.com");
    }

    @Test
    void fallsBackToStandardClaimsAndRequiresUsername() {
        SsoConfig.Generic config = new SsoConfig.Generic();
        Map<String, Object> result = GenericProfileMapper.toAttributes(
                Map.of("sub", "user-1", "email", "alice@example.com"), config);

        assertThat(result)
                .containsEntry("sub", "user-1")
                .containsEntry("username", "alice@example.com")
                .containsEntry("user_cname", "alice@example.com");
        assertThatThrownBy(() -> GenericProfileMapper.toAttributes(Map.of(), config))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("username_claim");
    }

    private static SsoConfig config(SsoProtocol protocol) {
        SsoConfig config = new SsoConfig();
        config.setProvider(SsoIdentityProvider.GENERIC);
        config.setProtocol(protocol);
        config.setCallback("https://sso.example.com/api/sso/login");
        config.getGeneric().setAuthorizationUrl("https://idp.example.com/authorize");
        config.getGeneric().setTokenUrl("https://idp.example.com/token");
        config.getGeneric().setUserInfoUrl("https://idp.example.com/userinfo");
        config.getGeneric().setClientId("generic-client");
        config.getGeneric().setClientSecret("generic-secret");
        return config;
    }
}
