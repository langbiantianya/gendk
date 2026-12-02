package com.sensorsdata.analytics.sso.api.sso;

import com.sensorsdata.analytics.sso.config.SsoConfig;
import com.sensorsdata.analytics.sso.config.SamlProviderConfig;
import com.sensorsdata.analytics.sso.util.AesUtil;
import com.sensorsdata.analytics.sso.utils.SsoLogUtils;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

/**
 * 各身份提供商共用的 SAML2 SP-Initiated 流程。
 */
@Slf4j
public abstract class AbstractSaml2SsoProvider implements SsoProvider {
    private static final String HTTP_POST_BINDING =
            "urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST";
    private static final String RELAY_STATE_SEPARATOR = "\n";

    protected final SsoConfig config;
    protected final Saml2ResponseValidator validator;

    protected AbstractSaml2SsoProvider(
            SsoConfig config,
            Saml2ResponseValidator validator) {
        this.config = config;
        this.validator = validator;
    }

    protected abstract SamlProviderConfig providerConfig();

    @Override
    public SsoProtocol protocol() {
        return SsoProtocol.SAML2;
    }

    @Override
    public AuthorizationRedirect createAuthorizationRequest(
            String redirectUri, String responseType) {
        if (StringUtils.isBlank(redirectUri)) {
            throw new IllegalArgumentException("redirect_uri is required");
        }
        String acsUrl = requireAcsUrl();
        String requestId = "_" + UUID.randomUUID().toString().replace("-", "");
        String authnRequest = buildAuthnRequest(requestId, acsUrl);
        log.info("SAML_AUTHORIZE_REQUEST_START provider={}, acs={}, ssoEndpoint={}, requestId={}",
                identityProvider(),
                SsoLogUtils.safeUri(acsUrl),
                SsoLogUtils.safeUri(resolveSsoUrl()),
                requestId);

        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put("SAMLRequest", deflateAndEncode(authnRequest));
        try {
            parameters.put("RelayState",
                    AesUtil.encrypt(redirectUri + RELAY_STATE_SEPARATOR + requestId));
        } catch (Exception e) {
            throw new IllegalStateException("failed to encrypt SAML RelayState", e);
        }
        log.info("SAML_AUTHORIZE_REQUEST_SUCCESS provider={}, requestId={}, samlRequestBytes={}",
                identityProvider(), requestId,
                parameters.get("SAMLRequest").length());
        return new AuthorizationRedirect(resolveSsoUrl(), parameters);
    }

    @Override
    public AuthenticationResult authenticateCallback(CallbackRequest request) {
        log.info("SAML_CALLBACK_START provider={}, samlResponsePresent={}, relayStatePresent={}, samlResponseLength={}",
                identityProvider(),
                StringUtils.isNotBlank(request.samlResponse()),
                StringUtils.isNotBlank(request.relayState()),
                StringUtils.length(request.samlResponse()));
        try {
            ValidatedCallback callback = validateCallback(request);
            log.info("SAML_CALLBACK_SUCCESS provider={}, username={}",
                    identityProvider(),
                    SsoLogUtils.maskUsername(callback.profile().username()));
            return new AuthenticationResult(callback.profile(), callback.redirectUri());
        } catch (RuntimeException e) {
            log.error("SAML_CALLBACK_FAILED provider={}", identityProvider(), e);
            throw e;
        }
    }

    private ValidatedCallback validateCallback(CallbackRequest request) {
        RelayState relayState = decryptRelayState(request.relayState());
        log.info("SAML_RELAY_STATE_DECRYPTED provider={}, requestId={}",
                identityProvider(), relayState.requestId());
        if (StringUtils.isNotBlank(request.error())) {
            throw new IllegalArgumentException(
                    "identity provider returned an error: " + request.error());
        }

        SsoConfig.Saml saml = saml();
        Saml2ResponseValidator.ValidationOptions options =
                new Saml2ResponseValidator.ValidationOptions(
                        requireAcsUrl(),
                        resolveIdentityProviderEntityId(),
                        resolveAudience(),
                        saml.getCertificate(),
                        relayState.requestId(),
                        saml.getUsernameAttribute(),
                        saml.getDisplayNameAttribute(),
                        Math.max(0, saml.getClockSkewSeconds()),
                        Math.max(60, saml.getReplayTtlSeconds()),
                        saml.isDecryptEncryptedAssertion(),
                        saml.getDecryptionPrivateKey());
        log.info("SAML_RESPONSE_VALIDATION_START provider={}, requestId={}, decryptEncryptedAssertion={}",
                identityProvider(),
                relayState.requestId(),
                saml.isDecryptEncryptedAssertion());
        SsoUserProfile profile = validator.validate(request.samlResponse(), options);
        log.info("SAML_RESPONSE_VALIDATION_SUCCESS provider={}, requestId={}",
                identityProvider(), relayState.requestId());
        return new ValidatedCallback(profile, relayState.redirectUri());
    }

