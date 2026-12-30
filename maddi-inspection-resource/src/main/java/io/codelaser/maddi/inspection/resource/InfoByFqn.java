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

package io.codelaser.maddi.inspection.resource;

import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.info.TypeInfo;

/**
 * The shared type registry: fully-qualified name -> {@link TypeInfo}, with multi-source-set resolution
 * (when the same FQN exists in several source sets, {@link #getType} returns the one nearest in the
 * source-set dependency graph). It enforces the single-instance invariant per (FQN, source set)
 * (see the {@code Info} javadoc).
 * <p>
 * Promoted out of the openjdk parser so that every language front-end (the javac-based Java parser and
 * the K2-based Kotlin parser) can thread the same instance and thereby share one {@code TypeInfo} per
 * type across languages.
 * <p>
 * ⛔ <b>SHARED ACROSS THREADS, SO EVERY METHOD IS SYNCHRONIZED.</b> The scan is single-threaded, but the
 * {@code CompiledTypesManager} reads this registry from parallel analyzer threads, and its lazy loader writes it;
 * a host (the refactoring server) may serve requests while a parse runs. Plain maps under concurrent writers
 * lose entries, and two loaders that both miss a type both load it. See {@link #putIfAbsentFromSameOrigin}.
 */
public class InfoByFqn {
    private static final Logger LOGGER = LoggerFactory.getLogger(InfoByFqn.class);

    private final Map<String, TypeInfo> singleTypeByFqn = new HashMap<>();
    private final Map<String, List<TypeInfo>> multiTypeByFqn = new HashMap<>();
    // A library type that a class file of ANOTHER jar overwrote: the same name in another version, loaded while
    // another source set was being scanned. Resolution no longer finds it, but the code parsed before still calls
    // it, and analysis results must reach it (CodeLaser/maddi-mod#37). Kept here only; getType never reads it.
    private final Map<String, List<TypeInfo>> displacedLibraryTypesByFqn = new HashMap<>();

    private final Set<TypeInfo> loadedForThisSourceSet = new HashSet<>();

    // For a library type: the source set whose scan loaded it. That set's javac resolves the name to the class file
    // the type came from, which another set's need not (one class in two jars, CodeLaser/maddi#246). By identity.
    private final Map<TypeInfo, SourceSet> libraryTypeLoadedBy = new IdentityHashMap<>();

    /** The source set whose scan loaded this library type first, or null when not known. */
    public synchronized SourceSet loadedBy(TypeInfo libraryType) {
        return libraryTypeLoadedBy.get(libraryType);
    }

    // The class scanner's "type setup block" (access, type parameters, parent class, interfaces, annotations) must
    // run exactly once per TypeInfo, EVER -- not once per scanner. Each parse() builds a fresh ClassSymbolScanner,
    // but TypeInfo instances (and their still-open builders) are shared through this registry: a type left LAZILY-
    // loaded-but-uncommitted by one scanner would otherwise have its whole setup re-run by the next scanner (a later
    // parse's on-demand bytecode load), appending its interfaces/annotations a second time and tripping the "Extending
    // multiple identical interfaces" assertion in commit(). Persisting the guard here, alongside the shared TypeInfo
    // instances it keys on, makes the double-run impossible across scanner instances. Identity-keyed, like the scanner's
    // other guards. Source entries are cleared with the source TypeInfos in removeAllSources() (they are re-created with
    // fresh identities on re-parse); library/JDK entries persist for the inspector's lifetime, as those types do.
    private final Set<TypeInfo> classScannerSetupDone = Collections.newSetFromMap(new IdentityHashMap<>());

    /**
     * Returns true the first time this type's setup block is claimed; false on every later attempt (skip it).
     * <p>
     * ⭐ <b>The SOURCE scan claims it too</b> ({@code ScanCompilationUnit#continueType}), which is what makes this
     * the linear "who defines this type" state rather than merely a re-entry guard: a source-defined type's
     * hierarchy can no longer be built from a class file, in either order, in this parse or a later one. A source
     * scan that finds the claim already taken knows a class-file load got there first and clears what it left.
     */
    public synchronized boolean markClassScannerSetupDone(TypeInfo typeInfo) {
        return classScannerSetupDone.add(typeInfo);
    }

