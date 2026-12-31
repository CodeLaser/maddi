package io.codelaser.maddi.java.openjdk;

import java.io.IOException;
import java.net.URI;
import java.util.*;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import javax.lang.model.element.TypeElement;
import javax.lang.model.util.Elements;
import javax.tools.JavaFileManager;
import javax.tools.JavaFileObject;
import javax.tools.StandardLocation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.LineMap;
import com.sun.source.util.DocTrees;
import com.sun.source.util.JavacTask;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.Trees;
import com.sun.tools.javac.api.BasicJavacTask;
import com.sun.tools.javac.api.JavacTaskImpl;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.code.Types;
import com.sun.tools.javac.tree.JCTree;
import com.sun.tools.javac.util.Names;

import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.element.FingerPrint;
import io.codelaser.maddi.cst.api.element.ModuleInfo;
import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.runtime.Runtime;
import io.codelaser.maddi.graph.util.TimedLogger;
import io.codelaser.maddi.inspection.api.resource.InputConfiguration;
import io.codelaser.maddi.inspection.api.resource.MD5FingerPrint;
import io.codelaser.maddi.inspection.api.resource.ParameterNameIndex;
import io.codelaser.maddi.inspection.resource.InfoByFqn;

public class ScanCompilationUnits {
    private static final Logger LOGGER = LoggerFactory.getLogger(ScanCompilationUnits.class);
    private static final TimedLogger TIMED_LOGGER = new TimedLogger(LOGGER, 1000);

    private final Runtime runtime;
    private final MaddiDiagnosticCollector diagnosticCollector;
    private final JavacTask task;
    private final SourceSet sourceSet;
    private final Trees trees;
    private final SourcePositions sourcePositions;
    private final Types types;
    private final ComputeMethodOverrides computeMethodOverrides;
    private final FlagHelper flagHelper;
    private final ClassSymbolScanner classSymbolScanner;
    private final boolean detailedSources;
    private final ResolveJavaDoc resolveJavaDoc;
    private final List<String> packagesToPreload;
    private final boolean computeFingerPrints;
    private SourceSetInterleave interleave;
    private boolean attributeOwnUnitsOnly;
    private Set<URI> enterOnly = Set.of();

    /**
     * @param typeless the units javac parsed that declare no type (a file of comments only): they produce no type
     *                 and are not a loss (CodeLaser/maddi#133)
     */
    public record Result(List<TypeInfo> primaryTypes, List<ModuleInfo> modules, List<TypeInfo> preloads,
                         List<CompilationUnitFailure> failures, Set<URI> typeless) {
    }

    /**
     * A single compilation unit that could not be scanned. When errors are ignored (accumulate mode), such a unit
     * is dropped and recorded here rather than aborting the whole source set — so a run over a partial classpath
     * reports <em>all</em> problem files and preps over the rest. {@code tolerable} is true when the cause is an
     * {@link UnresolvedSymbolException} (an expected partial-classpath miss → a warning); otherwise it is a genuine
     * failure → an error. The caller surfaces these into the {@code Summary}.
     */
    public record CompilationUnitFailure(URI uri, String detail, boolean tolerable, Throwable cause) {
    }

    public ScanCompilationUnits(Runtime runtime,
                                InputConfiguration inputConfiguration,
                                JavacTask task,
                                SourceSet sourceSet,
                                InfoByFqn infoByFqn,
                                boolean detailedSources,
                                MaddiDiagnosticCollector diagnosticCollector,
                                List<String> packagesToPreload,
                                ParameterNameIndex parameterNameIndex,
                                boolean jdkInternals,
                                boolean computeFingerPrints,
                                boolean syntheticListField) {
        this.runtime = runtime;
        this.diagnosticCollector = diagnosticCollector;
        this.task = task;
        this.sourceSet = sourceSet;
        this.detailedSources = detailedSources;
        this.packagesToPreload = packagesToPreload;
        this.computeFingerPrints = computeFingerPrints;

        trees = Trees.instance(task);
        sourcePositions = trees.getSourcePositions();
        types = Types.instance(((BasicJavacTask) task).getContext());
        assert nameTableIsNotShared(task) : "-XDuseUnsharedTable=true passed but NOT honored: javac is using "
                + "the process-wide SharedNameTable freelist (the 'tree.starImportScope is null' family)";
        Elements elements = task.getElements();
        computeMethodOverrides = new ComputeMethodOverrides(types, elements);
        flagHelper = new FlagHelper(runtime);
        classSymbolScanner = new ClassSymbolScanner(runtime, inputConfiguration, infoByFqn, sourceSet,
                flagHelper, types, elements, diagnosticCollector, parameterNameIndex, jdkInternals, syntheticListField);
        resolveJavaDoc = new ResolveJavaDoc(runtime, classSymbolScanner::getTypeForJavaDoc);
    }

    /** The shared-JDK loader for platform types; see {@code ClassSymbolScanner#setSharedJdkLoader}. */
    public void setSharedJdkLoader(Function<String, TypeInfo> sharedJdkLoader) {
        classSymbolScanner.setSharedJdkLoader(sharedJdkLoader);
    }

    /** A second front end sharing this source set; see {@link SourceSetInterleave}. Before {@link #scan}. */
    public void setInterleave(SourceSetInterleave interleave) {
        this.interleave = interleave;
    }

    /**
     * Attribute only the classes of the units handed to this task, not the ones javac reads from the source path on
     * demand. Before {@link #scan}.
     * <p>
     * A partial re-scan (the inspector's per-type re-parse) hands javac the changed files of a source set and puts
     * the set's source roots on the source path, so that javac parses and enters the unchanged ones when a changed
     * one refers to them. {@code JavacTask.analyze()} attributes everything in javac's to-do list, and that list
     * holds the classes entered from the source path as well: the unchanged files would be attributed again on
     * every edit, for nothing, since no CST is built from them. {@code -implicit:none} does not help here: javac
     * honours it in {@code JavaCompiler.compile}, not in {@code JavacTaskImpl.analyze}. Attributing the task's own
     * top-level classes, by name, does; javac's filter matches each to-do entry by its outermost class, so nested
     * and local classes come along.
     *
     * @param enterOnly units handed to the task that are to be treated as if they came from the source path: javac
     *                  would not find their types there, because the file has another name
     */
    public void setAttributeOwnUnitsOnly(boolean attributeOwnUnitsOnly, Set<URI> enterOnly) {
        this.attributeOwnUnitsOnly = attributeOwnUnitsOnly;
        this.enterOnly = Set.copyOf(enterOnly);
    }

