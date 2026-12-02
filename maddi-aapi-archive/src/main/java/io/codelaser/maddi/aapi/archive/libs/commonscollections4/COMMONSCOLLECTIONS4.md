# commons-collections4 4.5.0: analysis hints

Status: 2026-12-01. Covers `OrgApacheCommonsCollections4.java` next to this report and its compiled results in
`src/main/resources/.../analyzedPackageFiles/libs/commonscollections4`. CodeLaser/maddi-mod#56, item 1.

## Why

maddi's default for a library method without hints is "modifies its arguments". commons-collections4 has none, so
the most common guard in a Spring code base, `if (CollectionUtils.isEmpty(ids)) return ...`, made `ids` modified,
and with it the parameter, every caller that hands a list to it, and the independence verdicts downstream. The
alias probe of #56 counted 73 parameters on dolphinscheduler that are modified only through `CollectionUtils` (48)
and `MapUtils` (25); dolphinscheduler calls `CollectionUtils.isEmpty` 167 times, `isNotEmpty` 130, and
`MapUtils.isNotEmpty`/`isEmpty` 89.

## What the hints say

Only `@NotModified` on the arguments that are read:
- `CollectionUtils`: `isEmpty`, `isNotEmpty`, `size`, `sizeIsEmpty`, `isFull`, `maxSize`, `containsAll`,
  `containsAny`, `isEqualCollection`, `isSubCollection`, `isProperSubCollection`, `cardinality`,
  `getCardinalityMap`, and the set operations `subtract`, `union`, `intersection`, `disjunction`, which build a new
  collection from their arguments.
- `MapUtils`: `isEmpty`, `isNotEmpty`, `size`, and the typed getters (`getString`, `getInteger`, ...), the map
  argument.

Everything else keeps the defaults: the mutators (`addAll`, `filter`, `transform`, `MapUtils.safeAddToMap`, ...) do
modify their argument, and `emptyIfNull` returns its argument itself.

## Side-loaded

Not in `libs.jar`: a consumer preloads `analyzedPackageFiles/libs/commonscollections4`
(`--preload-analysis-results-dirs`), as for vavr. Regenerate with `./gradlew :maddi-aapi-parser:compileAnalysisHints`
(maddi-mod).
