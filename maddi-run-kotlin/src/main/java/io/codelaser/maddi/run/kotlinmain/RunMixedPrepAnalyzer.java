/*
 * maddi: a modification analyzer for duplication detection and immutability.
 * Copyright 2020-2026, CodeLaser BV, https://github.com/CodeLaser/maddi
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.codelaser.maddi.run.kotlinmain;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.codelaser.maddi.analysis.api.AnalysisEngine;
import io.codelaser.maddi.analysis.api.AnalysisEngines;
import io.codelaser.maddi.analysis.api.AnalysisProblem;
import io.codelaser.maddi.analysis.api.ModificationOptions;
import io.codelaser.maddi.analysis.api.ModificationRequest;
import io.codelaser.maddi.analysis.api.PrepRequest;
import io.codelaser.maddi.callgraph.ComputeAnalysisOrder;
import io.codelaser.maddi.cst.api.analysis.Value;
import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.info.Info;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.cst.impl.analysis.PropertyImpl;
import io.codelaser.maddi.cst.impl.analysis.ValueImpl;
import io.codelaser.maddi.graph.G;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.resource.InputConfiguration;
import io.codelaser.maddi.inspection.mixed.MixedProjectInspector;
import io.codelaser.maddi.kotlin.api.PlaceholderCensus;
import io.codelaser.maddi.kotlin.realm.K2Realm;
import io.codelaser.maddi.util.Trie;

/**
 * Prep-only runner for a mixed Java+Kotlin project. Parses the input configuration with
 * {@link MixedProjectInspector} — the openjdk and K2 front-ends share one core (so a cross-language reference
 * resolves to a single {@link TypeInfo}), each type keeps its own source set, and the configuration's library
 * class-path parts are honoured — then runs the prep analysis (call graph + analysis order) over the combined
 * primary types.
 * <p>
 * It deliberately stops after prep: no modification analysis is run and no results are written (the modification
 * analysis has open issues on real code, handled elsewhere). It inherits {@link MixedProjectInspector}'s current
 * scope (Java↔Java across rebuilt source sets, and a project mixing both cross-language directions in one module,
 * are follow-ups).
 * <p>
 * The running JVM must be started with the openjdk {@code --add-exports jdk.compiler/com.sun.tools.javac.*=ALL-UNNAMED}.
 */
public class RunMixedPrepAnalyzer {
    private static final Logger LOGGER = LoggerFactory.getLogger(RunMixedPrepAnalyzer.class);

    /**
     * A small summary of a run: the number of Kotlin/Java/primary types, the analysis-order size, and how many
     * elements prep had to isolate (0 when it ran clean), and how many primary types were concluded immutable
     * (0 when no modification analysis ran — and a telltale that the annotated APIs were not loaded when one
     * did).
     */
    public record Summary(int kotlinTypes, int javaTypes, int primaryTypes, int analysisOrderSize,
                          int prepErrors, int immutableTypes, int placeholders) {
    }

    /**
     * What the CLI can vary, beyond the input configuration. A record rather than more {@code go} overloads:
     * the mixed runner now serves a command line with the SAME flags as the Java one (see
     * {@code kotlinmain.Main}), so this list grows with the options the mixed pipeline learns to honour —
     * and an option it does NOT honour is refused there by name, never quietly dropped.
     *
     * @param reachability the reachability pass (MODREACH) after the fixpoint, as the Java command line and the IDE
     *                     daemon run it; it also records culprits when Culprits.ENABLED. On by default; the
     *                     environment variable {@code MODREACH=0} turns it off, as for Java.
     */
    public record Options(boolean modification, List<String> analysisResultsDirs, boolean parallel,
                          boolean warnNearMisses, String analysisResultsTargetDir, boolean ownership,
                          boolean closedWorld, boolean reachability) {
        public Options(boolean modification, List<String> analysisResultsDirs, boolean parallel,
                       boolean warnNearMisses, String analysisResultsTargetDir, boolean ownership,
                       boolean closedWorld) {
            this(modification, analysisResultsDirs, parallel, warnNearMisses, analysisResultsTargetDir, ownership,
                    closedWorld, !"0".equals(System.getenv("MODREACH")));
        }

        public Options(boolean modification, List<String> analysisResultsDirs) {
            this(modification, analysisResultsDirs, false, false, null);
        }

        public Options(boolean modification, List<String> analysisResultsDirs, boolean parallel,
                       boolean warnNearMisses) {
            this(modification, analysisResultsDirs, parallel, warnNearMisses, null);
        }

        public Options(boolean modification, List<String> analysisResultsDirs, boolean parallel,
                       boolean warnNearMisses, String analysisResultsTargetDir) {
            this(modification, analysisResultsDirs, parallel, warnNearMisses, analysisResultsTargetDir, false, false);
        }
    }