    /**
     * This set's Java source types by fully qualified name, registered on first request: see
     * {@link SourceSetInterleave#beforeAttribution}. A nested type is found under its primary type, which is
     * declared whole.
     */
    private final class SourceTypes {
        private final Map<String, ScanCompilationUnit> scannerByPrimaryType = new HashMap<>();
        private final Map<String, JCTree.JCClassDecl> declarationByPrimaryType = new HashMap<>();

        SourceTypes(List<ScanCompilationUnit> scanners) {
            for (ScanCompilationUnit scanner : scanners) {
                String packageName = scanner.currentCompilationUnit().packageName();
                scanner.topLevelDeclarations().forEach((simpleName, declaration) -> {
                    String fqn = packageName == null || packageName.isEmpty() ? simpleName
                            : packageName + "." + simpleName;
                    scannerByPrimaryType.put(fqn, scanner);
                    declarationByPrimaryType.put(fqn, declaration);
                });
            }
        }

        TypeInfo declare(String fullyQualifiedName) {
            String primary = fullyQualifiedName;
            while (!scannerByPrimaryType.containsKey(primary)) {
                int dot = primary.lastIndexOf('.');
                if (dot < 0) return null;
                primary = primary.substring(0, dot);
            }
            TypeInfo primaryType = classSymbolScanner.getType(primary);
            if (primaryType == null || primaryType.compilationUnit() != scannerByPrimaryType.get(primary)
                    .currentCompilationUnit()) {
                primaryType = scannerByPrimaryType.get(primary).declareFromTree(declarationByPrimaryType.get(primary), null);
            }
            TypeInfo typeInfo = primaryType;
            for (String simpleName : fullyQualifiedName.substring(primary.length()).split("\\.")) {
                if (simpleName.isEmpty()) continue;
                typeInfo = typeInfo.findSubType(simpleName, false);
                if (typeInfo == null) return null;
            }
            return typeInfo;
        }
    }

    // -XDuseUnsharedTable=true must be HONORED, not merely passed (task #40 lead): with the shared table,
    // name bytes come from a process-wide freelist and repeated parsing intermittently corrupts. Assert-only
    // diagnostic; tolerant of future javac internals changes.
    private static boolean nameTableIsNotShared(JavacTask task) {
        try {
            Names names =
                    Names.instance(((BasicJavacTask) task).getContext());
            return !"SharedNameTable".equals(names.table.getClass().getSimpleName());
        } catch (RuntimeException e) {
            return true;
        }
    }

    /**
     * Materialise the shared {@code java.*} model and nothing else: the preloads {@link #scan} performs on its
     * first pass, without a compilation unit.
     * <p>
     * ⛔ <b>{@code scan()} CANNOT DO THIS ON A SOURCE-FREE TASK</b> — {@code task.parse()} answers
     * {@code IllegalStateException: error: no source files}. The preload itself needs only the javac Context
     * (its {@code Elements} and file manager), which is exactly what the compiled-type loader task already uses
     * without ever parsing. Being able to run it standalone is what lets the caller give this one task the
     * running JDK while every source set keeps its own {@code --release}: see
     * {@code JavaInspectorImpl#preloadPass} for why the shared model must be the superset.
     * <p>
     * ⚠ The empty {@code topLevelClassSymbolsOfSources} is published FIRST, and deliberately — empty is not
     * null. {@code ClassSymbolScanner.isSourceSymbol} reads that map, and a null one answers "not a source
     * symbol" for every question asked during the preload, which is the defect
     * {@code TestPreloadBeforeSourceSymbols} covers. There are no sources here, so the honest map is empty.
     */
    public List<TypeInfo> preloadOnly() throws IOException {
        classSymbolScanner.setTopLevelClassSymbolsOfSources(new IdentityHashMap<>());
        List<TypeInfo> preloads = new LinkedList<>(indexJavaLangForJavaDocParsing());
        for (String modulePackage : packagesToPreload) {
            int sep = modulePackage.indexOf("::");
            if (sep < 0) {
                preloads.addAll(preloadClassPath(modulePackage));
            } else {
                preloads.addAll(preloadJdk(modulePackage.substring(0, sep), modulePackage.substring(sep + 2)));
            }
        }
        // ⛔ AND WHAT THE PRELOAD ONLY TOUCHED. Loading a preloaded type's members registers the types its signatures
        // name, lazily (java.util's members name java.security.PrivilegedAction). Clearing the accounting below
        // dropped them: no scan reports them as loaded, so nothing ever committed them, and a later source set that
        // reached them first got a type without members (maddi#119; isFunctionalInterface() false on a lambda's
        // own target). The caller commits what it gets here on this task, as a scan's caller commits what it loaded.
        for (TypeInfo touched : classSymbolScanner.typesLoaded()) {
            if (!touched.hasBeenInspected()) preloads.add(touched);
        }
        classSymbolScanner.startOfNewSourceSet();
        return preloads;
    }

    /*
     An exception out of analyze() can hide the error that caused it. "tree.starImportScope is null" is one: a package
     that cannot be listed (an IOException while javac reads a class path directory or archive) is reported as
     "cannot access a.b", javac carries on, and a later step trips over the compilation unit that was left half
     entered. The diagnostics loop below is never reached then, so the error javac did report is added here.
     */
    private RuntimeException withErrorsJavacReported(RuntimeException re) {
        List<String> errors = diagnosticCollector.diagnostics().stream()
                .filter(md -> md.diagnosticKind() == MaddiDiagnosticCollector.DiagnosticKind.ERROR)
                .map(md -> md.path() + ":" + md.line() + ":" + md.col() + ": " + md.msg().lines().map(String::strip)
                        .filter(l -> !l.isEmpty()).collect(Collectors.joining("; ")))
                .toList();
        if (errors.isEmpty()) return re;
        return new IllegalStateException("javac failed on source set " + sourceSet.name()
                                         + " after reporting " + String.join(" | ", errors), re);
    }

