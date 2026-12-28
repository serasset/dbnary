package org.getalp.dbnary.languages.eng;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.io.StringReader;
import org.junit.Test;

public class WikidataTermsTest {

  private final WikidataTerms terms =
      new WikidataTerms(new StringReader("Q42985\tIvan Pavlov\tIvan Pavlov\tRussian physiologist (1849–1936)\nQ1\tUniverse\t\t\n"));

  @Test
  public void answersEnglishLabelsDescriptionsAndEnwikiSitelinks() {
    assertEquals("Ivan Pavlov", terms.getLabel("Q42985", "en"));
    assertEquals("Ivan Pavlov", terms.getSitelink("Q42985", "enwiki"));
    assertEquals("Russian physiologist (1849–1936)", terms.getDescription("Q42985", "en"));
  }

  @Test
  public void unknownValuesAreNull() {
    assertNull(terms.getLabel("Q42985", "fr"));
    assertNull(terms.getSitelink("Q42985", null));
    assertNull(terms.getSitelink("Q42985", "frwiki"));
    assertNull(terms.getSitelink("Q1", "enwiki"));
    assertNull(terms.getDescription("Q1", "en"));
    assertNull(terms.getLabel("Q2", "en"));
  }
}