    public Summary go(InputConfiguration inputConfiguration) throws IOException {
        return go(inputConfiguration, false, List.of());
    }

    public Summary go(InputConfiguration inputConfiguration, boolean modification) throws IOException {
        return go(inputConfiguration, modification, List.of());
    }

    /**
     * @param modification            also run the iterating modification/immutability analysis over the prep
     *                                result. The analyzer takes a {@code JavaInspector}; a Kotlin-only project
     *                                has one anyway, since the mixed driver's openjdk inspector owns the
     *                                shared core.
     * @param analysisResultsDirs     pre-analyzed annotations for library types (the AAPI archive). Without
     *                                them every library type is an unknown, so nothing built on one can be
     *                                concluded immutable and the run reports only {@code @FinalFields} and
     *                                {@code @Mutable} — which is exactly what detekt did before this.
     */
    public Summary go(InputConfiguration inputConfiguration, boolean modification,
                      List<String> analysisResultsDirs) throws IOException {
        return go(inputConfiguration, new Options(modification, analysisResultsDirs));
    }

    public Summary go(InputConfiguration inputConfiguration, Options options) throws IOException {
        // idempotent: the CLI installs the realm before it gets here; a test or embedder that calls this
        // runner directly gets it installed on the way in, from -Dmaddi.k2.classpath / -Dmaddi.k2.home
        K2Realm.installIfAbsent();
        // prep always runs here, so the engine is always needed: ask before the (expensive) mixed parse
        AnalysisEngine engine = AnalysisEngines.require("the mixed Java+Kotlin runner's prep");
        boolean modification = options.modification();
        List<String> analysisResultsDirs = options.analysisResultsDirs();
        // ⛔ the Java CLI's parse options, ignoreModule above all: with modules on, javac resolved a set's upstream
        // project types as modules, from their build output, and refused the parse wherever that class file and
        // the source commit disagreed (the jfocus workspace: 321 "already committed ... FROM A COMPILED ARTIFACT")
        JavaInspector.ParseOptions parseOptions = new JavaInspector.ParseOptions.Builder()
                .setDetailedSources(true)
                .setFailFast(false)
                .setLombok(inputConfiguration.containsLombok())
                .setIgnoreModule(true)
                // as the other runners: the configured parallelism. The javac front end reads it nowhere today (only
                // the congocc inspector does), so this changes nothing yet; set, the option means the same in each.
                .setParallel(options.parallel())
                .build();
        MixedProjectInspector.Result parsed = new MixedProjectInspector(new MixedProjectInspector.Settings(parseOptions))
                .parse(inputConfiguration);
        Runtime runtime = parsed.getRuntime();

        Set<TypeInfo> primaryTypes = Stream.concat(parsed.getKotlinTypes().stream(), parsed.getJavaTypes().stream())
                .map(TypeInfo::primaryType)
                .collect(Collectors.toUnmodifiableSet());
        LOGGER.info("Mixed parse produced {} Kotlin and {} Java type(s), {} primary; running prep analyzer",
                parsed.getKotlinTypes().size(), parsed.getJavaTypes().size(), primaryTypes.size());

        // ⭐ BEFORE anything is concluded: how much of the Kotlin the front end could not read. A placeholder is
        // EMPTY to every consumer downstream, so a hole in a body is indistinguishable from a body with nothing
        // to say — unless a run says how many there are. Disclosed like the by-name lane's unresolvedSinkCalls.
        PlaceholderCensus placeholderCensus = PlaceholderCensus.of(parsed.getKotlinTypes());
        if (placeholderCensus.getTotal() > 0) {
            LOGGER.warn("{}", placeholderCensus.report());
        } else {
            LOGGER.info("{}", placeholderCensus.report());
        }
        writePlaceholderDump(placeholderCensus);

        // AFTER the parse, as in run-openjdk's RunAnalyzer: only by now is the compiled-types manager
        // populated, and loading earlier resolves none of the hint types. The source set of request is a
        // Kotlin one here — that is where the lookups originate, and it is what the distance-based resolution
        // in InfoByFqn measures from.
        if (!analysisResultsDirs.isEmpty()) {
            SourceSet sourceSetOfRequest = parsed.getKotlinBySourceSet().keySet().stream().findFirst()
                    .orElseGet(() -> inputConfiguration.sourceSets().stream().findAny().orElse(null));
            LOGGER.info("Loading analyzed analysis hints from {} (source set of request {})",
                    analysisResultsDirs, sourceSetOfRequest);
            engine.resultsLoader(runtime, sourceSetOfRequest).load(analysisResultsDirs);
        }
        // after the archive is loaded, before anything is concluded: which library members the source calls, and
        // whether a contract reached each (absent -Dmaddi.libraryCallDump: no walk, no cost). Not without an archive:
        // every member is DEFAULT then, and a prep-only run of the same corpus test class (coil's) overwrote the
        // census its archive-loading run had just written
        if (!analysisResultsDirs.isEmpty()) {
            writeLibraryCallDump(engine, runtime,
                    Stream.concat(parsed.getKotlinTypes().stream(), parsed.getJavaTypes().stream()).toList());
        }

        // Fault-tolerant, as in run-openjdk's RunAnalyzer: one failing method must not deny analysis to a whole
        // corpus. The Kotlin front end has more rough edges than the Java one, so this matters more here, not
        // less — prep aborted detekt outright at 652 of 1,202 types before this.
        var prepOutcome = engine.prep(new PrepRequest(runtime, primaryTypes, List.of(), _ -> false,
                options.parallel(), true));
        G<Info> callGraph = prepOutcome.callGraph().graph();
        int prepErrors = report("Prep", prepOutcome.problems());
        List<Info> order = new ComputeAnalysisOrder().go(callGraph);
        LOGGER.info("Prep analysis order has size {}", order.size());

        int immutableTypes = 0;
        if (modification) {
            LOGGER.info("Starting modification analysis over {} element(s)", order.size());
            ModificationOptions modificationOptions = new ModificationOptions(
                    30, // safety net; the loop exits on convergence/certification/plateau
                    true,
                    options.reachability() ? Boolean.TRUE : null, // the reachability pass needs object creations
                    options.reachability() ? Boolean.TRUE : null,
                    true, // isolate a crash on one element rather than abort the run
                    options.warnNearMisses(), false, false)
                    .withOwnership(options.ownership(), options.closedWorld());
            // the graph enables worklist narrowing
            engine.modification(new ModificationRequest(parsed.getJavaInspector(), order, callGraph, primaryTypes,
                    modificationOptions, null));
            LOGGER.info("Modification analysis finished");
            immutableTypes = (int) primaryTypes.stream().filter(RunMixedPrepAnalyzer::isImmutable).count();
            // every SOURCE type, not the primaries: a verdict that moves between runs may well be a nested
            // type's, and a dump that cannot show it cannot rule it out either (#34)
            writeVerdicts(Stream.concat(parsed.getKotlinTypes().stream(), parsed.getJavaTypes().stream()).toList());
            writeMemberVerdicts(Stream.concat(parsed.getKotlinTypes().stream(), parsed.getJavaTypes().stream()).toList());
            writeMemberCulprits(Stream.concat(parsed.getKotlinTypes().stream(), parsed.getJavaTypes().stream()).toList());
        }
        writeAnalysisResults(engine, options.analysisResultsTargetDir(), runtime, parsed, primaryTypes,
                inputConfiguration);
        return new Summary(parsed.getKotlinTypes().size(), parsed.getJavaTypes().size(),
                primaryTypes.size(), order.size(), prepErrors, immutableTypes, placeholderCensus.getTotal());
    }

