package org.getalp.dbnary.languages.kur;

import org.apache.jena.rdf.model.Resource;
import org.getalp.LangTools;
import org.getalp.dbnary.ExtractionFeature;
import org.getalp.dbnary.languages.AbstractWiktionaryExtractor;
import org.getalp.dbnary.api.IWiktionaryDataHandler;
import org.getalp.dbnary.api.WiktionaryPageSource;
import org.getalp.dbnary.bliki.ExpandAllWikiModel;
import org.getalp.dbnary.wiki.ClassBasedFilter;
import org.getalp.dbnary.wiki.WikiEventFilter.Action;
import org.getalp.dbnary.wiki.WikiEventsSequence;
import org.getalp.dbnary.wiki.WikiText;
import org.getalp.dbnary.wiki.WikiText.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.regex.Pattern;

/**
 * @author Ayouba Deba
 */
public class WiktionaryExtractor extends AbstractWiktionaryExtractor {

  private final Logger log = LoggerFactory.getLogger(WiktionaryExtractor.class);

  protected final static String languageSectionPatternString = "^={2}\\s*\\{\\{([^=]+)\\}\\}\\s*={2}";

  public WiktionaryExtractor(IWiktionaryDataHandler wdh) {
    super(wdh);
  }

  protected final static Pattern languageSectionPattern;
  protected final static HashSet<String> partOfSpeechMarkers;
  private DefinitionExpanderWikiModel definitionExpander;
  private ExpandAllWikiModel pronunciationExpander;

  static {

    languageSectionPattern = Pattern.compile(languageSectionPatternString, Pattern.MULTILINE);

    partOfSpeechMarkers = new HashSet<>(40);

    partOfSpeechMarkers.add("Navdêr");
    partOfSpeechMarkers.add("Serenav");
    partOfSpeechMarkers.add("Lêker");
    partOfSpeechMarkers.add("Hoker");
    partOfSpeechMarkers.add("Cînav");
    partOfSpeechMarkers.add("Baneşan");
    partOfSpeechMarkers.add("Daçek");
    partOfSpeechMarkers.add("Pêşdaçek");
    partOfSpeechMarkers.add("Paşdaçek");
    partOfSpeechMarkers.add("Bazinedaçek");
    partOfSpeechMarkers.add("Girêdek");
    partOfSpeechMarkers.add("Artîkel");
    partOfSpeechMarkers.add("Navgir");
    partOfSpeechMarkers.add("Paşgir");
    partOfSpeechMarkers.add("Pêşgir");
    // partOfSpeechMarkers.add("Reh");
    // partOfSpeechMarkers.add("Rehekî lêkerê");
    partOfSpeechMarkers.add("Biwêj");
    partOfSpeechMarkers.add("Hevok");
    partOfSpeechMarkers.add("Gotineke pêşiyan");
    partOfSpeechMarkers.add("Hejmar");
    partOfSpeechMarkers.add("Tîp");
    partOfSpeechMarkers.add("Sembol");
    partOfSpeechMarkers.add("Kurtenav");
    partOfSpeechMarkers.add("Rengdêr"); // adjectif
  }

  @Override
  public void setWiktionaryIndex(WiktionaryPageSource wi) {
    super.setWiktionaryIndex(wi);
    definitionExpander = new DefinitionExpanderWikiModel(wi, Locale.forLanguageTag("ku"), "/images", "/link");
    pronunciationExpander = new ExpandAllWikiModel(wi, Locale.forLanguageTag("ku"), "/images", "/link");

  }

