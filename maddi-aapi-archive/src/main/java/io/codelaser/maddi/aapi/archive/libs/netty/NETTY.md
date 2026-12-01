# Netty (netty-transport 4.1.53.Final): analysis hints

Status: 2026-12-01. CodeLaser/maddi-mod#56. dolphinscheduler's version.

`ChannelHandlerContext`'s getters, `channel`, `executor`, `name`, `handler`, `isRemoved`, `pipeline` and `alloc`,
are `@NotModified` (8 parameters on the #56 probe through `channel()`). The `fire*`, `write*`, `read` and `flush`
methods act on the pipeline and keep the modifying default.

Side-loaded: not in `libs.jar`. A consumer preloads `analyzedPackageFiles/libs/netty`
(`--preload-analysis-results-dirs`), as for vavr and commons-collections4. A hint for a member that a project's
version of the library lacks is skipped at load. Regenerate with `./gradlew :maddi-aapi-parser:compileAnalysisHints`
(maddi-mod); the hint files are generated from the jars with javap, so only members that carry an annotation are in
them.
