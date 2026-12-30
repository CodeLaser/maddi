package io.codelaser.maddi.inspection.openjdk;

import java.net.URI;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.BiFunction;
import java.util.function.Predicate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.inspection.api.resource.CompiledTypesManager;
import io.codelaser.maddi.inspection.api.resource.SourceFile;
import io.codelaser.maddi.inspection.resource.InfoByFqn;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

// important: this class should not retain any references to OpenJDK structures
public class CompiledTypesManagerImpl implements CompiledTypesManager {
    private static final Logger LOGGER = LoggerFactory.getLogger(CompiledTypesManagerImpl.class);

    private final SourceSet javaBase;
    // read and written from parallel analyzer worker threads (getOrLoad during PARALLEL analysis):
    // these must be concurrent, and the lazy-load slow path below must additionally serialize access
    // to the (thread-hostile) javac task behind the loader
    private final Map<String, TypeInfo> typesLoaded = new ConcurrentHashMap<>();
    private final Set<String> packageParts = ConcurrentHashMap.newKeySet();
    // the scan's own registry. This class is a second, flatter cache of the same types, so invalidating or rewiring
    // a type has to reach both: leaving the type in InfoByFqn would have the next scan resolve references to the
    // stale object.
    private final InfoByFqn infoByFqn;
    // a javac-FREE callback (so this class retains no OpenJDK references): the driver injects one that loads a
    // single compiled type by FQN from bytecode on demand (JavaInspectorImpl -> ScanCompilationUnits).
    // It takes the REQUESTING source set: a compiled type must be resolved against the class path of the set that
    // asked for it. Passing only the FQN left the driver free to answer from whichever source set it happened to
    // have a javac task for -- in practice the one scanned last -- so in a multi-source-set configuration the
    // answer depended on scan order (see JavaInspectorImpl.unitsForCompiledTypeLoading).
    private BiFunction<String, SourceSet, TypeInfo> lazyLoader;
    private Predicate<TypeInfo> completer;

    // Once the javac AST is dropped (JavaInspectorImpl.invalidateAllSources on a heavy-analysis run, DROP_AST),
    // the lazy loader can no longer serve any compiled type it had not already cached. A getOrLoad miss then
    // means the drop was too aggressive for this analysis. We must NOT silently return null (that corrupts the
    // analysis with missing types); we surface it — log the FQN once (measurement mode), or throw (strict mode).
    // The flag mirrors "no live javac task" and is flipped by JavaInspectorImpl as the task is dropped/re-scanned.
    private volatile boolean lazyLoaderDisabled;
    private volatile boolean strictOnDisabledMiss; // throw instead of log-and-null; a run-level policy, set once
    private final Set<String> distinctMissesAfterDrop = ConcurrentHashMap.newKeySet();
    private final LongAdder totalMissesAfterDrop = new LongAdder();
    private final Set<String> warnedDisambiguations = ConcurrentHashMap.newKeySet();
    private final LongAdder disambiguations = new LongAdder();

    public CompiledTypesManagerImpl(SourceSet javaBase, InfoByFqn infoByFqn) {
        this.javaBase = javaBase;
        this.infoByFqn = infoByFqn;
    }

    /** Completes one given library type, from its own class file; false when it cannot. See {@link #typeWithMembers}. */
    public void setCompleter(Predicate<TypeInfo> completer) {
        this.completer = completer;
    }

    public void setLazyLoader(BiFunction<String, SourceSet, TypeInfo> lazyLoader) {
        this.lazyLoader = lazyLoader;
    }

    /** Flipped by the inspector: {@code true} after the javac AST is dropped, {@code false} once a scan revives it. */
    public void setLazyLoaderDisabled(boolean lazyLoaderDisabled) {
        this.lazyLoaderDisabled = lazyLoaderDisabled;
    }

    /** When the loader is disabled, throw on a miss (fail loud) instead of logging and returning null. */
    public void setStrictOnDisabledMiss(boolean strictOnDisabledMiss) {
        this.strictOnDisabledMiss = strictOnDisabledMiss;
    }

