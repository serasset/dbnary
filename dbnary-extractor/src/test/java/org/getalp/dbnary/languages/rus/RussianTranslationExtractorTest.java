package org.getalp.dbnary.languages.rus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.TreeMap;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.Statement;
import org.apache.jena.vocabulary.RDF;
import org.getalp.dbnary.DBnaryOnt;
import org.getalp.dbnary.ExtractionFeature;
import org.junit.jupiter.api.Test;

public class RussianTranslationExtractorTest {

  private static Model model;

  /** writtenForm -> usage ("" when absent), for the translations of one перев-блок value. */
  private static Map<String, String> translations(String value) {
    WiktionaryDataHandler wdh = new WiktionaryDataHandler("rus", null);
    wdh.initializePageExtraction("тест");
    wdh.initializeLanguageSection("ru");
    wdh.initializeLexicalEntry("сущ");
    new RussianTranslationExtractor(wdh).parseTranslationBlock("тест", "{{перев-блок|смысл\n|abq=\n|de=" + value + "\n}}");
    model = wdh.getEndolexFeatureBox(ExtractionFeature.MAIN);
    Map<String, String> res = new TreeMap<>();
    for (Resource t : model.listSubjectsWithProperty(RDF.type, DBnaryOnt.Translation).toList()) {
      Statement u = t.getProperty(DBnaryOnt.usage);
      res.put(t.getProperty(DBnaryOnt.writtenForm).getString(), u == null ? "" : u.getString());
    }
    return res;
  }

  @Test
  public void tTemplatesGiveTheWrittenForm() {
    assertEquals(Map.of("och", "", "men", ""), translations("{{t|sv|och}}, {{t|sv|men}}"));
    assertEquals(Map.of("ахінея", "f"), translations("{{t|uk|ахінея|f}}"));
    assertEquals(Map.of("день", "m"), translations("{{с|uk|день}} {{m}}"));
    assertEquals(Map.of("نوفوسيبيرسك", "nūfūsībīrsk"), translations("{{t|ar|نوفوسيبيرسك|tr=nūfūsībīrsk}}"));
  }

  @Test
  public void linkTargetIsUsedAndDeclensionTailsAreUsage() {
    assertEquals(Map.of("galimatías", "m"), translations("[[galimatías|galimat<u>í</u>as]] {{m}}"));
    assertEquals(Map.of("Quatsch", "m -es", "Gefasel", "n -s"), translations("[[Quatsch]] {{m}} -es, -, [[Gefasel|Gef<u>a</u>sel]] {{n}} -s, -."));
    assertEquals(Map.of("Fubbes", "регион. тж. m ="), translations("''регион. тж.'' [[Fubbes|F<u>u</u>bbes]] {{m}} ="));
  }

  @Test
  public void declensionTailItemsAndInnerWordsIssue91() {
    assertEquals(Map.of("Eisscholle", "f =", "Eisstück", ""), translations("[[Eisscholle]] {{f}} =, -n, [[Eisstück]]"));
    assertEquals(Map.of("floe", "(ice)", "sheet of ice", ""), translations("([[ice]]) [[floe]]; [[sheet]] of [[ice]]"));
    assertEquals(Map.of("-ness", ""), translations("-ness"));
  }

  @Test
  public void parenthesesAndPrefixesAreUsage() {
    assertEquals(Map.of("häntä", "(кошки, собаки итп)", "pyrstö", "(птиц и рыб)", "saparo", "(свиньи)"),
        translations("[[häntä]] (кошки, собаки {{итп}}), [[pyrstö]] (птиц и рыб), (свиньи) [[saparo]]"));
    assertEquals(Map.of("krepieren", "груб.", "verrecken", ""), translations("{{груб.|-}}: {{t|de|krepieren}}, {{t|de|verrecken}}"));
    assertEquals(Map.of("beim Scheißen sein", "(фам.)"), translations("[[beim]] [[Scheißen]] [[sein]] ({{фам.|-}})"));
  }

  @Test
  public void scriptWrappersAndPlainText() {
    assertEquals(Map.of("снѣгъ", "m"), translations("{{Cyrs|[[снѣгъ]]}} {{m}}"));
    assertEquals(Map.of("вода", "f"), translations("{{Cyrs|[[#Древнерусский|вода]]}} {{f}}"));
    assertEquals(Map.of("plain text", ""), translations("plain text"));
    assertEquals(Map.of("Candelora", "prefix=la|f", "Presentazione del Signore", "prefix=la"),
        translations("la [[Candelora]] {{f}}, la [[Presentazione del Signore]]"));
    assertEquals(Map.of("benehmen", "prefix=sich"), translations("sich [[benehmen|ben<u>e</u>hmen]]"));
    assertEquals(Map.of(), translations("-, ?"));
  }

  @Test
  public void glossIsAttached() {
    translations("{{t|sv|och}}");
    Resource t = model.listSubjectsWithProperty(RDF.type, DBnaryOnt.Translation).next();
    assertTrue(t.hasProperty(DBnaryOnt.gloss));
  }

  @Test
  public void otherTranslationTemplates() {
    assertEquals(Map.of("жүзеге асыру", "", "іске асыру", ""), translations("{{т|kk|жүзеге асыру}}, {{т|kk|іске асыру}}"));
    assertEquals(Map.of("seboreo", ""), translations("{{+t|eo|seboreo}}"));
    assertEquals(Map.of("sparhawk", ""), translations("{{l|en|sparhawk}}"));
    assertEquals(Map.of("Діана", ""), translations("{{lang|uk|Діана}}"));
    assertEquals(Map.of("пройма", ""), translations("{{|be|пройма}}"));
    assertEquals(Map.of("mi", ""), translations("{{term|mi|lang=eo}}"));
    assertEquals(Map.of("รับประกัน", "ráp-bprà-gan"), translations("{{th|รับประกัน|tr=ráp-bprà-gan}}"));
  }

  @Test
  public void pageNameTemplates() {
    assertEquals(Map.of("тест", ""), translations("{{as ru}}"));
    assertEquals(Map.of("тест", "m"), translations("{{t|uk|{{PAGENAME}}|m}}"));
  }

  @Test
  public void moreWrappersAndSuffixes() {
    assertEquals(Map.of("ꙗ҆по́нїѧ", ""), translations("{{Chu-cyrs|[[ꙗ҆по́нїѧ]]}}"));
    assertEquals(Map.of("мѣсто", ""), translations("{{Cyrl|[[мѣсто]]}}"));
    assertEquals(Map.of("make public", ""), translations("{{выдел|make public}}"));
    assertEquals(Map.of("手淫する", "", "手こきする", ""), translations("{{t|ja|手淫}}{{Jpan|する}}, {{t|ja|手こき}}{{Jpan|する}}"));
  }

  @Test
  public void qualifierTextAndInvisibleMarksInNames() {
    assertEquals(Map.of("Haus", "veraltet"), translations("[[Haus]] {{qualifier|veraltet}}"));
    assertEquals(Map.of("Haus", "m"), translations("[[Haus]] {{m\u200e}}"));
  }
}