    /**
     * ⭐ The encode half of the round trip (`TestKotlinAnalysisRoundTrip`): write what was concluded, so a
     * later run — incremental analysis, the IDE daemon, or a consumer of this project's results — can read it
     * back instead of recomputing it.
     *
     * <p>⛔ The codec is not interchangeable. {@code WriteAnalysisResults}' two-argument overload builds a
     * prep-work codec, whose property provider cannot know {@code methodLinks} — that Property is declared in
     * maddi-modification-link, which maddi-modification-prepwork does not and must not depend on. Written with
     * the wrong codec the file is unreadable, and the reader does not degrade: it asserts, and the WHOLE file
     * is lost. {@code LinkCodec} is the matching pair, and {@code restoreCodec()} its read side.
     *
     * <p>⚠ Without {@code --analysis-steps=modification} the results carry only what prep concluded. That is a
     * legitimate thing to write, but it is not a full analysis, and a reader cannot tell the two apart from
     * the file alone — so the log says which it was.
     */
    private void writeAnalysisResults(AnalysisEngine engine, String targetDir, Runtime runtime, MixedProjectInspector.Result parsed,
                                      Set<TypeInfo> primaryTypes, InputConfiguration inputConfiguration)
            throws IOException {
        if (targetDir == null || targetDir.isBlank() || "none".equalsIgnoreCase(targetDir)) return;
        SourceSet sourceSetOfRequest = parsed.getKotlinBySourceSet().keySet().stream().findFirst()
                .orElseGet(() -> inputConfiguration.sourceSets().stream().findAny().orElse(null));
        Trie<TypeInfo> trie = new Trie<>();
        primaryTypes.forEach(ti -> trie.add(ti.packageName().split("\\."), ti));
        engine.writeResultsWithLinks(runtime, parsed.getJavaInspector(), sourceSetOfRequest, new File(targetDir), trie);
        LOGGER.info("Wrote analysis results for {} primary type(s) to {}", primaryTypes.size(), targetDir);
    }