    public synchronized void removeAllSources() {
        singleTypeByFqn.values().removeIf(InfoByFqn::isSourceType);
        /*
         Rebuilt, as in removeType: the lists in this map are immutable (List.of, Stream.toList), and removeIf threw
         UnsupportedOperationException, which stopped JavaInspectorImpl.invalidateAllSources at its first line (the
         refactor server dropping hibernate-orm, CodeLaser/maddi#210). A name left with one type (a library copy of a
         source type) goes back to singleTypeByFqn: getType asserts that a multi entry holds two or more.
         */
        for (String fqn : List.copyOf(multiTypeByFqn.keySet())) {
            List<TypeInfo> remaining = multiTypeByFqn.get(fqn).stream().filter(ti -> !isSourceType(ti)).toList();
            if (remaining.size() >= 2) {
                multiTypeByFqn.put(fqn, remaining);
            } else {
                multiTypeByFqn.remove(fqn);
                if (remaining.size() == 1) singleTypeByFqn.put(fqn, remaining.getFirst());
            }
        }
        classScannerSetupDone.removeIf(InfoByFqn::isSourceType);
        // nor does the set of the source set being loaded keep the dropped source types reachable
        loadedForThisSourceSet.removeIf(InfoByFqn::isSourceType);
    }

    /**
     * Forget one source primary type and everything registered under it, so that a re-parse of its compilation unit
     * builds fresh {@code TypeInfo} objects rather than finding (and reusing) the stale ones. The counterpart of
     * {@link #removeAllSources()} for a single type; see {@code JavaInspector.InvalidationState#INVALID}.
     * <p>
     * "Under it" is decided by {@link #belongsTo}. The {@code classScannerSetupDone} guard is dropped along with the
     * type, exactly as {@code removeAllSources} does — the entries are identity-keyed on objects nobody will use again.
     */
    public synchronized void removeType(TypeInfo primaryType) {
        removeTypes(Collections.singleton(primaryType)); // may be asked for null, which Set.of refuses
    }

    /** {@link #removeType} for each of these, in one pass over the registry. */
    public synchronized void removeTypes(Set<TypeInfo> primaryTypes) {
        Predicate<TypeInfo> belongsToIt = belongsTo(primaryTypes);
        // the test, for every type registered, on several threads
        singleTypeByFqn.entrySet().parallelStream().filter(e -> belongsToIt.test(e.getValue()))
                .map(Map.Entry::getKey).toList().forEach(singleTypeByFqn::remove);
        for (String fqn : List.copyOf(multiTypeByFqn.keySet())) {
            // rebuild: the lists in this map are immutable (List.of/Stream.toList), so removeIf would throw
            List<TypeInfo> remaining = multiTypeByFqn.get(fqn).stream().filter(ti -> !belongsToIt.test(ti)).toList();
            if (remaining.size() == multiTypeByFqn.get(fqn).size()) continue; // nothing of ours in there
            if (remaining.isEmpty()) multiTypeByFqn.remove(fqn);
            else if (remaining.size() == 1) {
                multiTypeByFqn.remove(fqn);
                singleTypeByFqn.put(fqn, remaining.getFirst());
            } else multiTypeByFqn.put(fqn, remaining);
        }
        classScannerSetupDone.removeIf(belongsToIt);
        loadedForThisSourceSet.removeIf(belongsToIt);
    }

    /**
     * Does this type belong to one of the given primary types? Asked of the type itself via {@link TypeInfo#primaryType()},
     * which walks up through enclosing types <em>and enclosing methods</em> — so it also claims the anonymous types a
     * compilation unit registers ({@code a.b.C.$0}), which {@code recursiveSubTypeStream()} does not list and which,
     * left behind, make the re-scan of a source set throw "Duplicating type".
     * <p>
     * No separate source-set test: {@code TypeInfo} equality is fqn + source set, so comparing primary types already
     * spares a same-named type in another source set.
     */
    private static Predicate<TypeInfo> belongsTo(Set<TypeInfo> primaryTypes) {
        return typeInfo -> primaryTypes.contains(typeInfo.primaryType());
    }

