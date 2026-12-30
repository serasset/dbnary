package org.getalp.dbnary.bliki;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Locale;
import org.junit.jupiter.api.Test;

class PrepareForTransclusionTest {

  private final DbnaryWikiModel model = new DbnaryWikiModel(Locale.ENGLISH, "/", "/");

  private String transclude(String text) {
    return model.prepareForTransclusion(text);
  }

  @Test
  void templateOrdinalIssue184() {
    assertEquals("{{#invoke:ordinal|ordinal}}", transclude("{{SAFESUBST:<noinclude />#invoke:ordinal|ordinal}}<noinclude>{{documentation}}</noinclude>"));
  }

  @Test
  void substModifiersAreCaseInsensitive() {
    assertEquals("{{foo}}", transclude("{{safesubst:foo}}"));
    assertEquals("{{foo}}", transclude("{{subst:foo}}"));
    assertEquals("{{foo}}", transclude("{{Safesubst:foo}}"));
    assertEquals("{{foo}}", transclude("{{SUBST:foo}}"));
    assertEquals("{{ foo}}", transclude("{{ subst:foo}}"));
    assertEquals("{{#if:x|y}}", transclude("{{SAFESUBST:#if:x|y}}"));
  }

  @Test
  void selfClosingInclusionTagsAreIgnored() {
    assertEquals("ab", transclude("a<noinclude/>b"));
    assertEquals("ab", transclude("a<includeonly />b"));
    assertEquals("ab", transclude("a<onlyinclude/>b"));
  }

  @Test
  void allNoincludePartsAreRemoved() {
    assertEquals("a b c", transclude("a <noinclude>x</noinclude>b <NoInclude >y</noinclude >c"));
    assertEquals("a ", transclude("a <noinclude>unclosed doc"));
  }

  @Test
  void onlyTheOnlyincludePartsAreKept() {
    assertEquals("ab", transclude("x<onlyinclude>a</onlyinclude>y<onlyinclude>b</onlyinclude>z"));
    assertEquals("a", transclude("x<onlyinclude>a<noinclude>doc</noinclude></onlyinclude>y"));
  }

  @Test
  void includeonlyTagsAreDroppedButNotTheirContent() {
    assertEquals("a x b y", transclude("a <includeonly>x</includeonly> b <IncludeOnly>y</includeonly>"));
  }
}
