package org.getalp.dbnary.bliki;

import static org.junit.jupiter.api.Assertions.assertEquals;

import info.bliki.wiki.filter.ParsedPageName;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.getalp.dbnary.api.WiktionaryPageSource;
import org.junit.jupiter.api.Test;

class NamespaceAliasContentTest {

  private static final Map<String, String> PAGES = Map.of("Appendix:Glossary", "glossary", "Reconstruction:Proto-Germanic/hrabnaz", "raven");

  private static final WiktionaryPageSource SOURCE = new WiktionaryPageSource() {
    @Override
    public String getTextOfPageWithRedirects(String key) {
      return PAGES.get(key);
    }

    @Override
    public String getTextOfPage(String key) {
      return PAGES.get(key);
    }

    @Override
    public String getFullXmlForPage(String key) {
      return null;
    }
  };

  // bliki resolves Appendix: to the Portal namespace and Reconstruction: to Draft
  @Test
  void testPagesInAliasedNamespacesAreFound() throws Exception {
    DbnaryWikiModel m = new DbnaryWikiModel(SOURCE, Locale.ENGLISH, "/${image}", "/${title}");
    for (Map.Entry<String, String> e : PAGES.entrySet()) {
      ParsedPageName p = ParsedPageName.parsePageName(m, e.getKey(), m.getNamespace().getMain(), false, true);
      assertEquals(e.getValue(), m.getRawWikiContent(p, new HashMap<>()), e.getKey());
    }
  }
}
