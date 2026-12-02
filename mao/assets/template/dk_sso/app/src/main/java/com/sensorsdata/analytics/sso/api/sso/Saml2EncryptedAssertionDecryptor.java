package com.sensorsdata.analytics.sso.api.sso;

import java.io.ByteArrayInputStream;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;
import javax.xml.XMLConstants;
import javax.xml.crypto.dsig.XMLSignature;
import javax.xml.parsers.DocumentBuilderFactory;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * 使用配置中的 PEM RSA 私钥解密 SAML EncryptedAssertion。
 */
@Slf4j
final class Saml2EncryptedAssertionDecryptor {
    private static final String XMLENC_NS = "http://www.w3.org/2001/04/xmlenc#";
    private static final String XMLENC11_NS = "http://www.w3.org/2009/xmlenc11#";
    private static final String RSA_OAEP =
            "http://www.w3.org/2001/04/xmlenc#rsa-oaep-mgf1p";
    private static final String RSA_OAEP_11 =
            "http://www.w3.org/2009/xmlenc11#rsa-oaep";
    private static final Set<String> AES_GCM_ALGORITHMS = Set.of(
            XMLENC11_NS + "aes128-gcm",
            XMLENC11_NS + "aes192-gcm",
            XMLENC11_NS + "aes256-gcm");
    private static final Set<String> AES_CBC_ALGORITHMS = Set.of(
            XMLENC_NS + "aes128-cbc",
            XMLENC_NS + "aes192-cbc",
            XMLENC_NS + "aes256-cbc");
    private static final Set<String> TRIPLE_DES_ALGORITHMS = Set.of(
            XMLENC_NS + "tripledes-cbc");

    private Saml2EncryptedAssertionDecryptor() {
    }

    static Element decrypt(
            Document responseDocument,
            Element encryptedAssertion,
            String privateKeyPem) {
        if (StringUtils.isBlank(privateKeyPem)) {
            throw new Saml2ResponseValidator.SamlValidationException(
                    "SAML encrypted assertion is enabled but private key is missing");
        }
        log.info("SAML_ASSERTION_DECRYPT_START");
        try {
            Element encryptedData = singleDirectChild(
                    encryptedAssertion, XMLENC_NS, "EncryptedData");
            Element encryptedKey = findEncryptedKey(encryptedData);
            byte[] aesKey = decryptKey(encryptedKey, privateKey(privateKeyPem));
            byte[] assertionXml = decryptData(encryptedData, aesKey);
            Document assertionDocument = parse(assertionXml);
            Element assertion = assertionDocument.getDocumentElement();
            if (!Saml2ResponseValidator.ASSERTION_NS.equals(assertion.getNamespaceURI())
                    || !"Assertion".equals(assertion.getLocalName())) {
                throw new Saml2ResponseValidator.SamlValidationException(
                        "decrypted SAML payload is not an Assertion");
            }
            log.info("SAML_ASSERTION_DECRYPT_SUCCESS assertionBytes={}", assertionXml.length);
            return (Element) responseDocument.importNode(assertion, true);
        } catch (Saml2ResponseValidator.SamlValidationException e) {
            throw e;
        } catch (Exception e) {
            throw new Saml2ResponseValidator.SamlValidationException(
                    "failed to decrypt SAML EncryptedAssertion", e);
        }
    }

    private static Element findEncryptedKey(Element encryptedData) {
        Element keyInfo = directChild(encryptedData, XMLSignature.XMLNS, "KeyInfo");
        if (keyInfo == null) {
            throw new Saml2ResponseValidator.SamlValidationException(
                    "SAML encrypted assertion has no KeyInfo");
        }
        Element encryptedKey = directChild(keyInfo, XMLENC_NS, "EncryptedKey");
        if (encryptedKey == null) {
            throw new Saml2ResponseValidator.SamlValidationException(
                    "SAML encrypted assertion has no inline EncryptedKey");
        }
        return encryptedKey;
    }

    private static byte[] decryptKey(Element encryptedKey, PrivateKey privateKey)
            throws Exception {
        String algorithm = encryptionMethod(encryptedKey);
        Cipher cipher = Cipher.getInstance("RSA/ECB/OAEPPadding");
        if (RSA_OAEP.equals(algorithm)) {
            cipher.init(Cipher.DECRYPT_MODE, privateKey, oaepParameters(
                    MGF1ParameterSpec.SHA1, MGF1ParameterSpec.SHA1));
        } else if (RSA_OAEP_11.equals(algorithm)) {
            Element encryptionMethod = encryptionMethodElement(encryptedKey);
            MGF1ParameterSpec digest = digestParameter(encryptionMethod);
            cipher.init(Cipher.DECRYPT_MODE, privateKey, oaepParameters(
                    digest, mgfParameter(encryptionMethod, digest)));
        } else {
            throw new Saml2ResponseValidator.SamlValidationException(
                    "unsupported SAML key encryption algorithm: " + algorithm);
        }
        return cipher.doFinal(cipherValue(encryptedKey));
    }

