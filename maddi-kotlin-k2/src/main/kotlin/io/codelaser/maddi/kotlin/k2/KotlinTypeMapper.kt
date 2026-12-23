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

package io.codelaser.maddi.kotlin.k2
import io.codelaser.maddi.cst.api.element.CompilationUnit
import io.codelaser.maddi.cst.api.element.RecordPattern
import io.codelaser.maddi.cst.api.element.SourceSet
import io.codelaser.maddi.cst.api.expression.Expression
import io.codelaser.maddi.cst.api.expression.Lambda
import io.codelaser.maddi.cst.api.expression.VariableExpression
import io.codelaser.maddi.cst.api.info.FieldInfo
import io.codelaser.maddi.cst.api.info.MethodInfo
import io.codelaser.maddi.cst.api.info.FieldModifier
import io.codelaser.maddi.cst.api.info.MethodModifier
import io.codelaser.maddi.cst.api.info.ParameterInfo
import io.codelaser.maddi.cst.api.info.TypeInfo
import io.codelaser.maddi.cst.api.info.TypeParameter
import io.codelaser.maddi.cst.api.info.Variance
import io.codelaser.maddi.cst.api.runtime.Runtime
import io.codelaser.maddi.cst.api.statement.Block
import io.codelaser.maddi.cst.api.statement.Statement
import io.codelaser.maddi.cst.api.statement.SwitchEntry
import io.codelaser.maddi.cst.api.variable.LocalVariable
import io.codelaser.maddi.cst.api.variable.Variable
import io.codelaser.maddi.cst.api.type.NullableState
import io.codelaser.maddi.cst.api.type.ParameterizedType
import io.codelaser.maddi.cst.api.type.TypeNature
import io.codelaser.maddi.inspection.api.resource.CompiledTypesManager
import io.codelaser.maddi.inspection.resource.InfoByFqn
import org.jetbrains.kotlin.analysis.api.KaExperimentalApi
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.components.fakeOverrideOriginal
import org.jetbrains.kotlin.analysis.api.components.resolveSymbol
import org.jetbrains.kotlin.analysis.api.components.packageScope
import org.jetbrains.kotlin.analysis.api.standalone.buildStandaloneAnalysisAPISession
import org.jetbrains.kotlin.analysis.api.symbols.KaClassKind
import org.jetbrains.kotlin.analysis.api.symbols.KaClassSymbol
import com.intellij.psi.PsiMethod
import org.jetbrains.kotlin.analysis.api.symbols.KaCallableSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaConstructorSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaDeclarationSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaFunctionSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaEnumEntrySymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaJavaFieldSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaKotlinPropertySymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedFunctionSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaPropertySymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbolModality
import org.jetbrains.kotlin.analysis.api.symbols.pointers.KaSymbolPointer
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbolOrigin
import org.jetbrains.kotlin.analysis.api.symbols.KaVariableSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbolVisibility
import org.jetbrains.kotlin.analysis.api.symbols.KaTypeParameterSymbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.KaDefinitelyNotNullType
import org.jetbrains.kotlin.analysis.api.types.KaCapturedType
import org.jetbrains.kotlin.analysis.api.types.KaFlexibleType
import org.jetbrains.kotlin.analysis.api.types.KaFunctionType
import org.jetbrains.kotlin.analysis.api.types.KaStarTypeProjection
import org.jetbrains.kotlin.analysis.api.types.KaType
import org.jetbrains.kotlin.analysis.api.types.KaTypeNullability
import org.jetbrains.kotlin.analysis.api.types.KaTypeArgumentWithVariance
import org.jetbrains.kotlin.analysis.api.types.KaTypeParameterType
import org.jetbrains.kotlin.builtins.jvm.JavaToKotlinClassMap
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.types.Variance as KotlinVariance
import org.jetbrains.kotlin.analysis.project.structure.builder.buildKtLibraryModule
import org.jetbrains.kotlin.analysis.project.structure.builder.buildKtSdkModule
import org.jetbrains.kotlin.analysis.project.structure.builder.buildKtSourceModule
import org.jetbrains.kotlin.platform.jvm.JvmPlatforms
import org.jetbrains.kotlin.lexer.KtTokens
import com.intellij.psi.PsiElement
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtBreakExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtContinueExpression
import org.jetbrains.kotlin.psi.KtDoWhileExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtForExpression
import org.jetbrains.kotlin.psi.KtIfExpression
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtObjectDeclaration
import org.jetbrains.kotlin.psi.KtObjectLiteralExpression
import org.jetbrains.kotlin.psi.psiUtil.containingClassOrObject
import org.jetbrains.kotlin.psi.KtEscapeStringTemplateEntry
import org.jetbrains.kotlin.psi.KtLiteralStringTemplateEntry
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtReturnExpression
import org.jetbrains.kotlin.psi.KtStringTemplateEntryWithExpression
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.kotlin.psi.KtThisExpression
import org.jetbrains.kotlin.psi.KtTypeAlias
import org.jetbrains.kotlin.psi.KtWhenConditionInRange
import org.jetbrains.kotlin.psi.KtWhenConditionIsPattern
import org.jetbrains.kotlin.psi.KtWhenConditionWithExpression
import org.jetbrains.kotlin.psi.KtWhenExpression
import org.jetbrains.kotlin.psi.KtWhileExpression
import org.jetbrains.kotlin.psi.KtSecondaryConstructor
import org.jetbrains.kotlin.psi.KtSuperTypeCallEntry
import java.net.URI
import java.nio.file.Files

/**
 * Maps resolved Kotlin types ([KaType]) to CST [ParameterizedType]s, and lazily loads non-source
 * library/JDK types from their resolved symbols. The bottom layer of the front-end (called by the rest,
 * calls almost nothing back); it owns the shared registry view + the library-symbol loader. Extracted
 * from `KotlinScan`; its functions keep the `KaSession` receiver, so `KotlinScan` delegates via
 * `with(typeMapper) { … }`.
 */
private val ENUM_ENTRIES = org.jetbrains.kotlin.name.ClassId.fromString("kotlin/enums/EnumEntries")
private val CONTINUATION = org.jetbrains.kotlin.name.ClassId.fromString("kotlin/coroutines/Continuation")

