package org.getalp.wiktionary;

import java.io.File;
import java.io.StringReader;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import org.codehaus.stax2.XMLInputFactory2;
import org.codehaus.stax2.XMLStreamReader2;
import org.getalp.dbnary.OffsetValue;

public class WiktionaryIndexer {

  public static final String pageTag = "page";
  public static final String titleTag = "title";
  public static final String namespaceTag = "namespace";

  public static final XMLInputFactory2 xmlif;

  static {
    try {
      xmlif = (XMLInputFactory2) XMLInputFactory2.newInstance();
      xmlif.setProperty(XMLInputFactory.IS_VALIDATING, Boolean.FALSE);
      xmlif.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
      xmlif.setProperty(XMLInputFactory2.P_PRESERVE_LOCATION, Boolean.TRUE);
    } catch (Exception ex) {
      System.err.println("Cannot intialize XMLInputFactory while classloading WiktionaryIndexer.");
      throw new RuntimeException("Cannot initialize XMLInputFactory", ex);
    }
  }

  public static void createIndex(Path dump, Map<String, OffsetValue> map) throws WiktionaryIndexerException {
    createIndex(dump, map, null);
  }

  /**
   * Reads the namespace table (number to local name) of the dump's siteinfo, stopping at the first
   * page.
   */
  public static Map<Integer, String> readSiteNamespaces(Path dump) throws WiktionaryIndexerException {
    Map<Integer, String> namespaces = new TreeMap<>();
    createIndex(dump, null, namespaces);
    return namespaces;
  }

  /**
   * Indexes the pages of the dump into map (if not null) and collects the siteinfo namespace table
   * into siteNamespaces (if not null). With a null map, parsing stops at the first page.
   */
  public static void createIndex(Path dump, Map<String, OffsetValue> map, Map<Integer, String> siteNamespaces) throws WiktionaryIndexerException {

    // create new XMLStreamReader

    long starttime = System.currentTimeMillis();
    int nbPages = 0;

    XMLStreamReader2 xmlr = null;
    try {
      // pass the file name. all relative entity references will be
      // resolved against this as base URI.
      xmlr = xmlif.createXMLStreamReader(dump.toFile());

      // check if there are more events in the input stream
      long boffset = 0;
      String title = "";
      while (xmlr.hasNext()) {
        xmlr.next();
        if (nbPages == 0 && siteNamespaces != null && xmlr.isStartElement() && xmlr.getLocalName().equals(namespaceTag)) {
          String key = xmlr.getAttributeValue(null, "key");
          siteNamespaces.put(Integer.valueOf(key), xmlr.getElementText());
        } else if (xmlr.isStartElement() && xmlr.getLocalName().equals(pageTag)) {
          if (map == null) {
            break;
          }
          boffset = xmlr.getLocationInfo().getStartingCharOffset();
          title = "";
          nbPages++;
        } else if (xmlr.isStartElement() && xmlr.getLocalName().equals(titleTag)) {
          title = xmlr.getElementText();
        } else if (xmlr.isEndElement() && xmlr.getLocalName().equals(pageTag)) {
          long eoffset = xmlr.getLocationInfo().getEndingCharOffset();
          if (!title.equals("")) {
            map.put(title, new OffsetValue(boffset, (int) (eoffset - boffset)));
          }
        }
      }
    } catch (XMLStreamException ex) {
      System.out.println(ex.getMessage());

      if (ex.getNestedException() != null) {
        ex.getNestedException().printStackTrace();
      }
      throw new WiktionaryIndexerException("XML Stream Exception", ex);
    } catch (Exception ex) {
      ex.printStackTrace();
      throw new WiktionaryIndexerException("XML Stream Exception", ex);
    } finally {
      try {
        if (xmlr != null) {
          xmlr.close();
        }
      } catch (XMLStreamException ex) {
        ex.printStackTrace();
      }
    }

    long endtime = System.currentTimeMillis();
    System.out.println(" Parsing Time = " + (endtime - starttime) + "; " + nbPages + " pages parsed.");
  }

  public static String getTextElementContent(String wiktionaryPageContent) {
    if (wiktionaryPageContent == null) {
      return null;
    }
    StringReader sr = new StringReader(wiktionaryPageContent);
    XMLStreamReader xmlr = null;
    try {
      xmlr = xmlif.createXMLStreamReader(sr);

      // check if there are more events in the input stream
      while (xmlr.hasNext()) {
        xmlr.next();
        if (xmlr.isStartElement() && xmlr.getLocalName().equals("text")) {
          return xmlr.getElementText();
        } else if (xmlr.isStartElement() && xmlr.getLocalName().equals("redirect")) {
          String target = xmlr.getAttributeValue("", "title");
          return "#REDIRECT [[" + target + "]]";
        }
      }
    } catch (XMLStreamException ex) {
      System.out.println(ex.getMessage());

      if (ex.getNestedException() != null) {
        ex.getNestedException().printStackTrace();
      }
    } catch (Exception ex) {
      ex.printStackTrace();
    } finally {
      try {
        if (xmlr != null) {
          xmlr.close();
        }
      } catch (XMLStreamException ex) {
        ex.printStackTrace();
      }
    }
    // This happens only when no text element is found in the page.
    return null;
  }

}
