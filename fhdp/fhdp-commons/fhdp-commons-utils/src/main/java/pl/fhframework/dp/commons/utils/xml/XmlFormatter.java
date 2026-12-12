package pl.fhframework.dp.commons.utils.xml;

import org.w3c.dom.Document;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.StringReader;
import java.io.StringWriter;
public class XmlFormatter {
    public static String prettyFormat(String unformattedXml) throws Exception {
        Document document = parseXmlFile(unformattedXml);

        TransformerFactory transformerFactory = TransformerFactory.newInstance();
        transformerFactory.setFeature(javax.xml.XMLConstants.FEATURE_SECURE_PROCESSING, true);
        setAttributeQuietly(transformerFactory, javax.xml.XMLConstants.ACCESS_EXTERNAL_DTD, "");
        setAttributeQuietly(transformerFactory, javax.xml.XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
        Transformer transformer = transformerFactory.newTransformer();
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");

        StringWriter stringWriter = new StringWriter();
        StreamResult streamResult = new StreamResult(stringWriter);
        DOMSource domSource = new DOMSource(document);
        transformer.transform(domSource, streamResult);

        return stringWriter.toString();
    }

    private static Document parseXmlFile(String in) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        // OWASP XXE prevention
        dbf.setFeature(javax.xml.XMLConstants.FEATURE_SECURE_PROCESSING, true);
        dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        dbf.setFeature("http://xml.org/sax/features/external-general-entities", false);
        dbf.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        dbf.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        dbf.setXIncludeAware(false);
        dbf.setExpandEntityReferences(false);
        setAttributeQuietly(dbf, javax.xml.XMLConstants.ACCESS_EXTERNAL_DTD, "");
        setAttributeQuietly(dbf, javax.xml.XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        DocumentBuilder db = dbf.newDocumentBuilder();
        InputSource is = new InputSource(new StringReader(in));
        return db.parse(is);
    }

    /**
     * Sets a JAXP 1.5 access restriction when the parser supports it. Some Xerces builds shipped
     * with application servers do not recognise {@code ACCESS_EXTERNAL_*} on
     * {@code DocumentBuilderFactory} and throw {@link IllegalArgumentException}; the protection
     * itself comes from {@code FEATURE_SECURE_PROCESSING} and {@code disallow-doctype-decl}, so a
     * missing attribute is not a gap.
     */
    private static void setAttributeQuietly(DocumentBuilderFactory factory, String name, String value) {
        try {
            factory.setAttribute(name, value);
        } catch (IllegalArgumentException ignored) {
            // parser does not support this JAXP 1.5 attribute
        }
    }

    private static void setAttributeQuietly(TransformerFactory factory, String name, String value) {
        try {
            factory.setAttribute(name, value);
        } catch (IllegalArgumentException ignored) {
            // parser does not support this JAXP 1.5 attribute
        }
    }
}