    /** How often {@link #typeIfLoaded} has chosen another source set's copy than the flat registry's, in total. */
    public long disambiguations() {
        return disambiguations.sum();
    }

    /** How many distinct FQNs could not be resolved after the AST was dropped (0 == the drop was safe). */
    public int distinctMissesAfterDrop() {
        return distinctMissesAfterDrop.size();
    }

    /** Total getOrLoad misses (with repeats) after the AST was dropped. */
    public long totalMissesAfterDrop() {
        return totalMissesAfterDrop.sum();
    }

    /** A sample of the FQNs that went unresolved after the drop, for a post-run report. */
    public List<String> sampleMissesAfterDrop(int limit) {
        return distinctMissesAfterDrop.stream().sorted().limit(limit).toList();
    }

    @Override
    public SourceSet javaBase() {
        return javaBase;
    }

    @Override
    public TypeData typeDataOrNull(String fqn, SourceSet sourceSetOfRequest, SourceSet nearestSourceSet, boolean complainSingle) {
        return null;
    }

    @Override
    public void addTypeInfo(SourceFile sourceFile, TypeInfo typeInfo) {
        typesLoaded.put(typeInfo.fullyQualifiedName(), typeInfo);
        packageParts.addAll(Arrays.asList(typeInfo.packageName().split("\\.")));
    }

    /**
     * Forget a changed source primary type and all its subtypes, so the next parse builds them afresh from source
     * ({@code InvalidationState.INVALID}). Both registries are cleared; see the {@code infoByFqn} field.
     */
    @Override
    public void invalidate(TypeInfo typeInfo) {
        invalidateAll(List.of(typeInfo));
    }

    @Override
    public void invalidateAll(Collection<TypeInfo> primaryTypes) {
        if (primaryTypes.isEmpty()) return;
        for (TypeInfo typeInfo : primaryTypes) {
            assert !typeInfo.compilationUnit().externalLibrary() : "Cannot invalidate a library type: " + typeInfo;
            assert typeInfo.isPrimaryType() : "Can only invalidate a primary type: " + typeInfo;
        }
        Set<TypeInfo> set = new HashSet<>(primaryTypes);
        // ask each type what it belongs to, rather than walk down: primaryType() climbs enclosing types AND enclosing
        // methods, so it also claims the anonymous types a compilation unit registers (a.b.C.$0), which
        // recursiveSubTypeStream() does not list. One left behind makes the re-scan throw "Duplicating type".
        // the test, for every type loaded, on several threads
        typesLoaded.entrySet().parallelStream().filter(e -> set.contains(e.getValue().primaryType()))
                .map(Map.Entry::getKey).toList().forEach(typesLoaded::remove);
        infoByFqn.removeTypes(set);
    }

    /**
     * Point both registries at one rewired type: same FQN and source set, new object
     * ({@code InvalidationState.REWIRE}). Registers exactly the type given — the caller feeds it every type the
     * rewire produced ({@code InfoMap.rewiredTypes()}), primary types, subtypes and the anonymous/local/lambda types
     * alike. Walking the type here instead would miss the last group: they are not among its {@code subTypes()}.
     */
    @Override
    public void setRewiredType(TypeInfo typeInfo) {
        setRewiredTypes(List.of(typeInfo));
    }

    @Override
    public void setRewiredTypes(Collection<TypeInfo> typeInfos) {
        typeInfos.forEach(typeInfo -> typesLoaded.put(typeInfo.fullyQualifiedName(), typeInfo));
        infoByFqn.replaceTypes(typeInfos);
    }

    @Override
    public List<TypeInfo> typesLoaded(Boolean compiled) {
        return typesLoaded.values().stream()
                .filter(ti -> compiled == null ||
                              ti.compilationUnit().sourceSet() != null &&
                              ti.compilationUnit().sourceSet().externalLibrary() == compiled)
                .sorted(Comparator.comparing(TypeInfo::fullyQualifiedName))
                .toList();
    }

