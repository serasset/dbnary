package org.getalp.dbnary.languages.rus;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.jena.rdf.model.Resource;
import org.getalp.LangTools;
import org.getalp.dbnary.api.IWiktionaryDataHandler;
import org.getalp.dbnary.wiki.WikiText;
import org.getalp.dbnary.wiki.WikiText.InternalLink;
import org.getalp.dbnary.wiki.WikiText.Template;
import org.getalp.dbnary.wiki.WikiText.Text;
import org.getalp.dbnary.wiki.WikiText.Token;
import org.getalp.dbnary.wiki.WikiText.WikiContent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Extracts translations from {{перев-блок|gloss|lang=value|...}}. Each value is a list of items
 * separated by "," or ";" (outside parentheses); in an item, links and {{t}}-like templates give
 * the written form, everything else (genders, labels, parenthesized comments, italics) goes to
 * usage.
 */
public class RussianTranslationExtractor {

  // {{t|lang|word|gender...}}, "" is the {{|lang|word}} typo
  private static final Set<String> WORD_IN_ARG2 = Set.of("t", "t+", "+t", "т", "с", "trad", "l", "lang", "");
  // {{term|word|lang=xx}}, {{th|word|tr=...}}
  private static final Set<String> WORD_IN_ARG1 = Set.of("term", "th");
  // wrappers whose first argument contains the translation
  private static final Set<String> SCRIPT_TEMPLATES = Set.of("Cyrs", "Cyrl", "Chu-cyrs", "fonts", "fonts cyr", "MongolUnicode", "Script/Khmer", "выдел");
  private static final Pattern PAGENAME = Pattern.compile("\\{\\{\\s*PAGENAME\\s*}}");
  private static final Pattern HTML_TAG = Pattern.compile("</?[a-zA-Z][^>]*>");
  private static final Pattern LETTER = Pattern.compile("\\p{L}");

  private static final Logger log = LoggerFactory.getLogger(RussianTranslationExtractor.class);

  private static final Set<String> unknownLanguageCodes = ConcurrentHashMap.newKeySet(); // logged once

  private final IWiktionaryDataHandler wdh;

  // state of the value being parsed
  private String pageName;
  private Resource gloss;
  private String lang;
  private String rawValue; // source of the value being parsed, for logs
  private boolean separatedLexicalTokens; // text found between two links/templates of the item word
  private final StringBuilder word = new StringBuilder();
  private final StringBuilder text = new StringBuilder();
  private final StringBuilder prefix = new StringBuilder(); // text before the first link, e.g. "la", "sich"
  private final StringBuilder usage = new StringBuilder();
  private boolean hasLexicalToken;
  private boolean valueHasLexicalItem; // a previous item of the value had a link or template
  private int depth;
  private boolean italic;

  public RussianTranslationExtractor(IWiktionaryDataHandler wdh) {
    this.wdh = wdh;
  }

  public void parseTranslationBlock(String pageName, String block) {
    this.pageName = pageName;
    int rank = 1;
    for (Token tok : new WikiText(pageName, block).templatesOnUpperLevel()) {
      Template t = tok.asTemplate();
      if (!"перев-блок".equals(t.getName().trim())) {
        continue;
      }
      String g = t.getParsedArg("1");
      gloss = (g == null || g.isBlank()) ? null : wdh.createGlossResource(g.trim(), rank++);
      for (Map.Entry<String, WikiContent> arg : t.getArgs().entrySet()) {
        String key = arg.getKey().trim();
        if (key.isEmpty() || Character.isDigit(key.charAt(0))) {
          continue;
        }
        lang = LangTools.normalize(key);
        rawValue = arg.getValue().getText().trim();
        if (rawValue.isEmpty()) {
          continue;
        }
        if (LangTools.getCode(key) == null && log.isDebugEnabled() && unknownLanguageCodes.add(key)) {
          debug("Unknown language code", key);
        }
        depth = 0;
        italic = false;
        valueHasLexicalItem = false;
        walk(arg.getValue().tokens());
        if (depth > 0) {
          debug("Unclosed parenthesis", depth);
        }
        if (italic) {
          debug("Unclosed italics", "''");
        }
        flush();
      }
    }
  }

  private void walk(List<Token> tokens) {
    for (Token t : tokens) {
      if (t instanceof Text) {
        walkText(t.getText());
      } else if (t instanceof InternalLink) {
        InternalLink l = t.asInternalLink();
        String target = l.getTargetText().trim();
        addLexical(target.isEmpty() ? l.getLinkText() : target, l.getLinkText());
      } else if (t instanceof Template) {
        walkTemplate(t.asTemplate());
      }
    }
  }