internal class KotlinTypeMapper(
    private val runtime: Runtime,
    private val infoByFqn: InfoByFqn,
    private val sourceSet: SourceSet,
    // external-library types (JDK / classpath) live in their own external-library source set, so the
    // analyzer (ComputeCallGraph via CompilationUnit.externalLibrary()) skips them; their CompilationUnit
    // must carry a non-null source set (a stub's is null -> AssertionError under doPrimaryType).
    private val librarySourceSet: SourceSet,
    // Phase 1 (shared JDK/library core): when a driver injects the Java front-end's CompiledTypesManager,
    // library (java.* / classpath) types are resolved through it -- one bytecode-authoritative TypeInfo
    // instance shared with the Java parser -- instead of being (re)built from K2 symbols. Null = standalone
    // (the K2-based library loading below is used).
    private val compiledTypesManager: CompiledTypesManager? = null,
) {
    /**
     * Mixed-language, a source set holding Java and Kotlin that reference each other: the Java front end's
     * [io.codelaser.maddi.cst.api.info.TypeInfo] of one of the set's Java SOURCE types, by FQN, made on request before
     * javac has attributed it (see `SourceSetInterleave`). Without it, a Kotlin signature naming such a type built a
     * committed library copy from K2's view, and the Java front end then built the real one beside it: two instances,
     * and every Kotlin reference on the wrong one.
     */
    var javaSourceTypes: ((String) -> TypeInfo?)? = null

    private val symbolScanner = KotlinSymbolScanner(runtime, infoByFqn, librarySourceSet)
    private var memberDepth = 0
    private val maxMemberDepth = 2 // load members this many levels deep; deeper co-loaded types stay shells

    /**
     * The library types first reached too deep to load their members, each with its symbol: left open, so that a later
     * visit from a shallower depth can still give it members ([deepen]). Which visit came first used to decide for
     * good: loading `java.lang.String` reaches `java.util.Iterator` at depth 2, through `Charset`, so a later
     * `list.iterator().next()` found no `next()` -- unless something else happened to load `Iterator` sooner, as
     * `kotlin.ByteArray`'s `ByteIterator` did while that was a type of its own. Committed by [commitShells].
     */
    private val shells = java.util.IdentityHashMap<TypeInfo, KaSymbolPointer<KaNamedClassSymbol>>()

    /**
     * The library types whose members [loadLibraryMembers] is loading right now: see [nestedInLoading].
     */
    private val loadingMembers = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<TypeInfo, Boolean>())

    /**
     * Whether [jvmFqn] is nested in a type whose members this mapper is loading, so that the shared CompiledTypesManager
     * must not be asked for it: loading a nested class loads its enclosing class, which the class scanner found in the
     * registry -- this mapper's half-built instance -- filled from the class file and committed, and the member load's
     * own closing commit threw. MEASURED 2026-09-25: jetty's `Request` reaching `Request.Content` from one of its own
     * signatures failed the whole javalin parse. The nested type is built here instead, like its enclosing type.
     */
    private fun nestedInLoading(jvmFqn: String): Boolean =
        loadingMembers.any { jvmFqn.startsWith(it.fullyQualifiedName() + ".") }

    /** Give a [shells] type its members, when reached from where its first visit could not. */
    private fun KaSession.deepen(typeInfo: TypeInfo) {
        if (memberDepth >= maxMemberDepth) return
        val pointer = shells.remove(typeInfo) ?: return
        if (typeInfo.hasBeenInspected()) return // shared with a CompiledTypesManager, which completed it
        val symbol = pointer.restoreSymbol() ?: return typeInfo.builder().commit()
        loadLibraryMembers(typeInfo, symbol)
        typeInfo.builder().commit()
    }

    /**
     * [type] with its members, when it is a class-file type the Java front end registered as a SHELL (hierarchy only,
     * named by some other type's signature) and completes only in its own commit batch -- which, in a mixed project,
     * ran before this front end asks. Without it `p.toUri()` found no method on `java.nio.file.Path` and `URI("x")` no
     * constructor on `java.net.URI`: both were placeholders, while `java.util` types, preloaded whole, resolved.
     * Called where members are LOOKED UP, not where a type is mentioned, so a type only named stays a shell.
     * Not for a type this mapper built itself from K2 symbols (its own shells: [deepen]), nor for a source type.
     */
    /**
     * A type the Java front end MINTED because its own class path lacked it (`ClassSymbolScanner`'s "Creating stub type
     * for …": no source set, no members). K2 can know the type -- the Kotlin source set may have the jar the Java one
     * lacks -- so a stub is never taken for its model: every call through it would silently become a placeholder
     * (`Duration.Companion.parse`, `Function1.invoke`; CodeLaser/maddi#76).
     */
    private fun isJavaStub(type: TypeInfo): Boolean = type.compilationUnit().sourceSet() == null

    internal fun withMembers(type: TypeInfo): TypeInfo {
        if (type.hasBeenInspected() || compiledTypesManager == null) return type
        val compilationUnit = type.compilationUnit()
        if (!compilationUnit.externalLibrary() || compilationUnit.sourceSet() == librarySourceSet) return type
        return compiledTypesManager.typeWithMembers(type.fullyQualifiedName(), compilationUnit.sourceSet()) ?: type
    }

    /**
     * Commit every library type still waiting in [shells], memberless: its visits are over. Not one the Java front
     * end's `CompiledTypesManager` has completed in the meantime, from its class file.
     */
    internal fun commitShells() {
        shells.keys.filterNot { it.hasBeenInspected() }.forEach { it.builder().commit() }
        shells.clear()
    }

    /**
     * Map a resolved Kotlin type to a CST [ParameterizedType], in the context of [owner] (whose type
     * parameters a bare `T` may refer to). Handles: the Kotlin builtins with a JVM/java.lang counterpart;
     * type parameters; and references to other types of the current compilation, with their generic
     * arguments. A nullable `T?` is boxed and tagged [NullableState.NULLABLE]. External/library types
     * (the CompiledTypesManager's job) still fall back to Object.
     */
    @OptIn(KaExperimentalApi::class) // approximateToDenotableSupertypeOrSelf
    internal fun KaSession.mapType(type: KaType, owner: TypeInfo, method: MethodInfo? = null): ParameterizedType {
        // a Java platform type (`PrintStream!`, `String!`) is a flexible type (T..T?); map its non-null lower
        // bound, so Java library member types (e.g. the type of `System.out`) resolve instead of degrading to Object
        if (type is KaFlexibleType) return mapType(type.lowerBound, owner, method)
        // `T & Any`, a definitely-non-null type parameter, is `T` on the JVM (javalin's `Validator<T>.get(): T & Any`);
        // falling through to Object, Java saw `ctx.queryParamAsClass("from", Instant.class).get()` return an Object
        if (type is KaDefinitelyNotNullType) return mapType(type.original, owner, method)
        // a CAPTURED type (`call.symbol` on a `KaCallableMemberCall<*, *>`) is a wildcard's capture; Java types it by
        // the wildcard's bound, so approximate to the nearest denotable supertype. It fell to Object, where no
        // member resolves: 90 of detekt's unresolved accesses (`symbol.callableId`, `symbol.returnType`).
        if (type is KaCapturedType) {
            val approximated = type.approximateToDenotableSupertypeOrSelf(false)
            if (approximated !is KaCapturedType) return mapType(approximated, owner, method)
            (type.projection as? KaTypeArgumentWithVariance)?.let { return mapType(it.type, owner, method) }
        }
        val base = when (type) {
            // `suspend (A) -> R` is `Function2<A, Continuation<R>, Object>` in bytecode; K2's
            // `kotlin.coroutines.SuspendFunction1` has no JVM existence at all
            // `KFunction1<A, R>`, a callable reference's type, is `Function1<A, R>` on the JVM (#92)
            is KaFunctionType if type.isReflectType -> reflectFunctionType(type, owner, method) ?: mapClassType(type, owner, method)
            is KaFunctionType if type.isSuspend -> suspendFunctionType(type, owner, method) ?: mapClassType(type, owner, method)
            is KaClassType -> mapClassType(type, owner, method)
            is KaTypeParameterType -> {
                val name = type.symbol.name.asString()
                // a method type parameter (`fun <T> …`) shadows a same-named type parameter of the owner
                (method?.typeParameters()?.firstOrNull { it.simpleName() == name }
                    ?: owner.typeParameters().firstOrNull { it.simpleName() == name })
                    ?.let { runtime.newParameterizedType(it, 0, null) }
                    ?: runtime.objectParameterizedType()
            }
            else -> runtime.objectParameterizedType()
        }
        return if (type.nullability == KaTypeNullability.NULLABLE)
            base.ensureBoxed(runtime).withNullable(NullableState.NULLABLE)
        else base
    }

    /**
     * A FUNCTION's return type (#240). kotlinc compiles `Unit` to `void` there and nowhere else: a local, a field, a
     * parameter, a property's getter, and a `Unit?` return are `kotlin.Unit`.
     */
    internal fun KaSession.mapReturnType(type: KaType, owner: TypeInfo, method: MethodInfo? = null): ParameterizedType =
        if (isVoidReturn(type)) runtime.voidParameterizedType() else mapType(type, owner, method)

    /** Whether a function returning [type] is `void` on the JVM: a `Unit` that is not nullable. */
    internal fun KaSession.isVoidReturn(type: KaType): Boolean =
        if (type is KaFlexibleType) isVoidReturn(type.lowerBound)
        else type.isUnitType && type.nullability != KaTypeNullability.NULLABLE

    // method-local types (`class C {…}` in a body) have no stable ClassId, so they can't be keyed by FQN in
    // infoByFqn; the body converter registers each here by its PSI, and a use-site type resolves via its symbol.
    private val localTypesByPsi = mutableMapOf<PsiElement, TypeInfo>()

    internal fun registerLocalType(psi: PsiElement, typeInfo: TypeInfo) { localTypesByPsi[psi] = typeInfo }

    // Top-level `typealias` declarations by FQN, taken from the PSI of the files being converted.
    //
    // The symbol provider cannot supply these when it matters: an `expect class Handle` and an
    // `actual typealias Handle` are, to a plain JVM module, two declarations of one FQN, and the CLASS wins —
    // `findTypeAlias(classId)` returns null and `findClassLike(classId)` returns the class. So the alias is
    // only reachable through the declaration itself. Populated by KotlinScan before conversion.
    // Stored as the expansion's ClassId, resolved in the ALIAS's own module: with a multiplatform target split into
    // fragment modules, an `actual typealias` in nonAndroidMain cannot be analysed from a commonMain use site.
    private val typeAliasByFqn = mutableMapOf<String, ClassId>()

    /** Register every top-level `typealias` in [ktFiles], so an `expect` type can resolve to its expansion. */
    internal fun registerTypeAliases(ktFiles: List<KtFile>) {
        ktFiles.forEach { ktFile ->
            val packageName = ktFile.packageFqName.asString()
            val aliases = ktFile.declarations.filterIsInstance<KtTypeAlias>()
            if (aliases.isEmpty()) return@forEach
            analyze(ktFile) {
                aliases.forEach { alias ->
                    val expanded = (alias.symbol.expandedType as? KaClassType)?.classId ?: return@forEach
                    alias.name?.let { typeAliasByFqn[if (packageName.isEmpty()) it else "$packageName.$it"] = expanded }
                }
            }
        }
    }

    private fun KaSession.mapClassType(type: KaClassType, owner: TypeInfo, method: MethodInfo? = null): ParameterizedType {
        // a method-local type: resolve to the type we built for its declaration (no ClassId to look up by)
        (type.symbol as? KaNamedClassSymbol)?.psi?.let { psi ->
            localTypesByPsi[psi]?.let { return parameterize(it, type, owner, method) }
        }
        // primitives / void / the predefined java.lang singletons: predefined PTs (exact instances)
        when (type.classId.asFqNameString()) {
            "kotlin.Int" -> return runtime.intParameterizedType()
            "kotlin.Long" -> return runtime.longParameterizedType()
            "kotlin.Short" -> return runtime.shortParameterizedType()
            "kotlin.Byte" -> return runtime.byteParameterizedType()
            "kotlin.Boolean" -> return runtime.booleanParameterizedType()
            "kotlin.Char" -> return runtime.charParameterizedType()
            "kotlin.Float" -> return runtime.floatParameterizedType()
            "kotlin.Double" -> return runtime.doubleParameterizedType()
            // a value of type Unit is the `kotlin.Unit` object; `void` is a function's return type only: [mapReturnType]
            "kotlin.Unit" -> return unitType() ?: runtime.voidParameterizedType()
            "kotlin.String" -> return runtime.stringParameterizedType()
            "kotlin.Any" -> return runtime.objectParameterizedType()
            "kotlin.ByteArray" -> return runtime.byteParameterizedType().copyWithArrays(1)
            "kotlin.ShortArray" -> return runtime.shortParameterizedType().copyWithArrays(1)
            "kotlin.IntArray" -> return runtime.intParameterizedType().copyWithArrays(1)
            "kotlin.LongArray" -> return runtime.longParameterizedType().copyWithArrays(1)
            "kotlin.CharArray" -> return runtime.charParameterizedType().copyWithArrays(1)
            "kotlin.FloatArray" -> return runtime.floatParameterizedType().copyWithArrays(1)
            "kotlin.DoubleArray" -> return runtime.doubleParameterizedType().copyWithArrays(1)
            "kotlin.BooleanArray" -> return runtime.booleanParameterizedType().copyWithArrays(1)
            "kotlin.Array" -> {
                // Kotlin's Array<T> is the JVM reified array T[] (boxed element): model it as an array so that
                // overloads differing only in the element type -- Array<Double>.max vs Array<Float>.max, both
                // @JvmName("maxOrThrow") -- keep distinct erased signatures, matching JVM overload rules
                val elementRaw = type.typeArguments.firstOrNull()?.type?.let { mapType(it, owner, method) }
                    ?: runtime.objectParameterizedType()
                val element = if (elementRaw.isPrimitiveExcludingVoid) elementRaw.ensureBoxed(runtime) else elementRaw
                return element.copyWithArrays(element.arrays() + 1)
            }
        }
        // an anonymous object type (`val r = object : Runnable {}`) has no named symbol: map it to its
        // first declared supertype (the SAM/base type), else Object -- there is no CST type of its own.
        if (type.symbol !is KaNamedClassSymbol) {
            return (type.symbol as? KaClassSymbol)?.superTypes
                ?.firstNotNullOfOrNull { st -> mapType(st, owner, method).takeUnless { it.isJavaLangObject } }
                ?: runtime.objectParameterizedType()
        }
        // Kotlin-multiplatform: an `expect class` may be realised not by an `actual class` but by an
        // `actual typealias` -- coil declares `expect class Bitmap` in commonMain and
        // `actual typealias Bitmap = org.jetbrains.skia.Bitmap` in nonAndroidMain. KotlinScan drops `expect`
        // declarations (the `actual` is authoritative on the JVM), so when the realisation is an alias NOTHING
        // builds a type for that FQN and the lookup below would mint a shell named `coil3.Bitmap` -- a name no
        // JVM class has. Resolve through the alias to what it expands to, which is the type that really exists.
        // Guarded by isExpect, so the overwhelmingly common path does not pay for the lookup.
        if ((type.symbol as? KaNamedClassSymbol)?.isExpect == true) {
            val expanded = typeAliasByFqn[type.classId.asFqNameString()]?.let { buildClassType(it) } as? KaClassType
            if (expanded != null && expanded.classId != type.classId) {
                val target = mapClassType(expanded, owner, method)
                // Re-apply the USE-SITE type arguments. The expansion's own arguments name the ALIAS's type
                // parameters (`actual typealias WeakReference<T> = java.lang.ref.WeakReference<T>`), which are
                // not in scope here and would degrade to Object; `Bitmap`, having none, is unaffected either way.
                val targetTypeInfo = target.typeInfo()
                return if (targetTypeInfo != null && type.typeArguments.isNotEmpty())
                    parameterize(targetTypeInfo, type, owner, method) else target
            }
        }
        val kotlinFqn = type.classId.asFqNameString()
        val jvmFqn = mapToJvmFqn(type.classId)
        val mapped = jvmFqn != kotlinFqn
        // A mapped builtin (kotlin.Enum -> java.lang.Enum, kotlin.String -> java.lang.String, …) must always
        // resolve to its JVM type, even while parsing kotlin-stdlib itself -- where kotlin.Enum is ALSO a source
        // type, so the sibling-source lookup below would otherwise return it and break the JVM model (and the
        // enum/annotation parent invariants asserted at commit). So skip that lookup for mapped builtins.
        // already known (a sibling source type, or a previously loaded library type), else load it:
        val typeInfo = (if (mapped) null else infoByFqn.getType(kotlinFqn, sourceSet)?.takeUnless { isJavaStub(it) })
            ?: (if (!mapped && type.symbol.origin == KaSymbolOrigin.JAVA_SOURCE) javaSourceTypes?.invoke(kotlinFqn) else null)
            ?: run {
            // Phase 1 -- shared JDK/library core: delegate to the injected CompiledTypesManager (its
            // getOrLoad lazily loads from bytecode), so java.* is ONE TypeInfo instance across the Java and
            // Kotlin front-ends. Cache it locally; fall back to the K2-based load when absent (standalone) or
            // when the manager doesn't know the type (a Kotlin-only stdlib type).
            (if (nestedInLoading(jvmFqn)) null else compiledTypesManager?.type(jvmFqn, librarySourceSet)
                ?.takeUnless { isJavaStub(it) })?.also {
                // only register if absent: a SHARED registry (mixed setup) already holds this instance under its
                // own (java.base) source set via the openjdk load, and re-putting the same instance trips the
                // InfoByFqn duplicate assertion. Standalone: getType is null on first use, so we still cache.
                if (infoByFqn.getType(jvmFqn, librarySourceSet) == null) infoByFqn.put(jvmFqn, it, librarySourceSet)
            }
                ?: if (jvmFqn != kotlinFqn) {
                // mapped (kotlin.collections.List -> java.util.List): load the JAVA symbol, so the shared
                // java.* type carries its real JVM surface and matches the Java front-end + AAPI -- not the
                // Kotlin read-only view (which would be order-dependent: List vs MutableList both map here)
                val javaSymbol = findClass(ClassId.topLevel(FqName(jvmFqn))) as? KaNamedClassSymbol
                if (javaSymbol != null) loadLibraryType(javaSymbol, jvmFqn)
                else symbolScanner.getOrLoad(jvmFqn, type.typeArguments.size) // not on classpath -> shell
            } else loadLibraryType(type.symbol as KaNamedClassSymbol, jvmFqn) // non-mapped -> deepen from symbol
        }
        deepen(typeInfo)
        return parameterize(typeInfo, type, owner, method)
    }

    /**
     * Build the parameterized type for [typeInfo], converting and boxing the use-site type arguments. A use-site
     * projection is the wildcard kotlinc writes into the JVM signature: `*` is `?`, `out T` is `? extends T`, `in T` is
     * `? super T`. As `Object` and `T`, javac read `Class<*>` as `Class<Object>`, which no `Instant.class` converts to.
     */
    private fun KaSession.parameterize(typeInfo: TypeInfo, type: KaClassType, owner: TypeInfo,
                                       method: MethodInfo? = null): ParameterizedType {
        val typeArguments = type.typeArguments.map { projection ->
            if (projection is KaStarTypeProjection) return@map runtime.parameterizedTypeWildcard()
            val mapped = projection.type?.let { mapType(it, owner, method) } ?: runtime.objectParameterizedType()
            // List<Int> -> List<Integer>; and `(T) -> Unit` is Function1<T, kotlin.Unit> on the JVM, as javac sees it
            // from Java: Unit is `void` only in RETURN position, never as a type argument
            val arg = if (mapped.isPrimitiveExcludingVoid) mapped.ensureBoxed(runtime)
                      else if (mapped.isVoid) unitType() ?: mapped
                      else mapped
            when ((projection as? KaTypeArgumentWithVariance)?.variance) {
                KotlinVariance.OUT_VARIANCE -> arg.withWildcard(runtime.wildcardExtends())
                KotlinVariance.IN_VARIANCE -> arg.withWildcard(runtime.wildcardSuper())
                else -> arg
            }
        }
        return runtime.newParameterizedType(typeInfo, typeArguments)
    }

    /**
     * Load a non-mapped library/JDK type from its real resolved symbol (the analogue of openjdk's
     * `ClassSymbolScanner.loadType` in LAZILY mode): type nature, type-parameter arity, and the
     * supertype hierarchy (parent class + interfaces). The type is registered *before* its supertypes
     * are loaded so self/cyclic references terminate. Type-parameter bounds and members are deferred.
     */
    /** A [CompilationUnit] for a library type, carrying the external-library source set (never a null-set stub). */
    internal fun libraryCompilationUnit(packageName: String): CompilationUnit =
        runtime.newCompilationUnitBuilder()
            .setPackageName(packageName)
            .setURI(URI.create("library:/" + packageName.replace('.', '/')))
            .setSourceSet(librarySourceSet)
            .build()

    /**
     * Register a library type this front-end just minted, in **both** shared registries.
     *
     * [InfoByFqn] alone is not enough, and the gap is invisible until something asks by name. `Runtime.
     * getFullyQualified` — the only way to reach a type from a name, and what `LoadAnalysisResults` uses to
     * resolve an annotated-API entry — goes through the `CompiledTypesManager`, whose openjdk implementation
     * answers from its own flat map and consults `InfoByFqn` only to CHOOSE between same-named entries it
     * already holds (deliberately: a name unknown there must stay unknown, or a stub would start displacing
     * real types). So a type only this front-end ever built was in the CST, reachable by navigating to it,
     * and not findable by name — and every hint for `kotlin.*` was parsed and then dropped with "type not on
     * the classpath". This is the openjdk front-end's own `addTypeInfo` at commit time, done at the point
     * where the type becomes known instead.
     *
     * Inert standalone: with no manager injected there is no second registry to fall out of step with.
     */
    private fun registerLibraryType(jvmFqn: String, typeInfo: TypeInfo) {
        infoByFqn.put(jvmFqn, typeInfo, librarySourceSet)
        compiledTypesManager?.addTypeInfo(null, typeInfo)
    }

    /**
     * The library file-facade [TypeInfo] that hosts a top-level *library* function ([function], e.g.
     * `kotlin.io.println` → `kotlin.io.ConsoleKt`). A JVM file facade is not a Kotlin classifier (so
     * `findClass` cannot see it); we derive its [ClassId] from the FIR container source, then build it from the
     * package's top-level functions that belong to the same facade — all as `public static` library methods, so
     * calls resolve and their arguments (their reads) are tracked. Null when not derivable/loadable.
     *
     * ⛔ EXTENSIONS INCLUDED, and while they were not, `x.let { … }`, `x.first()` and `run { … }` in a member were
     * all `k2-unresolved-call` placeholders — which swallow their arguments, a lambda and every declaration in it
     * among them (maddi#43). An extension is a static of the facade whose first parameter is the receiver, which
     * is exactly what kotlinc compiles it to, so nothing else here has to know the difference.
     */
    internal fun KaSession.loadLibraryFacadeFor(function: KaNamedFunctionSymbol): TypeInfo? =
        loadLibraryFacade(jvmFacadeClassId(function), function.callableId?.packageName)?.also { recordFacade(it, function) }

    /**
     * The facade holding a top-level library PROPERTY — `Class<T>.java`, `CharSequence.lastIndex`. Kotlin
     * compiles an extension property into a static getter on the same kind of facade class its functions go
     * to, so this is the same load; it exists as its own entry point because a property is not a
     * [KaNamedFunctionSymbol].
     */
    internal fun KaSession.loadLibraryFacadeForProperty(property: KaPropertySymbol): TypeInfo? =
        loadLibraryFacade(jvmFacadeClassId(property), property.callableId?.packageName)?.also { recordFacade(it, property) }

    // a multifile PART by its public FACADE: `CollectionsKt__CollectionsKt` -> `CollectionsKt` (#67 item 4)
    private val facadeOfPart = java.util.IdentityHashMap<TypeInfo, TypeInfo>()

    /**
     * The type a static call on [owner] is QUALIFIED by: for a multifile part, the public facade class kotlinc
     * emits for the package's file group, else [owner] itself. The method stays the part's -- it is declared there,
     * javac binds a Java call `CollectionsKt.mutableListOf(a, b)` to that same method, and the kotlin archive's
     * contracts are keyed on it -- only the qualifier changes, as the Java front end writes it: a part is
     * package-private, and printed as Java `CollectionsKt__CollectionsKt.mutableListOf(a, b)` does not compile.
     */
    internal fun staticQualifier(owner: TypeInfo): TypeInfo = synchronized(facadeOfPart) { facadeOfPart[owner] } ?: owner

    private fun KaSession.recordFacade(part: TypeInfo, symbol: KaCallableSymbol) {
        if (synchronized(facadeOfPart) { facadeOfPart.containsKey(part) }) return
        val facadeFqn = jvmMultifileFacadeFqn(symbol) ?: return
        if (facadeFqn == part.fullyQualifiedName()) return
        // ⛔ never LOAD the facade from bytecode: loading it loads its superclass chain, the parts, and a part built
        // from its class file lacks every @InlineOnly function (`let`, `apply`, `toInt`), which then no longer
        // resolve -- `k2-unresolved-call` placeholders in the mixed parse. Reuse one already known, else a shell.
        val facade = infoByFqn.getType(facadeFqn, librarySourceSet)
            ?: compiledTypesManager?.typeIfLoaded(facadeFqn, librarySourceSet)
            ?: facadeShell(facadeFqn, part)
        synchronized(facadeOfPart) { facadeOfPart[part] = facade }
    }

    /**
     * The facade as the class file has it, for a front end running without the Java one: public, final, and a
     * subclass of the part chain (kotlinc makes the facade extend the last part), so a member lookup through it
     * finds the part's statics. It declares nothing of its own.
     */
    private fun facadeShell(facadeFqn: String, part: TypeInfo): TypeInfo {
        val dot = facadeFqn.lastIndexOf('.')
        val typeInfo = runtime.newTypeInfo(libraryCompilationUnit(facadeFqn.substring(0, maxOf(dot, 0))),
            facadeFqn.substring(dot + 1))
        registerLibraryType(facadeFqn, typeInfo)
        typeInfo.builder()
            .setTypeNature(runtime.typeNatureClass())
            .setParentClass(part.asParameterizedType())
            .addTypeModifier(runtime.typeModifierPublic())
            .addTypeModifier(runtime.typeModifierFinal())
            .computeAccess().commit()
        return typeInfo
    }

    /**
     * The JVM facade of a multifile class part, `kotlin.collections.CollectionsKt` for a function in
     * `CollectionsKt___CollectionsKt`: the `facadeClassName` of the FIR container source, which is set only for a
     * part. Reflective for the reason [jvmFacadeClassId] gives.
     */
    private fun jvmMultifileFacadeFqn(symbol: KaCallableSymbol): String? = try {
        val firSymbol = symbol.javaClass.methods.firstOrNull { it.name == "getFirSymbol" }?.invoke(symbol)
        val fir = firSymbol?.javaClass?.methods?.firstOrNull { it.name == "getFir" }?.invoke(firSymbol)
        val cs = fir?.javaClass?.methods?.firstOrNull { it.name == "getContainerSource" }?.invoke(fir)
        val facade = cs?.javaClass?.methods?.firstOrNull { it.name == "getFacadeClassName" }?.invoke(cs)
        (facade?.javaClass?.methods?.firstOrNull { it.name == "getInternalName" }?.invoke(facade) as? String)
            ?.replace('/', '.')
    } catch (_: Throwable) {
        null
    }

    /**
     * [kotlinPackage]: where the callables are DECLARED, which a `@file:JvmPackageName` file does not share with its
     * facade: the stdlib's `AutoCloseable.use` is `kotlin.use` in `kotlin.jdk7.AutoCloseableKt`, and package
     * `kotlin.jdk7` holds no callables for K2 to list.
     */
    private fun KaSession.loadLibraryFacade(classId: ClassId?, kotlinPackage: FqName? = null): TypeInfo? {
        if (classId == null) return null
        val jvmFqn = classId.asFqNameString()
        infoByFqn.getType(jvmFqn, librarySourceSet)?.let { return it }
        val pkg = findPackage(kotlinPackage ?: classId.packageFqName) ?: return null
        val functions = pkg.packageScope.callables
            .filterIsInstance<KaNamedFunctionSymbol>()
            .filter { jvmFacadeClassId(it) == classId }
            .toList()
        // ⭐ and its PROPERTIES, as static getters: an extension property compiles to `getX(receiver)` on the
        // same facade, so a facade built from functions alone cannot resolve `x.lastIndex` or `c.java`.
        val properties = pkg.packageScope.callables
            .filterIsInstance<KaPropertySymbol>()
            .filter { jvmFacadeClassId(it) == classId }
            // a private top-level property has no getter, and its field (a private `const`, the stdlib's
            // `SequenceBuilderKt.State_Ready`) no reader outside its file
            .filter { it.visibility != KaSymbolVisibility.PRIVATE }
            .toList()
        if (functions.isEmpty() && properties.isEmpty()) return null
        val typeInfo = runtime.newTypeInfo(
            libraryCompilationUnit(classId.packageFqName.asString()), classId.shortClassName.asString())
        registerLibraryType(jvmFqn, typeInfo) // register before members (param types may cycle back)
        val builder = typeInfo.builder()
            .setTypeNature(runtime.typeNatureClass())
            .setParentClass(runtime.objectParameterizedType())
            .addTypeModifier(runtime.typeModifierPublic())
            .addTypeModifier(runtime.typeModifierFinal())
            .computeAccess() // now, not at the commit: a field's own computeAccess combines with it (a const field)
        val seen = mutableSetOf<String>() // erased overloads can collide on the same signature
        functions.map { convertLibraryMethod(typeInfo, it, static = true) }
            .forEach { if (seen.add(it.fullyQualifiedName())) builder.addMethod(it) }
        properties.mapNotNull { convertLibraryPropertyGetter(typeInfo, it) }
            .forEach { if (seen.add(it.fullyQualifiedName())) builder.addMethod(it) }
        // ...and a `var`'s static SETTER: `p.isAccessible = true` is `KCallablesJvm.setAccessible(p, true)` (Exposed's
        // References.kt, maddi#220), which a facade of getters alone cannot resolve
        properties.mapNotNull { convertLibraryPropertySetter(typeInfo, it) }
            .forEach { if (seen.add(it.fullyQualifiedName())) builder.addMethod(it) }
        properties.filter { it.receiverParameter == null && (it as? KaKotlinPropertySymbol)?.isConst == true }
            .forEach { builder.addField(convertLibraryConstField(typeInfo, it)) }
        builder.computeAccess().commit()
        return typeInfo
    }

    /**
     * The JVM name of a library property's getter: what `@get:JvmName` says (`KClass<T>.java` is `getJavaClass`),
     * else the bean name kotlinc derives (`getX`, `isX` for an `is`-property).
     */
    @OptIn(KaExperimentalApi::class) // javaGetterName
    internal fun KaSession.libraryGetterName(property: KaPropertySymbol): String =
        property.javaGetterName?.asString() ?: ("get" + property.name.asString().replaceFirstChar { it.uppercaseChar() })

    /**
     * A top-level extension property as the static getter kotlinc compiles it to: `val C.x: T` becomes
     * `getX(C): T` on the file facade. Null when the property has no extension receiver — a plain top-level
     * `val` is a field on the facade, which is a different shape and not this path's business.
     */
    private fun KaSession.convertLibraryPropertyGetter(owner: TypeInfo, property: KaPropertySymbol): MethodInfo? {
        val receiver = property.receiverParameter
        // a plain top-level `val` has a getter too (`getINDENT_SIZE_PROPERTY()`) -- unless it is a `const`, which
        // is read as the facade's static field (convertLibraryConstField)
        if (receiver == null && (property as? KaKotlinPropertySymbol)?.isConst == true) return null
        val method = runtime.newMethod(owner, libraryGetterName(property), runtime.methodTypeStaticMethod())
        val builder = method.builder()
        // a generic extension property (`val <T> List<T>.lastIndex`) is a generic static getter
        commitTypeParameters(property.typeParameters.mapIndexed { index, tp ->
            runtime.newTypeParameter(index, tp.name.asString(), method).also { builder.addTypeParameter(it) } to tp
        }, owner, method, property.origin)
        receiver?.let { builder.addParameter("\$receiver", mapType(it.returnType, owner, method)) }
        builder.setReturnType(mapType(property.returnType, owner, method))
            .setMethodBody(runtime.emptyBlock())
            .setMissingData(runtime.methodMissingMethodBody())
            .addMethodModifier(runtime.methodModifierPublic())
            .addMethodModifier(runtime.methodModifierStatic())
        builder.commitParameters().computeAccess().commit()
        return method
    }

    /**
     * A top-level library `var` (extension or not) as the static setter kotlinc compiles it to: `var C.x: T` becomes
     * `setX(C, T): void` on the file facade. Null for a `val`, and for a setter that is not public API.
     */
    @OptIn(KaExperimentalApi::class) // javaSetterName
    private fun KaSession.convertLibraryPropertySetter(owner: TypeInfo, property: KaPropertySymbol): MethodInfo? {
        if (property.isVal) return null
        val setter = property.setter ?: return null
        if (setter.visibility == KaSymbolVisibility.PRIVATE || setter.visibility == KaSymbolVisibility.INTERNAL) return null
        val name = property.javaSetterName?.asString() ?: ("set" + property.name.asString().replaceFirstChar { it.uppercaseChar() })
        val method = runtime.newMethod(owner, name, runtime.methodTypeStaticMethod())
        val builder = method.builder()
        commitTypeParameters(property.typeParameters.mapIndexed { index, tp ->
            runtime.newTypeParameter(index, tp.name.asString(), method).also { builder.addTypeParameter(it) } to tp
        }, owner, method, property.origin)
        property.receiverParameter?.let { builder.addParameter("\$receiver", mapType(it.returnType, owner, method)) }
        builder.addParameter("value", mapType(property.returnType, owner, method))
        builder.setReturnType(runtime.voidParameterizedType())
            .setMethodBody(runtime.emptyBlock())
            .setMissingData(runtime.methodMissingMethodBody())
            .addMethodModifier(runtime.methodModifierPublic())
            .addMethodModifier(runtime.methodModifierStatic())
        builder.commitParameters().computeAccess().commit()
        return method
    }

    /** A top-level library `const val` as the public static final field kotlinc compiles it to. */
    private fun KaSession.convertLibraryConstField(owner: TypeInfo, property: KaPropertySymbol): FieldInfo {
        val field = runtime.newFieldInfo(property.name.asString(), true, mapType(property.returnType, owner), owner)
        field.builder()
            .addFieldModifier(runtime.fieldModifierPublic())
            .addFieldModifier(runtime.fieldModifierStatic())
            .addFieldModifier(runtime.fieldModifierFinal())
            .setInitializer(runtime.newEmptyExpression())
            .computeAccess().commit()
        return field
    }

    /**
     * The JVM file-facade [ClassId] of a top-level *library* function — read from its FIR `containerSource`
     * (a `JvmPackagePartSource`, e.g. `kotlin/io/ConsoleKt`). A library symbol has no PSI, so this is the only
     * place the facade name lives. Reached reflectively: the Analysis API does not expose the FIR container
     * source in its stable surface, and a soft failure (null) simply skips the resolution.
     */
    private fun jvmFacadeClassId(symbol: KaCallableSymbol): ClassId? = try {
        val firSymbol = symbol.javaClass.methods.firstOrNull { it.name == "getFirSymbol" }?.invoke(symbol)
        val fir = firSymbol?.javaClass?.methods?.firstOrNull { it.name == "getFir" }?.invoke(firSymbol)
        val cs = fir?.javaClass?.methods?.firstOrNull { it.name == "getContainerSource" }?.invoke(fir)
        cs?.javaClass?.methods?.firstOrNull { it.name == "getClassId" }?.invoke(cs) as? ClassId
    } catch (_: Throwable) {
        null
    }

    /**
     * Load (and register) the library/JDK type for a resolved class [symbol] — e.g. `java.lang.System` behind a
     * `System.out` static access — deepening it from bytecode. Returns null if it can't be located. Mapped types
     * (`kotlin.String` → `java.lang.String`) load their Java symbol, matching the rest of the front-end.
     */
    internal fun KaSession.loadLibraryClass(symbol: KaNamedClassSymbol): TypeInfo? {
        val classId = symbol.classId ?: return null
        val jvmFqn = mapToJvmFqn(classId)
        infoByFqn.getType(jvmFqn, librarySourceSet)?.takeUnless { isJavaStub(it) }?.let { deepen(it); return it }
        // Shared-core delegation, exactly as in mapClassType: when a driver injected the Java front-end's
        // CompiledTypesManager, the library type may already have been built (and COMMITTED) from bytecode under
        // its own source set, which the registry lookup above — keyed by librarySourceSet — does not see.
        // Rebuilding it here then commits a second time: "Trying to overwrite final value". This path was
        // reachable only once the manager actually had contents; while its lazy loader was dead in Kotlin-only
        // runs it always missed, which is why a `Type.staticMember` access never tripped it before.
        compiledTypesManager?.type(jvmFqn, librarySourceSet)?.takeUnless { isJavaStub(it) }?.let {
            if (infoByFqn.getType(jvmFqn, librarySourceSet) == null) infoByFqn.put(jvmFqn, it, librarySourceSet)
            return it
        }
        // an explicit "load this whole type" request (a `Type.staticMember` access): load from a reset depth so
        // the type's own members AND their types load, not shells -- e.g. `System.out`'s PrintStream keeps its
        // `println` overloads, so `System.out.println(...)` resolves. (A deeper co-load still bottoms out.)
        val saved = memberDepth
        memberDepth = 0
        try {
            return if (jvmFqn != classId.asFqNameString())
                (findClass(ClassId.topLevel(FqName(jvmFqn))) as? KaNamedClassSymbol)?.let { loadLibraryType(it, jvmFqn) }
            else loadLibraryType(symbol, jvmFqn)
        } finally {
            memberDepth = saved
        }
    }

    private fun KaSession.loadLibraryType(symbol: KaNamedClassSymbol, jvmFqn: String): TypeInfo {
        infoByFqn.getType(jvmFqn, librarySourceSet)?.takeUnless { isJavaStub(it) }?.let { deepen(it); return it }
        val typeInfo = runtime.newTypeInfo(
            libraryCompilationUnit(jvmFqn.substringBeforeLast('.', "")),
            jvmFqn.substringAfterLast('.')
        )
        // register all type parameters first (so a bound can reference any of them, incl. itself), then the
        // type (cycles), then map bounds (which may load other types and cycle back)
        val cstTypeParameters = symbol.typeParameters.mapIndexed { i, tp ->
            runtime.newTypeParameter(i, tp.name.asString(), typeInfo)
                .also { typeInfo.builder().addOrSetTypeParameter(it) } to tp
        }
        registerLibraryType(jvmFqn, typeInfo) // register before loading bounds/supertypes (cycles)
        cstTypeParameters.forEach { (cstTp, tp) ->
            cstTp.builder()
                .setTypeBounds(tp.upperBounds.map { mapType(it, typeInfo) }.filterNot { it.isJavaLangObject })
                .setVariance(mapVariance(tp.variance))
                .commit()
        }

        val builder = typeInfo.builder()
        applyHierarchy(builder, typeInfo, symbol)
        builder.computeAccess()

        if (memberDepth < maxMemberDepth) {
            loadLibraryMembers(typeInfo, symbol)
            builder.commit()
        } else {
            shells[typeInfo] = symbol.createPointer()
        }
        return typeInfo
    }

    // Members, flattened: the full member scope (declared + inherited), so calls resolve to inherited
    // methods too (`equals`/`hashCode`/`toString` from Any, interface methods, …) -- the predefined
    // Object carries no such instance methods, so they must sit on each type. Bounded by depth so the
    // cascade terminates: types referenced beyond maxMemberDepth wait in [shells]. Depth 2 lets
    // a single chained call resolve (e.g. list.iterator().next() -- Iterator gets members too).
    // Not flattened: a function inherited unchanged from a supertype that has members of its own: the call binds
    // there, as it does on a class-file type ([inheritedFromLoadedSupertype], CodeLaser/maddi#218).
    private fun KaSession.loadLibraryMembers(typeInfo: TypeInfo, symbol: KaNamedClassSymbol) {
        val builder = typeInfo.builder()
        memberDepth++
        loadingMembers.add(typeInfo)
        try {
            // Static fields FIRST (`System.out`, `Integer.MAX_VALUE`, `Math.PI`, …): they live in the static
            // member scope as KaJavaFieldSymbols (not properties), and are commonly used as call receivers
            // (`System.out.println(...)`). Loading them before the methods means the field's own type
            // (PrintStream) loads WITH its members here, rather than being shelled first by some method's
            // transitive type at a deeper level -- so the chained call resolves.
            val seenFields = mutableSetOf<String>()
            symbol.staticMemberScope.declarations
                .filterIsInstance<KaJavaFieldSymbol>()
                .forEach { if (seenFields.add(it.name.asString())) builder.addField(convertLibraryStaticField(typeInfo, it)) }
            // an enum's constants, as the class file has them: `public static final` fields of the enum's own type.
            // K2 models them as enum entries, not fields, for a Java enum as well as a Kotlin one, so without this a
            // library enum built here had no constants at all -- `ElementType.FIELD` in an annotation argument lost
            // its pair, and in a body had nothing to resolve to. (A class-file-loaded type never took this path.)
            symbol.staticMemberScope.declarations
                .filterIsInstance<KaEnumEntrySymbol>()
                .forEach { if (seenFields.add(it.name.asString())) builder.addField(convertLibraryEnumEntry(typeInfo, it)) }
            // a Kotlin class's companion, as the class file has it: the `public static final Companion` field that a
            // class name used as a value reads (`ClassId.fromString(…)` is `ClassId.Companion.fromString(…)`); and an
            // `object`'s own `INSTANCE` (`Charsets` as a value)
            symbol.companionObject?.let { companion ->
                val companionType = loadLibraryClass(companion) ?: return@let
                if (seenFields.add(companion.name.asString())) {
                    builder.addField(convertLibrarySingletonField(typeInfo, companion.name.asString(), companionType))
                }
                // ...and the companion's `const val`s and `@JvmField`s, which kotlinc makes static fields of THIS
                // class: `LanguageVersion.LATEST_STABLE`, `JvmTarget.DEFAULT`. The companion has no field for them
                companion.declaredMemberScope.declarations.filterIsInstance<KaPropertySymbol>().filter { isFieldSurface(it) }
                    .forEach { if (seenFields.add(it.name.asString())) builder.addField(convertLibraryStaticProperty(typeInfo, it)) }
            }
            if (symbol.classKind == KaClassKind.OBJECT && seenFields.add("INSTANCE")) {
                builder.addField(convertLibrarySingletonField(typeInfo, "INSTANCE", typeInfo))
            }
            // dedup by FQN: flattened overloads can erase to the same signature (e.g. printStackTrace
            // (PrintStream)/(PrintWriter) both map to Object on a shell), which the type map rejects
            val seen = mutableSetOf<String>()
            symbol.memberScope.declarations
                .filterIsInstance<KaNamedFunctionSymbol>()
                .filterNot { inheritedFromLoadedSupertype(symbol, it) }
                .map { convertLibraryMethod(typeInfo, it) }
                .forEach { if (seen.add(it.fullyQualifiedName())) builder.addMethod(it) }
            // a Java class's STATIC methods live in the static member scope, not the member scope: without them a
            // library type built here had none (`Reflection.getOrCreateKotlinClass`, which `X::class` compiles to)
            symbol.staticMemberScope.declarations
                .filterIsInstance<KaNamedFunctionSymbol>()
                .filter { it.isStatic }
                .map { convertLibraryMethod(typeInfo, it, static = true) }
                .forEach { if (seen.add(it.fullyQualifiedName())) builder.addMethod(it) }
            // a KOTLIN enum's `entries` is a static property in K2, and a static `getEntries()` in the class file
            if (symbol.classKind == KaClassKind.ENUM_CLASS && symbol.origin == KaSymbolOrigin.LIBRARY) {
                enumEntriesGetter(typeInfo)?.let { if (seen.add(it.fullyQualifiedName())) builder.addMethod(it) }
            }
            // ⛔ a Java class's INSTANCE fields: AbstractList.modCount, AssertJ's AbstractAssert.actual. They sit in
            // the member scope as KaJavaFieldSymbols, next to the functions, and only the static scope's were read:
            // a Kotlin subclass reading `modCount` got a placeholder in every spelling
            symbol.memberScope.declarations
                .filterIsInstance<KaJavaFieldSymbol>()
                .forEach { if (seenFields.add(it.name.asString())) builder.addField(convertLibraryInstanceField(typeInfo, it)) }
            // properties -> fields, so `obj.size`/`obj.length` resolve (the body resolver reads a
            // property access as a field access, like a source type's backing field)
            // ⚠ a companion's `const`/`@JvmField` is not here: it is a static field of the outer class (above); an
            // object's is a static field of the object itself
            symbol.memberScope.declarations
                .filterIsInstance<KaPropertySymbol>()
                .filter { symbol.classKind != KaClassKind.COMPANION_OBJECT || !isFieldSurface(it) }
                .forEach {
                    if (seenFields.add(it.name.asString())) builder.addField(
                        if (symbol.classKind == KaClassKind.OBJECT && isFieldSurface(it)) convertLibraryStaticProperty(typeInfo, it)
                        else convertLibraryField(typeInfo, it))
                }
            // constructors (declared; not inherited) so `Foo(...)` resolves the called constructor
            val seenCtors = mutableSetOf<String>()
            symbol.declaredMemberScope.declarations
                .filterIsInstance<KaConstructorSymbol>()
                .map { convertLibraryConstructor(typeInfo, it) }
                .forEach { if (seenCtors.add(it.fullyQualifiedName())) builder.addConstructor(it) }
        } finally {
            memberDepth--
            loadingMembers.remove(typeInfo)
        }
    }

    /**
     * Whether [function], in [symbol]'s member scope, is inherited unchanged from a supertype that carries its own
     * members, so that a call through [symbol] must bind to that supertype's method, as it does when the type is read
     * from its class file. A copy owned by [symbol] took the call and left the supertype's contracts behind:
     * `Json.Default.encodeToString(..)` missed `Json.encodeToString`'s (CodeLaser/maddi#218).
     *
     * The copy stays (false) when no such supertype can be relied on:
     * - an intersection override, which two supertypes declare: one callee would be a guess;
     * - a member of a MAPPED type (`kotlin.Any`, the collections, `CharSequence`): its JVM type has other members
     *   (`java.lang.Object` is predefined without `equals`, `CharSequence.get` is `charAt`), so the copy is the one
     *   that resolves;
     * - a supertype not registered yet, or a [shells] one, memberless until something deepens it.
     */
    private fun KaSession.inheritedFromLoadedSupertype(symbol: KaNamedClassSymbol, function: KaNamedFunctionSymbol): Boolean {
        if (function.origin == KaSymbolOrigin.INTERSECTION_OVERRIDE) return false
        val declaring = function.fakeOverrideOriginal.callableId?.classId ?: return false
        if (declaring == symbol.classId) return false
        val jvmFqn = mapToJvmFqn(declaring)
        if (jvmFqn != declaring.asFqNameString()) return false
        val declaringType = infoByFqn.getType(jvmFqn, librarySourceSet)
            ?: compiledTypesManager?.typeIfLoaded(jvmFqn, librarySourceSet)
            ?: return false
        return declaringType !in shells
    }

    /**
     * The static `getEntries(): EnumEntries<E>` kotlinc gives every Kotlin enum (1.9+), which `E.entries` compiles
     * to. Signature only, like `EnumSynthetics`' `values()`. Null when the stdlib's `kotlin.enums.EnumEntries` is not
     * on the class path. A JAVA enum has no such method (`JavaEnum.entries` goes through a synthetic mapping class).
     */
    internal fun KaSession.enumEntriesGetter(enumType: TypeInfo): MethodInfo? {
        val entries = (findClass(ENUM_ENTRIES) as? KaNamedClassSymbol)?.let { loadLibraryClass(it) } ?: return null
        val getter = runtime.newMethod(enumType, "getEntries", runtime.methodTypeStaticMethod())
        getter.builder()
            .setSource(runtime.noSource())
            .setSynthetic(true)
            .setAccess(runtime.accessPublic())
            .addMethodModifier(runtime.methodModifierPublic())
            .addMethodModifier(runtime.methodModifierStatic())
            .setReturnType(runtime.newParameterizedType(entries, listOf(enumType.asParameterizedType())))
            .setMethodBody(runtime.emptyBlock())
            .setMissingData(runtime.methodMissingMethodBody())
            .commitParameters()
            .commit()
        return getter
    }

    /**
     * A `suspend` function as kotlinc compiles it: a trailing `$completion: Continuation<R>` parameter (after the
     * value parameters, before a `$default`'s masks), and `Object` as the return type -- the value, or the
     * COROUTINE_SUSPENDED marker. A class-file type already has that shape (`SequenceScope.yield(Object,
     * Continuation)`); a type built here did not, so the two models of one function disagreed, and detekt's
     * `yield(x)` inside `sequence { }` resolved against the class file's 2-parameter method and found nothing.
     * Adds the parameter to [builder] and returns the JVM return type; null (nothing added) without the stdlib.
     */
    internal fun KaSession.continuationParameter(builder: MethodInfo.Builder, returnType: ParameterizedType): ParameterizedType? {
        val continuation = continuationType(returnType) ?: return null
        builder.addParameter("\$completion", continuation)
        return runtime.objectParameterizedType()
    }

    /** A suspend function type in its JVM shape: `Function{N+1}<[receiver,] P…, Continuation<R>, Object>`. */
    private fun KaSession.suspendFunctionType(type: KaFunctionType, owner: TypeInfo, method: MethodInfo?): ParameterizedType? {
        val parameters = listOfNotNull(type.receiverType) + type.parameterTypes
        val functionN = (findClass(org.jetbrains.kotlin.name.ClassId.fromString("kotlin/jvm/functions/Function${parameters.size + 1}"))
            as? KaNamedClassSymbol)?.let { loadLibraryClass(it) } ?: return null
        val continuation = continuationType(mapReturnType(type.returnType, owner, method)) ?: return null
        val arguments = parameters.map { mapType(it, owner, method).ensureBoxed(runtime) } + continuation + runtime.objectParameterizedType()
        return runtime.newParameterizedType(functionN, arguments)
    }

    /**
     * A callable reference's type, `KFunction1<A, R>`, in its JVM shape `Function1<A, R>` (#92). `KFunctionN` is
     * compiler-synthesized: it has no class file, so as a class type it degraded to `kotlin.reflect.KFunction` with
     * N+1 arguments, not a functional interface, and the link engine lost the reference's functional-interface
     * path. On the JVM the reference is a `FunctionReferenceImpl` implementing `FunctionN`; a `KSuspendFunctionN`
     * takes the suspend shape. Null (map as before) without the stdlib or for a non-reflect type.
     */
    internal fun KaSession.reflectFunctionType(type: KaFunctionType, owner: TypeInfo, method: MethodInfo?): ParameterizedType? {
        if (!type.isReflectType) return null
        if (type.isSuspend) return suspendFunctionType(type, owner, method)
        val parameters = listOfNotNull(type.receiverType) + type.parameterTypes
        val functionN = (findClass(org.jetbrains.kotlin.name.ClassId.fromString("kotlin/jvm/functions/Function${parameters.size}"))
            as? KaNamedClassSymbol)?.let { loadLibraryClass(it) } ?: return null
        val arguments = (parameters + type.returnType).map { argument ->
            val mapped = mapType(argument, owner, method)
            // as in [parameterize]: boxed, and Unit is kotlin.Unit as a type argument
            if (mapped.isPrimitiveExcludingVoid) mapped.ensureBoxed(runtime)
            else if (mapped.isVoid) unitType() ?: mapped
            else mapped
        }
        return runtime.newParameterizedType(functionN, arguments)
    }

    /** `kotlin.Unit` as a class type; null when the stdlib is not on the class path. */
    internal fun KaSession.unitType(): ParameterizedType? =
        (findClass(org.jetbrains.kotlin.name.ClassId.fromString("kotlin/Unit")) as? KaNamedClassSymbol)
            ?.let { loadLibraryClass(it) }?.asSimpleParameterizedType()

    /** `kotlin.coroutines.Continuation<R>` (R boxed); null when the stdlib is not on the class path. */
    internal fun KaSession.continuationType(result: ParameterizedType): ParameterizedType? {
        val continuation = (findClass(CONTINUATION) as? KaNamedClassSymbol)?.let { loadLibraryClass(it) } ?: return null
        val argument = if (result == runtime.voidParameterizedType()) runtime.objectParameterizedType() else result.ensureBoxed(runtime)
        return runtime.newParameterizedType(continuation, listOf(argument))
    }

    /**
     * Commit a library function's own type parameters, all created before: a bound may name a sibling.
     *
     * A KOTLIN function's have their bounds, as in the class file: `onEach`'s `C : Iterable<T>` is what says that the
     * receiver holds the `T`s its lambda is handed (#276).
     *
     * ⚠ A JAVA method's stay UNBOUNDED, deliberately: such a bound loads its type from the members of the core JDK
     * types, past maxMemberDepth, as a shell; commitShells then freezes it memberless at the end of the scan, and the
     * next scan finds it committed and cannot deepen it -- measured: TypeResolutionTest's `java.io.File` lost every
     * member. Only a parse without the Java front end builds Java types here; class files give them their bounds.
     */
    private fun KaSession.commitTypeParameters(typeParameters: List<Pair<TypeParameter, KaTypeParameterSymbol>>,
                                               owner: TypeInfo, method: MethodInfo, origin: KaSymbolOrigin) {
        val java = origin == KaSymbolOrigin.JAVA_LIBRARY || origin == KaSymbolOrigin.JAVA_SOURCE
        typeParameters.forEach { (cstTp, tp) ->
            val bounds = if (java) listOf()
                         else tp.upperBounds.map { mapType(it, owner, method) }.filterNot { it.isJavaLangObject }
            cstTp.builder().setTypeBounds(bounds).setVariance(mapVariance(tp.variance)).commit()
        }
    }

    /** A library method: signature only (params + return type), no body (the analogue of a class-file method). */
    private fun KaSession.convertLibraryMethod(owner: TypeInfo, function: KaNamedFunctionSymbol,
                                               static: Boolean = false): MethodInfo {
        val methodType = if (static) runtime.methodTypeStaticMethod() else runtime.methodTypeMethod()
        // ⛔ THE JVM NAME, as the class file has it: the stdlib renames overloads that erase alike (`sum` over an
        // Iterable<Int> is `sumOfInt`, over an Iterable<Long> `sumOfLong`), and under the Kotlin name all seven were
        // one signature, `seen` kept the first (Byte), and a contract keyed on `sumOfInt` matched nothing (#15)
        val method = runtime.newMethod(owner, jvmNameOf(function) ?: function.name.asString(), methodType)
        val builder = method.builder()
        // ⛔ THE METHOD'S OWN TYPE PARAMETERS, as the class file's Signature attribute has them. Without them a bare
        // `T` found no binder and fell to Object: `listOf(vararg T)` was `listOf(Object[])` returning List<Object>,
        // every stdlib call site lost its generics, and a contract naming `T[]` -- listOf, setOf, mutableListOf,
        // arrayListOf, toMap(.., M), ... -- matched no method and was skipped with a WARN (the kotlin archive's
        // collection factories never applied). Created first, bounds after: a bound may name a sibling.
        val cstTypeParameters = function.typeParameters.mapIndexed { index, tp ->
            runtime.newTypeParameter(index, tp.name.asString(), method)
                .also { builder.addTypeParameter(it) } to tp
        }
        commitTypeParameters(cstTypeParameters, owner, method, function.origin)
        // an extension's receiver is its first JVM parameter, named as KotlinScan names a source extension's
        function.receiverParameter?.let { builder.addParameter("\$receiver", mapType(it.returnType, owner, method)) }
        function.valueParameters.forEach { p ->
            // ⛔ A VARARG'S K2 returnType IS THE ELEMENT TYPE; the JVM parameter is an array of it. Without this
            // `mapOf(vararg Pair)` is modelled as `mapOf(Pair)` -- the signature of the OTHER, single-pair overload,
            // so the two collide and `seen` drops one of them (KotlinScan.convertMethodSignature does the same).
            val elementType = mapType(p.returnType, owner, method)
            val parameterType = if (p.isVararg) elementType.copyWithArrays(elementType.arrays() + 1) else elementType
            builder.addParameter(p.name.asString(), parameterType).builder().setVarArgs(p.isVararg)
        }
        val returnType = mapReturnType(function.returnType, owner, method)
        // a suspend function's JVM shape, as the class file has it: see continuationParameter
        val suspendReturn = if (function.isSuspend) continuationParameter(builder, returnType) else null
        builder
            .setReturnType(suspendReturn ?: returnType)
            .setMethodBody(runtime.emptyBlock())
            .setMissingData(runtime.methodMissingMethodBody()) // no body available (like a class-file method)
        declaredExceptions(function).forEach { builder.addExceptionType(it) }
        addMethodModifiers(builder, function)
        if (static) builder.addMethodModifier(runtime.methodModifierStatic())
        builder.commitParameters().computeAccess().commit()
        return method
    }

    /**
     * Populate the predefined `java.lang.Object` with its real members (`equals`/`hashCode`/`toString`/…),
     * once, so source types walking up the hierarchy resolve inherited-from-Object calls. Mirrors the
     * openjdk front-end's bootstrap (ScanCompilationUnits loads Object with LOAD_MEMBERS). No-op if Object
     * is already inspected (openjdk ran first, or we already did this) or isn't on the classpath.
     */
    internal fun KaSession.bootstrapObject() {
        val objectType = runtime.objectTypeInfo()
        if (objectType.hasBeenInspected()) return
        val symbol = findClass(ClassId.topLevel(FqName("java.lang.Object"))) as? KaNamedClassSymbol ?: return
        val builder = objectType.builder()
        val seen = mutableSetOf<String>()
        symbol.declaredMemberScope.declarations
            .filterIsInstance<KaNamedFunctionSymbol>()
            .map { convertLibraryMethod(objectType, it) }
            .forEach { if (seen.add(it.fullyQualifiedName())) builder.addMethod(it) }
        symbol.declaredMemberScope.declarations
            .filterIsInstance<KaConstructorSymbol>()
            .forEach { builder.addConstructor(convertLibraryConstructor(objectType, it)) }
        builder.commit()
    }

    /**
     * Populate the predefined `java.lang.String` with its real members (`charAt`/`length`/`substring`/…), once.
     * `kotlin.String` maps to the predefined String shell, which otherwise carries no methods — so calls on a
     * String (including `s[i]`, whose indexed-get intrinsic maps to `charAt`) would not resolve. Mirrors
     * [bootstrapObject]; no-op if String is already inspected or isn't on the classpath.
     */
    internal fun KaSession.bootstrapString() {
        val stringType = runtime.stringTypeInfo()
        if (stringType.hasBeenInspected()) return
        val symbol = findClass(ClassId.topLevel(FqName("java.lang.String"))) as? KaNamedClassSymbol ?: return
        val builder = stringType.builder()
        val seen = mutableSetOf<String>()
        symbol.declaredMemberScope.declarations
            .filterIsInstance<KaNamedFunctionSymbol>()
            .map { convertLibraryMethod(stringType, it) }
            .forEach { if (seen.add(it.fullyQualifiedName())) builder.addMethod(it) }
        symbol.declaredMemberScope.declarations
            .filterIsInstance<KaConstructorSymbol>()
            .forEach { builder.addConstructor(convertLibraryConstructor(stringType, it)) }
        // ⛔ STATIC members: `String.format(…)`, `String.valueOf(…)`, `String.join(…)` live in their own
        // scope, which this bootstrap never read.
        //
        // ⚠ Its PROPERTIES are deliberately NOT turned into fields here, and the measurement is why.
        // `loadLibraryMembers` does that for every other library type, so doing it looked like the missing
        // half — but this bootstrap only runs when nothing has inspected `java.lang.String` yet, i.e. in a
        // Kotlin-only parse with no JDK. Every real run loads the JDK, where `length` is a METHOD and
        // `s.length` resolves through `resolveAccessor` as `length()` — which is why the corpora show ZERO
        // `k2-unresolved-access:length`. Adding a field made the FIXTURE path model a property read that the
        // real path models as a call, and a ported prepwork test caught it: `java.lang.String.length#s`
        // appeared in a VariableData its Java original does not have.
        val seenFields = mutableSetOf<String>()
        symbol.staticMemberScope.declarations
            .filterIsInstance<KaNamedFunctionSymbol>()
            .map { convertLibraryMethod(stringType, it, static = true) }
            .forEach { if (seen.add(it.fullyQualifiedName())) builder.addMethod(it) }
        symbol.staticMemberScope.declarations
            .filterIsInstance<KaJavaFieldSymbol>()
            .forEach { if (seenFields.add(it.name.asString())) builder.addField(convertLibraryStaticField(stringType, it)) }
        builder.commit()
    }

    /** A library constructor: signature only (params), no body (like a class-file constructor). */
    private fun KaSession.convertLibraryConstructor(owner: TypeInfo, ctor: KaConstructorSymbol): MethodInfo {
        val constructor = runtime.newConstructor(owner, runtime.methodTypeConstructor())
        val builder = constructor.builder()
        ctor.valueParameters.forEach { p -> builder.addParameter(p.name.asString(), mapType(p.returnType, owner)) }
        builder.setReturnType(runtime.parameterizedTypeReturnTypeOfConstructor())
            .setMethodBody(runtime.emptyBlock())
            .setMissingData(runtime.methodMissingMethodBody())
        declaredExceptions(ctor).forEach { builder.addExceptionType(it) }
        visibilityMethodModifier(ctor)?.let { builder.addMethodModifier(it) }
        builder.commitParameters().computeAccess().commit()
        return constructor
    }

    /**
     * The checked exceptions a library method or constructor declares. A Kotlin symbol has no `throws` of its own --
     * Kotlin has no checked exceptions -- so they come from the PSI of the class file, which is what javac reads too.
     * Without them a Java stub calling such a constructor through `super(...)` does not compile: javalin's
     * `LeveledBrotli4jStream` extends brotli4j's `BrotliOutputStream(OutputStream, Encoder.Parameters)`, which throws
     * IOException. (The Java front end reads them from the symbol; a type this front end loads had none.)
     */
    private fun KaSession.declaredExceptions(symbol: KaFunctionSymbol): List<ParameterizedType> {
        val throwsList = (symbol.psi as? PsiMethod)?.throwsList ?: return listOf()
        return throwsList.referencedTypes.mapNotNull { type ->
            val fqn = type.resolve()?.qualifiedName ?: return@mapNotNull null
            // by name only: an exception type is named in a `throws`, never called through, and loading it here
            // would decide the members of whatever it reaches first (see [shells])
            (infoByFqn.getType(fqn, librarySourceSet) ?: symbolScanner.getOrLoad(fqn, 0))?.asParameterizedType()
        }
    }

    /** A Java static field (`java.lang.System.out`, `Integer.MAX_VALUE`) -> a static field on [owner], as visible as declared. */
    private fun KaSession.convertLibraryStaticField(owner: TypeInfo, field: KaJavaFieldSymbol): FieldInfo {
        val fieldInfo = runtime.newFieldInfo(field.name.asString(), true, mapType(field.returnType, owner), owner)
        val builder = fieldInfo.builder()
            .addFieldModifier(runtime.fieldModifierStatic())
            .setInitializer(runtime.newEmptyExpression())
        visibilityFieldModifier(field)?.let { builder.addFieldModifier(it) }
        if (field.isVal) builder.addFieldModifier(runtime.fieldModifierFinal()) // final field (`out`, `MAX_VALUE`)
        builder.computeAccess().commit()
        return fieldInfo
    }

    private fun convertLibrarySingletonField(owner: TypeInfo, name: String, companion: TypeInfo): FieldInfo {
        val fieldInfo = runtime.newFieldInfo(name, true, companion.asParameterizedType(), owner)
        fieldInfo.builder()
            .addFieldModifier(runtime.fieldModifierPublic())
            .addFieldModifier(runtime.fieldModifierStatic())
            .addFieldModifier(runtime.fieldModifierFinal())
            .setInitializer(runtime.newEmptyExpression())
            .computeAccess().commit()
        return fieldInfo
    }

    private fun convertLibraryEnumEntry(owner: TypeInfo, entry: KaEnumEntrySymbol): FieldInfo {
        val fieldInfo = runtime.newFieldInfo(entry.name.asString(), true, owner.asParameterizedType(), owner)
        fieldInfo.builder()
            .addFieldModifier(runtime.fieldModifierPublic())
            .addFieldModifier(runtime.fieldModifierStatic())
            .addFieldModifier(runtime.fieldModifierFinal())
            .setInitializer(runtime.newEmptyExpression())
            .computeAccess().commit()
        return fieldInfo
    }

    /** A Java instance field (`AbstractList.modCount`) -> a field on [owner], as visible as declared. */
    private fun KaSession.convertLibraryInstanceField(owner: TypeInfo, field: KaJavaFieldSymbol): FieldInfo {
        val fieldInfo = runtime.newFieldInfo(field.name.asString(), false, mapType(field.returnType, owner), owner)
        val builder = fieldInfo.builder().setInitializer(runtime.newEmptyExpression())
        visibilityFieldModifier(field)?.let { builder.addFieldModifier(it) }
        if (field.isVal) builder.addFieldModifier(runtime.fieldModifierFinal())
        builder.computeAccess().commit()
        return fieldInfo
    }

    /** A library property -> a field on the type (signature only); the body resolver reads `obj.x` as field access. */
    /** A `const val` or a `@JvmField`: the JVM surface is the field itself, static when declared in an object. */
    private fun isFieldSurface(property: KaPropertySymbol): Boolean =
        (property as? KaKotlinPropertySymbol)?.isConst == true
                || property.backingFieldSymbol?.annotations?.contains(JVM_FIELD_ANNOTATION) == true
                || property.annotations.contains(JVM_FIELD_ANNOTATION)

    /** A companion's or object's `const val`/`@JvmField` -> a static field on [owner]; final unless a `var`. */
    private fun KaSession.convertLibraryStaticProperty(owner: TypeInfo, property: KaPropertySymbol): FieldInfo {
        val field = runtime.newFieldInfo(property.name.asString(), true, mapType(property.returnType, owner), owner)
        val builder = field.builder().setInitializer(runtime.newEmptyExpression())
        visibilityFieldModifier(property)?.let { builder.addFieldModifier(it) }
        builder.addFieldModifier(runtime.fieldModifierStatic())
        if (property.setter == null) builder.addFieldModifier(runtime.fieldModifierFinal())
        builder.computeAccess().commit()
        return field
    }

    private fun KaSession.convertLibraryField(owner: TypeInfo, property: KaPropertySymbol): FieldInfo {
        val field = runtime.newFieldInfo(property.name.asString(), false, mapType(property.returnType, owner), owner)
        val builder = field.builder()
            .setInitializer(runtime.newEmptyExpression())
        visibilityFieldModifier(property)?.let { builder.addFieldModifier(it) }
        if (property.setter == null) builder.addFieldModifier(runtime.fieldModifierFinal()) // read-only (val)
        builder.computeAccess().commit()
        return field
    }

    /** Set type nature and supertypes (parent class + interfaces) from the resolved class symbol. */
    /**
     * Sets [owner]'s supertypes, modality and visibility on [builder]. Returns each supertype set, by its class: the
     * very instances the type will hold, which its declaration's source keys the written supertypes by (identity).
     */
    internal fun KaSession.applyHierarchy(builder: TypeInfo.Builder, owner: TypeInfo,
                                          classSymbol: KaClassSymbol): Map<TypeInfo, ParameterizedType> {
        var parentClass: ParameterizedType? = null
        val set = HashMap<TypeInfo, ParameterizedType>()
        classSymbol.superTypes.forEach { superType ->
            val pt = mapType(superType, owner)
            if (pt.isJavaLangObject) return@forEach // implicit Any/Object supertype
            pt.typeInfo()?.let { set[it] = pt }
            val superKind = (superType as? KaClassType)?.symbol?.let { (it as? KaClassSymbol)?.classKind }
            if (superKind == KaClassKind.INTERFACE) builder.addInterfaceImplemented(pt) else parentClass = pt
        }
        builder.setTypeNature(natureFor(classSymbol.classKind))
            .setParentClass(parentClass ?: runtime.objectParameterizedType())
        // a class nested in another is static on the JVM unless it is `inner`: without the modifier every Kotlin
        // nested class was an inner class of the CST (TypeInfo.isInnerClass), capturing an enclosing instance it
        // does not have. A local class is not nested in a type, and an interface/enum is static by nature.
        // ⛔ AN `object` IS A CLASS OF THE CST (natureFor), so it needs the modifier as much: without it every nested
        // `object` and `data object` read as an inner class, and diagnose.sarif told detekt to drop an `inner` that
        // `data object Ok` never had.
        if (owner.compilationUnitOrEnclosingType().isRight && classSymbol.classKind in STATIC_WHEN_NESTED
            && (classSymbol as? KaNamedClassSymbol)?.isInner != true && classSymbol.classId != null) { // a local class: no ClassId
            builder.addTypeModifier(runtime.typeModifierStatic())
        }
        when (classSymbol.modality) {
            KaSymbolModality.ABSTRACT -> builder.addTypeModifier(runtime.typeModifierAbstract())
            KaSymbolModality.SEALED -> builder.addTypeModifier(runtime.typeModifierSealed())
            KaSymbolModality.FINAL -> builder.addTypeModifier(runtime.typeModifierFinal())
            else -> {} // OPEN
        }
        // visibility as a modifier; the *eventual* access is computed (computeAccess) from it + the enclosing type
        when (classSymbol.visibility) {
            KaSymbolVisibility.PRIVATE -> builder.addTypeModifier(runtime.typeModifierPrivate())
            // Java's `protected` (package access too) is its own value, PACKAGE_PROTECTED; see [visibilityMethodModifier]
            KaSymbolVisibility.PROTECTED, KaSymbolVisibility.PACKAGE_PROTECTED ->
                builder.addTypeModifier(runtime.typeModifierProtected())
            KaSymbolVisibility.INTERNAL -> builder.addTypeModifier(runtime.typeModifierInternal()) // Kotlin module visibility
            KaSymbolVisibility.PUBLIC -> builder.addTypeModifier(runtime.typeModifierPublic())
            else -> {}
        }
        return set
    }

    private fun natureFor(kind: KaClassKind): TypeNature = when (kind) {
        KaClassKind.INTERFACE -> runtime.typeNatureInterface()
        KaClassKind.ANNOTATION_CLASS -> runtime.typeNatureAnnotation()
        KaClassKind.ENUM_CLASS -> runtime.typeNatureEnum()
        else -> runtime.typeNatureClass()
    }

    /**
     * The visibility of a symbol as a modifier; null for a Java package-private one (PACKAGE_PRIVATE), which the
     * CST writes as no modifier at all.
     *
     * ⛔ A JAVA `protected` IS NOT `PROTECTED`. K2 gives it PACKAGE_PROTECTED, protected plus package access, and
     * until 2026-09-24 that fell through to null: every protected member of a library class loaded here came out
     * PACKAGE -- AssertJ's `AbstractAssert.failureWithActualExpected` among them, which a refactoring's access
     * check then saw as merely package-private.
     */
    internal fun visibilityMethodModifier(symbol: KaDeclarationSymbol): MethodModifier? = when (symbol.visibility) {
        KaSymbolVisibility.PRIVATE -> runtime.methodModifierPrivate()
        KaSymbolVisibility.PROTECTED, KaSymbolVisibility.PACKAGE_PROTECTED -> runtime.methodModifierProtected()
        KaSymbolVisibility.INTERNAL -> runtime.methodModifierInternal() // Kotlin module visibility
        KaSymbolVisibility.PUBLIC -> runtime.methodModifierPublic()
        else -> null
    }

    /** As [visibilityMethodModifier], for a field. */
    internal fun visibilityFieldModifier(symbol: KaDeclarationSymbol): FieldModifier? = when (symbol.visibility) {
        KaSymbolVisibility.PRIVATE -> runtime.fieldModifierPrivate()
        KaSymbolVisibility.PROTECTED, KaSymbolVisibility.PACKAGE_PROTECTED -> runtime.fieldModifierProtected()
        KaSymbolVisibility.INTERNAL -> runtime.fieldModifierInternal()
        KaSymbolVisibility.PUBLIC -> runtime.fieldModifierPublic()
        else -> null
    }

    internal fun addMethodModifiers(builder: MethodInfo.Builder, symbol: KaDeclarationSymbol) {
        visibilityMethodModifier(symbol)?.let { builder.addMethodModifier(it) }
        when (symbol.modality) {
            KaSymbolModality.ABSTRACT -> builder.addMethodModifier(runtime.methodModifierAbstract())
            KaSymbolModality.FINAL -> builder.addMethodModifier(runtime.methodModifierFinal())
            else -> {} // OPEN -> no modifier (overridable is the JVM default)
        }
    }

    /** Kotlin's mapped types (List, String, Any, …) -> their JVM FQN; everything else keeps its own FQN. */
    private fun mapToJvmFqn(classId: ClassId): String {
        val mapped = JavaToKotlinClassMap.mapKotlinToJava(classId.asSingleFqName().toUnsafe())
        return mapped?.asSingleFqName()?.asString() ?: classId.asFqNameString()
    }

    /** Kotlin declaration-site variance (`out`/`in`) -> CST [Variance]. */
    internal fun mapVariance(variance: KotlinVariance): Variance = when (variance) {
        KotlinVariance.OUT_VARIANCE -> Variance.COVARIANT
        KotlinVariance.IN_VARIANCE -> Variance.CONTRAVARIANT
        KotlinVariance.INVARIANT -> Variance.INVARIANT
    }
}

/** The class kinds a nested declaration of is a static nested class on the JVM, unless `inner`. */
private val STATIC_WHEN_NESTED = setOf(KaClassKind.CLASS, KaClassKind.OBJECT, KaClassKind.COMPANION_OBJECT)
private val JVM_FIELD_ANNOTATION = ClassId.fromString("kotlin/jvm/JvmField")