    /**
     * Point this registry at the rewired copies: same FQN, same source set, new object (see {@code InfoMap}'s "BASIC
     * RULE OF REWIRING"). Registers a copy even when its type was absent, so a type that did not resolve before still
     * does.
     * <p>
     * Exactly these types, not their subtypes: the caller passes every type the rewire produced
     * ({@code InfoMap.rewiredTypes()}), which is the only complete list — anonymous classes, local classes and
     * lambdas are rewired too, and none of them is among a type's {@code subTypes()}.
     * <p>
     * All at once, because the setup claims are looked through as a whole: once per copy took 1.8 s of a 5.6 s
     * re-parse of timefold-solver.
     */
    public synchronized void replaceTypes(Collection<TypeInfo> copies) {
        copies.forEach(this::replaceType);
        /*
         ⛔ AND THE SETUP CLAIM MOVES WITH IT. The claim is identity-keyed: the original kept it for the inspector's
         lifetime, the copy never had it. Every rewired generation stayed reachable from this set (fernflower, the
         rewire driver's leak check: InstructionImpact x6 after five re-parses), and nothing stood between the copy
         and a class-file load setting up its hierarchy a second time. Equality is fqn + source set (the BASIC RULE),
         so the original is the entry equal to the copy but not the copy.
         */
        Map<TypeInfo, TypeInfo> copyByOriginal = new HashMap<>();
        copies.forEach(copy -> copyByOriginal.put(copy, copy));
        List<TypeInfo> claimed = new ArrayList<>();
        classScannerSetupDone.removeIf(t -> {
            TypeInfo copy = copyByOriginal.get(t);
            if (copy == null || copy == t) return false;
            claimed.add(copy);
            return true;
        });
        classScannerSetupDone.addAll(claimed);
    }

    private void replaceType(TypeInfo typeInfo) {
        String fqn = typeInfo.fullyQualifiedName();
        List<TypeInfo> multi = multiTypeByFqn.get(fqn);
        if (multi == null) {
            singleTypeByFqn.put(fqn, typeInfo);
        } else {
            SourceSet sourceSet = typeInfo.compilationUnit().sourceSet();
            multiTypeByFqn.put(fqn, multi.stream().map(m -> sameSourceSet(m, sourceSet) ? typeInfo : m).toList());
        }
    }

    private static boolean sameSourceSet(TypeInfo typeInfo, SourceSet sourceSet) {
        SourceSet ss = typeInfo.compilationUnit().sourceSet();
        return Objects.equals(ss, sourceSet);
    }

    /**
     * The primary source types registered for one source set, whatever registered them: those a scan recorded for
     * its compilation units, and those a compilation unit the scan then DROPPED left behind. The second group is
     * what a re-scan of the set must forget too, or it finds and reuses the stale, partly committed objects.
     */
    public synchronized Set<TypeInfo> primarySourceTypesOf(SourceSet sourceSet) {
        Set<TypeInfo> result = new LinkedHashSet<>();
        Stream.concat(singleTypeByFqn.values().stream(), multiTypeByFqn.values().stream().flatMap(List::stream))
                .filter(ti -> isSourceType(ti) && sourceSet.equals(ti.compilationUnit().sourceSet()))
                .map(TypeInfo::primaryType)
                .forEach(result::add);
        return result;
    }

    private static boolean isSourceType(TypeInfo ti) {
        return ti.compilationUnit().sourceSet() != null && !ti.compilationUnit().sourceSet().externalLibrary();
    }

    public synchronized void startOfNewSourceSet() {
        loadedForThisSourceSet.clear();
    }

