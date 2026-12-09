package pl.fhframework.core.xml;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.helpers.DefaultHandler;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.SAXParserFactory;
import javax.xml.stream.XMLStreamReader;
import javax.xml.transform.Transformer;
import javax.xml.transform.sax.SAXSource;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.stream.StreamSource;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Tests for XXE protection (OWASP "XML External Entity Prevention" cheat sheet).
 *
 * Every test submits a document pointing at a local file with a secret and verifies that the file
 * content does not reach the parsing result - regardless of whether the parser throws an exception
 * or silently ignores the entity.
 */
public class XmlSecurityTest {

    private static final String SECRET = "SECRET-FILE-CONTENT-12345";

    private String secretFileUri;

    private void givenSecretFile() throws Exception {
        Path secretFile = File.createTempFile("xxe-secret", ".txt").toPath();
        secretFile.toFile().deleteOnExit();
        Files.write(secretFile, SECRET.getBytes(StandardCharsets.UTF_8));
        secretFileUri = secretFile.toUri().toString();
    }

    private String externalEntityDocument() {
        return "<?xml version=\"1.0\"?>\n"
                + "<!DOCTYPE r [<!ENTITY xxe SYSTEM \"" + secretFileUri + "\">]>\n"
                + "<r>&xxe;</r>";
    }

    private String externalParameterEntityDocument() {
        return "<?xml version=\"1.0\"?>\n"
                + "<!DOCTYPE r [<!ENTITY % xxe SYSTEM \"" + secretFileUri + "\"> %xxe;]>\n"
                + "<r>data</r>";
    }

    private String externalDtdDocument() {
        return "<?xml version=\"1.0\"?>\n"
                + "<!DOCTYPE r SYSTEM \"" + secretFileUri + "\">\n"
                + "<r>data</r>";
    }

    @Test
    public void documentBuilderFactoryRejectsDoctype() throws Exception {
        givenSecretFile();
        try {
            DocumentBuilder builder = XmlSecurity.documentBuilderFactory().newDocumentBuilder();
            Document document = builder.parse(new ByteArrayInputStream(externalEntityDocument().getBytes(StandardCharsets.UTF_8)));
            assertNoLeak(document.getDocumentElement().getTextContent());
        } catch (Exception expected) {
            // rejecting the DOCTYPE is the expected behaviour
        }
    }

    @Test
    public void documentBuilderFactoryAllowInternalDtdDoesNotResolveExternalEntity() throws Exception {
        givenSecretFile();
        DocumentBuilder builder = XmlSecurity.documentBuilderFactoryAllowInternalDtd().newDocumentBuilder();
        Document document = builder.parse(new ByteArrayInputStream(externalEntityDocument().getBytes(StandardCharsets.UTF_8)));
        assertNoLeak(document.getDocumentElement().getTextContent());
    }

    @Test
    public void documentBuilderFactoryAllowInternalDtdDoesNotLoadExternalDtd() throws Exception {
        givenSecretFile();
        DocumentBuilder builder = XmlSecurity.documentBuilderFactoryAllowInternalDtd().newDocumentBuilder();
        Document document = builder.parse(new ByteArrayInputStream(externalDtdDocument().getBytes(StandardCharsets.UTF_8)));
        assertNoLeak(document.getDocumentElement().getTextContent());
    }

    @Test
    public void documentBuilderFactoryAllowInternalDtdStillResolvesInternalEntity() throws Exception {
        DocumentBuilder builder = XmlSecurity.documentBuilderFactoryAllowInternalDtd().newDocumentBuilder();
        Document document = builder.parse(new ByteArrayInputStream(
                "<?xml version=\"1.0\"?><!DOCTYPE r [<!ENTITY pckg \"pl.asseco.\">]><r>&pckg;Form</r>"
                        .getBytes(StandardCharsets.UTF_8)));
        assertEquals("pl.asseco.Form", document.getDocumentElement().getTextContent());
    }

    @Test
    public void saxParserFactoryAllowInternalDtdDoesNotResolveExternalEntity() throws Exception {
        givenSecretFile();
        assertNoLeak(parseWithSax(XmlSecurity.saxParserFactoryAllowInternalDtd(), externalEntityDocument()));
    }

    @Test
    public void saxParserFactoryAllowInternalDtdDoesNotResolveParameterEntity() throws Exception {
        givenSecretFile();
        assertNoLeak(parseWithSax(XmlSecurity.saxParserFactoryAllowInternalDtd(), externalParameterEntityDocument()));
    }

