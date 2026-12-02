# Servlet API (jakarta 6.0.0, javax 4.0.1): analysis hints

Status: 2026-12-01. CodeLaser/maddi-mod#56, item 2. Both namespaces: nacos is on Spring Boot 3 (jakarta),
dolphinscheduler on Boot 2 (javax).

Without hints every call on a request counted as modifying it: `getParameter` alone made 33 parameters modified on
the #56 probe, and `ServletRequest`, `HttpServletRequest` and `ServletResponse` 75 between them. The getters of
`ServletRequest`, `HttpServletRequest`, `ServletResponse` and `HttpServletResponse` are now `@NotModified`: every
`get*`, `is*` and `contains*` whose arguments are strings or ints, and `encodeURL`/`encodeRedirectURL`.

Left modifying, by the default: what reads or writes the body (`getInputStream`, `getReader`, `getWriter`,
`getOutputStream`), what may create state (`getSession`, `getParts`, `getPart`, `getAsyncContext`,
`getRequestDispatcher`, the trailer fields), and every `set*`, `add*`, `send*`, `reset*` and `flushBuffer`.
`FilterChain.doFilter` and `setStatus` modify, as #56 says, and have no hint.

Side-loaded: not in `libs.jar`. A consumer preloads `analyzedPackageFiles/libs/servlet`
(`--preload-analysis-results-dirs`), as for vavr and commons-collections4. A hint for a member that a project's
version of the library lacks is skipped at load. Regenerate with `./gradlew :maddi-aapi-parser:compileAnalysisHints`
(maddi-mod); the hint files are generated from the jars with javap, so only members that carry an annotation are in
them.