  public void extractData() {
    wdh.initializePageExtraction(getWiktionaryPageName());
    definitionExpander.setPageName(getWiktionaryPageName());
    pronunciationExpander.setPageName(getWiktionaryPageName());

    WikiText page = new WikiText(getWiktionaryPageName(), pageContent);
    page.headers(2).stream().map(Token::asHeading).forEach(h -> {
      WikiSection section2 = h.getSection();
      String lang = getHeaderLanguage(h);
      if (lang != null) {
        extractLanguageData(lang, section2.getContent());
      }
    });

    // Matcher languageFilter = languageSectionPattern.matcher(pageContent);
    // while (languageFilter.find() && !languageFilter.group(1).equals("ziman|ku")) {
    // }
    // // Either the filter is at end of sequence or on German language header.
    // if (languageFilter.hitEnd()) {
    // // There is no Turkish data in this page.
    // return;
    // }
    // int kurdeSectionStartOffset = languageFilter.end();
    // // Advance till end of sequence or new language section
    // // WHY filter on section level ?: while (languageFilter.find() && (languageFilter.start(1) -
    // // languageFilter.start()) != 2) {
    // languageFilter.find();
    // // languageFilter.find();
    // int kurdeSectionEndOffset =
    // languageFilter.hitEnd() ? pageContent.length() : languageFilter.start();
    //
    // extractKurdishData(kurdeSectionStartOffset, kurdeSectionEndOffset);
    wdh.finalizePageExtraction();
  }

  private void extractLanguageData(String lang, WikiContent content) {
    String l2 = LangTools.getShortCode(lang);
    if (l2 == null)
      return;
    if (null == wdh.getExolexFeatureBox(ExtractionFeature.MAIN) && !wdh.getExtractedLanguage().equals(l2)) {
      return;
    }

    wdh.initializeLanguageSection(l2);
    for (Token evt : content.headers(3)) {
      WikiSection section = evt.asHeading().getSection();
      String header = section.getHeading().getContent().toString().trim();

      if (header.equals("Bilêvkirin")) {
        extractPron(section.getContent());
      } else if (header.equals("Wate")) {
        // to do (signification)
      } else if (header.startsWith("Formeke")) {
        // ignore
      } else if (partOfSpeechMarkers.contains(header)) {
        // Part of speech
        wdh.initializeLexicalEntry(header);
        // Extract definitions
        extractDefinitions(section.getContent());
        section.getContent().wikiTokens().stream().filter(wikiToken -> wikiToken instanceof WikiSection).map(Token::asWikiSection).forEach(ws -> {
          String h4 = ws.getHeading().getContent().toString().trim().toLowerCase();
          if ("werger".equals(h4)) {
            extractTranslations(ws.getContent());
          } else if (WiktionaryDataHandler.nymMap.containsKey(h4)) {
            extractNymSection(WiktionaryDataHandler.nymMap.get(h4), ws.getContent());
          } else {
            log.debug("Unhandled sub section {} in {}", h4, getWiktionaryPageName());
          }
        });
      } else {
        log.debug("Unexpected header {} in {}", header, getWiktionaryPageName());
      }
    }
    wdh.finalizeLanguageSection();
  }

  private String getHeaderLanguage(Heading h) {
    Optional<Token> langTmpl = h.getContent().templates().stream().filter(t -> t.asTemplate().getName().equals("ziman")).findFirst();
    return langTmpl.map(token -> token.asTemplate().getParsedArg("1")).orElse(null);
  }

  private void extractNymSection(String nym, WikiContent content) {
    WikiEventsSequence templateOrLinks = content.templates().or(tok -> (tok instanceof InternalLink) ? Action.KEEP : Action.VOID);
    for (Token tok : templateOrLinks) {
      if (tok instanceof Template) {
        Template t = tok.asTemplate();
        if ("g".equals(t.getName())) {
          // link template
          if (wdh.getCurrentEntryLanguage().equals(t.getParsedArg("1"))) {
            wdh.registerNymRelation(t.getParsedArg("2"), nym);
          } else {
            log.debug("Link Template to another language in a nym relation {} in {}", t.getText(), wdh.currentPagename());
          }
        } else if (t.getName().startsWith("kol") || "pêk".equals(t.getName())) {
          int valueIndex = 2;
          String lang = t.getParsedArg("1").trim();
          if (!lang.equals(wdh.getCurrentEntryLanguage())) {
            log.debug("Link Template to another language in a nym relation {} in {}", t.getText(), wdh.currentPagename());
            continue;
          }
          String value;
          while (null != (value = t.getParsedArg(String.valueOf(valueIndex)))) {
            wdh.registerNymRelation(value.trim(), nym);
            valueIndex++;
          }
        } else if ("stûn".equals(t.getName())) {
          extractNymSection(nym, t.getArg("1"));
        } else {
          log.trace("NYM: Ignoring template {} in nym section in {}", t.getText(), wdh.currentPagename());
        }
      } else if (tok instanceof InternalLink) {
        wdh.registerNymRelation(tok.asInternalLink().getTargetText(), nym);
      }
    }
  }