    public Result scan() throws IOException {
        Iterable<? extends CompilationUnitTree> units = StreamSupport.stream(task.parse().spliterator(), false)
                .filter(unit -> !enterOnly.contains(unit.getSourceFile().toUri())).toList();
        // before anything is attributed or loaded: which files are THIS task's, as opposed to those javac will parse
        // on demand from the source path under a package restriction (ClassSymbolScanner.isSourceSymbol)
        classSymbolScanner.setCompilationUnitUris(StreamSupport.stream(units.spliterator(), false)
                .map(unit -> unit.getSourceFile().toUri()).collect(Collectors.toUnmodifiableSet()));
        // compilation units dropped by fault isolation (accumulate mode), and their recorded failures
        List<CompilationUnitFailure> failures = new ArrayList<>();
        // filled after analyze(), the first moment a symbol exists; one instance, because a scanner built before
        // attribution (below) holds it
        IdentityHashMap<Symbol.ClassSymbol, Boolean> topLevelClassSymbols = new IdentityHashMap<>();
        BuiltUnits built = null;
        if (interleave != null) {
            // ⛔ BEFORE ATTRIBUTION, AND ONLY WITH A SECOND FRONT END. See SourceSetInterleave: it declares its types
            // against this set's Java types, and writes the stubs analyze() is about to read. Building a compilation
            // unit reads the trees and nothing javac attributes. (A pre-scan failure is told apart from a grammar
            // gap by the errors javac has reported, which before attribution are the syntax errors.)
            built = buildCompilationUnits(units, preScan(units, failures), topLevelClassSymbols, failures);
            interleave.beforeAttribution(sourceSet, new SourceTypes(built.scanners())::declare);
        }
        try {
            if (attributeOwnUnitsOnly) {
                // see setAttributeOwnUnitsOnly; enter() returns what the task's own units declare
                List<javax.lang.model.element.Element> own = new ArrayList<>();
                for (javax.lang.model.element.Element element : ((JavacTaskImpl) task).enter()) {
                    if (element instanceof Symbol.ClassSymbol cs
                        && (cs.sourcefile == null || !enterOnly.contains(cs.sourcefile.toUri()))) own.add(element);
                }
                ((JavacTaskImpl) task).analyze(own);
            } else {
                task.analyze();
            }
        } catch (RuntimeException re) {
            throw withErrorsJavacReported(re);
        }

        // path:line:col first, as javac prints it, so that a console links it; javac's message on one line
        boolean halt = diagnosticCollector.isHalt();
        for (MaddiDiagnosticCollector.MaddiDiagnostic md : diagnosticCollector.diagnostics()) {
            if (md.diagnosticKind() == MaddiDiagnosticCollector.DiagnosticKind.ERROR) {
                LOGGER.info("{}:{}:{}: javac error, {}: {}", md.path(), md.line(), md.col(),
                        halt ? "stopping" : "carrying on over what javac made of the file",
                        md.msg().lines().map(String::strip).filter(l -> !l.isEmpty())
                                .collect(Collectors.joining("; ")));
            }
        }
        if (halt) {
            throw new CompilationProblems(diagnosticCollector.diagnostics().stream()
                    .filter(md -> md.diagnosticKind() == MaddiDiagnosticCollector.DiagnosticKind.ERROR)
                    .toList());
        }

        List<TypeInfo> primaryTypes = new ArrayList<>();
        List<ModuleInfo> modules = new ArrayList<>();

        // ⛔ BEFORE ANY TYPE IS LOADED, INCLUDING THE PRELOAD. This map is the scanner's only way to tell a
        // symbol javac entered FROM THIS TASK'S SOURCES from one it read out of a class file, and
        // ClassSymbolScanner.isSourceSymbol reads it. It used to be published AFTER the preload below, where it
        // was still null -- and a null map answered "not a source symbol" for every question asked during the
        // preload.
        // ⚠ Measured: a preloaded class-path type annotated with an annotation this very source set declares
        // (io.codelaser.jfocus.transform.support carrying maddi's own @Fluent/@NotModified) resolves that
        // annotation to its SOURCE symbol, the guard read null, and the scanner built the source type's
        // hierarchy -- which ScanCompilationUnit.visitClass then adopts and builds a second time, so commit()
        // died on "Extending multiple identical interfaces". Five of maddi-annotation's twenty-seven types, in
        // the FIRST source set of the whole-CodeLaser-tree parse, because the preload runs only there.
        // See TestPreloadBeforeSourceSymbols.
        IdentityHashMap<Symbol.ClassSymbol, Boolean> symbols = StreamSupport.stream(units.spliterator(), false)
                .flatMap(unit -> unit.getTypeDecls().stream()
                        .filter(td -> td instanceof JCTree.JCClassDecl)
                        .map(td -> ((JCTree.JCClassDecl) td).sym))
                .collect(Collectors.toMap(cs -> cs, _ -> true, (_, _) -> {
                            throw new RuntimeException();
                        },
                        IdentityHashMap::new));
        topLevelClassSymbols.putAll(symbols);
        classSymbolScanner.setTopLevelClassSymbolsOfSources(topLevelClassSymbols);
        // only a task with errors has unresolved names
        classSymbolScanner.setSymbolsOfUnresolvedImports(diagnosticCollector.diagnostics().isEmpty() ? Map.of()
                : UnresolvedImports.symbolsOfUses(units));
        // ⚠ An instrument reads this line: corpus/scripts/catalogue.py (`baseline`, its _COLLECTED regex) counts
        // primary types per source set from it. 1a0c08017 dropped it, and every baseline check then saw 0 source
        // sets and failed. THIS set's symbols, not the accumulated map.
        if (detailedSources) {
            // stays INFO: corpus/scripts/catalogue.py (measure_parse) reads each source set's primary-type count from it
            LOGGER.info("Collected {} class symbols for source set {}", symbols.size(), sourceSet.name());
        }

        // only index in the first pass; in the second pass, all predefined objects will be present
        List<TypeInfo> preloads;
        if (!runtime.objectTypeInfo().hasBeenInspected()) {
            preloads = new LinkedList<>(indexJavaLangForJavaDocParsing());
            for (String modulePackage : packagesToPreload) {
                int sep = modulePackage.indexOf("::");
                if (sep < 0) {
                    preloads.addAll(preloadClassPath(modulePackage));
                } else {
                    String module = modulePackage.substring(0, sep);
                    String packageName = modulePackage.substring(sep + 2);
                    preloads.addAll(preloadJdk(module, packageName));
                }
            }
            // ⛔ AND WHAT THE PRELOAD ONLY TOUCHED, as in preloadOnly (maddi#119), which this path lacked: loading
            // java.lang's interfaces registers java.util.function.Supplier (and more) lazily, the clear below dropped
            // it from the accounting, and nothing committed it. A lambda typed Supplier then had a target without
            // singleAbstractMethod() (CodeLaser/maddi#193). The caller commits the preloads as it commits a scan's.
            for (TypeInfo touched : classSymbolScanner.typesLoaded()) {
                if (!touched.hasBeenInspected() && !preloads.contains(touched)) preloads.add(touched);
            }
        } else {
            preloads = List.of();
        }
        // AFTER the preload, which is where this clear has always been: see
        // ClassSymbolScanner#startOfNewSourceSet for what moving it ahead of the preload changes.
        classSymbolScanner.startOfNewSourceSet();

        if (built == null) {
            built = buildCompilationUnits(units, preScan(units, failures), topLevelClassSymbols, failures);
        }
        List<ScanCompilationUnit> scanners = built.scanners();
        List<CompilationUnitTree> unitList = built.units();

        // Phase 2: scan the bodies. Serial -- it touches shared javac state (symbol resolution, trees).
        int done = 0;
        for (int i = 0; i < scanners.size(); i++) {
            ScanCompilationUnit scu = scanners.get(i);
            try {
                scu.scanBodies(unitList.get(i));
                primaryTypes.addAll(scu.types());
                modules.addAll(scu.modules());
            } catch (RuntimeException | AssertionError | StackOverflowError e) {
                // fail-fast: preserve the historical abort. accumulate: drop this unit's (partial) types and keep
                // going, so the run reports every problem file instead of dying on the first.
                if (!diagnosticCollector.ignoreErrors()) {
                    LOGGER.error("Caught exception in source set {}", sourceSet.name());
                    throw e;
                }
                recordFailure(failures, unitList.get(i), e);
            }
            TIMED_LOGGER.debug("Done {}", ++done);
        }
        LOGGER.debug("Start scanning javaDocs, committing {} primary types", primaryTypes.size());

        Iterator<TypeInfo> ptIt = primaryTypes.iterator();
        while (ptIt.hasNext()) {
            TypeInfo primaryType = ptIt.next();
            if (!primaryType.hasBeenInspected()) {
                try {
                    scanJavaDocsAndCommit(primaryType);
                } catch (RuntimeException | AssertionError | StackOverflowError e) {
                    // a type we could not commit (e.g. a malformed supertype set after dropped units). fail-fast:
                    // rethrow; accumulate: drop the type and keep going, so it is not returned to the analysis.
                    if (!diagnosticCollector.ignoreErrors()) throw e;
                    URI uri;
                    try {
                        uri = primaryType.compilationUnit().uri();
                    } catch (RuntimeException ignore) {
                        uri = null;
                    }
                    addFailure(failures, uri, e);
                    ptIt.remove();
                }
            }
        }
        // fields of anonymous/local types are not in the subtype tree the loop above walks; commit the leftovers
        for (ScanCompilationUnit scu : scanners) {
            scu.commitDeferredFields();
        }
        Set<URI> typeless = StreamSupport.stream(units.spliterator(), false)
                .filter(unit -> unit.getModule() == null && unit.getTypeDecls().stream()
                        .noneMatch(td -> td instanceof JCTree.JCClassDecl))
                .map(unit -> unit.getSourceFile().toUri())
                .collect(Collectors.toUnmodifiableSet());
        return new Result(List.copyOf(primaryTypes), List.copyOf(modules), List.copyOf(preloads),
                List.copyOf(failures), typeless);
    }

