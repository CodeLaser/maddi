# protobuf-java 3.25.5: analysis hints

Status: 2026-12-01. CodeLaser/maddi-mod#56, item 5. nacos is on 3.25.5, dolphinscheduler on 3.17.2.

- `Parser`: `parseFrom`, `parsePartialFrom`, `parseDelimitedFrom`, `parsePartialDelimitedFrom` leave the parser as
  it is (generated parsers are stateless singletons), and read a `byte[]`. A stream, a `CodedInputStream` or a
  `ByteBuffer` is consumed: the default. The #56 probe counted 18 parameters through `Parser.parseFrom`.

Not hinted, and right by default: `GeneratedMessageV3.parseWithIOException` and `parseDelimitedWithIOException`.
The #56 probe counted 12 parameters through them, but those are the `input` streams of the generated messages'
`parseFrom(InputStream)` and `parseFrom(CodedInputStream)`: parsing consumes them. The parser they are given is a
static field, not a parameter. (The helpers are protected, and the hint compiler analyses public members only, so a
hint there would not be compiled anyway.)

Side-loaded: not in `libs.jar`. A consumer preloads `analyzedPackageFiles/libs/protobuf`
(`--preload-analysis-results-dirs`), as for vavr and commons-collections4. A hint for a member that a project's
version of the library lacks is skipped at load. Regenerate with `./gradlew :maddi-aapi-parser:compileAnalysisHints`
(maddi-mod); the hint files are generated from the jars with javap, so only members that carry an annotation are in
them.
