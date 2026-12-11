package pl.fhframework.core.xml;

import org.junit.Test;

import javax.xml.bind.JAXBContext;
import javax.xml.bind.Unmarshaller;
import javax.xml.bind.annotation.XmlAccessType;
import javax.xml.bind.annotation.XmlAccessorType;
import javax.xml.bind.annotation.XmlElement;
import javax.xml.bind.annotation.XmlRootElement;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

/**
 * Regression test for namespace awareness of the XXE-safe SAX source used by JAXB.
 *
 * A non namespace-aware parser reports the qualified name ("ns2:message") as the local name and
 * leaves the namespace URI empty, so JAXB cannot match the document to its annotated model and
 * unmarshalling fails. Message processing relies on prefixed documents (e.g. a prefixed root
 * element name), so this behaviour must be covered by a test.
 */
public class XmlSecurityJaxbTest {

    private static final String XML =
            "<?xml version=" + "\"1.0\" encoding=\"UTF-8\"" + "?>\n"
                    + "<ns2:message xmlns:ns2=\"urn:test:message\">"
                    + "<ns2:value>expected</ns2:value>"
                    + "</ns2:message>";

    @XmlRootElement(name = "message", namespace = "urn:test:message")
    @XmlAccessorType(XmlAccessType.FIELD)
    public static class Message {

        @XmlElement(name = "value", namespace = "urn:test:message")
        private String value;

        public String getValue() {
            return value;
        }
    }

    @Test
    public void unmarshalKeepsXmlNamespaces() throws Exception {
        Unmarshaller unmarshaller = JAXBContext.newInstance(Message.class).createUnmarshaller();

        Message message = (Message) unmarshaller.unmarshal(
                XmlSecurity.source(new ByteArrayInputStream(XML.getBytes(StandardCharsets.UTF_8))));

        assertNotNull(message);
        assertEquals("expected", message.getValue());
    }
}