    public synchronized void put(String fqn, TypeInfo typeInfo, SourceSet sourceSetOfCurrentTask) {
        loadedForThisSourceSet.add(typeInfo);
        if (isStub(typeInfo)) {
            // A STUB is not a definition, so it does not displace one: register it only where nothing better
            // stands. Every branch below reads the source set of what it finds, and a stub has none.
            TypeInfo present = singleTypeByFqn.get(fqn);
            if ((present == null || isStub(present)) && !multiTypeByFqn.containsKey(fqn)) {
                singleTypeByFqn.put(fqn, typeInfo);
            }
            return;
        }
        if (typeInfo.isPrimaryType() && typeInfo.compilationUnit().sourceSet().externalLibrary()
            && !typeInfo.compilationUnit().sourceSet().partOfJdk()) {
            libraryTypeLoadedBy.putIfAbsent(typeInfo, sourceSetOfCurrentTask);
        }
        /*
         ⛔ A NAME LIVES IN EXACTLY ONE OF THE TWO MAPS, AND A MULTI LIST NEVER LOSES ANOTHER SET'S COPY. The old code
         put a copy registered for another set into singleTypeByFqn while a multi list existed, and the next own-set
         copy found it as 'prev' and replaced the whole list by List.of(prev, new): every earlier copy was gone.
         Harmless while a lookup took whatever copy it found; fatal once a set may only take a copy it reaches
         (quarkus: some twenty integration-tests generate examples.GreeterGrpc, and two copies were left, so each test
         set's own main copy was missing: ClassSymbolScanner#unreachableSourceCopy, TestSameFqnInUnrelatedSourceSets).
         */
        TypeInfo prev = singleTypeByFqn.get(fqn);
        // ...and a properly loaded type DOES displace a stub, silently: nothing was known about that name.
        if (prev != null && isStub(prev)) prev = null;
        SourceSet set = typeInfo.compilationUnit().sourceSet();
        boolean own = sourceSetOfCurrentTask.equals(set);
        List<TypeInfo> list = multiTypeByFqn.get(fqn);
        if (list != null) {
            assert prev == null : "a name in both maps: " + fqn;
            TypeInfo sameSet = list.stream().filter(t -> sameSourceSet(t, set)).findFirst().orElse(null);
            if (sameSet != null && own) throw new UnsupportedOperationException("Duplicating type " + typeInfo);
            // another set's (or a reload of a library's) copy: replace that set's entry, keep the others
            multiTypeByFqn.put(fqn, Stream.concat(list.stream().filter(t -> t != sameSet), Stream.of(typeInfo))
                    .toList());
            LOGGER.debug("Appended to multi: {}", typeInfo.descriptor());
            return;
        }
        if (prev == null) {
            singleTypeByFqn.put(fqn, typeInfo);
            return;
        }
        boolean sameSetAsPrev = sameSourceSet(prev, set);
        if (own && sameSetAsPrev) throw new UnsupportedOperationException("Duplicating type " + typeInfo);
        if (!sameSetAsPrev && (own || isSourceType(prev))) {
            // two sets' copies: an own-set definition beside another set's, or another set's copy beside a source
            // type, which only the sets reaching it may take
            singleTypeByFqn.remove(fqn);
            multiTypeByFqn.put(fqn, List.of(prev, typeInfo));
            LOGGER.debug("Create multi: {}", typeInfo.descriptor());
            return;
        }
        // a library copy replaced: another version of the library, or the same jar re-read
        singleTypeByFqn.put(fqn, typeInfo);
        {
            LOGGER.info("Overwriting type {}, {} -> {}", typeInfo,
                    prev.compilationUnit().sourceSet(), typeInfo.compilationUnit().sourceSet());
            if (isDisplacedLibraryCopy(prev, typeInfo)) {
                SourceSet displacedSet = prev.compilationUnit().sourceSet();
                displacedLibraryTypesByFqn.merge(fqn, List.of(prev), (known, added) -> Stream.concat(
                        known.stream().filter(t -> !sameSourceSet(t, displacedSet)), added.stream()).toList());
            }
            // A same-set overwrite is legal in exactly one case: the same jar re-read through a different
            // class-file entry. A multi-release jar presents one FQN at both x/Y.class and
            // META-INF/versions/N/x/Y.class, and javac selects PER SOURCE SET (--release follows
            // SourceSet.sourceRelease()), so the reload in ClassSymbolScanner.classTypeInfo legitimately
            // arrives here with both types in the jar's own set. Same set AND same URI stays a defect:
            // nothing decided a reload, so someone committed the identical type twice.
            assert !prev.compilationUnit().sourceSet().equals(typeInfo.compilationUnit().sourceSet())
                    || !Objects.equals(prev.compilationUnit().uri(), typeInfo.compilationUnit().uri())
                    : "type " + fqn + " committed twice from " + typeInfo.compilationUnit().uri();
            // all sub-types must be removed as well:
            // TODO would a TreeMap be more efficient here? We'd have to balance
            String prefix = typeInfo.fullyQualifiedName() + ".";
            singleTypeByFqn.keySet().removeIf(key -> key.startsWith(prefix));
            multiTypeByFqn.keySet().removeIf(key -> key.startsWith(prefix));
        }
    }

