package org.getalp.dbnary.languages.kur;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.SKOS;
import org.getalp.dbnary.DBnaryOnt;
import org.getalp.dbnary.ExtractionFeature;
import org.junit.jupiter.api.Test;

public class WiktionaryExtractorTest {

  private static Model extractPage(String title, String page) {
    WiktionaryDataHandler wdh = new WiktionaryDataHandler("kur", null);
    WiktionaryExtractor we = new WiktionaryExtractor(wdh);
    we.setWiktionaryIndex(null);
    we.extractData(title, page);
    return wdh.getEndolexFeatureBox(ExtractionFeature.MAIN);
  }

  /** Nym targets (last URI segment) per source (last URI segment). */
  private static Map<String, Set<String>> nyms(Model m, Property relation) {
    return m.listStatements(null, relation, (RDFNode) null).toList().stream().collect(
        Collectors.groupingBy(st -> tail(st.getSubject().getURI()), Collectors.mapping(st -> tail(st.getObject().asResource().getURI()), Collectors.toSet())));
  }

  private static String tail(String uri) {
    return uri.substring(uri.lastIndexOf('/') + 1);
  }

  private static Set<String> examples(Model m) {
    return m.listObjectsOfProperty(SKOS.example).toList().stream().map(n -> n.asResource().getProperty(RDF.value).getString().trim())
        .collect(Collectors.toSet());
  }

  /** Synonyms and antonyms given below the definitions (#84), from 'îşaret', 'zengil' and 'rind'. */
  @Test
  public void testInlineNymsAreAttachedToTheirSense() {
    String page = """
        == {{ziman|ku}} ==

        === Navdêr ===
        {{navdêr|ku|z=m}}
        # [[nîşan|Nîşandana]] yan [[diyar]]kirina bi [[dest]]î.
        #: {{hevmaneyên peyvê|ku|nîşan|elamet|cuda2=xx}}
        # Wateya duyem.
        #: {{hevmane|ku|zeng}} [[zîl]].
        #: {{dijmane|ku|bed|xirab}}
        #: {{dijmane|en|bad}}
        # Wateya sêyem.
        #: Mînakek bi [[peyv]]an.
        #: {{hîpernîm|ku|nîşe}}
        #: {{jêrnav|ku|sînyal}}
        #: {{termên koordîne|ku|hêma}}
        """;
    Model m = extractPage("îşaret", page);

    assertEquals(Map.of("__ws_1_îşaret__Navdêr__1", Set.of("nîşan", "elamet"), "__ws_2_îşaret__Navdêr__1", Set.of("zeng", "zîl")), nyms(m, DBnaryOnt.synonym));
    assertEquals(Map.of("__ws_2_îşaret__Navdêr__1", Set.of("bed", "xirab")), nyms(m, DBnaryOnt.antonym));
    // redirects (hîpernîm -> jornav) are handled; coordinate terms have no DBnary relation
    assertEquals(Map.of("__ws_3_îşaret__Navdêr__1", Set.of("nîşe")), nyms(m, DBnaryOnt.hypernym));
    assertEquals(Map.of("__ws_3_îşaret__Navdêr__1", Set.of("sînyal")), nyms(m, DBnaryOnt.hyponym));
    // nym lines are no longer registered as examples; real examples still are
    assertEquals(Set.of("Mînakek bi peyvan."), examples(m));
  }

  /** Words given before a nym template are examples, not nyms ('ber-'). */
  @Test
  public void testLinksBeforeNymTemplateStayAnExample() {
    String page = """
        == {{ziman|ku}} ==

        === Pêşgir ===
        {{pêşgir|ku}}
        # Wateya yekem.
        #: [[berpirs]], [[berguman]] {{hevmane|ku|-bar}}
        """;
    Model m = extractPage("ber-", page);

    assertEquals(Map.of("__ws_1_ber-__Pêşgir__1", Set.of("-bar")), nyms(m, DBnaryOnt.synonym));
    assertEquals(Set.of("berpirs, berguman"), examples(m));
  }
}