    /**
     * ⛔ <b>{@code typesLoaded} is keyed by FQN alone, so it cannot answer "which of the two".</b> When one name is
     * held by more than one source set it keeps whichever was registered last — an arbitrary winner, and the same
     * class of scan-order dependence that {@code getOrLoad}'s lazy loader had. {@link InfoByFqn} is the registry
     * that models (FQN, source set) and orders same-named types by distance to the requester, so ask it first and
     * let it disambiguate.
     * <p>
     * Deliberately narrow: {@code infoByFqn} only gets to CHOOSE, never to widen or narrow the answer. It is
     * consulted only when the flat map already has something (so a name unknown here stays unknown), and its
     * answer is ignored when it is a stub — a type with no source set, which {@code InfoByFqn} registers where
     * nothing better stands and which would otherwise displace a real type the flat map holds.
     */
    @Override
    public TypeInfo typeIfLoaded(String fullyQualifiedName, SourceSet sourceSetOfRequest) {
        TypeInfo flat = typesLoaded.get(fullyQualifiedName);
        if (flat == null || sourceSetOfRequest == null) return flat;
        TypeInfo sourceSetAware = infoByFqn.getType(fullyQualifiedName, sourceSetOfRequest);
        if (sourceSetAware == null || sourceSetAware.compilationUnit().sourceSet() == null) return flat;
        if (!flat.equals(sourceSetAware)) {
            // TypeInfo equality is (fqn, source set), so this is exactly the same-name-in-two-source-sets case:
            // the flat map's arbitrary winner was about to be handed to a caller that asked as another set
            // once per (type, asking set, answer, flat winner) for the life of the registry: the same lookup repeats
            // on every reparse, and was 90,000 identical lines a day in the refactor server's log (2026-10-22)
            disambiguations.increment();
            String answer = sourceSetAware.compilationUnit().sourceSet().name();
            String flatName = flat.compilationUnit().sourceSet() == null ? "stub" : flat.compilationUnit().sourceSet().name();
            boolean first = warnedDisambiguations.add(fullyQualifiedName + "\0" + sourceSetOfRequest.name() + "\0"
                                                      + answer + "\0" + flatName);
            if (first || LOGGER.isDebugEnabled()) {
                String msg = "SOURCE-SET DISAMBIGUATION: {} exists in more than one source set; {} asked, answering with"
                             + " {} rather than the flat registry's {}" + (first ? " (logged once; repeats at DEBUG)" : "");
                if (first) LOGGER.warn(msg, fullyQualifiedName, sourceSetOfRequest.name(), answer, flatName);
                else LOGGER.debug(msg, fullyQualifiedName, sourceSetOfRequest.name(), answer, flatName);
            }
        }
        return sourceSetAware;
    }

    // the same narrowness as typeIfLoaded: a name the flat map does not know has no copies
    @Override
    public List<TypeInfo> typesIfLoaded(String fullyQualifiedName) {
        TypeInfo flat = typesLoaded.get(fullyQualifiedName);
        if (flat == null) return List.of();
        List<TypeInfo> all = infoByFqn.allTypes(fullyQualifiedName);
        if (all.isEmpty()) return flat.compilationUnit().sourceSet() == null ? List.of() : List.of(flat);
        return all;
    }

    // registry first, then a lazy load from bytecode (via the injected loader), so a type first requested by
    // another front-end resolves to the same bytecode-authoritative TypeInfo the Java scan would build. The load
    // is the rare tail: single digits over a whole test module in this front end, zero over most of them.
    @Override
    public TypeInfo type(String fullyQualifiedName, SourceSet sourceSetOfRequest) {
        TypeInfo typeInfo = typeIfLoaded(fullyQualifiedName, sourceSetOfRequest);
        if (typeInfo != null) return typeInfo;
        if (lazyLoader != null) {
            // the loader runs on the scan's live JavacTask, and javac is not thread-safe: unsynchronized
            // concurrent loads from PARALLEL analyzer threads corrupted javac's process-wide state, surfacing
            // as the intermittent StarImportScope NPE / CompilationProblems in LATER parses of the same JVM
            synchronized (this) {
                TypeInfo raced = typeIfLoaded(fullyQualifiedName, sourceSetOfRequest);
                if (raced != null) return raced;
                TypeInfo loaded = lazyLoader.apply(fullyQualifiedName, sourceSetOfRequest);
                if (loaded != null) {
                    addTypeInfo(null, loaded); // cache; the loader already registered it in InfoByFqn
                    return loaded;
                }
            }
        }
        // A miss. Normally benign — the type is simply not on the (deliberately partial) classpath, and callers
        // handle null. But once the AST has been dropped the loader is dead, so a miss here means a type the
        // analysis genuinely needed is now unresolvable. Surface it rather than corrupt the analysis silently.
        if (lazyLoaderDisabled) reportMissAfterDrop(fullyQualifiedName);
        return null;
    }

