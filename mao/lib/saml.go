package lib

import (
	"encoding/xml"
	"net/url"
	"strings"
)

// EntityDescriptor 表示 SAML 元数据的根元素。
type EntityDescriptor struct {
	XMLName         xml.Name        `xml:"urn:oasis:names:tc:SAML:2.0:metadata EntityDescriptor"`
	EntityID        string          `xml:"entityID,attr"`
	SPSSODescriptor SPSSODescriptor `xml:"urn:oasis:names:tc:SAML:2.0:metadata SPSSODescriptor"`
}

type SPSSODescriptor struct {
	XMLName                    xml.Name                 `xml:"urn:oasis:names:tc:SAML:2.0:metadata SPSSODescriptor"`
	ProtocolSupportEnumeration string                   `xml:"protocolSupportEnumeration,attr"`
	KeyDescriptors             []KeyDescriptor          `xml:"urn:oasis:names:tc:SAML:2.0:metadata KeyDescriptor"`
	SingleLogoutService        SingleLogoutService      `xml:"urn:oasis:names:tc:SAML:2.0:metadata SingleLogoutService"`
	NameIDFormat               string                   `xml:"urn:oasis:names:tc:SAML:2.0:metadata NameIDFormat"`
	AssertionConsumerService   AssertionConsumerService `xml:"urn:oasis:names:tc:SAML:2.0:metadata AssertionConsumerService"`
}

type KeyDescriptor struct {
	XMLName xml.Name `xml:"urn:oasis:names:tc:SAML:2.0:metadata KeyDescriptor"`
	Use     string   `xml:"use,attr"`
	KeyInfo KeyInfo  `xml:"http://www.w3.org/2000/09/xmldsig# KeyInfo"`
}

type KeyInfo struct {
	XMLName  xml.Name `xml:"http://www.w3.org/2000/09/xmldsig# KeyInfo"`
	X509Data X509Data `xml:"http://www.w3.org/2000/09/xmldsig# X509Data"`
}

type X509Data struct {
	XMLName         xml.Name `xml:"http://www.w3.org/2000/09/xmldsig# X509Data"`
	X509Certificate string   `xml:"http://www.w3.org/2000/09/xmldsig# X509Certificate"`
}

type SingleLogoutService struct {
	XMLName          xml.Name `xml:"urn:oasis:names:tc:SAML:2.0:metadata SingleLogoutService"`
	Binding          string   `xml:"Binding,attr"`
	Location         string   `xml:"Location,attr"`
	ResponseLocation string   `xml:"ResponseLocation,attr"`
}

type AssertionConsumerService struct {
	XMLName  xml.Name `xml:"urn:oasis:names:tc:SAML:2.0:metadata AssertionConsumerService"`
	Binding  string   `xml:"Binding,attr"`
	Location string   `xml:"Location,attr"`
	Index    int      `xml:"index,attr"`
}

// GenerateSAMLMetadata 根据 PEM 证书和回调地址生成 SP metadata XML。
func GenerateSAMLMetadata(pemCA, entityID, endpoint, logoutEndpoint string) (string, error) {
	certificate := strings.TrimPrefix(pemCA, "-----BEGIN CERTIFICATE-----")
	certificate = strings.TrimSuffix(certificate, "-----END CERTIFICATE-----")
	certificate = strings.TrimSpace(certificate)

	descriptor := EntityDescriptor{
		EntityID: entityID,
		SPSSODescriptor: SPSSODescriptor{
			ProtocolSupportEnumeration: "urn:oasis:names:tc:SAML:2.0:protocol",
			KeyDescriptors: []KeyDescriptor{
				{
					Use: "signing",
					KeyInfo: KeyInfo{X509Data: X509Data{
						X509Certificate: certificate,
					}},
				},
				{
					Use: "encryption",
					KeyInfo: KeyInfo{X509Data: X509Data{
						X509Certificate: certificate,
					}},
				},
			},
			SingleLogoutService: SingleLogoutService{
				Binding:          "urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST",
				Location:         logoutEndpoint,
				ResponseLocation: logoutEndpoint,
			},
			NameIDFormat: "urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified",
			AssertionConsumerService: AssertionConsumerService{
				Binding:  "urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST",
				Location: endpoint,
				Index:    1,
			},
		},
	}

	data, err := xml.MarshalIndent(descriptor, "", "  ")
	if err != nil {
		return "", err
	}
	return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + string(data), nil
}

// LastPathSegment 返回 URL 路径的最后一个非空片段。
func LastPathSegment(rawURL string) string {
	parsed, err := url.Parse(rawURL)
	if err != nil {
		return ""
	}
	segments := strings.Split(parsed.Path, "/")
	for i := len(segments) - 1; i >= 0; i-- {
		if segments[i] != "" {
			return segments[i]
		}
	}
	return ""
}