    /**
     * Run javac's code-generation phase, writing this source set's class files to the task's
     * {@code StandardLocation.CLASS_OUTPUT} — the directory the caller set up when it created the task (see
     * {@code JavaInspector.setGeneratedClassesDirectory}). Returns how many class files were written.
     * <p>
     * <b>Call this last</b>, after {@link #scan()} and after everything else that reads javac state for this source
     * set (in particular {@code ClassSymbolScanner.commitType}). Generation desugars the trees the scanner reads, so
     * running it earlier would pull them out from under the scan. Afterwards the task is only used to load
     * <em>compiled</em> types by name ({@link #loadCompiledTypeOrNull}), which reads class files and no trees, so
     * the retained task stays usable.
     * <p>
     * Best-effort by design: this is an opt-in convenience on top of a parse that has already succeeded, so a
     * failure here must not sink the source set. javac aborts generation with {@code Abort}, an {@link Error}, when
     * it cannot lower a tree it nonetheless analysed; that (and anything else short of running out of memory) is
     * logged and reported as zero class files, which the caller reads as "fall back to the build's output".
     */
    public int generateClassFiles() {
        int count = 0;
        try {
            for (JavaFileObject ignored : task.generate()) ++count;
            LOGGER.debug("Generated {} class file(s) for source set {}", count, sourceSet.name());
        } catch (IOException | RuntimeException | Error e) {
            if (e instanceof OutOfMemoryError oom) throw oom;
            LOGGER.warn("Could not generate class files for source set {}: {}", sourceSet.name(), e.toString());
        }
        return count;
    }

    /**
     * The MD5 of a unit's source text, so that a later run can tell whether the file changed (see
     * {@code JavaInspector.reloadSources}). Computed over exactly what javac read, which is what the in-house
     * inspector fingerprints too, so the two agree on a given file.
     * <p>
     * Called from the serial phase-1 loop only: javac's file manager is not thread-safe.
     * {@link MD5FingerPrint#NO_FINGERPRINT} when the content cannot be read — reloadSources then treats the file as
     * changed, which is the safe direction (re-parse rather than silently keep a stale type).
     */
    private FingerPrint fingerPrintOf(CompilationUnitTree unit) {
        try {
            CharSequence content = unit.getSourceFile().getCharContent(false);
            return content == null ? MD5FingerPrint.NO_FINGERPRINT : MD5FingerPrint.compute(content.toString());
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Cannot compute fingerprint of {}: {}", unit.getSourceFile().toUri(), e.toString());
            return MD5FingerPrint.NO_FINGERPRINT;
        }
    }

    /** The units Phase 1 built a compilation unit for, and their scanners; a unit it dropped is in neither. */
    private record BuiltUnits(List<ScanCompilationUnit> scanners, List<CompilationUnitTree> units) {
    }

