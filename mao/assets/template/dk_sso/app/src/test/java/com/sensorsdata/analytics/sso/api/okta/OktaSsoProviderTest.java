package com.sensorsdata.analytics.sso.api.okta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.hazelcast.core.HazelcastInstance;
import com.sensorsdata.analytics.sso.api.microsoft.OidcMicrosoftSsoProvider;
import com.sensorsdata.analytics.sso.api.sso.SamlAssertionReplayStore;
import com.sensorsdata.analytics.sso.api.sso.Saml2ResponseValidator;
import com.sensorsdata.analytics.sso.api.sso.SsoIdentityProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProviderRegistry;
import com.sensorsdata.analytics.sso.api.sso.SsoProtocol;
import com.sensorsdata.analytics.sso.config.SsoConfig;
import com.sensorsdata.analytics.sso.util.AesUtil;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

class OktaSsoProviderTest {

    @Test
    void registrySelectsOktaOidcProvider() {
        SsoConfig config = config(SsoProtocol.OIDC);
        OidcMicrosoftSsoProvider microsoft = new OidcMicrosoftSsoProvider(config);
        OidcOktaSsoProvider okta = new OidcOktaSsoProvider(config);
        SsoProviderRegistry registry =
                new SsoProviderRegistry(config, List.of(microsoft, okta));

        SsoProvider selected = registry.current();
        assertThat(selected.identityProvider()).isEqualTo(SsoIdentityProvider.OKTA);
        assertThat(selected.protocol()).isEqualTo(SsoProtocol.OIDC);

        SsoProvider.AuthorizationRedirect redirect = selected.createAuthorizationRequest(
                "https://platform.example.com/oauth/callback", "code");
        assertThat(redirect.url()).isEqualTo(
                "https://trial-1509265.okta.com/oauth2/default/v1/authorize");
        assertThat(redirect.parameters())
                .containsEntry("client_id", "okta-client")
                .containsEntry("scope", "openid profile email");
    }

    @Test
    void oktaSamlAuthorizationUsesConfiguredSsoUrl() throws Exception {
        SsoConfig config = config(SsoProtocol.SAML2);
        config.setCallback("https://sso.example.com/sso/login");
        config.getOkta().getSaml().setSsoUrl(
                "https://trial-1509265.okta.com/app/okta-sso/sso/saml");
        config.getOkta().getSaml().setIdentityProviderEntityId("http://www.okta.com/test");

        @SuppressWarnings("unchecked")
        ObjectProvider<HazelcastInstance> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        SamlAssertionReplayStore replayStore = new SamlAssertionReplayStore(provider);
        Saml2OktaSsoProvider saml = new Saml2OktaSsoProvider(
                config, new Saml2ResponseValidator(replayStore));

        SsoProvider.AuthorizationRedirect redirect = saml.createAuthorizationRequest(
                "https://platform.example.com/oauth/callback", "code");

        assertThat(redirect.url())
                .isEqualTo("https://trial-1509265.okta.com/app/okta-sso/sso/saml");
        assertThat(decodeAuthnRequest(redirect.parameters().get("SAMLRequest")))
                .contains("AuthnRequest", "https://sso.example.com/sso/login");
        assertThat(AesUtil.decrypt(redirect.parameters().get("RelayState")))
                .startsWith("https://platform.example.com/oauth/callback\n_");
    }

    private static SsoConfig config(SsoProtocol protocol) {
        SsoConfig config = new SsoConfig();
        config.setProvider(SsoIdentityProvider.OKTA);
        config.setProtocol(protocol);
        config.setCallback("https://sso.example.com/sso/login");
        config.getOkta().setOrgUrl("https://trial-1509265.okta.com");
        config.getOkta().getOidc().setClientId("okta-client");
        config.getOkta().getOidc().setClientSecret("okta-secret");
        return config;
    }

    private static String decodeAuthnRequest(String encoded) throws Exception {
        byte[] compressed = Base64.getDecoder().decode(encoded);
        try (InflaterInputStream inflater = new InflaterInputStream(
                new ByteArrayInputStream(compressed), new Inflater(true))) {
            return new String(inflater.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