    /**
     * Every placeholder as {@code <kind> <owner> <line>:<pos>}, to the file named by
     * {@code -Dmaddi.placeholderDump} (absent: no file, no cost). ⭐ The count says how big the front end's
     * blind spot is; only this says WHERE, and the two questions have different answers — detekt's biggest
     * kind is {@code k2-unresolved-call:add}, which a four-line fixture of `mutableListOf().add(...)`
     * converts perfectly. A worklist needs the sites.
     */
    private static void writePlaceholderDump(PlaceholderCensus census) throws IOException {
        String target = System.getProperty("maddi.placeholderDump");
        if (target == null || target.isBlank()) return;
        Path path = Path.of(target);
        if (path.getParent() != null) Files.createDirectories(path.getParent());
        Files.write(path, census.dumpLines());
        LOGGER.info("Wrote {} placeholder site(s) to {}", census.getSites().size(), path);
    }

    /**
     * Every library member the source calls under a {@code kotlin.} package, one
     * {@code <calls> <contracted|DEFAULT> <member> <parameter types>} line, most-called first, to the file named by
     * {@code -Dmaddi.libraryCallDump} (absent: no file, no cost). ⭐ An uncontracted library method is a MODIFYING
     * one — it modifies its receiver and every non-trivial argument (ShallowMethodAnalyzer) — so this is the
     * worklist for the Kotlin archive: the calls the analysis currently reads as writes. "contracted" means the
     * loaded archive marked the callee ANNOTATED_API (not NON_MODIFYING_METHOD: a static has no receiver, so a
     * contracted extension function never carries one); written after the load and before prep, so nothing
     * computed can pass for a contract. A constructor counts as its type's {@code <init>}.
     */
    private static void writeLibraryCallDump(AnalysisEngine engine, Runtime runtime, List<TypeInfo> sourceTypes)
            throws IOException {
        String target = System.getProperty("maddi.libraryCallDump");
        if (target == null || target.isBlank()) return;
        Map<MethodInfo, Integer> calls = new HashMap<>();
        Map<Object, Boolean> seen = new IdentityHashMap<>();
        for (TypeInfo type : sourceTypes) countLibraryCalls(type, calls, seen);
        // The 5th column is what the analysis WILL read: "this" for a modifying instance method, the index of each
        // parameter it takes as modified, "-" for none. A member the archive does not list gets its defaults here,
        // from the same ShallowMethodAnalyzer the link computer would run on it later with the same (loaded) jdk
        // data -- so the values are the ones the analysis uses, only computed earlier. ⛔ Guessing harm from a type
        // NAME overcounts: jdk/JavaLang makes Iterable and CharSequence @Immutable(hc=true), unmodified by default.
        engine.applyShallowDefaults(runtime, calls.keySet());
        List<String> lines = calls.entrySet().stream()
                .sorted(Map.Entry.<MethodInfo, Integer>comparingByValue().reversed()
                        .thenComparing(e -> e.getKey().fullyQualifiedName()))
                .map(e -> e.getValue() + "\t"
                          + (e.getKey().analysis().haveAnalyzedValueFor(PropertyImpl.ANNOTATED_API)
                        ? "contracted" : "DEFAULT") + "\t" + e.getKey().fullyQualifiedName()
                          // the UNERASED parameter types: an erased Object is a bare T (unmodified by default) or a
                          // real Object (modified), and only these tell them apart
                          + "\t" + e.getKey().parameters().stream()
                                  .map(p -> p.parameterizedType().toString().replaceFirst("^Type ", ""))
                                  .collect(Collectors.joining(", "))
                          + "\t" + modifies(e.getKey()))
                .toList();
        Path path = Path.of(target);
        if (path.getParent() != null) Files.createDirectories(path.getParent());
        Files.write(path, lines);
        LOGGER.info("Wrote {} library member(s), {} call(s), to {}", lines.size(),
                calls.values().stream().mapToInt(Integer::intValue).sum(), path);
    }

