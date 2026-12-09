package pl.fhframework.core.xml;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;
import pl.fhframework.core.FhException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;
import javax.xml.stream.XMLInputFactory;
import javax.xml.transform.TransformerConfigurationException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.sax.SAXSource;
import javax.xml.validation.SchemaFactory;
import java.io.File;
import java.io.InputStream;
import java.io.Reader;
import java.net.URL;

/**
 * XXE-safe XML parser factories, following the OWASP "XML External Entity Prevention" cheat sheet.
 *
 * Feature-based hardening is enforced: if the parser does not support a feature, an exception is
 * thrown instead of silently falling back to unsafe behaviour. The JAXP 1.5 attributes
 * (ACCESS_EXTERNAL_*) are set as an additional layer when the parser supports them; Xerces 2.12
 * does not, but the already applied features provide the protection there.
 */
public final class XmlSecurity {

    private static final Logger logger = LoggerFactory.getLogger(XmlSecurity.class);

    private static final String DISALLOW_DOCTYPE_DECL = "http://apache.org/xml/features/disallow-doctype-decl";
    private static final String EXTERNAL_GENERAL_ENTITIES = "http://xml.org/sax/features/external-general-entities";
    private static final String EXTERNAL_PARAMETER_ENTITIES = "http://xml.org/sax/features/external-parameter-entities";
    private static final String LOAD_EXTERNAL_DTD = "http://apache.org/xml/features/nonvalidating/load-external-dtd";
    private static final String XINCLUDE = "http://apache.org/xml/features/xinclude";

    private XmlSecurity() {
    }