    /**
     * Register a type just minted from a class file, unless the registry already holds one for the same FQN from
     * the same origin (same source set, same compilation-unit URI): then that one is returned and the new one must
     * be dropped. A different origin (a multi-release entry, a newer jar of another source set) is put as
     * {@link #put} does.
     * <p>
     * ⛔ <b>A LOAD CAN RE-ENTER ITSELF, ON ONE THREAD.</b> A class-file load builds the type's unit before it registers
     * the type, and the unit's package annotations can lead back to the type: micronaut's
     * {@code io.micronaut.http.client} is {@code @Requires(beans = HttpClientRegistry.class)}, and
     * {@code HttpClientRegistry<T extends HttpClient>} -- so the first load of {@code HttpClient} loaded it again,
     * registered by the inner load, and then committed a second time by the outer one: "type
     * io.micronaut.http.client.HttpClient committed twice", which refused a 225-source-set parse under -ea
     * (2026-10-09, TestPackageAnnotationNamesItsOwnType). The outer load now gets the inner one's instance. Check and
     * put are also one step under this registry's monitor, so two threads that both load a type agree the same way.
     */
    public synchronized TypeInfo putIfAbsentFromSameOrigin(String fqn, TypeInfo typeInfo,
                                                           SourceSet sourceSetOfCurrentTask) {
        TypeInfo present = sameOrigin(singleTypeByFqn.get(fqn), typeInfo);
        if (present == null) {
            List<TypeInfo> multi = multiTypeByFqn.get(fqn);
            if (multi != null) {
                present = multi.stream().map(m -> sameOrigin(m, typeInfo)).filter(Objects::nonNull)
                        .findFirst().orElse(null);
            }
        }
        if (present != null) return present;
        /*
         ⛔ A DISPLACED COPY IS STILL THE ONE OF ITS JAR. Jar 1's type, overwritten by jar 2's while another source set
         was scanned, and then read again from jar 1: the re-read must get the copy it had, not a third object. The
         code parsed before the overwrite calls that copy, and a fresh one with the same (FQN, source set) took its
         place in allTypes, so analysis results never reached it (nacos: slf4j-api 2.0.13 and 1.7.26, nacos-common's
         Logger calls left without a summary after a load, TestInfoByFqnAllTypes).
         */
        TypeInfo displaced = displacedFromSameOrigin(fqn, typeInfo);
        if (displaced != null) {
            put(fqn, displaced, sourceSetOfCurrentTask);
            displacedLibraryTypesByFqn.computeIfPresent(fqn, (k, list) -> {
                List<TypeInfo> rest = list.stream().filter(t -> t != displaced).toList();
                return rest.isEmpty() ? null : rest;
            });
            return displaced;
        }
        put(fqn, typeInfo, sourceSetOfCurrentTask);
        return typeInfo;
    }

    private TypeInfo displacedFromSameOrigin(String fqn, TypeInfo typeInfo) {
        List<TypeInfo> displaced = displacedLibraryTypesByFqn.get(fqn);
        if (displaced == null) return null;
        return displaced.stream().map(d -> sameOrigin(d, typeInfo)).filter(Objects::nonNull).findFirst().orElse(null);
    }

    private static TypeInfo sameOrigin(TypeInfo present, TypeInfo typeInfo) {
        if (present == null || isStub(present) || isStub(typeInfo)) return null;
        CompilationUnit a = present.compilationUnit();
        CompilationUnit b = typeInfo.compilationUnit();
        return a.sourceSet().equals(b.sourceSet()) && Objects.equals(a.uri(), b.uri()) ? present : null;
    }

    /**
     * ⛔ <b>A TYPE WITHOUT A SOURCE SET IS A STUB, AND EVERY DECISION BELOW IS ABOUT SOURCE SETS.</b>
     * {@code ClassSymbolScanner} mints one ({@code newCompilationUnitStub}, logged as "Creating stub type
     * for …") when a class file names a type that is not on the class path; GAP #163 fixes null as the
     * representation of "no input set" rather than a sentinel to be compared.
     * <p>
     * This method's own comment said so — <i>"the sourceSet can be null, when the type was not properly
     * loaded"</i> — and the next line called {@code equals} on it. The overwrite branch even logged the
     * state it was about to fail on: {@code Overwriting type unnamed package.XmlAdapter, null -> null}.
     * Because the guard was an {@code assert}, it fired only under {@code -ea}: parsing timefold-solver in a
     * test JVM dropped <b>133 compilation units</b> — none of them the ones naming the missing types — while
     * the same parse from the CLI was clean. See {@code TestStubTypeRegistration}.
     * <p>
     * Two stubs of one name are interchangeable (neither knows anything), a real type supersedes a stub, and
     * a stub never supersedes a real type. None of the three is a "duplicate definition", and none of them
     * belongs in {@link #multiTypeByFqn}, whose {@link #distance} ordering reads {@code sourceSet.name()}.
     */
    private static boolean isStub(TypeInfo typeInfo) {
        return typeInfo.compilationUnit().sourceSet() == null;
    }