    private Map<CompilationUnitTree, SourceCodeScan.Result> preScan(Iterable<? extends CompilationUnitTree> units,
                                                                  List<CompilationUnitFailure> failures)
            throws IOException {
        // Task 1 (detailed sources only): compute each unit's congocc scan result. It is javac-free, hence safe to
        // run in parallel; we barrier on all results before touching javac again. Source content is extracted on
        // THIS (main) thread first -- javac's file manager is not thread-safe.
        Map<CompilationUnitTree, SourceCodeScan.Result> scanResults = new IdentityHashMap<>();
        if (detailedSources) {
            LOGGER.debug("Pre-scanning compilation units of source set {}", sourceSet.name());
            Map<CompilationUnitTree, CharSequence> contentByUnit = new IdentityHashMap<>();
            for (CompilationUnitTree unit : units) {
                contentByUnit.put(unit, unit.getSourceFile().getCharContent(false));
            }
            int nThreads = java.lang.Runtime.getRuntime().availableProcessors();
            try (ExecutorService task1Executor = Executors.newFixedThreadPool(nThreads)) {
                Map<CompilationUnitTree, Future<SourceCodeScan.Result>> futures = new IdentityHashMap<>();
                for (CompilationUnitTree unit : units) {
                    boolean isModule = unit.getModule() != null;
                    CharSequence content = contentByUnit.get(unit);
                    futures.put(unit, task1Executor.submit(() -> new SourceCodeScan(runtime).go(content, isModule)));
                }
                futures.forEach((failedUnit, value) -> {
                    try {
                        scanResults.put(failedUnit, value.get());
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException(ie);
                    } catch (ExecutionException ee) {
                        Throwable cause = ee.getCause() == null ? ee : ee.getCause();
                        // the congocc pre-scan failed for this unit (e.g. a grammar gap on a construct javac
                        // accepts, such as 'super(new X(){...})'). It is auxiliary -- it only supplies source
                        // positions for detailed sources. fail-fast: rethrow. accumulate: keep the unit with no
                        // scan result (all scanResult reads are null-guarded, so detailed sources simply degrade
                        // for this one file) rather than dropping a file javac parsed successfully.
                        if (!diagnosticCollector.ignoreErrors()) {
                            throw cause instanceof RuntimeException re ? re : new RuntimeException(cause);
                        }
                        URI failedUri = failedUnit.getSourceFile() == null ? null : failedUnit.getSourceFile().toUri();
                        // The pre-scan fails both on constructs javac accepts but congocc's grammar chokes on (a
                        // grammar gap -- keep the unit, detailed sources degrade) AND on genuinely unparseable source.
                        // Tell them apart by javac: if javac ALSO reported a syntax error for this file, the source is
                        // really broken -- record it so the run exits non-zero (TestErrorReporting); otherwise it is a
                        // grammar gap on valid code -- keep the unit with no scan result
                        // (TestDetailedSourcePreScanFailureDegrades).
                        if (javacReportedSyntaxErrorFor(failedUri)) {
                            recordFailure(failures, failedUnit, cause);
                        } else {
                            LOGGER.warn("Detailed-source pre-scan failed for {}; continuing without detailed sources: {}",
                                    failedUri == null ? "?" : failedUri, cause.toString());
                        }
                    }
                });
            }
        }
        return scanResults;
    }

    private BuiltUnits buildCompilationUnits(Iterable<? extends CompilationUnitTree> units,
                                             Map<CompilationUnitTree, SourceCodeScan.Result> scanResults,
                                             IdentityHashMap<Symbol.ClassSymbol, Boolean> topLevelClassSymbols,
                                             List<CompilationUnitFailure> failures) {
        // Phase 1: build every unit's CompilationUnit and register it with the class-symbol scanner, BEFORE any
        // body is scanned. This is the fix for the intermittent null-source CompilationUnit: a cross-file reference
        // (e.g. a.A naming b.B before b.B's own source is scanned) now lazily loads b.B onto its real source CU,
        // instead of the class-symbol scanner minting a source-less twin that the later source scan would reuse.
        List<ScanCompilationUnit> scanners = new ArrayList<>();
        List<CompilationUnitTree> unitList = new ArrayList<>();
        for (CompilationUnitTree unit : units) {
            try {
                ScanCompilationUnit scu = createScanner(unit, scanResults.get(unit), topLevelClassSymbols);
                scu.buildCompilationUnit(unit);
                classSymbolScanner.registerSourceCompilationUnit(scu.currentCompilationUnit());
                scanners.add(scu);
                unitList.add(unit);
            } catch (RuntimeException | AssertionError | StackOverflowError e) {
                // fail-fast: preserve the historical abort. accumulate: drop this unit and keep going, so one
                // unresolved reference (partial classpath) no longer kills the whole source set.
                if (!diagnosticCollector.ignoreErrors()) {
                    LOGGER.error("Caught exception (compilation-unit build) in source set {}", sourceSet.name());
                    throw e;
                }
                recordFailure(failures, unit, e);
            }
        }
        return new BuiltUnits(scanners, unitList);
    }

    /** True when javac itself could not parse this file: the source is genuinely broken, not merely beyond congocc's
     * grammar. Its other errors say nothing about that: on a partial class path, every import that is not there is one. */
    private boolean javacReportedSyntaxErrorFor(URI uri) {
        if (uri == null) return false;
        return diagnosticCollector.diagnostics().stream()
                .anyMatch(d -> d.syntaxError()
                               && d.path() != null && d.path().equals(uri.getPath()));
    }

    /** At most three of javac's errors for {@code uri}, as "line L: message"; null when it reported none. */
    private String javacErrorsFor(URI uri) {
        if (uri == null) return null;
        List<String> errors = diagnosticCollector.diagnostics().stream()
                .filter(d -> d.diagnosticKind() == MaddiDiagnosticCollector.DiagnosticKind.ERROR
                             && d.path() != null && d.path().equals(uri.getPath()))
                .map(d -> "line " + d.line() + ": " + d.msg())
                .toList();
        if (errors.isEmpty()) return null;
        String shown = String.join(" | ", errors.subList(0, Math.min(3, errors.size())));
        return errors.size() > 3 ? shown + " | (" + (errors.size() - 3) + " more)" : shown;
    }

    /** Record a dropped compilation unit; an {@link UnresolvedSymbolException} cause is tolerable (→ warning). */
    private void recordFailure(List<CompilationUnitFailure> failures, CompilationUnitTree unit, Throwable e) {
        addFailure(failures, unit.getSourceFile() == null ? null : unit.getSourceFile().toUri(), e);
    }

