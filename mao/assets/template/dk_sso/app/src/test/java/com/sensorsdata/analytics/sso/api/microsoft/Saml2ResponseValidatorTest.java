package com.sensorsdata.analytics.sso.api.microsoft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.sensorsdata.analytics.sso.api.sso.Saml2ResponseValidator;
import com.sensorsdata.analytics.sso.api.sso.SamlAssertionReplayStore;
import com.sensorsdata.analytics.sso.api.sso.SsoUserProfile;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.MGF1ParameterSpec;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;
import javax.xml.crypto.dsig.CanonicalizationMethod;
import javax.xml.crypto.dsig.DigestMethod;
import javax.xml.crypto.dsig.Reference;
import javax.xml.crypto.dsig.SignatureMethod;
import javax.xml.crypto.dsig.SignedInfo;
import javax.xml.crypto.dsig.Transform;
import javax.xml.crypto.dsig.XMLSignature;
import javax.xml.crypto.dsig.XMLSignatureFactory;
import javax.xml.crypto.dsig.dom.DOMSignContext;
import javax.xml.crypto.dsig.spec.C14NMethodParameterSpec;
import javax.xml.crypto.dsig.spec.TransformParameterSpec;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.ObjectProvider;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

class Saml2ResponseValidatorTest {
    private static final String ASSERTION_NS = "urn:oasis:names:tc:SAML:2.0:assertion";
    private static final String PROTOCOL_NS = "urn:oasis:names:tc:SAML:2.0:protocol";
    private static final String ACS = "https://sso.example.com/sso/login";
    private static final String ISSUER = "https://sts.windows.net/test-tenant/";
    private static final String AUDIENCE = ACS;

    @Test
    void validatesSignedAssertionAndRejectsReplay() throws Exception {
        String requestId = "_" + UUID.randomUUID().toString().replace("-", "");
        String response = Base64.getEncoder().encodeToString(
                createSignedSamlResponse(requestId));

        @SuppressWarnings("unchecked")
        ObjectProvider<com.hazelcast.core.HazelcastInstance> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        Saml2ResponseValidator validator =
                new Saml2ResponseValidator(new SamlAssertionReplayStore(provider));
        Saml2ResponseValidator.ValidationOptions options =
                new Saml2ResponseValidator.ValidationOptions(
                        ACS,
                        ISSUER,
                        AUDIENCE,
                        readResource("saml-test-cert.pem"),
                        requestId,
                        "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/name",
                        "http://schemas.microsoft.com/identity/claims/displayname",
                        120,
                        300);

        SsoUserProfile profile = validator.validate(response, options);
        assertThat(profile.username()).isEqualTo("alice@example.com");
        assertThat(profile.displayName()).isEqualTo("Alice");
        assertThat(profile.subject()).isEqualTo("subject-1");

        assertThatThrownBy(() -> validator.validate(response, options))
                .isInstanceOf(Saml2ResponseValidator.SamlValidationException.class)
                .hasMessageContaining("already been used");
    }

    @ParameterizedTest
    @ValueSource(strings = {"gcm-sha1", "cbc-sha1", "gcm-sha256"})
    void decryptsSignedAssertionFromEncryptedAssertion(String algorithm) throws Exception {
        String requestId = "_" + UUID.randomUUID().toString().replace("-", "");
        String response = Base64.getEncoder().encodeToString(
                createEncryptedSamlResponse(requestId, algorithm));

        @SuppressWarnings("unchecked")
        ObjectProvider<com.hazelcast.core.HazelcastInstance> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        Saml2ResponseValidator validator =
                new Saml2ResponseValidator(new SamlAssertionReplayStore(provider));
        String privateKey = readResource("saml-test-key.pem");
        if ("gcm-sha256".equals(algorithm)) {
            privateKey = privateKey.replace("\n", "\\n");
        }
        Saml2ResponseValidator.ValidationOptions options =
                validationOptions(requestId, true, privateKey);

        SsoUserProfile profile = validator.validate(response, options);

        assertThat(profile.username()).isEqualTo("alice@example.com");
        assertThat(profile.displayName()).isEqualTo("Alice");
        assertThat(profile.subject()).isEqualTo("subject-1");
    }