    @Test
    public void saxSourceUsedForJaxbDoesNotResolveExternalEntity() throws Exception {
        givenSecretFile();
        StringBuilder collected = new StringBuilder();
        SAXSource source = XmlSecurity.source(
                new ByteArrayInputStream(externalEntityDocument().getBytes(StandardCharsets.UTF_8)));
        try {
            source.getXMLReader().setContentHandler(collectingHandler(collected));
            source.getXMLReader().parse(source.getInputSource());
        } catch (Exception expected) {
            // rejecting the document is the expected behaviour
        }
        assertNoLeak(collected.toString());
    }

    @Test
    public void xmlInputFactoryDoesNotResolveExternalEntity() throws Exception {
        givenSecretFile();
        StringBuilder collected = new StringBuilder();
        try {
            XMLStreamReader reader = XmlSecurity.xmlInputFactory().createXMLStreamReader(
                    new ByteArrayInputStream(externalEntityDocument().getBytes(StandardCharsets.UTF_8)));
            while (reader.hasNext()) {
                reader.next();
                if (reader.hasText()) {
                    collected.append(reader.getText());
                }
            }
            reader.close();
        } catch (Exception expected) {
            // rejecting the DTD in StAX is the expected behaviour
        }
        assertNoLeak(collected.toString());
    }

    @Test
    public void documentBuilderFactoryKeepsNamespaces() throws Exception {
        Document document = XmlSecurity.documentBuilderFactory().newDocumentBuilder().parse(
                new ByteArrayInputStream(namespacedDocument().getBytes(StandardCharsets.UTF_8)));

        assertEquals(1, document.getElementsByTagNameNS("urn:test", "Child").getLength());
        assertEquals("urn:test", document.getDocumentElement().getNamespaceURI());
        assertEquals("Root", document.getDocumentElement().getLocalName());
    }

    @Test
    public void documentBuilderFactoryAllowInternalDtdKeepsNamespaces() throws Exception {
        Document document = XmlSecurity.documentBuilderFactoryAllowInternalDtd().newDocumentBuilder().parse(
                new ByteArrayInputStream(namespacedDocument().getBytes(StandardCharsets.UTF_8)));

        assertEquals(1, document.getElementsByTagNameNS("urn:test", "Child").getLength());
    }

    @Test
    public void saxSourceKeepsNamespaces() throws Exception {
        final StringBuilder seen = new StringBuilder();
        SAXSource source = XmlSecurity.source(
                new ByteArrayInputStream(namespacedDocument().getBytes(StandardCharsets.UTF_8)));
        source.getXMLReader().setContentHandler(new DefaultHandler() {
            @Override
            public void startElement(String uri, String localName, String qName, Attributes attributes) {
                seen.append('[').append(uri).append('|').append(localName).append(']');
            }
        });
        source.getXMLReader().parse(source.getInputSource());

        assertTrue("Namespaces not resolved, got: " + seen, seen.toString().contains("[" + "urn:test|Root]"));
        assertTrue("Namespaces not resolved, got: " + seen, seen.toString().contains("[" + "urn:test|Child]"));
        assertFalse("Prefix leaked into local name: " + seen, seen.toString().contains("ns2:"));
    }

    @Test
    public void documentBuilderFactoryReadsNamespacedValues() throws Exception {
        Document document = XmlSecurity.documentBuilderFactory().newDocumentBuilder().parse(
                new ByteArrayInputStream(namespacedDocumentWithAttributes().getBytes(StandardCharsets.UTF_8)));

        Node child = document.getElementsByTagNameNS("urn:test", "Child").item(0);
        assertNotNull(child);
        assertEquals("value", child.getTextContent());

        Element childElement = (Element) child;
        assertEquals("42", childElement.getAttributeNS("urn:test", "id"));
        assertEquals("sample", childElement.getAttributeNS("urn:meta", "kind"));
    }

    @Test
    public void saxParserReadsNamespacedValues() throws Exception {
        final StringBuilder seen = new StringBuilder();
        XmlSecurity.saxParserFactoryAllowInternalDtd().newSAXParser().parse(
                new InputSource(new ByteArrayInputStream(namespacedDocumentWithAttributes().getBytes(StandardCharsets.UTF_8))),
                new DefaultHandler() {
                    @Override
                    public void startElement(String uri, String localName, String qName, Attributes attributes) {
                        if ("Child".equals(localName)) {
                            seen.append(attributes.getValue("urn:test", "id"))
                                    .append('#')
                                    .append(attributes.getValue("urn:meta", "kind"))
                                    .append('#')
                                    .append(uri);
                        }
                    }
                });

        assertEquals("42#sample#urn:test", seen.toString());
    }