    /**
     * A stub a real type has since superseded under its name: nothing resolves to it any more, and it must not be
     * committed or published (TestMissingAnnotationClassFile).
     */
    public synchronized boolean isDisplacedStub(TypeInfo typeInfo) {
        if (!isStub(typeInfo)) return false;
        String fqn = typeInfo.fullyQualifiedName();
        TypeInfo single = singleTypeByFqn.get(fqn);
        return single != null ? single != typeInfo && !isStub(single) : multiTypeByFqn.containsKey(fqn);
    }

    private final Map<SourceSet, Set<SourceSet>> reachableSourceSets = new HashMap<>();

    /**
     * Whether {@code from} depends on {@code to}, directly or not, or is it; or depends on the class directory
     * {@code to}'s sources compile into (see {@link #holdsClassOutputOf}). The transitive closure is computed once
     * per source set.
     */
    public synchronized boolean reaches(SourceSet from, SourceSet to) {
        if (from.equals(to)) return true;
        Set<SourceSet> closure = reachableSourceSets.computeIfAbsent(from, f -> {
            Set<SourceSet> c = new HashSet<>();
            java.util.ArrayDeque<SourceSet> todo = new java.util.ArrayDeque<>(f.dependencies());
            while (!todo.isEmpty()) {
                SourceSet s = todo.poll();
                if (c.add(s)) todo.addAll(s.dependencies());
            }
            return c;
        });
        if (closure.contains(to)) return true;
        if (NO_CLASS_OUTPUT_REACH) return false;
        for (SourceSet d : closure) {
            if (holdsClassOutputOf(d, to)) return true;
        }
        return false;
    }

    /*
     ⛔ A DEPENDENCY ON A SET'S CLASS OUTPUT IS A DEPENDENCY ON THAT SET (CodeLaser/maddi-mod#151). A configuration
     may describe a module's sources and its class directory as two sets: guava's 'guava/9' holds guava/src (its URI
     is target/classes/META-INF/versions/9, the multi-release set), while 'guava/main' is target/classes as an
     external library, and guava-tests and guava-testlib depend on 'guava/main' only. javac compiles them against
     the class files of exactly those sources, so the source types are the ones they see. Without this, every guava
     type was an "unreachable source copy" for the test sets (1607 refusals), their calls bound to a second TypeInfo
     loaded from the class file, and the link computation of six InvokableTest methods crashed on a null primary.
     The dependency must hold the set's class directory itself or a directory containing it; the JDK never counts
     (a 'file:/' URI contains every directory). Gate NOCLASSOUTPUTREACH (environment).
     */
    private static final boolean NO_CLASS_OUTPUT_REACH = System.getenv("NOCLASSOUTPUTREACH") != null;

    static boolean holdsClassOutputOf(SourceSet dependency, SourceSet to) {
        if (dependency.partOfJdk() || to.partOfJdk() || to.externalLibrary()) return false;
        java.net.URI d = dependency.uri();
        java.net.URI t = to.uri();
        if (d == null || t == null || !"file".equals(d.getScheme()) || !"file".equals(t.getScheme())) return false;
        String dp = d.getPath();
        String tp = t.getPath();
        if (dp == null || tp == null || dp.length() <= 1) return false;
        String dir = dp.endsWith("/") ? dp : dp + "/";
        return tp.equals(dp) || (tp.endsWith("/") ? tp : tp + "/").startsWith(dir);
    }