    @Test
    void rejectsEncryptedAssertionWhenDecryptionIsDisabled() throws Exception {
        String requestId = "_" + UUID.randomUUID().toString().replace("-", "");
        String response = Base64.getEncoder().encodeToString(
                createEncryptedSamlResponse(requestId, "gcm-sha1"));
        @SuppressWarnings("unchecked")
        ObjectProvider<com.hazelcast.core.HazelcastInstance> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        Saml2ResponseValidator validator =
                new Saml2ResponseValidator(new SamlAssertionReplayStore(provider));

        assertThatThrownBy(() -> validator.validate(
                response, validationOptions(requestId, false, null)))
                .isInstanceOf(Saml2ResponseValidator.SamlValidationException.class)
                .hasMessageContaining("encrypted assertion is not enabled");
    }

    @Test
    void requiresPrivateKeyWhenDecryptionIsEnabled() throws Exception {
        String requestId = "_" + UUID.randomUUID().toString().replace("-", "");
        String response = Base64.getEncoder().encodeToString(
                createEncryptedSamlResponse(requestId, "gcm-sha1"));
        @SuppressWarnings("unchecked")
        ObjectProvider<com.hazelcast.core.HazelcastInstance> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        Saml2ResponseValidator validator =
                new Saml2ResponseValidator(new SamlAssertionReplayStore(provider));

        assertThatThrownBy(() -> validator.validate(
                response, validationOptions(requestId, true, null)))
                .isInstanceOf(Saml2ResponseValidator.SamlValidationException.class)
                .hasMessageContaining("private key is missing");
    }