    private static String modifies(MethodInfo m) {
        List<String> out = new ArrayList<>();
        if (!m.isStatic() && !m.isConstructor()
            && !m.analysis().getOrDefault(PropertyImpl.NON_MODIFYING_METHOD, ValueImpl.BoolImpl.FALSE).isTrue()) {
            out.add("this");
        }
        m.parameters().stream()
                .filter(p -> !p.analysis().getOrDefault(PropertyImpl.UNMODIFIED_PARAMETER, ValueImpl.BoolImpl.FALSE).isTrue())
                .forEach(p -> out.add(String.valueOf(p.index())));
        return out.isEmpty() ? "-" : String.join(",", out);
    }

    private static void countLibraryCalls(TypeInfo type, Map<MethodInfo, Integer> calls, Map<Object, Boolean> seen) {
        if (seen.put(type, true) != null) return;
        type.subTypes().forEach(sub -> countLibraryCalls(sub, calls, seen));
        Stream.concat(type.constructors().stream(), type.methodStream()).forEach(m -> {
            if (seen.put(m, true) != null || m.methodBody() == null) return;
            m.methodBody().visit(e -> {
                MethodInfo callee = e instanceof MethodCall mc ? mc.methodInfo()
                        // an anonymous creation calls its superclass constructor (maddi#214)
                        : e instanceof ConstructorCall cc ? cc.constructor() : null;
                // the PRIMARY type's package: a nested or local type has none of its own
                String pkg = callee == null ? null : callee.typeInfo().primaryType().packageName();
                if (pkg != null && pkg.startsWith("kotlin") && callee.typeInfo().compilationUnit().externalLibrary()) {
                    calls.merge(callee, 1, Integer::sum);
                }
                return true;
            });
        });
    }

