# TODO — issues to investigate later

Found while sampling the first 10,000 pages of the English dump (2026-12-01) with
bliki 3.1.20G, using:

```
dbnary extract -l en --no-tdb --endolex=ontolex,morphology,etymology,statistics,enhancement,lime \
  --exolex=ontolex --no-compress --frompage 0 --topage 10000 enwkt-2026-12-01.xml
```

22 Lua errors remain, down from 97. Each page below reproduces its error alone, with
`dbnary sample -l en <dump> <page>`.

## Remaining Lua errors

- [ ] **`Module:parameters:677 Parameter "column"/"pages" is not used by this template`**
  (6). Pages: abjure, egg, full, raven, storm (`column`); throw (`pages`).
  Probably a bliki argument-passing problem (a parameter forwarded although
  MediaWiki would not pass it), but the cause has not been investigated yet.
- [ ] **`Module:parameters:677 Parameter 1 is required`** (10, Japanese entries).
  Pages: あなた, けん, し, 下, 明日. Only shows up with the morphology/etymology
  endolex.
- [ ] **`@mw.lua:303 bad argument: string expected, got boolean`** (2). Pages:
  facere, te. A boolean reaches an mw.* function that expects a string.
- [ ] **`Module:nickname:54 attempt to call a nil value`** (1). Page: 他.
- [ ] **`Module:quote:1045 Timestamp … could not be parsed`** (3): `a.1642` (cod),
  `a. 06-05-2013` (jack), `March 23 1658-9` (chair). MediaWiki rejects these or
  turns them into garbage too, so leaving them is acceptable; to lower the error
  count, stub or soften the check.

## Wrong output without a Lua error

- [ ] **Leaked `:Template:SAFESUBST:` in Pepys diary quotes** (22 citations), e.g.
  `“July :Template:SAFESUBST:, 1661”`. The day of month is computed through a nested
  `{{safesubst:…}}` that is not expanded. Look at `DbnaryWikiModel.prepareForTransclusion`
  (which only rewrites `{{safesubst:` at template load) and at bliki's `Safesubst`.
- [ ] **Etymology language codes change from one run to the next** with the same code
  and dump: e.g. Khalaj `kjf` vs `klj`, Khiamniungan Naga `kix` vs `nky`, and also
  rmq/rmr, wyn/wya, azr/adz. Language-name → code resolution
  (`EnglishLangToCode` / `LangTools` / `ISO639_3`, retired codes) seems to depend on
  order (HashMap iteration or state left over from earlier pages?).
  Pages: bil (Khalaj section), A (Khiamniungan Naga section).
