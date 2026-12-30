
package org.getalp.dbnary.bliki;

import info.bliki.wiki.filter.HTMLConverter;
import info.bliki.wiki.filter.ParsedPageName;
import info.bliki.wiki.model.Configuration;
import info.bliki.wiki.model.WikiModel;
import info.bliki.wiki.model.WikiModelContentException;
import info.bliki.wiki.namespaces.INamespace.NamespaceCode;
import info.bliki.wiki.namespaces.Namespace;
import info.bliki.wiki.tags.HTMLTag;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.io.IOUtils;
import org.apache.commons.text.WordUtils;
import org.getalp.dbnary.api.WiktionaryPageSource;
import org.getalp.dbnary.tools.CounterSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DbnaryWikiModel extends WikiModel {

  private static final Logger log = LoggerFactory.getLogger(DbnaryWikiModel.class);

  protected WiktionaryPageSource wi;

  public DbnaryWikiModel(Locale locale, String imageBaseURL, String linkBaseURL) {
    this(null, locale, imageBaseURL, linkBaseURL);
  }

  public DbnaryWikiModel(WiktionaryPageSource wi, Locale locale, String imageBaseURL, String linkBaseURL) {
    Configuration conf = new Configuration();
    // This tag is used at least in French Morphology templates.
    conf.addTokenTag("bdi", new HTMLTag("bdi"));
    conf.addTokenTag("templatestyles", new HTMLTag("templatestyles"));
    super(conf, locale, siteNamespace(wi, locale), imageBaseURL, linkBaseURL);
    this.wi = wi;
  }

  /**
   * The namespace table of the wiki: bliki's localised table with the dump's siteinfo applied (or,
   * when the page source has none, bliki's site profile for this wiktionary, if any).
   */
  static Namespace siteNamespace(WiktionaryPageSource wi, Locale locale) {
    Namespace namespace = new Namespace(locale);
    Map<Integer, String> site = null == wi ? Map.of() : wi.getSiteNamespaces();
    if (site.isEmpty()) {
      try {
        site = Namespace.siteProfile(locale.getLanguage() + "wiktionary");
      } catch (IllegalArgumentException e) {
        return namespace;
      }
    }
    namespace.applySiteNamespaces(site);
    return namespace;
  }

  protected String expandWikiCode(String wikicode) {
    try {
      return render(new HTMLConverter(), wikicode);
    } catch (IOException e) {
      log.warn("WikiCode Expansion led to Exception in {}", getPageName());
      log.debug("   ---> {}", e.getMessage(), e);
    }
    return null;
  }

  protected CounterSet trace = new CounterSet();

  public void displayGlobalTrace(String msg) {
    trace.traceCounters(log, msg);
  }

  @Override
  public String getRawWikiContent(ParsedPageName parsedPagename, Map<String, String> map) throws WikiModelContentException {
    return getContentPlain(parsedPagename, map);
  }

  private String getContentPlain(ParsedPageName parsedPagename, Map<String, String> map) throws WikiModelContentException {
    log.trace("resolving {} in {}", parsedPagename.fullPagename(), this.getPageName());
    String result = super.getRawWikiContent(parsedPagename, map);
    if (result != null) {
      // found magic word template
      return result;
    }

    // Media are not included in dump, so do not try to retrieve them as it may hit the API for nothing
    // Also ignore non usefull namespaces
    if (parsedPagename.namespace.isType(NamespaceCode.MEDIA_NAMESPACE_KEY) || parsedPagename.namespace.isType(NamespaceCode.FILE_NAMESPACE_KEY)) {
      return null;
    }

    // Fix a bug in some wiktionary where a lua script import "Module:page" by specifying
    // the namepace, while the wiktionary edition uses a localized namespace.
    if (parsedPagename.namespace.isType(NamespaceCode.MODULE_NAMESPACE_KEY)
        && (parsedPagename.pagename.startsWith("Module:") || parsedPagename.pagename.startsWith("module:"))) {
      parsedPagename = new ParsedPageName(parsedPagename.namespace, parsedPagename.pagename.substring(7), parsedPagename.valid);
    }

    if (log.isTraceEnabled())
      trace.incr(parsedPagename.fullPagename());

    if (null != wi) {
      String rawText = wi.getTextOfPageWithRedirects(parsedPagename.fullPagename());
      String name;
      if (null == rawText && !(name = parsedPagename.pagename.trim()).equals(parsedPagename.pagename)) {
        rawText = wi.getTextOfPageWithRedirects(parsedPagename.namespace + ":" + name);
      }
      if (parsedPagename.namespace.isType(NamespaceCode.TEMPLATE_NAMESPACE_KEY)) {
        rawText = prepareForTransclusion(rawText);
      }
      if (null == rawText && parsedPagename.namespace.isType(NamespaceCode.MEDIAWIKI_NAMESPACE_KEY)) {
        // In MediaWiki, try to capitalize the pagename
        rawText = wi.getTextOfPageWithRedirects(parsedPagename.namespace + ":" + WordUtils.capitalize(parsedPagename.pagename, new char[] {}));
      }
      // TODO: should I try with: name = encodeTitleToUrl(articleName, true);

      return rawText;
    }

    log.debug("getRawWikiContent return null for {} in {}", parsedPagename.fullPagename(), this.getPageName());
    return null;
  }

  /**
   * Retrieves the content of a module or template and applies patching functions to it. This method
   * is useful for fixing known issues in Lua modules before they are processed.
   *
   * @param parsedPagename the parsed page name
   * @param map the parameter map
   * @param patchers variable number of patching functions to apply to the content
   * @return the patched content, or null if content cannot be retrieved
   * @throws WikiModelContentException if there's an error retrieving the content
   */
  @SafeVarargs
  protected final String getAndPatchModule(ParsedPageName parsedPagename, Map<String, String> map, Function<String, String>... patchers)
      throws WikiModelContentException {
    String content = getContentPlain(parsedPagename, map);
    if (content == null) {
      return null;
    }
    content = patchModule(parsedPagename.pagename, content, patchers);
    return content;
  }

  /**
   * Applies a series of patching functions to module content. Logs debug information about successful
   * and failed patches.
   *
   * @param pagename the name of the page being patched
   * @param content the original content
   * @param patchers variable number of patching functions
   * @return the patched content
   */
  @SafeVarargs
  protected final String patchModule(String pagename, String content, Function<String, String>... patchers) {
    int patchnum = 0;
    for (Function<String, String> patcher : patchers) {
      ++patchnum;
      String patchedContent = patcher.apply(content);
      if (log.isDebugEnabled()) {
        boolean patched = !patchedContent.equals(content);
        if (patched) {
          log.debug("Module:{} has been patched ({}).", pagename, patchnum);
        } else {
          log.warn("Module:{} could not be patched! ({}) Check current implementation.", pagename, patchnum);
        }
      }
      if (patchedContent != null) {
        content = patchedContent;
      }
    }
    return content;
  }

  private static final Pattern SELF_CLOSING_INCLUSION_TAG = Pattern.compile("(?i)<(?:noinclude|includeonly|onlyinclude)\\s*/>");
  private static final Pattern ONLYINCLUDE = Pattern.compile("(?is)<onlyinclude\\s*>(.*?)(?:</onlyinclude\\s*>|\\z)");
  private static final Pattern NOINCLUDE = Pattern.compile("(?is)<noinclude\\s*>.*?(?:</noinclude\\s*>|\\z)");
  private static final Pattern INCLUDEONLY_TAG = Pattern.compile("(?i)</?includeonly\\s*>");
  private static final Pattern SUBST_PREFIX = Pattern.compile("(?i)\\{\\{(\\s*)(?:safe)?subst:");

  /**
   * The text of a template as MediaWiki transcludes it: self-closing inclusion tags are ignored, only
   * the &lt;onlyinclude&gt; parts are kept when there are some, &lt;noinclude&gt; parts are removed,
   * &lt;includeonly&gt; tags are dropped (not their content), and the case-insensitive
   * SUBST:/SAFESUBST: modifiers are removed.
   */
  // ponytail: inclusion tags inside <nowiki> or HTML comments are not protected
  public String prepareForTransclusion(String rawWikiText) {
    if (null == rawWikiText) {
      return null;
    }
    String text = SELF_CLOSING_INCLUSION_TAG.matcher(rawWikiText).replaceAll("");
    Matcher onlyInclude = ONLYINCLUDE.matcher(text);
    if (onlyInclude.find()) {
      StringBuilder included = new StringBuilder();
      do {
        included.append(onlyInclude.group(1));
      } while (onlyInclude.find());
      text = included.toString();
    }
    text = NOINCLUDE.matcher(text).replaceAll("");
    text = INCLUDEONLY_TAG.matcher(text).replaceAll("");
    return SUBST_PREFIX.matcher(text).replaceAll("{{$1");
  }

  private final Pattern HAS_WIKI_CONTENT = Pattern.compile("\\{\\{|<nowiki|\\[|^[#:*=]");

  // This method is only called by preprocess and, when called with a non wiki text, generates
  // a html string with <p> while the php preprocess will not. To avoid some bugs appearing in
  // English template, we catch calls with simple (non wiki, non html) values and return the
  // original string directly
  @Override
  public String render(String rawWikiText) throws IOException {
    if (HAS_WIKI_CONTENT.matcher(rawWikiText).find()) {
      return super.render(rawWikiText);
    } else {
      return rawWikiText;
    }
  }

  protected String loadModuleResource(String name) {
    return loadResource(resourceNameFromModuleName(name));
  }

  private String loadResource(String name) {
    if (name == null) {
      return null;
    }
    if (log.isDebugEnabled()) {
      log.error("loading {}", name);
    }
    try (InputStream is = getClass().getResourceAsStream(name)) {
      return is == null ? null : IOUtils.toString(is, StandardCharsets.UTF_8);
    } catch (IOException e) {
      log.error("error loading {}", name, e);
      throw new RuntimeException(e);
    }
  }

  private String resourceNameFromModuleName(String name) {
    return name + ".lua";
  }
}