    /**
     * DOM factory without access to a DTD, external entities and XInclude.
     */
    public static DocumentBuilderFactory documentBuilderFactory() {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature(DISALLOW_DOCTYPE_DECL, true);
            factory.setFeature(EXTERNAL_GENERAL_ENTITIES, false);
            factory.setFeature(EXTERNAL_PARAMETER_ENTITIES, false);
            factory.setFeature(LOAD_EXTERNAL_DTD, false);
            factory.setFeature(XINCLUDE, false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            setAttributeQuietly(factory, XMLConstants.ACCESS_EXTERNAL_DTD, "");
            setAttributeQuietly(factory, XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            return factory;
        } catch (ParserConfigurationException e) {
            throw new FhException("Cannot create XXE-safe DocumentBuilderFactory", e);
        }
    }

    /**
     * SAX factory without access to a DTD and external entities.
     */
    public static SAXParserFactory saxParserFactory() {
        try {
            SAXParserFactory factory = SAXParserFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature(DISALLOW_DOCTYPE_DECL, true);
            factory.setFeature(EXTERNAL_GENERAL_ENTITIES, false);
            factory.setFeature(EXTERNAL_PARAMETER_ENTITIES, false);
            factory.setFeature(LOAD_EXTERNAL_DTD, false);
            factory.setXIncludeAware(false);
            return factory;
        } catch (ParserConfigurationException | SAXException e) {
            throw new FhException("Cannot create XXE-safe SAXParserFactory", e);
        }
    }

    /**
     * Variant of {@link #documentBuilderFactory()} for application documents that may declare
     * entities in the internal DTD subset. External entities and external DTDs stay blocked.
     */
    public static DocumentBuilderFactory documentBuilderFactoryAllowInternalDtd() {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature(EXTERNAL_GENERAL_ENTITIES, false);
            factory.setFeature(EXTERNAL_PARAMETER_ENTITIES, false);
            factory.setFeature(LOAD_EXTERNAL_DTD, false);
            factory.setFeature(XINCLUDE, false);
            factory.setXIncludeAware(false);
            setAttributeQuietly(factory, XMLConstants.ACCESS_EXTERNAL_DTD, "");
            setAttributeQuietly(factory, XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            return factory;
        } catch (ParserConfigurationException e) {
            throw new FhException("Cannot create XXE-safe DocumentBuilderFactory", e);
        }
    }

    /**
     * SAX factory for application documents that may declare entities in the internal DTD subset
     * (e.g. FHDP outlines shortening form names with the &amp;pckg; entity). The DTD is processed,
     * but external entities and external DTDs are blocked, so XXE stays impossible.
     */
    public static SAXParserFactory saxParserFactoryAllowInternalDtd() {
        try {
            SAXParserFactory factory = SAXParserFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature(EXTERNAL_GENERAL_ENTITIES, false);
            factory.setFeature(EXTERNAL_PARAMETER_ENTITIES, false);
            factory.setFeature(LOAD_EXTERNAL_DTD, false);
            factory.setXIncludeAware(false);
            return factory;
        } catch (ParserConfigurationException | SAXException e) {
            throw new FhException("Cannot create XXE-safe SAXParserFactory", e);
        }
    }

    /**
     * StAX factory without DTD and external entity support.
     * Note: the JDK XMLInputFactory does not accept XMLConstants.FEATURE_SECURE_PROCESSING,
     * and the two settings below are sufficient (StAX then processes neither DTDs nor entities).
     */
    public static XMLInputFactory xmlInputFactory() {
        XMLInputFactory factory = XMLInputFactory.newInstance();
        try {
            factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
            factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        } catch (IllegalArgumentException e) {
            throw new FhException("Cannot create XXE-safe XMLInputFactory", e);
        }
        return factory;
    }

    /**
     * XSD schema factory that does not fetch external DTDs or imported schemas.
     * Local schemas (classpath, resolver) keep working as before.
     */
    public static SchemaFactory schemaFactory() {
        try {
            SchemaFactory factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            setPropertyQuietly(factory, XMLConstants.ACCESS_EXTERNAL_DTD, "");
            setPropertyQuietly(factory, XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            return factory;
        } catch (SAXException e) {
            throw new FhException("Cannot create XXE-safe SchemaFactory", e);
        }
    }

    /**
     * Transformation factory without access to an external DTD or stylesheets.
     */
    public static TransformerFactory transformerFactory() {
        TransformerFactory factory = TransformerFactory.newInstance();
        try {
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        } catch (TransformerConfigurationException e) {
            throw new FhException("Cannot create XXE-safe TransformerFactory", e);
        }
        setAttributeQuietly(factory, XMLConstants.ACCESS_EXTERNAL_DTD, "");
        setAttributeQuietly(factory, XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
        return factory;
    }

    /**
     * SAX source with an XXE-safe reader, used for JAXB unmarshalling which does not configure
     * the parser itself.
     */
    public static SAXSource source(InputStream inputStream) {
        return source(new InputSource(inputStream));
    }

    /**
     * SAX source for a file - the parser opens and closes the stream itself.
     */
    public static SAXSource source(File file) {
        return source(new InputSource(file.toURI().toString()));
    }

    /**
     * SAX source for a resource behind a URL - the parser opens and closes the stream itself.
     */
    public static SAXSource source(URL url) {
        return source(new InputSource(url.toExternalForm()));
    }

    /**
     * SAX source with an XXE-safe reader for character data.
     */
    public static SAXSource source(Reader reader) {
        return source(new InputSource(reader));
    }

    private static SAXSource source(InputSource inputSource) {
        try {
            XMLReader xmlReader = saxParserFactoryAllowInternalDtd().newSAXParser().getXMLReader();
            return new SAXSource(xmlReader, inputSource);
        } catch (ParserConfigurationException | SAXException e) {
            throw new FhException("Cannot create XXE-safe XMLReader", e);
        }
    }

    private static void setAttributeQuietly(DocumentBuilderFactory factory, String name, Object value) {
        try {
            factory.setAttribute(name, value);
        } catch (IllegalArgumentException e) {
            logger.debug("Parser does not support attribute {}: {}", name, e.getMessage());
        }
    }

    private static void setAttributeQuietly(TransformerFactory factory, String name, Object value) {
        try {
            factory.setAttribute(name, value);
        } catch (IllegalArgumentException e) {
            logger.debug("Transformer does not support attribute {}: {}", name, e.getMessage());
        }
    }

    private static void setPropertyQuietly(SchemaFactory factory, String name, Object value) {
        try {
            factory.setProperty(name, value);
        } catch (SAXException e) {
            logger.debug("Schema factory does not support property {}: {}", name, e.getMessage());
        }
    }
}
