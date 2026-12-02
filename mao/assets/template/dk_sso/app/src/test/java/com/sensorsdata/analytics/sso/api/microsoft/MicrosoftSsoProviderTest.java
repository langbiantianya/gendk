package com.sensorsdata.analytics.sso.api.microsoft;

import static org.assertj.core.api.Assertions.assertThat;

import com.sensorsdata.analytics.sso.api.sso.Saml2ResponseValidator;
import com.sensorsdata.analytics.sso.api.sso.SsoProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProviderRegistry;
import com.sensorsdata.analytics.sso.api.sso.SsoProtocol;
import com.sensorsdata.analytics.sso.api.sso.SamlAssertionReplayStore;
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

class MicrosoftSsoProviderTest {

    @Test
    void oidcAuthorizationUsesStandardScopeAndEncryptedRedirectState() throws Exception {
        SsoConfig config = config(SsoProtocol.OIDC);
        OidcMicrosoftSsoProvider provider = new OidcMicrosoftSsoProvider(config);

        SsoProvider.AuthorizationRedirect redirect =
                provider.createAuthorizationRequest(
                        "https://platform.example.com/oauth/callback", "code");

        assertThat(redirect.url()).isEqualTo(
                "https://login.microsoftonline.com/test-tenant/oauth2/v2.0/authorize");
        assertThat(redirect.parameters())
                .containsEntry("response_type", "code")
                .containsEntry("client_id", "client-id")
                .containsEntry("scope", "openid profile email");
        assertThat(AesUtil.decrypt(redirect.parameters().get("state")))
                .isEqualTo("https://platform.example.com/oauth/callback");
    }

    @Test
    void registrySelectsConfiguredOidcProvider() {
        SsoConfig config = config(SsoProtocol.OIDC);
        OidcMicrosoftSsoProvider oidc = new OidcMicrosoftSsoProvider(config);
        SsoProviderRegistry registry =
                new SsoProviderRegistry(config, List.of(oidc));

        assertThat(registry.current()).isSameAs(oidc);
        SsoProvider.AuthorizationRedirect redirect =
                registry.current().createAuthorizationRequest(
                        "https://platform.example.com/oauth/callback", "code");
        assertThat(redirect.parameters()).containsEntry("scope", "openid profile email");
    }

    @Test
    void samlAuthorizationBuildsSignedFlowStateAndAuthnRequest() throws Exception {
        SsoConfig config = config(SsoProtocol.SAML2);
        config.getMicrosoft().getSaml().setSsoUrl(
                "https://login.microsoftonline.com/test-tenant/saml2");
        config.getMicrosoft().getSaml().setEntityId(config.getCallback());

        @SuppressWarnings("unchecked")
        ObjectProvider<com.hazelcast.core.HazelcastInstance> provider = org.mockito.Mockito.mock(
                ObjectProvider.class);
        org.mockito.Mockito.when(provider.getIfAvailable()).thenReturn(null);
        SamlAssertionReplayStore replayStore = new SamlAssertionReplayStore(provider);
        Saml2MicrosoftSsoProvider saml =
                new Saml2MicrosoftSsoProvider(
                        config, new Saml2ResponseValidator(replayStore));

        SsoProvider.AuthorizationRedirect redirect = saml.createAuthorizationRequest(
                "https://platform.example.com/oauth/callback", "code");

        assertThat(redirect.url())
                .isEqualTo("https://login.microsoftonline.com/test-tenant/saml2");
        assertThat(decodeAuthnRequest(redirect.parameters().get("SAMLRequest")))
                .contains("AuthnRequest", config.getCallback(), "ProtocolBinding");
        String relayState = AesUtil.decrypt(redirect.parameters().get("RelayState"));
        assertThat(relayState)
                .startsWith("https://platform.example.com/oauth/callback\n_");
    }

    private static SsoConfig config(SsoProtocol protocol) {
        SsoConfig config = new SsoConfig();
        config.setProtocol(protocol);
        config.setCallback("https://sso.example.com/sso/login");
        config.getMicrosoft().getOidc().setBaseUrl(
                "https://login.microsoftonline.com/{tenant_id}/oauth2/v2.0");
        config.getMicrosoft().setTenantId("test-tenant");
        config.getMicrosoft().getOidc().setClientId("client-id");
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
