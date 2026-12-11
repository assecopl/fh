package pl.fhframework.dp.commons.jaxb;

import org.junit.Test;

import javax.xml.bind.annotation.XmlAccessType;
import javax.xml.bind.annotation.XmlAccessorType;
import javax.xml.bind.annotation.XmlElement;
import javax.xml.bind.annotation.XmlRootElement;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

/**
 * Regression test for namespace awareness of the SAX reader used by {@link JAXBHelper}.
 *
 * Message processing relies on prefixed documents. A non namespace-aware reader reports the
 * qualified name ("ns2:Message") as the local name and leaves the namespace URI empty, so JAXB
 * rejects the document with "unexpected element (uri:\"\", local:\"ns2:Message\")".
 */
public class JAXBHelperNamespaceTest {

    private static final String NAMESPACE = "urn:fh:test:message";

    private static final String XML =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                    + "<ns2:Message xmlns:ns2=\"" + NAMESPACE + "\">"
                    + "<ns2:value>expected</ns2:value>"
                    + "</ns2:Message>";

    /**
     * Typical message shape: prefixed root, unqualified child elements and the signature in the
     * xmldsig default namespace.
     */
    private static final String SAMPLE =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                    + "<ns2:Message xmlns:ns2=\"" + NAMESPACE + "\""
                    + " xmlns:ns3=\"http://www.w3.org/2000/09/xmldsig#\">\n"
                    + "    <field>value</field>\n"
                    + "    <nested>\n"
                    + "        <code>ABC-123</code>\n"
                    + "    </nested>\n"
                    + "    <Signature xmlns=\"http://www.w3.org/2000/09/xmldsig#\">\n"
                    + "        <SignedInfo>\n"
                    + "            <CanonicalizationMethod"
                    + " Algorithm=\"http://www.w3.org/TR/2001/REC-xml-c14n-20010315\"/>\n"
                    + "            <Reference URI=\"\">\n"
                    + "                <DigestValue>AAAAAAAAAAAAAAAAAAAAAAAAAAA=</DigestValue>\n"
                    + "            </Reference>\n"
                    + "        </SignedInfo>\n"
                    + "    </Signature>\n"
                    + "</ns2:Message>";

    @XmlRootElement(name = "Message", namespace = NAMESPACE)
    @XmlAccessorType(XmlAccessType.FIELD)
    public static class QualifiedMessage {

        @XmlElement(name = "value", namespace = NAMESPACE)
        private String value;

        public String getValue() {
            return value;
        }
    }

    @XmlRootElement(name = "Message", namespace = NAMESPACE)
    @XmlAccessorType(XmlAccessType.FIELD)
    public static class SampleMessage {

        @XmlElement(name = "field")
        private String field;

        @XmlElement(name = "nested")
        private Nested nested;

        public String getField() {
            return field;
        }

        public Nested getNested() {
            return nested;
        }
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    public static class Nested {

        @XmlElement(name = "code")
        private String code;

        public String getCode() {
            return code;
        }
    }

    @Test
    public void unmarshalKeepsXmlNamespaces() {
        QualifiedMessage message = JAXBHelper.unmarshal(QualifiedMessage.class, XML.getBytes(StandardCharsets.UTF_8));

        assertNotNull(message);
        assertEquals("expected", message.getValue());
    }

    @Test
    public void unmarshalReadsUnqualifiedChildren() {
        SampleMessage message = JAXBHelper.unmarshal(SampleMessage.class, SAMPLE.getBytes(StandardCharsets.UTF_8));

        assertNotNull(message);
        assertEquals("value", message.getField());
        assertNotNull(message.getNested());
        assertEquals("ABC-123", message.getNested().getCode());
    }

    @Test
    public void domFindsSignatureAndUnqualifiedChildren() throws Exception {
        org.w3c.dom.Document document = XXETools.getXXESafeDocumentBuilderFactory()
                .newDocumentBuilder()
                .parse(new java.io.ByteArrayInputStream(SAMPLE.getBytes(StandardCharsets.UTF_8)));

        assertEquals(NAMESPACE, document.getDocumentElement().getNamespaceURI());
        assertEquals("Message", document.getDocumentElement().getLocalName());
        assertEquals(1, document.getElementsByTagNameNS("http://www.w3.org/2000/09/xmldsig#", "Signature").getLength());
        assertEquals(1, document.getElementsByTagNameNS("", "field").getLength());
    }
}
