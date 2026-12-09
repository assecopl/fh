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
 * Message processing relies on prefixed documents (e.g. ns2:IEH6AT). A non namespace-aware reader
 * reports the qualified name ("ns2:IEH6AT") as the local name and leaves the namespace URI empty,
 * so JAXB rejects the document with "unexpected element (uri:\"\", local:\"ns2:IEH6AT\")".
 */
public class JAXBHelperNamespaceTest {

    private static final String NAMESPACE = "http://lrmuitine.lt/mdas/IEH6AT.xsd";

    private static final String XML =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                    + "<ns2:IEH6AT xmlns:ns2=\"" + NAMESPACE + "\">"
                    + "<ns2:value>expected</ns2:value>"
                    + "</ns2:IEH6AT>";

    /**
     * Structure of a real IEH6AT message: prefixed root, unqualified child elements and the
     * signature in the xmldsig default namespace. The attachment payload is omitted.
     */
    private static final String IEH6AT_SAMPLE =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                    + "<ns2:IEH6AT xmlns:ns2=\"" + NAMESPACE + "\""
                    + " xmlns:ns3=\"http://www.w3.org/2000/09/xmldsig#\">\n"
                    + "    <messageSender>/IEH6AT/Declaration/Declarant/identificationNumber</messageSender>\n"
                    + "    <preparationDateAndTime>2020-01-01T00:00:00</preparationDateAndTime>\n"
                    + "    <messageIdentification>11111111-2222-3333-4444-555555555555</messageIdentification>\n"
                    + "    <Declaration>\n"
                    + "        <mrn>00LTVA0000000A00R0</mrn>\n"
                    + "        <Declarant>\n"
                    + "            <identificationNumber>LT000000000</identificationNumber>\n"
                    + "        </Declarant>\n"
                    + "    </Declaration>\n"
                    + "    <Attachment>\n"
                    + "        <sequenceNumber>1</sequenceNumber>\n"
                    + "        <name>attachment.pdf</name>\n"
                    + "        <mimeType>APPLICATION/PDF</mimeType>\n"
                    + "    </Attachment>\n"
                    + "    <Signature xmlns=\"http://www.w3.org/2000/09/xmldsig#\">\n"
                    + "        <SignedInfo>\n"
                    + "            <CanonicalizationMethod"
                    + " Algorithm=\"http://www.w3.org/TR/2001/REC-xml-c14n-20010315\"/>\n"
                    + "            <Reference URI=\"\">\n"
                    + "                <DigestValue>AAAAAAAAAAAAAAAAAAAAAAAAAAA=</DigestValue>\n"
                    + "            </Reference>\n"
                    + "        </SignedInfo>\n"
                    + "    </Signature>\n"
                    + "</ns2:IEH6AT>";

    @XmlRootElement(name = "IEH6AT", namespace = NAMESPACE)
    @XmlAccessorType(XmlAccessType.FIELD)
    public static class Message {

        @XmlElement(name = "value", namespace = NAMESPACE)
        private String value;

        public String getValue() {
            return value;
        }
    }

    @XmlRootElement(name = "IEH6AT", namespace = NAMESPACE)
    @XmlAccessorType(XmlAccessType.FIELD)
    public static class Ieh6at {

        @XmlElement(name = "messageSender")
        private String messageSender;

        @XmlElement(name = "messageIdentification")
        private String messageIdentification;

        @XmlElement(name = "Declaration")
        private Declaration declaration;

        public String getMessageSender() {
            return messageSender;
        }

        public String getMessageIdentification() {
            return messageIdentification;
        }

        public Declaration getDeclaration() {
            return declaration;
        }
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    public static class Declaration {

        @XmlElement(name = "mrn")
        private String mrn;

        public String getMrn() {
            return mrn;
        }
    }

    @Test
    public void unmarshalKeepsXmlNamespaces() {
        Message message = JAXBHelper.unmarshal(Message.class, XML.getBytes(StandardCharsets.UTF_8));

        assertNotNull(message);
        assertEquals("expected", message.getValue());
    }

    @Test
    public void unmarshalReadsIeh6atMessage() {
        Ieh6at message = JAXBHelper.unmarshal(Ieh6at.class, IEH6AT_SAMPLE.getBytes(StandardCharsets.UTF_8));

        assertNotNull(message);
        assertEquals("/IEH6AT/Declaration/Declarant/identificationNumber", message.getMessageSender());
        assertEquals("11111111-2222-3333-4444-555555555555", message.getMessageIdentification());
        assertNotNull(message.getDeclaration());
        assertEquals("00LTVA0000000A00R0", message.getDeclaration().getMrn());
    }

    @Test
    public void domFindsSignatureAndUnqualifiedChildren() throws Exception {
        org.w3c.dom.Document document = XXETools.getXXESafeDocumentBuilderFactory()
                .newDocumentBuilder()
                .parse(new java.io.ByteArrayInputStream(IEH6AT_SAMPLE.getBytes(StandardCharsets.UTF_8)));

        assertEquals(NAMESPACE, document.getDocumentElement().getNamespaceURI());
        assertEquals("IEH6AT", document.getDocumentElement().getLocalName());
        assertEquals(1, document.getElementsByTagNameNS("http://www.w3.org/2000/09/xmldsig#", "Signature").getLength());
        assertEquals(1, document.getElementsByTagNameNS("", "messageSender").getLength());
    }
}