    private void addFailure(List<CompilationUnitFailure> failures, URI uri, Throwable e) {
        boolean tolerable = UnresolvedSymbolException.isTolerable(e);
        String exceptionDetail = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
        // For a non-tolerable failure, javac's own errors for the unit come first: the scanner's exception is often
        // only their symptom. A name clash in a hints shadow (two overloads with the same erasure) leaves javac's
        // second method unentered, and the scanner then reports "Cannot find element 'T' on stack" for its type
        // parameter -- a message that sends the reader to the scanner rather than to the source line javac already
        // named. A tolerable failure is a partial-classpath miss: javac's errors are the expected unresolved
        // symbols, and its message stays the scanner's (TestLambdaWithoutTargetType).
        String javacErrors = tolerable ? null : javacErrorsFor(uri);
        String detail = javacErrors == null ? exceptionDetail
                : "javac reported " + javacErrors + "; then " + exceptionDetail;
        LOGGER.warn("Dropping compilation unit {} ({}): {}", uri, tolerable ? "unresolved symbol" : "error", detail);
        // ⛔ THE STACK OF A NON-TOLERABLE FAILURE IS THE ONE THING THE CALLER CANNOT REACH. It is captured into
        // CompilationUnitFailure and carried all the way into Summary.ParseException#cause, and no logger ever
        // prints it: `detail` degrades to the exception's CLASS NAME when getMessage() is null, so a whole class
        // of failures surfaces as the bare word "UnsupportedOperationException" with no location inside the unit.
        // A non-tolerable failure aborts the entire parse (SummaryImpl refuses to produce a ParseResult when any
        // parse EXCEPTION exists, however many units succeeded), so this is not a debug convenience — it is the
        // only evidence of why a 209-source-set project produced nothing. Measured on trino: six units in
        // plugin/trino-hive's parquet code, cause unobtainable without this line.
        // Tolerable failures stay terse on purpose: they are expected on a partial classpath and are already
        // reported as warnings; a stack each would bury the errors that actually stop the run.
        // See SummaryImpl#refusalMessage: "A REFUSAL THAT DOES NOT NAME ITS CAUSE SENDS THE READER TO THE WRONG
        // PLACE" — same lesson, one layer deeper.
        if (!tolerable) {
            LOGGER.error("Cause of the non-tolerable failure in {}", uri, e);
        } else {
            // the stack of a TOLERABLE drop, at DEBUG: it is reported to the caller as a one-line message, and
            // finding the site it came from otherwise costs a patched build and a re-run (three NPEs on the
            // timefold corpus cost exactly that, and javac's fast-throw had stripped the stack of one of them by
            // the time it was logged). DEBUG, and only on this branch, keeps the terseness the comment above asks
            // for: at default levels nothing is buried, and a non-tolerable drop still logs its stack exactly once.
            LOGGER.debug("Stack of the dropped compilation unit {}", uri, e);
        }
        failures.add(new CompilationUnitFailure(uri, detail, tolerable, e));
    }

    // create the scanner for one unit (builder + construction). The constructor registers it as the current source
    // provider; it does not scan anything itself -- callers drive registerPrimaries() then scanBodies().
    private ScanCompilationUnit createScanner(CompilationUnitTree unit,
                                              SourceCodeScan.Result scanResult,
                                              IdentityHashMap<Symbol.ClassSymbol, Boolean> topLevelClassSymbols) {
        boolean isModule = unit.getModule() != null;
        String packageName;
        if (isModule) {
            packageName = unit.getModule().getName().toString();
        } else if (unit.getPackage() != null) {
            packageName = unit.getPackageName().toString();
        } else {
            packageName = "";
        }
        CompilationUnit.Builder compilationUnitBuilder = runtime.newCompilationUnitBuilder()
                .setPackageName(packageName)
                .setURI(unit.getSourceFile().toUri())
                .setSourceSet(sourceSet);
        if (computeFingerPrints) {
            compilationUnitBuilder.setFingerPrint(fingerPrintOf(unit));
        }

        LineMap lineMap = unit.getLineMap();
        DocTrees docTrees = DocTrees.instance(task);
        return new ScanCompilationUnit(runtime, classSymbolScanner,
                compilationUnitBuilder, unit, trees, sourcePositions, lineMap, task.getElements(), types,
                docTrees, scanResult, computeMethodOverrides, flagHelper, classSymbolScanner,
                topLevelClassSymbols);
    }

    private void scanJavaDocsAndCommit(TypeInfo typeInfo) {
        for (TypeInfo sub : typeInfo.subTypes()) {
            scanJavaDocsAndCommit(sub);
        }
        if (typeInfo.javaDoc() != null) {
            typeInfo.builder().setJavaDoc(resolveJavaDoc.resolve(typeInfo, null, typeInfo.javaDoc()));
        }
        typeInfo.builder().commit();
        for (MethodInfo methodInfo : typeInfo.constructorsAndMethods()) {
            if (methodInfo.javaDoc() != null) {
                methodInfo.builder().setJavaDoc(resolveJavaDoc.resolve(typeInfo, methodInfo, methodInfo.javaDoc()));
            }
            if (!methodInfo.hasBeenInspected()) {
                methodInfo.builder().commit();
            } // possible: sythetics
        }
        for (FieldInfo fieldInfo : typeInfo.fields()) {
            if (!fieldInfo.hasBeenInspected()) {
                if (fieldInfo.javaDoc() != null) {
                    fieldInfo.builder().setJavaDoc(resolveJavaDoc.resolve(typeInfo, null, fieldInfo.javaDoc()));
                }
                if (fieldInfo.initializer() == null) {
                    fieldInfo.builder().setInitializer(runtime.newEmptyExpression());
                }
                assert fieldInfo.access() != null : "Null access for " + fieldInfo;
                fieldInfo.builder().commit();
            }
        }
        resolveJavaDocOfAnonymousTypes(typeInfo);
    }