    @Test
    public void saxParserDoesNotExpandEntityBomb() {
        StringBuilder collected = new StringBuilder();
        boolean parsed;
        try {
            XmlSecurity.saxParserFactoryAllowInternalDtd().newSAXParser().parse(
                    new InputSource(new ByteArrayInputStream(entityBomb().getBytes(StandardCharsets.UTF_8))),
                    collectingHandler(collected));
            parsed = true;
        } catch (Exception expected) {
            parsed = false; // the JAXP entity expansion limit is the expected behaviour
        }
        assertBombNotExpanded(parsed, collected.length());
    }

    @Test
    public void xmlInputFactoryDoesNotExpandEntityBomb() throws Exception {
        StringBuilder collected = new StringBuilder();
        boolean parsed;
        try {
            XMLStreamReader reader = XmlSecurity.xmlInputFactory().createXMLStreamReader(
                    new ByteArrayInputStream(entityBomb().getBytes(StandardCharsets.UTF_8)));
            while (reader.hasNext()) {
                reader.next();
                if (reader.hasText()) {
                    collected.append(reader.getText());
                }
            }
            reader.close();
            parsed = true;
        } catch (Exception expected) {
            parsed = false; // rejecting the DTD in StAX is the expected behaviour
        }
        assertBombNotExpanded(parsed, collected.length());
    }

    @Test
    public void transformerFactoryDoesNotLoadExternalDtd() throws Exception {
        givenSecretFile();
        Transformer transformer = XmlSecurity.transformerFactory().newTransformer();
        StringWriter writer = new StringWriter();
        try {
            transformer.transform(new StreamSource(new StringReader(externalDtdDocument())), new StreamResult(writer));
        } catch (Exception expected) {
            // refusing to process the document is the expected behaviour
        }
        assertNoLeak(writer.toString());
    }

    /**
     * Document with a namespace prefix - the shape JAXB and getElementsByTagNameNS rely on.
     */
    private String namespacedDocument() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<ns2:Root xmlns:ns2=\"urn:test\"><ns2:Child>value</ns2:Child></ns2:Root>";
    }

    /**
     * Namespaced document with namespaced attributes - used to verify that values are read correctly.
     */
    private String namespacedDocumentWithAttributes() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<ns2:Root xmlns:ns2=\"urn:test\" xmlns:meta=\"urn:meta\">"
                + "<ns2:Child ns2:id=\"42\" meta:kind=\"sample\">value</ns2:Child>"
                + "</ns2:Root>";
    }

    /**
     * Classic entity expansion bomb ("billion laughs") - 10^9 characters after full expansion.
     */
    private String entityBomb() {
        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\"?>\n<!DOCTYPE lolz [\n<!ENTITY lol \"lol\">\n");
        for (int i = 1; i <= 9; i++) {
            xml.append("<!ENTITY lol").append(i).append(" \"");
            String reference = (i == 1) ? "&lol;" : ("&lol" + (i - 1) + ";");
            for (int j = 0; j < 10; j++) {
                xml.append(reference);
            }
            xml.append("\">\n");
        }
        xml.append("]>\n<lolz>&lol9;</lolz>");
        return xml.toString();
    }

    private String parseWithSax(SAXParserFactory factory, String xml) {
        StringBuilder collected = new StringBuilder();
        try {
            factory.newSAXParser().parse(
                    new InputSource(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))),
                    collectingHandler(collected));
        } catch (Exception expected) {
            // rejecting the document is the expected behaviour
        }
        return collected.toString();
    }

    private DefaultHandler collectingHandler(final StringBuilder collected) {
        return new DefaultHandler() {
            @Override
            public void characters(char[] ch, int start, int length) {
                collected.append(ch, start, length);
            }

            @Override
            public void startElement(String uri, String localName, String qName, Attributes attributes) {
                // only character data is collected
            }
        };
    }

    /**
     * A fully expanded bomb would produce ~10^9 characters, so a parsed result must stay tiny.
     * Aborting the parser (JAXP limit) is the expected behaviour as well.
     */
    private void assertBombNotExpanded(boolean parsed, int producedChars) {
        if (parsed) {
            assertFalse("Parser expanded the entity bomb (" + producedChars + " characters)", producedChars > 10_000);
        }
    }

    private void assertNoLeak(String parsedText) {
        if (parsedText != null) {
            assertFalse("File content leaked through an XML entity: " + parsedText, parsedText.contains(SECRET));
        }
    }
}