  private void walkTemplate(Template t) {
    String name = t.getName().replace("\u200E", "").trim();
    Map<String, String> args = t.getParsedArgs();
    if (WORD_IN_ARG2.contains(name)) {
      addLexicalTemplate(args, "2", "trad".equals(name) ? Set.of("1", "2", "3") : Set.of("1", "2"));
    } else if (WORD_IN_ARG1.contains(name)) {
      addLexicalTemplate(args, "1", Set.of("1", "lang"));
    } else if ("as ru".equals(name)) { // same as the Russian word
      addLexical(pageName, pageName);
    } else if ("Jpan".equals(name) && hasLexicalToken && depth == 0 && !italic) {
      word.append(args.getOrDefault("1", "").trim()); // suffix: {{t|ja|手淫}}{{Jpan|する}}
    } else if (SCRIPT_TEMPLATES.contains(name)) {
      WikiContent c = t.getArgs().get("1");
      if (c != null) {
        walk(c.tokens());
      } else {
        debug("Script template without content", t);
      }
    } else if ("помета".equals(name) || "qualifier".equals(name)) {
      addUsage(args.getOrDefault("1", ""));
    } else {
      if ("Jpan".equals(name)) {
        debug("Japanese suffix without a preceding translation", t);
      }
      log.trace("[{}|{}] template {} kept as usage", pageName, lang, name);
      addUsage(name); // gender (m, f, n...), number (мн) or label (вульг., разг.)
    }
  }

  private void addLexicalTemplate(Map<String, String> args, String wordKey, Set<String> ignoredKeys) {
    String w = args.get(wordKey);
    if (w == null || w.isBlank()) {
      debug("Translation template without translation", args);
      return;
    }
    addLexical(PAGENAME.matcher(w).replaceAll(Matcher.quoteReplacement(pageName)), w);
    if (depth == 0 && !italic) {
      // genders and transliterations
      args.forEach((k, v) -> {
        if (!ignoredKeys.contains(k) && !"sc".equals(k) && !"alt".equals(k)) {
          addUsage(v);
        }
      });
    }
  }

  /** form: the lemma to register, display: the text to use when the token is part of a usage. */
  private void addLexical(String form, String display) {
    if (depth > 0 || italic) {
      addUsage(display);
    } else {
      if (!hasLexicalToken) {
        prefix.append(text);
        text.setLength(0);
      }
      if (hasLexicalToken && !text.toString().isBlank()) {
        separatedLexicalTokens = true;
        word.append(' ').append(text); // "[[sheet]] of [[ice]]"
      }
      text.setLength(0);
      word.append(' ').append(form);
      hasLexicalToken = true;
    }
  }

  private void addUsage(String s) {
    usage.append(' ').append(s);
  }

  private void walkText(String s) {
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c == '\'' && i + 1 < s.length() && s.charAt(i + 1) == '\'') {
        int j = i;
        while (j < s.length() && s.charAt(j) == '\'') {
          j++;
        }
        if (j - i != 3) { // ''' is bold, '' and ''''' toggle italics
          italic = !italic;
        }
        i = j - 1;
      } else if (c == '(') {
        depth++;
        usage.append(" (");
      } else if (c == ')' && depth > 0) {
        depth--;
        usage.append(')');
      } else if (c == ')') {
        debug("Unbalanced closing parenthesis", s);
      } else if (depth > 0 || italic) {
        usage.append(c);
      } else if (c == ',' || c == ';') {
        flush();
      } else if (c == ':') {
        // a prefix like "несов.: [[x]]"
        addUsage(text.toString());
        text.setLength(0);
      } else {
        text.append(c);
      }
    }
  }

  private void flush() {
    String w;
    if (hasLexicalToken) {
      w = word.toString();
      addUsage(text.toString()); // e.g. German declension tails "-s, -"
    } else {
      w = text.toString();
    }
    w = clean(w).replaceAll("^[.\\s]+|[.\\s]+$", "");
    String u = clean(usage.toString());
    String p = clean(prefix.toString());
    if (hasLexicalToken && LETTER.matcher(p).find()) {
      u = LETTER.matcher(u).find() ? "prefix=" + p + "|" + u : "prefix=" + p;
    }
    if (!hasLexicalToken && valueHasLexicalItem && (w.startsWith("-") || w.startsWith("="))) {
      debug("Ignored declension tail", w); // "[[Eisscholle]] {{f}} =, -n"
    } else if (LETTER.matcher(w).find()) {
      if (separatedLexicalTokens) {
        debug("Links separated by text joined in one translation", w);
      }
      wdh.registerTranslation(lang, gloss, LETTER.matcher(u).find() ? u : "", w);
    } else if (LETTER.matcher(u).find()) {
      debug("Ignored item with usage but no translation", u);
    }
    valueHasLexicalItem |= hasLexicalToken;
    word.setLength(0);
    text.setLength(0);
    usage.setLength(0);
    prefix.setLength(0);
    hasLexicalToken = false;
    separatedLexicalTokens = false;
  }

  private void debug(String problem, Object detail) {
    if (log.isDebugEnabled()) {
      log.debug("[{}|{}] {}: {} in: {}", pageName, lang, problem, detail, rawValue);
    }
  }

  private static String clean(String s) {
    return HTML_TAG.matcher(s).replaceAll("").replace(' ', ' ').replaceAll("\\s+", " ").replace("( ", "(").replace(" )", ")").trim();
  }
}