    /**
     * An ANONYMOUS class is not among {@code subTypes()} — it lives in an expression, in a field initialiser or a
     * method body — so the recursion above never reaches it and the Javadoc on its members stays UNRESOLVED: no
     * {@code resolvedReference()}, and no detailed sources on the tag. Both are what a consumer needs to act on a
     * link, so every such Javadoc was invisible to everything downstream.
     * <p>
     * Found by a refactoring that repackages types: Elasticsearch's {@code Store.OnClose.EMPTY} is
     * {@code new OnClose() { … }} in a field initialiser, and its {@code accept()} documents
     * {@code {@link org.elasticsearch.env.ShardLock}} by fully qualified name. When ShardLock moved, the link was
     * left naming a package that no longer holds it — a doclint error, and the last one of a 541-type move.
     * <p>
     * Deliberately best-effort: an anonymous type's members may already be committed (they are built while the
     * enclosing body is parsed, not here), and a builder that refuses a late {@code setJavaDoc} must not bring the
     * whole scan down over documentation. The unresolved Javadoc that results is exactly what we had before.
     */
    private void resolveJavaDocOfAnonymousTypes(TypeInfo typeInfo) {
        List<TypeInfo> anonymous = new ArrayList<>();
        Predicate<Element> collect = element -> {
            if (element instanceof ConstructorCall cc && cc.anonymousClass() != null) {
                anonymous.add(cc.anonymousClass());
            }
            return true;
        };
        for (FieldInfo fieldInfo : typeInfo.fields()) {
            if (fieldInfo.initializer() != null && !fieldInfo.initializer().isEmpty()) {
                fieldInfo.initializer().visit(collect);
            }
        }
        for (MethodInfo methodInfo : typeInfo.constructorsAndMethods()) {
            if (methodInfo.methodBody() != null) methodInfo.methodBody().visit(collect);
        }
        // an anonymous type can hold anonymous types of its own; the collector above only saw one level
        for (int i = 0; i < anonymous.size(); i++) {
            TypeInfo anon = anonymous.get(i);
            try {
                if (anon.javaDoc() != null) {
                    anon.builder().setJavaDoc(resolveJavaDoc.resolve(anon, null, anon.javaDoc()));
                }
                for (MethodInfo methodInfo : anon.constructorsAndMethods()) {
                    if (methodInfo.javaDoc() != null) {
                        methodInfo.builder().setJavaDoc(resolveJavaDoc.resolve(anon, methodInfo,
                                methodInfo.javaDoc()));
                    }
                }
                for (FieldInfo fieldInfo : anon.fields()) {
                    if (fieldInfo.javaDoc() != null) {
                        fieldInfo.builder().setJavaDoc(resolveJavaDoc.resolve(anon, null, fieldInfo.javaDoc()));
                    }
                }
            } catch (RuntimeException | AssertionError | StackOverflowError e) {
                LOGGER.warn("Cannot resolve javadoc of anonymous type in {}: {}", typeInfo, e.toString());
            }
            resolveJavaDocOfAnonymousTypes(anon);
        }
    }

    // for tests
    public ClassSymbolScanner classSymbolScanner() {
        return classSymbolScanner;
    }

    /**
     * Give this very type, registered without members, its members -- if this task's javac resolves its name to the
     * class file the type was loaded from (see {@link ClassSymbolScanner#fromOtherClassFile}).
     *
     * @return whether the type is complete now
     */
    public boolean completeCompiledType(TypeInfo primaryType) {
        if (primaryType.hasBeenInspected()) return true;
        try {
            TypeElement te = task.getElements().getTypeElement(primaryType.fullyQualifiedName());
            if (!(te instanceof Symbol.ClassSymbol cs)) return false;
            cs.complete();
            if (ClassSymbolScanner.fromOtherClassFile(primaryType, cs)) return false;
            // its own references to itself and its nested types go by name: the name has to mean this copy again
            if (classSymbolScanner.lazilyLoadPrimaryTypeFromClassFile(cs) != primaryType) return false;
            classSymbolScanner.loadType(cs, primaryType, ClassSymbolScanner.LoadMode.COMPLETE);
            return primaryType.hasBeenInspected();
        } catch (Symbol.CompletionFailure e) {
            return false;
        }
    }

    /** The source set this task was built for, hence the class path it resolves compiled types against. */
    public SourceSet sourceSet() {
        return sourceSet;
    }

    private List<TypeInfo> indexJavaLangForJavaDocParsing() throws IOException {
        JavaFileManager fm = ((BasicJavacTask) task).getContext().get(JavaFileManager.class);
        JavaFileManager.Location javaBase = fm.getLocationForModule(StandardLocation.SYSTEM_MODULES,
                "java.base");

        Iterable<JavaFileObject> files = fm.list(javaBase, "java.lang", Set.of(JavaFileObject.Kind.CLASS),
                false); // non-recursive — just java.lang, not subpackages
        Elements elements = task.getElements();
        Symbol.ClassSymbol objectCs = null;
        List<TypeInfo> list = new LinkedList<>(runtime.predefinedObjects());
        for (JavaFileObject file : files) {
            String binaryName = fm.inferBinaryName(javaBase, file);
            TypeElement te = elements.getTypeElement(binaryName);
            if (te instanceof Symbol.ClassSymbol cs) {
                try {
                    cs.complete();
                    if (cs.owner instanceof Symbol.PackageSymbol) {
                        TypeInfo inMap = classSymbolScanner.getType(binaryName);
                        if (inMap == null) {
                            TypeInfo ti = classSymbolScanner.lazilyLoadPrimaryTypeFromClassFile(cs);
                            list.add(ti);
                        } else {
                            list.add(inMap);
                        }
                    } // else: not a primary type, or already known
                    if ("java.lang.Object".equals(binaryName)) {
                        objectCs = cs;
                    }
                } catch (Symbol.CompletionFailure e) {
                    // ignore
                }
            }
        }
        assert objectCs != null;
        classSymbolScanner.loadType(objectCs, runtime.objectTypeInfo(), ClassSymbolScanner.LoadMode.LOAD_MEMBERS);
        assert runtime.objectTypeInfo().hasBeenInspected();
        LOGGER.info("Preloaded {}, loaded {}", javaBase, list.size());
        return list;
    }

    // preload a package from a named module on the system module path (the JDK)
    private List<TypeInfo> preloadJdk(String module, String packageName) throws IOException {
        JavaFileManager fm = ((BasicJavacTask) task).getContext().get(JavaFileManager.class);
        JavaFileManager.Location locationForModule =
                Objects.requireNonNull(fm.getLocationForModule(StandardLocation.SYSTEM_MODULES, module),
                        "Cannot find location for module '" + module + "', package '" + packageName + "'");
        return preload(locationForModule, packageName);
    }

    // preload a package from the classpath (including JARs); classpath types live in the unnamed module
    private List<TypeInfo> preloadClassPath(String packageName) throws IOException {
        return preload(StandardLocation.CLASS_PATH, packageName);
    }

