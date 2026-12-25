package org.getalp.dbnary.languages.rus;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Locale;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.vocabulary.DCTerms;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.SKOS;
import org.getalp.dbnary.ExtractionFeature;
import org.getalp.dbnary.api.WiktionaryPageSource;
import org.junit.jupiter.api.Test;

public class RussianDefinitionExtractorWikiModelTest {

  /** Only provides a simplified {{пример}}: "◆ text" or a message when the text is missing. */
  private static final WiktionaryPageSource TEMPLATES = new WiktionaryPageSource() {
    @Override
    public String getTextOfPageWithRedirects(String key) {
      return getTextOfPage(key);
    }

    @Override
    public String getTextOfPage(String key) {
      return key.endsWith(":пример") ? "{{#if:{{{1|}}}|◆ {{{1}}}|Отсутствует пример}} {{{автор|}}}, {{{титул|}}}" : null;
    }

    @Override
    public String getFullXmlForPage(String key) {
      return null;
    }
  };

  @Test
  public void citationOfAnExampleContainingMath() {
    WiktionaryDataHandler wdh = new WiktionaryDataHandler("rus", null);
    wdh.initializePageExtraction("радиан");
    wdh.initializeLanguageSection("ru");
    wdh.initializeLexicalEntry("сущ");
    RussianDefinitionExtractorWikiModel model = new RussianDefinitionExtractorWikiModel(wdh, TEMPLATES, new Locale("ru"), "", "");
    model.setPageName("радиан");
    model.parseDefinition("единица {{пример|угол <math>D = \\frac{B}{2\\mathrm{tg}\\,\\frac{\\alpha}{2}}</math> мал|автор=Иванов|титул=Дальномер}}", 1);

    Model m = wdh.getEndolexFeatureBox(ExtractionFeature.MAIN);
    Resource sense = m.listSubjectsWithProperty(RDF.type, m.createResource("http://www.w3.org/ns/lemon/ontolex#LexicalSense")).next();
    Resource example = sense.getPropertyResourceValue(SKOS.example);
    assertEquals("угол D = \\frac{B}{2\\mathrm{tg}\\,\\frac{\\alpha}{2}} мал", example.getProperty(RDF.value).getString());
    assertEquals("Иванов, Дальномер", example.getProperty(DCTerms.bibliographicCitation).getString());
  }
}