    private static byte[] createSignedSamlResponse(String requestId) throws Exception {
        String assertionId = "_" + UUID.randomUUID().toString().replace("-", "");
        String responseId = "_" + UUID.randomUUID().toString().replace("-", "");
        Instant now = Instant.now();
        String xml = """
                <samlp:Response xmlns:samlp="%s" xmlns:saml="%s"
                    ID="%s" Version="2.0" IssueInstant="%s"
                    Destination="%s" InResponseTo="%s">
                  <saml:Issuer>%s</saml:Issuer>
                  <samlp:Status>
                    <samlp:StatusCode Value="urn:oasis:names:tc:SAML:2.0:status:Success"/>
                  </samlp:Status>
                  <saml:Assertion ID="%s" Version="2.0" IssueInstant="%s">
                    <saml:Issuer>%s</saml:Issuer>
                    <saml:Subject>
                      <saml:NameID>alice@example.com</saml:NameID>
                      <saml:SubjectConfirmation Method="urn:oasis:names:tc:SAML:2.0:cm:bearer">
                        <saml:SubjectConfirmationData Recipient="%s" InResponseTo="%s" NotOnOrAfter="%s"/>
                      </saml:SubjectConfirmation>
                    </saml:Subject>
                    <saml:Conditions NotBefore="%s" NotOnOrAfter="%s">
                      <saml:AudienceRestriction>
                        <saml:Audience>%s</saml:Audience>
                      </saml:AudienceRestriction>
                    </saml:Conditions>
                    <saml:AttributeStatement>
                      <saml:Attribute Name="http://schemas.xmlsoap.org/ws/2005/05/identity/claims/name">
                        <saml:AttributeValue>alice@example.com</saml:AttributeValue>
                      </saml:Attribute>
                      <saml:Attribute Name="http://schemas.microsoft.com/identity/claims/displayname">
                        <saml:AttributeValue>Alice</saml:AttributeValue>
                      </saml:Attribute>
                      <saml:Attribute Name="http://schemas.xmlsoap.org/ws/2005/05/identity/claims/nameidentifier">
                        <saml:AttributeValue>subject-1</saml:AttributeValue>
                      </saml:Attribute>
                    </saml:AttributeStatement>
                  </saml:Assertion>
                </samlp:Response>
                """.formatted(
                PROTOCOL_NS,
                ASSERTION_NS,
                responseId,
                now,
                ACS,
                requestId,
                ISSUER,
                assertionId,
                now,
                ISSUER,
                ACS,
                requestId,
                now.plusSeconds(300),
                now.minusSeconds(5),
                now.plusSeconds(300),
                AUDIENCE);

        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        Document document = factory.newDocumentBuilder().parse(
                new java.io.ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        Element assertion = (Element) document.getElementsByTagNameNS(
                ASSERTION_NS, "Assertion").item(0);
        assertion.setIdAttribute("ID", true);

        PrivateKey privateKey = privateKey();
        XMLSignatureFactory signatureFactory = XMLSignatureFactory.getInstance("DOM");
        Reference reference = signatureFactory.newReference(
                "#" + assertionId,
                signatureFactory.newDigestMethod(DigestMethod.SHA256, null),
                List.of(signatureFactory.newTransform(
                        Transform.ENVELOPED, (TransformParameterSpec) null),
                        signatureFactory.newTransform(
                                CanonicalizationMethod.EXCLUSIVE,
                                (TransformParameterSpec) null)),
                null,
                null);
        SignedInfo signedInfo = signatureFactory.newSignedInfo(
                signatureFactory.newCanonicalizationMethod(
                        CanonicalizationMethod.EXCLUSIVE, (C14NMethodParameterSpec) null),
                signatureFactory.newSignatureMethod(SignatureMethod.RSA_SHA256, null),
                List.of(reference));
        XMLSignature signature = signatureFactory.newXMLSignature(
                signedInfo,
                null);
        signature.sign(new DOMSignContext(privateKey, assertion));

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        TransformerFactory.newInstance().newTransformer().transform(
                new DOMSource(document), new StreamResult(output));
        return output.toByteArray();
    }

    private static PrivateKey privateKey() throws Exception {
        String pem = readResource("saml-test-key.pem")
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        return KeyFactory.getInstance("RSA").generatePrivate(
                new PKCS8EncodedKeySpec(Base64.getDecoder().decode(pem)));
    }

    private static Saml2ResponseValidator.ValidationOptions validationOptions(
            String requestId, boolean decrypt, String privateKey) {
        return new Saml2ResponseValidator.ValidationOptions(
                ACS,
                ISSUER,
                AUDIENCE,
                readResource("saml-test-cert.pem"),
                requestId,
                "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/name",
                "http://schemas.microsoft.com/identity/claims/displayname",
                120,
                300,
                decrypt,
                privateKey);
    }

    private static byte[] createEncryptedSamlResponse(
            String requestId, String algorithm) throws Exception {
        byte[] signedResponse = createSignedSamlResponse(requestId);
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        Document document = factory.newDocumentBuilder()
                .parse(new java.io.ByteArrayInputStream(signedResponse));
        Element response = document.getDocumentElement();
        Element assertion = (Element) document.getElementsByTagNameNS(
                ASSERTION_NS, "Assertion").item(0);
        byte[] assertionXml = serialize(assertion);
        document.getDocumentElement().removeChild(assertion);

        byte[] contentKey = new byte[32];
        new SecureRandom().nextBytes(contentKey);
        byte[] encryptedAssertion = encryptCipherValue(
                assertionXml, contentKey, algorithm);
        boolean gcm = algorithm.startsWith("gcm");
        byte[] encryptedKey = encryptKey(contentKey, algorithm.endsWith("sha256"));
        String encryptionAlgorithm = gcm
                ? "http://www.w3.org/2009/xmlenc11#aes256-gcm"
                : "http://www.w3.org/2001/04/xmlenc#aes256-cbc";
        String keyEncryptionAlgorithm = algorithm.endsWith("sha256")
                ? "http://www.w3.org/2009/xmlenc11#rsa-oaep"
                : "http://www.w3.org/2001/04/xmlenc#rsa-oaep-mgf1p";
        String oaepParameters = algorithm.endsWith("sha256")
                ? """
                    <ds:DigestMethod
                        Algorithm="http://www.w3.org/2001/04/xmlenc#sha256"/>
                    <xenc11:MGF
                        Algorithm="http://www.w3.org/2009/xmlenc11#mgf1sha256"/>
                  """
                : "";
        String wrapper = """
                <root xmlns:saml="%s" xmlns:xenc="http://www.w3.org/2001/04/xmlenc#"
                    xmlns:xenc11="http://www.w3.org/2009/xmlenc11#"
                    xmlns:ds="http://www.w3.org/2000/09/xmldsig#">
                  <saml:EncryptedAssertion>
                    <xenc:EncryptedData Type="http://www.w3.org/2001/04/xmlenc#Element">
                      <xenc:EncryptionMethod Algorithm="%s"/>
                      <ds:KeyInfo>
                        <xenc:EncryptedKey>
                          <xenc:EncryptionMethod Algorithm="%s">
                            %s
                          </xenc:EncryptionMethod>
                          <xenc:CipherData>
                            <xenc:CipherValue>%s</xenc:CipherValue>
                          </xenc:CipherData>
                        </xenc:EncryptedKey>
                      </ds:KeyInfo>
                      <xenc:CipherData>
                        <xenc:CipherValue>%s</xenc:CipherValue>
                      </xenc:CipherData>
                    </xenc:EncryptedData>
                  </saml:EncryptedAssertion>
                </root>
                """.formatted(
                ASSERTION_NS,
                encryptionAlgorithm,
                keyEncryptionAlgorithm,
                oaepParameters,
                Base64.getEncoder().encodeToString(encryptedKey),
                Base64.getEncoder().encodeToString(encryptedAssertion));
        Document wrapperDocument = factory.newDocumentBuilder().parse(
                new java.io.ByteArrayInputStream(wrapper.getBytes(StandardCharsets.UTF_8)));
        response.appendChild(document.importNode(
                wrapperDocument.getElementsByTagNameNS(
                        ASSERTION_NS, "EncryptedAssertion").item(0),
                true));
        return serialize(document);
    }

    private static byte[] encryptCipherValue(
            byte[] value, byte[] key, String algorithm) throws Exception {
        boolean gcm = algorithm.startsWith("gcm");
        Cipher cipher = Cipher.getInstance(
                gcm ? "AES/GCM/NoPadding" : "AES/CBC/PKCS5Padding");
        byte[] iv = new byte[gcm ? 12 : 16];
        new SecureRandom().nextBytes(iv);
        if (gcm) {
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(128, iv));
        } else {
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new IvParameterSpec(iv));
        }
        byte[] encrypted = cipher.doFinal(value);
        byte[] result = new byte[iv.length + encrypted.length];
        System.arraycopy(iv, 0, result, 0, iv.length);
        System.arraycopy(encrypted, 0, result, iv.length, encrypted.length);
        return result;
    }

    private static byte[] encryptKey(byte[] key, boolean sha256) throws Exception {
        Cipher cipher = Cipher.getInstance("RSA/ECB/OAEPPadding");
        MGF1ParameterSpec digest = sha256
                ? MGF1ParameterSpec.SHA256
                : MGF1ParameterSpec.SHA1;
        cipher.init(
                Cipher.ENCRYPT_MODE,
                certificate().getPublicKey(),
                new OAEPParameterSpec(
                        digest.getDigestAlgorithm(),
                        "MGF1",
                        digest,
                        PSource.PSpecified.DEFAULT));
        return cipher.doFinal(key);
    }

    private static X509Certificate certificate() throws Exception {
        byte[] certificate = Base64.getMimeDecoder().decode(
                readResource("saml-test-cert.pem")
                        .replace("-----BEGIN CERTIFICATE-----", "")
                        .replace("-----END CERTIFICATE-----", "")
                        .replaceAll("\\s", ""));
        return (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new java.io.ByteArrayInputStream(certificate));
    }

    private static byte[] serialize(org.w3c.dom.Node node) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        TransformerFactory.newInstance().newTransformer().transform(
                new DOMSource(node), new StreamResult(output));
        return output.toByteArray();
    }

    private static String readResource(String name) {
        try (var stream = Saml2ResponseValidatorTest.class.getClassLoader()
                .getResourceAsStream(name)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