    /**
     * The immutability verdict of every primary type, one {@code <verdict> <fqn>} line, sorted by name, to the
     * file named by {@code -Dmaddi.verdictDump} (absent: no file, no cost). A count is not enough to debug a run
     * that disagrees with the previous one over the same tree (#34): two dumps diff to the types that moved,
     * which is where a cause can be looked for. Never assert on this — it is an instrument, not a result.
     */
    private static void writeVerdicts(List<TypeInfo> types) throws IOException {
        String target = System.getProperty("maddi.verdictDump");
        if (target == null || target.isBlank()) return;
        List<String> lines = types.stream()
                .map(t -> verdict(t) + " " + t.fullyQualifiedName())
                .sorted(Comparator.comparing(s -> s.substring(s.indexOf(' ') + 1)))
                .toList();
        Path path = Path.of(target);
        if (path.getParent() != null) Files.createDirectories(path.getParent());
        Files.write(path, lines);
        LOGGER.info("Wrote {} type verdict(s) to {}", lines.size(), path);
    }

    /**
     * The member-level verdicts, to the file named by {@code -Dmaddi.memberVerdictDump} (absent: no file, no cost):
     * {@code F <unmodified> <field>}, {@code M <non-modifying> <method>} and {@code P <unmodified> <method>#<i>}, one per
     * line, sorted. ⭐ The type-level {@link #writeVerdicts} dump did not move when library contracts turned 20 field
     * reads from modified to unmodified in a fixture: a detekt type blocked by something else keeps its level, so
     * the improvement is visible only here. An instrument, never asserted.
     */
    private static void writeMemberVerdicts(List<TypeInfo> types) throws IOException {
        String target = System.getProperty("maddi.memberVerdictDump");
        if (target == null || target.isBlank()) return;
        List<String> lines = new ArrayList<>();
        Map<Object, Boolean> seen = new IdentityHashMap<>();
        for (TypeInfo type : types) memberVerdicts(type, lines, seen);
        Collections.sort(lines);
        Path path = Path.of(target);
        if (path.getParent() != null) Files.createDirectories(path.getParent());
        Files.write(path, lines);
        LOGGER.info("Wrote {} member verdict(s) to {}", lines.size(), path);
    }

    /**
     * The culprit of every member judged modified, to the file named by {@code -Dmaddi.memberCulpritDump} (absent: no
     * file): {@code <kind> <member>} and then one {@code   file:line:col text} line per step, the element's own statement
     * first. Culprits are recorded only when the environment has {@code CULPRITS} set (Culprits.ENABLED). An
     * instrument, to explain a verdict that differs between two runs (TestKotlinVsJavaFernflower, maddi-mod#145).
     */
    private static void writeMemberCulprits(List<TypeInfo> types) throws IOException {
        String target = System.getProperty("maddi.memberCulpritDump");
        if (target == null || target.isBlank()) return;
        Map<String, List<String>> byMember = new java.util.TreeMap<>();
        Map<Object, Boolean> seen = new IdentityHashMap<>();
        for (TypeInfo type : types) memberCulprits(type, byMember, seen);
        List<String> lines = new ArrayList<>();
        byMember.forEach((member, steps) -> {
            lines.add(member);
            lines.addAll(steps);
        });
        Path path = Path.of(target);
        if (path.getParent() != null) Files.createDirectories(path.getParent());
        Files.write(path, lines);
        LOGGER.info("Wrote {} member culprit(s) to {}", byMember.size(), path);
    }