    private List<TypeInfo> preload(JavaFileManager.Location location, String packageNameIn) throws IOException {
        boolean recurse = packageNameIn.endsWith(".");
        String packageName = recurse ? packageNameIn.substring(0, packageNameIn.length() - 1) : packageNameIn;
        JavaFileManager fm = ((BasicJavacTask) task).getContext().get(JavaFileManager.class);
        Iterable<JavaFileObject> files = fm.list(location, packageName, Set.of(JavaFileObject.Kind.CLASS), recurse);
        Elements elements = task.getElements();
        List<TypeInfo> list = new LinkedList<>();
        for (JavaFileObject file : files) {
            String binaryName = fm.inferBinaryName(location, file);
            if (binaryName == null) continue; // e.g. module-info.class, or a name that cannot be inferred
            TypeElement te = elements.getTypeElement(binaryName);
            if (te instanceof Symbol.ClassSymbol cs) {
                try {
                    cs.complete();
                    if (cs.owner instanceof Symbol.PackageSymbol) {
                        TypeInfo pt = classSymbolScanner.getType(binaryName);
                        if (pt == null) {
                            pt = classSymbolScanner.lazilyLoadPrimaryTypeFromClassFile(cs);
                            if (pt == null) {
                                // OFF-CLASSPATH, and a documented outcome rather than a surprise: javac found the
                                // class file, but ensureSourceSet could not attribute it to any configured
                                // class-path source set, so the lazy loader reports a miss. Skipping is what that
                                // miss means everywhere else; dereferencing it turned a merely partial classpath
                                // into an NPE deep inside ClassSymbolScanner.loadType, with nothing in the message
                                // naming the package that could not be attributed.
                                //
                                // The usual cause is a class-path source set whose NAME is not the jar's file
                                // name: ensureSourceSet matches a 'jar:file:...!/...' URI by that name, which is
                                // why SourceSetImpl.sourceSetOf() derives it with tail(uri). A hand-rolled
                                // Builder with a friendlier name lands here.
                                LOGGER.debug("Off-classpath while preloading {}: no class-path source set owns its"
                                             + " artifact; skipping", binaryName);
                                continue;
                            }
                            classSymbolScanner.loadType(cs, pt, ClassSymbolScanner.LoadMode.LOAD_MEMBERS);
                        } else {
                            classSymbolScanner.loadType(cs, pt, ClassSymbolScanner.LoadMode.COMPLETE);
                        }
                        if (!pt.hasBeenInspected()) {
                            pt.builder().commit();
                        }
                        // the nested types come with the enclosing one (LOAD_MEMBERS/COMPLETE builds and inspects
                        // them), so they are loaded and must be reported as such: the caller registers what it gets
                        // here in the CompiledTypesManager, and a type left out of that registry is only reachable
                        // through the lazy on-demand loader -- which runs on whichever source set happened to be
                        // scanned LAST, not on the one that asked. A preload of a class-path package
                        // (io.codelaser...support) followed by a scan of a corpus source set that does not have that
                        // jar on its class path then lost every nested type: getOrLoad("...Loop.LoopData") missed
                        // the registry and javac, on the corpus task, could not resolve the name either.
                        pt.recursiveSubTypeStream().forEach(list::add);
                    }
                } catch (Symbol.CompletionFailure e) {
                    // ignore
                }
            }
        }
        LOGGER.info("Preloaded {}::{}, recurse? {}, loaded {}", location, packageName, recurse, list.size());
        return list;
    }

    /**
     * Load ONE compiled type by its fully-qualified (canonical) name on demand, reusing this scan's javac task
     * (whose {@code Elements} resolves+completes classpath symbols lazily, exactly as {@link #preload} does per
     * type). Backs the CompiledTypesManager's lazy {@code getOrLoad}, so a type first referenced by another
     * front-end (e.g. Kotlin) resolves to the same bytecode-authoritative TypeInfo. Returns null when the type's
     * module is not among the configured class-path parts, when it is not a primary (package-owned) type, or when
     * it fails to complete. Single-threaded, like all javac use here.
     */
    public TypeInfo loadCompiledTypeOrNull(String fullyQualifiedName) {
        try {
            TypeElement te = task.getElements().getTypeElement(fullyQualifiedName);
            if (!(te instanceof Symbol.ClassSymbol cs)) return null;
            cs.complete();
            /*
            javac resolves against the whole platform, so without this every JDK type would load, whatever the
            configured class path -- and callers that use a null to mean "this module is absent" would never see one.
            LoadAnalysisResults is one: it skips the analysis hints of a type that does not resolve, which is what
            keeps swing/awt/http hints out of a run that never asked for java.desktop.
            The check is before the nested-type branch on purpose: findModule walks up to the primary type, so a
            nested type's module is its top-level type's, and answering here saves the recursion.
             */
            if (!classSymbolScanner.moduleOnClassPath(cs)) return null;
            if (!(cs.owner instanceof Symbol.PackageSymbol)) {
                // a nested type (e.g. java.util.Map.Entry, io.codelaser...Try.TryData): it is loaded as part of its
                // enclosing type, not on its own. Load the top-level enclosing type -- which registers all nested
                // types -- then return the requested one by its (dotted) fully-qualified name.
                Symbol.ClassSymbol top = cs;
                while (top.owner instanceof Symbol.ClassSymbol enclosing) top = enclosing;
                if (!(top.owner instanceof Symbol.PackageSymbol)) return null; // local/anonymous: not addressable
                loadCompiledTypeOrNull(top.getQualifiedName().toString());
                return classSymbolScanner.getType(fullyQualifiedName);
            }
            TypeInfo pt = classSymbolScanner.getType(fullyQualifiedName);
            if (pt == null || !pt.hasBeenInspected()) {
                // a platform type is completed on the shared-JDK task, never against this task's band -- see
                // ClassSymbolScanner.viaSharedJdk (a type the preload pass touched is registered but not committed)
                TypeInfo shared = classSymbolScanner.viaSharedJdk(cs);
                if (shared != null) return shared;
            }
            if (pt != null && !pt.hasBeenInspected() && ClassSymbolScanner.fromOtherClassFile(pt, cs)) {
                // another jar's copy of the class (maddi#246): this task answers with the copy it sees
                pt = null;
            }
            if (pt == null) {
                pt = classSymbolScanner.lazilyLoadPrimaryTypeFromClassFile(cs);
                if (pt == null) return null; // off-classpath jar: a miss, which getOrLoad() and its callers handle
                classSymbolScanner.loadType(cs, pt, ClassSymbolScanner.LoadMode.LOAD_MEMBERS);
            } else {
                classSymbolScanner.loadType(cs, pt, ClassSymbolScanner.LoadMode.COMPLETE);
            }
            if (!pt.hasBeenInspected()) pt.builder().commit();
            return pt;
        } catch (Symbol.CompletionFailure e) {
            return null;
        }
    }
}
