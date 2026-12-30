package org.getalp.dbnary.languages.commons;

import info.bliki.wiki.filter.ParsedPageName;
import info.bliki.wiki.model.WikiModelContentException;
import info.bliki.wiki.namespaces.INamespace.NamespaceCode;
import java.util.Locale;
import java.util.Map;

import org.getalp.dbnary.api.WiktionaryPageSource;
import org.getalp.dbnary.bliki.DbnaryWikiModel;

public class EnglishLikeModulesPatcherWikiModel extends DbnaryWikiModel {

  public EnglishLikeModulesPatcherWikiModel(WiktionaryPageSource wi, Locale locale, String imageBaseURL, String linkBaseURL) {
    super(wi, locale, imageBaseURL, linkBaseURL);
  }

  @Override
  public String getRawWikiContent(ParsedPageName parsedPagename, Map<String, String> map) throws WikiModelContentException {
    // This allow the handling of the Chinese wikimodel that uses capitalized module names
    String pagename = parsedPagename.pagename.toLowerCase();
    if (parsedPagename.namespace.isType(NamespaceCode.MODULE_NAMESPACE_KEY)) {
      // NOW correct in Module:place and should not be patched in Module:place/...
      // if (pagename.startsWith("place")) {
      // return getAndPatchModule(parsedPagename, map,
      // t -> UNPACK_PATTERN.matcher(t).replaceAll(m -> m.group(1) + ", 1, 3)"));
      // } else
      switch (pagename) {
        case "utilities":
          // utilities uses the nasty nowiki tag hack. So patch the function using it to always
          // return
          // 0
          return getAndPatchModule(parsedPagename, map,
              // t -> t.replaceAll("function export.get_current_section\\(\\)",
              // "function export.get_current_section()\n\t\tlocal test = 1\n"
              // + "\t\tif test then return 0 end"),
              t -> t.replaceAll("return export",
                  "-- This function is redefined to avoid too much time taken in calculus we do not need.\n"
                      + "function export.format_categories(categories, lang, sort_key, sort_base, force_output, sc)\n" + "return \"\"\n" + "end\n" + "\n"
                      + "return export"));
        case "hrkt-translit/data/ja":
          // Hrkt-translit/data/ja does not exists, and Lua takes care of this, but will generate
          // an annoying error message. So we just return an empty table
          return "return {}";
        case "ko-pron":
          return getAndPatchModule(parsedPagename, map,
              t -> t
                  .replace("return tostring(html_ul) .. tostring(html_table) .. require(\"Module:TemplateStyles\")(\"Template:ko-IPA/style.css\")",
                      "return tostring(html_ul)")
                  .replace("return tostring(html_ul) .. require(\"Module:TemplateStyles\")(\"Template:ko-IPA/style.css\")", "return tostring(html_ul)"));
        case "audio":
          return getAndPatchModule(parsedPagename, map, t -> t.replace("return stylesheet .. text .. categories", "return text .. categories"));
        case "quote":
          // The quote module contains too many locals and hits the 200 local per chunk limit of Lua.
          // This is problematic here as we compile lua code (hence the limit, while interpreted lua
          // seems not to bear the same issue)
          // we fix it by a hack that replace the local functions with global functions
          // A date that #time cannot parse (e.g. "a.1642", "March 23, 1658-9") raises an error and
          // the whole citation is lost: keep the raw date string instead (#183)
          return getAndPatchModule(parsedPagename, map, t -> t.replace("\nlocal function ", "\nfunction "),
              t -> t.replaceFirst("(?s)(local ok, date = pcall\\(language\\.formatDate, language, code, timestamp\\)\\s*if ok then\\s*return date\\s*else)",
                  "$1 do return tostring(timestamp) end"));
        case "parameters":
        case "table/compare":
          return getAndPatchModule(parsedPagename, map, t -> t.replaceAll("local\\s+traceback\\s*=\\s*debug.traceback\n", //
              "local function traceback() \n" //
                  + " return \"\"\n" //
                  + "end\n"));
        case "table/getunprotectedmetatable":
          return getAndPatchModule(parsedPagename, map, t -> t.replaceAll("local\\s+_getmetatable\\s*=\\s*debug.getmetatable\\s*\n", //
              "local _getmetatable = nil\n"));
        case "parameters/track":
          return "return function(page, param_name)\n" + "  return\n" + "end";
      }
      // These patches are not useful anymore as the code to functions with var args is now correct
      // for our Lua version.
      // else if (pagename.equals("table")) {
      // return getAndPatchModule(parsedPagename, map,
      // t -> t.replace("function export.append(...)\n" + "\tlocal ret, n = {}, 0\n",
      // "function export.append(...)\n" + "\tlocal arg = { n = select('#', ...); ... }\n"
      // + "\tlocal ret, n = {}, 0\n"));
      // }
      // else if (false && pagename.equals("languages")) {
      // return getAndPatchModule(parsedPagename, map,
      // t -> t.replace("function export.addDefaultTypes(data, regular, ...)\n",
      // "function export.addDefaultTypes(data, regular, ...)\n"
      // + "\tlocal arg = { n = select('#', ...); ... }\n"));
      // } else if (pagename.equals("scripts")) {
      // return getAndPatchModule(parsedPagename, map,
      // t -> t.replace("function Script:hasType(...)\n",
      // "function Script:hasType(...)\n" + "\tlocal arg = { n = select('#', ...); ... }"));
      // }
    }
    return super.getRawWikiContent(parsedPagename, map);
  }

}