    @Override
    public OAuthTokenResponse exchangeCode(TokenExchangeRequest request) {
        throw new UnsupportedOperationException("SAML2 does not use OAuth authorization codes");
    }

    @Override
    public Map<String, Object> loadUserInfo(String accessToken) {
        throw new UnsupportedOperationException("SAML2 does not issue access tokens");
    }

    private String buildAuthnRequest(String requestId, String acsUrl) {
        String destination = resolveSsoUrl();
        String entityId = resolveSpEntityId();
        return """
                <samlp:AuthnRequest
                    xmlns:samlp="urn:oasis:names:tc:SAML:2.0:protocol"
                    xmlns:saml="urn:oasis:names:tc:SAML:2.0:assertion"
                    ID="%s"
                    Version="2.0"
                    IssueInstant="%s"
                    Destination="%s"
                    ProtocolBinding="%s"
                    AssertionConsumerServiceURL="%s">
                  <saml:Issuer>%s</saml:Issuer>
                  <samlp:NameIDPolicy Format="urn:oasis:names:tc:SAML:2.0:nameid-format:unspecified"
                      AllowCreate="true"/>
                </samlp:AuthnRequest>
                """.formatted(
                escape(requestId),
                Instant.now(),
                escape(destination),
                HTTP_POST_BINDING,
                escape(acsUrl),
                escape(entityId));
    }

    protected String requireAcsUrl() {
        if (StringUtils.isBlank(config.getCallback())) {
            throw new IllegalStateException("sso.callback is required for SAML2");
        }
        return config.getCallback();
    }

    protected SsoConfig.Saml saml() {
        return providerConfig().saml();
    }

    private String resolveSsoUrl() {
        return providerConfig().resolveSsoUrl();
    }

    private String resolveIdentityProviderEntityId() {
        return providerConfig().resolveIdentityProviderEntityId();
    }

    protected String resolveSpEntityId() {
        return StringUtils.defaultIfBlank(saml().getEntityId(), requireAcsUrl());
    }

    protected String resolveAudience() {
        return StringUtils.defaultIfBlank(saml().getAudience(), resolveSpEntityId());
    }

    private static String deflateAndEncode(String xml) {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            try (DeflaterOutputStream deflater = new DeflaterOutputStream(
                    output, new Deflater(Deflater.DEFAULT_COMPRESSION, true))) {
                deflater.write(xml.getBytes(StandardCharsets.UTF_8));
            }
            return Base64.getEncoder().encodeToString(output.toByteArray());
        } catch (Exception e) {
            throw new IllegalStateException("failed to create SAMLRequest", e);
        }
    }

    private static RelayState decryptRelayState(String relayState) {
        if (StringUtils.isBlank(relayState)) {
            throw new IllegalArgumentException("SAML RelayState is missing");
        }
        try {
            String value = AesUtil.decrypt(relayState);
            int separator = value.lastIndexOf(RELAY_STATE_SEPARATOR);
            if (separator <= 0 || separator == value.length() - 1) {
                throw new IllegalArgumentException("SAML RelayState is invalid");
            }
            return new RelayState(
                    value.substring(0, separator),
                    value.substring(separator + RELAY_STATE_SEPARATOR.length()));
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("invalid SAML RelayState", e);
        }
    }

    private static String escape(String value) {
        return StringUtils.defaultString(value)
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    private record RelayState(String redirectUri, String requestId) {
    }

    private record ValidatedCallback(SsoUserProfile profile, String redirectUri) {
    }
}
