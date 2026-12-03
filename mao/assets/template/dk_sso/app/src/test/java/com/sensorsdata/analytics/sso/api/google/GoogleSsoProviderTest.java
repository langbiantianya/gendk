package com.sensorsdata.analytics.sso.api.google;

import static org.assertj.core.api.Assertions.assertThat;

import com.sensorsdata.analytics.sso.api.sso.OidcProfileMapper;
import com.sensorsdata.analytics.sso.api.sso.OidcUserInfoResp;
import com.sensorsdata.analytics.sso.api.sso.SsoIdentityProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProviderRegistry;
import com.sensorsdata.analytics.sso.api.sso.SsoProtocol;
import com.sensorsdata.analytics.sso.config.SsoConfig;
import com.sensorsdata.analytics.sso.util.AesUtil;
import java.util.List;
import org.junit.jupiter.api.Test;

class GoogleSsoProviderTest {

    @Test
    void registrySelectsGoogleAndBuildsStandardOidcRequest() throws Exception {
        SsoConfig config = config();
        OidcGoogleSsoProvider provider = new OidcGoogleSsoProvider(config);
        SsoProviderRegistry registry = new SsoProviderRegistry(config, List.of(provider));

        SsoProvider.AuthorizationRedirect redirect = registry.current()
                .createAuthorizationRequest(
                        "https://platform.example.com/oauth/callback", "code");

        assertThat(registry.current().identityProvider())
                .isEqualTo(SsoIdentityProvider.GOOGLE);
        assertThat(registry.current().protocol()).isEqualTo(SsoProtocol.OIDC);
        assertThat(redirect.url())
                .isEqualTo("https://accounts.google.com/o/oauth2/v2/auth");
        assertThat(redirect.parameters())
                .containsEntry("client_id", "google-client")
                .containsEntry("response_type", "code")
                .containsEntry("redirect_uri", config.getCallback())
                .containsEntry("scope", "openid profile email");
        assertThat(AesUtil.decrypt(redirect.parameters().get("state")))
                .isEqualTo("https://platform.example.com/oauth/callback");
    }

    @Test
    void mapsGoogleEmailToSensorsUsername() {
        OidcUserInfoResp user = new OidcUserInfoResp();
        user.setSub("google-subject");
        user.setName("Alice");
        user.setEmail("alice@example.com");

        assertThat(OidcProfileMapper.toAttributes(user))
                .containsEntry("sub", "google-subject")
                .containsEntry("username", "alice@example.com")
                .containsEntry("user_cname", "Alice")
                .containsEntry("email", "alice@example.com");
    }

    private static SsoConfig config() {
        SsoConfig config = new SsoConfig();
        config.setProvider(SsoIdentityProvider.GOOGLE);
        config.setProtocol(SsoProtocol.OIDC);
        config.setCallback("https://sso.example.com/api/sso/login");
        config.getGoogle().getOidc().setClientId("google-client");
        config.getGoogle().getOidc().setClientSecret("google-secret");
        return config;
    }
}