    private static byte[] decryptData(Element encryptedData, byte[] key)
            throws Exception {
        String algorithm = encryptionMethod(encryptedData);
        byte[] cipherValue = cipherValue(encryptedData);
        Cipher cipher;
        int ivLength;
        if (AES_GCM_ALGORITHMS.contains(algorithm)) {
            cipher = Cipher.getInstance("AES/GCM/NoPadding");
            ivLength = 12;
        } else if (AES_CBC_ALGORITHMS.contains(algorithm)) {
            cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            ivLength = 16;
        } else if (TRIPLE_DES_ALGORITHMS.contains(algorithm)) {
            cipher = Cipher.getInstance("DESede/CBC/PKCS5Padding");
            ivLength = 8;
        } else {
            throw new Saml2ResponseValidator.SamlValidationException(
                    "unsupported SAML data encryption algorithm: " + algorithm);
        }
        if (cipherValue.length <= ivLength) {
            throw new Saml2ResponseValidator.SamlValidationException(
                    "SAML encrypted payload is invalid");
        }
        byte[] iv = Arrays.copyOfRange(cipherValue, 0, ivLength);
        byte[] encrypted = Arrays.copyOfRange(cipherValue, ivLength, cipherValue.length);
        if (AES_GCM_ALGORITHMS.contains(algorithm)) {
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(128, iv));
        } else {
            String keyAlgorithm = TRIPLE_DES_ALGORITHMS.contains(algorithm)
                    ? "DESede"
                    : "AES";
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, keyAlgorithm),
                    new IvParameterSpec(iv));
        }
        return cipher.doFinal(encrypted);
    }

    private static OAEPParameterSpec oaepParameters(
            MGF1ParameterSpec digest, MGF1ParameterSpec mgf) {
        return new OAEPParameterSpec(
                digest.getDigestAlgorithm(),
                "MGF1",
                mgf,
                PSource.PSpecified.DEFAULT);
    }

    private static MGF1ParameterSpec digestParameter(Element encryptionMethod) {
        Element digestMethod = directChild(
                encryptionMethod, XMLSignature.XMLNS, "DigestMethod");
        String algorithm = digestMethod == null ? "" : digestMethod.getAttribute("Algorithm");
        return switch (algorithm) {
            case XMLENC_NS + "sha256" -> MGF1ParameterSpec.SHA256;
            case XMLENC_NS + "sha384" -> MGF1ParameterSpec.SHA384;
            case XMLENC_NS + "sha512" -> MGF1ParameterSpec.SHA512;
            case "", XMLENC_NS + "sha1" -> MGF1ParameterSpec.SHA1;
            default -> throw new Saml2ResponseValidator.SamlValidationException(
                    "unsupported SAML OAEP digest algorithm: " + algorithm);
        };
    }

    private static MGF1ParameterSpec mgfParameter(
            Element encryptionMethod, MGF1ParameterSpec defaultDigest) {
        Element mgf = directChild(encryptionMethod, XMLENC11_NS, "MGF");
        String algorithm = mgf == null ? "" : mgf.getAttribute("Algorithm");
        return switch (algorithm) {
            case XMLENC11_NS + "mgf1sha1" -> MGF1ParameterSpec.SHA1;
            case XMLENC11_NS + "mgf1sha224" -> MGF1ParameterSpec.SHA224;
            case XMLENC11_NS + "mgf1sha256" -> MGF1ParameterSpec.SHA256;
            case XMLENC11_NS + "mgf1sha384" -> MGF1ParameterSpec.SHA384;
            case XMLENC11_NS + "mgf1sha512" -> MGF1ParameterSpec.SHA512;
            case "" -> defaultDigest;
            default -> throw new Saml2ResponseValidator.SamlValidationException(
                    "unsupported SAML OAEP MGF algorithm: " + algorithm);
        };
    }

    private static String encryptionMethod(Element encryptedElement) {
        Element method = encryptionMethodElement(encryptedElement);
        String algorithm = method.getAttribute("Algorithm");
        if (StringUtils.isBlank(algorithm)) {
            throw new Saml2ResponseValidator.SamlValidationException(
                    "SAML encryption algorithm is missing");
        }
        return algorithm;
    }

    private static Element encryptionMethodElement(Element encryptedElement) {
        return singleDirectChild(
                encryptedElement, XMLENC_NS, "EncryptionMethod");
    }

    private static byte[] cipherValue(Element encryptedElement) {
        Element cipherData = singleDirectChild(
                encryptedElement, XMLENC_NS, "CipherData");
        Element value = singleDirectChild(cipherData, XMLENC_NS, "CipherValue");
        try {
            return Base64.getMimeDecoder().decode(StringUtils.trim(value.getTextContent()));
        } catch (IllegalArgumentException e) {
            throw new Saml2ResponseValidator.SamlValidationException(
                    "SAML encrypted value is not valid Base64", e);
        }
    }

    private static PrivateKey privateKey(String pem) throws Exception {
        String normalized = pem.replace("\\n", "\n").trim();
        if (normalized.contains("BEGIN ENCRYPTED PRIVATE KEY")) {
            throw new Saml2ResponseValidator.SamlValidationException(
                    "encrypted PEM private keys are not supported");
        }
        boolean pkcs1 = normalized.contains("BEGIN RSA PRIVATE KEY");
        byte[] encoded = Base64.getMimeDecoder().decode(normalized
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replace("-----BEGIN RSA PRIVATE KEY-----", "")
                .replace("-----END RSA PRIVATE KEY-----", "")
                .replaceAll("\\s", ""));
        if (pkcs1) {
            encoded = wrapPkcs1InPkcs8(encoded);
        }
        PrivateKey key = KeyFactory.getInstance("RSA")
                .generatePrivate(new PKCS8EncodedKeySpec(encoded));
        if (!(key instanceof RSAPrivateKey)) {
            throw new Saml2ResponseValidator.SamlValidationException(
                    "configured SAML private key is not an RSA key");
        }
        return key;
    }

    private static byte[] wrapPkcs1InPkcs8(byte[] pkcs1) {
        byte[] version = {0x02, 0x01, 0x00};
        byte[] rsaAlgorithm = {
                0x30, 0x0d, 0x06, 0x09, 0x2a, (byte) 0x86, 0x48,
                (byte) 0x86, (byte) 0xf7, 0x0d, 0x01, 0x01, 0x01, 0x05, 0x00
        };
        byte[] privateKey = der(0x04, pkcs1);
        byte[] content = concat(version, rsaAlgorithm, privateKey);
        return der(0x30, content);
    }

    private static byte[] der(int tag, byte[] content) {
        byte[] length = derLength(content.length);
        byte[] result = new byte[1 + length.length + content.length];
        result[0] = (byte) tag;
        System.arraycopy(length, 0, result, 1, length.length);
        System.arraycopy(content, 0, result, 1 + length.length, content.length);
        return result;
    }

    private static byte[] derLength(int length) {
        if (length < 128) {
            return new byte[] {(byte) length};
        }
        int bytes = 0;
        int value = length;
        while (value > 0) {
            bytes++;
            value >>>= 8;
        }
        byte[] result = new byte[bytes + 1];
        result[0] = (byte) (0x80 | bytes);
        for (int i = bytes; i > 0; i--) {
            result[i] = (byte) length;
            length >>>= 8;
        }
        return result;
    }

    private static byte[] concat(byte[]... values) {
        int length = 0;
        for (byte[] value : values) {
            length += value.length;
        }
        byte[] result = new byte[length];
        int offset = 0;
        for (byte[] value : values) {
            System.arraycopy(value, 0, result, offset, value.length);
            offset += value.length;
        }
        return result;
    }

    private static Document parse(byte[] xml) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        return factory.newDocumentBuilder()
                .parse(new ByteArrayInputStream(xml));
    }

    private static Element singleDirectChild(
            Element parent, String namespace, String localName) {
        List<Element> children = directChildren(parent, namespace, localName);
        if (children.size() != 1) {
            throw new Saml2ResponseValidator.SamlValidationException(
                    "expected exactly one " + localName + " element, found "
                            + children.size());
        }
        return children.get(0);
    }

    private static Element directChild(
            Element parent, String namespace, String localName) {
        List<Element> children = directChildren(parent, namespace, localName);
        return children.isEmpty() ? null : children.get(0);
    }

    private static List<Element> directChildren(
            Element parent, String namespace, String localName) {
        java.util.ArrayList<Element> result = new java.util.ArrayList<>();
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
}
