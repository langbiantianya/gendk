package com.sensorsdata.analytics.sso.api.sso;

import java.io.ByteArrayInputStream;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import javax.xml.XMLConstants;
import javax.xml.crypto.dsig.Reference;
import javax.xml.crypto.dsig.XMLSignature;
import javax.xml.crypto.dsig.XMLSignatureFactory;
import javax.xml.crypto.dsig.dom.DOMValidateContext;
import javax.xml.parsers.DocumentBuilderFactory;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.springframework.stereotype.Component;

/**
 * 校验并解析 SAML2 Response。
 */
@Component
@Slf4j
public class Saml2ResponseValidator {
    static final String ASSERTION_NS = "urn:oasis:names:tc:SAML:2.0:assertion";
    static final String PROTOCOL_NS = "urn:oasis:names:tc:SAML:2.0:protocol";
    static final String DSIG_NS = XMLSignature.XMLNS;
    private static final int MAX_RESPONSE_BYTES = 2 * 1024 * 1024;
    private static final Set<String> ALLOWED_SIGNATURE_ALGORITHMS = Set.of(
            "http://www.w3.org/2001/04/xmldsig-more#rsa-sha256",
            "http://www.w3.org/2001/04/xmldsig-more#rsa-sha384",
            "http://www.w3.org/2001/04/xmldsig-more#rsa-sha512");
    private static final Set<String> ALLOWED_DIGEST_ALGORITHMS = Set.of(
            "http://www.w3.org/2001/04/xmlenc#sha256",
            "http://www.w3.org/2001/04/xmldsig-more#sha384",
            "http://www.w3.org/2001/04/xmlenc#sha512");

    private final SamlAssertionReplayStore replayStore;

    public Saml2ResponseValidator(SamlAssertionReplayStore replayStore) {
        this.replayStore = replayStore;
    }

    public SsoUserProfile validate(String encodedResponse, ValidationOptions options) {
        log.info("SAML_VALIDATE_START responseLength={}, encryptedAssertionEnabled={}",
                StringUtils.length(encodedResponse),
                options != null && options.decryptEncryptedAssertion());
        if (StringUtils.isBlank(encodedResponse)) {
            throw new SamlValidationException("SAMLResponse is missing");
        }
        if (encodedResponse.length() > MAX_RESPONSE_BYTES * 2) {
            throw new SamlValidationException("SAMLResponse is too large");
        }

        byte[] xml;
        try {
            xml = Base64.getMimeDecoder().decode(encodedResponse);
        } catch (IllegalArgumentException e) {
            throw new SamlValidationException("SAMLResponse is not valid Base64", e);
        }
        if (xml.length > MAX_RESPONSE_BYTES) {
            throw new SamlValidationException("SAMLResponse is too large");
        }

        Document document = parse(xml);
        log.info("SAML_VALIDATE_PARSED responseBytes={}", xml.length);
        Element response = document.getDocumentElement();
        requireElement(response, PROTOCOL_NS, "Response");

        X509Certificate certificate = certificate(options.certificate());
        boolean validSignature = validateSignature(response, certificate);
        Element assertion = resolveAssertion(response, options);
        if (!validSignature) {
            validSignature = validateSignature(assertion, certificate);
        }
        if (!validSignature) {
            throw new SamlValidationException("SAMLResponse or Assertion signature is invalid");
        }
        log.info("SAML_VALIDATE_SIGNATURE_SUCCESS");

        validateStatus(response);
        log.info("SAML_VALIDATE_STATUS_SUCCESS");
        validateReference(response, assertion, options);
        log.info("SAML_VALIDATE_REFERENCE_SUCCESS");
        validateConditions(assertion, options);
        validateSubjectConfirmation(assertion, options);
        log.info("SAML_VALIDATE_CONDITIONS_SUCCESS");
        validateAudience(assertion, options.audience());
        log.info("SAML_VALIDATE_AUDIENCE_SUCCESS");

        String assertionId = requiredAttribute(assertion, "ID", "Assertion ID is missing");
        if (!replayStore.markAssertionUsed(assertionId, Math.max(
                options.replayTtlSeconds(), options.clockSkewSeconds() + 60))) {
            throw new SamlValidationException("SAML assertion has already been used");
        }
        log.info("SAML_VALIDATE_REPLAY_SUCCESS assertionId={}", assertionId);

        String nameId = text(singleDirectPath(assertion, ASSERTION_NS, "Subject",
                ASSERTION_NS, "NameID"));
        String username = attributeValue(assertion, options.usernameAttribute());
        if (StringUtils.isBlank(username)) {
            username = nameId;
        }
        String email = attributeValue(assertion,
                "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/emailaddress");
        if (StringUtils.isBlank(email)) {
            email = attributeValue(assertion,
                    "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/name");
        }
        if (StringUtils.isBlank(username)) {
            throw new SamlValidationException("SAML user name claim is missing");
        }
        String displayName = StringUtils.defaultIfBlank(
                attributeValue(assertion, options.displayNameAttribute()),
                attributeValue(assertion, "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/name"));
        String subject = attributeValue(assertion,
                "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/nameidentifier");
        log.info("SAML_VALIDATE_SUCCESS username={}",
                com.sensorsdata.analytics.sso.utils.SsoLogUtils.maskUsername(username));
        return new SsoUserProfile(
                StringUtils.defaultIfBlank(subject, nameId),
                username,
                StringUtils.defaultIfBlank(displayName, username),
                email);
    }