  protected void extractDefinitions(WikiContent wk) {
    WikiEventsSequence indentationsOrTemplates = wk.filteredTokens(new ClassBasedFilter().allowIndentedItem().allowTemplates());
    for (Token indent : indentationsOrTemplates) {
      if (isAnExample(indent)) {
        String nli = extractInlineNyms(indent.asIndentedItem().getContent()).trim();
        if (!nli.isEmpty()) {
          String expandedExample = definitionExpander.expandAll(nli, null);
          wdh.registerExample(expandedExample.replace("\n", ""), null);
        }
      } else if (indent instanceof NumberedListItem) {
        // It's a definition
        String nli = indent.asNumberedListItem().getContent().getText().trim();
        String expandedDefinition = definitionExpander.expandAll(nli, null);
        wdh.registerNewDefinition(expandedDefinition.replace("\n", ""));
      } else if (indent instanceof Template) {
        String tname = indent.asTemplate().getName();
        log.debug("In Def[{}] - got template {}", getWiktionaryPageName(), tname);
      } else {
        // TODO: test and handle these !
        log.debug("Unhandled indented item in def[{}]: {}", getWiktionaryPageName(), indent.toString());
      }
    }
  }

  /**
   * Nym templates used below definitions, with their redirects (kuwiktionary 2026-12-01). "cot"
   * (coordinate terms) has no DBnary relation: these lines are recognized but give no nym, as in the
   * English extractor.
   */
  private static final Pattern LETTER = Pattern.compile("\\p{L}");

  private static final Map<String, String> INLINE_NYM_TEMPLATES =
      Map.ofEntries(Map.entry("hevmane", "syn"), Map.entry("hevmaneyên peyvê", "syn"), Map.entry("hevmaneya peyvê", "syn"), Map.entry("hevwate", "syn"),
          Map.entry("synonyms", "syn"), Map.entry("dijmane", "ant"), Map.entry("dijmaneyên peyvê", "ant"), Map.entry("dijwate", "ant"),
          Map.entry("jornav", "hyper"), Map.entry("hîpernîm", "hyper"), Map.entry("jêrnav", "hypo"), Map.entry("hîponîm", "hypo"),
          Map.entry("termên koordîne", "cot"), Map.entry("koordîne", "cot"), Map.entry("peyvên koordîneyî", "cot"));

  /**
   * Kurdish wiktionary gives synonyms, antonyms, hypernyms... below the definitions, e.g. "#:
   * {{hevmane|ku|a|b}} [[c]]" (see 'îşaret'). Registers them on the current sense.
   *
   * @param content the content of an example-like item of a definition
   * @return the text left to be processed as an example (empty if the item only gives nyms)
   */
  private String extractInlineNyms(WikiContent content) {
    String text = content.getText();
    String rest = text;
    String nym = null;
    String firstNymTemplate = null;
    for (Token tok : content.wikiTokens()) {
      if (!(tok instanceof Template)) {
        continue;
      }
      Template t = tok.asTemplate();
      String rel = INLINE_NYM_TEMPLATES.get(t.getName().trim());
      if (null == rel) {
        continue;
      }
      nym = rel;
      if (null == firstNymTemplate) {
        firstNymTemplate = t.getText();
      }
      rest = rest.replace(t.getText(), "");
      String lang = t.getParsedArg("1");
      if (null == lang || !lang.trim().equals(wdh.getCurrentEntryLanguage())) {
        log.debug("Nym template to another language {} in {}", t.getText(), wdh.currentPagename());
        continue;
      }
      String value;
      for (int i = 2; null != (value = t.getParsedArg(String.valueOf(i))); i++) {
        if (!value.isBlank()) {
          wdh.registerNymRelationOnCurrentSense(value.trim(), rel);
        }
      }
    }
    if (null == nym) {
      return rest;
    }
    int nymStart = text.indexOf(firstNymTemplate);
    if (rest.contains("{{") || LETTER.matcher(text.substring(0, nymStart)).find()) {
      // an example given on the same line (e.g. derived words before the nym template, see 'ber-')
      return rest;
    }
    // links following the nym template are additional nyms
    for (Token tok : content.wikiTokens()) {
      if (tok instanceof InternalLink && text.indexOf(tok.getText()) > nymStart) {
        wdh.registerNymRelationOnCurrentSense(tok.asInternalLink().getTargetText(), nym);
      }
    }
    return "";
  }

