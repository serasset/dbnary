package org.getalp.dbnary.api;

import java.util.Map;

public interface WiktionaryPageSource {

  String getTextOfPageWithRedirects(String key);

  String getTextOfPage(String key);

  String getFullXmlForPage(String key);

  /**
   * @return the namespace table (number to local name) of the wiki, as found in the siteinfo of its
   *         dump; empty if unknown
   */
  default Map<Integer, String> getSiteNamespaces() {
    return Map.of();
  }
}
