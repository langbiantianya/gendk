package com.sensorsdata.analytics.sso.api.sso;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class OidcTokenClaimsTest {

    @Test
    void enrichesMissingEmailFromIdTokenClaims() {
        OidcUserInfoResp user = new OidcUserInfoResp();
        user.setName("快快");

        OAuthTokenResponse token = new OAuthTokenResponse();
        token.setIdToken(jwt("""
                {
                  "name": "快快",
                  "preferred_username": "user@example.com"
                }
                """));

        OidcTokenClaims.enrich(user, token);

        assertThat(user.getEmail()).isEqualTo("user@example.com");
        assertThat(user.getPreferredUsername()).isEqualTo("user@example.com");
        assertThat(user.getName()).isEqualTo("快快");
    }

    @Test
    void enrichesMissingEmailFromAccessTokenClaims() {
        OidcUserInfoResp user = new OidcUserInfoResp();

        OAuthTokenResponse token = new OAuthTokenResponse();
        token.setAccessToken(jwt("""
                {
                  "upn": "user@example.com"
                }
                """));

        OidcTokenClaims.enrich(user, token);

        assertThat(user.getEmail()).isEqualTo("user@example.com");
    }

    private static String jwt(String payload) {
        return "header."
                + Base64.getUrlEncoder()
                        .withoutPadding()
                        .encodeToString(payload.getBytes(StandardCharsets.UTF_8))
                + ".signature";
    }
}