    private static void memberCulprits(TypeInfo type, Map<String, List<String>> byMember, Map<Object, Boolean> seen) {
        if (seen.put(type, true) != null) return;
        type.subTypes().forEach(sub -> memberCulprits(sub, byMember, seen));
        type.fields().forEach(f -> culprit("F " + f.fullyQualifiedName(), f.analysis(), byMember));
        type.methodStream().forEach(m -> {
            culprit("M " + m.fullyQualifiedName(), m.analysis(), byMember);
            m.parameters().forEach(p -> culprit("P " + m.fullyQualifiedName() + "#" + p.index(), p.analysis(), byMember));
        });
    }

    private static void culprit(String member, io.codelaser.maddi.cst.api.analysis.PropertyValueMap analysis,
                                Map<String, List<String>> byMember) {
        Value.Culprit culprit = analysis.getOrNull(PropertyImpl.MODIFIED_CULPRIT, ValueImpl.CulpritImpl.class);
        if (culprit == null || culprit.steps().isEmpty()) return;
        byMember.put(member, culprit.steps().stream().map(st -> "  " + fileName(st.uri()) + ":" + st.line() + ":"
                                                                + st.column() + " " + st.text()).toList());
    }

    private static String fileName(String uri) {
        if (uri == null) return "?";
        int slash = uri.lastIndexOf('/');
        return slash < 0 ? uri : uri.substring(slash + 1);
    }

    private static void memberVerdicts(TypeInfo type, List<String> lines, Map<Object, Boolean> seen) {
        if (seen.put(type, true) != null) return;
        type.subTypes().forEach(sub -> memberVerdicts(sub, lines, seen));
        type.fields().forEach(f -> lines.add("F " + bool(f.analysis().getOrNull(PropertyImpl.UNMODIFIED_FIELD,
                ValueImpl.BoolImpl.class)) + " " + f.fullyQualifiedName()));
        type.methodStream().forEach(m -> {
            lines.add("M " + bool(m.analysis().getOrNull(PropertyImpl.NON_MODIFYING_METHOD, ValueImpl.BoolImpl.class))
                      + " " + m.fullyQualifiedName());
            m.parameters().forEach(p -> lines.add("P " + bool(p.analysis().getOrNull(PropertyImpl.UNMODIFIED_PARAMETER,
                    ValueImpl.BoolImpl.class)) + " " + m.fullyQualifiedName() + "#" + p.index()));
        });
    }

    private static String bool(Value.Bool value) {
        return value == null ? "NONE" : String.valueOf(value.isTrue());
    }

    /** The name of a type's {@code IMMUTABLE_TYPE} value, or {@code NONE} when the analysis concluded nothing. */
    private static String verdict(TypeInfo typeInfo) {
        Value.Immutable immutable = typeInfo.analysis()
                .getOrNull(PropertyImpl.IMMUTABLE_TYPE, ValueImpl.ImmutableImpl.class);
        return immutable == null ? "NONE" : immutable.toString();
    }

    /**
     * Whether a type reached either immutable level. Reported because it is the single number that says the
     * annotated APIs were in play: with no library annotations the analysis cannot conclude immutability for
     * anything built on a library type, so this is exactly zero while everything else still looks healthy.
     */
    private static boolean isImmutable(TypeInfo typeInfo) {
        Value.Immutable immutable = typeInfo.analysis()
                .getOrNull(PropertyImpl.IMMUTABLE_TYPE, ValueImpl.ImmutableImpl.class);
        return immutable != null && immutable.isAtLeastImmutableHC();
    }

    /** Log what was isolated, so a run that "succeeded" cannot hide how much it skipped. */
    private static int report(String phase, List<AnalysisProblem> exceptions) {
        if (exceptions.isEmpty()) return 0;
        LOGGER.error("{} produced {} error(s); the affected elements were skipped:", phase, exceptions.size());
        int i = 1;
        for (AnalysisProblem ae : exceptions) {
            Info info = ae.info();
            String at = info == null || info.source() == null ? "?" : info.source().compact2();
            Throwable cause = ae.cause();
            LOGGER.error("  [{}] {} ({}): {}: {}", i++, info, at, cause.getClass().getName(), cause.getMessage());
        }
        return exceptions.size();
    }
}
