package org.getalp.dbnary.languages.deu;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashSet;
import java.util.Map.Entry;
import java.util.Set;
import org.getalp.dbnary.languages.deu.GermanInflectionData.Cas;
import org.getalp.dbnary.languages.deu.GermanInflectionData.InflectionType;
import org.getalp.dbnary.morphology.InflectedFormSet;
import org.getalp.dbnary.morphology.InflectionData;
import org.junit.jupiter.api.Test;

/** Articles and parentheses are stripped from German noun forms (#188). */
class GermanSubstantiveDeklinationTableExtractorTest {

  // Cells as rendered by the extractor for the 2026-12-01 dump.
  private static InflectedFormSet parse(String header, String nom, String gen, String dat) {
    String html = "<table><tr><th></th><th>" + header + "</th></tr>" + "<tr><th>Nominativ</th><td>" + nom + "</td></tr>" + "<tr><th>Genitiv</th><td>" + gen
        + "</td></tr>" + "<tr><th>Dativ</th><td>" + dat + "</td></tr></table>";
    return new GermanSubstantiveDeklinationTableExtractor().parseHTML(html, "test");
  }

  private static Set<String> forms(InflectedFormSet set, Cas cas, InflectionType type) {
    Set<String> res = new HashSet<>();
    for (Entry<InflectionData, Set<String>> e : set) {
      GermanInflectionData d = (GermanInflectionData) e.getKey();
      if (d.cas == cas && d.inflectionType == type) {
        res.addAll(e.getValue());
      }
    }
    return res;
  }

  @Test
  void commonNounHasNoArticleAndNoInflectionType() {
    InflectedFormSet f = parse("Singular", "der Pilz", "des Pilzes", "dem Pilz<br>dem Pilze");
    assertEquals(Set.of("Pilz"), forms(f, Cas.NOMINATIF, InflectionType.NOTHING));
    assertEquals(Set.of("Pilz", "Pilze"), forms(f, Cas.DATIF, InflectionType.NOTHING));
    assertEquals(Set.of(), forms(f, Cas.DATIF, InflectionType.STRONG));
  }

  @Test
  void surnameArticleLessFormsAreStrong() {
    InflectedFormSet f = parse("Singular m", "der Pilz<br><small>(Pilz)</small>", "des Pilz<br>Pilz’", "dem Pilz<br><small>(Pilz)</small>");
    assertEquals(Set.of("Pilz"), forms(f, Cas.DATIF, InflectionType.NOTHING));
    assertEquals(Set.of("Pilz"), forms(f, Cas.DATIF, InflectionType.STRONG));
    assertEquals(Set.of("Pilz"), forms(f, Cas.GENITIF, InflectionType.NOTHING));
    assertEquals(Set.of("Pilz’"), forms(f, Cas.GENITIF, InflectionType.STRONG));
  }

  @Test
  void toponymOptionalAndParenthesizedArticles() {
    InflectedFormSet f = parse("Singular", "(das) Berlin", "<small>(des Berlin)<br>(des Berlins)</small><br>Berlins", "(dem) Berlin");
    assertEquals(Set.of("Berlin"), forms(f, Cas.NOMINATIF, InflectionType.NOTHING));
    assertEquals(Set.of("Berlin", "Berlins"), forms(f, Cas.GENITIF, InflectionType.NOTHING));
    assertEquals(Set.of("Berlins"), forms(f, Cas.GENITIF, InflectionType.STRONG));
  }

  @Test
  void mixedDeclensionDeterminersAndUnknownFormsAreDropped() {
    InflectedFormSet f = parse("Singular", "ein Angestellter", "keines Angestellten", "die ?");
    assertEquals(Set.of("Angestellter"), forms(f, Cas.NOMINATIF, InflectionType.NOTHING));
    assertEquals(Set.of("Angestellten"), forms(f, Cas.GENITIF, InflectionType.NOTHING));
    assertEquals(Set.of(), forms(f, Cas.DATIF, InflectionType.NOTHING));
  }
}