    private static Element resolveAssertion(
            Element response, ValidationOptions options) {
        List<Element> assertions =
                directChildren(response, ASSERTION_NS, "Assertion");
        List<Element> encryptedAssertions =
                directChildren(response, ASSERTION_NS, "EncryptedAssertion");
        if (assertions.size() == 1 && encryptedAssertions.isEmpty()) {
            return assertions.get(0);
        }
        if (assertions.isEmpty() && encryptedAssertions.size() == 1) {
            if (!options.decryptEncryptedAssertion()) {
                throw new SamlValidationException(
                        "SAML encrypted assertion is not enabled");
            }
            Element decrypted = Saml2EncryptedAssertionDecryptor.decrypt(
                    response.getOwnerDocument(),
                    encryptedAssertions.get(0),
                    options.decryptionPrivateKey());
            response.replaceChild(decrypted, encryptedAssertions.get(0));
            return decrypted;
        }
        throw new SamlValidationException(
                "expected exactly one Assertion or EncryptedAssertion element");
    }

    private static Document parse(byte[] xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            return factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
        } catch (Exception e) {
            throw new SamlValidationException("failed to parse SAMLResponse", e);
        }
    }

    private static X509Certificate certificate(String value) {
        if (StringUtils.isBlank(value)) {
            throw new SamlValidationException("SAML signing certificate is required");
        }
        String pem = value
                .replace("-----BEGIN CERTIFICATE-----", "")
                .replace("-----END CERTIFICATE-----", "")
                .replaceAll("\\s", "");
        try {
            X509Certificate certificate = (X509Certificate) CertificateFactory.getInstance("X.509")
                    .generateCertificate(new ByteArrayInputStream(Base64.getDecoder().decode(pem)));
            certificate.checkValidity();
            return certificate;
        } catch (Exception e) {
            throw new SamlValidationException("invalid SAML signing certificate", e);
        }
    }

    private static boolean validateSignature(Element signedElement, X509Certificate certificate) {
        List<Element> signatures = directChildren(signedElement, DSIG_NS, "Signature");
        if (signatures.isEmpty()) {
            return false;
        }
        if (signatures.size() != 1) {
            throw new SamlValidationException("multiple XML signatures are not allowed");
        }
        try {
            XMLSignatureFactory factory = XMLSignatureFactory.getInstance("DOM");
            String elementId = signedElement.getAttribute("ID");
            ensureUniqueId(signedElement, elementId);
            DOMValidateContext context = new DOMValidateContext(
                    certificate.getPublicKey(), signatures.get(0));
            context.setProperty("javax.xml.crypto.dsig.cacheReference", Boolean.TRUE);
            XMLSignature signature = factory.unmarshalXMLSignature(context);
            List<Reference> references = signature.getSignedInfo().getReferences();
            if (references.size() != 1) {
                throw new SamlValidationException("SAML signature must contain exactly one reference");
            }
            Reference reference = references.get(0);
            String referenceUri = StringUtils.defaultString(reference.getURI());
            if (!referenceUri.isEmpty() && !referenceUri.equals("#" + elementId)) {
                throw new SamlValidationException("SAML signature references an unexpected element");
            }
            if (!ALLOWED_SIGNATURE_ALGORITHMS.contains(
                    signature.getSignedInfo().getSignatureMethod().getAlgorithm())) {
                throw new SamlValidationException("unsupported SAML signature algorithm");
            }
            if (!ALLOWED_DIGEST_ALGORITHMS.contains(reference.getDigestMethod().getAlgorithm())) {
                throw new SamlValidationException("unsupported SAML digest algorithm");
            }
            boolean valid = signature.validate(context);
            if (!valid) {
                boolean signatureValid = signature.getSignatureValue().validate(context);
                boolean referenceValid = reference.validate(context);
                throw new SamlValidationException(
                        "failed to validate SAML signature"
                                + " (signatureValue=" + signatureValid
                                + ", reference=" + referenceValid + ")");
            }
            return true;
        } catch (SamlValidationException e) {
            throw e;
        } catch (Exception e) {
            throw new SamlValidationException("failed to validate SAML signature", e);
        }
    }

    private static void ensureUniqueId(Element signedElement, String elementId) {
        if (StringUtils.isBlank(elementId)) {
            throw new SamlValidationException("signed SAML element ID is missing");
        }
        NodeList allElements = signedElement.getOwnerDocument().getElementsByTagName("*");
        int matches = 0;
        for (int i = 0; i < allElements.getLength(); i++) {
            Element element = (Element) allElements.item(i);
            if (elementId.equals(element.getAttribute("ID"))) {
                matches++;
            }
        }
        if (matches != 1) {
            throw new SamlValidationException("duplicate SAML ID detected");
        }
        signedElement.setIdAttribute("ID", true);
    }

    private static void validateStatus(Element response) {
        Element statusCode = singleDirectPath(
                response, PROTOCOL_NS, "Status", PROTOCOL_NS, "StatusCode");
        String value = statusCode.getAttribute("Value");
        if (!value.endsWith(":Success")) {
            throw new SamlValidationException("SAML authentication did not succeed");
        }
    }

    private static void validateReference(
            Element response, Element assertion, ValidationOptions options) {
        String expectedIssuer = options.identityProviderEntityId();
        String issuer = text(directChild(response, ASSERTION_NS, "Issuer"));
        if (StringUtils.isBlank(issuer)) {
            issuer = text(directChild(assertion, ASSERTION_NS, "Issuer"));
        }
        if (StringUtils.isNotBlank(expectedIssuer) && !expectedIssuer.equals(issuer)) {
            throw new SamlValidationException("SAML issuer does not match configuration");
        }

        String destination = response.getAttribute("Destination");
        if (StringUtils.isNotBlank(destination) && !destination.equals(options.acsUrl())) {
            throw new SamlValidationException("SAML destination does not match ACS URL");
        }
        String responseInResponseTo = response.getAttribute("InResponseTo");
        String assertionInResponseTo = assertion.getAttribute("InResponseTo");
        if (StringUtils.isNotBlank(options.expectedRequestId())) {
            if (StringUtils.isNotBlank(responseInResponseTo)
                    && !options.expectedRequestId().equals(responseInResponseTo)) {
                throw new SamlValidationException("SAML response does not match the authentication request");
            }
            if (StringUtils.isNotBlank(assertionInResponseTo)
                    && !options.expectedRequestId().equals(assertionInResponseTo)) {
                throw new SamlValidationException("SAML assertion does not match the authentication request");
            }
        }
    }

    private static void validateConditions(Element assertion, ValidationOptions options) {
        Element conditions = directChild(assertion, ASSERTION_NS, "Conditions");
        if (conditions == null) {
            return;
        }
        Instant now = Instant.now();
        validateTimeWindow(
                conditions.getAttribute("NotBefore"),
                conditions.getAttribute("NotOnOrAfter"),
                now,
                options.clockSkewSeconds(),
                "SAML assertion conditions");
    }

    private static void validateSubjectConfirmation(Element assertion, ValidationOptions options) {
        Element subject = directChild(assertion, ASSERTION_NS, "Subject");
        if (subject == null) {
            throw new SamlValidationException("SAML Subject is missing");
        }
        List<Element> confirmations = directChildren(subject, ASSERTION_NS, "SubjectConfirmation");
        if (confirmations.isEmpty()) {
            throw new SamlValidationException("SAML SubjectConfirmation is missing");
        }
        for (Element confirmation : confirmations) {
            Element data = directChild(confirmation, ASSERTION_NS, "SubjectConfirmationData");
            if (data == null || !"urn:oasis:names:tc:SAML:2.0:cm:bearer"
                    .equals(confirmation.getAttribute("Method"))) {
                continue;
            }
            String recipient = data.getAttribute("Recipient");
            if (StringUtils.isBlank(recipient) || !recipient.equals(options.acsUrl())) {
                continue;
            }
            String inResponseTo = data.getAttribute("InResponseTo");
            if (StringUtils.isNotBlank(options.expectedRequestId())
                    && !options.expectedRequestId().equals(inResponseTo)) {
                continue;
            }
            validateTimeWindow(
                    data.getAttribute("NotBefore"),
                    data.getAttribute("NotOnOrAfter"),
                    Instant.now(),
                    options.clockSkewSeconds(),
                    "SAML SubjectConfirmationData");
            return;
        }
        throw new SamlValidationException("no valid SAML SubjectConfirmation found");
    }

    private static void validateAudience(Element assertion, String expectedAudience) {
        if (StringUtils.isBlank(expectedAudience)) {
            throw new SamlValidationException("SAML audience is required");
        }
        Element conditions = singleDirectChild(assertion, ASSERTION_NS, "Conditions");
        boolean matched = false;
        for (Element audienceRestriction :
                directChildren(conditions, ASSERTION_NS, "AudienceRestriction")) {
            List<Element> audiences = directChildren(
                    audienceRestriction, ASSERTION_NS, "Audience");
            if (audiences.stream()
                    .map(Saml2ResponseValidator::text)
                    .anyMatch(expectedAudience::equals)) {
                matched = true;
                break;
            }
        }
        if (!matched) {
            throw new SamlValidationException("SAML audience does not match configuration");
        }
    }

    private static void validateTimeWindow(
            String notBeforeValue,
            String notOnOrAfterValue,
            Instant now,
            int clockSkewSeconds,
            String field) {
        Instant notBefore = parseInstant(notBeforeValue, field + ".NotBefore");
        Instant notOnOrAfter = parseInstant(notOnOrAfterValue, field + ".NotOnOrAfter");
        if (notBefore != null && now.plusSeconds(clockSkewSeconds).isBefore(notBefore)) {
            throw new SamlValidationException(field + " is not valid yet");
        }
        if (notOnOrAfter != null && !now.minusSeconds(clockSkewSeconds).isBefore(notOnOrAfter)) {
            throw new SamlValidationException(field + " has expired");
        }
    }

    private static Instant parseInstant(String value, String field) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (Exception e) {
            throw new SamlValidationException("invalid " + field, e);
        }
    }

    private static String attributeValue(Element assertion, String attributeName) {
        if (StringUtils.isBlank(attributeName)) {
            return null;
        }
        for (Element attributeStatement :
                directChildren(assertion, ASSERTION_NS, "AttributeStatement")) {
            for (Element attribute :
                    directChildren(attributeStatement, ASSERTION_NS, "Attribute")) {
                if (!attributeName.equals(attribute.getAttribute("Name"))) {
                    continue;
                }
                List<Element> values = directChildren(
                        attribute, ASSERTION_NS, "AttributeValue");
                if (!values.isEmpty()) {
                    return text(values.get(0));
                }
            }
        }
        return null;
    }

    private static String requiredAttribute(Element element, String attribute, String message) {
        String value = element.getAttribute(attribute);
        if (StringUtils.isBlank(value)) {
            throw new SamlValidationException(message);
        }
        return value;
    }

    private static Element singleDirectChild(Element parent, String namespace, String localName) {
        List<Element> children = directChildren(parent, namespace, localName);
        if (children.size() != 1) {
            throw new SamlValidationException(
                    "expected exactly one " + localName + " element, found " + children.size());
        }
        return children.get(0);
    }

    private static Element directChild(Element parent, String namespace, String localName) {
        List<Element> children = directChildren(parent, namespace, localName);
        return children.isEmpty() ? null : children.get(0);
    }

    private static List<Element> directChildren(Element parent, String namespace, String localName) {
        List<Element> result = new ArrayList<>();
        NodeList nodes = parent.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            Node node = nodes.item(i);
            if (node instanceof Element element
                    && namespace.equals(element.getNamespaceURI())
                    && localName.equals(element.getLocalName())) {
                result.add(element);
            }
        }
        return result;
    }

    private static Element singleDirectPath(
            Element parent,
            String firstNamespace,
            String firstLocalName,
            String secondNamespace,
            String secondLocalName) {
        Element first = singleDirectChild(parent, firstNamespace, firstLocalName);
        return singleDirectChild(first, secondNamespace, secondLocalName);
    }

    private static void requireElement(Element element, String namespace, String localName) {
        if (!namespace.equals(element.getNamespaceURI())
                || !localName.equals(element.getLocalName())) {
            throw new SamlValidationException("unexpected SAML response root element");
        }
    }

    private static String text(Element element) {
        return element == null ? null : element.getTextContent().trim();
    }

    public record ValidationOptions(
            String acsUrl,
            String identityProviderEntityId,
            String audience,
            String certificate,
            String expectedRequestId,
            String usernameAttribute,
            String displayNameAttribute,
            int clockSkewSeconds,
            int replayTtlSeconds,
            boolean decryptEncryptedAssertion,
            String decryptionPrivateKey) {

        public ValidationOptions(
                String acsUrl,
                String identityProviderEntityId,
                String audience,
                String certificate,
                String expectedRequestId,
                String usernameAttribute,
                String displayNameAttribute,
                int clockSkewSeconds,
                int replayTtlSeconds) {
            this(
                    acsUrl,
                    identityProviderEntityId,
                    audience,
                    certificate,
                    expectedRequestId,
                    usernameAttribute,
                    displayNameAttribute,
                    clockSkewSeconds,
                    replayTtlSeconds,
                    false,
                    null);
        }
    }

    public static class SamlValidationException extends IllegalArgumentException {
        public SamlValidationException(String message) {
            super(message);
        }

        public SamlValidationException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
