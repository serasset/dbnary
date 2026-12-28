package org.getalp.dbnary.cli;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import org.codehaus.stax2.XMLInputFactory2;
import org.codehaus.stax2.XMLStreamReader2;
import org.getalp.dbnary.cli.mixins.WiktionaryIndexMixin;
import org.getalp.wiktionary.WikidataTermsFetcher;
import org.getalp.wiktionary.WikidataTermsFetcher.Terms;
import org.getalp.wiktionary.WiktionaryIndexer;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParentCommand;

@Command(name = "wikidata-terms", mixinStandardHelpOptions = true, header = "Fetch the Wikidata terms used by English Wiktionary templates.",
    description = "Collects the Wikidata ids given to {{person}}, {{nickname}} and {{coinage}} in the main namespace of an English "
        + "Wiktionary dump, fetches their English label, enwiki sitelink and English description from the Wikidata API, and "
        + "writes them as a TSV file (the wikidata_terms.tsv resource of the English extractor).")
public class FetchWikidataTerms implements Callable<Integer> {

  private static final Pattern COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);
  private static final Pattern QID_USE = Pattern.compile("\\{\\{\\s*(?:person|nickname|coinage|coin|coined)\\s*\\|[^}]*?\\b(Q\\d+)\\b");

  @ParentCommand
  protected DBnary parent;
  @Mixin
  WiktionaryIndexMixin wi;

  @Option(names = {"-o", "--output"}, description = "the TSV file to write.", required = true)
  File output;

  @Override
  public Integer call() throws IOException, XMLStreamException {
    TreeSet<String> qids = collectIds();
    System.err.println(qids.size() + " Wikidata ids found, fetching their terms.");
    Map<String, Terms> terms;
    try (WikidataTermsFetcher fetcher = new WikidataTermsFetcher()) {
      terms = fetcher.fetch(qids);
    }
    try (PrintWriter out = new PrintWriter(output, StandardCharsets.UTF_8)) {
      terms.forEach((id, t) -> out.println(String.join("\t", id, clean(t.label()), clean(t.enwiki()), clean(t.description()))));
    }
    System.err.println(terms.size() + " items written to " + output);
    return 0;
  }

  private TreeSet<String> collectIds() throws XMLStreamException {
    XMLInputFactory2 xmlif = (XMLInputFactory2) XMLInputFactory2.newInstance();
    xmlif.setProperty(XMLInputFactory.IS_VALIDATING, Boolean.FALSE);
    xmlif.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
    TreeSet<String> qids = new TreeSet<>();
    XMLStreamReader2 xmlr = xmlif.createXMLStreamReader(wi.getDumpFile());
    try {
      String title = "";
      while (xmlr.hasNext()) {
        xmlr.next();
        if (xmlr.isStartElement() && xmlr.getLocalName().equals(WiktionaryIndexer.titleTag)) {
          title = xmlr.getElementText();
        } else if (xmlr.isStartElement() && xmlr.getLocalName().equals("text") && !title.contains(":")) {
          Matcher m = QID_USE.matcher(COMMENT.matcher(xmlr.getElementText()).replaceAll(""));
          while (m.find()) {
            qids.add(m.group(1));
          }
        }
      }
    } finally {
      xmlr.close();
    }
    return qids;
  }

  private static String clean(String s) {
    return Objects.toString(s, "").replaceAll("[\t\r\n]+", " ");
  }
}
