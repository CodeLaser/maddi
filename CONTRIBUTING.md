# Contributing / developer workflow

> **Three repositories.** Since 2026-09-30 maddi is split by tier
> ([plan](docs/roadmap/split-maddi-into-three-repositories.md)): this repository holds the **base** (CST, front
> ends, inspection, call graph, the run drivers, the `AnalysisEngine` interface, and `corpus/`, the corpus tooling);
> [**maddi-mod**](https://github.com/CodeLaser/maddi-mod) holds the modification analysis (`maddi-modification-*`,
> `maddi-aapi-parser`, `maddi-run-analysis`, the analysis tests); and
> [**maddi-dist**](https://github.com/CodeLaser/maddi-dist) holds what users install (daemon and IDE plugins, the
> Gradle and Maven plugins, the `maddi` / `maddi-kotlin` CLI distributions, `dogfood/`). Modules named below that
> are not in this checkout live in those siblings, checked out next to it (`../maddi-mod`, `../maddi-dist`).

How to build, test and change maddi without tripping over the things that bite. New here?
Read [`docs/design/ARCHITECTURE.md`](docs/design/ARCHITECTURE.md) first for the module map and reading paths.

## Prerequisites

- A recent JDK. The project compiles on the Gradle daemon's JDK (development currently happens
  on JDK 26); the IDE-integration flows in `Taskfile.yml` require JDK 25+. There are no Gradle
  toolchain downloads — what's on your `JAVA_HOME` is what compiles. The build refuses a JDK older than 26 at
  once, in `settings.gradle.kts` (#5): `maddi-run-kotlin` compiles at source level 26.
- Nothing else for the core build. The IDE front ends additionally use Maven (Eclipse/Tycho)
  and Node/npm (VS Code); `task doctor` reports what is installed.

## Building and testing

```bash
./gradlew build          # compile + fast tests (everything NOT tagged "slow")
./gradlew slowTest       # the large-corpus smoke tests, one fork at a time
./gradlew :maddi-modification-link:test --tests 'TestLinkMethodCall'   # one spec
```

- The fast/slow split lives in `build-logic/src/main/kotlin/java-library-conventions.gradle.kts`:
  `test` excludes JUnit tag `slow`; `slowTest` runs only that tag and inherits each module's
  own `test` configuration (jvmArgs, heap via `TESTXMX`, system properties). Tag any test that
  parses a real-world corpus with `@Tag("slow")`.
- Slow corpus tests live mainly in `maddi-run-analysis` (guava, fernflower, langchain4j,
  timefold, jenkins-core, …) and `maddi-modification-analyzer` (`TestCloneBench`).
  `-Dclonebench.parallelism=<n>` tunes the CloneBench fork.
- **The corpus tests need the external `test-oss` corpus** — real open-source projects, cloned
  and built next to this repo. Without it they *skip silently* (JUnit assumptions): a green
  `slowTest` does not mean the proving ground ran. Setup lives in **`corpus/`** in this repo:
  run `task corpus:install:wired` (from the repo root; needs [go-task](https://taskfile.dev))
  to obtain every corpus at its pinned commit, build it and generate its `inputConfiguration.json`,
  and `task corpus:verify` to see what is present. Each corpus is one file in `corpus/catalogue/`;
  `task corpus:catalogue:config NAME=<corpus>` regenerates one. See `corpus/Taskfile.yml` for the
  full menu, including `corpus:test:slow` and `corpus:sweep`.
  Discovery: `TestOssCorpus` (in `maddi-run-openjdk`'s tests)
  defaults to `../../test-oss`, i.e. a sibling of the maddi checkout; override with
  `-Dtest.oss.root=/path/to/test-oss`. `TestCorpusSweep` sweeps whatever projects are present.
- **Bazel** is a proof of concept, not a second build: it covers the base modules of this repository
  (not the run-* front ends, which need maddi-mod), on JDK 27: `bazel build //...`,
  `bazel test //maddi-graph:maddi-graph_test`. Some tests only run under Gradle (relative
  class-file paths); Gradle is the build.

## Rules that are easy to violate and expensive to learn

1. **javac is not thread-safe.** All `JavacTask` access must stay single-threaded, and runs use
   `-XDuseUnsharedTable=true`. Before running or debugging anything on the openjdk front end,
   read [`maddi-inspection-openjdk/parsing-stability.md`](maddi-inspection-openjdk/parsing-stability.md).
2. **`TypeInfo`/`MethodInfo`/`FieldInfo` are single-instance** per (FQN, source set): compare
   with `==`, never `equals`.
3. **Properties are write-once.** Absence means *undecided*, which is first-class state — the
   iterating analyzer revisits. Only the guarded `TolerantWrite` may refine monotonically.
4. **The golden rule for engine changes**: performance or engine-structure changes are accepted
   only with a byte-identical `FPDUMP` A/B comparison on the proving-ground corpora (modulo the
   documented constructor non-confluence). Speed never buys verdict changes.
5. **Concept changes must land in the docs.** If you change what the analyzer *means* (levels,
   link natures, convergence rules), update `road-to-immutability/llm-summary.md` (and the book
   chapter if affected) in the same change.

## Proposing a change

**Open an issue first for anything non-trivial.** A typo fix or an obviously-correct one-liner can
go straight to a pull request; anything that changes behaviour, adds a dependency, or takes more
than an afternoon is worth agreeing on first — maddi has strong opinions about what its
annotations *mean*, and a technically fine PR can still be wrong about the semantics.

Pull requests target **`devel`**, not `main`. GitHub proposes `main`, which is the default branch, so
change the PR's base to `devel`. `main` only moves when a release gate promotes a tested `devel`. The
maintainer pushes directly; contributors open PRs. CI runs
`./gradlew build` (compile plus everything not tagged `slow`) on every PR, and it must be green.

**Sign the Contributor License Agreement, once.** maddi is Apache-2.0, and contributions are made
under the [CodeLaser Contributor License Agreement](CLA.md). In short: you keep the copyright in
what you write; CodeLaser BV receives a licence to use it, including under other terms than
Apache-2.0, and undertakes to keep it available under a free licence; and you confirm that it is
yours to contribute. The agreement's first section says the same in plain words.

On your first pull request a bot asks for the signature. Reply with the comment it quotes,
*I have read the CLA Document and I hereby sign the CLA*, and the check turns green. The signature
covers every later pull request to maddi, maddi-mod and maddi-dist. Contributing on behalf of your
employer, or as a company? Have someone who can sign for it send the agreement to
cla@codelaser.io, as [its §9](CLA.md#9-how-to-accept) explains.

Commits need no `Signed-off-by` line. maddi used the Developer Certificate of Origin until 0.9.5;
the CLA replaces it.

Before opening the PR, the two rules most likely to send it back: an engine or performance change
needs a byte-identical `FPDUMP` A/B run on the proving-ground corpora, and a change to what the
analyzer *means* must update `road-to-immutability/llm-summary.md` in the same PR. Both are spelled
out above and repeated in the pull request template.

## Names that must not appear

maddi is public, and it is developed alongside closed-source CodeLaser work and exercised against
a customer codebase. **That customer, its packages and its class names must not appear anywhere in
this repository** — not in documentation, not in comments, not in test fixtures, not in commit
messages. Defect write-ups regularly quote a stack trace or a package name; that is exactly where
the leak happens.

Use the established stand-ins:

| Instead of | Write |
|---|---|
| the customer's codebase | `closed-core` |
| its packages | `com.example.*` |
| its drivers/config classes in the private workspace | the same name with `ClosedCore` in place of the customer's |

A local guard enforces this. **Enable it once per clone or worktree** — git does not do it for you:

```bash
git config core.hooksPath .githooks
```

That installs a `pre-commit` hook (scans the staged content) and a `commit-msg` hook (scans the
message — the log is as public as the tree). To scan by hand:

```bash
.githooks/scan-internal-names.pl --tracked    # the whole repository
.githooks/scan-internal-names.pl --staged     # what a commit would record
```

**The term list is deliberately not in this repository.** A list of the names to redact is a decoder
ring for the redaction — publishing it here would undo the thing it enforces. The scanner looks for
it in `$MADDI_INTERNAL_NAMES`, then `git config maddi.internalNames`, then
`~/.config/maddi/internal-names.txt`. [`.githooks/internal-names.txt.example`](.githooks/internal-names.txt.example)
documents the format, including the one rule for writing a pattern: it must not match itself, or the
list reports the repository against itself.

With no list present the hook prints a notice and passes — an outside contributor cannot leak names
they were never given. A list that is *configured but missing* is an error, so a broken maintainer
setup fails loudly instead of silently disarming the guard. `git commit --no-verify` bypasses the
hook entirely; there is no legitimate reason to.

## Diagnostics and gates

The engine reads opt-out/diagnostic gates from the environment (via `Gate`), including:
`NOWORKLIST` (disable the dirty-element worklist), `PARALLEL` (parallel iteration),
`NOCYCLEBREAKING`, `FPDUMP=<file>` (per-element verdict dump — the basis of A/B comparisons),
`MLTRACE` (link-engine tracing), plus link-module-specific gates. See llm-summary §Convergence
and `maddi-modification-link/linking-manual.md` for context.

The boolean simplifier (`maddi-cst-impl`, `expression.eval`) has its own gates, read by `EvalSwitches`:
`NOSTRUCTNEG` (answer `isNegationOf` for an And against an Or by De Morgan plus re-simplification
instead of the pairwise operand walk), `NOSCOPEDNEGMEMO` (no per-operation negation memo: expressions
over local variables are then negated afresh each time) and `NOSORTKEYS` (sort And/Or operands through
the TreeMap grouping instead of one keyed stable sort), `NOATOMNEG` (an atom against an And/Or negates the
compound in full, at any size) and `NOEARLYCAP` (the pairwise negation check of an And/Or runs before its
complexity cap rather than after). Each restores the behaviour before the gate's introduction, for an A/B in one
JVM. The evaluator's limits are `EvalOptions` (complexity cap, per-operation work budget, cost-aware charging),
which a caller sets on the inspector with `JavaInspectorImpl.setEvalOptions` before `initialize`.

## Test conventions

- **Spec-by-example**: the link engine's behavior is specified by `TestLinkMethodCall` and
  friends — extend those rather than writing ad-hoc assertions elsewhere.
- Keep test files focused and grouped by nature (one theme per file); don't grow grab-bag test
  classes.
- The proving-ground corpora (timefold, langchain4j, fernflower, guava, activemq, jenkins-core,
  camel-core) are kept certified and crash-free; a change that breaks certification is not done.
  They come from the `test-oss` corpus above — make sure it is installed before trusting a
  corpus run.

## IDE front-end development

The **Eclipse plugin** (Maven/Tycho) and **VS Code extension** (TypeScript/npm) live outside
the Gradle build; [`Taskfile.yml`](Taskfile.yml) drives them (`brew install go-task`, then
`task` to list everything):

```bash
task doctor         # report the toolchain: JDK, Maven, Node/npm, VS Code (+redhat.java), Eclipse
task install:tools  # install what's missing (Homebrew)
task gradle-ide     # shared artifacts: platform + ide-client to ~/.m2, daemon installDist
task eclipse:build  # Tycho build → p2 update site
task vscode:run     # launch an Extension Development Host with the extension loaded
task vscode:package # produce the .vsix (compiled extension + bundled daemon)
```

The **IntelliJ plugin** is not in the Taskfile — it is a regular Gradle module using the
IntelliJ Platform plugin: `./gradlew :maddi-intellij:runIde` starts a sandboxed IDE with the
plugin and the freshly built daemon.

State of the plugin: `maddi-eclipse/README.md`; open items: `docs/roadmap/ide-todo.md`.

## Releasing

Publishing is **not yet active**. The strategy, the wiring completed so far, and the Maven
Central mechanics (GPG/JReleaser, as an appendix) are recorded in
[`docs/PUBLISHING.md`](docs/PUBLISHING.md); `release-cli.sh` builds and uploads the CLI distribution
zips when the time comes.

## Documentation conventions

- Maintained references live next to what they document (module `README.md`s, the linking
  manual, `parsing-stability.md`) or at the root (`README.md`, this file) or in `docs/` (`docs/design/ARCHITECTURE.md`, `docs/PUBLISHING.md`).
- Cross-module working notes, plans and investigation reports go in `docs/`, in the subdirectory that
  fits (`design/`, `roadmap/`, `defects/`, `status/`, `project/` — see `docs/README.md`) — add new ones to
  the index in [`docs/README.md`](docs/README.md) with a status label.
- Module-local bug notes go in the module's `notes/` directory.
- `AGENTS.md` and `CLAUDE.md` carry the LLM-assistant entry points; keep them short and
  pointer-based (they should link to references, not duplicate them).