  /**
   * States if an indented item in the definition sections is an exemple or not
   *
   * @param indent an indented item in the definition section
   * @return true if the indented item is an example specification
   */
  private boolean isAnExample(Token indent) {
    if (indent instanceof Indentation) {
      return true;
    }
    if (indent instanceof NumberedListItem) {
      NumberedListItem nli = indent.asNumberedListItem();
      String additionalPrefix = nli.getListPrefix().substring(nli.getLevel());
      return additionalPrefix.startsWith(":") || additionalPrefix.startsWith("*");
    }
    return false;
  }

  public void extractTranslations(WikiContent wk) {

    Resource globalGlossResource = null;
    String globalGloss = "";
    int rank = 1; // }

    for (Token tok : wk.templates()) {
      Template template = (Template) tok;
      if ("Z".equals(template.getName()))
        continue;
      Map<String, String> args = template.cloneParsedArgs();
      if ("werger-ser".equals(template.getName())) {
        if (template.getParsedArgs().get("1") != null) {
          globalGloss = args.get("1");
          globalGlossResource = wdh.createGlossResource(globalGloss, rank++);
        } else {
          globalGloss = "";
          globalGlossResource = null;
        }
      } else if ("werger-bin".equals(template.getName())) {
        globalGloss = "";
        globalGlossResource = null;
      } else if ("W".equals(template.getName()) || "W+".equals(template.getName()) || "W-".equals(template.getName())) {
        String lang = LangTools.getCode(args.get("1"));
        String word = args.get("2");
        args.remove("1");
        args.remove("2");
        String usage = null;
        if (!args.isEmpty()) {
          usage = args.toString();
        }
        if (null != lang && null != word && word.trim().length() > 0) {
          wdh.registerTranslation(lang, globalGlossResource, usage, word);
        }
      }

    }
  }

  private void extractPron(WikiContent wk) {
    // WARN: this may be called from level 3 (no entry defined yet or as level 4 from inside an
    // entry)
    log.debug("Pronunciation Section : {}", wk.toString());
    for (Token tok : wk.templates()) {
      Template template = tok.asTemplate();
      String name = template.getName();
      switch (name) {
        case "ku-IPA":
        case "IPA-ku":
        case "IPA":
          String pron;
          if ("ku-IPA".equals(name)) {
            pron = template.getParsedArgs().get("1");
          } else {
            pron = template.getParsedArgs().get("2");
          }
          if (null == pron || pron.trim().isEmpty()) {
            pron = pronunciationExpander.expandAll(template.toString(), null);
            if (null != pron && pron.startsWith("IPA(kilîd): "))
              pron = pron.substring("IPA(kilîd): ".length());
          }
          if (null != pron && pron.trim().length() > 0) {
            for (String p : pron.split(",")) {
              if ((p = p.trim()).length() > 0) {
                // TODO: normalize pronunciation (remove or ensure '/' around pron)
                wdh.registerPronunciation(p, "kur-fonipa");
              }
            }
          }
          break;
      }
    }
  }
}