    @Override
    public TypeInfo typeWithMembers(String fullyQualifiedName, SourceSet sourceSetOfRequest) {
        // asked as a library: that library's own copy, not another jar's class of the same name (maddi#246)
        TypeInfo own = copyOfLibrary(fullyQualifiedName, sourceSetOfRequest);
        TypeInfo typeInfo = own != null ? own : type(fullyQualifiedName, sourceSetOfRequest);
        if (typeInfo == null || typeInfo.hasBeenInspected() || lazyLoader == null) return typeInfo;
        // the loader completes a type it finds registered (ScanCompilationUnits.loadCompiledTypeOrNull, LoadMode
        // COMPLETE) and returns the same instance; same monitor as type(), for the same javac thread-hostility
        synchronized (this) {
            if (typeInfo.hasBeenInspected()) return typeInfo;
            if (completer != null && completer.test(typeInfo)) return typeInfo;
            TypeInfo completed = lazyLoader.apply(fullyQualifiedName, sourceSetOfRequest);
            return completed != null ? completed : typeInfo;
        }
    }

    private TypeInfo copyOfLibrary(String fullyQualifiedName, SourceSet library) {
        if (library == null || !library.externalLibrary() || library.partOfJdk()) return null;
        return infoByFqn.allTypes(fullyQualifiedName).stream()
                .filter(t -> library.equals(t.compilationUnit().sourceSet())).findFirst().orElse(null);
    }

    /** @deprecated renamed to {@link #type(String, SourceSet)}; kept so existing callers keep compiling. */
    @Deprecated
    @Override
    public TypeInfo getOrLoad(String fullyQualifiedName, SourceSet sourceSetOfRequest) {
        return type(fullyQualifiedName, sourceSetOfRequest);
    }

    private void reportMissAfterDrop(String fullyQualifiedName) {
        totalMissesAfterDrop.increment();
        boolean firstTime = distinctMissesAfterDrop.add(fullyQualifiedName);
        if (strictOnDisabledMiss) {
            throw new IllegalStateException("getOrLoad miss after the javac AST was dropped: " + fullyQualifiedName
                    + " — the drop was too aggressive for this analysis (pre-load this type, or don't drop the AST)");
        }
        if (firstTime) {
            LOGGER.warn("getOrLoad miss after javac AST drop: {} (returning null; the type is now unresolvable)",
                    fullyQualifiedName);
        }
    }

    @Override
    public void preload(String thePackage) {
        // TODO
    }

    @Override
    public boolean isPackagePart(String string) {
        return packageParts.contains(string);
    }

    // FIXME direct dependencies here!
    @Override
    public List<TypeInfo> primaryTypesInPackageEnsureLoaded(String packageName, SourceSet sourceSetOfRequest) {
        return typesLoaded.values().stream()
                .filter(ti -> ti.isPrimaryType() && ti.packageName().equals(packageName)
                              && sourceSetOfRequest.dependencies().contains(ti.compilationUnit().sourceSet()))
                .toList();
    }

    private final SourceSet ANY = new SourceSetImpl.Builder()
            .setName("any source set will do")
            .setUri(URI.create("file:/"))
            .build();

    @Override
    public boolean packageContainsTypes(String packageName) {
        return !primaryTypesInPackageEnsureLoaded(packageName, ANY).isEmpty();
    }
}
