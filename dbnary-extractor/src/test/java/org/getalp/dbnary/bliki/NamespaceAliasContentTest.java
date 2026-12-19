package org.getalp.dbnary.bliki;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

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

  // The same source, with the namespace table of its dump's siteinfo
  private static final WiktionaryPageSource SOURCE_WITH_SITEINFO = new WiktionaryPageSource() {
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

    @Override
    public Map<Integer, String> getSiteNamespaces() {
      return Map.of(100, "Appendix", 101, "Appendix talk", 118, "Reconstruction", 119, "Reconstruction talk", 828, "Module");
    }
  };

  // Without siteinfo, the model falls back to bliki's enwiktionary profile
  @Test
  void testPagesInWikiSpecificNamespacesAreFound() throws Exception {
    assertPagesFound(new DbnaryWikiModel(SOURCE, Locale.ENGLISH, "/${image}", "/${title}"));
  }

  @Test
  void testPagesInWikiSpecificNamespacesAreFoundWithSiteinfo() throws Exception {
    DbnaryWikiModel m = new DbnaryWikiModel(SOURCE_WITH_SITEINFO, Locale.ENGLISH, "/${image}", "/${title}");
    assertEquals(100, m.getNamespace().getNamespace("Appendix").getId());
    assertNull(m.getNamespace().getNamespace("Portal"));
    assertPagesFound(m);
  }

  private static void assertPagesFound(DbnaryWikiModel m) throws Exception {
    for (Map.Entry<String, String> e : PAGES.entrySet()) {
      ParsedPageName p = ParsedPageName.parsePageName(m, e.getKey(), m.getNamespace().getMain(), false, true);
      assertEquals(e.getKey(), p.fullPagename());
      assertEquals(e.getValue(), m.getRawWikiContent(p, new HashMap<>()), e.getKey());
    }
  }
}
