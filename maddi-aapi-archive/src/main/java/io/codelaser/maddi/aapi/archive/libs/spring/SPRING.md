# Spring (spring-jdbc 6.2.5, spring-boot 3.4.4): analysis hints

Status: 2026-12-01. CodeLaser/maddi-mod#56, item 5.

- `JdbcTemplate` and `JdbcOperations`: `query*`, `update`, `batchUpdate`, `execute` and `call` leave the template
  as it is (a facade over its DataSource) and read their bind arguments (`Object... args`, `Object[]`, `int[]`
  types, the batch lists and maps). The callbacks (`RowMapper`, `PreparedStatementSetter`, ...) are function types,
  `@IgnoreModifications` by the convention. The #56 probe counted 24 parameters modified through `JdbcTemplate`.
- `SpringApplication.run` reads its `String... args` (17 on the probe).

`validation.Errors.rejectValue` modifies the errors, as #56 says, and has no hint.

Side-loaded: not in `libs.jar`. A consumer preloads `analyzedPackageFiles/libs/spring`
(`--preload-analysis-results-dirs`), as for vavr and commons-collections4. A hint for a member that a project's
version of the library lacks is skipped at load. Regenerate with `./gradlew :maddi-aapi-parser:compileAnalysisHints`
(maddi-mod); the hint files are generated from the jars with javap, so only members that carry an annotation are in
them.