    public synchronized TypeInfo getType(String fullyQualifiedName, SourceSet sourceSetOfCurrentTask) {
        TypeInfo ti = singleTypeByFqn.get(fullyQualifiedName);
        if (ti != null) return ti;
        List<TypeInfo> multi = multiTypeByFqn.get(fullyQualifiedName);
        if (multi == null) return null;
        assert multi.size() >= 2;
        return multi.stream()
                .map(m -> distance(m, sourceSetOfCurrentTask, m.compilationUnit().sourceSet()))
                .sorted()
                .findFirst()
                .map(TypeDistance::typeInfo)
                .orElseThrow();
    }

    /**
     * Every type registered under this name, one per source set, stubs left out: what {@link #getType} chooses
     * from. A library a project carries in two versions has two (CodeLaser/maddi-mod#37); analysis results for it
     * must reach both, since which one a piece of code resolves depends on that code's source set.
     */
    public synchronized List<TypeInfo> allTypes(String fullyQualifiedName) {
        List<TypeInfo> current;
        TypeInfo ti = singleTypeByFqn.get(fullyQualifiedName);
        if (ti != null) current = isStub(ti) ? List.of() : List.of(ti);
        else {
            List<TypeInfo> multi = multiTypeByFqn.get(fullyQualifiedName);
            current = multi == null ? List.of() : multi.stream().filter(m -> !isStub(m)).toList();
        }
        List<TypeInfo> displaced = displacedLibraryTypesByFqn.get(fullyQualifiedName);
        if (displaced == null) return current;
        // a displaced copy whose source set is registered again (the same jar re-read) is that one, not another
        return Stream.concat(current.stream(), displaced.stream()
                .filter(d -> current.stream().noneMatch(c -> sameSourceSet(c, d.compilationUnit().sourceSet()))))
                .toList();
    }

    // a real library type replaced by a real one from another source set: another version of the same library
    private static boolean isDisplacedLibraryCopy(TypeInfo prev, TypeInfo typeInfo) {
        SourceSet prevSet = prev.compilationUnit().sourceSet();
        SourceSet newSet = typeInfo.compilationUnit().sourceSet();
        return prevSet != null && newSet != null && prevSet.externalLibrary() && newSet.externalLibrary()
               && !prevSet.equals(newSet);
    }

    public Collection<TypeInfo> typesLoadedForThisSourceSet() {
        return loadedForThisSourceSet;
    }

    public record TypeDistance(TypeInfo typeInfo, int distance) implements Comparable<TypeDistance> {
        @Override
        public int compareTo(TypeDistance o) {
            int c = Integer.compare(distance, o.distance);
            if (c != 0) return c;
            return typeInfo.compilationUnit().sourceSet().name()
                    .compareTo(o.typeInfo.compilationUnit().sourceSet().name());
        }
    }

    private TypeDistance distance(TypeInfo typeInfo,
                                  SourceSet sourceSetOfCurrentTask,
                                  SourceSet sourceSet) {
        int distance;
        if (sourceSetOfCurrentTask.equals(sourceSet)) {
            distance = -2; // top
        } else if (sourceSet.partOfJdk()) {
            distance = 1000; // bottom
        } else {
            distance = computeDistance(sourceSetOfCurrentTask, sourceSet);
        }
        return new TypeDistance(typeInfo, distance);
    }

    private record SourceSetDistance(SourceSet sourceSet, int distance) {
    }

    private static int computeDistance(SourceSet sourceSetOfCurrentTask, SourceSet target) {
        // Queue holds pairs of [Current SourceSet, Current Distance]
        Queue<SourceSetDistance> queue = new LinkedList<>();
        // Set to track visited nodes and prevent infinite cycles
        Set<SourceSet> visited = new HashSet<>();

        // Initialize the search
        queue.add(new SourceSetDistance(sourceSetOfCurrentTask, 0));
        visited.add(sourceSetOfCurrentTask);

        while (!queue.isEmpty()) {
            SourceSetDistance currentPair = queue.poll();
            SourceSet sourceSet = currentPair.sourceSet;
            int currentDistance = currentPair.distance;
            // Explore all immediate dependencies
            for (SourceSet dependency : sourceSet.dependencies()) {
                if (dependency.equals(target)) {
                    return currentDistance + 1;
                }
                if (visited.add(dependency)) {
                    queue.add(new SourceSetDistance(dependency, currentDistance + 1));
                }
            }
        }
        // Target was never reached
        return Integer.MAX_VALUE;
    }
}
