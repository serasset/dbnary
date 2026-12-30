package org.getalp.dbnary.languages.eng;

import info.bliki.wiki.model.WikibaseProvider;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * English labels, descriptions and enwiki sitelinks of the Wikidata items used by English
 * Wiktionary templates such as {{person}} and {{nickname}} (#197). The table is generated with
 * {@code dbnary wikidata-terms} (TSV: id, label, enwiki title, description; empty = unknown).
 */
public class WikidataTerms implements WikibaseProvider {

  public static final String RESOURCE = "wikidata_terms.tsv";

  private static WikidataTerms shared;

  private final Map<String, String[]> terms = new HashMap<>();

  public static synchronized WikidataTerms shared() {
    if (null == shared) {
      try (InputStream in = WikidataTerms.class.getResourceAsStream(RESOURCE)) {
        shared = null == in ? new WikidataTerms(Reader.nullReader()) : new WikidataTerms(new InputStreamReader(in, StandardCharsets.UTF_8));
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }
    return shared;
  }

  public WikidataTerms(Reader tsv) {
    new BufferedReader(tsv).lines().map(l -> l.split("\t", -1)).filter(f -> f.length == 4).forEach(f -> terms.put(f[0], f));
  }

  private String get(String id, int field) {
    String[] f = terms.get(id);
    return null == f || f[field].isEmpty() ? null : f[field];
  }

  @Override
  public String getLabel(String id, String lang) {
    return "en".equals(lang) ? get(id, 1) : null;
  }

  @Override
  public String getSitelink(String id, String globalSiteId) {
    return "enwiki".equals(globalSiteId) ? get(id, 2) : null;
  }

  @Override
  public String getDescription(String id, String lang) {
    return "en".equals(lang) ? get(id, 3) : null;
  }
}
