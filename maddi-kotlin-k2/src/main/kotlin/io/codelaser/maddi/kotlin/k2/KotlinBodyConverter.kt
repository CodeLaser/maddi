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
import io.codelaser.maddi.kotlin.api.K2_PLACEHOLDER_PREFIX
import io.codelaser.maddi.cst.api.element.CompilationUnit
import io.codelaser.maddi.cst.api.element.DetailedSources
import io.codelaser.maddi.cst.api.element.RecordPattern
import io.codelaser.maddi.cst.api.element.Source
import io.codelaser.maddi.cst.api.element.SourceSet
import io.codelaser.maddi.cst.api.expression.EmptyExpression
import io.codelaser.maddi.cst.api.expression.Expression
import io.codelaser.maddi.cst.api.expression.NullConstant
import io.codelaser.maddi.cst.api.expression.ConstructorCall
import io.codelaser.maddi.cst.api.expression.Lambda
import io.codelaser.maddi.cst.api.expression.MethodCall
import io.codelaser.maddi.cst.api.expression.VariableExpression
import io.codelaser.maddi.cst.api.expression.MethodReference
import io.codelaser.maddi.cst.api.variable.This
import io.codelaser.maddi.cst.api.info.FieldInfo
import io.codelaser.maddi.cst.api.info.MethodInfo
import io.codelaser.maddi.cst.api.info.MethodModifier
import io.codelaser.maddi.cst.api.info.ParameterInfo
import io.codelaser.maddi.cst.api.info.TypeInfo
import io.codelaser.maddi.cst.api.info.Variance
import io.codelaser.maddi.cst.api.runtime.Runtime
import io.codelaser.maddi.cst.api.statement.Block
import io.codelaser.maddi.cst.api.translate.TranslationMap
import io.codelaser.maddi.cst.api.statement.ExpressionAsStatement
import io.codelaser.maddi.cst.api.statement.IfElseStatement
import io.codelaser.maddi.cst.api.statement.ReturnStatement
import io.codelaser.maddi.cst.api.statement.Statement
import io.codelaser.maddi.cst.api.statement.SwitchEntry
import io.codelaser.maddi.cst.api.statement.ThrowStatement
import io.codelaser.maddi.cst.api.statement.TryStatement
import io.codelaser.maddi.cst.api.statement.YieldStatement
import io.codelaser.maddi.cst.api.variable.FieldReference
import io.codelaser.maddi.cst.api.variable.LocalVariable
import io.codelaser.maddi.cst.api.variable.Variable
import io.codelaser.maddi.cst.api.type.NullableState
import io.codelaser.maddi.cst.api.type.ParameterizedType
import io.codelaser.maddi.cst.api.expression.TypeExpression
import io.codelaser.maddi.cst.api.type.TypeNature
import io.codelaser.maddi.inspection.resource.InfoByFqn
import com.intellij.psi.PsiElement
import org.jetbrains.kotlin.analysis.api.KaExperimentalApi
import org.jetbrains.kotlin.analysis.api.KaSession
import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.components.allOverriddenSymbols
import org.jetbrains.kotlin.analysis.api.components.fakeOverrideOriginal
import org.jetbrains.kotlin.analysis.api.components.resolveSymbol
import org.jetbrains.kotlin.analysis.api.standalone.buildStandaloneAnalysisAPISession
import org.jetbrains.kotlin.analysis.api.resolution.KaImplicitReceiverValue
import org.jetbrains.kotlin.analysis.api.resolution.KaReceiverValue
import org.jetbrains.kotlin.analysis.api.resolution.successfulCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.KaSmartCastedReceiverValue
import org.jetbrains.kotlin.analysis.api.resolution.KaFunctionCall
import org.jetbrains.kotlin.analysis.api.resolution.singleFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.successfulVariableAccessCall
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.KaClassKind
import org.jetbrains.kotlin.analysis.api.symbols.KaCallableSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSyntheticJavaPropertySymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaValueParameterSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaLocalVariableSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaAnonymousObjectSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaContextParameterSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaConstructorSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaFunctionSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaDeclarationSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaEnumEntrySymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaKotlinPropertySymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaTypeAliasSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedFunctionSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaPropertySymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbolOrigin
import org.jetbrains.kotlin.analysis.api.symbols.KaReceiverParameterSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSamConstructorSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbolModality
import org.jetbrains.kotlin.analysis.api.symbols.KaClassifierSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaVariableSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbolVisibility
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.KaDefinitelyNotNullType
import org.jetbrains.kotlin.analysis.api.types.KaFlexibleType
import org.jetbrains.kotlin.analysis.api.types.KaIntersectionType
import org.jetbrains.kotlin.analysis.api.types.KaFunctionType
import org.jetbrains.kotlin.analysis.api.types.KaType
import org.jetbrains.kotlin.analysis.api.types.KaTypeNullability
import org.jetbrains.kotlin.analysis.api.types.KaTypeParameterType
import org.jetbrains.kotlin.builtins.jvm.JavaToKotlinClassMap
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.types.Variance as KotlinVariance
import org.jetbrains.kotlin.analysis.project.structure.builder.buildKtLibraryModule
import org.jetbrains.kotlin.analysis.project.structure.builder.buildKtSdkModule
import org.jetbrains.kotlin.analysis.project.structure.builder.buildKtSourceModule
import org.jetbrains.kotlin.platform.jvm.JvmPlatforms
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtAnonymousInitializer
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtConstantExpression
import org.jetbrains.kotlin.psi.KtBreakExpression
import org.jetbrains.kotlin.psi.KtCallElement
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.psi.KtCallableReferenceExpression
import org.jetbrains.kotlin.psi.KtDeclarationWithBody
import org.jetbrains.kotlin.psi.KtLambdaArgument
import org.jetbrains.kotlin.psi.KtValueArgument
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtContinueExpression
import org.jetbrains.kotlin.psi.KtDoWhileExpression
import org.jetbrains.kotlin.psi.KtDestructuringDeclaration
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtAnnotatedExpression
import org.jetbrains.kotlin.psi.KtClassLiteralExpression
import org.jetbrains.kotlin.psi.KtDestructuringDeclarationEntry
import org.jetbrains.kotlin.psi.KtElement
import org.jetbrains.kotlin.psi.KtFunctionLiteral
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
import org.jetbrains.kotlin.psi.KtParenthesizedExpression
import org.jetbrains.kotlin.psi.KtPostfixExpression
import org.jetbrains.kotlin.psi.KtPrefixExpression
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtPropertyAccessor
import org.jetbrains.kotlin.psi.KtReturnExpression
import org.jetbrains.kotlin.psi.KtStringTemplateEntryWithExpression
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.kotlin.psi.KtArrayAccessExpression
import org.jetbrains.kotlin.psi.KtBinaryExpressionWithTypeRHS
import org.jetbrains.kotlin.psi.KtIsExpression
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtSafeQualifiedExpression
import org.jetbrains.kotlin.psi.KtPsiUtil
import org.jetbrains.kotlin.psi.KtLabeledExpression
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtSuperExpression
import org.jetbrains.kotlin.psi.KtThisExpression
import org.jetbrains.kotlin.psi.KtThrowExpression
import org.jetbrains.kotlin.psi.KtTryExpression
import org.jetbrains.kotlin.psi.KtUnaryExpression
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
 * Builds member declarations (their bodies). Injected into [KotlinBodyConverter] to break the
 * bodies<->declarations cycle: an `object : … { … }` expression (a body) builds the anonymous type's
 * members, which in turn build bodies.
 */
internal interface MemberConverter {
    fun KaSession.buildAnonProperty(owner: TypeInfo, property: KaPropertySymbol)
    /**
     * The member functions of the anonymous type [owner], added to it; their bodies capture [outerLocals], the
     * enclosing method's. Every signature exists before the first body is converted, as for a class's members, so a
     * body can call a sibling declared after it, or itself.
     */
    fun KaSession.buildAnonMethods(owner: TypeInfo, functions: List<KaNamedFunctionSymbol>,
                                   outerLocals: Map<String, Variable>)

    /**
     * Convert the property initializers and `init` blocks of the anonymous type [owner] while it is still open; they
     * capture [outerLocals], as its methods do.
     */
    fun KaSession.finishAnonMembers(owner: TypeInfo, declaration: org.jetbrains.kotlin.psi.KtClassOrObject,
                                    outerLocals: Map<String, Variable>)

    /** Build a method-local type declaration (`class C : A { … }`) as a full source type, capturing [outerLocals]. */
    fun KaSession.buildLocalType(enclosingMethod: MethodInfo, declaration: KtClassOrObject,
                                 outerLocals: Map<String, Variable>): TypeInfo
}

/**
 * Converts Kotlin function bodies — statements, expressions, calls, lambdas, anonymous objects, and the
 * reference/overload resolution they need. Extracted from `KotlinScan`. Each conversion function is a
 * `KaSession` member extension: the K2 Analysis API (`.symbol`, `.expressionType`, …) needs `KaSession`
 * as the *receiver*, and Kotlin 2.4 context parameters do not act as implicit receivers for it — so the
 * receiver style stays, with `KotlinScan` reaching these via thin `with(bodyConverter) { … }` forwarders
 * (and this class reaching `KotlinTypeMapper` the same way). Member-building flows back through the
 * injected [MemberConverter], breaking the bodies<->declarations cycle.
 */
private val REFLECTION = org.jetbrains.kotlin.name.ClassId.fromString("kotlin/jvm/internal/Reflection")

private val ARRAY_LITERALS = setOf("arrayOf", "intArrayOf", "longArrayOf", "doubleArrayOf", "floatArrayOf",
    "booleanArrayOf", "charArrayOf", "byteArrayOf", "shortArrayOf")

private val PRIMITIVE_CONVERSIONS =
    setOf("toInt", "toLong", "toDouble", "toFloat", "toShort", "toByte", "toChar")

/** `Duration.Companion`'s extension properties and the [kotlin.time.DurationUnit] each stands for. */
private val DURATION_UNITS = mapOf("nanoseconds" to "NANOSECONDS", "microseconds" to "MICROSECONDS",
    "milliseconds" to "MILLISECONDS", "seconds" to "SECONDS", "minutes" to "MINUTES", "hours" to "HOURS", "days" to "DAYS")

/** The builtins whose companion is a `kotlin.jvm.internal.<X>CompanionObject` on the JVM. */
private val BUILTIN_COMPANIONS = setOf("Int", "Long", "Short", "Byte", "Char", "Float", "Double", "String", "Boolean", "Enum")

/** The unsigned classes and their width in bits. */
private val UNSIGNED_BITS = mapOf("kotlin.UByte" to 8, "kotlin.UShort" to 16, "kotlin.UInt" to 32, "kotlin.ULong" to 64)

/** An unsigned type's conversion members: the target width, and whether the target is unsigned too. */
private val UNSIGNED_CONVERSIONS = mapOf("toByte" to (8 to false), "toShort" to (16 to false), "toInt" to (32 to false),
    "toLong" to (64 to false), "toUByte" to (8 to true), "toUShort" to (16 to true), "toUInt" to (32 to true),
    "toULong" to (64 to true))

/** `kotlin.Number`'s conversions and the `java.lang.Number` methods they compile to (`toChar` has none). */
private val NUMBER_CONVERSIONS = mapOf("toInt" to "intValue", "toLong" to "longValue", "toDouble" to "doubleValue",
    "toFloat" to "floatValue", "toShort" to "shortValue", "toByte" to "byteValue")

/** Calls on a kotlin.Result whose inlined body reads the receiver twice (see readsItsReceiverTwice). */
/** The members whose inlined body is `if (isEmpty()) defaultValue() else this`: see inlineOnlyCall. */
private val IF_EMPTY = setOf("kotlin.collections.ifEmpty", "kotlin.text.ifEmpty", "kotlin.text.ifBlank")
private val READS_RECEIVER_TWICE = setOf("kotlin.Result.getOrNull", "kotlin.getOrDefault", "kotlin.getOrElse", "kotlin.fold",
    "kotlin.map", "kotlin.collections.getOrElse") + IF_EMPTY

internal class KotlinBodyConverter(
    private val runtime: Runtime,
    private val infoByFqn: InfoByFqn,
    private val sourceSet: SourceSet,
    private val typeMapper: KotlinTypeMapper,
) {
    // set by KotlinScan after construction (the bodies<->declarations cycle)
    lateinit var memberConverter: MemberConverter

    // set by KotlinScan: a local variable converted from its declaration PSI, so the uses K2 resolves to that
    // declaration can be recorded under it (KotlinReferenceRegistry.local)
    var localDeclared: (PsiElement, LocalVariable) -> Unit = { _, _ -> }

    // set by KotlinScan: a lambda's explicitly declared parameter, with its declaration, so it gets a source with its
    // declared name and the uses K2 resolves to it are recorded on the host (KotlinReferenceRegistry.lambdaParameter)
    var lambdaParameterDeclared: (KtParameter, ParameterInfo) -> Unit = { _, _ -> }

    /**
     * Calls bound to an overload NONE of whose parameter types the arguments fit — a guess, kept because
     * some callee is better than none, and counted because the CST cannot show it. ⚠ It is the blind spot
     * BESIDE the placeholder census: a placeholder says "nothing was read here", and this says "something
     * was read here and it may be the wrong thing", which no walk over the tree can detect afterwards.
     */
    var ambiguousBindings: Int = 0

    /**
     * ⭐ Elvis lowerings whose left operand is re-evaluated. Since the temporary landed this must stay 0 —
     * it is an invariant check, not a tally, and it is logged on every project parse so a regression shows
     * up as a number rather than as a wrong verdict nobody looks for.
     */
    var elvisReEvaluations: Int = 0

    /** Temporaries introduced to evaluate an elvis's left operand exactly once. */
    var elvisTemporaries: Int = 0

    /** Numbers the temporaries that hold a destructured value (`$destructured0`, …), per converter like the above. */
    var destructuringTemporaries: Int = 0

    /**
     * PSI already bound to a temporary for this statement, so [convertExpression] returns a read instead of
     * converting -- and so EVALUATING -- it again. Cleared per statement by [hoistNullSafeSpine].
     */
    private val hoistedReads = java.util.IdentityHashMap<KtExpression, Variable>()

    /** Temporaries introduced for a null-safe spine; see [hoistNullSafeSpine]. */
    var nullSafeTemporaries: Int = 0

    /**
     * Safe calls whose null test the CALLER supplies as a statement, so the conversion must hand back the
     * bare selector call rather than wrap it in a ternary. See [safeCallAsStatementLowering].
     */
    private val unwrappedSafeCalls = java.util.IdentityHashMap<KtExpression, Boolean>()

    /**
     * The anonymous type [convertObjectLiteral] built for each `object : … { … }`, by its declaration. K2 types a local
     * holding one as the anonymous object itself, and a member of it is reachable only through that type; mapped,
     * it is its supertype, which has no such member. javalin's `pipedInputStream.exception = e` (a property of an
     * `object : PipedInputStream(..)`, assigned from a lambda) was a `k2-assign-target`, and the write it hid made a
     * `var` look like a `val` to fieldCouldBeFinal.
     */
    private val objectLiteralTypes = java.util.IdentityHashMap<KtObjectDeclaration, TypeInfo>()

    // set by KotlinScan: the `$default` synthetic a call omitting an argument of this declaration calls (see callArguments)
    var defaultsOf: (PsiElement?) -> MethodInfo? = { null }
    /** A data class's `copy$default` by the class's PSI, which its generated `copy` reports as its own (#81). */
    var copyDefaultsOf: (PsiElement?) -> MethodInfo? = { null }

    // type mapping lives on the collaborator; it's a KaSession member extension, so reach it via with(…)
    private fun KaSession.mapReturnType(type: KaType, owner: TypeInfo, method: MethodInfo? = null) =
        with(typeMapper) { mapReturnType(type, owner, method) }

    /** The concrete return type of [expression], a call of [callee]: `void` when the callee's is, whatever Kotlin's type (#240). */
    private fun KaSession.callType(expression: KtExpression, callee: MethodInfo, method: MethodInfo): ParameterizedType =
        if (callee.returnType().isVoid) callee.returnType()
        else expression.expressionType?.let { mapType(it, method.typeInfo()) } ?: callee.returnType()

    private fun KaSession.mapType(type: KaType, owner: TypeInfo, method: MethodInfo? = null) =
        with(typeMapper) { mapType(type, owner, method) }

    /**
     * Convert a function body into a CST [Block]. Handles the two Kotlin body forms — a block body
     * `{ … }` and an expression body `= expr` (which becomes a single `return expr`, or an expression
     * statement when the function returns Unit). M3 scope: literal constants and returns; expressions
     * not yet understood become an explicit [Runtime.newEmptyExpression] placeholder rather than failing.
     */
    internal fun KaSession.convertBody(function: KaNamedFunctionSymbol, returnType: ParameterizedType,
                                      method: MethodInfo, outerLocals: Map<String, Variable> = emptyMap()): Block {
        val psi = function.psi as? KtNamedFunction ?: return runtime.newBlockBuilder().build()
        // start from the enclosing method's captured variables (for a local class's methods); references
        // resolve against this, so an enclosing parameter/local read inside a local type binds to it.
        return convertBodyOf(psi.bodyBlockExpression.takeIf { psi.hasBlockBody() }, psi.bodyExpression,
            returnType != runtime.voidParameterizedType(), method, outerLocals.toMutableMap())
    }

    /**
     * A property accessor's body, `get() { … }` / `get() = …` / `set(v) { … }`, converted as a function body is:
     * the block-level lowerings (control-flow elvis, hoisted null-safe spines, a value `if`/`try`) apply. Converting
     * it statement by statement skipped them, so `val l = left ?: return this` in a getter was a placeholder.
     */
    internal fun KaSession.convertAccessorBody(accessor: KtPropertyAccessor, returning: Boolean, method: MethodInfo,
                                               locals: MutableMap<String, Variable>): Block =
        convertBodyOf(accessor.bodyBlockExpression, accessor.bodyExpression.takeIf { accessor.bodyBlockExpression == null },
            returning, method, locals)

    private fun KaSession.convertBodyOf(blockBody: KtBlockExpression?, expressionBody: KtExpression?, returning: Boolean,
                                        method: MethodInfo, locals: MutableMap<String, Variable>): Block =
        normalizeIndices(convertBodyOfRaw(blockBody, expressionBody, returning, method, locals))

    private fun KaSession.convertBodyOfRaw(blockBody: KtBlockExpression?, expressionBody: KtExpression?, returning: Boolean,
                                           method: MethodInfo, locals: MutableMap<String, Variable>): Block {
        if (blockBody != null) return statementsToBlock(blockBody.statements, method, locals, "")
        val block = runtime.newBlockBuilder()
        expressionBody?.let { body ->
            // `fun f(): T = try { … } catch { … }` is the commonest try-as-a-value shape there is — three of
            // detekt's four. The expression body IS the returned value, so the whole statement context the
            // lowering needs is right here: no temporary, the branches just return.
            // `fun f(): Nothing = throw E()`: the body is a statement, and there is no value to return
            if (body is KtThrowExpression || body is KtCallExpression && isThrowingCall(body))
                return statementsToBlock(listOf(body), method, locals, "")
            // `fun f() = x ?: throw E()` / `?: return v`: lowered as the block body `return x ?: throw E()` is
            if (returning && isControlFlowElvis(body)) {
                controlFlowElvisLowering(body, method, locals, "0", returnValue = true)?.let { lowered ->
                    lowered.forEach { block.addStatement(it) }
                    return block.build()
                }
            }
            val statement = when {
                body is KtTryExpression -> convertTry(body, method, locals, "0", returning = returning)
                // ...or a branch with no expression form, `else { throw E() }` (needsStatementForm)
                body is KtIfExpression && (body.hasAMultiStatementBranch() || returning && body.needsStatementForm()) ->
                    convertValueIf(body, method, locals, "0", returning, assignTo = null)
                else -> null
            }
            if (statement != null) {
                block.addStatement(indexed(statement, "0"))
            } else {
                // `fun f() = a?.b()?.c()` is a tail too: hoist its spine above the single returned statement;
                // `fun f() = (x ?: throw E()) as T`, `= a ?: try { … }`: what it returns takes any elvis
                // `fun f(): Unit = with(x) { … }`: nothing is returned, so the scope function is the body's statement
                val (hoisted, tailIndex) = hoistBefore(body, method, locals, "0", anyRootElvis = returning,
                    valueDiscarded = !returning)
                hoisted.forEach { block.addStatement(it) }
                if (discardedScopeStatements.remove(body)) {
                    hoistedReads.clear()
                    return block.build()
                }
                val expr = convertExpression(body, method, locals)
                hoistedReads.clear()
                block.addStatement(indexed(
                    if (returning) runtime.newReturnStatement(expr) else runtime.newExpressionAsStatement(expr),
                    tailIndex))
            }
        }
        return block.build()
    }

    /** The analyzer requires every statement to carry a hierarchical source index ("0", "1", "1.0.0", …). */
    internal fun indexed(statement: Statement, index: String): Statement =
        statement.withSource(runtime.noSource().withIndex(index))

    /**
     * <b>A statement's index is its position in its block (#69)</b>, as the Java parser gives it and as
     * `Block.findStatementByIndex` reads it. The lowerings index the statements ONE source statement becomes as
     * `<i>.0`, `<i>.1`, …, which sort, but which prep reads as the sub-blocks of statement `<i>`: a local declared by
     * the first (`val v = try …` is `int v;` then `try { v = … }`) was unknown at `<i+1>`, and every read of it after
     * its statement was lost. Renumbering where they are built would shift every later statement's index, and the
     * subtree of each: so it is done here, once per body, after building.
     *
     * Each direct statement of a block takes `<block>.<k>` (`<k>` at the root, zero-padded as [pad] does); a
     * statement's sub-blocks keep their own last component (an `if`'s `.0`/`.1`, a `try`'s catch numbering) under the
     * new prefix, and a bare block statement's statements are `<its index>.<k>`, as [statementsToBlock] builds an init
     * block. A body already positional is returned as it is.
     */
    internal fun normalizeIndices(body: Block): Block = if (positional(body, "")) body else renumberBlock(body, "")

    private fun childIndex(blockIndex: String, k: Int, n: Int): String =
        if (blockIndex.isEmpty()) pad(k, n) else "$blockIndex.${pad(k, n)}"

    private fun lastComponent(index: String?): String? = index?.substringAfterLast('.')

    private fun positional(block: Block, blockIndex: String): Boolean {
        val n = block.statements().size
        return block.statements().withIndex().all { (k, s) ->
            val expected = childIndex(blockIndex, k, n)
            s.source()?.index() == expected && (if (s is Block) positional(s, expected)
                else (s !is TryStatement || s.resources().withIndex().all { (r, resource) ->
                    resource.source()?.index() == "$expected+${pad(r, s.resources().size)}" })
                    && s.subBlockStream().allMatch { b ->
                    val last = lastComponent(b.source()?.index())
                    last == null || b.source()?.index() == "$expected.$last" && positional(b, "$expected.$last")
                })
        }
    }

    private fun renumberBlock(block: Block, blockIndex: String): Block {
        val n = block.statements().size
        val position = java.util.IdentityHashMap<Statement, Int>()
        block.statements().forEachIndexed { k, s -> position[s] = k }
        val renumbered = block.translate(object : IndexTranslation() {
            override fun translateStatement(statement: Statement): List<Statement> =
                if (statement === block) listOf(statement)
                else position[statement]?.let { k -> listOf(renumberStatement(statement, childIndex(blockIndex, k, n))) }
                    ?: listOf(statement)
        }).single() as Block
        return if (blockIndex.isEmpty()) renumbered
        else renumbered.withSource((renumbered.source() ?: runtime.noSource()).withIndex(blockIndex)) as Block
    }

    private fun renumberStatement(statement: Statement, index: String): Statement {
        if (statement is Block) return renumberBlock(statement, index)
        // a try's resources are `<try>+<k>`, as the Java parser numbers them
        val resources = (statement as? TryStatement)?.resources().orEmpty()
        val resourcePosition = java.util.IdentityHashMap<Statement, Int>()
        resources.forEachIndexed { k, r -> resourcePosition[r] = k }
        val renumbered = statement.translate(object : IndexTranslation() {
            override fun translateStatement(statement2: Statement): List<Statement> = when {
                statement2 === statement -> listOf(statement2)
                resourcePosition.containsKey(statement2) -> listOf(statement2.withSource(
                    (statement2.source() ?: runtime.noSource()).withIndex("$index+${pad(resourcePosition[statement2]!!, resources.size)}")))
                // a sub-block: its own last component, under the statement's new index; one with no index is left
                statement2 is Block -> lastComponent(statement2.source()?.index())
                    ?.let { listOf(renumberBlock(statement2, "$index.$it")) } ?: listOf(statement2)
                else -> listOf(statement2)
            }
        }).single()
        return renumbered.withSource((renumbered.source() ?: runtime.noSource()).withIndex(index))
    }

    /** A translation that changes nothing but what [translateStatement] returns: statement indices. */
    private abstract inner class IndexTranslation : TranslationMap {
        override fun translateVariableRecursively(variable: Variable): Variable =
            runtime.translateVariableRecursively(this, variable)

        /**
         * ⛔ Never INTO an `object :` or a lambda: their bodies are numbered by their own conversion, and translating
         * the type they carry COPIES it (TypeInfo.translate rebuilds a type whose methods come back as new instances)
         * -- before commitDeferred computed an object literal's overrides, so the CST kept a copy whose `f()`
         * overrode nothing. A different instance of the same expression ends the recursion; it shares the type.
         */
        override fun translateExpression(expression: Expression): Expression = when {
            expression is ConstructorCall && expression.anonymousClass() != null -> expression.withSource(expression.source())
            expression is Lambda -> expression.withSource(expression.source())
            else -> expression
        }
    }

    /** Zero-pad [i] to the width of the largest index in a block of [n] statements (so they sort in order). */
    internal fun pad(i: Int, n: Int): String =
        i.toString().padStart((n - 1).coerceAtLeast(0).toString().length, '0')

    /** Build a block whose statements are indexed `<blockIndex>.<j>` (or just `<j>` at the method root). */
    private fun KaSession.statementsToBlock(statements: List<KtExpression>, method: MethodInfo,
                                            locals: MutableMap<String, Variable>, blockIndex: String,
                                            prologue: List<Statement> = listOf()): Block {
        val block = runtime.newBlockBuilder()
        if (blockIndex.isNotEmpty()) block.setSource(runtime.noSource().withIndex(blockIndex))
        val total = prologue.size + statements.size
        fun childIndexOf(k: Int) = if (blockIndex.isEmpty()) pad(k, total) else "$blockIndex.${pad(k, total)}"
        prologue.forEachIndexed { k, st -> block.addStatement(indexed(st, childIndexOf(k))) }
        statements.forEachIndexed { j, s ->
            val childIndex = childIndexOf(j + prologue.size)
            // ⚠ ONE source statement can become TWO (see controlFlowElvisLowering). They are built as
            // `<childIndex>.0` and `.1`, and renumbered as siblings once the body is complete ([normalizeIndices], #69).
            val lowered = atStatement(childIndex) { loweredStatements(s, method, locals, childIndex) }
            if (lowered != null) lowered.forEach { block.addStatement(it) }
            else convertHoisting(s, method, locals, childIndex).forEach { block.addStatement(it) }
        }
        return block.build()
    }

    /** Convert one statement: a local `val`/`var`, an assignment, a `return`, or an expression statement. */
    /**
     * `val x = <init>` as a [Statement]. [initializerOverride] replaces the written initializer, which is how
     * the control-flow-elvis lowering keeps the declaration while its guard takes the `?: return` half.
     */
    private fun KaSession.localVariableCreation(statement: KtProperty, method: MethodInfo,
                                                locals: MutableMap<String, Variable>,
                                                initializerOverride: Expression?): Statement {
        val name = statement.name ?: "_"
        val type = (statement.symbol as? KaVariableSymbol)?.let { mapType(it.returnType, method.typeInfo()) }
            ?: runtime.objectParameterizedType()
        // `val x by lazy { 5 }`: as kotlinc compiles it, a local `x$delegate` holding the delegate object, and every
        // read of `x` a read through it (#52). It used to become `int x;` -- read, never assigned, lambda gone.
        val delegateExpression = statement.delegateExpression
        if (delegateExpression != null && initializerOverride == null) {
            val delegateType = delegateExpression.expressionType?.let { mapType(it, method.typeInfo()) }
                ?: runtime.objectParameterizedType()
            val delegate = hiding(runtime.newLocalVariable("$name\$delegate", delegateType,
                convertExpression(delegateExpression, method, locals)), statement, locals)
            locals[delegate.simpleName()] = delegate
            delegatedLocals[statement] = delegate to type
            localDeclared(statement, delegate)
            return runtime.newLocalVariableCreation(delegate).withSource(runtime.noSource())
        }
        val initializer = initializerOverride
            ?: statement.initializer?.let { convertExpression(it, method, locals) }
            ?: runtime.newEmptyExpression()
        refHolderCreation(statement, name, type, initializer, locals)?.let { return it }
        val local = hiding(runtime.newLocalVariable(name, type, initializer), statement, locals)
        locals[name] = local
        localDeclared(statement, local)
        // detail: name keyed by both the name String and the LocalVariable, plus the type reference
        val dsb = runtime.newDetailedSourcesBuilder()
        statement.nameIdentifier?.let { nameId ->
            val nameSource = source(nameId, "-")
            dsb.put(local.simpleName(), nameSource).put(local, nameSource)
        }
        dsb.putTypeReference(runtime, type, statement.typeReference)
        return runtime.newLocalVariableCreation(local)
            .withSource(runtime.noSource().withDetailedSources(dsb.build()))
    }

    /**
     * <b>`a?.b?.c` and `a ?: b` evaluate their tested operand once, not 2ⁿ times.</b>
     *
     * <p>Both lower to a ternary in which the tested operand stands TWICE — in the null test and in the
     * value — and the CST is a tree, so the same instance cannot be used for both (#32: prep then throws
     * "Trying to overwrite a value for property variableData"). Converting it a second time was the answer,
     * and it is wrong: converting evaluates. Down a chain it compounds, because each level's receiver is
     * itself a null-safe expression. ⭐ Measured on detekt before this: 331 sites twice over, 116 four
     * times, 28 eight times, 6 sixteen times and 4 <b>thirty-two</b> times — one call appearing 32 times in
     * the tree — and 20% of the placeholder census was duplicates.
     *
     * <p>The fix is a temporary, as in [controlFlowElvisLowering]. The question is where it may go, and the
     * answer is narrow on purpose:
     *
     * <h2>⛔ Only the unconditionally-evaluated spine</h2>
     * Hoisting an evaluation out of a conditional position CHANGES it: in `x?.foo(g())`, `g()` runs only
     * when `x != null`, so lifting it above the statement would call it always. So this walks only the
     * <b>spine</b> — from the statement's own expression down through safe-call receivers and elvis left
     * operands — which is by construction evaluated unconditionally, every time, before anything is tested.
     * Everything off the spine (arguments, the right-hand side of `?:`, lambda bodies, branch arms) is left
     * exactly as it was, still converted twice, and still counted.
     *
     * <p>Innermost first, so `a?.b?.c` yields `t0 = a.b; t1 = (t0 == null) ? null : t0.c` — linear in the
     * chain rather than exponential. A stable operand (a name, `this`, a constant, a dotted chain of those)
     * gets no temporary: re-reading it evaluates nothing.
     *
     * @return the temporaries' declarations, in evaluation order; empty when the statement has no spine
     *         worth hoisting. [hoistedReads] is left populated for the conversion that follows.
     */
    private fun KaSession.hoistNullSafeSpine(statement: KtExpression, method: MethodInfo,
                                             locals: MutableMap<String, Variable>,
                                             index: String, valueDiscarded: Boolean = false,
                                             anyRootElvis: Boolean = true, tail: Boolean = false): List<Statement> {
        hoistedReads.clear()
        val root = when (statement) {
            is KtProperty -> if (statement.isLocal) statement.initializer else null
            is KtReturnExpression -> statement.returnedExpression
            is KtBinaryExpression -> if (statement.operationToken == KtTokens.EQ) statement.right else statement
            else -> statement
        } ?: return listOf()
        val raw = ArrayList<Statement>()
        // `x = …` evaluates its target's receiver first: the right operand's statements move above it only when it
        // evaluates nothing
        val unstableTarget = statement is KtBinaryExpression && statement.operationToken == KtTokens.EQ
            && !isStableTarget(statement.left)
        val linearization = if (unstableTarget) null else Linearization(method, locals, index, raw, root,
            rootDiscarded = valueDiscarded && root === statement, anyRootElvis = anyRootElvis,
            // a declaration's, a return's, an assignment's value is used, and so is a tail's: not a statement's own
            rootValueUsed = root !== statement || tail && !valueDiscarded)
        hoistOutOfOrderArguments(root, method, locals, raw, linearization)
        linearization?.let { linearize(root, it) }
        hoistSpine(root, method, locals, index, raw)
        // ⚠ indexed only now: the declarations and the statement they precede must sort, and `pad` needs the
        // total (9 temporaries and a statement would otherwise index .10 before .2, as strings)
        return raw.mapIndexed { i, d -> reindexed(d, "$index.${pad(i, raw.size + 1)}") }
    }

    /** [statement] at [index], keeping the range a lowering gave it (a guard's elvis, a hoisted `try`). */
    private fun reindexed(statement: Statement, index: String): Statement =
        statement.withSource((statement.source() ?: runtime.noSource()).withIndex(index))

    /** An assignment target whose evaluation does nothing: `x`, `a.b`, `a[i]` of stable reads. */
    private fun isStableTarget(target: KtExpression?): Boolean = when (val t = target?.let { KtPsiUtil.safeDeparenthesize(it) }) {
        is KtArrayAccessExpression -> isStableReference(t.arrayExpression) && t.indexExpressions.all { isStableReference(it) }
        else -> isStableReference(t)
    }

    // ---- linearization: what must run before a statement, in the order it runs (#98) ------------------------------

    /**
     * <b>A construct with no expression form, anywhere it is evaluated unconditionally.</b> An inlined scope function
     * (`x.let { … }`), an elvis whose right operand jumps, throws or is itself such a construct, a `try` or a
     * statement-form `if` inside an expression, and `Array(n) { … }` all become STATEMENTS whose value a temporary
     * holds; the expression then reads the temporary, through [hoistedReads]. Those statements run before the
     * statement that holds the construct, so whatever the source evaluates before it must run before them too. This
     * walks the expression in evaluation order and, at each node, finds the LAST operand that needs statements: every
     * operand before it is evaluated into a temporary first ("spilled", unless reading it evaluates nothing), and
     * the walk continues into that operand. Operands after it stay in place, evaluated after, as in the source:
     * <pre>
     *   take(f(), x.let { it + 1 }, g())   ->   F $value0 = f();
     *                                           int $let1; { $let1 = x + 1; }
     *                                           take($value0, $let1, g());
     * </pre>
     * Evaluation order, per construct ([evaluationOrder]): a receiver, then the arguments as written; an operator's
     * left operand, then its right; a template's entries; an array and its indices. ⛔ Only what runs
     * UNCONDITIONALLY: the right operand of `?:`, `&&` and `||`, a safe call's selector, branches and lambda bodies
     * are not walked, and a construct there stays as it was.
     *
     * <p>One rule for every position. It replaces six that each took one: the spine, a receiver chain, an argument
     * after stable reads, an argument's jump elvis, a spine `try`, a spine `Array(n) { … }` (maddi#220, #98).
     */
    private class Linearization(val method: MethodInfo, val locals: MutableMap<String, Variable>, val index: String,
                                val out: MutableList<Statement>, val root: KtExpression,
                                val rootDiscarded: Boolean, val anyRootElvis: Boolean, val rootValueUsed: Boolean = true) {
        val needs = java.util.IdentityHashMap<KtExpression, Boolean>()
    }

    private var valueTemporaries = 0

    private fun KaSession.linearize(e: KtExpression, l: Linearization) {
        if (isHoisted(e) || lowerNode(e, l)) return
        linearizeOperands(evaluationOrder(e), l)
    }

    /** [operands], evaluated in this order: those before the last that needs statements go to temporaries first. */
    private fun KaSession.linearizeOperands(operands: List<KtExpression>, l: Linearization) {
        val k = operands.indexOfLast { needsStatements(it, l) }
        if (k < 0) return
        for (i in 0 until k) spill(operands[i], l)
        linearize(operands[k], l)
    }

    private fun KaSession.needsStatements(e: KtExpression, l: Linearization): Boolean =
        !isHoisted(e) && l.needs.getOrPut(e) { isNode(e, l) || evaluationOrder(e).any { needsStatements(it, l) } }

    private fun isHoisted(e: KtExpression): Boolean =
        hoistedReads.containsKey(e) || hoistedReads.containsKey(KtPsiUtil.safeDeparenthesize(e))

    private fun hoistedRead(e: KtExpression): Variable? = hoistedReads[e] ?: hoistedReads[KtPsiUtil.safeDeparenthesize(e)]

    /** The operands of [e] evaluated unconditionally, in evaluation order; none for a construct not walked. */
    private fun evaluationOrder(e: KtExpression): List<KtExpression> = when (e) {
        is KtParenthesizedExpression -> listOfNotNull(e.expression)
        is KtAnnotatedExpression -> listOfNotNull(e.baseExpression)
        is KtSafeQualifiedExpression -> listOf(e.receiverExpression)
        is KtDotQualifiedExpression -> listOf(e.receiverExpression) + ((e.selectorExpression as? KtCallExpression)?.let { argumentsOf(it) } ?: listOf())
        is KtCallExpression -> if (e.calleeExpression is KtNameReferenceExpression) argumentsOf(e) else listOf()
        is KtBinaryExpressionWithTypeRHS -> listOf(e.left)
        is KtIsExpression -> listOf(e.leftHandSide)
        is KtBinaryExpression -> when (e.operationToken) {
            // `in` as the spine always took it: the left operand only
            KtTokens.ELVIS, KtTokens.ANDAND, KtTokens.OROR, KtTokens.IN_KEYWORD, KtTokens.NOT_IN -> listOfNotNull(e.left)
            in KtTokens.ALL_ASSIGNMENTS -> listOf()
            else -> listOfNotNull(e.left, e.right)
        }
        is KtPrefixExpression -> if (e.operationToken == KtTokens.PLUSPLUS || e.operationToken == KtTokens.MINUSMINUS) listOf()
            else listOfNotNull(e.baseExpression)
        is KtPostfixExpression -> if (e.operationToken == KtTokens.EXCLEXCL) listOfNotNull(e.baseExpression) else listOf()
        is KtArrayAccessExpression -> listOfNotNull(e.arrayExpression) + e.indexExpressions
        is KtStringTemplateExpression -> e.entries.mapNotNull { it.expression }
        // the condition runs always, a branch only sometimes
        is KtIfExpression -> listOfNotNull(e.condition)
        else -> listOf()
    }

    /** A call's arguments as written, which is the order they are evaluated in, named or not; a trailing lambda is none. */
    private fun argumentsOf(call: KtCallExpression): List<KtExpression> =
        call.valueArguments.filter { it !is KtLambdaArgument }.mapNotNull { it.getArgumentExpression() }

    /** Whether [e] is itself lowered to statements; see [lowerNode]. */
    private fun KaSession.isNode(e: KtExpression, l: Linearization): Boolean {
        scopeCall(e)?.let { sc -> return (l.rootDiscarded && e === l.root) || yieldsAValue(sc) }
        if (isUsedVoidCall(e, l)) return true
        return when (e) {
            is KtBinaryExpression -> when (e.operationToken) {
                KtTokens.ELVIS -> if (hasNoExpressionForm(e.right))
                    // the statement's own elvis with a jump: [controlFlowElvisLowering] and a tail's conversion take it
                    e !== l.root || l.anyRootElvis || rightIsScopeCall(e)
                    else e.right?.let { needsStatements(it, l) } == true
                // `a && b.let { … }`: the right operand's statements, in the branch where it runs
                KtTokens.ANDAND, KtTokens.OROR -> e.right?.let { needsStatements(it, l) } == true
                else -> false
            }
            // the statement's own `try` or `if` is [convertTry]'s, [convertValueIf]'s
            is KtTryExpression -> e !== l.root
            // ... and so is one in statement form whose value is used (assigned, declared, returned in each branch). One
            // whose BRANCH needs statements is lowered there too: `return if (c) { x.also { … } } else y`
            is KtIfExpression -> e.`else` != null && (if (e.needsStatementForm()) e !== l.root
                else (e !== l.root || l.rootValueUsed)
                    && listOf(e.then, e.`else`).any { b -> branchValue(b)?.let { needsStatements(it, l) } == true })
            is KtCallExpression -> isArrayInit(e)
            // `r?.f(x.let { … })`: the arguments' statements, in the branch where `r` is not null
            is KtSafeQualifiedExpression -> (e.selectorExpression as? KtCallExpression)
                ?.let { call -> argumentsOf(call).any { needsStatements(it, l) } } == true
                && (l.rootDiscarded && e === l.root || e.expressionType?.isUnitType == false)
                // `val u = r?.f()`, f returning Unit: the call, then the Unit value, where `r` is not null
                || valueUsed(e, l) && isVoidCall(e.selectorExpression) && unitValue() != null
            else -> false
        }
    }

    private fun valueUsed(e: KtExpression, l: Linearization): Boolean =
        e !== l.root || !l.rootDiscarded && l.rootValueUsed

    /**
     * <b>A call that is `void` on the JVM, whose Unit value is used</b> (#240): `val u = f(x)`, `g(f(x))`,
     * `fun h(): Any = f(x)`. As kotlinc compiles it, the call is a statement and the value is `Unit.INSTANCE`:
     * <pre>
     *   val u = fs.touch(o)   ->   fs.touch(o);
     *                              Unit u = Unit.INSTANCE;
     * </pre>
     * A call returning Unit through a type parameter (`cb.invoke()`, `id(Unit)`) returns the object, and is no node.
     */
    private fun KaSession.isUsedVoidCall(e: KtExpression, l: Linearization): Boolean =
        valueUsed(e, l) && (e is KtCallExpression || e is KtDotQualifiedExpression && e.selectorExpression is KtCallExpression
            || e is KtBinaryExpression && e.operationToken == KtTokens.IDENTIFIER) && isVoidCall(e) && unitValue() != null

    private fun KaSession.isVoidCall(e: KtExpression?): Boolean {
        val call = (e as? KtQualifiedExpression)?.selectorExpression ?: e
        if (call !is KtCallExpression && !(call is KtBinaryExpression && call.operationToken == KtTokens.IDENTIFIER)) return false
        val callee = call.resolveToCall()?.singleFunctionCallOrNull()?.symbol as? KaNamedFunctionSymbol ?: return false
        return with(typeMapper) { isVoidReturn((callee.fakeOverrideOriginal as? KaNamedFunctionSymbol ?: callee).returnType) }
    }

    /** `Unit.INSTANCE`, the value of type Unit; null when the stdlib is not on the class path. */
    private fun KaSession.unitValue(): Variable? {
        val unit = with(typeMapper) { unitType() }?.typeInfo() ?: return null
        return singleton(unit)?.let { runtime.newFieldReference(it, staticQualifier(unit), it.type()) }
    }

    private fun isUnitValue(e: Expression): Boolean = e is VariableExpression
        && (e.variable() as? FieldReference)?.fieldInfo()
            ?.let { it.name() == "INSTANCE" && it.typeInfo().fullyQualifiedName() == "kotlin.Unit" } == true

    /**
     * Whether the last statement of a block used as a value has Unit for its value, being none itself: an empty
     * block, an assignment, a loop, a declaration, an `if` without `else`. Not a jump, which has no value.
     */
    private fun KaSession.isStatementWithUnitValue(last: KtExpression?): Boolean = when (last) {
        null -> true
        is KtBinaryExpression -> isAssignment(last.operationToken)
        is KtForExpression, is KtWhileExpression, is KtDoWhileExpression, is KtDeclaration -> true
        is KtIfExpression -> last.`else` == null
        else -> false
    }

    /** A branch's value: the branch, or the single expression of a block. */
    private fun branchValue(branch: KtExpression?): KtExpression? = when (branch) {
        is KtBlockExpression -> branch.statements.singleOrNull()?.takeIf { it !is KtDeclaration }
        else -> branch
    }

    /**
     * An inlined scope function in a value position needs a value: `apply`/`also`'s receiver, or a body's result --
     * a Unit result is the `kotlin.Unit` singleton ([lowerScopeCall]), when the stdlib is on the class path.
     */
    private fun KaSession.yieldsAValue(sc: ScopeCall): Boolean = sc.kind.valueIsReceiver
        || ((sc.lambda ?: sc.function)?.expressionType as? KaFunctionType)?.returnType
            ?.let { !it.isUnitType || with(typeMapper) { unitType() } != null } == true

    private fun KaSession.isArrayInit(call: KtCallExpression): Boolean {
        if (call.valueArguments.size != 2 || call.valueArguments[1].getArgumentExpression() !is KtLambdaExpression) return false
        val owner = (call.resolveToCall()?.singleFunctionCallOrNull()?.symbol as? KaConstructorSymbol)?.containingClassId ?: return false
        return owner.packageFqName.asString() == "kotlin" && owner.shortClassName.asString() in JVM_ARRAY_CLASSES
    }

    /**
     * [e] evaluated into a temporary now, so that what follows it in the walk can run its statements before the
     * statement and still after [e]. A read that evaluates nothing stays where it is.
     */
    private fun KaSession.spill(e: KtExpression, l: Linearization) {
        linearize(e, l)
        hoistSpine(e, l.method, l.locals, l.index, l.out)
        if (isHoisted(e) || evaluatesNothing(e)) return
        val type = e.expressionType?.let { mapType(it, l.method.typeInfo()) } ?: runtime.objectParameterizedType()
        val name = "\$value${valueTemporaries++}"
        val temporary = runtime.newLocalVariable(name, type, preservingHoistedReads { convertExpression(e, l.method, l.locals) })
        l.locals[name] = temporary
        l.out.add(runtime.newLocalVariableCreation(temporary))
        hoistedReads[e] = temporary
    }

    /** Whether evaluating [e] does nothing a move could reorder: a name, `this`, a constant, a lambda, a class literal. */
    private fun KaSession.evaluatesNothing(e: KtExpression): Boolean = when (val d = KtPsiUtil.safeDeparenthesize(e)) {
        is KtNameReferenceExpression, is KtThisExpression, is KtSuperExpression, is KtConstantExpression,
        is KtLambdaExpression, is KtClassLiteralExpression -> true
        is KtDotQualifiedExpression -> d.selectorExpression is KtNameReferenceExpression && evaluatesNothing(d.receiverExpression)
        is KtCallableReferenceExpression -> d.receiverExpression?.let { evaluatesNothing(it) } ?: true
        is KtStringTemplateExpression -> !d.hasInterpolation()
        else -> d.evaluate() != null
    }

    /**
     * Lowers [e] when it is a node ([isNode]): its statements to the linearization's output, its value registered in
     * [hoistedReads]. Its own first operand (a receiver, an elvis's left) is walked first. False when [e] is no node.
     * A construct that turns out not to lower after all (a scope function [lowerScopeCall] refuses) is left as it is.
     */
    private fun KaSession.lowerNode(e: KtExpression, l: Linearization): Boolean {
        if (!isNode(e, l)) return false
        val sc = scopeCall(e)
        val value: Variable? = when {
            sc == null && isUsedVoidCall(e, l) -> {
                linearizeOperands(evaluationOrder(e), l)
                hoistSpineOf(e, l.method, l.locals, l.index, l.out)
                l.out.add(preservingHoistedReads { convertStatement(e, l.method, l.locals, "${l.index}.${l.out.size}") })
                unitValue()
            }
            sc != null -> {
                val discarded = l.rootDiscarded && e === l.root
                sc.receiver?.let { linearize(it, l) }
                // a receiver read twice, null-tested then bound, is evaluated once: `f()?.let { … }`
                if (sc.safe) hoistSpineOf(e, l.method, l.locals, l.index, l.out)
                else sc.receiver?.let { hoistSpineOf(it, l.method, l.locals, l.index, l.out) }
                val before = l.out.size
                val v = preservingHoistedReads { lowerScopeCall(sc, l.method, l.locals, l.index, !discarded, l.out) }
                if (discarded) {
                    if (l.out.size > before) discardedScopeStatements.add(e)
                    null
                } else v
            }
            e is KtBinaryExpression -> {
                e.left?.let { linearize(it, l) }
                preservingHoistedReads { if (e.operationToken == KtTokens.ELVIS) lowerElvis(e, l) else lowerLogical(e, l) }
            }
            e is KtSafeQualifiedExpression -> {
                linearize(e.receiverExpression, l)
                hoistSpineOf(e, l.method, l.locals, l.index, l.out)
                lowerSafeCall(e, l, valueUsed = !(l.rootDiscarded && e === l.root))
            }
            e is KtIfExpression -> {
                e.condition?.let { linearize(it, l) }
                preservingHoistedReads { lowerValueStatement(e, l) }
            }
            e is KtTryExpression -> preservingHoistedReads { lowerValueStatement(e, l) }
            e is KtCallExpression -> {
                // the size argument is evaluated first
                e.valueArguments.firstOrNull()?.getArgumentExpression()?.let { linearize(it, l) }
                arrayFill(e, "\$array${elvisTemporaries++}", l.method, l.locals, "${l.index}.${l.out.size}")
                    ?.let { (array, fill) -> l.locals[array.simpleName()] = array; l.out.addAll(fill); array }
            }
            else -> null
        }
        if (value != null) hoistedReads[e] = value
        return true
    }

    /**
     * <b>An elvis whose right operand has no expression form</b> -- a jump, a `try`, a value-`if` that needs its
     * statement form, an inlined scope function -- as a temporary assigned in an `if`:
     * <pre>
     *   return (l.find { … } ?: throw E()) as T   ->   T $elvis0 = l.find { … };
     *                                                  T $elvis1;
     *                                                  if ($elvis0 != null) $elvis1 = $elvis0; else throw new E();
     *                                                  return (T) $elvis1;
     * </pre>
     * A stable left operand is read twice instead; an inlined scope function's value is read from its own local
     * (`a?.let { … } ?: b?.let { … }`, Exposed's Query). Javalin's `a ?: if (c) f else null ?: throw E()` is this
     * too: Kotlin binds the inner elvis to the ELSE branch, so the right operand is a value-`if`.
     *
     * <p>An ARGUMENT that jumps, `check(p, x?.y() ?: return)`, keeps the shorter form, the left's temporary being
     * the value: `T $elvis0 = x?.y(); if ($elvis0 == null) return; check(p, $elvis0);`.
     */
    private fun KaSession.lowerElvis(elvis: KtBinaryExpression, l: Linearization): Variable? {
        val method = l.method
        val locals = l.locals
        val out = l.out
        val left = elvis.left ?: return null
        val right = elvis.right ?: return null
        val read = { v: Variable -> runtime.newVariableExpressionBuilder().setVariable(v).setSource(runtime.noSource()).build() }
        if (elvis.parent is KtValueArgument && isControlFlowElvis(elvis)) {
            val type = left.expressionType?.let { mapType(it, method.typeInfo()) } ?: runtime.objectParameterizedType()
            val name = "\$elvis${elvisTemporaries++}"
            val temporary = runtime.newLocalVariable(name, type, convertExpression(left, method, locals))
            locals[name] = temporary
            out.add(runtime.newLocalVariableCreation(temporary))
            val guardIndex = "${l.index}.${out.size}"
            out.add(runtime.newIfElseBuilder()
                .setExpression(runtime.newEquals(read(temporary), runtime.nullConstant()))
                .setIfBlock(statementsToBlock(listOf(right), method, locals, "$guardIndex.0"))
                .setElseBlock(runtime.newBlockBuilder().setSource(runtime.noSource().withIndex("$guardIndex.1")).build())
                .setSource(source(elvis, guardIndex))
                .build())
            return temporary
        }
        val tested = hoistedRead(left) ?: if (isStableReference(left)) null else {
            val type = left.expressionType?.let { mapType(it, method.typeInfo()) } ?: runtime.objectParameterizedType()
            val name = "\$elvis${elvisTemporaries++}"
            runtime.newLocalVariable(name, type, convertExpression(left, method, locals)).also {
                locals[name] = it
                out.add(runtime.newLocalVariableCreation(it))
            }
        }
        val leftValue = { tested?.let(read) ?: convertExpression(left, method, locals) }
        // the whole statement, its value discarded: `if (a == null) { … }`, and nothing after it
        if (l.rootDiscarded && elvis === l.root) {
            val guardIndex = "${l.index}.${out.size}"
            out.add(runtime.newIfElseBuilder().setExpression(runtime.newEquals(leftValue(), runtime.nullConstant()))
                .setIfBlock(convertBlock(right, method, locals, "$guardIndex.0"))
                .setElseBlock(runtime.newBlockBuilder().setSource(runtime.noSource().withIndex("$guardIndex.1")).build())
                .setSource(source(elvis, guardIndex)).build())
            discardedScopeStatements.add(elvis)
            return null
        }
        val type = elvis.expressionType?.let { mapType(it, method.typeInfo()) } ?: runtime.objectParameterizedType()
        val name = "\$elvis${elvisTemporaries++}"
        val value = runtime.newLocalVariable(name, type, runtime.newEmptyExpression())
        locals[name] = value
        out.add(runtime.newLocalVariableCreation(value))
        val guardIndex = "${l.index}.${out.size}"
        val notNull = runtime.newBinaryOperatorBuilder()
            .setLhs(leftValue()).setRhs(runtime.nullConstant())
            .setOperator(runtime.notEqualsOperatorObject()).setPrecedence(runtime.precedenceEquality())
            .setParameterizedType(runtime.booleanParameterizedType()).setSource(runtime.noSource()).build()
        val elseBlock = convertAssigningBlock(value, right, method, locals, "$guardIndex.1")
        out.add(runtime.newIfElseBuilder().setExpression(notNull)
            .setIfBlock(runtime.newBlockBuilder().setSource(runtime.noSource().withIndex("$guardIndex.0"))
                .addStatement(indexed(runtime.newExpressionAsStatement(runtime.newAssignment(read(value), leftValue())),
                    "$guardIndex.0.0")).build())
            .setElseBlock(elseBlock)
            .setSource(source(elvis, guardIndex)).build())
        return value
    }

    /**
     * <b>`a && b`, `a || b` whose right operand needs statements</b>: they run only when the left does not decide,
     * so they go into that branch:
     * <pre>
     *   return ok && take(s.apply { append("u") }) > 0   ->   boolean $and0 = ok;
     *                                                        if ($and0) { { s.append("u"); } $and0 = take(s) > 0; }
     *                                                        return $and0;
     * </pre>
     */
    private fun KaSession.lowerLogical(e: KtBinaryExpression, l: Linearization): Variable? {
        val left = e.left ?: return null
        val and = e.operationToken == KtTokens.ANDAND
        val name = (if (and) "\$and" else "\$or") + elvisTemporaries++
        val value = runtime.newLocalVariable(name, runtime.booleanParameterizedType(), convertExpression(left, l.method, l.locals))
        l.locals[name] = value
        l.out.add(runtime.newLocalVariableCreation(value))
        val guardIndex = "${l.index}.${l.out.size}"
        val read = runtime.newVariableExpressionBuilder().setVariable(value).setSource(runtime.noSource()).build()
        val condition = if (and) read else runtime.newUnaryOperator(listOf(), runtime.noSource(),
            runtime.logicalNotOperatorBool(), read, runtime.precedenceUnary())
        l.out.add(runtime.newIfElseBuilder().setExpression(condition)
            .setIfBlock(convertAssigningBlock(value, e.right, l.method, l.locals, "$guardIndex.0"))
            .setElseBlock(runtime.newBlockBuilder().setSource(runtime.noSource().withIndex("$guardIndex.1")).build())
            .setSource(source(e, guardIndex)).build())
        return value
    }

    /**
     * <b>`r?.f(a, x.let { … })` whose arguments need statements</b>: they run only when `r` is not null, so the
     * call and its arguments' statements go into that branch, the receiver evaluated once:
     * <pre>
     *   val n = r?.take(s.apply { append("v") })   ->   Integer $safe0 = null;
     *                                                  if (r != null) { { s.append("v"); } $safe0 = r.take(s); }
     *                                                  Integer n = $safe0;
     * </pre>
     * With the value discarded (the whole statement), the call is the branch's last statement, and nothing follows.
     */
    private fun KaSession.lowerSafeCall(e: KtSafeQualifiedExpression, l: Linearization, valueUsed: Boolean): Variable? {
        val call = e.selectorExpression as? KtCallExpression ?: return null
        val receiver = e.receiverExpression
        val tested = hoistedRead(receiver) ?: if (isStableReference(receiver)) null else {
            val type = receiver.expressionType?.let { mapType(it, l.method.typeInfo()) } ?: runtime.objectParameterizedType()
            val name = "\$nullSafe${nullSafeTemporaries++}"
            runtime.newLocalVariable(name, type, convertExpression(receiver, l.method, l.locals)).also {
                l.locals[name] = it
                l.out.add(runtime.newLocalVariableCreation(it))
                hoistedReads[receiver] = it
            }
        }
        val value = if (!valueUsed) null else {
            val type = e.expressionType?.let { mapType(it, l.method.typeInfo()) } ?: runtime.objectParameterizedType()
            val name = "\$safe${safeTemporaries++}"
            runtime.newLocalVariable(name, type, runtime.nullConstant()).also {
                l.locals[name] = it
                l.out.add(runtime.newLocalVariableCreation(it))
            }
        }
        val guardIndex = "${l.index}.${l.out.size}"
        val branch = ArrayList<Statement>()
        val converted = preservingHoistedReads {
            val inner = Linearization(l.method, l.locals, "$guardIndex.0", branch, call, rootDiscarded = false, anyRootElvis = true)
            linearizeOperands(argumentsOf(call), inner)
            unwrappedSafeCalls[e] = true
            try { convertExpression(e, l.method, l.locals) } finally { unwrappedSafeCalls.remove(e) }
        }
        val unit = if (value != null && isVoidCall(call)) unitValue() else null
        if (unit != null) branch.add(runtime.newExpressionAsStatement(converted))
        branch.add(if (value == null) runtime.newExpressionAsStatement(converted)
            else if (unit != null) runtime.newExpressionAsStatement(runtime.newAssignment(
                runtime.newVariableExpressionBuilder().setVariable(value).setSource(runtime.noSource()).build(), variableExpression(unit)))
            else runtime.newExpressionAsStatement(runtime.newAssignment(
                runtime.newVariableExpressionBuilder().setVariable(value).setSource(runtime.noSource()).build(), converted)))
        val testedValue = tested?.let { runtime.newVariableExpressionBuilder().setVariable(it).setSource(runtime.noSource()).build() }
            ?: convertExpression(receiver, l.method, l.locals)
        val notNull = runtime.newUnaryOperator(listOf(), runtime.noSource(), runtime.logicalNotOperatorBool(),
            runtime.newEquals(testedValue, runtime.nullConstant()), runtime.precedenceUnary())
        val block = runtime.newBlockBuilder().setSource(runtime.noSource().withIndex("$guardIndex.0"))
        branch.forEachIndexed { i, st -> block.addStatement(reindexed(st, "$guardIndex.0.${pad(i, branch.size)}")) }
        l.out.add(runtime.newIfElseBuilder().setExpression(notNull).setIfBlock(block.build())
            .setElseBlock(runtime.newBlockBuilder().setSource(runtime.noSource().withIndex("$guardIndex.1")).build())
            .setSource(source(e, guardIndex)).build())
        if (value == null) discardedScopeStatements.add(e)
        return value
    }

    /**
     * <b>A `try`, or an `if` with no expression form, inside an expression</b>: `try { … } catch … ?: x`,
     * `(try { … } catch …).f()` (Exposed's `get() = try { connection.catalog } catch … ?: …`, maddi#220), or
     * `return if (c) { a } else { …; return b } as T` (Exposed's QueryAlias.get): a temporary, assigned in each
     * branch. One that IS the statement's value is [convertTry]'s or [convertValueIf]'s own.
     */
    private fun KaSession.lowerValueStatement(e: KtExpression, l: Linearization): Variable {
        val type = e.expressionType?.let { mapType(it, l.method.typeInfo()) } ?: runtime.objectParameterizedType()
        val name = (if (e is KtIfExpression) "\$if" else "\$try") + elvisTemporaries++
        val value = runtime.newLocalVariable(name, type, runtime.newEmptyExpression())
        l.locals[name] = value
        l.out.add(runtime.newLocalVariableCreation(value))
        val at = "${l.index}.${l.out.size}"
        l.out.add(if (e is KtIfExpression) convertValueIf(e, l.method, l.locals, at, returning = false, assignTo = value)
            else convertTry(e as KtTryExpression, l.method, l.locals, at, assignTo = value).withSource(source(e, at)))
        return value
    }

    /** [root]'s null-safe spine ([hoistSpineOf]), from its first-evaluated operand down; nothing already hoisted. */
    private fun KaSession.hoistSpine(root: KtExpression, method: MethodInfo, locals: MutableMap<String, Variable>,
                                     index: String, out: MutableList<Statement>) {
        var spine = root
        while (true) {
            if (isHoisted(spine) || spine in discardedScopeStatements) return
            // `s?.run { … } == t`, `s.apply { … } to n`: the LEFT operand runs first, of any operator but an assignment
            spine = when (val r = spine) {
                is KtBinaryExpression -> r.left?.takeIf { r.operationToken != KtTokens.ELVIS && r.operationToken !in KtTokens.ALL_ASSIGNMENTS } ?: break
                is KtBinaryExpressionWithTypeRHS -> r.left
                else -> break
            }
        }
        hoistSpineOf(spine, method, locals, index, out)
    }

    /**
     * Converting a body (a lambda's, an object literal's) converts its statements, each of which starts its own
     * [hoistedReads]: the enclosing statement's are put back after, for the operands it converts later.
     */
    private inline fun <T> preservingHoistedReads(convert: () -> T): T {
        val saved = java.util.IdentityHashMap(hoistedReads)
        try {
            return convert()
        } finally {
            hoistedReads.clear()
            hoistedReads.putAll(saved)
        }
    }

    /**
     * <b>Named arguments evaluate in the order WRITTEN (#56).</b> `namedOrder(b = n++, a = n++)` evaluates `b` first;
     * passed in parameter order, `namedOrder(this.n++, this.n++)` evaluated `a` first, and each parameter got the
     * other's value. kotlinc binds such arguments to temporaries in source order; so does this, for the statement's
     * ROOT call only (`f(…)`, or `x.f(…)` on a stable `x`: evaluated unconditionally, nothing before it to reorder
     * against), and only when the written order differs from the parameter order and some argument is not a stable
     * reference. A lambda argument stays in place (creating it has no effect); a call with a vararg is left alone.
     */
    private fun KaSession.hoistOutOfOrderArguments(root: KtExpression, method: MethodInfo,
                                                   locals: MutableMap<String, Variable>,
                                                   declarations: MutableList<Statement>, l: Linearization?) {
        val call = when (val e = KtPsiUtil.safeDeparenthesize(root)) {
            is KtCallExpression -> e
            is KtDotQualifiedExpression -> (e.selectorExpression as? KtCallExpression)
                ?.takeIf { isStableReference(e.receiverExpression) }
            else -> null
        } ?: return
        if (call.valueArguments.none { it.getArgumentName() != null }) return
        val resolved = call.resolveToCall()?.singleFunctionCallOrNull() ?: return
        if (resolved.symbol.valueParameters.any { it.isVararg }) return
        val parameterIndex = resolved.symbol.valueParameters.withIndex().associate { (i, p) -> p.name to i }
        val written = call.valueArguments.filter { it !is KtLambdaArgument && it.getArgumentExpression() !is KtLambdaExpression }
            .mapNotNull { va -> va.getArgumentExpression()?.let { e -> resolved.argumentMapping[e]?.let { e to it } } }
        val order = written.map { (_, parameter) -> parameterIndex[parameter.name] ?: return }
        // a constant, a plain string or a stable read evaluates nothing: in any order, the same values
        val effectFree = { e: KtExpression -> isStableReference(e) ||
            (e is org.jetbrains.kotlin.psi.KtStringTemplateExpression && !e.hasInterpolation()) }
        if (order == order.sorted() || written.all { (e, _) -> effectFree(e) }) return
        written.forEach { (expression, _) ->
            // an argument with statements of its own runs them here, in its turn; one that evaluates nothing needs no
            // temporary to keep its place
            l?.let { linearize(expression, it) }
            if (isHoisted(expression) || evaluatesNothing(expression)) return@forEach
            val type = expression.expressionType?.let { mapType(it, method.typeInfo()) } ?: runtime.objectParameterizedType()
            val temporary = runtime.newLocalVariable("\$arg${argumentTemporaries++}", type,
                convertExpression(expression, method, locals))
            declarations.add(runtime.newLocalVariableCreation(temporary))
            hoistedReads[expression] = temporary
        }
    }

    private var argumentTemporaries = 0

    /** The index the hoisted statement itself takes, after [n] declarations. */
    private fun hoistedStatementIndex(index: String, n: Int): String = "$index.${pad(n, n + 1)}"

    /** A call whose inlined body reads its receiver twice: `Result.getOrNull()`, `getOrDefault`, `getOrElse`, `fold`, `map`,
     *  a collection's `getOrElse` and `ifEmpty` (see inlineOnlyCall). In package `kotlin` only Result has these. */
    private fun KaSession.readsItsReceiverTwice(expression: KtDotQualifiedExpression): Boolean =
        (expression.selectorExpression as? KtCallExpression)?.resolveToCall()?.singleFunctionCallOrNull()?.symbol
            ?.callableId?.asSingleFqName()?.asString() in READS_RECEIVER_TWICE

    /** Depth-first along the spine, so an inner receiver is bound before the outer one that reads it. */
    private fun KaSession.hoistSpineOf(expression: KtExpression, method: MethodInfo,
                                       locals: MutableMap<String, Variable>, index: String,
                                       declarations: MutableList<Statement>) {
        if (isHoisted(expression) || expression in discardedScopeStatements) return
        val tested = when {
            expression is KtSafeQualifiedExpression -> expression.receiverExpression
            expression is KtBinaryExpression && expression.operationToken == KtTokens.ELVIS -> expression.left
            // `runCatching { … }.getOrNull()`: inlined, the call reads its receiver twice (inlineOnlyCall)
            expression is KtDotQualifiedExpression && readsItsReceiverTwice(expression) -> expression.receiverExpression
            expression is KtParenthesizedExpression -> {
                expression.expression?.let { hoistSpineOf(it, method, locals, index, declarations) }
                return
            }
            else -> return
        } ?: return
        hoistSpineOf(tested, method, locals, index, declarations)   // innermost first
        if (isHoisted(tested)) return
        // a scope function on the spine (`x?.let { … } ?: y`): its body inlined here, its value read after (#88)
        scopeCall(tested)?.let { sc -> lowerScopeCall(sc, method, locals, index, true, declarations)
            ?.let { hoistedReads[tested] = it; return } }
        if (isStableReference(tested)) return                       // re-reading it evaluates nothing
        val type = tested.expressionType?.let { mapType(it, method.typeInfo()) }
            ?: runtime.objectParameterizedType()
        val name = "\$nullSafe${nullSafeTemporaries++}"
        // a `try` as the tested value (`try { … } catch … ?: x`, Exposed's causedByQueries): it has no expression form,
        // so the temporary is declared empty and assigned in each branch of the try statement (maddi#220)
        val unwrapped = KtPsiUtil.safeDeparenthesize(tested)
        if (unwrapped is KtTryExpression) {
            val temporary = runtime.newLocalVariable(name, type, runtime.newEmptyExpression())
            locals[name] = temporary
            declarations.add(runtime.newLocalVariableCreation(temporary))
            declarations.add(convertTry(unwrapped, method, locals, index, assignTo = temporary))
            hoistedReads[tested] = temporary
            return
        }
        val temporary = runtime.newLocalVariable(name, type, convertExpression(tested, method, locals))
        declarations.add(runtime.newLocalVariableCreation(temporary))
        hoistedReads[tested] = temporary
    }

    // ---- scope functions, inlined as kotlinc inlines them (#88) ---------------------------------------------------

    /**
     * <b>`apply`, `also`, `let`, `run`, `with` and `use` are inlined, not called.</b> They are `@InlineOnly`: kotlinc copies
     * the lambda's body into the caller, where it runs exactly once, on the receiver. Called, the body was a lambda
     * whose PARAMETER the body modified, and the engine (by design, for a function that may never call its lambda)
     * does not carry that back to the argument: `fun addAll(xs) = apply { xs.forEach { sb.append(it) } }` read as
     * non-modifying, `sb.also { it.append("x") }` left `sb` unmodified. Inlined, the body is statements of the
     * enclosing method, and the analysis sees what the JVM runs:
     * <pre>
     *   val b = sb.apply { append("x") }     ->   { $this$apply... } -- sb is stable, so bound directly:
     *                                             { sb.append("x"); }  StringBuilder b = sb;
     *   val n = f().let { it.size + 1 }      ->   List it = f(); int $let0; { $let0 = it.size() + 1; } int n = $let0;
     *   x?.also { log(it) }                  ->   if (!(x == null)) { log(x); }
     *   val s = open().use { it.read() }     ->   String $use0; try (Reader it = open()) { $use0 = it.read(); }
     * </pre>
     * `use` closes its receiver as it leaves, normally or not: a try-with-resources, which prepwork and the link
     * engine already read (the resource prepended to the try block).
     * A receiver that is a parameter, `this`, or a `val` is bound directly (re-reading it is the same object);
     * anything else is evaluated once into a local, as kotlinc does. A `return` in the body leaves the enclosing
     * function, now without crossing a lambda ([returnExitLevels] skips [inlinedLiterals]).
     *
     * <p>Only where it cannot move an evaluation: on a statement's unconditionally-evaluated spine
     * ([hoistNullSafeSpine]), or the statement itself. Not inlined, and so still a call: a lambda that is not a
     * literal written in place (`x.let(::f)`, a variable, a labelled literal), a destructured parameter whose entry
     * would shadow a local, and a `return@label` to the literal itself where [structuredScopeBody] cannot move the
     * rest of the body.
     */
    private enum class ScopeKind(val receiverLambda: Boolean, val valueIsReceiver: Boolean) {
        APPLY(true, true), ALSO(false, true), LET(false, false), RUN(true, false), WITH(true, false),
        RUN_PLAIN(false, false), USE(false, false)
    }

    /** [lambda] is the literal inlined; or, for a FUNCTION VALUE (`x?.let(::f)`, `apply(builder)`, #98), [function]. */
    private class ScopeCall(val kind: ScopeKind, val name: String, val call: KtCallExpression,
                            val receiver: KtExpression?, val safe: Boolean, val lambda: KtLambdaExpression?,
                            val function: KtExpression? = null)

    private var scopeTemporaries = 0
    private var scopeBlocks = 0

    /** Function literals whose body is being converted INLINE (#88): a `return` inside one leaves no lambda. */
    private val inlinedLiterals: MutableSet<KtFunctionLiteral> =
        java.util.Collections.newSetFromMap(java.util.IdentityHashMap())

    /** The result local of each literal in [inlinedLiterals], null for none: where its `return@label v` puts `v`. */
    private val inlinedResults: java.util.IdentityHashMap<KtFunctionLiteral, Variable?> = java.util.IdentityHashMap()

    /** Statements whose whole expression was an inlined scope call with its value discarded: nothing follows it. */
    private val discardedScopeStatements: MutableSet<KtExpression> =
        java.util.Collections.newSetFromMap(java.util.IdentityHashMap())

    private fun KaSession.scopeCall(expression: KtExpression): ScopeCall? {
        val (call, receiver, safe) = when (expression) {
            is KtQualifiedExpression -> Triple(expression.selectorExpression as? KtCallExpression ?: return null,
                expression.receiverExpression, expression is KtSafeQualifiedExpression)
            is KtCallExpression -> Triple(expression, null, false)
            else -> return null
        }
        val symbol = call.resolveToCall()?.singleFunctionCallOrNull()?.symbol ?: return null
        val id = symbol.callableId ?: return null
        val name = id.callableName.asString()
        // `use` is `kotlin.io.use` on a Closeable, `kotlin.use` on an AutoCloseable
        val packageName = id.packageName.asString()
        if (id.className != null || packageName != "kotlin" && !(packageName == "kotlin.io" && name == "use")) return null
        val kind = when (name) {
            "apply" -> ScopeKind.APPLY
            "also" -> ScopeKind.ALSO
            "let" -> ScopeKind.LET
            "run" -> if (symbol.receiverParameter != null) ScopeKind.RUN else ScopeKind.RUN_PLAIN
            "with" -> ScopeKind.WITH
            "use" -> ScopeKind.USE
            else -> return null
        }
        val arguments = call.valueArguments
        if (arguments.size != (if (kind == ScopeKind.WITH) 2 else 1)) return null
        val argument = arguments.last().getArgumentExpression() ?: return null
        val lambda = argument as? KtLambdaExpression
        // a FUNCTION VALUE, `x?.let(::f)`, `apply(builder)` (#98): inlined, the one direct call kotlinc makes
        if (lambda == null) {
            if (kind == ScopeKind.USE || !(argument is KtCallableReferenceExpression || argument is KtNameReferenceExpression)) return null
            val withValue = if (kind == ScopeKind.WITH) arguments[0].getArgumentExpression() ?: return null else null
            if (withValue == null && receiver == null && kind != ScopeKind.RUN_PLAIN
                && call.resolveToCall()?.singleFunctionCallOrNull()?.partiallyAppliedSymbol?.extensionReceiver == null) return null
            return ScopeCall(kind, name, call, withValue ?: receiver, safe, null, argument)
        }
        // a DESTRUCTURED parameter, `let { (k, v) -> … }` (#98): the body opens by reading each entry from the bound
        // receiver, as kotlinc compiles it; not where a nested declaration of the body would shadow an entry
        if (lambda.valueParameters.size > 1 && lambda.valueParameters.any { it.destructuringDeclaration != null }) return null
        lambda.valueParameters.singleOrNull()?.destructuringDeclaration?.let { d ->
            if (kind.receiverLambda) return null
            if (d.entries.any { e -> e.name.let { it != null && it != "_" && (declaresInside(lambda.bodyExpression, it)
                    || declaresInside(receiver, it)) } }) return null
        }
        // `return@let v` returns from the literal itself: inlined, only where the rest of the body can be moved
        // into the other branch ([structuredScopeBody]); a jump out of a block the analysis cannot merge
        val literal = lambda.functionLiteral
        val statements = branchStatements(literal.bodyExpression)
        if (statements.any { returnsTo(it, literal) } && !canStructure(statements, literal)) return null
        val withReceiver = if (kind == ScopeKind.WITH) arguments[0].getArgumentExpression() ?: return null else null
        if (withReceiver == null && receiver == null && kind != ScopeKind.RUN_PLAIN
            && call.resolveToCall()?.singleFunctionCallOrNull()?.partiallyAppliedSymbol?.extensionReceiver == null) return null
        return ScopeCall(kind, name, call, withReceiver ?: receiver, safe, lambda)
    }

    /** Whether reading [receiver] again yields the same object: `this`, a parameter, a `val`. */
    private fun KaSession.isStableReceiver(receiver: KtExpression?, value: Expression): Boolean {
        if (receiver == null) return value is VariableExpression  // an implicit receiver: `this` or a `$receiver`
        return when (val r = KtPsiUtil.safeDeparenthesize(receiver)) {
            is KtThisExpression -> true
            is KtNameReferenceExpression -> when (val s = r.mainReference.resolveToSymbol()) {
                is KaValueParameterSymbol -> true
                is KaVariableSymbol -> s.isVal
                else -> false
            }
            else -> false
        } && value is VariableExpression
    }

    /**
     * Whether [name] is declared inside [body]: a lambda's parameter (an implicit `it` too), or a local. Asked of the
     * scope function's body and of its receiver, which is the new local's initializer and so within its scope too.
     */
    private fun declaresInside(body: KtElement?, name: String): Boolean {
        if (body == null) return false
        return PsiTreeUtil.findChildrenOfType(body, KtFunctionLiteral::class.java).any { literal ->
            if (literal.valueParameters.isEmpty()) name == "it" && !literal.hasParameterSpecification()
            else literal.valueParameters.any { it.name == name }
        } || PsiTreeUtil.findChildrenOfType(body, KtProperty::class.java).any { it.name == name }
            || PsiTreeUtil.findChildrenOfType(body, KtParameter::class.java).any { it.name == name }
            || PsiTreeUtil.findChildrenOfType(body, KtDestructuringDeclarationEntry::class.java).any { it.name == name }
    }

    /** The shadow index of each local's declaration: a declaration converted twice (a lowering retried) keeps one. */
    private val shadowIndices = HashMap<PsiElement, Int>()

    /**
     * [local] as declared where [locals] is in scope (#241): when it HIDES a visible local -- the enclosing function's,
     * captured by a lambda, an object's method or a local function, or one of an outer block of the same function,
     * which Kotlin allows and Java does not (`val x …; if (c) { val x … }`, an inlined `a.let { val x … }`) -- it gets
     * a shadow index one more than that local's ([LocalVariable.shadowIndex]): another variable to the analysis, which
     * keys locals by name, printed under the same name. A captured `var` is its `Ref` holder's element in [locals];
     * the holder is the local hidden. Compiler temporaries (`$`) never collide and are left alone.
     */
    private fun hiding(local: LocalVariable, declaration: PsiElement?, locals: Map<String, Variable>): LocalVariable {
        val name = local.simpleName()
        if (name == "_" || name.startsWith("$")) return local
        val index = declaration?.let { shadowIndices[it] } ?: run {
            val outer = when (val visible = locals[name]) {
                is LocalVariable -> visible
                is FieldReference -> (visible.scopeVariable() as? LocalVariable)?.takeIf { it.simpleName() == name }
                else -> null
            }
            (outer?.let { it.shadowIndex() + 1 } ?: 0).also { if (declaration != null) shadowIndices[declaration] = it }
        }
        return local.withShadowIndex(index)
    }

    private fun freshName(base: String, locals: Map<String, Variable>): String {
        if (base !in locals) return base
        var k = 1
        while ("$base$$k" in locals) k++
        return "$base$$k"
    }

    /**
     * Emits [sc] inlined into [out] and returns the variable holding its value (the receiver's for `apply`/`also`,
     * a result local otherwise), or null when it cannot be inlined -- then nothing has been emitted. With
     * [valueUsed] false (the whole statement), no result local is made.
     */
    private fun KaSession.lowerScopeCall(sc: ScopeCall, method: MethodInfo, locals: MutableMap<String, Variable>,
                                         index: String, valueUsed: Boolean, out: MutableList<Statement>): Variable? {
        val functionType = (sc.lambda ?: sc.function)?.expressionType as? KaFunctionType ?: return null
        val destructuring = sc.lambda?.valueParameters?.singleOrNull()?.destructuringDeclaration
        // an entry would take the name of a local already in scope: Java forbids the shadowing, the call stays
        if (destructuring != null && destructuring.entries.any { it.name != "_" && it.name in locals }) return null
        // a used Unit value (`analyze(e) { …?.let(callback) }`, the lambda's `R` inferred as `Unit?`): Unit is `void`
        // where it is a return type, but a value is the `kotlin.Unit` singleton, as kotlinc compiles it -- the body runs
        // as statements and the result local is assigned `Unit.INSTANCE`; a skipped safe call leaves it null
        val unitType = if (valueUsed && !sc.kind.valueIsReceiver && functionType.returnType.isUnitType)
            with(typeMapper) { unitType() } ?: return null else null
        val unitInstance = unitType?.let { t -> t.typeInfo()?.let { singleton(it) } ?: return null }
        fun unitAssignment(result: Variable, index: String): Statement = indexed(runtime.newExpressionAsStatement(
            runtime.newAssignment(runtime.newVariableExpressionBuilder().setVariable(result).setSource(runtime.noSource()).build(),
                staticFieldRef(unitInstance!!, unitType!!.typeInfo()))), index)
        val enclosingType = method.typeInfo()
        val emitted = ArrayList<Statement>()
        // the receiver, evaluated once
        val receiverValue: Expression? = when {
            sc.kind == ScopeKind.RUN_PLAIN -> null
            sc.receiver != null -> convertExpression(sc.receiver, method, locals)
            else -> implicitReceiverValue(sc.call.resolveToCall()?.singleFunctionCallOrNull()
                ?.partiallyAppliedSymbol?.extensionReceiver, method, locals) ?: return null
        }
        // a destructured parameter has no name: the receiver's local is `$dstr`, as kotlinc's `$dstr$k$v`
        val parameterName = if (destructuring != null) "\$dstr" else sc.lambda?.valueParameters?.singleOrNull()?.name ?: "it"
        // `use`: the receiver is the try's resource, declared there unless a null test must read it first
        var resource: Statement? = null
        val bound: Variable? = receiverValue?.let { value ->
            if (isStableReceiver(sc.receiver, value)) (value as VariableExpression).variable()
            else {
                val type = (functionType.receiverType ?: functionType.parameterTypes.firstOrNull())
                    ?.let { mapType(it, enclosingType) } ?: value.parameterizedType()
                // ⛔ never the name of a variable the body declares: `.also { f { … it.map { it.x } } }` made a local `it`
                // and a lambda parameter `it` inside its scope -- a shadowing Java forbids, and the analysis keys
                // variables by name, so detekt's `loadExtensions` and everything calling it got no verdict at all
                val base = when {
                    sc.kind.receiverLambda -> "\$this\$${sc.name}"
                    declaresInside(sc.lambda?.bodyExpression, parameterName)
                        || declaresInside(sc.receiver, parameterName) -> "$parameterName\$${sc.name}"
                    else -> parameterName
                }
                val local = runtime.newLocalVariable(freshName(base, locals), type, value)
                locals[local.simpleName()] = local
                if (sc.kind == ScopeKind.USE && !sc.safe) resource = runtime.newLocalVariableCreation(local)
                else emitted.add(runtime.newLocalVariableCreation(local))
                local
            }
        }
        if (sc.kind == ScopeKind.USE && resource == null) resource = runtime.newExpressionAsStatement(variableExpression(bound ?: return null))
        // the body's scope: the lambda's receiver or parameter is the bound receiver
        val scope = locals.toMutableMap()
        if (bound != null) {
            if (sc.kind.receiverLambda) {
                scope["\$receiver"] = bound
                sc.lambda?.let { scope[receiverKey(it.functionLiteral)] = bound }
            } else if ((sc.lambda?.valueParameters?.size ?: 0) <= 1) scope[parameterName] = bound
        }
        val result = if (!sc.kind.valueIsReceiver && valueUsed) {
            val type = unitType ?: (sc.call.parent as? KtQualifiedExpression)?.takeIf { it.selectorExpression === sc.call }
                ?.expressionType?.let { mapType(it, enclosingType) }
                ?: sc.call.expressionType?.let { mapType(it, enclosingType) } ?: runtime.objectParameterizedType()
            val local = runtime.newLocalVariable("\$${sc.name}${scopeTemporaries++}", type,
                if (sc.safe) runtime.nullConstant() else runtime.newEmptyExpression())
            locals[local.simpleName()] = local
            emitted.add(runtime.newLocalVariableCreation(local))
            local
        } else null
        // provisional, renumbered by normalizeIndices; an `if`'s sub-blocks keep their last component, so numeric
        val provisional = "$index.${scopeBlocks++}"
        val statementIndex = if (sc.safe) "$provisional.0" else provisional
        // `use` wraps the body in `try (resource) { … }`: one level deeper
        val tryIndex = if (resource != null) if (sc.safe) "$statementIndex.0" else statementIndex else null
        val blockIndex = tryIndex?.let { "$it.0" } ?: statementIndex
        val body = (if (sc.function != null) {
            val direct = directCall(sc.function, listOfNotNull(bound?.let { variableExpression(it) }), functionType, method, locals)
                ?: return null
            val st = if (result != null && unitType == null) runtime.newExpressionAsStatement(runtime.newAssignment(
                         runtime.newVariableExpressionBuilder().setVariable(result).setSource(runtime.noSource()).build(), direct))
                     else runtime.newExpressionAsStatement(direct)
            runtime.newBlockBuilder().addStatement(indexed(st, "$blockIndex.0"))
                .apply { if (unitType != null) addStatement(unitAssignment(result!!, "$blockIndex.1")) }
                .setSource(runtime.noSource().withIndex(blockIndex)).build()
        } else lowerScopeLiteral(sc.lambda!!, result.takeIf { unitType == null }, method, scope, blockIndex) { opening ->
            // `(k, v) ->`: one creation of the entries, each reading its component from the bound receiver
            destructuring?.let { d ->
                val receiverLocal = bound ?: return@let null
                destructure(d.entries, { variableExpression(receiverLocal) }, d, method, opening).takeIf { it.isNotEmpty() }
                    ?.let { vs ->
                        val builder = runtime.newLocalVariableCreationBuilder().setLocalVariable(vs.first())
                        vs.drop(1).forEach { builder.addOtherLocalVariable(it) }
                        listOf(builder.setSource(runtime.noSource()).build())
                    }
            }.orEmpty()
        }.let { block ->
            // the Unit value after the body's statements; normalizeIndices renumbers the appended statement
            if (unitType == null) block
            else runtime.newBlockBuilder().addStatements(block.statements())
                .addStatement(unitAssignment(result!!, "$blockIndex.${block.statements().size}"))
                .setSource(block.source()).build()
        })
        .let { inner ->
            if (resource == null) inner
            else {
                val tried = runtime.newTryBuilder().addResource(indexed(resource!!, "$tryIndex+0")).setBlock(inner)
                    .setFinallyBlock(runtime.newBlockBuilder().setSource(runtime.noSource()).build())
                    .setSource(runtime.noSource().withIndex(tryIndex!!)).build()
                if (sc.safe) runtime.newBlockBuilder().setSource(runtime.noSource().withIndex(statementIndex))
                    .addStatement(tried).build() else tried
            }
        }
        if (sc.safe && bound != null) {
            val notNull = runtime.newUnaryOperator(listOf(), runtime.noSource(), runtime.logicalNotOperatorBool(),
                runtime.newEquals(variableExpression(bound), runtime.nullConstant()), runtime.precedenceUnary())
            emitted.add(runtime.newIfElseBuilder().setExpression(notNull).setIfBlock(body as Block)
                .setElseBlock(runtime.newBlockBuilder().setSource(runtime.noSource().withIndex("$provisional.1")).build())
                .setSource(runtime.noSource()).build())
        } else emitted.add(body)
        out.addAll(emitted)
        return if (sc.kind.valueIsReceiver) bound else result
    }

    /**
     * The body of an inlined scope LITERAL: its statements, the value to [result] when one is wanted. [prologue] builds
     * the statements that open it (a destructured parameter's entries), in the body's scope.
     */
    private fun KaSession.lowerScopeLiteral(lambda: KtLambdaExpression, result: Variable?, method: MethodInfo,
                                            scope: MutableMap<String, Variable>, blockIndex: String,
                                            prologue: (MutableMap<String, Variable>) -> List<Statement>): Block {
        val literal = lambda.functionLiteral
        inlinedLiterals.add(literal)
        inlinedResults[literal] = result
        return try {
            val statements = branchStatements(literal.bodyExpression)
            when {
                statements.any { returnsTo(it, literal) } -> scope.toMutableMap().let { inner ->
                    structuredScopeBody(statements, result, literal, method, inner, blockIndex, prologue(inner))
                }
                result != null -> convertAssigningBlock(result, lambda.bodyExpression, method, scope, blockIndex, prologue)
                else -> convertBlock(lambda.bodyExpression, method, scope, blockIndex, prologue)
            }
        } finally {
            inlinedLiterals.remove(literal)
            inlinedResults.remove(literal)
        }
    }

    /**
     * The call an inlined scope function makes of a FUNCTION VALUE (#98), with [arguments] (the bound receiver, if
     * any): `::C` is `new C(x)`, `r::m` is `r.m(x)`, a static or top-level `::f` is `f(x)`, an unbound `T::m` is
     * `x.m()`, any other value of a function type `f.invoke(x)`. Null where the shapes do not match: the scope
     * function then stays a call.
     */
    private fun KaSession.directCall(function: KtExpression, arguments: List<Expression>, functionType: KaFunctionType,
                                     method: MethodInfo, locals: Map<String, Variable>): Expression? {
        val returnType = mapReturnType(functionType.returnType, method.typeInfo(), method)
        fun call(obj: Expression?, callee: MethodInfo, args: List<Expression>): Expression? {
            if (callee.parameters().size != args.size) return null
            return runtime.newMethodCallBuilder().setObject(obj ?: staticQualifier(callee.typeInfo()))
                .setObjectIsImplicit(false).setMethodInfo(callee).setParameterExpressions(args)
                .setConcreteReturnType(if (returnType.isVoid) callee.returnType() else returnType)
                .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
        }
        (function as? KtCallableReferenceExpression)?.let { referenceCall(it, arguments, returnType, method, locals) }
            ?.let { return it }
        return when (val value = convertExpression(function, method, locals)) {
            is MethodReference -> {
                val callee = value.methodInfo()
                val scope = value.scope()
                when {
                    callee.isConstructor -> if (callee.parameters().size != arguments.size) null else
                        runtime.newConstructorCallBuilder().setConstructor(callee).setConcreteReturnType(returnType)
                            .setParameterExpressions(arguments).setDiamond(runtime.diamondNo()).setTypeArguments(listOf())
                            .setSource(runtime.noSource()).build()
                    callee.isStatic -> call(null, callee, arguments)
                    scope is TypeExpression -> arguments.firstOrNull()?.let { call(it, callee, arguments.drop(1)) }
                    else -> call(scope, callee, arguments)
                }
            }
            is VariableExpression -> value.parameterizedType().typeInfo()?.let { resolveCallee(members(it), "invoke", arguments) }
                ?.let { invoke -> call(value, invoke, arguments) }
            else -> null
        }
    }

    /**
     * A bound callable REFERENCE whose call the method-reference shapes of [directCall] miss (#98): one to a top-level
     * EXTENSION, `fileSystem::createFile` -- a lambda binding the facade static's first argument, as no Java method
     * reference can ([boundExtensionReference]) -- and one OMITTING a defaulted parameter, `fileSystem::delete` with
     * `delete(path, mustExist = false)`. kotlinc's adapter makes the call a call written `r.f(x)` makes: the receiver
     * first for an extension, an omitted argument filled as [callArguments] fills it (its zero value and the mask,
     * binding the declaration's `$default` where this project has one). Only for a receiver written in place and
     * stable, since kotlinc evaluates it at the reference and here it is read at the call; null otherwise.
     */
    private fun KaSession.referenceCall(function: KtCallableReferenceExpression, arguments: List<Expression>,
                                        returnType: ParameterizedType, method: MethodInfo,
                                        locals: Map<String, Variable>): Expression? {
        val fn = function.callableReference.mainReference.resolveToSymbol() as? KaNamedFunctionSymbol ?: return null
        val extension = fn.receiverParameter != null
        if (!extension && fn.valueParameters.size <= arguments.size) return null // a plain method reference
        if (fn.isSuspend || fn.valueParameters.any { it.isVararg } || (fn.psi as? KtNamedFunction)?.isLocal == true) return null
        if (extension && fn.containingDeclaration is KaClassSymbol) return null // a member extension
        val written = function.receiverExpression ?: return null
        if (!isStableReference(written)) return null
        if (explicitReceiverScope(written, method, locals)?.first is TypeExpression) return null // unbound, `T::m`
        if (arguments.size > fn.valueParameters.size) return null
        // the omitted parameters: each must have a default
        val declaring = declaringDefaults(fn)
        val masks = IntArray((fn.valueParameters.size + 31) / 32)
        val zeros = fn.valueParameters.withIndex().drop(arguments.size).map { (i, p) ->
            if (!p.hasDefaultValue && (declaring?.valueParameters?.get(i)?.psi as? KtParameter)?.defaultValue == null) return null
            masks[i / 32] = masks[i / 32] or (1 shl (i % 32))
            runtime.nullValue(mapType(p.returnType, method.typeInfo(), method))
        }
        val defaults = if (zeros.isEmpty()) null else defaultsOf(declaring?.psi)
        val tail = arguments + zeros + (if (defaults != null) masks.map { runtime.newInt(it) } else listOf())
        val receiver = convertExpression(written, method, locals)
        val name = fn.name.asString()
        val owner = if (extension) extensionFacade(fn) ?: with(typeMapper) { loadLibraryFacadeFor(fn) } ?: return null
                    else receiver.parameterizedType().typeInfo()?.let { members(it) } ?: return null
        val callArguments = if (extension) listOf(receiver) + tail else tail
        val callee = defaults ?: resolveCallee(owner, name, callArguments) ?: return null
        if (callee.parameters().size != callArguments.size) return null
        return runtime.newMethodCallBuilder().setObject(if (callee.isStatic) staticQualifier(callee.typeInfo()) else receiver)
            .setObjectIsImplicit(false).setMethodInfo(callee).setParameterExpressions(callArguments)
            .setConcreteReturnType(if (returnType.isVoid) callee.returnType() else returnType)
            .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
    }

    /**
     * <b>`return@let v` in an inlined body (#88 stage 2)</b>: the value goes to the scope's result local, and the rest
     * of the body must not run. kotlinc jumps; the CST could too (`L: { … break L; }`), but the analysis merges a
     * block as if it always completes (`Assignments.assignmentsRequiredForMerge`), so the assignment before the jump
     * would be overwritten by the one after it, and its value's links lost. So the rest moves into the other branch:
     * <pre>
     *   xs.let { if (it.isEmpty()) return@let 0; val n = it.size; n + 1 }
     *     ->   int $let0; { if (xs.isEmpty()) { $let0 = 0; } else { int n = xs.size; $let0 = n + 1; } }
     *   xs.let { val y = f(it) ?: return@let 0; y + 1 }
     *     ->   { Y $elvis0 = f(xs); if ($elvis0 == null) { $let0 = 0; } else { Y y = $elvis0; $let0 = y + 1; } }
     * </pre>
     * Only for a return that is a statement of the body, a branch of an `if` statement whose other branch then
     * takes the rest (or the body's tail, both branches its value), or the jump of a control-flow elvis
     * ([canStructure]); anywhere else (a loop, a `when`, a nested lambda) the scope function stays a call.
     */
    private fun KaSession.structuredScopeBody(statements: List<KtExpression>, target: Variable?, literal: KtFunctionLiteral,
                                              method: MethodInfo, locals: MutableMap<String, Variable>,
                                              blockIndex: String, prologue: List<Statement> = listOf()): Block {
        val block = runtime.newBlockBuilder().setSource(runtime.noSource().withIndex(blockIndex))
        val total = prologue.size + statements.size
        fun childIndexOf(k: Int) = "$blockIndex.${pad(k, total)}"
        prologue.forEachIndexed { k, st -> block.addStatement(indexed(st, childIndexOf(k))) }
        for ((j, annotated) in statements.withIndex()) {
            val s = unannotated(annotated)
            val childIndex = childIndexOf(prologue.size + j)
            val rest = statements.subList(j + 1, statements.size)
            fun plain() = (atStatement(childIndex) { loweredStatements(s, method, locals, childIndex) }
                ?: convertHoisting(s, method, locals, childIndex)).forEach { block.addStatement(it) }
            if (!returnsTo(s, literal)) {
                if (rest.isEmpty() && target != null) addAssigningTail(block, target, s, method, locals, childIndex)
                else plain()
                continue
            }
            val elvis = elvisGuardTo(s, literal)
            if (elvis != null) {
                // the guard, then what follows it (the declaration, or the tail's assignment) and the rest, in its else
                val lowered = (if (rest.isEmpty() && target != null && s === elvis)
                    controlFlowElvisLowering(s, method, locals, childIndex, assignTo = target)
                else controlFlowElvisLowering(s, method, locals, childIndex))
                    ?: error("canStructure admitted an elvis controlFlowElvisLowering refuses")
                val g = lowered.indexOfLast { it is IfElseStatement } // an inlined `?.let` on the left comes first
                lowered.take(g).forEach { block.addStatement(it) }
                val guard = lowered[g] as IfElseStatement
                block.addStatement(runtime.newIfElseBuilder().setExpression(guard.expression()).setIfBlock(guard.block())
                    .setElseBlock(structuredScopeBody(rest, target, literal, method, locals.toMutableMap(),
                        guard.elseBlock().source().index(), lowered.drop(g + 1)))
                    .setSource(guard.source()).build())
                break
            }
            if (s is KtIfExpression) {
                val hoisted = hoistNullSafeSpine(s, method, locals, childIndex)
                hoisted.forEach { block.addStatement(it) }
                val ifIndex = if (hoisted.isEmpty()) childIndex else hoistedStatementIndex(childIndex, hoisted.size)
                val condition = s.condition?.let { convertExpression(it, method, locals) }
                    ?: placeholder("k2-absent-condition", s)
                hoistedReads.clear()
                val thenList = branchStatements(s.then)
                val elseList = branchStatements(s.`else`)
                val (thenPart, elsePart) = when {
                    exits(thenList, literal) -> thenList to elseList + rest
                    exits(elseList, literal) -> thenList + rest to elseList
                    else -> thenList to elseList // the tail: each branch is the body's value
                }
                block.addStatement(runtime.newIfElseBuilder().setExpression(condition)
                    .setIfBlock(structuredScopeBody(thenPart, target, literal, method, locals.toMutableMap(), "$ifIndex.0"))
                    .setElseBlock(structuredScopeBody(elsePart, target, literal, method, locals.toMutableMap(), "$ifIndex.1"))
                    .setSource(source(s, ifIndex)).build())
                break
            }
            plain() // the return itself: [inlinedReturn] makes it the assignment; what follows it is dead
            break
        }
        return block.build()
    }

    /** Whether [structuredScopeBody] can lower every `return` to [literal] in [statements]; see there. */
    private fun canStructure(statements: List<KtExpression>, literal: KtFunctionLiteral): Boolean {
        for ((j, annotated) in statements.withIndex()) {
            val s = unannotated(annotated)
            if (!returnsTo(s, literal)) continue
            val rest = statements.subList(j + 1, statements.size)
            elvisGuardTo(s, literal)?.let { elvis ->
                return elvis.left?.let { !returnsTo(it, literal) } == true && canStructure(rest, literal)
            }
            if (s is KtReturnExpression && returnedLiteral(s) === literal)
                return s.returnedExpression.let { it == null || it !is KtTryExpression && !returnsTo(it, literal) }
            if (s !is KtIfExpression || s.condition?.let { returnsTo(it, literal) } != false) return false
            val thenList = branchStatements(s.then)
            val elseList = branchStatements(s.`else`)
            return when {
                exits(thenList, literal) -> canStructure(thenList, literal) && canStructure(elseList + rest, literal)
                exits(elseList, literal) -> canStructure(thenList + rest, literal) && canStructure(elseList, literal)
                rest.isEmpty() -> canStructure(thenList, literal) && canStructure(elseList, literal)
                else -> false
            }
        }
        return true
    }

    /** `val y = e ?: return@let v` (or the bare elvis, the body's tail) whose jump returns to [literal]. */
    private fun elvisGuardTo(s: KtExpression, literal: KtFunctionLiteral): KtBinaryExpression? {
        val elvis = when {
            isControlFlowElvis(s) -> s as KtBinaryExpression
            s is KtProperty && s.isLocal && isControlFlowElvis(s.initializer?.let { unannotated(it) }) ->
                unannotated(s.initializer!!) as KtBinaryExpression
            s is KtDestructuringDeclaration && isControlFlowElvis(s.initializer?.let { unannotated(it) }) ->
                unannotated(s.initializer!!) as KtBinaryExpression
            else -> return null
        }
        return elvis.takeIf { (it.right as? KtReturnExpression)?.let(::returnedLiteral) === literal }
    }

    /** Whether no statement after the last of [statements] runs: it returns, throws, or is an `if` both of whose branches do. */
    private fun exits(statements: List<KtExpression>, literal: KtFunctionLiteral): Boolean =
        when (val last = statements.lastOrNull()?.let { unannotated(it) }) {
            is KtReturnExpression, is KtThrowExpression -> true
            is KtIfExpression -> exits(branchStatements(last.then), literal) && exits(branchStatements(last.`else`), literal)
            else -> false
        }

    private fun branchStatements(branch: KtExpression?): List<KtExpression> = when (branch) {
        null -> listOf()
        is KtBlockExpression -> branch.statements
        else -> listOf(branch)
    }

    /** Whether [expression] is or contains a `return` to [literal]. */
    private fun returnsTo(expression: KtExpression, literal: KtFunctionLiteral): Boolean =
        (expression as? KtReturnExpression)?.let { returnedLiteral(it) === literal } == true
            || PsiTreeUtil.findChildrenOfType(expression, KtReturnExpression::class.java).any { returnedLiteral(it) === literal }

    /** The lambda a labelled `return@L` returns from: the nearest enclosing literal labelled `L`. */
    private fun returnedLiteral(statement: KtReturnExpression): KtFunctionLiteral? {
        val label = statement.getLabelName() ?: return null
        var element: PsiElement? = statement.parent
        while (element != null) {
            if (element is KtFunctionLiteral && label in lambdaLabels(element)) return element
            if (element is KtDeclarationWithBody && element !is KtFunctionLiteral || element is KtClassOrObject) return null
            element = element.parent
        }
        return null
    }

    /** A `return@let v` to an inlined literal ([structuredScopeBody]): `$let0 = v`, or `v` evaluated for nothing. */
    private fun inlinedReturn(statement: KtReturnExpression, value: Expression): Statement? {
        val literal = returnedLiteral(statement)?.takeIf { inlinedResults.containsKey(it) } ?: return null
        val target = inlinedResults[literal]
        return when {
            statement.returnedExpression == null -> runtime.newBlockBuilder().setSource(runtime.noSource()).build()
            target != null -> runtime.newExpressionAsStatement(runtime.newAssignment(runtime.newVariableExpressionBuilder().setVariable(target)
                .setSource(runtime.noSource()).build(), value))
            else -> runtime.newExpressionAsStatement(value)
        }
    }

    /** Function literals lowered into a loop body ([forEachLowering]), with that loop's label. */
    private val loopLiterals: java.util.IdentityHashMap<KtFunctionLiteral, String> = java.util.IdentityHashMap()
    private var forEachLoops = 0

    /**
     * `xs.forEach { x -> body }` (kotlin.collections, an Iterable or an array) -> `$forEach0: for (x : xs) body`, as
     * kotlinc compiles the inline function. ⛔ As a CALL with a lambda, the lambda's modification of its parameter did
     * not reach the collection's elements: `parts.forEach { it.bump() }` left `parts` unmodified while the `for` loop
     * and Java's `forEach` both modify it (fernflower's ExprProcessor.popNestedTypeAnnotation, maddi-mod#145). A bare
     * `return` in the literal already leaves the enclosing function, as from the loop; `return@forEach` is the next
     * element, `continue $forEach0` (labelled, so a loop inside the body does not take it). Not lowered: a literal
     * not written in place, a destructured parameter, a Map or a Sequence receiver, a safe call.
     */
    private fun KaSession.forEachLowering(statement: KtExpression, method: MethodInfo,
                                          locals: MutableMap<String, Variable>, index: String): List<Statement>? {
        val qualified = statement as? KtDotQualifiedExpression ?: return null
        val (resolved, literal) = loweredForEach(qualified) ?: return null
        val parameter = literal.valueParameters.singleOrNull()
        val name = parameter?.name ?: "it"
        val elementType = (resolved.partiallyAppliedSymbol.signature.valueParameters.singleOrNull()?.returnType
            as? KaFunctionType)?.parameterTypes?.singleOrNull()?.let { mapType(it, method.typeInfo()) }
            ?: runtime.objectParameterizedType()
        val loopVariable = hiding(runtime.newLocalVariable(name, elementType, runtime.newEmptyExpression()),
            parameter ?: literal, locals)
        parameter?.let { localDeclared(it, loopVariable) }
        val label = "\$forEach${forEachLoops++}"
        loopLiterals[literal] = label
        val loop = try {
            runtime.newForEachBuilder()
                .setInitializer(runtime.newLocalVariableCreation(loopVariable))
                .setExpression(convertExpression(qualified.receiverExpression, method, locals))
                .setBlock(convertBlock(literal.bodyExpression, method, locals + (name to loopVariable), "$index.0"))
                .setLabel(label)
                .setSource(source(statement, index)).build()
        } finally {
            loopLiterals.remove(literal)
        }
        return listOf(loop)
    }

    /**
     * [qualified] as a forEach [forEachLowering] lowers: the resolved call and its literal; null otherwise. Shared with
     * the `Ref` decision ([isAssignedInACapture]): a literal lowered into a loop captures nothing, as kotlinc inlines
     * it, so a `var` it assigns stays a plain local.
     */
    private fun KaSession.loweredForEach(qualified: KtDotQualifiedExpression): Pair<KaFunctionCall<*>, KtFunctionLiteral>? {
        val call = qualified.selectorExpression as? KtCallExpression ?: return null
        if (call.calleeExpression?.text != "forEach") return null
        val resolved = call.resolveToCall()?.singleFunctionCallOrNull() ?: return null
        val id = resolved.symbol.callableId ?: return null
        if (id.packageName.asString() != "kotlin.collections" || id.className != null) return null
        val receiverClass = (resolved.symbol.receiverParameter?.returnType as? KaClassType)?.classId?.asString()
            ?: return null
        if (receiverClass != "kotlin/collections/Iterable" && !receiverClass.endsWith("Array")) return null
        if (call.valueArguments.size != 1) return null
        val lambda = call.valueArguments.single().getArgumentExpression() as? KtLambdaExpression ?: return null
        val literal = lambda.functionLiteral
        if (literal.valueParameters.size > 1 || literal.valueParameters.singleOrNull()?.destructuringDeclaration != null) return null
        return resolved to literal
    }

    /** Whether [literal] is a statement-level forEach's, lowered into a loop: no capture. */
    private fun KaSession.isLoweredForEachLiteral(literal: KtFunctionLiteral): Boolean {
        val call = PsiTreeUtil.getParentOfType(literal, KtCallExpression::class.java, true) ?: return false
        val qualified = call.parent as? KtDotQualifiedExpression ?: return false
        if (qualified.selectorExpression !== call || qualified.parent !is KtBlockExpression) return false
        return loweredForEach(qualified)?.second === literal
    }

    /**
     * `e.also { v = it }`, v a local `var`: the literal [alsoAssignment] lowers into Java's assignment expression; null
     * otherwise. It is J2K's translation of `(v = e)`, typically in a loop condition, and kotlinc inlines it: as a call
     * with a lambda, v became a `Ref` holder and what e's call did to v's earlier value no longer reached where that
     * value came from (fernflower's `getMaxBreakLift`, maddi-mod#145).
     */
    private fun KaSession.alsoAssignmentLiteral(qualified: KtDotQualifiedExpression): KtFunctionLiteral? {
        val call = qualified.selectorExpression as? KtCallExpression ?: return null
        if (call.calleeExpression?.text != "also" || call.valueArguments.size != 1) return null
        val lambda = call.valueArguments.single().getArgumentExpression() as? KtLambdaExpression ?: return null
        val literal = lambda.functionLiteral
        val parameter = literal.valueParameters.singleOrNull()
        if (literal.valueParameters.size > 1 || parameter?.destructuringDeclaration != null) return null
        val assignment = literal.bodyExpression?.statements?.singleOrNull() as? KtBinaryExpression ?: return null
        if (assignment.operationToken != KtTokens.EQ) return null
        val target = assignment.left as? KtNameReferenceExpression ?: return null
        val value = assignment.right as? KtNameReferenceExpression ?: return null
        if (value.getReferencedName() != (parameter?.name ?: "it")) return null
        if (target.mainReference.resolveToSymbol() !is KaLocalVariableSymbol) return null
        val id = call.resolveToCall()?.singleFunctionCallOrNull()?.symbol?.callableId ?: return null
        if (id.packageName.asString() != "kotlin" || id.className != null) return null
        return literal
    }

    /** [qualified] as Java's assignment expression `(v = e)`, when [alsoAssignmentLiteral] recognises it. */
    private fun KaSession.alsoAssignment(qualified: KtDotQualifiedExpression, method: MethodInfo,
                                         locals: Map<String, Variable>): Expression? {
        val literal = alsoAssignmentLiteral(qualified) ?: return null
        val name = ((literal.bodyExpression!!.statements.single() as KtBinaryExpression).left as KtNameReferenceExpression)
            .getReferencedName()
        val variable = locals[name] ?: return null
        val value = convertExpression(qualified.receiverExpression, method, locals)
        return runtime.newAssignmentBuilder()
            .setTarget(runtime.newVariableExpressionBuilder().setVariable(variable).setSource(runtime.noSource()).build())
            .setValue(value).setSource(source(qualified, "-")).build()
    }

    /** Function literals lowered into a labelled block ([runBlockLowering]), with that block's label. */
    private val blockLiterals: java.util.IdentityHashMap<KtFunctionLiteral, String> = java.util.IdentityHashMap()
    private var runBlocks = 0

    /**
     * `run sw@ { … return@sw … }` as a statement, its value discarded -> the labelled block `sw: { … break sw; … }`, as
     * kotlinc inlines `run`. It is J2K's translation of a `switch` whose case `break`s out of it, the `return@sw` deep
     * in a `when` branch where [structuredScopeBody] cannot move the rest. ⛔ As a CALL with a lambda, what the lambda
     * did to a captured local did not reach where that local came from: fernflower's ExprProcessor.processBlock
     * pushes onto `data.getStack()` inside `run switch1@ { when (opcode) { … } }`, and `data` stayed unmodified in
     * Kotlin only (maddi-mod#145). A bare `return` inside still leaves the enclosing function. `T.run` with no explicit
     * receiver (inside a class, what `run { }` resolves to) has the enclosing `this` as its receiver: the same
     * program. Not lowered: a `return@sw v` with a value, a literal with parameters, an explicit receiver.
     */
    private fun KaSession.runBlockLowering(statement: KtExpression, method: MethodInfo,
                                           locals: MutableMap<String, Variable>, index: String): List<Statement>? {
        val (literal, sourceLabel) = runBlockLiteral(statement) ?: return null
        val label = sourceLabel ?: "\$run${runBlocks++}"
        blockLiterals[literal] = label
        val body = try {
            convertBlock(literal.bodyExpression, method, locals, index)
        } finally {
            blockLiterals.remove(literal)
        }
        return listOf(runtime.newBlockBuilder().addStatements(body.statements()).setLabel(label)
            .setSource(source(statement, index)).build())
    }

    /** [statement] as [runBlockLowering] lowers it: the literal and its explicit label (null: none); null otherwise. */
    private fun KaSession.runBlockLiteral(statement: KtExpression): Pair<KtFunctionLiteral, String?>? {
        val call = statement as? KtCallExpression ?: return null
        if (call.calleeExpression?.text != "run" || call.valueArguments.size != 1) return null
        val argument = call.valueArguments.single().getArgumentExpression() ?: return null
        val labelled = argument as? KtLabeledExpression
        val lambda = (labelled?.baseExpression ?: argument) as? KtLambdaExpression ?: return null
        val literal = lambda.functionLiteral
        if (literal.valueParameters.isNotEmpty() || literal.hasParameterSpecification()) return null
        val symbol = call.resolveToCall()?.singleFunctionCallOrNull()?.symbol ?: return null
        val id = symbol.callableId ?: return null
        if (id.packageName.asString() != "kotlin" || id.className != null) return null
        val returns = PsiTreeUtil.findChildrenOfType(literal, KtReturnExpression::class.java)
            .filter { returnedLiteral(it) === literal }
        if (returns.any { it.returnedExpression != null }) return null
        return literal to labelled?.getLabelName()
    }

    /** Whether [literal] is a statement-level `run`'s, lowered into a labelled block: no capture. */
    private fun KaSession.isRunBlockLiteral(literal: KtFunctionLiteral): Boolean {
        val call = PsiTreeUtil.getParentOfType(literal, KtCallExpression::class.java, true) ?: return false
        if (call.parent !is KtBlockExpression) return false
        return runBlockLiteral(call)?.first === literal
    }

    /** Whether [literal] is lowered: a statement-level forEach's (a loop), an `also` assignment's, a `run` block's. No capture. */
    private fun KaSession.isLoweredLiteral(literal: KtFunctionLiteral): Boolean {
        if (isLoweredForEachLiteral(literal) || isRunBlockLiteral(literal)) return true
        val call = PsiTreeUtil.getParentOfType(literal, KtCallExpression::class.java, true) ?: return false
        val qualified = call.parent as? KtDotQualifiedExpression ?: return false
        return qualified.selectorExpression === call && alsoAssignmentLiteral(qualified) === literal
    }

    /** A statement that IS a scope call, its value discarded (`sb.apply { … }`, `x?.let { f(it) }`): the inlined body alone. */
    private fun KaSession.scopeCallStatementLowering(statement: KtExpression, method: MethodInfo,
                                                     locals: MutableMap<String, Variable>, index: String): List<Statement>? {
        if (scopeCall(statement) == null) return null
        val hoisted = hoistNullSafeSpine(statement, method, locals, index, valueDiscarded = true)
        val discarded = discardedScopeStatements.remove(statement)
        if (!discarded) {
            // not inlined after all: the ordinary path, which reads whatever was hoisted
            if (hoisted.isEmpty()) { hoistedReads.clear(); return null }
            val converted = convertStatement(statement, method, locals, hoistedStatementIndex(index, hoisted.size))
            hoistedReads.clear()
            return hoisted + converted
        }
        hoistedReads.clear()
        return hoisted
    }

    /**
     * The temporaries a TAIL expression's spine needs, and the index the tail itself then takes. A block's
     * or a lambda's value is evaluated unconditionally, so hoisting above it is safe — and it is where the
     * worst chains live: detekt's 32× site is the result expression of an `analyze(this) { … }` lambda.
     * ⚠ The caller must convert the tail while [hoistedReads] is still populated, and clear it afterwards.
     */
    private fun KaSession.hoistBefore(expression: KtExpression, method: MethodInfo,
                                      locals: MutableMap<String, Variable>,
                                      index: String, anyRootElvis: Boolean = false,
                                      valueDiscarded: Boolean = false): Pair<List<Statement>, String> {
        // the tail's own elvis only when its right operand is a scope function (#98): one with a jump or a `try`
        // has its own conversions (controlFlowElvisLowering, addAssigningTail); an expression body's returned value
        // takes any
        val hoisted = hoistNullSafeSpine(expression, method, locals, index, valueDiscarded, anyRootElvis, tail = true)
        return hoisted to if (hoisted.isEmpty()) index else hoistedStatementIndex(index, hoisted.size)
    }

    /**
     * One statement, preceded by whatever temporaries its null-safe spine needs ([hoistNullSafeSpine]).
     * Almost always a list of one: only a chain like `a?.b?.c` or `f() ?: d` produces anything to hoist.
     */
    private fun KaSession.convertHoisting(annotated: KtExpression, method: MethodInfo,
                                          locals: MutableMap<String, Variable>,
                                          index: String): List<Statement> {
        val s = unannotated(annotated)
        // a statement's own value is discarded: `a?.invoke() ?: run { … }` is an `if` and nothing after it
        val hoisted = hoistNullSafeSpine(s, method, locals, index, valueDiscarded = true)
        if (discardedScopeStatements.remove(s)) {
            hoistedReads.clear()
            return withRefInit(s, hoisted, index)
        }
        if (hoisted.isEmpty()) {
            hoistedReads.clear()
            return withRefInit(s, listOf(convertStatement(s, method, locals, index)), index)
        }
        // the conversion below READS the temporaries, through hoistedReads; clear it after, never before
        val statement = convertStatement(s, method, locals, hoistedStatementIndex(index, hoisted.size))
        hoistedReads.clear()
        return withRefInit(s, hoisted + statement, index)
    }

    /**
     * <b>`b?.f()` alone on a line is an `if`, not a ternary.</b>
     *
     * <p>A safe call lowers to `(b == null) ? null : b.f()`. In VALUE position that is right. In STATEMENT
     * position, where the value is discarded and the selector may return `Unit`, it produces a conditional
     * whose arms are a null constant and a <b>void call</b> — a shape Java cannot write, and one the
     * modification analysis does not follow: measured, `b?.next()?.add(t)` left the parameter
     * {@code unmodified=true} while the hand-written Java equivalent said {@code false}. The parse was
     * clean, prep isolated nothing, and the census saw no hole. Only comparing the VERDICT against the Java
     * the lowering claims to produce could show it (`TestLoweredShapesVsJava`).
     *
     * <p>So: `if (b != null) b.f();`, with the receiver spine hoisted as everywhere else.
     */
    private fun KaSession.safeCallAsStatementLowering(statement: KtExpression, method: MethodInfo,
                                                      locals: MutableMap<String, Variable>,
                                                      index: String): List<Statement>? {
        if (statement !is KtSafeQualifiedExpression) return null
        val receiverPsi = statement.receiverExpression
        // ⚠ the WHOLE safe call, not its receiver: the node whose tested operand needs a temporary is this
        // one, and walking from the receiver skips exactly that. Measured by the probe -- the receiver
        // ternary was still inlined twice, in the condition and in the call.
        val hoisted = hoistNullSafeSpine(statement, method, locals, index, valueDiscarded = true)
        // its arguments' statements in the guard ([lowerSafeCall]): the guard is the statement
        if (discardedScopeStatements.remove(statement)) { hoistedReads.clear(); return hoisted }
        val callIndex = if (hoisted.isEmpty()) index else hoistedStatementIndex(index, hoisted.size)
        val receiver = convertExpression(receiverPsi, method, locals)
        unwrappedSafeCalls[statement] = true
        val call = try {
            convertExpression(statement, method, locals)
        } finally {
            unwrappedSafeCalls.remove(statement)
            hoistedReads.clear()
        }
        val notNull = runtime.newUnaryOperator(listOf(), runtime.noSource(), runtime.logicalNotOperatorBool(),
            runtime.newEquals(receiver, runtime.nullConstant()), runtime.precedenceUnary())
        val guarded = runtime.newIfElseBuilder()
            .setExpression(notNull)
            .setIfBlock(runtime.newBlockBuilder().setSource(runtime.noSource().withIndex("$callIndex.0"))
                .addStatement(indexed(runtime.newExpressionAsStatement(call), "$callIndex.0.0")).build())
            .setElseBlock(runtime.newBlockBuilder()
                .setSource(runtime.noSource().withIndex("$callIndex.1")).build())
            .setSource(source(statement, callIndex))
            .build()
        return hoisted + guarded
    }

    /**
     * <b>`x?.let { m[k] = it } ?: run { m.remove(k) }`</b>, alone on a line: a scope function whose body yields `Unit`
     * is never null once it has run, so the right operand runs exactly when `x` is null. An `if`/`else`, with both
     * bodies inlined (Exposed's AbstractQuery.comment, #98):
     * <pre>
     *   if (!(x == null)) { m.put(k, x); } else { m.remove(k); }
     * </pre>
     */
    private fun KaSession.unitScopeElvisLowering(statement: KtExpression, method: MethodInfo,
                                                 locals: MutableMap<String, Variable>, index: String): List<Statement>? {
        if (statement !is KtBinaryExpression || statement.operationToken != KtTokens.ELVIS) return null
        val left = KtPsiUtil.safeDeparenthesize(statement.left ?: return null) as? KtSafeQualifiedExpression ?: return null
        val right = statement.right ?: return null
        val sc = scopeCall(left)?.takeIf { it.safe && !it.kind.valueIsReceiver } ?: return null
        if ((sc.lambda?.expressionType as? KaFunctionType)?.returnType?.isUnitType != true) return null
        // only a receiver the guard can read directly: then the lowered call is one `if`, with nothing after it
        if (!isStableReference(left.receiverExpression)) return null
        val lowered = scopeCallStatementLowering(left, method, locals, index) ?: return null
        // any other shape is left to the lowerings after this one
        val guard = (lowered.singleOrNull() as? IfElseStatement)?.takeIf { it.elseBlock().isEmpty } ?: return null
        val guardIndex = guard.source().index()
        return listOf(runtime.newIfElseBuilder().setExpression(guard.expression()).setIfBlock(guard.block())
            .setElseBlock(convertBlock(right, method, locals, "$guardIndex.1"))
            .setSource(source(statement, guardIndex)).build())
    }

    /**
     * The two statement-level lowerings, in one place. ⚠ A statement list lives in FOUR places — a block
     * body, a lambda body, and the branch blocks of a value-yielding `try`/`if` — and a lowering that
     * reaches only the first sees a fraction of the sites: measured on detekt, all four remaining
     * `try`-as-a-value sites were outside {@code statementsToBlock} (three expression bodies, one inside a
     * lambda), so the first cut of this removed <b>none</b> of them.
     */
    private fun KaSession.loweredStatements(annotated: KtExpression, method: MethodInfo,
                                            locals: MutableMap<String, Variable>,
                                            index: String): List<Statement>? {
        val s = unannotated(annotated)
        return (unitReturnLowering(s, method, locals, index)
            ?: controlFlowElvisLowering(s, method, locals, index)
            ?: unitScopeElvisLowering(s, method, locals, index)
            ?: arrayInitLowering(s, method, locals, index)
            ?: destructuringLowering(s, method, locals, index)
            ?: statementAsValueLowering(s, method, locals, index)
            ?: scopeCallStatementLowering(s, method, locals, index)
            ?: forEachLowering(s, method, locals, index)
            ?: runBlockLowering(s, method, locals, index)
            ?: safeCallAsStatementLowering(s, method, locals, index))
            ?.let { withRefInit(s, it, index) }
    }

    /** `return f(x)` in a function that is `void` on the JVM: the statement `f(x)`, then `return` (#240). */
    private fun KaSession.unitReturnLowering(statement: KtExpression, method: MethodInfo,
                                             locals: MutableMap<String, Variable>, index: String): List<Statement>? {
        if (statement !is KtReturnExpression || !returnsVoid(statement)) return null
        val value = statement.returnedExpression ?: return null
        if (value.expressionType?.isUnitType != true) return null // `return error("…")` has no value to drop
        val evaluated = if (evaluatesNothing(value)) listOf()
            else loweredStatements(value, method, locals, "$index.0") ?: convertHoisting(value, method, locals, "$index.0")
        return evaluated + indexed(returnStatement(statement, runtime.newEmptyExpression()), "$index.1")
    }

    private fun KaSession.returnsVoid(statement: KtReturnExpression): Boolean =
        (returnedLiteral(statement)?.let { ((it.parent as? KtLambdaExpression)?.expressionType as? KaFunctionType)?.returnType }
            ?: (PsiTreeUtil.getParentOfType(statement, KtDeclarationWithBody::class.java, true, KtClassOrObject::class.java)
                .let { if (it is KtFunctionLiteral) generateSequence<PsiElement>(it) { e -> e.parent }
                    .firstOrNull { e -> e is KtDeclarationWithBody && e !is KtFunctionLiteral } else it }
                as? KtDeclaration)?.let { (it.symbol as? KaCallableSymbol)?.returnType })
            ?.let { with(typeMapper) { isVoidReturn(it) } } == true

    /**
     * `@Suppress("…") expr` -> `expr`: an annotation on an EXPRESSION is for the compiler and linters (detekt's 18 are
     * all `@Suppress`); it has no run-time meaning, and Java cannot write one.
     */
    private fun unannotated(expression: KtExpression): KtExpression =
        generateSequence(expression) { (it as? KtAnnotatedExpression)?.baseExpression }.last()

    /**
     * `val (a, b) = f()`: kotlinc evaluates the initializer ONCE, into a temporary, and reads each component from it.
     * Converting it once per entry evaluated it once per entry (and shared one node between two parents, which #32
     * forbids): `val (l, r) = when { … }` printed the whole `when` twice. A stable reference needs no temporary.
     */
    private fun KaSession.destructuringLowering(statement: KtExpression, method: MethodInfo,
                                                locals: MutableMap<String, Variable>, index: String): List<Statement>? {
        if (statement !is KtDestructuringDeclaration) return null
        val initializer = statement.initializer ?: return null
        if (isStableReference(initializer)) return null
        val type = initializer.expressionType?.let { mapType(it, method.typeInfo()) } ?: runtime.objectParameterizedType()
        val name = "\$destructured${destructuringTemporaries++}"
        // `val (a, b) = @Suppress(…) if (c) { … } else … ?: return false`: assigned in each branch
        val valueIf = (unannotated(initializer) as? KtIfExpression)?.takeIf { it.needsStatementForm() }
        val temporary = runtime.newLocalVariable(name, type,
            if (valueIf != null) runtime.newEmptyExpression() else convertExpression(initializer, method, locals))
        locals[name] = temporary
        val read = { runtime.newVariableExpressionBuilder().setVariable(temporary).setSource(runtime.noSource()).build() as Expression }
        if (valueIf != null) return listOf(indexed(runtime.newLocalVariableCreation(temporary), "$index.0"),
            convertValueIf(valueIf, method, locals, "$index.1", returning = false, assignTo = temporary),
            indexed(destructuringStatement(statement, read, method, locals), "$index.2"))
        return listOf(indexed(runtime.newLocalVariableCreation(temporary), "$index.0"),
            indexed(destructuringStatement(statement, read, method, locals), "$index.1"))
    }

    /** `if (c) { … } else { … }` in the position of a VALUE: each branch returns or assigns its tail. */
    private fun KaSession.convertValueIf(statement: KtIfExpression, method: MethodInfo,
                                         locals: MutableMap<String, Variable>, index: String,
                                         returning: Boolean, assignTo: Variable?): Statement =
        runtime.newIfElseBuilder()
            .setExpression(statement.condition?.let { convertExpression(it, method, locals) }
                ?: placeholder("k2-absent-condition", statement))
            .setIfBlock(convertValueBlock(statement.then, method, locals, "$index.0", returning, assignTo))
            .setElseBlock(convertValueBlock(statement.`else`, method, locals, "$index.1", returning, assignTo))
            .setSource(source(statement, index)).build()

    /** A block in the position of a VALUE: its tail returns, assigns to [assignTo], or is plain. */
    private fun KaSession.convertValueBlock(body: KtExpression?, method: MethodInfo,
                                            locals: Map<String, Variable>, blockIndex: String,
                                            returning: Boolean, assignTo: Variable?): Block = when {
        assignTo != null -> convertAssigningBlock(assignTo, body, method, locals, blockIndex)
        returning -> convertReturningBlock(body, method, locals, blockIndex)
        else -> convertBlock(body, method, locals, blockIndex)
    }

    /**
     * <b>`x ?: return v` and `x ?: throw E()` — an elvis whose right-hand side transfers control.</b> Kotlin
     * writes it as an expression; the CST has no expression that leaves the method, which is why these were
     * `k2-unsupported-expr:KtReturnExpression` (270 on detekt, the largest construct kind after blocks).
     *
     * <h2>The lowering</h2>
     * <pre>
     *   val t = s ?: return 0      ->   if (s == null) return 0;
     *                                   val t = s;
     * </pre>
     * No temporary is needed in these positions: the guard tests the value and the declaration names it, as
     * kotlinc's own lowering does. ⚠ The left operand is converted TWICE, deliberately — the CST is a tree
     * and sharing a node makes every walker visit its statements twice (#32), which is the rule the elvis
     * expression conversion already follows.
     *
     * <h2>⛔ Only where the lowering cannot move an evaluation</h2>
     * The elvis must BE the statement, the whole initializer, or the whole returned value. `f(a(), x ?: return)`
     * is excluded: hoisting the guard would run the check before `a()`, which the source runs after. Those keep
     * their placeholder and stay counted, exactly as {@code cannotBePassed} leaves what it cannot prove.
     *
     * <h2>A labelled return is the lambda's, not this function's</h2>
     * `?: return@mapNotNull null` leaves a LAMBDA. The guard's jump is converted by the ordinary statement path,
     * so [returnStatement] gives it the exit levels the label resolves to (0 for the lambda itself, N for a
     * non-local return): the lowered return lands where the source's does. As a lambda's RESULT expression the
     * elvis is lowered with [returnValue] (`x ?: return v` is the lambda's `if (x == null) return v; return x;`).
     */
    private fun KaSession.controlFlowElvisLowering(statement: KtExpression, method: MethodInfo,
                                                   locals: MutableMap<String, Variable>,
                                                   index: String, returnValue: Boolean = false,
                                                   assignTo: Variable? = null,
                                                   yieldValue: Boolean = false): List<Statement>? {
        val elvis = when {
            isControlFlowElvis(statement) -> statement as KtBinaryExpression
            // an annotation on the initializer (`= @Suppress("…") if (…) a else null ?: return false`) annotates the
            // elvis; it carries nothing the lowering needs, and hid the elvis from it
            statement is KtProperty && statement.isLocal && isControlFlowElvis(statement.initializer?.let { unannotated(it) }) ->
                unannotated(statement.initializer!!) as KtBinaryExpression
            // `val (a, b) = f() ?: return`
            statement is KtDestructuringDeclaration && isControlFlowElvis(statement.initializer?.let { unannotated(it) }) ->
                unannotated(statement.initializer!!) as KtBinaryExpression
            statement is KtReturnExpression && isControlFlowElvis(statement.returnedExpression) ->
                statement.returnedExpression as KtBinaryExpression
            // `x = f() ?: return false`
            statement is KtBinaryExpression && statement.operationToken == KtTokens.EQ && isControlFlowElvis(statement.right) ->
                statement.right as KtBinaryExpression
            else -> return null
        }
        val left = elvis.left ?: return null
        val control = elvis.right ?: return null
        // [returnValue]: the elvis is a function's EXPRESSION body, `fun f() = x ?: throw E()` -- its value returned
        // [assignTo]: the elvis is the tail of a branch of a value `if`, `target = x ?: return false`
        // [yieldValue]: the elvis is a `when` arm's value, `is T -> left ?: return false`
        val isWholeStatement = statement === elvis && !returnValue && assignTo == null && !yieldValue

        // ⛔ The left operand is needed TWICE -- to test for null, and as the value. Converting it twice
        // EVALUATES it twice, which for `f() ?: return` means two calls where the source has one: a CST that
        // is well formed and says something the source does not, invisible to the placeholder census.
        // Measured before this was fixed: 190 such sites on detekt, 3 on coil. So a left operand that is not
        // a stable reference is bound to a temporary first, exactly as a hand-written Java version would.
        val statements = ArrayList<Statement>()
        // `x?.let { … } ?: return`: the left operand is evaluated first and unconditionally, so a scope function there
        // is inlined like one on a statement's spine (#88); its value is the tested temporary
        val lowered = ArrayList<Statement>()
        val scopeValue = scopeCall(KtPsiUtil.safeDeparenthesize(left))
            ?.let { sc -> lowerScopeCall(sc, method, locals, "$index.0", true, lowered) }
        lowered.forEachIndexed { i, st -> statements.add(indexed(st, "$index.0.${pad(i, lowered.size)}")) }
        val needsTemporary = scopeValue == null && !isWholeStatement && !isStableReference(left)
        val leftValue: () -> Expression = if (scopeValue != null) {
            { runtime.newVariableExpressionBuilder().setVariable(scopeValue).setSource(runtime.noSource()).build() }
        } else if (!needsTemporary) {
            { convertExpression(left, method, locals) }   // a name/this/dotted chain: re-reading it is free
        } else {
            val type = left.expressionType?.let { mapType(it, method.typeInfo()) }
                ?: runtime.objectParameterizedType()
            val name = "\$elvis${elvisTemporaries++}"
            // a left operand that needs statements of its own, `a ?: run { … } ?: error(…)` (Exposed's `dialect by
            // lazy`, #98): they come first, as for any value evaluated unconditionally ([hoistBefore]); the
            // temporary takes the index after them
            val probe = Linearization(method, locals, "$index.0", ArrayList(), left, rootDiscarded = false, anyRootElvis = true)
            val (hoisted, temporaryIndex) = if (needsStatements(left, probe)) {
                hoistBefore(left, method, locals, "$index.0", anyRootElvis = true)
            } else listOf<Statement>() to "$index.0"
            statements.addAll(hoisted)
            val temporary = runtime.newLocalVariable(name, type, convertExpression(left, method, locals))
            hoistedReads.clear()
            locals[name] = temporary
            statements.add(indexed(runtime.newLocalVariableCreation(temporary), temporaryIndex))
            val read = { runtime.newVariableExpressionBuilder().setVariable(temporary)
                .setSource(runtime.noSource()).build() as Expression }
            read
        }
        // with a temporary the guard is the SECOND statement, so the indexes shift by one
        val guardIndex = when {
            isWholeStatement && scopeValue == null -> index
            needsTemporary || scopeValue != null -> "$index.1"
            else -> "$index.0"
        }
        val guard = runtime.newIfElseBuilder()
            .setExpression(runtime.newEquals(leftValue(), runtime.nullConstant()))
            .setIfBlock(statementsToBlock(listOf(control), method, locals, "$guardIndex.0"))
            .setElseBlock(runtime.newBlockBuilder()
                .setSource(runtime.noSource().withIndex("$guardIndex.1")).build())
            .setSource(source(elvis, guardIndex))
            .build()
        statements.add(guard)
        if (isWholeStatement) return statements
        val raw = if (returnValue) runtime.newReturnStatement(leftValue())
        else if (yieldValue) runtime.newYieldBuilder().setExpression(leftValue()).setSource(runtime.noSource()).build()
        else if (assignTo != null) runtime.newExpressionAsStatement(runtime.newAssignment(
            runtime.newVariableExpressionBuilder().setVariable(assignTo).setSource(runtime.noSource()).build(), leftValue()))
        else when (statement) {
            // each entry reads the (guarded) value: a fresh read of the temporary, or of the stable reference
            is KtDestructuringDeclaration -> destructuringStatement(statement, leftValue, method, locals)
            is KtProperty -> localVariableCreation(statement, method, locals, leftValue())
            is KtReturnExpression -> returnStatement(statement, leftValue())
            is KtBinaryExpression -> assignmentStatement(statement, leftValue(), method, locals)
            else -> return null
        }
        val whole = source(statement, if (needsTemporary || scopeValue != null) "$index.2" else "$index.1")
        val detailed = raw.source()?.detailedSources()
        statements.add(raw.withSource(if (detailed == null) whole else whole.withDetailedSources(detailed)))
        return statements
    }

    /**
     * <b>`val v = try { … } catch { … }` and `val v = if (c) { …; e } else { … }` — a STATEMENT used as a
     * value.</b> The CST has neither as an expression, so the declaration is split from the assignment and
     * each branch assigns into it, which is the shape Java writes by hand and kotlinc compiles to:
     * <pre>
     *   val v = try { X } catch (e) { Y }   ->   T v;
     *                                            try { v = X } catch (e) { v = Y }
     * </pre>
     * ⚠ Only for a branch the expression path cannot already handle: a single-expression `if` branch became
     * an `InlineConditional` in §7.12 and stays one, which is the better node. This picks up what is left —
     * a block of several statements, and every `try`.
     */
    private fun KaSession.statementAsValueLowering(statement: KtExpression, method: MethodInfo,
                                                   locals: MutableMap<String, Variable>,
                                                   index: String): List<Statement>? {
        // `return if (c) { …; a } else { …; b }` / `return try { … }`: each branch returns its tail, as an
        // expression-bodied function's does. Only a plain `return` of a FUNCTION: in a lambda it is non-local.
        if (statement is KtReturnExpression && statement.getTargetLabel() == null
            && PsiTreeUtil.getParentOfType(statement, KtDeclarationWithBody::class.java) !is KtFunctionLiteral) {
            return when (val returned = statement.returnedExpression) {
                is KtIfExpression if returned.hasAMultiStatementBranch() ->
                    listOf(convertValueIf(returned, method, locals, index, returning = true, assignTo = null))
                is KtTryExpression ->
                    listOf(convertTry(returned, method, locals, index, returning = true).withSource(source(returned, index)))
                else -> null
            }
        }
        if (statement !is KtProperty || !statement.isLocal) return null
        val initializer = statement.initializer
        val needsLowering = initializer is KtTryExpression
                || (initializer is KtIfExpression && initializer.needsStatementForm())
        if (!needsLowering) return null
        // the declaration, WITHOUT an initializer: a local that is assigned in each branch, as Java writes it
        val declaration = localVariableCreation(statement, method, locals, runtime.newEmptyExpression())
        val target = locals[statement.name ?: "_"] ?: return null
        val body = when (initializer) {
            // ⚠ stamped here: `convertTry` sets no index of its own — the normal path gets one from
            // `convertStatement` afterwards, and prepwork reads `source().index()` on every statement
            is KtTryExpression -> convertTry(initializer, method, locals, "$index.1", assignTo = target)
                .withSource(source(initializer, "$index.1"))
            is KtIfExpression -> convertValueIf(initializer, method, locals, "$index.1",
                returning = false, assignTo = target)
            else -> return null
        }
        val whole = source(statement, "$index.0")
        val detailed = declaration.source()?.detailedSources()
        return listOf(
            declaration.withSource(if (detailed == null) whole else whole.withDetailedSources(detailed)),
            body)
    }

    /**
     * A value `if` the expression arm cannot take: a multi-statement branch, or a branch that is a jump elvis. Kotlin
     * binds `if (a) x else if (b) y else { null } ?: return false` as `else (if (b) y else { null }) ?: return false`,
     * so the elvis is the outer ELSE branch (detekt MissingUseCall).
     */
    private fun KtIfExpression.needsStatementForm(): Boolean = hasAMultiStatementBranch() || listOf(then, `else`).any { branch ->
        val single = (branch as? KtBlockExpression)?.statements?.singleOrNull() as? KtExpression ?: branch
        isControlFlowElvis(single) || single is KtTryExpression || (single is KtIfExpression && single.needsStatementForm())
            // a branch that LEAVES, `else { throw E() }` (Exposed's MysqlDataTypeProvider): no expression form
            || single is KtThrowExpression || single is KtReturnExpression || single is KtBreakExpression
            || single is KtContinueExpression
    }

    /** A branch that is a block of anything but one expression — what §7.12's expression arm cannot take. */
    private fun KtIfExpression.hasAMultiStatementBranch(): Boolean =
        listOf(then, `else`).any { branch ->
            branch is KtBlockExpression && (branch.statements.size != 1
                    || branch.statements.single() !is KtExpression
                    || branch.statements.single() is KtDeclaration)
        }

    /** An elvis whose right-hand side leaves the method: `?: return v` (unlabelled) or `?: throw E()`. */
    /**
     * Whether re-evaluating [expression] is free of consequence: a name, `this`, a constant, or a dotted
     * chain of those. Anything else — a call, an index, a constructor — must not be evaluated twice.
     */
    private fun KaSession.rightIsScopeCall(elvis: KtBinaryExpression): Boolean =
        elvis.right?.let { KtPsiUtil.safeDeparenthesize(unannotated(it)) }?.let { scopeCall(it) } != null

    private fun KaSession.hasNoExpressionForm(expression: KtExpression?): Boolean = when (val e = expression?.let { unannotated(it) }) {
        is KtThrowExpression, is KtReturnExpression, is KtContinueExpression, is KtBreakExpression, is KtTryExpression -> true
        // `a ?: b.also { … }`: a scope function's body runs only when `a` is null, so it is inlined into that branch (#98)
        is KtDotQualifiedExpression, is KtSafeQualifiedExpression -> scopeCall(e) != null
        is KtCallExpression -> isThrowingCall(e) || scopeCall(e) != null
        is KtIfExpression -> e.needsStatementForm()
        is KtParenthesizedExpression -> hasNoExpressionForm(e.expression)
        is KtBinaryExpression -> e.operationToken == KtTokens.ELVIS && hasNoExpressionForm(e.right)
        else -> false
    }

    /**
     * <b>`val a = IntArray(n) { i -> v }`</b>: kotlinc inlines the init lambda into a filling loop, and so does this:
     * <pre>
     *   int[] a = new int[n];
     *   int $i0 = 0;
     *   while ($i0 < a.length) { a[$i0] = v; $i0++; }
     * </pre>
     * with the lambda's parameter (`it`, or its name) read as the index. Only for a local `val`/`var` initialized by
     * a Kotlin array class's constructor (`Array`, `IntArray`, …) whose lambda is ONE statement: a value, or
     * `return@Label v`. Any other shape keeps the `k2-array-constructor-with-init` placeholder.
     */
    private fun KaSession.arrayInitLowering(statement: KtExpression, method: MethodInfo,
                                            locals: MutableMap<String, Variable>, index: String): List<Statement>? {
        val property = statement as? KtProperty ?: return null
        if (!property.isLocal) return null
        val call = property.initializer as? KtCallExpression ?: return null
        val name = property.name ?: return null
        return arrayFill(call, name, method, locals, index)?.let { (array, statements) ->
            localDeclared(property, array)
            locals[name] = array
            statements
        }
    }

    /**
     * The declaration of [name] as a new array, its counter, and the loop filling it from [call]'s init lambda; null
     * when [call] is no Kotlin array class constructor with a one-statement lambda. See [arrayInitLowering].
     */
    private fun KaSession.arrayFill(call: KtCallExpression, name: String, method: MethodInfo,
                                    locals: Map<String, Variable>, index: String): Pair<LocalVariable, List<Statement>>? {
        val constructor = call.resolveToCall()?.singleFunctionCallOrNull()?.symbol as? KaConstructorSymbol ?: return null
        val owner = constructor.containingClassId ?: return null
        if (owner.packageFqName.asString() != "kotlin" || owner.shortClassName.asString() !in JVM_ARRAY_CLASSES) return null
        val arguments = call.valueArguments
        if (arguments.size != 2) return null
        val lambda = arguments[1].getArgumentExpression() as? KtLambdaExpression ?: return null
        val single = lambda.bodyExpression?.statements?.singleOrNull() ?: return null
        val valueExpression = when (single) {
            is KtReturnExpression -> single.returnedExpression?.takeIf { single.getLabelName() != null } ?: return null
            is KtDeclaration -> return null
            else -> single
        }
        val sizeExpression = arguments[0].getArgumentExpression() ?: return null
        val arrayType = call.expressionType?.let { mapType(it, method.typeInfo()) }?.takeIf { it.arrays() > 0 } ?: return null

        val newArray = runtime.newConstructorCallBuilder().setSource(runtime.noSource())
            .setConstructor(arrayCreationConstructor(arrayType)).setConcreteReturnType(arrayType)
            .setDiamond(runtime.diamondNo()).setParameterExpressions(listOf(convertExpression(sizeExpression, method, locals)))
            .build()
        val array = runtime.newLocalVariable(name, arrayType, newArray)
        val counter = runtime.newLocalVariable("\$i${elvisTemporaries++}", runtime.intParameterizedType(), runtime.newInt(0))
        fun read(v: Variable): VariableExpression =
            runtime.newVariableExpressionBuilder().setVariable(v).setSource(runtime.noSource()).build()
        // the value is converted with the lambda's parameter bound to the counter
        val parameterName = lambda.valueParameters.singleOrNull()?.name ?: "it"
        val bodyScope = locals.toMutableMap().also { it[parameterName] = counter }
        val value = convertExpression(valueExpression, method, bodyScope)
        val element = runtime.newVariableExpressionBuilder()
            .setVariable(runtime.newDependentVariable(read(array), read(counter))).setSource(runtime.noSource()).build()
        val store = runtime.newAssignmentBuilder().setTarget(element).setValue(value).setSource(runtime.noSource()).build()
        val increment = runtime.newAssignmentBuilder()
            .setAssignmentOperator(runtime.assignPlusOperatorInt()).setPrefixPrimitiveOperator(false)
            .setAssignmentOperatorIsPlus(true).setBinaryOperator(runtime.plusOperatorInt())
            .setTarget(read(counter)).setValue(runtime.intOne(runtime.noSource())).setSource(runtime.noSource()).build()
        val condition = runtime.newBinaryOperatorBuilder()
            .setLhs(read(counter))
            .setRhs(runtime.newArrayLengthBuilder().setExpression(read(array)).setSource(runtime.noSource()).build())
            .setOperator(runtime.lessOperatorInt()).setPrecedence(runtime.precedenceRelational())
            .setParameterizedType(runtime.booleanParameterizedType()).setSource(runtime.noSource()).build()
        val loop = runtime.newWhileBuilder()
            .setExpression(condition)
            .setBlock(runtime.newBlockBuilder().setSource(runtime.noSource().withIndex("$index.2.0"))
                .addStatement(indexed(runtime.newExpressionAsStatement(store), "$index.2.0.0"))
                .addStatement(indexed(runtime.newExpressionAsStatement(increment), "$index.2.0.1")).build())
            .setSource(source(call, "$index.2"))
            .build()
        return array to listOf(
            indexed(runtime.newLocalVariableCreation(array), "$index.0"),
            indexed(runtime.newLocalVariableCreation(counter), "$index.1"),
            loop)
    }

    private fun isStableReference(expression: KtExpression?): Boolean = when (expression) {
        is KtNameReferenceExpression, is KtThisExpression, is KtConstantExpression -> true
        is KtParenthesizedExpression -> isStableReference(expression.expression)
        is KtDotQualifiedExpression ->
            isStableReference(expression.receiverExpression) && isStableReference(expression.selectorExpression)
        else -> false
    }

    /**
     * <b>A source `return`, with where it returns to.</b> Inside a lambda passed to an `inline` function, a bare
     * `return` returns from the enclosing FUNCTION, and `return@outer` from an outer lambda; the CST records how
     * many lambdas that leaves ([ReturnStatement.exitLevels]). Converting every `return` to a plain one made
     * `xs.forEach { if (p(it)) return it }` a return from the lambda: a different program, and silently so
     * (the analyzer then linked the value to the lambda's result, and the enclosing function's never saw it).
     * A label that names nothing this walk can find keeps a counted placeholder rather than a guess.
     */
    private fun returnStatement(statement: KtReturnExpression, value: Expression): Statement {
        // `return@forEach` in a lowered forEach ([forEachLowering]): the next element, i.e. `continue` its loop
        returnedLiteral(statement)?.let { loopLiterals[it] }?.let { loopLabel ->
            return runtime.newContinueBuilder().setGoToLabel(loopLabel).setSource(runtime.noSource()).build()
        }
        // `return@sw` in a lowered `run` ([runBlockLowering]): out of its block
        returnedLiteral(statement)?.let { blockLiterals[it] }?.let { blockLabel ->
            return runtime.newBreakBuilder().setGoToLabel(blockLabel).setSource(runtime.noSource()).build()
        }
        inlinedReturn(statement, value)?.let { return it }
        val levels = returnExitLevels(statement)
            ?: return runtime.newExpressionAsStatement(placeholder("k2-return-target-unresolved", statement))
        return runtime.newReturnBuilder().setExpression(value).setExitLevels(levels)
            .setGoToLabel(statement.getLabelName()).setSource(runtime.noSource()).build()
    }

    /**
     * How many lambdas (each a [KtFunctionLiteral], each a CST lambda) lie between [statement] and the body it
     * returns from: for a bare `return`, the nearest function (named, local or anonymous, or an accessor); for
     * `return@L`, the nearest lambda labelled `L` (explicitly, `L@ { … }`, or implicitly by the function it is
     * passed to) or function named `L`. Null when there is no such target.
     */
    private fun returnExitLevels(statement: KtReturnExpression): Int? {
        val label = statement.getLabelName()
        var levels = 0
        var element: PsiElement? = statement.parent
        while (element != null) {
            when (element) {
                // an INLINED literal (#88) is no lambda in the CST: a return inside it leaves none
                is KtFunctionLiteral -> if (element !in inlinedLiterals && element !in loopLiterals
                    && element !in blockLiterals) {
                    if (label != null && label in lambdaLabels(element)) return levels
                    levels++
                }
                is KtDeclarationWithBody ->
                    return if (label == null || (element as? KtNamedFunction)?.name == label) levels else null
                is KtClassOrObject, is KtFile -> return null
            }
            element = element.parent
        }
        return null
    }

    /** The labels a `return@…` can use for this lambda: an explicit `L@`, and the name of the called function. */
    private fun lambdaLabels(literal: KtFunctionLiteral): Set<String> {
        val labels = HashSet<String>()
        var parent: PsiElement? = literal.parent?.parent // KtFunctionLiteral -> KtLambdaExpression -> …
        while (parent is KtLabeledExpression) {
            parent.getLabelName()?.let { labels.add(it) }
            parent = parent.parent
        }
        val call = when (parent) {
            is KtLambdaArgument -> parent.parent as? KtCallExpression
            is KtValueArgument -> parent.parent?.parent as? KtCallExpression
            else -> null
        }
        call?.calleeExpression?.text?.let { labels.add(it) }
        return labels
    }

    private fun isControlFlowElvis(expression: KtExpression?): Boolean {
        if (expression !is KtBinaryExpression || expression.operationToken != KtTokens.ELVIS) return false
        // `?: return`, `?: return@label v` (from the lambda, as a lambda's return statement is), `?: throw`,
        // `?: continue`, `?: break`: a jump Java writes as the body of an `if (x == null)`
        return when (val right = expression.right) {
            is KtThrowExpression, is KtReturnExpression, is KtContinueExpression, is KtBreakExpression -> true
            // `x ?: error("…")`: kotlinc inlines `error` to a throw
            is KtCallExpression -> isThrowingCall(right)
            else -> false
        }
    }

    /**
     * The index of the statement being converted: an expression that holds statements of its own (a `when` used as
     * a value is a switch expression, whose arms are blocks) indexes them under it, as the Java parser does; indexed
     * from 0 they collided with the method's own statements (#75).
     */
    private var statementIndex: String = ""

    private inline fun <T> atStatement(index: String, convert: () -> T): T {
        val saved = statementIndex
        statementIndex = index
        try { return convert() } finally { statementIndex = saved }
    }

    internal fun KaSession.convertStatement(statement: KtExpression, method: MethodInfo,
                                           locals: MutableMap<String, Variable>, index: String): Statement = atStatement(index) {
        val raw = rawStatement(statement, method, locals, index)
        // apply the statement's full range + index, keeping any DetailedSources rawStatement attached (e.g. a
        // local-variable name)
        val whole = source(statement, index)
        val detailed = raw.source()?.detailedSources()
        raw.withSource(if (detailed == null) whole else whole.withDetailedSources(detailed))
    }

    private fun source(psi: PsiElement, index: String): Source = sourceOf(runtime, psi, index)

    /**
     * ⚠ A BARE [Runtime.newEmptyExpression] and a `k2-…` placeholder are different claims, and the remaining
     * bare ones in this file are deliberate. "There is no expression here" is a fact about well-formed Kotlin
     * — `val x: Int` with no initializer, a `for` loop's variable, a `when` with no guard, an `else` arm,
     * `return` from a Unit function — and the CST spells that as an empty expression, exactly as the Java
     * front end does. A REQUIRED child that is missing is a different thing: it happens only on source that
     * does not parse, and an unmarked empty then hides the hole from the census, from the refactoring
     * engine's range scan, and from the reader. Those are `k2-absent-…`.
     */

    /** One of this front end's placeholders (`k2-…`) without a range yet. */
    /**
     * Kotlin properties of the mapped collection types whose JVM getter follows no naming rule: kotlinc compiles
     * `map.keys` to `Map.keySet()` and `map.entries` to `entrySet()` (`values` is `values()`, found by name). Tried
     * last, so a type's own `keys`/`getKeys` still wins.
     */
    private val MAPPED_PROPERTIES = mapOf("keys" to "keySet", "entries" to "entrySet")

    /** The Kotlin classes that ARE JVM arrays (`Array<T>` is `T[]`, `IntArray` is `int[]`, …); not the unsigned ones. */
    private val KOTLIN_PRIMITIVES = setOf("Int", "Long", "Short", "Byte", "Char", "Boolean", "Float", "Double")

    /** The @InlineOnly calls kotlinc inlines to a throw, and so a jump: see [inlineOnlyStatement]. */
    private val THROWING_CALLS = setOf("kotlin.error", "kotlin.TODO")

    /** The @InlineOnly calls that are a STATEMENT once inlined (a throw, or `if (!c) throw`): see [inlineOnlyStatement]. */
    private val INLINE_ONLY_STATEMENTS = THROWING_CALLS + setOf("kotlin.require", "kotlin.check")

    private val CHAR_SEQUENCES = setOf("kotlin.CharSequence", "kotlin.String", "kotlin.text.StringBuilder",
        "java.lang.StringBuilder", "java.lang.CharSequence", "java.lang.AbstractStringBuilder")

    private val JVM_ARRAY_CLASSES = setOf("Array", "IntArray", "LongArray", "ShortArray", "ByteArray", "CharArray",
        "FloatArray", "DoubleArray", "BooleanArray")

    private fun isJvmArray(fqn: String?): Boolean =
        fqn != null && fqn.startsWith("kotlin.") && fqn.removePrefix("kotlin.") in JVM_ARRAY_CLASSES

    private fun isPlaceholder(e: Expression): Boolean =
        e is EmptyExpression && e.msg()?.startsWith(K2_PLACEHOLDER_PREFIX) == true && e.source() == null

    /** A placeholder standing for all of [statement], which was not converted. */
    private fun placeholder(msg: String, statement: PsiElement): Expression =
        runtime.newEmptyExpression(msg).withSource(source(statement, "-"))

    /**
     * A single-entry [DetailedSources] recording a source-form [marker] (e.g. `NULL_COALESCING`) at the
     * operator token [psi], so the refactoring engine can reproduce the original surface syntax of a
     * desugared node. Empty if [psi] is absent.
     */
    private fun marker(marker: Any, psi: PsiElement?): DetailedSources =
        runtime.newDetailedSourcesBuilder().also { if (psi != null) it.put(marker, source(psi, "-")) }.build()

    /** `target = value` / `target op= value`, [value] already converted (the control-flow elvis lowering passes its own). */
    private fun KaSession.assignmentStatement(statement: KtBinaryExpression, value: Expression, method: MethodInfo,
                                              locals: MutableMap<String, Variable>, index: String = ""): Statement {
        // `p = v` under the assignment compiler plugin (Gradle's kotlin-dsl, a `Property`): the call `p.assign(v)` it
        // resolves to, member or extension (CompilerPlugins)
        if (isPluginAssignment(statement)) statement.left?.let { target ->
            return runtime.newExpressionAsStatement(
                operatorFunctionCall(statement, convertExpression(target, method, locals), value, method))
        }
        // `x = v` on a local `var x by d`: `x$delegate.setValue(null, null, v)`
        if (statement.operationToken == KtTokens.EQ) {
            (statement.left?.let { KtPsiUtil.safeDeparenthesize(it) } as? KtNameReferenceExpression)
                ?.let { delegatedLocal(it) }?.let { (delegate, _) ->
                    val write = delegateSetValue(variableExpression(delegate), runtime.nullConstant(), value)
                        ?: runtime.newEmptyExpression("k2-delegate-write:${delegate.simpleName()}")
                    return runtime.newExpressionAsStatement(write)
                }
        }
        // `(h as? Wrapper)?.handler = v`: an assignment through a safe call is `if (r != null) r.handler = v`, as
        // kotlinc compiles it. `(x as? W)?.p = v` tests the TYPE, since the cast only runs when it holds; anything
        // else tests for null. What is tested is read twice: a value not free to re-read (JettyServer's
        // `(this.unwrap() as? Handler.Wrapper)?.handler = …`) is bound to a temporary first, as kotlinc does.
        val safe = statement.left?.let { KtPsiUtil.safeDeparenthesize(it) } as? KtSafeQualifiedExpression
        if (safe != null && statement.operationToken == KtTokens.EQ && !unwrappedSafeCalls.containsKey(safe)) {
            val cast = (KtPsiUtil.safeDeparenthesize(safe.receiverExpression) as? KtBinaryExpressionWithTypeRHS)
                ?.takeIf { it.operationReference.getReferencedNameElementType() == KtTokens.AS_SAFE }
            val testType = cast?.right?.let { ref -> ref.type.let { mapType(it, method.typeInfo()) } }
            val tested = if (testType != null) cast.left else safe.receiverExpression
            val declaration = if (freeToReread(safe.receiverExpression)) null else {
                val type = tested.expressionType?.let { mapType(it, method.typeInfo()) } ?: runtime.objectParameterizedType()
                val temporary = runtime.newLocalVariable("\$safe${safeTemporaries++}", type, convertExpression(tested, method, locals))
                hoistedReads[tested] = temporary
                runtime.newLocalVariableCreation(temporary)
            }
            unwrappedSafeCalls[safe] = true
            try {
                // ⚠ every statement carries its index: prep reads one on each (a NO_SOURCE statement threw on javalin)
                val guardIndex = if (declaration == null) index else "$index.1"
                val assignment = indexed(assignmentStatement(statement, value, method, locals), "$guardIndex.0.0")
                val guard = if (testType != null) runtime.newInstanceOfBuilder()
                    .setExpression(convertExpression(tested, method, locals)).setTestType(testType)
                    .setSource(runtime.noSource()).build()
                else runtime.newBinaryOperatorBuilder()
                    .setLhs(convertExpression(tested, method, locals)).setRhs(runtime.nullConstant())
                    .setOperator(runtime.notEqualsOperatorObject()).setPrecedence(runtime.precedenceEquality())
                    .setParameterizedType(runtime.booleanParameterizedType()).setSource(runtime.noSource()).build()
                val guarded = runtime.newIfElseBuilder().setExpression(guard)
                    .setIfBlock(runtime.newBlockBuilder().addStatement(assignment).setSource(runtime.noSource().withIndex("$guardIndex.0")).build())
                    .setElseBlock(runtime.newBlockBuilder().setSource(runtime.noSource().withIndex("$guardIndex.1")).build())
                    .setSource(source(statement, guardIndex)).build()
                return if (declaration == null) guarded
                else runtime.newBlockBuilder().addStatement(indexed(declaration, "$index.0")).addStatement(guarded)
                    .setSource(source(statement, index)).build()
            } finally {
                unwrappedSafeCalls.remove(safe)
                hoistedReads.remove(tested)
            }
        }
        val left = statement.left
        // a JVM array element is a variable: `a[i] = v` and `a[i] += v` are assignments to it, as in Java
        val arrayElement = left is KtArrayAccessExpression && isJvmArrayAccess(left)
        return if (!arrayElement && left is KtArrayAccessExpression && statement.operationToken == KtTokens.EQ) {
            runtime.newExpressionAsStatement(convertIndexedSet(left, value, method, locals)) // a[i] = v -> a.set(i, v)
        } else if (!arrayElement && left is KtArrayAccessExpression) {
            // a[i] op= v -> a.set(i, a.get(i) op v)  (numeric/string; else placeholder)
            val combined = augmentedCombine(convertArrayAccess(left, method, locals), value, statement.operationToken)
            runtime.newExpressionAsStatement(
                if (combined == null) placeholder("k2-augmented-index:${statement.operationToken}", statement)
                else convertIndexedSet(left, combined, method, locals))
        } else {
            val leftExpression = left?.let { convertExpression(it, method, locals) }
            // `s += p` that K2 resolved to an OPERATOR FUNCTION: `plusAssign` (a call, no assignment to `s`) or, on a
            // `var` of a read-only type, `plus` (`s = s.plus(p)`) -- never Java's numeric `+=` (ws/object SARIF thread)
            if (statement.operationToken != KtTokens.EQ && left != null && leftExpression != null)
                augmentedOperatorCall(statement, left, leftExpression, value, method, locals)?.let { return it }
            // a property with a WRITTEN setter: kotlinc calls it from every site but the setter itself (where `field`
            // is the backing field, another symbol), so a field write elsewhere lost the setter's effects (#82)
            if (statement.operationToken == KtTokens.EQ && left != null)
                writtenSetterCall(left, leftExpression, value)?.let { return runtime.newExpressionAsStatement(it) }
            val target = leftExpression as? VariableExpression
                ?: compoundTargetBehindAWrittenGetter(statement, left, leftExpression)
            // a property with no backing field reads as a call of its getter: assigning to it is a call of its
            // setter, `c.computed = v` -> `c.setComputed(v)`, which is what kotlinc compiles too (#36)
            // ...and `c.total += d` is `c.setTotal(c.getTotal() + d)`: an inherited `var` (Exposed's `duration += delta`
            // in a Transaction subclass) reads as its getter just the same (maddi#220). The receiver is read twice, so
            // only one free to re-read; the read is converted afresh, since a CST node is never shared (#32).
            val setterCall = if (target != null) null
            else (leftExpression as? MethodCall)?.let { getter ->
                if (statement.operationToken == KtTokens.EQ) setterCall(getter, value)
                else if (left == null || !rereadable(getter.`object`())) null
                else (convertExpression(left, method, locals) as? MethodCall)
                    ?.let { read -> augmentedCombine(read, value, statement.operationToken) }
                    ?.let { setterCall(getter, it) }
            }
            if (target == null) runtime.newExpressionAsStatement(
                setterCall ?: (if (statement.operationToken == KtTokens.EQ && left != null)
                    propertySetterCall(left, leftExpression, value, method) else null)
                ?: placeholder("k2-assign-target", statement))
            else {
                // the assignment's own position, not only its statement's: a reader ordering writes by line needs it
                val builder = runtime.newAssignmentBuilder().setTarget(target).setValue(value).setSource(source(statement, "-"))
                augmentedOperator(statement.operationToken)?.let { builder.setAssignmentOperator(it) } // x += y
                runtime.newExpressionAsStatement(builder.build())
            }
        }
    }

    private var safeTemporaries = 0

    private fun freeToReread(expression: KtExpression): Boolean {
        val bare = KtPsiUtil.safeDeparenthesize(expression)
        return isStableReference(bare) || (bare is KtBinaryExpressionWithTypeRHS && bare.left.let { isStableReference(it) })
    }

    /**
     * The Java getter/setter pair a name reads as a property, also on the left of a compound assignment: there K2's
     * reference resolves to no single symbol, and `r.instant += d` on a `java.util.logging.LogRecord` was a write of
     * its PRIVATE field `instant`, not `r.setInstant(r.getInstant().plus(d))` (maddi#221).
     */
    private fun KaSession.syntheticJavaProperty(name: KtNameReferenceExpression): KaSyntheticJavaPropertySymbol? {
        (name.mainReference.resolveToSymbol() as? KaSyntheticJavaPropertySymbol)?.let { return it }
        val resolved = name.resolveToCall()
        return (resolved?.successfulVariableAccessCall()?.partiallyAppliedSymbol?.symbol
            ?: resolved?.successfulCallOrNull<org.jetbrains.kotlin.analysis.api.resolution.KaCompoundVariableAccessCall>()
                ?.variableCall?.partiallyAppliedSymbol?.symbol) as? KaSyntheticJavaPropertySymbol
    }

    private fun KaSession.augmentedOperatorCall(statement: KtBinaryExpression, left: KtExpression, receiver: Expression,
                                                value: Expression, method: MethodInfo,
                                                locals: MutableMap<String, Variable>): Statement? {
        // `s += p` on a `val` is ONE call (plusAssign); on a `var` K2 answers a compound access, whose operation is
        // the operator (`plus`, or a primitive's)
        val resolved = statement.resolveToCall()
        val symbol = (resolved?.singleFunctionCallOrNull()?.symbol
            ?: resolved?.successfulCallOrNull<org.jetbrains.kotlin.analysis.api.resolution.KaCompoundVariableAccessCall>()
                ?.compoundOperation?.operationPartiallyAppliedSymbol?.symbol) as? KaNamedFunctionSymbol ?: return null
        val name = symbol.name.asString()
        val owner = symbol.callableId?.classId
        // Java's own compound assignment: a primitive's operator, or String's `+`
        if (owner != null && owner.packageFqName.asString() == "kotlin"
            && (owner.shortClassName.asString() in KOTLIN_PRIMITIVES || owner.shortClassName.asString() == "String")) return null
        // `c += x` / `c -= x` on a MutableCollection: the @InlineOnly `plusAssign` / `minusAssign`, which kotlinc
        // inlines to `c.add(x)` / `c.remove(x)` (the element overloads only; `+= iterable` is a real addAll facade)
        val inlined = when (symbol.callableId?.asSingleFqName()?.asString()) {
            "kotlin.collections.plusAssign" -> "add"
            "kotlin.collections.minusAssign" -> "remove"
            else -> null
        }
        if (inlined != null && inlineOnlyReceiverClass(symbol) == "kotlin.collections.MutableCollection"
            && symbol.valueParameters.singleOrNull()?.returnType !is KaClassType) {
            instanceCall(receiver, inlined, listOf(value))?.let { return runtime.newExpressionAsStatement(it) }
        }
        val call = operatorCallOn(symbol, name, receiver, value, statement, method) ?: return null
        if (name.endsWith("Assign")) return runtime.newExpressionAsStatement(call)
        // `list += x` on a `var list: List<X>`: a new list, assigned
        val target = convertExpression(left, method, locals)
        if (target is VariableExpression) {
            return runtime.newExpressionAsStatement(runtime.newAssignmentBuilder().setTarget(target).setValue(call)
                .setSource(source(statement, "-")).build())
        }
        // ...and through a setter where the property reads as a getter: Gradle's `classpath += files(…)` in a
        // `Test` block is `setClasspath(getClasspath().plus(files(…)))` (maddi#221). The receiver is read twice.
        val getter = target as? MethodCall ?: return null
        if (!rereadable(getter.`object`())) return null
        return setterCall(getter, call)?.let { runtime.newExpressionAsStatement(it) }
    }

    // ---- @InlineOnly stdlib members ------------------------------------------------------------------------------
    //
    // kotlinc INLINES an @InlineOnly member and emits no method for it, so the class file has nothing to call and the
    // kotlin archive nothing to contract (the census found 492 such calls with a mutable argument over detekt, coil and
    // javalin: error, isNotEmpty, orEmpty, find, matches, plusAssign, println, …). Called as K2 names them, each read
    // as an UNCONTRACTED method: modifying its receiver and arguments. Each becomes here the class-file call its body
    // makes, which the JDK archive or the kotlin archive contracts -- the same thing kotlinc does, one level up.

    private fun KaSession.inlineOnlyReceiverClass(symbol: KaCallableSymbol?): String? =
        symbol?.receiverParameter?.returnType?.expandedSymbol?.classId?.asFqNameString()

    /** A type by its JVM FQN -- JDK or kotlin stdlib -- with its members. */
    private fun KaSession.typeNamed(fqn: String): TypeInfo? =
        (findClass(ClassId.topLevel(org.jetbrains.kotlin.name.FqName(fqn))) as? KaNamedClassSymbol)
            ?.let { classTypeInfo(it) }?.let { members(it) }

    private fun instanceCall(obj: Expression, name: String, arguments: List<Expression>): Expression? {
        val type = obj.parameterizedType().typeInfo()?.let { members(it) } ?: return null
        val callee = resolveCallee(type, name, arguments)?.takeUnless { it.isStatic } ?: return null
        return runtime.newMethodCallBuilder().setObject(obj).setObjectIsImplicit(false).setMethodInfo(callee)
            .setParameterExpressions(arguments).setConcreteReturnType(callee.returnType()).setTypeArguments(listOf())
            .setSource(runtime.noSource()).build()
    }

    private fun KaSession.staticCallOn(fqn: String, name: String, arguments: List<Expression>): Expression? {
        val type = typeNamed(fqn) ?: return null
        val callee = resolveCallee(type, name, arguments)?.takeIf { it.isStatic } ?: return null
        return runtime.newMethodCallBuilder()
            .setObject(staticQualifier(type))
            .setObjectIsImplicit(false).setMethodInfo(callee).setParameterExpressions(arguments)
            .setConcreteReturnType(callee.returnType()).setTypeArguments(listOf()).setSource(runtime.noSource()).build()
    }

    /**
     * A stdlib top-level function, called on its FACADE -- `emptyList()`, `firstOrNull(receiver, p)` -- found as K2
     * lists it and loaded as every library extension call's facade is: a multifile PART class
     * (`CollectionsKt__CollectionsKt`) is no class symbol K2 can find by name. The overload is the one of the function
     * found, where [method], the one being converted, is given: the arguments' types alone took the `T[]` one for an
     * `int[]`.
     */
    private fun KaSession.stdlibStatic(pkg: String, name: String, receiverClass: String?, arguments: List<Expression>,
                                       method: MethodInfo? = null): Expression? {
        val valueArity = arguments.size - (if (receiverClass != null) 1 else 0)
        val symbol = findTopLevelCallables(org.jetbrains.kotlin.name.FqName(pkg), org.jetbrains.kotlin.name.Name.identifier(name))
            .filterIsInstance<KaNamedFunctionSymbol>()
            .firstOrNull { f ->
                f.valueParameters.size == valueArity && inlineOnlyReceiverClass(f) == receiverClass
                    && (receiverClass != null) == (f.receiverParameter != null)
            } ?: return null
        val facade = with(typeMapper) { loadLibraryFacadeFor(symbol) } ?: return null
        val savedResolved = resolvedParameters
        resolvedParameters = method?.let { resolvedOverload(symbol, name, it) }
        val callee = try {
            resolveCallee(facade, name, arguments)?.takeIf { it.isStatic } ?: return null
        } finally {
            resolvedParameters = savedResolved
        }
        return runtime.newMethodCallBuilder()
            .setObject(staticQualifier(facade))
            .setObjectIsImplicit(false).setMethodInfo(callee).setParameterExpressions(arguments)
            .setConcreteReturnType(callee.returnType()).setTypeArguments(listOf()).setSource(runtime.noSource()).build()
    }

    /** `new T(args)`, the constructor whose parameters accept the arguments' types (`IllegalStateException(String)`,
     *  not `(Throwable)`). */
    private fun KaSession.newInstance(fqn: String, arguments: List<Expression>): Expression? {
        val type = typeNamed(fqn) ?: return null
        val constructor = type.constructors().firstOrNull { c ->
            c.parameters().size == arguments.size && c.parameters().zip(arguments).all { (p, a) ->
                p.parameterizedType().isAssignableFrom(runtime, a.parameterizedType())
            }
        } ?: return null
        return runtime.newConstructorCallBuilder().setSource(runtime.noSource()).setConstructor(constructor)
            .setConcreteReturnType(type.asParameterizedType()).setDiamond(runtime.diamondNo())
            .setParameterExpressions(arguments).build()
    }

    private fun not(expression: Expression): Expression = runtime.newUnaryOperator(listOf(), runtime.noSource(),
        runtime.logicalNotOperatorBool(), expression, runtime.precedenceUnary())

    /** Read twice by the inlined body (`x == null ? … : x`): only a name is free to re-read. */
    private fun rereadable(expression: Expression): Boolean = expression is VariableExpression

    /** `String.valueOf(x)`: how `error`/`require` turn a message into the exception's String. */
    private fun KaSession.messageOf(message: Expression): Expression? =
        staticCallOn("java.lang.String", "valueOf", listOf(message))

    /** `{ "msg" }` -> `"msg"`: a lazy message's one-expression lambda, inlined as kotlinc inlines it. */
    private fun KaSession.lazyMessage(argument: KtExpression?, method: MethodInfo, locals: Map<String, Variable>): Expression? {
        val lambda = argument as? KtLambdaExpression ?: return null
        val single = lambda.bodyExpression?.statements?.singleOrNull() as? KtExpression ?: return null
        if (single is KtDeclaration) return null
        return convertExpression(single, method, locals)
    }

    private fun KaSession.callableIdOf(call: KtCallExpression): String? =
        call.resolveToCall()?.singleFunctionCallOrNull()?.symbol?.callableId?.asSingleFqName()?.asString()

    /** `error(m)` / `TODO()`: a call that always throws, so a jump -- `x ?: error("…")` is `?: throw`. */
    private fun isThrowingCall(call: KtCallExpression): Boolean = analyze(call) {
        callableIdOf(call) in THROWING_CALLS
    }

    /** `throw new T(message)` */
    private fun KaSession.throwOf(exception: String, message: Expression?): Statement? {
        val thrown = newInstance(exception, listOfNotNull(message)) ?: return null
        return runtime.newThrowBuilder().setExpression(thrown).setSource(runtime.noSource()).build()
    }

    /**
     * The STATEMENT an inline-only call is: `error(m)` -> `throw new IllegalStateException(String.valueOf(m))`,
     * `TODO()` -> `throw new NotImplementedError()`, `require(c) { m }` -> `if (!c) throw new
     * IllegalArgumentException(String.valueOf(m))`, `check` the same with IllegalStateException. Null for anything else.
     */
    private fun KaSession.inlineOnlyStatement(call: KtCallExpression, method: MethodInfo,
                                              locals: MutableMap<String, Variable>, index: String): Statement? {
        val id = callableIdOf(call) ?: return null
        val arguments = call.valueArguments.map { it.getArgumentExpression() }
        return when (id) {
            "kotlin.error" -> {
                val message = arguments.singleOrNull()?.let { convertExpression(it, method, locals) } ?: return null
                throwOf("java.lang.IllegalStateException", messageOf(message) ?: return null)
            }
            "kotlin.TODO" -> {
                val message = arguments.singleOrNull()?.let { convertExpression(it, method, locals) }
                // always with a message: the JVM constructor takes one (the no-message form is a `$default`)
                val text = message?.let { runtime.newStringConcat(runtime.newStringConstant("An operation is not implemented: "), it) }
                    ?: runtime.newStringConstant("An operation is not implemented.")
                throwOf("kotlin.NotImplementedError", text)
            }
            "kotlin.require", "kotlin.check" -> {
                if (arguments.isEmpty() || arguments.size > 2) return null
                val condition = arguments[0]?.let { convertExpression(it, method, locals) } ?: return null
                val message = if (arguments.size == 2) lazyMessage(arguments[1], method, locals)?.let { messageOf(it) } ?: return null
                              else runtime.newStringConstant(if (id == "kotlin.require") "Failed requirement." else "Check failed.")
                val thrown = throwOf(if (id == "kotlin.require") "java.lang.IllegalArgumentException"
                                     else "java.lang.IllegalStateException", message) ?: return null
                runtime.newIfElseBuilder().setExpression(not(condition))
                    .setIfBlock(runtime.newBlockBuilder().addStatement(indexed(thrown, "$index.0.0"))
                        .setSource(runtime.noSource().withIndex("$index.0")).build())
                    .setElseBlock(runtime.newBlockBuilder().setSource(runtime.noSource().withIndex("$index.1")).build())
                    .setSource(runtime.noSource()).build()
            }
            else -> null
        }
    }

    /**
     * The EXPRESSION an inline-only call is, as the class-file call its inlined body makes. Null when the callee is not
     * one of these, or the shape needs what is not here (a receiver that is not free to read twice), which leaves the
     * call as it was.
     */
    private fun KaSession.inlineOnlyCall(symbol: KaFunctionSymbol?, receiver: Expression?, arguments: List<Expression>,
                                         call: KtCallExpression?, method: MethodInfo,
                                         locals: Map<String, Variable>): Expression? {
        val id = symbol?.callableId?.asSingleFqName()?.asString() ?: return null
        if (!id.startsWith("kotlin.")) return null
        val on = inlineOnlyReceiverClass(symbol)
        val n = arguments.size
        return when {
            // `Float.fromBits(i)` / `Double.fromBits(l)`: the JDK's `Float.intBitsToFloat(i)` / `Double.longBitsToDouble(l)`
            // that kotlinc inlines (CodeLaser/maddi#219)
            id == "kotlin.fromBits" && n == 1 -> when (inlineOnlyReceiverClass(symbol)) {
                "kotlin.Float.Companion" -> staticCallOn("java.lang.Float", "intBitsToFloat", arguments)
                "kotlin.Double.Companion" -> staticCallOn("java.lang.Double", "longBitsToDouble", arguments)
                else -> null
            }
            // `uuid.toLongs { msb, lsb -> … }`: kotlinc inlines `action(getMostSignificantBits(), getLeastSignificantBits())`
            id == "kotlin.uuid.Uuid.toLongs" && receiver != null && n == 1 && rereadable(receiver) -> {
                val bits = listOf("getMostSignificantBits", "getLeastSignificantBits")
                    .map { instanceCall(receiver, it, listOf()) ?: return null }
                instanceCall(arguments[0], "invoke", bits)
            }
            // `r.getOrNull()` on a kotlin.Result: kotlinc inlines `isFailure ? null : value`, and an unboxed Result IS its
            // value (or a Result.Failure): `Result.isFailure-impl(r) ? null : (T) r`. The receiver is read twice; a
            // `runCatching { … }` receiver goes to a temporary first (hoistSpineOf). Detekt's extractRuleName (maddi#220)
            id == "kotlin.Result.getOrNull" && receiver != null && n == 0 && rereadable(receiver) -> {
                val failed = staticCallOn("kotlin.Result", "isFailure-impl", listOf(receiver)) ?: return null
                val type = call?.expressionType?.let { mapType(it, method.typeInfo(), method) } ?: return null
                runtime.newInlineConditionalBuilder().setCondition(failed)
                    .setIfTrue(runtime.nullConstant()).setIfFalse(runtime.newCast(receiver, type))
                    .setSource(runtime.noSource()).build(runtime)
            }
            // `r.getOrDefault(d)` on a kotlin.Result: kotlinc inlines `isFailure ? d : value`, as getOrNull above (#15)
            id == "kotlin.getOrDefault" && on == "kotlin.Result" && receiver != null && n == 1 && rereadable(receiver) -> {
                val failed = staticCallOn("kotlin.Result", "isFailure-impl", listOf(receiver)) ?: return null
                val type = call?.expressionType?.let { mapType(it, method.typeInfo(), method) } ?: return null
                runtime.newInlineConditionalBuilder().setCondition(failed)
                    .setIfTrue(arguments[0]).setIfFalse(runtime.newCast(receiver, type))
                    .setSource(runtime.noSource()).build(runtime)
            }
            // `r.getOrElse { e -> … }` on a kotlin.Result: kotlinc inlines
            // `when (val e = exceptionOrNull()) { null -> value; else -> onFailure(e) }` (#15)
            id == "kotlin.getOrElse" && on == "kotlin.Result" && receiver != null && n == 1 && rereadable(receiver) -> {
                val exception = { staticCallOn("kotlin.Result", "exceptionOrNull-impl", listOf(receiver)) }
                val type = call?.expressionType?.let { mapType(it, method.typeInfo(), method) } ?: return null
                val onFailure = instanceCall(arguments[0], "invoke", listOf(exception() ?: return null)) ?: return null
                runtime.newInlineConditionalBuilder()
                    .setCondition(runtime.newEquals(exception() ?: return null, runtime.nullConstant()))
                    .setIfTrue(runtime.newCast(receiver, type)).setIfFalse(onFailure)
                    .setSource(runtime.noSource()).build(runtime)
            }
            // `r.fold(onSuccess, onFailure)` on a kotlin.Result: kotlinc inlines
            // `when (val e = exceptionOrNull()) { null -> onSuccess(value); else -> onFailure(e) }` (#268)
            id == "kotlin.fold" && on == "kotlin.Result" && receiver != null && n == 2 && rereadable(receiver) -> {
                val exception = { staticCallOn("kotlin.Result", "exceptionOrNull-impl", listOf(receiver)) }
                val value = resultValue(receiver) ?: return null
                runtime.newInlineConditionalBuilder()
                    .setCondition(runtime.newEquals(exception() ?: return null, runtime.nullConstant()))
                    .setIfTrue(instanceCall(arguments[0], "invoke", listOf(value)) ?: return null)
                    .setIfFalse(instanceCall(arguments[1], "invoke", listOf(exception() ?: return null)) ?: return null)
                    .setSource(runtime.noSource()).build(runtime)
            }
            // `r.map { … }` on a kotlin.Result: kotlinc inlines `isSuccess ? Result.success(transform(value)) : r`; a failure
            // is the same object, whatever the type argument (#268)
            id == "kotlin.map" && on == "kotlin.Result" && receiver != null && n == 1 && rereadable(receiver) -> {
                val succeeded = staticCallOn("kotlin.Result", "isSuccess-impl", listOf(receiver)) ?: return null
                val type = call?.expressionType?.let { mapType(it, method.typeInfo(), method) } ?: return null
                val transformed = instanceCall(arguments[0], "invoke",
                    listOf(resultValue(receiver) ?: return null)) ?: return null
                val success = staticCallOn("kotlin.Result", "constructor-impl", listOf(transformed)) ?: return null
                runtime.newInlineConditionalBuilder().setCondition(succeeded)
                    .setIfTrue(runtime.newCast(success, type)).setIfFalse(runtime.newCast(receiver, type))
                    .setSource(runtime.noSource()).build(runtime)
            }
            // `list.getOrElse(i) { … }`: kotlinc inlines `i >= 0 && i <= lastIndex ? get(i) : defaultValue(i)` (#15)
            id == "kotlin.collections.getOrElse" && on == "kotlin.collections.List" && receiver != null && n == 2
                && rereadable(receiver) && rereadable(arguments[0]) -> {
                val index = arguments[0]
                val size = instanceCall(receiver, "size", listOf()) ?: return null
                val inRange = runtime.newBinaryOperatorBuilder()
                    .setLhs(runtime.newBinaryOperatorBuilder().setLhs(index).setRhs(runtime.newInt(0))
                        .setOperator(runtime.greaterEqualsOperatorInt()).setPrecedence(runtime.precedenceRelational())
                        .setParameterizedType(runtime.booleanParameterizedType()).setSource(runtime.noSource()).build())
                    .setRhs(runtime.newBinaryOperatorBuilder().setLhs(index).setRhs(size)
                        .setOperator(runtime.lessOperatorInt()).setPrecedence(runtime.precedenceRelational())
                        .setParameterizedType(runtime.booleanParameterizedType()).setSource(runtime.noSource()).build())
                    .setOperator(runtime.andOperatorBool()).setPrecedence(runtime.precedenceLogicalAnd())
                    .setParameterizedType(runtime.booleanParameterizedType()).setSource(runtime.noSource()).build()
                val element = instanceCall(receiver, "get", listOf(index)) ?: return null
                val fallback = instanceCall(arguments[1], "invoke", listOf(index)) ?: return null
                runtime.newInlineConditionalBuilder().setCondition(inRange)
                    .setIfTrue(element).setIfFalse(fallback).setSource(runtime.noSource()).build(runtime)
            }
            // `map.getOrElse(k) { … }`: kotlinc inlines `get(k) ?: defaultValue()`; the get is read twice, so the map and
            // the key must be free to read twice (#15)
            id == "kotlin.collections.getOrElse" && on == "kotlin.collections.Map" && receiver != null && n == 2
                && rereadable(receiver) && rereadable(arguments[0]) -> {
                val value = instanceCall(receiver, "get", listOf(arguments[0])) ?: return null
                orElse(value, instanceCall(arguments[1], "invoke", listOf()) ?: return null)
            }
            // `c.ifEmpty { … }` (collection, map, array, text), `s.ifBlank { … }`: kotlinc inlines
            // `if (isEmpty()) defaultValue() else this`. As a call it had no contract, and its receiver, a `C` bounded by
            // Collection, read as modified: Exposed's IdTable.idColumns (#276)
            id in IF_EMPTY && receiver != null && n == 1 && rereadable(receiver) -> {
                val empty = when {
                    id == "kotlin.text.ifBlank" -> stdlibStatic("kotlin.text", "isBlank", "kotlin.CharSequence", listOf(receiver), method)
                    id == "kotlin.text.ifEmpty" -> lengthIsZero(receiver) ?: instanceCall(receiver, "isEmpty", listOf())
                    receiver.parameterizedType().arrays() > 0 -> runtime.newEquals(runtime.newArrayLengthBuilder()
                        .setExpression(receiver).setSource(runtime.noSource()).build(), runtime.newInt(0))
                    else -> instanceCall(receiver, "isEmpty", listOf())
                } ?: return null
                val type = call?.expressionType?.let { mapType(it, method.typeInfo(), method) } ?: return null
                val defaultValue = instanceCall(arguments[0], "invoke", listOf()) ?: return null
                runtime.newInlineConditionalBuilder().setCondition(empty)
                    .setIfTrue(runtime.newCast(defaultValue, type)).setIfFalse(receiver)
                    .setSource(runtime.noSource()).build(runtime)
            }
            // an ARRAY's isEmpty/isNotEmpty is `a.length == 0`: before the collection branch, which would ask an array
            // for an isEmpty() method and give up (#15)
            (id == "kotlin.collections.isEmpty" || id == "kotlin.collections.isNotEmpty") && receiver != null && n == 0
                && receiver.parameterizedType().arrays() > 0 -> {
                val empty = runtime.newEquals(runtime.newArrayLengthBuilder().setExpression(receiver)
                    .setSource(runtime.noSource()).build(), runtime.newInt(0))
                if (id.endsWith("isEmpty")) empty else not(empty)
            }
            // collections
            id == "kotlin.collections.isNotEmpty" && receiver != null && n == 0 ->
                instanceCall(receiver, "isEmpty", listOf())?.let { not(it) }
            id == "kotlin.collections.isNullOrEmpty" && receiver != null && n == 0 && rereadable(receiver) ->
                instanceCall(receiver, "isEmpty", listOf())?.let { empty ->
                    runtime.newBinaryOperatorBuilder().setLhs(runtime.newEquals(receiver, runtime.nullConstant()))
                        .setRhs(empty).setOperator(runtime.orOperatorBool()).setPrecedence(runtime.precedenceLogicalOr())
                        .setParameterizedType(runtime.booleanParameterizedType()).setSource(runtime.noSource()).build() }
            // an ARRAY's orEmpty is REIFIED, so ACC_SYNTHETIC: `a ?: new T[0]`, which is what kotlinc inlines (#15)
            id == "kotlin.collections.orEmpty" && on == "kotlin.Array" && receiver != null && n == 0 -> {
                val arrayType = receiver.parameterizedType().takeIf { it.arrays() > 0 } ?: return null
                val empty = runtime.newConstructorCallBuilder().setSource(runtime.noSource())
                    .setConstructor(arrayCreationConstructor(arrayType)).setConcreteReturnType(arrayType)
                    .setDiamond(runtime.diamondNo()).setParameterExpressions(listOf(runtime.newInt(0))).build()
                if (rereadable(receiver)) orElse(receiver, empty)
                else staticCallOn("java.util.Objects", "requireNonNullElse", listOf(receiver, empty))
            }
            // a COLLECTION's toTypedArray is REIFIED, so ACC_SYNTHETIC: `c.toArray(new T[0])`, which is what kotlinc
            // inlines; the jdk archive contracts Collection.toArray(T[]) (#15)
            id == "kotlin.collections.toTypedArray" && on == "kotlin.collections.Collection" && receiver != null && n == 0 -> {
                val arrayType = call?.expressionType?.let { mapType(it, method.typeInfo(), method) }
                    ?.takeIf { it.arrays() == 1 && !it.copyWithOneFewerArrays().isPrimitiveExcludingVoid } ?: return null
                instanceCall(receiver, "toArray", listOf(runtime.newConstructorCallBuilder().setSource(runtime.noSource())
                    .setConstructor(arrayCreationConstructor(arrayType)).setConcreteReturnType(arrayType)
                    .setDiamond(runtime.diamondNo()).setParameterExpressions(listOf(runtime.newInt(0))).build()))
            }
            // THE @InlineOnly LOOPS: each becomes the chain of public calls computing the same value, which reads the
            // receiver as the loop does -- eagerly where the loop may stop early, which changes no modification (#15)
            id == "kotlin.collections.firstNotNullOfOrNull" && receiver != null && n == 1
                && (on == "kotlin.collections.Iterable" || on == "kotlin.Array") ->
                stdlibStatic("kotlin.collections", "mapNotNull", on, listOf(receiver) + arguments, method)
                    ?.let { stdlibStatic("kotlin.collections", "firstOrNull", "kotlin.collections.Iterable", listOf(it), method) }
            id == "kotlin.sequences.firstNotNullOfOrNull" && receiver != null && n == 1 ->
                stdlibStatic("kotlin.sequences", "mapNotNull", on, listOf(receiver) + arguments, method)
                    ?.let { stdlibStatic("kotlin.sequences", "firstOrNull", on, listOf(it), method) }
            id == "kotlin.collections.findLast" && receiver != null && n == 1
                && (on == "kotlin.collections.Iterable" || on == "kotlin.collections.List" || isJvmArray(on)) ->
                stdlibStatic("kotlin.collections", "lastOrNull", on, listOf(receiver) + arguments, method)
            id == "kotlin.collections.sumOf" && on == "kotlin.collections.Iterable" && receiver != null && n == 1 -> {
                val sum = when ((call?.expressionType as? KaClassType)?.classId?.asFqNameString()) {
                    "kotlin.Int" -> "sumOfInt"
                    "kotlin.Long" -> "sumOfLong"
                    "kotlin.Double" -> "sumOfDouble"
                    else -> return null
                }
                stdlibStatic("kotlin.collections", "map", on, listOf(receiver) + arguments, method)
                    ?.let { mapped -> staticOnSameClass(mapped, sum, listOf(mapped), null) }
            }
            (id == "kotlin.collections.minOf" || id == "kotlin.collections.maxOf") && on == "kotlin.collections.Iterable"
                && receiver != null && n == 1 ->
                stdlibStatic("kotlin.collections", "map", on, listOf(receiver) + arguments, method)?.let { mapped ->
                    val result = call?.expressionType?.let { mapType(it, method.typeInfo(), method) }
                    staticOnSameClass(mapped, if (id.endsWith("minOf")) "minOrThrow" else "maxOrThrow", listOf(mapped),
                        result?.erasedForFQN()?.fullyQualifiedName()?.let { if (it == "double" || it == "float") it else "Comparable" }) // as erased names have it: without java.lang
                }
            // `x ?: emptyList()`; a receiver that cannot be read twice (`f().orEmpty()`) evaluates once through
            // Objects.requireNonNullElse, which the jdk archive contracts as @Identity
            (id == "kotlin.collections.orEmpty" || id == "kotlin.sequences.orEmpty") && receiver != null && n == 0 -> when (on) {
                "kotlin.collections.List", "kotlin.collections.Collection" ->
                    stdlibStatic("kotlin.collections", "emptyList", null, listOf(), method)
                "kotlin.collections.Set" -> stdlibStatic("kotlin.collections", "emptySet", null, listOf(), method)
                "kotlin.collections.Map" -> stdlibStatic("kotlin.collections", "emptyMap", null, listOf(), method)
                "kotlin.sequences.Sequence" -> stdlibStatic("kotlin.sequences", "emptySequence", null, listOf(), method)
                else -> null
            }?.let { empty -> if (rereadable(receiver)) orElse(receiver, empty)
                              else staticCallOn("java.util.Objects", "requireNonNullElse", listOf(receiver, empty)) }
            // REIFIED, so ACC_SYNTHETIC: `s.filterIsInstance<X>()` has no callable method; the JVM overload taking
            // X's Class (CollectionsKt___CollectionsJvmKt & co.) does exactly the same
            (id == "kotlin.collections.filterIsInstance" || id == "kotlin.sequences.filterIsInstance")
                && receiver != null && n == 0 && call != null ->
                reifiedClassLiteral(call, method)?.let { klass ->
                    stdlibStatic(id.substringBeforeLast('.'), "filterIsInstance", on, listOf(receiver, klass), method) }
            // `String(bytes)` / `bytes.toString(charset)`: kotlinc inlines `new String(bytes, charset)`
            id == "kotlin.text.String" && receiver == null && n in 1..2
                && arguments[0].parameterizedType().arrays() == 1
                && arguments[0].parameterizedType().typeInfo()?.fullyQualifiedName() == "byte" -> {
                val charset = if (n == 2) arguments[1] else typeNamed("java.nio.charset.StandardCharsets")
                    ?.let { t -> t.fields().firstOrNull { it.name() == "UTF_8" }?.let { staticFieldRef(it, t) } } ?: return null
                newInstance("java.lang.String", listOf(arguments[0], charset))
            }
            // `String(chars)`, `String(chars, offset, length)`: the java.lang.String constructors of the same shape
            id == "kotlin.text.String" && receiver == null && (n == 1 || n == 3)
                && arguments[0].parameterizedType().arrays() == 1
                && arguments[0].parameterizedType().typeInfo()?.fullyQualifiedName() == "char" ->
                newInstance("java.lang.String", arguments)
            id == "kotlin.text.toRegex" && on == "kotlin.String" && receiver != null && n <= 1 ->
                newInstance("kotlin.text.Regex", listOf(receiver) + arguments)
            id == "kotlin.collections.toString" && on == "kotlin.ByteArray" && receiver != null && n == 1 ->
                newInstance("java.lang.String", listOf(receiver, arguments[0]))
            id == "kotlin.collections.contains" && on == "kotlin.collections.Map" && receiver != null && n == 1 ->
                instanceCall(receiver, "containsKey", arguments)
            // census 2026-11-16 (#15): the Map/Collection members kotlinc inlines to the java.util call of the same meaning
            id == "kotlin.collections.containsKey" && on == "kotlin.collections.Map" && receiver != null && n == 1 ->
                instanceCall(receiver, "containsKey", arguments)
            id == "kotlin.collections.remove" && on == "kotlin.collections.MutableMap" && receiver != null && n == 1 ->
                instanceCall(receiver, "remove", arguments)
            id == "kotlin.collections.count" && on == "kotlin.collections.Collection" && receiver != null && n == 0 ->
                instanceCall(receiver, "size", listOf())
            // an array's contentEquals/contentHashCode/contentToString: kotlinc inlines java.util.Arrays' equals/hashCode/
            // toString, which the jdk archive contracts; as K2 names them, private facade methods read as modifying (#15)
            (id == "kotlin.collections.contentEquals" && n == 1 || id == "kotlin.collections.contentHashCode" && n == 0
                || id == "kotlin.collections.contentToString" && n == 0)
                && receiver != null && receiver.parameterizedType().arrays() == 1 ->
                staticCallOn("java.util.Arrays", when (id) {
                    "kotlin.collections.contentEquals" -> "equals"
                    "kotlin.collections.contentHashCode" -> "hashCode"
                    else -> "toString"
                }, listOf(receiver) + arguments)
            // `map[k]` on a read-only Map is the @InlineOnly `get` extension: kotlinc inlines `map.get(k)` (#15)
            id == "kotlin.collections.get" && on == "kotlin.collections.Map" && receiver != null && n == 1 ->
                instanceCall(receiver, "get", arguments)
            // `find` is `firstOrNull(predicate)` by another name
            id == "kotlin.collections.find" && on == "kotlin.collections.Iterable" && receiver != null && n == 1 ->
                stdlibStatic("kotlin.collections", "firstOrNull", on, listOf(receiver) + arguments, method)
            id == "kotlin.collections.find" && isJvmArray(on) && receiver != null && n == 1 ->
                stdlibStatic("kotlin.collections", "firstOrNull", on, listOf(receiver) + arguments, method)
            id == "kotlin.sequences.find" && on == "kotlin.sequences.Sequence" && receiver != null && n == 1 ->
                stdlibStatic("kotlin.sequences", "firstOrNull", on, listOf(receiver) + arguments, method)
            // text: kotlinc inlines CharSequence.isEmpty() as `length() == 0`
            id == "kotlin.text.isEmpty" && on == "kotlin.CharSequence" && receiver != null && n == 0 -> lengthIsZero(receiver)
            id == "kotlin.text.isNotEmpty" && on == "kotlin.CharSequence" && receiver != null && n == 0 ->
                lengthIsZero(receiver)?.let { not(it) }
            id == "kotlin.text.isNullOrEmpty" && on == "kotlin.CharSequence" && receiver != null && n == 0
                && rereadable(receiver) -> lengthIsZero(receiver)?.let { empty ->
                    runtime.newBinaryOperatorBuilder().setLhs(runtime.newEquals(receiver, runtime.nullConstant()))
                        .setRhs(empty).setOperator(runtime.orOperatorBool()).setPrecedence(runtime.precedenceLogicalOr())
                        .setParameterizedType(runtime.booleanParameterizedType()).setSource(runtime.noSource()).build() }
            id == "kotlin.text.matches" && on == "kotlin.CharSequence" && receiver != null && n == 1 ->
                instanceCall(arguments[0], "matches", listOf(receiver))
            id == "kotlin.text.contains" && receiver != null && n == 1
                && arguments[0].parameterizedType().typeInfo()?.fullyQualifiedName() == "kotlin.text.Regex" ->
                instanceCall(arguments[0], "containsMatchIn", listOf(receiver))
            id == "kotlin.text.replace" && receiver != null && n == 2
                && arguments[0].parameterizedType().typeInfo()?.fullyQualifiedName() == "kotlin.text.Regex" ->
                instanceCall(arguments[0], "replace", listOf(receiver, arguments[1]))
            id == "kotlin.text.format" && on == "kotlin.String" && receiver != null ->
                staticCallOn("java.lang.String", "format", listOf(receiver) + arguments)
            (id == "kotlin.text.lowercase" || id == "kotlin.text.uppercase") && on == "kotlin.String" && receiver != null -> {
                val jvm = if (id.endsWith("lowercase")) "toLowerCase" else "toUpperCase"
                val locale = arguments.singleOrNull() ?: typeNamed("java.util.Locale")?.let { l ->
                    l.fields().firstOrNull { it.name() == "ROOT" }?.let { staticFieldRef(it, l) } } ?: return null
                if (n > 1) null else instanceCall(receiver, jvm, listOf(locale))
            }
            id == "kotlin.text.toByteArray" && on == "kotlin.String" && receiver != null && n == 1 ->
                instanceCall(receiver, "getBytes", arguments)
            id == "kotlin.text.appendLine" && receiver != null && n == 1 ->
                instanceCall(receiver, "append", arguments)?.let { instanceCall(it, "append", listOf(runtime.newChar('\n'))) }
            id == "kotlin.text.appendLine" && receiver != null && n == 0 ->
                instanceCall(receiver, "append", listOf(runtime.newChar('\n')))
            // io
            id == "kotlin.io.println" && receiver == null && n <= 1 ->
                typeNamed("java.lang.System")?.let { system -> system.fields().firstOrNull { it.name() == "out" }
                    ?.let { instanceCall(staticFieldRef(it, system), "println", arguments) } }
            id == "kotlin.io.print" && receiver == null && n == 1 ->
                typeNamed("java.lang.System")?.let { system -> system.fields().firstOrNull { it.name() == "out" }
                    ?.let { instanceCall(staticFieldRef(it, system), "print", arguments) } }
            // the stream adapters: what each inlines is the java.io constructor that wraps the stream (#15)
            id == "kotlin.io.reader" && on == "java.io.InputStream" && receiver != null && n <= 1 ->
                charsetOrUtf8(arguments)?.let { newInstance("java.io.InputStreamReader", listOf(receiver, it)) }
            id == "kotlin.io.bufferedReader" && on == "java.io.InputStream" && receiver != null && n <= 1 ->
                charsetOrUtf8(arguments)?.let { newInstance("java.io.InputStreamReader", listOf(receiver, it)) }
                    ?.let { newInstance("java.io.BufferedReader", listOf(it)) }
            id == "kotlin.io.buffered" && on == "java.io.Reader" && receiver != null && n <= 1 ->
                newInstance("java.io.BufferedReader", listOf(receiver) + arguments)
            id == "kotlin.io.inputStream" && on == "java.io.File" && receiver != null && n == 0 ->
                newInstance("java.io.FileInputStream", listOf(receiver))
            id == "kotlin.io.inputStream" && on == "kotlin.ByteArray" && receiver != null && (n == 0 || n == 2) ->
                newInstance("java.io.ByteArrayInputStream", listOf(receiver) + arguments)
            id == "kotlin.io.byteInputStream" && on == "kotlin.String" && receiver != null && n == 1 ->
                instanceCall(receiver, "getBytes", arguments)?.let { newInstance("java.io.ByteArrayInputStream", listOf(it)) }
            id.startsWith("kotlin.io.path.") && on == "java.nio.file.Path" && receiver != null -> when (id.removePrefix("kotlin.io.path.")) {
                "exists", "isRegularFile", "isDirectory", "notExists", "isReadable", "isWritable" ->
                    staticCallOn("java.nio.file.Files", id.removePrefix("kotlin.io.path."), listOf(receiver) + arguments)
                "absolute" -> if (n == 0) instanceCall(receiver, "toAbsolutePath", listOf()) else null
                // the options, a vararg written out, pass on as they are (#15)
                "inputStream" -> staticCallOn("java.nio.file.Files", "newInputStream", listOf(receiver) + arguments)
                else -> null
            }
            // `Path(base, *more)` is `Paths.get(base, *more)` (#15)
            id == "kotlin.io.path.Path" && receiver == null && n >= 1 ->
                staticCallOn("java.nio.file.Paths", "get", arguments)
            // preconditions in expression position
            (id == "kotlin.requireNotNull" || id == "kotlin.checkNotNull") && n in 1..2 -> {
                val message = if (n == 2) lazyMessage(call?.valueArguments?.get(1)?.getArgumentExpression(), method, locals)
                    ?.let { messageOf(it) } ?: return null else null
                staticCallOn("java.util.Objects", "requireNonNull", listOfNotNull(arguments[0], message))
            }
            else -> null
        }
    }

    /** A static of the class [sibling] calls into, by its JVM name: `sumOfInt` beside the `map` it sums. */
    private fun staticOnSameClass(sibling: Expression, jvmName: String, arguments: List<Expression>,
                                  returnTypeFqn: String?): Expression? {
        val owner = (sibling as? MethodCall)?.methodInfo()?.typeInfo()?.let { members(it) } ?: return null
        val callee = resolveCallee(owner, jvmName, arguments, returnTypeFqn)?.takeIf { it.isStatic } ?: return null
        return runtime.newMethodCallBuilder().setObject(staticQualifier(owner)).setObjectIsImplicit(false)
            .setMethodInfo(callee).setParameterExpressions(arguments).setConcreteReturnType(callee.returnType())
            .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
    }

    /** `X.class` for the single reified type argument of [call]; null when it is itself a type parameter. */
    private fun KaSession.reifiedClassLiteral(call: KtCallExpression, method: MethodInfo): Expression? {
        val argument = call.resolveToCall()?.singleFunctionCallOrNull()?.typeArgumentsMapping?.values?.singleOrNull()
            ?: return null
        if (argument is KaTypeParameterType) return null
        val type = mapType(argument, method.typeInfo()).takeIf { it.typeInfo() != null }?.erased() ?: return null
        return runtime.newClassExpressionBuilder(type).setSource(runtime.noSource()).build()
    }

    /** The written charset, else `StandardCharsets.UTF_8`, the stdlib's default (`Charsets.UTF_8`). */
    private fun KaSession.charsetOrUtf8(arguments: List<Expression>): Expression? = arguments.singleOrNull()
        ?: typeNamed("java.nio.charset.StandardCharsets")
            ?.let { t -> t.fields().firstOrNull { it.name() == "UTF_8" }?.let { staticFieldRef(it, t) } }

    private fun lengthIsZero(receiver: Expression): Expression? =
        instanceCall(receiver, "length", listOf())?.let { runtime.newEquals(it, runtime.newInt(0)) }

    /** The value of a successful kotlin.Result: [receiver] itself, unboxed, as the `T` it holds. */
    private fun resultValue(receiver: Expression): Expression? {
        val held = receiver.parameterizedType().parameters().singleOrNull() ?: return null
        return runtime.newCast(receiver, held)
    }

    /** `x != null ? x : fallback`, typed as the call. */
    private fun orElse(value: Expression, fallback: Expression): Expression =
        runtime.newInlineConditionalBuilder()
            .setCondition(runtime.newEquals(value, runtime.nullConstant()))
            .setIfTrue(fallback).setIfFalse(value)
            .setSource(runtime.noSource()).build(runtime)

    /**
     * A call of a LOCAL function with a vararg parameter: its value's `invoke` takes the array, so the vararg arguments
     * are packed as `new T[]{…}` (javalin's `fun runConcurrently(vararg tasks: Runnable)` called with two lambdas).
     * Null when there is nothing to pack, or a spread or named argument is involved.
     */
    private fun KaSession.localVarargs(symbol: KaNamedFunctionSymbol?, call: KtCallExpression, arguments: List<Expression>,
                                       method: MethodInfo): List<Expression>? {
        if ((symbol?.psi as? KtNamedFunction)?.isLocal != true) return null
        val index = symbol.valueParameters.indexOfFirst { it.isVararg }.takeIf { it >= 0 } ?: return null
        if (call.valueArguments.any { it.getSpreadElement() != null || it.isNamed() }) return null
        val after = symbol.valueParameters.size - index - 1
        val packedCount = arguments.size - index - after
        if (packedCount < 0) return null
        val element = mapType(symbol.valueParameters[index].returnType, method.typeInfo())
        val arrayType = element.copyWithArrays(element.arrays() + 1)
        val initializer = runtime.newArrayInitializerBuilder().setSource(runtime.noSource()).setCommonType(element)
            .setExpressions(arguments.subList(index, index + packedCount)).build()
        val array = runtime.newConstructorCallBuilder().setSource(runtime.noSource())
            .setConstructor(arrayCreationConstructor(arrayType)).setConcreteReturnType(arrayType)
            .setDiamond(runtime.diamondNo()).setParameterExpressions(listOf(runtime.newEmptyExpression()))
            .setArrayInitializer(initializer).build()
        return arguments.subList(0, index) + array + arguments.subList(index + packedCount, arguments.size)
    }

    /** `receiver.name(argument)` for a member operator, `Facade.name(receiver, argument)` for a top-level extension. */
    private fun KaSession.operatorCallOn(symbol: KaNamedFunctionSymbol, name: String, receiver: Expression, argument: Expression,
                                         statement: KtBinaryExpression, method: MethodInfo): Expression? {
        val returnType = (if (name.endsWith("Assign")) null else statement.left?.expressionType)
            ?.let { mapType(it, method.typeInfo()) }
        if (symbol.receiverParameter == null) {
            val callee = receiver.parameterizedType().typeInfo()?.let { resolveCallee(it, name, listOf(argument)) } ?: return null
            return runtime.newMethodCallBuilder().setObject(receiver).setObjectIsImplicit(false).setMethodInfo(callee)
                .setParameterExpressions(listOf(argument)).setConcreteReturnType(returnType?.takeUnless { callee.returnType().isVoid } ?: callee.returnType())
                .setTypeArguments(listOf()).setSource(source(statement, "-")).build()
        }
        if ((symbol.psi as? KtNamedFunction)?.containingClassOrObject != null) return null // a member extension
        val facade = extensionFacade(symbol) ?: with(typeMapper) { loadLibraryFacadeFor(symbol) } ?: return null
        val callee = resolveCallee(facade, name, listOf(receiver, argument)) ?: return null
        return runtime.newMethodCallBuilder()
            .setObject(staticQualifier(facade))
            .setObjectIsImplicit(false).setMethodInfo(callee).setParameterExpressions(listOf(receiver, argument))
            .setConcreteReturnType(returnType?.takeUnless { callee.returnType().isVoid } ?: callee.returnType()).setTypeArguments(listOf())
            .setSource(source(statement, "-")).build()
    }

    private fun KaSession.rawStatement(statement: KtExpression, method: MethodInfo,
                                       locals: MutableMap<String, Variable>, index: String,
                                       label: String? = null): Statement = when {
        // `loop@ for (…) { … }`: a labelled statement -> convert the base and attach the label (so
        // `break@loop`/`continue@loop` have a named target). Any non-loop base just keeps the label too.
        statement is KtLabeledExpression -> rawStatement(
            statement.baseExpression ?: return runtime.newExpressionAsStatement(placeholder("k2-empty-label", statement)),
            method, locals, index, statement.getLabelName())
        statement is KtProperty && statement.isLocal -> localVariableCreation(statement, method, locals, null)
        statement is KtNamedFunction && statement.isLocal -> convertLocalFunction(statement, method, locals)
            ?: runtime.newExpressionAsStatement(placeholder("k2-unsupported-expr:KtNamedFunction", statement))
        // `x = try { … } catch …`: a try statement whose branches assign their tail, as for `val x = try …` -- when the
        // target is a variable (a local, a field); a setter's property keeps the expression route
        statement is KtBinaryExpression && isAssignment(statement.operationToken) -> tryAssignment(statement, method, locals, index)
            ?: assignmentStatement(statement,
            statement.right?.let { convertExpression(it, method, locals) } ?: placeholder("k2-absent-assignment-value", statement),
            method, locals, index)
        // `return try { … } catch { … }`: lower the try-as-value to a try statement whose branches `return`
        // ⛔ convertTry's branches return from the innermost body; a non-local `return try …` keeps a placeholder
        statement is KtReturnExpression && statement.returnedExpression is KtTryExpression ->
            if (returnExitLevels(statement) == 0)
                convertTry(statement.returnedExpression as KtTryExpression, method, locals, index, returning = true)
            else runtime.newExpressionAsStatement(placeholder("k2-non-local-return-of-try", statement))
        statement is KtReturnExpression -> returnStatement(statement,
            statement.returnedExpression?.let { convertExpression(it, method, locals) }
                ?.takeUnless { isUnitValue(it) && returnsVoid(statement) } ?: runtime.newEmptyExpression())
        statement is KtIfExpression -> runtime.newIfElseBuilder()
            .setExpression(statement.condition?.let { convertExpression(it, method, locals) }
                ?: placeholder("k2-absent-condition", statement))
            .setIfBlock(convertBlock(statement.then, method, locals, "$index.0"))
            .setElseBlock(convertBlock(statement.`else`, method, locals, "$index.1"))
            .setSource(runtime.noSource()).build()
        statement is KtWhileExpression -> runtime.newWhileBuilder()
            .setExpression(statement.condition?.let { convertExpression(it, method, locals) }
                ?: placeholder("k2-absent-condition", statement))
            .setBlock(convertBlock(statement.body, method, locals, "$index.0"))
            .also { b -> label?.let { b.setLabel(it) } }
            .setSource(runtime.noSource()).build()
        statement is KtForExpression -> {
            // for (x in iterable) { … } -> ForEachStatement; x is a local in scope for the body
            val parameter = statement.loopParameter
            // `for ((k, v) in map)`: ONE loop variable on the JVM, whose entries the body opens by reading, as a
            // destructured lambda parameter does
            val destructuring = parameter?.destructuringDeclaration
            val name = if (destructuring != null) "\$dstr" else parameter?.name ?: "_"
            val type = (parameter?.symbol as? KaVariableSymbol)?.let { mapType(it.returnType, method.typeInfo()) }
                ?: runtime.objectParameterizedType()
            val loopVariable = hiding(runtime.newLocalVariable(name, type, runtime.newEmptyExpression()), parameter, locals)
            parameter?.let { localDeclared(it, loopVariable) }
            val prologue: (MutableMap<String, Variable>) -> List<Statement> = { scope ->
                destructuring?.let { d ->
                    destructure(d.entries, { variableExpression(loopVariable) }, d, method, scope)
                        .takeIf { it.isNotEmpty() }?.let { vs ->
                            val builder = runtime.newLocalVariableCreationBuilder().setLocalVariable(vs.first())
                            vs.drop(1).forEach { builder.addOtherLocalVariable(it) }
                            listOf(builder.setSource(runtime.noSource()).build())
                        }
                }.orEmpty()
            }
            runtime.newForEachBuilder()
                .setInitializer(runtime.newLocalVariableCreation(loopVariable))
                .setExpression(statement.loopRange?.let { convertExpression(it, method, locals) }
                    ?: placeholder("k2-absent-loop-range", statement))
                .setBlock(convertBlock(statement.body, method, locals + (name to loopVariable), "$index.0", prologue))
                .also { b -> label?.let { b.setLabel(it) } }
                .setSource(runtime.noSource()).build()
        }
        statement is KtWhenExpression -> convertWhen(statement, method, locals, index)
        statement is KtDoWhileExpression -> runtime.newDoBuilder()
            .setExpression(statement.condition?.let { convertExpression(it, method, locals) }
                ?: placeholder("k2-absent-condition", statement))
            .setBlock(convertBlock(statement.body, method, locals, "$index.0"))
            .also { b -> label?.let { b.setLabel(it) } }
            .setSource(runtime.noSource()).build()
        statement is KtBreakExpression -> runtime.newBreakBuilder()
            .also { b -> statement.getLabelName()?.let { b.setGoToLabel(it) } } // break@label
            .setSource(runtime.noSource()).build()
        statement is KtContinueExpression -> runtime.newContinueBuilder()
            .also { b -> statement.getLabelName()?.let { b.setGoToLabel(it) } } // continue@label
            .setSource(runtime.noSource()).build()
        // `error(m)`, `TODO()`, `require(c) { m }`, `check(c)`: @InlineOnly, and kotlinc inlines a throw
        statement is KtCallExpression && callableIdOf(statement) in INLINE_ONLY_STATEMENTS ->
            inlineOnlyStatement(statement, method, locals, index)
                ?: runtime.newExpressionAsStatement(convertExpression(statement, method, locals))
        statement is KtThrowExpression -> runtime.newThrowBuilder()
            .setExpression(statement.thrownExpression?.let { convertExpression(it, method, locals) }
                ?: placeholder("k2-absent-thrown", statement))
            .setSource(runtime.noSource()).build()
        statement is KtTryExpression -> convertTry(statement, method, locals, index)
        statement is KtDestructuringDeclaration -> convertDestructuring(statement, method, locals)
        // a local class/interface declared in the body: `class C : A { … }` -> a LocalTypeDeclaration statement
        statement is KtClassOrObject -> convertLocalType(statement, method, locals)
        else -> runtime.newExpressionAsStatement(convertExpression(statement, method, locals))
    }

    /**
     * A local type declaration `class C : A { … }` inside a method body. Builds the local type (via the member
     * converter, so it gets its full members) with the enclosing method's parameters and locals available for
     * capture, and wraps it in a [io.codelaser.maddi.cst.api.statement.LocalTypeDeclaration].
     */
    private fun KaSession.convertLocalType(declaration: KtClassOrObject, method: MethodInfo,
                                           locals: Map<String, Variable>): Statement {
        // capture set: the enclosing method's locals PLUS its parameters (parameters are not in `locals`),
        // so a read of an enclosing variable inside the local type's methods resolves to it
        val captured = locals + method.parameters().associateBy { it.name() }
        val typeInfo = with(memberConverter) { buildLocalType(method, declaration, captured) }
        return runtime.newLocalTypeDeclarationBuilder().setTypeInfo(typeInfo).setSource(runtime.noSource()).build()
    }

    /**
     * `val (a, b) = p` -> a multi-variable [LocalVariableCreation] where each local's initializer is the
     * matching `p.componentN()` call (when that component resolves on `p`'s type; else a placeholder). The
     * locals enter scope so later references resolve.
     */
    private fun KaSession.convertDestructuring(statement: KtDestructuringDeclaration, method: MethodInfo,
                                               locals: MutableMap<String, Variable>): Statement {
        // a STABLE reference (see destructuringLowering for the rest): each entry re-reads it, a fresh node per read
        val initializer = statement.initializer
            ?: return runtime.newExpressionAsStatement(placeholder("k2-absent-destructuring-value", statement))
        return destructuringStatement(statement, { convertExpression(initializer, method, locals) }, method, locals)
    }

    /** The locals of `val (a, b) = …` as one creation, each entry reading its component from [source]. */
    private fun KaSession.destructuringStatement(statement: KtDestructuringDeclaration, source: () -> Expression,
                                                 method: MethodInfo, locals: MutableMap<String, Variable>): Statement {
        val variables = destructure(statement.entries, source, statement, method, locals)
        if (variables.isEmpty()) return runtime.newExpressionAsStatement(placeholder("k2-destructuring", statement))
        val builder = runtime.newLocalVariableCreationBuilder().setLocalVariable(variables.first())
        variables.drop(1).forEach { builder.addOtherLocalVariable(it) }
        return builder.setSource(runtime.noSource()).build()
    }

    /**
     * A LOCAL function, `fun g(x: X): R { … }` in a body, as a local variable holding its function object:
     * `Function1<X, R> g = x -> { … }`, a lambda over an anonymous type implementing `kotlin.jvm.functions.FunctionN`
     * -- the shape a function value already has, so `g(x)` is `g.invoke(x)` and `::g` is `g`. A local EXTENSION
     * takes its receiver as the first parameter, `$receiver`, as a receiver lambda does. The variable is in scope in
     * its own body (a recursive call). Captured locals stay closure reads, as in any lambda.
     * (kotlinc compiles a non-capturing one to a synthetic static method `outer$g` instead; both call one body.)
     */
    private fun KaSession.convertLocalFunction(fn: KtNamedFunction, method: MethodInfo,
                                               locals: MutableMap<String, Variable>): Statement? {
        val symbol = fn.symbol as? KaNamedFunctionSymbol ?: return null
        val name = fn.name ?: return null
        val enclosingType = method.typeInfo()
        val receiverType = symbol.receiverParameter?.let { mapType(it.returnType, enclosingType, method) }
        val valueParameters = listOfNotNull(receiverType?.let { "\$receiver" to it }) +
            symbol.valueParameters.map { p -> p.name.asString() to mapType(p.returnType, enclosingType, method)
                .let { if (p.isVararg) it.copyWithArrays(it.arrays() + 1) else it } } // `vararg t: T` is a T[]
        val kotlinReturnType = mapReturnType(symbol.returnType, enclosingType, method)
        // a SUSPEND local function is a suspend function value: `invoke(…, Continuation<R> $completion): Object`, as a
        // suspend lambda is; a call passes the caller's continuation (continuationArguments), a suspend call in its
        // body passes this one on (Exposed's `suspend fun S2.handleBatchException(…)` inside executeBatch)
        val continuation = if (symbol.isSuspend) with(typeMapper) { continuationType(kotlinReturnType) } else null
        val parameters = valueParameters + listOfNotNull(continuation?.let { "\$completion" to it })
        val returnType = if (continuation != null) runtime.objectParameterizedType() else kotlinReturnType
        val functionN = (findClass(org.jetbrains.kotlin.name.ClassId.fromString("kotlin/jvm/functions/Function${parameters.size}"))
            as? KaNamedClassSymbol)?.let { classTypeInfo(it) } ?: return null
        val boxedReturn = if (returnType == runtime.voidParameterizedType()) runtime.objectParameterizedType()
                          else returnType.ensureBoxed(runtime)
        val functionalType = runtime.newParameterizedType(functionN,
            parameters.map { it.second.ensureBoxed(runtime) } + boxedReturn)

        val anonymousType = runtime.newAnonymousType(enclosingType, enclosingType.builder().getAndIncrementAnonymousTypes())
        anonymousType.builder().setAccess(runtime.accessPrivate()).setTypeNature(runtime.typeNatureClass())
            .setParentClass(runtime.objectParameterizedType())
        val sam = runtime.newMethod(anonymousType, "invoke", runtime.methodTypeMethod())
        val samBuilder = sam.builder()
        parameters.forEach { (n, t) -> samBuilder.addParameter(n, t) }
        samBuilder.setReturnType(returnType).setAccess(runtime.accessPublic()).setSynthetic(true).commitParameters()

        // declared first, so the body can call itself
        val variable = hiding(runtime.newLocalVariable(name, functionalType), fn, locals)
        locals[name] = variable
        val bodyScope: MutableMap<String, Variable> = locals.toMutableMap()
        sam.parameters().forEach { bodyScope[it.name()] = it }
        // reachable from lambdas nested in the body, whose own `$receiver` shadows the name (`with(session) { … }`)
        if (receiverType != null) bodyScope[receiverKey(fn)] = sam.parameters()[0]
        // converted as any function body is: an expression body's lowerings (an inlined scope function, a jump elvis,
        // a value `try`) apply, where a bare conversion of the expression kept them as calls and placeholders (#98)
        val body = if (fn.bodyBlockExpression == null && fn.bodyExpression == null) runtime.emptyBlock()
            else convertBodyOfRaw(fn.bodyBlockExpression, fn.bodyExpression.takeIf { fn.bodyBlockExpression == null },
                kotlinReturnType != runtime.voidParameterizedType(), method, bodyScope)
        samBuilder.setMethodBody(normalizeIndices(body)).commit()
        anonymousType.builder().addMethod(sam).addInterfaceImplemented(functionalType).setEnclosingMethod(method)
            .setSingleAbstractMethod(sam).commit()
        val lambda = runtime.newLambdaBuilder().setMethodInfo(sam)
            .setOutputVariants(parameters.map { runtime.lambdaOutputVariantEmpty() }).setSource(runtime.noSource()).build()
        return runtime.newLocalVariableCreationBuilder()
            .setLocalVariable(hiding(runtime.newLocalVariable(name, functionalType, lambda), fn, locals).also { locals[name] = it })
            .setSource(runtime.noSource()).build()
    }

    /**
     * The local variables of a destructuring -- `val (a, b) = x`, or a lambda's `(a, b) ->` -- each initialised by
     * the component its entry reads from [source] (evaluated once per entry, as kotlinc reads a stable value). `_`
     * declares nothing. The component is the source type's `componentN()`, or, when K2 resolves it to the stdlib's
     * `Map.Entry` extension (`@InlineOnly`, absent from bytecode), the `getKey()`/`getValue()` kotlinc inlines.
     */
    /**
     * `val (a, b) = match.destructured`: `MatchResult.Destructured`'s `componentN()` is `@InlineOnly`, absent from the
     * class file (which has `getMatch()` and `toList()` only), and kotlinc inlines its body, `match.groupValues[N]`:
     * `d.getMatch().getGroupValues().get(N)`. Null for any other type, or when a link of that chain does not resolve.
     */
    private fun destructuredGroup(value: Expression, sourceType: TypeInfo, i: Int, type: ParameterizedType): Expression? {
        if (sourceType.fullyQualifiedName() != "kotlin.text.MatchResult.Destructured") return null
        fun call(obj: Expression, callee: MethodInfo, arguments: List<Expression>, returnType: ParameterizedType) =
            runtime.newMethodCallBuilder().setObject(obj).setObjectIsImplicit(false).setMethodInfo(callee)
                .setParameterExpressions(arguments).setConcreteReturnType(returnType).setTypeArguments(listOf())
                .setSource(runtime.noSource()).build()
        val getMatch = resolveCallee(sourceType, "getMatch", listOf()) ?: return null
        val match = call(value, getMatch, listOf(), getMatch.returnType())
        val getGroupValues = getMatch.returnType().typeInfo()?.let { members(it) }
            ?.let { resolveCallee(it, "getGroupValues", listOf()) } ?: return null
        val groups = call(match, getGroupValues, listOf(), getGroupValues.returnType())
        val index = listOf(runtime.newInt(i + 1))
        val get = getGroupValues.returnType().typeInfo()?.let { members(it) }?.let { resolveCallee(it, "get", index) }
            ?: return null
        return call(groups, get, index, type)
    }

    private fun KaSession.destructure(entries: List<KtDestructuringDeclarationEntry>, source: () -> Expression,
                                      psi: PsiElement, method: MethodInfo,
                                      locals: MutableMap<String, Variable>): List<LocalVariable> =
        entries.mapIndexedNotNull { i, entry ->
            val name = entry.name ?: return@mapIndexedNotNull null
            if (name == "_") return@mapIndexedNotNull null
            val type = (entry.symbol as? KaVariableSymbol)?.let { mapType(it.returnType, method.typeInfo()) }
                ?: runtime.objectParameterizedType()
            val value = source()
            val sourceType = value.parameterizedType().typeInfo()?.let { members(it) }
            val component = sourceType?.let { resolveCallee(it, "component${i + 1}", listOf()) }?.let { it to listOf() }
                ?: sourceType?.let { inlinedComponent(entry, it, i) }
            val init = component?.let { (callee, arguments) ->
                runtime.newMethodCallBuilder().setObject(value).setObjectIsImplicit(false).setMethodInfo(callee)
                    .setParameterExpressions(arguments).setConcreteReturnType(type).setTypeArguments(listOf())
                    .setSource(runtime.noSource()).build()
            } ?: extensionComponent(entry, value, type)
                ?: sourceType?.let { destructuredGroup(value, it, i, type) }
                ?: placeholder("k2-component${i + 1}", psi)
            hiding(runtime.newLocalVariable(name, type, init), entry, locals).also { locals[name] = it; localDeclared(entry, it) }
        }

    /**
     * A `componentN` declared as a top-level EXTENSION operator, called on its facade with the value as argument 0:
     * coil's `inline operator fun IntPair.component1() = first` for a value class that declares none of its own.
     */
    private fun KaSession.extensionComponent(entry: KtDestructuringDeclarationEntry, value: Expression,
                                             type: ParameterizedType): Expression? {
        val symbol = entry.resolveToCall()?.singleFunctionCallOrNull()?.symbol as? KaNamedFunctionSymbol ?: return null
        if (symbol.receiverParameter == null || (symbol.psi as? KtNamedFunction)?.containingClassOrObject != null) return null
        val facade = extensionFacade(symbol) ?: with(typeMapper) { loadLibraryFacadeFor(symbol) } ?: return null
        val callee = resolveCallee(facade, symbol.name.asString(), listOf(value)) ?: return null
        return runtime.newMethodCallBuilder()
            .setObject(staticQualifier(facade))
            .setObjectIsImplicit(false).setMethodInfo(callee).setParameterExpressions(listOf(value))
            .setConcreteReturnType(type).setTypeArguments(listOf()).setSource(runtime.noSource()).build()
    }

    /**
     * A stdlib `componentN` extension, `@InlineOnly` and so absent from bytecode, as the call kotlinc inlines --
     * when K2 says that is the call: `Map.Entry`'s `getKey()`/`getValue()`, a `List`'s `get(N-1)`.
     */
    private fun KaSession.inlinedComponent(entry: KtDestructuringDeclarationEntry, sourceType: TypeInfo,
                                           i: Int): Pair<MethodInfo, List<Expression>>? {
        val callee = entry.resolveToCall()?.singleFunctionCallOrNull()?.symbol as? KaNamedFunctionSymbol ?: return null
        if (callee.receiverParameter == null || callee.callableId?.packageName?.asString() != "kotlin.collections") return null
        return when (callee.receiverParameter?.returnType?.expandedSymbol?.classId?.asFqNameString()) {
            "kotlin.collections.Map.Entry" ->
                resolveCallee(sourceType, if (i == 0) "getKey" else "getValue", listOf())?.takeIf { i <= 1 }?.let { it to listOf() }
            "kotlin.collections.List" -> listOf<Expression>(runtime.newInt(i)).let { index ->
                resolveCallee(sourceType, "get", index)?.let { it to index } }
            else -> null
        }
    }

    /**
     * `try { … } catch (e: T) { … } finally { … }` -> [io.codelaser.maddi.cst.api.statement.TryStatement].
     * Each sub-block is indexed like the Java parser: try block `index.0`, catch i `index.(i+1)`, finally
     * last. Kotlin catch is single-type (no Java-style union), and the catch variable is in scope for its
     * block.
     */
    /**
     * `x = try { … } catch …`, or `x = if (c) null else try { … }` (a value `if` only a statement can hold, Exposed's
     * `values = …` in InsertSuspendExecutable), with `x` a variable: the statement assigning each branch's tail, as
     * for a declaration `val x = …`; null otherwise.
     */
    private fun KaSession.tryAssignment(statement: KtBinaryExpression, method: MethodInfo,
                                        locals: MutableMap<String, Variable>, index: String): Statement? {
        if (statement.operationToken != KtTokens.EQ) return null
        val value = statement.right?.let { KtPsiUtil.safeDeparenthesize(it) } ?: return null
        if (value !is KtTryExpression && !(value is KtIfExpression && value.needsStatementForm())) return null
        val target = (statement.left?.let { convertExpression(it, method, locals) } as? VariableExpression)?.variable()
            ?: return null
        return if (value is KtTryExpression) convertTry(value, method, locals, index, assignTo = target)
        else convertValueIf(value as KtIfExpression, method, locals, index, returning = false, assignTo = target)
    }

    private fun KaSession.convertTry(statement: KtTryExpression, method: MethodInfo,
                                     locals: MutableMap<String, Variable>, index: String,
                                     returning: Boolean = false, assignTo: Variable? = null): Statement {
        // a try USED AS A VALUE yields the tail of the try/catch blocks; Java has no try-expression, so it
        // lowers to a try STATEMENT whose branches `return` their tail (`return try { … }`) or ASSIGN it
        // (`val v = try { … }`, where the declaration is split off ahead of the statement).
        val convert = { body: KtExpression?, i: String ->
            convertValueBlock(body, method, locals, i, returning, assignTo)
        }
        val builder = runtime.newTryBuilder().setSource(runtime.noSource())
        builder.setBlock(convert(statement.tryBlock, "$index.0"))
        statement.catchClauses.forEachIndexed { i, catch ->
            val parameter = catch.catchParameter
            val type = (parameter?.symbol as? KaVariableSymbol)?.let { mapType(it.returnType, method.typeInfo()) }
                ?: runtime.objectParameterizedType()
            val name = parameter?.name ?: "e"
            val catchVariable = hiding(runtime.newLocalVariable(name, type, runtime.newEmptyExpression()), parameter, locals)
            parameter?.let { localDeclared(it, catchVariable) }
            val catchLocals = (locals + (name to catchVariable)).toMutableMap()
            builder.addCatchClause(
                runtime.newCatchClauseBuilder()
                    .addType(type)
                    .setCatchVariable(catchVariable)
                    .setFinal(false)
                    .setBlock(convertValueBlock(catch.catchBody, method, catchLocals, "$index.${i + 1}",
                            returning, assignTo))
                    .setSource(runtime.noSource()).build()
            )
        }
        // a finally never yields the try's value; the CST TryStatement always needs a finally block (empty if absent)
        builder.setFinallyBlock(statement.finallyBlock?.let {
            convertBlock(it.finalExpression, method, locals, "$index.${statement.catchClauses.size + 1}")
        } ?: runtime.newBlockBuilder().setSource(runtime.noSource()).build())
        return builder.build()
    }

    /**
     * Convert a block whose tail expression is its value, turning that tail into a `return` (Kotlin's
     * last-expression-is-the-value rule, for a block used as a value -- e.g. a `return try { … }` branch).
     * Only a plain expression tail is rewritten; a control-flow tail (if/when/loop) keeps its statement form.
     */
    private fun KaSession.convertReturningBlock(body: KtExpression?, method: MethodInfo,
                                                locals: Map<String, Variable>, blockIndex: String): Block =
        convertTailBlock(body, method, locals, blockIndex, returning = true) { value -> runtime.newReturnStatement(value) }

    /**
     * <b>A `when` arm in the position of a VALUE</b>, in the shape the Java parser gives a switch-expression arm:
     * a single expression is an expression statement (`case 0 -> -1`), a block ends in `yield` (`{ …; yield v; }`).
     * It used to be the statement form's block with a plain tail expression, so nothing marked the arm's value:
     * the analyzer's view of a switch expression reads its yields, and jfocus-transform's switch-expression lowering
     * (which turns the yields into returns) dropped every Kotlin `when` value -- all 58 on javalin.
     */
    private fun KaSession.convertYieldingArm(body: KtExpression?, method: MethodInfo,
                                             locals: Map<String, Variable>, blockIndex: String): Statement {
        val built = convertYieldingBlock(body, method, locals, blockIndex)
        // `x -> value` / `x -> throw …` alone: the Java parser's `case x -> value;` / `case x -> throw …;`. Nothing
        // else may follow a switch expression's arrow without braces.
        val only = built.statements().singleOrNull()
        if (body !is KtBlockExpression) {
            // the Java parser indexes an arm that is a bare expression or statement at `<entry>.0` (#75, measured
            // against the Java twins in the prepwork Kotlin tier)
            if (only is YieldStatement) return indexed(runtime.newExpressionAsStatement(only.expression()), "$blockIndex.0")
            if (only is ThrowStatement) return indexed(only, "$blockIndex.0")
        }
        return built
    }

    /** A branch that is (a block of) a single jump: `return`, `throw`, `break`, `continue`. */
    private fun KtIfExpression.hasAJumpBranch(): Boolean = listOf(then, `else`).any { branch ->
        val single = (branch as? KtBlockExpression)?.statements?.singleOrNull() ?: branch
        single is KtReturnExpression || single is KtThrowExpression || single is KtBreakExpression
                || single is KtContinueExpression
    }

    /** The statements of an arm (or of a branch of a value `if` in an arm), its value yielded at the tail. */
    private fun KaSession.convertYieldingBlock(body: KtExpression?, method: MethodInfo,
                                               locals: Map<String, Variable>, blockIndex: String): Block {
        val childLocals = locals.toMutableMap()
        val statements = when (body) {
            null -> emptyList()
            is KtBlockExpression -> body.statements
            else -> listOf(body)
        }
        val block = runtime.newBlockBuilder()
        if (blockIndex.isNotEmpty()) block.setSource(runtime.noSource().withIndex(blockIndex))
        statements.forEachIndexed { j, s ->
            val childIndex = if (blockIndex.isEmpty()) pad(j, statements.size) else "$blockIndex.${pad(j, statements.size)}"
            if (j != statements.lastIndex) {
                val lowered = atStatement(childIndex) { loweredStatements(s, method, childLocals, childIndex) }
                if (lowered != null) lowered.forEach { block.addStatement(it) }
                else convertHoisting(s, method, childLocals, childIndex).forEach { block.addStatement(it) }
                return@forEachIndexed
            }
            when {
                // a jump, a declaration, an assignment: no value, a statement like any other
                !isLambdaResultExpression(s) -> convertHoisting(s, method, childLocals, childIndex)
                    .forEach { block.addStatement(it) }
                // a value `if` that needs statements, or jumps in a branch: each branch yields its own value
                s is KtIfExpression && (s.needsStatementForm() || s.hasAJumpBranch()) ->
                    block.addStatement(runtime.newIfElseBuilder()
                        .setExpression(s.condition?.let { convertExpression(it, method, childLocals) }
                            ?: placeholder("k2-absent-condition", s))
                        .setIfBlock(convertYieldingBlock(s.then, method, childLocals, "$childIndex.0"))
                        .setElseBlock(convertYieldingBlock(s.`else`, method, childLocals, "$childIndex.1"))
                        .setSource(source(s, childIndex)).build())
                // `x -> left ?: return v`: the guard, then the (guarded) value yielded
                isControlFlowElvis(s) -> controlFlowElvisLowering(s, method, childLocals, childIndex, yieldValue = true)
                    ?.forEach { block.addStatement(it) }
                    ?: block.addStatement(indexed(runtime.newExpressionAsStatement(
                        placeholder("k2-when-arm-value-needs-statements", s)), childIndex))
                // `x -> try { … } catch (…) { … }`: each branch assigns a temporary, which is then yielded, as
                // destructuringLowering does for a value `try`
                s is KtTryExpression -> {
                    val type = s.expressionType?.let { mapType(it, method.typeInfo()) } ?: runtime.objectParameterizedType()
                    val name = "\$whenValue${destructuringTemporaries++}"
                    val temporary = runtime.newLocalVariable(name, type, runtime.newEmptyExpression())
                    childLocals[name] = temporary
                    block.addStatement(indexed(runtime.newLocalVariableCreation(temporary), "$childIndex.0"))
                    block.addStatement(convertTry(s, method, childLocals, "$childIndex.1", assignTo = temporary)
                        .withSource(source(s, "$childIndex.1")))
                    block.addStatement(indexed(runtime.newYieldBuilder().setExpression(runtime.newVariableExpressionBuilder()
                        .setVariable(temporary).setSource(runtime.noSource()).build())
                        .setSource(runtime.noSource()).build(), "$childIndex.2"))
                }
                else -> {
                    val (hoisted, tailIndex) = hoistBefore(s, method, childLocals, childIndex)
                    hoisted.forEach { block.addStatement(it) }
                    block.addStatement(indexed(runtime.newYieldBuilder().setExpression(convertExpression(s, method, childLocals))
                        .setSource(runtime.noSource()).build(), tailIndex))
                    hoistedReads.clear()
                }
            }
        }
        return block.build()
    }

    /** A `when` in the tail of a block used as a value, with a value of its own (not Unit, not Nothing). */
    private fun KaSession.isValueWhen(s: KtExpression): Boolean {
        val type = (s as? KtWhenExpression)?.expressionType ?: return false
        return !type.isUnitType && !type.isNothingType
    }

    /** A block whose tail expression becomes [tail] (a return, a yield); any other tail statement is kept. */
    private fun KaSession.convertTailBlock(body: KtExpression?, method: MethodInfo,
                                           locals: Map<String, Variable>, blockIndex: String,
                                           returning: Boolean = false,
                                           tail: (Expression) -> Statement): Block {
        val childLocals = locals.toMutableMap()
        val statements = when (body) {
            null -> emptyList()
            is KtBlockExpression -> body.statements
            else -> listOf(body)
        }
        val block = runtime.newBlockBuilder()
        if (blockIndex.isNotEmpty()) block.setSource(runtime.noSource().withIndex(blockIndex))
        statements.forEachIndexed { j, s ->
            val childIndex = if (blockIndex.isEmpty()) pad(j, statements.size) else "$blockIndex.${pad(j, statements.size)}"
            val lowered = if (j == statements.lastIndex) null else loweredStatements(s, method, childLocals, childIndex)
            if (lowered != null) return@forEachIndexed lowered.forEach { block.addStatement(it) }
            if (j != statements.lastIndex) {
                return@forEachIndexed convertHoisting(s, method, childLocals, childIndex)
                    .forEach { block.addStatement(it) }
            }
            // `return try { when (i) { 0 -> throw …; else -> "ok" } } catch …`: a `when` tail is the VALUE, a switch
            // expression; its statement form kept `"ok"` as an expression statement and the value was lost
            if (isValueWhen(s)) {
                block.addStatement(indexed(tail(convertExpression(s, method, childLocals)), childIndex))
                return@forEachIndexed
            }
            // `return if (c) { a ?: throw E() } else …`: the returned tail's guard, then its return, as
            // addAssigningTail does for an assigned one
            if (returning && isControlFlowElvis(s)) {
                controlFlowElvisLowering(s, method, childLocals, childIndex, returnValue = true)
                    ?.let { lowered -> return@forEachIndexed lowered.forEach { block.addStatement(it) } }
            }
            val (hoisted, tailIndex) = hoistBefore(s, method, childLocals, childIndex)
            hoisted.forEach { block.addStatement(it) }
            val stmt = convertStatement(s, method, childLocals, tailIndex)
            hoistedReads.clear()
            // the tail takes the index of the statement it replaces: the analyzer requires one on every statement
            block.addStatement(if (stmt is ExpressionAsStatement) indexed(tail(stmt.expression()), tailIndex) else stmt)
        }
        return block.build()
    }

    /**
     * As [convertReturningBlock], but the block's value goes to [target] instead of out of the method:
     * `{ …; e }` becomes `{ …; target = e }`. This is what lets a `try` or a multi-statement `if` be used as
     * a VALUE — the CST has neither as an expression, so the declaration is split from the assignment and
     * each branch assigns. [prologue] builds statements that open the block, in its scope, as for [convertBlock].
     */
    private fun KaSession.convertAssigningBlock(target: Variable, body: KtExpression?, method: MethodInfo,
                                                locals: Map<String, Variable>, blockIndex: String,
                                                prologue: (MutableMap<String, Variable>) -> List<Statement> = { listOf() }): Block {
        val childLocals = locals.toMutableMap()
        val opening = prologue(childLocals)
        val statements = when (body) {
            null -> emptyList()
            is KtBlockExpression -> body.statements
            else -> listOf(body)
        }
        val block = runtime.newBlockBuilder()
        if (blockIndex.isNotEmpty()) block.setSource(runtime.noSource().withIndex(blockIndex))
        val total = opening.size + statements.size
        fun childIndexOf(k: Int) = if (blockIndex.isEmpty()) pad(k, total) else "$blockIndex.${pad(k, total)}"
        opening.forEachIndexed { k, st -> block.addStatement(indexed(st, childIndexOf(k))) }
        statements.forEachIndexed { j, s ->
            val childIndex = childIndexOf(opening.size + j)
            val lowered = if (j == statements.lastIndex) null else loweredStatements(s, method, childLocals, childIndex)
            if (lowered != null) return@forEachIndexed lowered.forEach { block.addStatement(it) }
            if (j != statements.lastIndex) {
                return@forEachIndexed convertHoisting(s, method, childLocals, childIndex)
                    .forEach { block.addStatement(it) }
            }
            addAssigningTail(block, target, s, method, childLocals, childIndex)
        }
        if (statements.isEmpty()) unitValue()?.let { block.addStatement(indexed(assignment(target, it), childIndexOf(total))) }
        return block.build()
    }

    private fun assignment(target: Variable, value: Variable): Statement = runtime.newExpressionAsStatement(
        runtime.newAssignment(variableExpression(target) as VariableExpression, variableExpression(value)))

    /** The TAIL [s] of a block whose value goes to [target], as [convertAssigningBlock] converts it. */
    private fun KaSession.addAssigningTail(block: Block.Builder, target: Variable, s: KtExpression, method: MethodInfo,
                                           childLocals: MutableMap<String, Variable>, childIndex: String) {
        // `val u = if (c) { x = 1 } else { … }`: the statement, then the Unit value
        if (isStatementWithUnitValue(s)) unitValue()?.let { unit ->
            (loweredStatements(s, method, childLocals, "$childIndex.0") ?: convertHoisting(s, method, childLocals, "$childIndex.0"))
                .forEach { block.addStatement(it) }
            block.addStatement(indexed(assignment(target, unit), "$childIndex.1"))
            return
        }
        // `else inner ?: return false` in a value `if`: the guard, then the assignment
        if (isControlFlowElvis(s)) controlFlowElvisLowering(s, method, childLocals, childIndex, assignTo = target)
            ?.let { lowered -> return lowered.forEach { block.addStatement(it) } }
        // `if (c) { try { … } catch … { … } } else …`: each arm of the try assigns
        if (s is KtTryExpression) {
            block.addStatement(convertTry(s, method, childLocals, childIndex, assignTo = target).withSource(source(s, childIndex)))
            return
        }
        // `val v = try { when (…) { … } } catch …`: the `when` is the value, as in convertTailBlock
        if (isValueWhen(s)) {
            block.addStatement(indexed(runtime.newExpressionAsStatement(runtime.newAssignment(
                runtime.newVariableExpressionBuilder().setVariable(target).setSource(runtime.noSource()).build(),
                convertExpression(s, method, childLocals))), childIndex))
            return
        }
        // `else if (c) t else s ?: return 0`: the nested `if` is a value too, assigned in each of ITS branches
        if (s is KtIfExpression && s.needsStatementForm()) {
            block.addStatement(convertValueIf(s, method, childLocals, childIndex, returning = false, assignTo = target))
            return
        }
        val (hoisted, tailIndex) = hoistBefore(s, method, childLocals, childIndex)
        hoisted.forEach { block.addStatement(it) }
        val stmt = convertStatement(s, method, childLocals, tailIndex)
        hoistedReads.clear()
        block.addStatement(if (stmt is ExpressionAsStatement)
            indexed(runtime.newExpressionAsStatement(
                runtime.newAssignment(runtime.newVariableExpressionBuilder().setVariable(target)
                    .setSource(runtime.noSource()).build(), stmt.expression())), tailIndex)
        else stmt)
    }

    /**
     * `when (subject) { v -> …; a, b -> …; else -> … }` -> [SwitchStatementNewStyle]. Each arm becomes a
     * [SwitchEntry] (its `when`-condition expressions are the case labels; `else` is a single
     * `EmptyExpression`), the body a block. A subject-less `when { … }` uses a `true` placeholder selector
     * (per the CST-for-Kotlin assessment). `is`/`in` conditions are skipped for now.
     */
    private fun KaSession.convertWhen(statement: KtWhenExpression, method: MethodInfo,
                                      locals: Map<String, Variable>, index: String): Statement {
        val (selector, entryLocals) = whenSubject(statement, method, locals)
        return runtime.newSwitchStatementNewStyleBuilder()
            .setSelector(selector)
            .addSwitchEntries(whenEntries(statement, method, selector, entryLocals, index))
            .setSource(runtime.noSource()).build()
    }

    /**
     * The `when` selector expression and the locals visible to the arms. For `when (val v = e)` the subject
     * VARIABLE `v` binds a local whose value is the selector, so the arms can reference `v`; the selector is
     * that same local (single evaluation). Otherwise the selector is the plain subject (or `true` if absent).
     */
    private fun KaSession.whenSubject(statement: KtWhenExpression, method: MethodInfo,
                                      locals: Map<String, Variable>): Pair<Expression, Map<String, Variable>> {
        statement.subjectVariable?.let { subjectVar ->
            val name = subjectVar.name ?: "\$subject"
            val type = (subjectVar.symbol as? KaVariableSymbol)?.let { mapType(it.returnType, method.typeInfo()) }
                ?: runtime.objectParameterizedType()
            val init = subjectVar.initializer?.let { convertExpression(it, method, locals) }
                ?: placeholder("k2-absent-when-subject", subjectVar)
            val local = hiding(runtime.newLocalVariable(name, type, init), subjectVar, locals)
            localDeclared(subjectVar, local)
            return variableExpression(local) to (locals + (name to local))
        }
        val selector = statement.subjectExpression?.let { convertExpression(it, method, locals) } ?: runtime.newBoolean(true)
        return selector to locals
    }

    /**
     * Build the switch entries for a `when`. Following the modern-Java pattern-switch model: a `is T` arm
     * is a **type pattern** carried on [SwitchEntry.patternVariable] (a [RecordPattern]), *not* a condition
     * expression — so it is compatible with how the analyzer reads pattern switches. Value arms (`v ->`)
     * are case-label conditions; `in range` is a `contains` call condition (`!in` negated).
     */
    private fun KaSession.whenEntries(statement: KtWhenExpression, method: MethodInfo,
                                      subject: Expression, locals: Map<String, Variable>, prefix: String,
                                      asValue: Boolean = false): List<SwitchEntry> {
        return statement.entries.mapIndexed { k, entry ->
            val blockIndex = if (prefix.isEmpty()) "$k" else "$prefix.$k"
            val builder = runtime.newSwitchEntryBuilder()
                .setWhenExpression(runtime.newEmptyExpression()) // no Kotlin guard
                .setStatement(if (asValue) convertYieldingArm(entry.expression, method, locals, blockIndex)
                              else convertBlock(entry.expression, method, locals, blockIndex))
                .setSource(runtime.noSource())
            if (entry.isElse) {
                builder.addConditions(listOf(runtime.newEmptyExpression())) // default
            } else {
                val conditions = mutableListOf<Expression>()
                // ⛔ ONE entry has ONE pattern variable. `is String, is Int ->` set it twice and kept the last, so a
                // String fell to `else` (#57). A type pattern only for an arm whose sole condition is `is T`; with
                // several, each `is T` is the condition `subject instanceof T`, as Java has no multi-type pattern
                val soleIs = entry.conditions.singleOrNull() as? KtWhenConditionIsPattern
                entry.conditions.forEach { condition ->
                    when (condition) {
                        is KtWhenConditionWithExpression ->
                            condition.expression?.let { conditions.add(convertExpression(it, method, locals)) }
                        is KtWhenConditionIsPattern -> when { // `is T` -> a type pattern; `!is T` -> a negated InstanceOf
                            condition.isNegated -> conditions.add(negatedIsCondition(condition, method, subject))
                            condition === soleIs -> typePattern(condition, method)?.let { builder.setPatternVariable(it) }
                                ?: conditions.add(placeholder("k2-when-is-unresolved", condition))
                            else -> conditions.add(isCondition(condition, method, subject))
                        }
                        // an arm whose range has no `contains` was dropped with no trace: now a named placeholder
                        is KtWhenConditionInRange -> conditions.add(condition.rangeExpression
                            ?.let { convertExpression(it, method, locals) }
                            ?.let { range -> containsCall(range, subject)?.let { maybeNegate(it, condition.isNegated) } }
                            ?: placeholder("k2-when-in-unresolved", condition))
                    }
                }
                builder.addConditions(conditions)
            }
            builder.build()
        }
    }

    /**
     * A `!is T` arm as `!(subject instanceof T)` — the same node [convertIsExpression] builds for the
     * expression form of `x !is T`, which this arm is the switch-entry spelling of.
     *
     * <h2>⛔ It used to be DROPPED, and silently</h2>
     * A negated `is` is not representable as a type pattern, so the arm was left with no pattern AND no
     * condition — a switch entry indistinguishable from one whose condition is trivially true. Unlike a
     * `k2-…` placeholder this left no trace at all: not in the tree, not in the placeholder census, not in
     * a range a consumer could re-read. The subject is already converted for the `in range` arms beside it,
     * so the node costs nothing extra.
     *
     * ⚠ Falls back to a MARKED placeholder when the type does not map, rather than to silence again.
     */
    private fun KaSession.negatedIsCondition(condition: KtWhenConditionIsPattern, method: MethodInfo,
                                             subject: Expression): Expression {
        val testType = testTypeOf(condition, method) ?: return placeholder("k2-when-is-unresolved", condition)
        val instanceOf = runtime.newInstanceOfBuilder().setExpression(subject).setTestType(testType)
            .setSource(runtime.noSource()).build()
        return runtime.newUnaryOperator(listOf(), runtime.noSource(), runtime.logicalNotOperatorBool(),
            instanceOf, runtime.precedenceUnary())
    }

    /** The qualifier of a static member access on [type]: a multifile part's public facade (#67 item 4). */
    private fun staticQualifier(type: TypeInfo): TypeExpression =
        runtime.newTypeExpression(typeMapper.staticQualifier(type).asParameterizedType(), runtime.diamondNo())

    /**
     * A read of a smart-cast value, cast to the type Kotlin reads it as (#67). After `o is StringBuilder` the
     * variable is still declared `Any`; kotlinc checkcasts at the read, and a Java pattern variable has the tested
     * type. Without the cast `return o` has no modification component to link (an Object has no `§m`), `o > 10` on
     * a smart-cast Int found no numeric operator (a placeholder), and `len(o)` passed an Object for a String.
     * Only a stable smart cast to a class type the value does not already have: a nullability-only one
     * (`String?` to `String`) keeps its type, and an intersection (`Config & Validatable`) is resolved per member
     * at the call instead. A primitive target is boxed, as the `is` pattern is: the value is a reference.
     */
    private fun KaSession.smartCastRead(expression: KtNameReferenceExpression, value: Expression,
                                        method: MethodInfo): Expression {
        val info = expression.smartCastInfo?.takeIf { it.isStable } ?: return value
        val smart = info.smartCastType as? KaClassType ?: return value
        val mapped = mapType(smart, method.typeInfo())
        val target = if (mapped.isPrimitiveExcludingVoid) mapped.ensureBoxed(runtime) else mapped
        val targetType = target.typeInfo() ?: return value
        val current = value.parameterizedType()
        if (current.arrays() != target.arrays() || current.typeInfo() == targetType
            || current.isPrimitiveExcludingVoid && current.ensureBoxed(runtime).typeInfo() == targetType) return value
        return runtime.newCast(value, target)
    }

    /**
     * The type an `is T` arm tests, BOXED: Kotlin's `is Int` maps to the primitive `int`, and `o instanceof int` or
     * `case int it` on an Object subject is no Java at all -- kotlinc tests `instanceof Integer`.
     */
    private fun KaSession.testTypeOf(condition: KtWhenConditionIsPattern, method: MethodInfo): ParameterizedType? =
        condition.typeReference?.type?.let { mapType(it, method.typeInfo()) }
            ?.let { if (it.isPrimitiveExcludingVoid) it.ensureBoxed(runtime) else it }

    /** A positive `is T` among several conditions of one arm: `subject instanceof T` (#57). */
    private fun KaSession.isCondition(condition: KtWhenConditionIsPattern, method: MethodInfo, subject: Expression): Expression {
        val testType = testTypeOf(condition, method) ?: return placeholder("k2-when-is-unresolved", condition)
        return runtime.newInstanceOfBuilder().setExpression(subject).setTestType(testType)
            .setSource(runtime.noSource()).build()
    }

    /** A Kotlin `is T` arm as a type-pattern [RecordPattern] (Kotlin smartcasts the subject, so the bound
     * variable is synthetic). */
    private fun KaSession.typePattern(condition: KtWhenConditionIsPattern, method: MethodInfo): RecordPattern? {
        val type = testTypeOf(condition, method) ?: return null
        return runtime.newRecordPatternBuilder()
            .setLocalVariable(runtime.newLocalVariable("it", type))
            .setSource(runtime.noSource()).build()
    }

    private fun maybeNegate(expression: Expression, negated: Boolean): Expression =
        if (!negated) expression
        else runtime.newUnaryOperator(listOf(), runtime.noSource(), runtime.logicalNotOperatorBool(),
            expression, runtime.precedenceUnary())

    /**
     * `x in range` -> `range.contains(x)`, when the range type has (or inherits) a unary `contains`; on a `Map`, Kotlin's
     * `in` is `containsKey` (Exposed's `in likePatternSpecialChars`, maddi#220).
     */
    private fun containsCall(range: Expression, subject: Expression?): Expression? {
        val containsOn = range.parameterizedType().typeInfo() ?: return null
        val argument = listOf(subject ?: runtime.newEmptyExpression())
        val contains = members(containsOn).methods().firstOrNull { it.name() == "contains" && it.parameters().size == 1 }
            ?: resolveCallee(containsOn, "contains", argument)?.takeIf { !it.isStatic }
            ?: resolveCallee(containsOn, "containsKey", argument)?.takeIf { !it.isStatic }
            ?: return null
        return runtime.newMethodCallBuilder()
            .setObject(range).setObjectIsImplicit(false).setMethodInfo(contains)
            .setParameterExpressions(listOf(subject ?: runtime.newEmptyExpression()))
            .setConcreteReturnType(runtime.booleanParameterizedType())
            .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
    }

    /**
     * The setter call that [getterCall] -- the read of a property without a backing field -- becomes when it is
     * assigned to: the same receiver, the sibling `setX` of its `getX` (of its `isX`, for a property named `isX`), and
     * the assigned [value] as the argument. Null when there is no such setter, which leaves the caller its placeholder.
     */
    private fun setterCall(getterCall: MethodCall, value: Expression): MethodCall? {
        val getter = getterCall.methodInfo()
        val setterName = when {
            getter.name().startsWith("get") -> "set" + getter.name().substring(3)
            getter.name().startsWith("is") -> "set" + getter.name().substring(2)
            else -> return null
        }
        // Kotlin's synthetic property pairs the getter with the setter taking the getter's type; jetty overloads
        // `setKeyStorePath(String)` with `setKeyStorePath(Path)`, so the arity alone does not pick one
        val candidates = getter.typeInfo().methods().filter {
            it.name() == setterName && it.parameters().size == getter.parameters().size + 1
        }
        val setter = candidates.singleOrNull()
            ?: candidates.singleOrNull { it.parameters().last().parameterizedType() == getter.returnType() }
            ?: return null
        return runtime.newMethodCallBuilder()
            .setObject(getterCall.`object`()).setObjectIsImplicit(getterCall.objectIsImplicit())
            .setMethodInfo(setter)
            .setParameterExpressions(getterCall.parameterExpressions() + value)
            .setConcreteReturnType(runtime.voidParameterizedType()).setTypeArguments(listOf())
            .setSource(runtime.noSource()).build()
    }

    /**
     * `x.p = v` / `p = v` on a property whose setter is WRITTEN (`set(v) { … }`): the call of that setter on the
     * field reference's scope, as kotlinc compiles it. Null for a default setter (a field write means the same), for
     * `field` inside the accessor (a backing-field symbol, not the property), and where no setter method is found.
     */
    @OptIn(KaExperimentalApi::class)
    private fun KaSession.writtenSetterCall(left: KtExpression, converted: Expression?, value: Expression): MethodCall? {
        val reference = (left as? KtQualifiedExpression)?.selectorExpression as? KtNameReferenceExpression
            ?: left as? KtNameReferenceExpression ?: return null
        val property = reference.mainReference.resolveToSymbol() as? KaPropertySymbol ?: return null
        if ((property.psi as? KtProperty)?.setter?.hasBody() != true) return null
        val fr = (converted as? VariableExpression)?.variable() as? io.codelaser.maddi.cst.api.variable.FieldReference
            ?: return null
        val setterName = property.javaSetterName?.asString()
            ?: ("set" + property.name.asString().replaceFirstChar { it.uppercaseChar() })
        val setter = members(fr.fieldInfo().owner()).methods()
            .singleOrNull { it.name() == setterName && !it.isStatic && it.parameters().size == 1 } ?: return null
        return runtime.newMethodCallBuilder()
            .setObject(fr.scope()).setObjectIsImplicit(left is KtNameReferenceExpression)
            .setMethodInfo(setter).setParameterExpressions(listOf(value))
            .setConcreteReturnType(runtime.voidParameterizedType()).setTypeArguments(listOf())
            .setSource(runtime.noSource()).build()
    }

    /**
     * `p = v` for a `var` K2 resolves, when the read did not convert to a field or a getter: the call of its JVM setter,
     * found on the declaring type. Exposed's `hasNext = result.next()` in a `StatementIterator` subclass, where the read
     * bound to the same-named METHOD `hasNext()`, and `count = true` in `Query`, which declares `fun count()` (maddi#220).
     * The receiver is the read's, or the implicit `this` of an unqualified name.
     */
    @OptIn(KaExperimentalApi::class) // javaSetterName
    private fun KaSession.propertySetterCall(left: KtExpression, converted: Expression?, value: Expression,
                                             method: MethodInfo): MethodCall? {
        val reference = (left as? KtQualifiedExpression)?.selectorExpression as? KtNameReferenceExpression
            ?: left as? KtNameReferenceExpression ?: return null
        val property = reference.mainReference.resolveToSymbol() as? KaPropertySymbol ?: return null
        if (property.isVal || property.setter == null) return null
        val ownerId = property.callableId?.classId ?: return null
        val owner = (infoByFqn.getType(ownerId.asFqNameString(), sourceSet)
            ?: (findClass(ownerId) as? KaNamedClassSymbol)?.let { classTypeInfo(it) })?.let { members(it) } ?: return null
        val setterName = property.javaSetterName?.asString()
            ?: ("set" + property.name.asString().replaceFirstChar { it.uppercaseChar() })
        val setter = resolveCallee(owner, setterName, listOf(value))?.takeUnless { it.isStatic } ?: return null
        // the implicit `this` only when the property is this class's own or inherited: inside a lambda with a receiver
        // (`filter { isFailOnNoMatchingTests = false }`) the unqualified name is the LAMBDA receiver's
        val receiver = (converted as? MethodCall)?.`object`()
            ?: if (left is KtNameReferenceExpression && (method.typeInfo() == owner || method.typeInfo().isDescendantOf(owner)))
                self(method) else return null
        return runtime.newMethodCallBuilder()
            .setObject(receiver).setObjectIsImplicit(left is KtNameReferenceExpression)
            .setMethodInfo(setter).setParameterExpressions(listOf(value))
            .setConcreteReturnType(runtime.voidParameterizedType()).setTypeArguments(listOf())
            .setSource(runtime.noSource()).build()
    }

    /** `x.p` on a property whose getter is WRITTEN: the call of that getter, as kotlinc compiles it (#82). */
    @OptIn(KaExperimentalApi::class)
    private fun KaSession.writtenGetterCall(selector: KtNameReferenceExpression, receiver: Expression,
                                            receiverType: TypeInfo?, name: String): Expression? {
        val property = selector.mainReference.resolveToSymbol() as? KaPropertySymbol ?: return null
        if ((property.psi as? KtProperty)?.getter?.hasBody() != true) return null
        return receiverType?.let { resolveAccessor(it, name) }?.let { accessorCall(receiver, it) }
    }

    /**
     * `this.size -= n` where `size` has a WRITTEN getter: the qualified read is a call of it (#82), and a compound
     * assignment to a call has no target, a `k2-assign-target` placeholder (coil's `LruCache.trimToSize`). The target
     * is the property's backing field on the same receiver, as for the unqualified `size -= n`, which converts to a
     * compound assignment to the field.
     */
    private fun compoundTargetBehindAWrittenGetter(statement: KtBinaryExpression, left: KtExpression?,
                                                   leftExpression: Expression?): VariableExpression? {
        if (statement.operationToken == KtTokens.EQ) return null
        val call = leftExpression as? MethodCall ?: return null
        val scope = call.`object`()?.takeIf { call.parameterExpressions().isEmpty() } ?: return null
        val name = ((left as? KtDotQualifiedExpression)?.selectorExpression as? KtNameReferenceExpression)
            ?.getReferencedName() ?: return null
        val field = members(call.methodInfo().typeInfo()).fields().firstOrNull { it.name() == name && !it.isStatic }
            ?: return null
        return variableExpression(runtime.newFieldReference(field, scope, field.type())) as? VariableExpression
    }

    private fun isAssignment(token: com.intellij.psi.tree.IElementType): Boolean =
        token == KtTokens.EQ || augmentedOperator(token) != null

    /** The compound-assignment operator method for `+=`/`-=`/etc., or null for plain `=` (or a non-assignment). */
    private fun augmentedOperator(token: com.intellij.psi.tree.IElementType): MethodInfo? = when (token) {
        KtTokens.PLUSEQ -> runtime.assignPlusOperatorInt()
        KtTokens.MINUSEQ -> runtime.assignMinusOperatorInt()
        KtTokens.MULTEQ -> runtime.assignMultiplyOperatorInt()
        KtTokens.DIVEQ -> runtime.assignDivideOperatorInt()
        KtTokens.PERCEQ -> runtime.assignRemainderOperatorInt()
        else -> null
    }

    /** The combined value for an augmented indexed assignment `a[i] op= v` -> `a.get(i) op v` (numeric/String), else null. */
    private fun augmentedCombine(left: Expression, right: Expression, token: com.intellij.psi.tree.IElementType): Expression? {
        val numeric = left.isNumeric && right.isNumeric
        val stringPlus = left.parameterizedType().isJavaLangString || right.parameterizedType().isJavaLangString
        val opAndPrecedence = when (token) {
            KtTokens.PLUSEQ -> when {
                stringPlus -> runtime.plusOperatorString() to runtime.precedenceAdditive()
                numeric -> runtime.plusOperatorInt() to runtime.precedenceAdditive()
                else -> null
            }
            KtTokens.MINUSEQ -> if (numeric) runtime.minusOperatorInt() to runtime.precedenceAdditive() else null
            KtTokens.MULTEQ -> if (numeric) runtime.multiplyOperatorInt() to runtime.precedenceMultiplicative() else null
            KtTokens.DIVEQ -> if (numeric) runtime.divideOperatorInt() to runtime.precedenceMultiplicative() else null
            KtTokens.PERCEQ -> if (numeric) runtime.remainderOperatorInt() to runtime.precedenceMultiplicative() else null
            else -> null
        } ?: return null
        return runtime.newBinaryOperatorBuilder().setLhs(left).setRhs(right)
            .setOperator(opAndPrecedence.first).setPrecedence(opAndPrecedence.second)
            .setParameterizedType(left.parameterizedType()).setSource(runtime.noSource()).build()
    }

    /**
     * A property initializer only a statement can hold (`val m = if (c) { val r = …; fun f() = …; ::f } else { … }`,
     * detekt AbsentOrWrongFileLicense): the field is assigned in each branch, as Java writes it in an initializer
     * block. Null when the initializer is an expression the field can keep.
     */
    /**
     * Whether a property's initializer only statements can hold: a `try`, a statement-form `if`, or anything with a
     * construct the linearization lowers (`val b = StringBuilder().apply { … }`, `val n = a?.let { … } ?: 0`, #98).
     * [method] is the code it becomes part of: the constructor, or the static initializer.
     */
    internal fun KaSession.needsStatementInitializer(initializer: KtExpression, method: MethodInfo): Boolean {
        val value = unannotated(initializer)
        if (value is KtTryExpression || (value is KtIfExpression && value.needsStatementForm())) return true
        // `val a = Array(n) { c }` has an expression form here, `Collections.nCopies` (sameElementArray)
        if (value is KtCallExpression && isArrayInit(value)) return false
        return needsStatements(value, Linearization(method, mutableMapOf(), "0", ArrayList(), value,
            rootDiscarded = false, anyRootElvis = true))
    }

    internal fun KaSession.statementInitializer(initializer: KtExpression, field: FieldInfo, method: MethodInfo,
                                                index: String, outerLocals: Map<String, Variable> = emptyMap()): Statement? {
        val value = unannotated(initializer)
        val target = runtime.newFieldReference(field)
        return when {
            value is KtIfExpression && value.needsStatementForm() ->
                convertValueIf(value, method, outerLocals.toMutableMap(), index, returning = false, assignTo = target)
            value is KtTryExpression ->
                convertTry(value, method, outerLocals.toMutableMap(), index, assignTo = target).withSource(source(value, index))
            // any other initializer moved into the constructor (one reading a constructor parameter, #85): the
            // assignment `this.field = value`, converted in the constructor's scope, where the parameter resolves;
            // after the statements its value needs, if any (#98), all in one block
            else -> {
                val locals = outerLocals.toMutableMap()
                // `Array(n) { c }` itself keeps its expression form, `Collections.nCopies` (sameElementArray)
                val (hoisted, tailIndex) = if (value is KtCallExpression && isArrayInit(value)) listOf<Statement>() to index
                    else hoistBefore(value, method, locals, index, anyRootElvis = true)
                val assignment = runtime.newAssignmentBuilder()
                    .setTarget(runtime.newVariableExpressionBuilder().setVariable(target).setSource(runtime.noSource()).build())
                    .setValue(convertExpression(value, method, locals))
                    .setSource(runtime.noSource()).build()
                hoistedReads.clear()
                if (hoisted.isEmpty()) indexed(runtime.newExpressionAsStatement(assignment), index).withSource(source(initializer, index))
                else runtime.newBlockBuilder().apply {
                    hoisted.forEach { addStatement(it) }
                    addStatement(indexed(runtime.newExpressionAsStatement(assignment), tailIndex))
                }.setSource(source(initializer, index)).build()
            }
        }
    }

    /** An `init { … }` block, as a nested [Block] at [index] in [method]'s body, with a scope of its own. */
    internal fun KaSession.convertInitBlock(init: KtAnonymousInitializer, method: MethodInfo, index: String,
                                            outerLocals: Map<String, Variable> = emptyMap()): Block =
        convertBlock(init.body, method, outerLocals, index)

    /** A secondary constructor's own `{ … }` body, as a nested [Block] at [index] in [method]'s body. */
    internal fun KaSession.convertConstructorBody(body: KtBlockExpression, method: MethodInfo, index: String): Block =
        convertBlock(body, method, emptyMap(), index)

    /** Convert a control-flow branch/body (a `{ … }` block or a single statement) into a CST [Block]. */
    /** [prologue] builds statements that open the block (a destructured loop variable's entries), in its scope. */
    private fun KaSession.convertBlock(body: KtExpression?, method: MethodInfo,
                                       locals: Map<String, Variable>, blockIndex: String,
                                       prologue: (MutableMap<String, Variable>) -> List<Statement> = { listOf() }): Block {
        val childLocals = locals.toMutableMap() // a nested block has its own scope
        val opening = prologue(childLocals)
        return when (body) {
            null -> if (opening.isEmpty()) runtime.newBlockBuilder().setSource(runtime.noSource().withIndex(blockIndex)).build()
                    else statementsToBlock(listOf(), method, childLocals, blockIndex, opening)
            is KtBlockExpression -> statementsToBlock(body.statements, method, childLocals, blockIndex, opening)
            else -> statementsToBlock(listOf(body), method, childLocals, blockIndex, opening)
        }
    }

    /**
     * Convert one expression in the context of the enclosing [method]. Handles compile-time constants,
     * `this`, and bare references (to a parameter or a field/property of the enclosing type). Calls,
     * operators, qualified access and the rest become a labelled placeholder, filled in incrementally.
     */
    internal fun KaSession.convertExpression(expression: KtExpression, method: MethodInfo,
                                             locals: Map<String, Variable>): Expression {
        // ⭐ already bound to a temporary by [hoistNullSafeSpine]: hand back a READ of it. A fresh
        // VariableExpression every time, never a shared instance -- sharing a node is what #32 forbids, and a
        // read of a local is a leaf, so there is nothing to walk twice.
        hoistedReads[expression]?.let { return runtime.newVariableExpressionBuilder().setVariable(it)
            .setSource(source(expression, "-")).build() }
        val raw = convertExpressionRaw(expression, method, locals)
        // a placeholder for code not converted keeps that code's range: what the CST does not represent
        if (raw is EmptyExpression) return if (isPlaceholder(raw)) raw.withSource(source(expression, "-")) else raw
        // apply the element's full range, but keep any DetailedSources a converter (e.g. convertCall) attached
        val rangeSource = source(expression, "-")
        val detailed = raw.source()?.detailedSources()
        return raw.withSource(if (detailed == null) rangeSource else rangeSource.withDetailedSources(detailed))
    }

    /** Whether [expression] reads a `const val` declared in this project's sources, see [convertExpressionRaw]. */
    private fun KaSession.namesASourceConst(expression: KtExpression): Boolean =
        PsiTreeUtil.collectElementsOfType(expression, KtNameReferenceExpression::class.java).any { reference ->
            val property = reference.mainReference.resolveToSymbol() as? KaKotlinPropertySymbol
            property != null && property.isConst && property.origin == KaSymbolOrigin.SOURCE
        }

    private fun KaSession.convertExpressionRaw(expression: KtExpression, method: MethodInfo,
                                               locals: Map<String, Variable>): Expression {
        val constant = expression.evaluate() ?: return convertExpressionUnfolded(expression, method, locals)
        // ⛔ NOT FOLDED WHEN IT NAMES A CONST OF THE PROJECT: `s == NULL_TEXT` became `s.equals("null")`, and with the
        // field reference went every trace that NULL_TEXT is read -- a private const read in a comparison, or in a
        // "$NAME-SNAPSHOT" template, looked unused to diagnose.sarif. The Java front end keeps the field reference
        // (javac folds, the CST does not); a library constant (`Int.MAX_VALUE`) still folds, since its field may
        // not resolve here at all. ⚠ And so does a source const this converter cannot reach yet: detekt's
        // `Initializer.XmlEscapeSymbols.LEVELS_LEN - 2`, a companion const through two qualifiers, became three
        // placeholders where the folded value had been. A literal loses the reference; a placeholder loses more.
        if (namesASourceConst(expression)) {
            val unfolded = convertExpressionUnfolded(expression, method, locals)
            if (!containsPlaceholder(unfolded)) return unfolded
        }
        return unsignedConstant(constant.value, expression, method) ?: constantExpression(runtime, constant.value)
            ?: placeholder("k2-unsupported-constant:${constant.value?.let { it::class.simpleName }}", expression)
    }

    private fun containsPlaceholder(expression: Expression): Boolean {
        var found = false
        expression.visit { e ->
            // by message alone: convertExpression gives a placeholder its range, which isPlaceholder rules out
            if (e is EmptyExpression && e.msg()?.startsWith(K2_PLACEHOLDER_PREFIX) == true) found = true
            !found
        }
        return found
    }

    private fun KaSession.convertExpressionUnfolded(expression: KtExpression, method: MethodInfo,
                                                   locals: Map<String, Variable>): Expression {
        return when (expression) {
            // in an extension function body, `this` is the receiver (the synthetic first parameter)
            is KtThisExpression -> thisValue(expression, method, locals)
                ?: receiverParam(method)?.let { variableExpression(it) } ?: self(method)
            // `super.m()`: `this`, marked writeSuper -> the callee resolves on the parent class (the
            // receiverType in convertQualified comes from `super`'s expressionType = the supertype)
            is KtSuperExpression -> variableExpression(runtime.newThis(method.typeInfo().asParameterizedType(), null, true))
            is KtAnnotatedExpression -> expression.baseExpression?.let { convertExpression(it, method, locals) }
                ?: placeholder("k2-unsupported-expr:KtAnnotatedExpression", expression)
            is KtClassLiteralExpression -> kotlinClassLiteral(expression, method, locals)
                ?: placeholder("k2-unsupported-expr:KtClassLiteralExpression", expression)
            // ⛔ K2 first when it names a RECEIVER's member: the innermost implicit receiver wins in Kotlin, so
            // `languageVersionSettings` in a builder lambda is the builder's, even when the enclosing class has a
            // property of that name. The class-first lookup below bound it to `this.getLanguageVersionSettings()`,
            // silently -- a wrong read is no placeholder. receiverLambdaMember is the same rule reached from the
            // lambda side (a bare name inside a lambda with a receiver, not shadowed by a local or parameter).
            is KtNameReferenceExpression -> (delegatedLocal(expression)?.let { (delegate, type) ->
                    delegateGetValue(variableExpression(delegate), runtime.nullConstant(), type)
                        ?: runtime.newEmptyExpression("k2-delegate-read:${delegate.simpleName()}") }
                ?: (if (readsAReceiverMember(expression)) implicitMemberAccess(expression, method, locals) else null)
                ?: receiverLambdaMember(expression, method, locals)
                ?: resolveReference(expression.getReferencedName(), method, locals, fieldFirst = readAsInheritedField(expression))
                ?: implicitMemberAccess(expression, method, locals)
                ?: topLevelPropertyAccess(expression, method)
                ?: classAsValue(expression)
                ?: enumEntryValue(expression)
                ?: staticPropertyAccess(expression))?.let { smartCastRead(expression, it, method) }
                ?: objectPropertyAccess(expression)
                ?: placeholder("k2-unresolved-ref:${expression.getReferencedName()}", expression)
            // ⛔ `(a + b).f()` used to be a placeholder, swallowing everything inside the parentheses with it:
            // 349 of detekt's 6,057 and 20 of coil's 437, the second-biggest kind on either corpus, for a
            // construct that is not a language feature at all. Kotlin's parentheses carry no semantics beyond
            // grouping, which the CST already expresses by its shape, so the inner expression IS the result —
            // the same thing javac's parser does with a JCParens.
            is KtParenthesizedExpression -> expression.expression?.let { convertExpression(it, method, locals) }
                ?: placeholder("k2-absent-parenthesized", expression)
            // ⛔ A BLOCK IN EXPRESSION POSITION. `val v = if (c) { a() } else { b() }` is one expression to
            // Kotlin and two blocks to the PSI, so it produced TWO placeholders — 287 of detekt's, the
            // biggest construct kind, for branches that are a single expression each.
            // ⚠ A block of several statements is a different problem and keeps a placeholder, now named for
            // what it is: representing it needs a temporary and a statement context, which is the same
            // lowering `convertTry(returning = true)` does and is not available here.
            is KtBlockExpression -> expression.statements.singleOrNull()
                ?.let { single -> (single as? KtExpression)?.takeIf { single !is KtDeclaration } }
                ?.let { convertExpression(it, method, locals) }
                ?: placeholder("k2-block-not-a-single-expression", expression)
            is KtBinaryExpression -> convertBinary(expression, method, locals)
            is KtPostfixExpression -> convertUnary(expression, expression.baseExpression, expression.operationToken, false, method, locals)
            is KtPrefixExpression -> convertUnary(expression, expression.baseExpression, expression.operationToken, true, method, locals)
            is KtCallExpression -> convertCall(expression, null, true, method, locals) // f(...) on implicit this
            is KtQualifiedExpression -> convertQualified(expression, method, locals) // obj.f(...)/obj.x, incl. obj?.f()
            is KtBinaryExpressionWithTypeRHS -> convertCastOrSafeCast(expression, method, locals) // x as T / x as? T
            is KtIsExpression -> convertIsExpression(expression, method, locals) // x is T / x !is T
            is KtArrayAccessExpression -> convertArrayAccess(expression, method, locals) // a[i] -> a.get(i)
            is KtLambdaExpression -> convertLambda(expression, method, locals)
            // `outer@{ x -> … }`: the label is only a target for `return@outer`, which returnExitLevels reads off
            // the PSI; the value is the lambda
            is KtLabeledExpression -> expression.baseExpression?.let { convertExpression(it, method, locals) }
                ?: placeholder("k2-empty-label", expression)
            is KtObjectLiteralExpression -> convertObjectLiteral(expression, method, locals)
            is KtIfExpression -> runtime.newInlineConditionalBuilder() // if as an expression: a ? b : c
                .setCondition(expression.condition?.let { convertExpression(it, method, locals) }
                    ?: placeholder("k2-absent-condition", expression))
                .setIfTrue(expression.then?.let { convertExpression(it, method, locals) }
                    ?: placeholder("k2-absent-branch", expression))
                .setIfFalse(expression.`else`?.let { convertExpression(it, method, locals) }
                    ?: placeholder("k2-absent-branch", expression))
                .setSource(runtime.noSource()).build(runtime)
            is KtStringTemplateExpression -> { // "$x ${e} literal" -> folded StringConcat of the parts
                val parts = expression.entries.map { entry ->
                    when (entry) {
                        is KtLiteralStringTemplateEntry -> runtime.newStringConstant(entry.text)
                        is KtEscapeStringTemplateEntry -> runtime.newStringConstant(entry.unescapedValue)
                        is KtStringTemplateEntryWithExpression ->
                            entry.expression?.let { convertExpression(it, method, locals) } ?: runtime.newEmptyExpression()
                        else -> runtime.newStringConstant("")
                    }
                }
                parts.reduceOrNull { acc, part -> runtime.newStringConcat(acc, part) } ?: runtime.newStringConstant("")
            }
            is KtWhenExpression -> { // when as an expression: its arms are indexed under the statement it is in (#75)
                val (selector, entryLocals) = whenSubject(expression, method, locals)
                runtime.newSwitchExpressionBuilder()
                    .setSelector(selector)
                    .addSwitchEntries(whenEntries(expression, method, selector, entryLocals, statementIndex, asValue = true))
                    .setParameterizedType(expression.expressionType?.let { mapType(it, method.typeInfo()) }
                        ?: runtime.objectParameterizedType())
                    .setSource(runtime.noSource()).build()
            }
            is KtCallableReferenceExpression -> convertCallableReference(expression, method, locals)
            else -> placeholder("k2-unsupported-expr:${expression::class.simpleName}", expression)
        }
    }

    /** The JVM array type K2 gives [receiver] by a smart cast, when the receiver is not declared one. */
    private fun KaSession.smartCastArray(receiver: KtExpression, method: MethodInfo): ParameterizedType? =
        receiver.expressionType?.let { mapType(it, method.typeInfo()) }?.takeIf { it.arrays() > 0 }

    /** The anonymous type of [receiver] when K2 types it as an `object : …` converted here: see [objectLiteralTypes]. */
    private fun KaSession.objectLiteralType(receiver: KtExpression): TypeInfo? {
        val symbol = (receiver.expressionType as? KaClassType)?.symbol as? KaAnonymousObjectSymbol ?: return null
        return (symbol.psi as? KtObjectDeclaration)?.let { objectLiteralTypes[it] }
    }

    /** `obj.f(...)` (method call) or `obj.x` (property/field access). */
    private fun KaSession.convertQualified(expression: KtQualifiedExpression, method: MethodInfo,
                                           locals: Map<String, Variable>): Expression {
        lateinitCheck(expression, method, locals)?.let { return it }
        (expression as? KtDotQualifiedExpression)?.let { alsoAssignment(it, method, locals) }?.let { return it }
        // static / companion / nested-object member access `Type.member` (the receiver is a type, not a
        // value): `Color.RED`, `Point.ORIGIN`, `Event.Close`. Value receivers resolve to a variable symbol
        // (not a class) and fall through to the normal `obj.member` handling below.
        staticMemberAccess(expression, method)?.let { return it }
        // `X::class.java` is the Java class literal `X.class` (kotlinc: an `LDC`), not a KClass then unwrapped
        if (expression.receiverExpression is KtClassLiteralExpression &&
            (expression.selectorExpression as? KtNameReferenceExpression)?.getReferencedName() == "java") {
            (expression.receiverExpression as KtClassLiteralExpression).let { literal ->
                boundClass(literal, method, locals) ?: javaClassLiteral(literal, method) }?.let { return it }
        }
        // `Type.method(args)` where the receiver is a TYPE: a Java static (javalin's `TestUtil.test(app) { … }`).
        // The receiver is no value, so it converted to a placeholder and the call to another, which swallowed the
        // arguments -- including a lambda declaring an `object :` the rename censuses then never saw.
        (expression.selectorExpression as? KtCallExpression)
            ?.let { staticCall(expression.receiverExpression, it, method, locals) ?: stringFormat(it, method, locals) }
            ?.let { return it }
        // `E.entries`: a STATIC property, whose receiver is a type, not a value
        (expression.selectorExpression as? KtNameReferenceExpression)?.let { staticPropertyAccess(it) }?.let { return it }
        val receiver = convertExpression(expression.receiverExpression, method, locals)
        val receiverType = superDispatchType(expression, method)
            ?: narrowedReceiverType(expression.receiverExpression, expression.selectorExpression, method)
            ?: objectLiteralType(expression.receiverExpression)
            ?: expression.receiverExpression.expressionType?.let { mapType(it, method.typeInfo()).typeInfo() }
        val selectorResult = when (val selector = expression.selectorExpression) {
            is KtCallExpression -> convertCall(selector, receiver to receiverType, false, method, locals)
            // `a.size` on a JVM array is Java's `a.length`
            is KtNameReferenceExpression if selector.getReferencedName() == "size" && receiver.parameterizedType().arrays() > 0 ->
                runtime.newArrayLengthBuilder().setExpression(receiver).setSource(runtime.noSource()).build()
            // ...also on a value SMART-CAST to an array (`is FloatArray -> v.size`, Exposed's vector binders): the
            // receiver converts to its declared type, so it is cast to the array type K2 knows here (maddi#220)
            is KtNameReferenceExpression if selector.getReferencedName() == "size" && smartCastArray(expression.receiverExpression, method) != null ->
                runtime.newArrayLengthBuilder()
                    .setExpression(runtime.newCast(receiver, smartCastArray(expression.receiverExpression, method)!!))
                    .setSource(runtime.noSource()).build()
            is KtNameReferenceExpression -> {
                val name = selector.getReferencedName()
                // a Java getter/setter pair Kotlin reads as a property is never the same-named (private) field
                val field = receiverType?.takeUnless { syntheticJavaProperty(selector) != null }
                    ?.let { members(it) }?.fields()?.firstOrNull { it.name() == name }
                    // ...and an inherited @JvmField is read before a method of the getter's name, as for a bare name
                    ?: receiverType?.takeIf { readAsInheritedField(selector) }?.let { inheritedField(it, name) }
                when {
                    // a WRITTEN getter runs on every read, so the field is not what `obj.x` reads (#82)
                    field != null && writtenGetterCall(selector, receiver, receiverType, name) != null ->
                        writtenGetterCall(selector, receiver, receiverType, name)!!
                    // obj.x, typed at the use site when the field's type is a type parameter (as for a getter, below)
                    field != null -> variableExpression(runtime.newFieldReference(field, receiver,
                        selector.expressionType?.takeIf { field.type().typeParameter() != null }
                            ?.let { mapType(it, method.typeInfo()) } ?: field.type()))
                    // property idiom backed by an accessor method: `list.size`->size(), `obj.name`->getName()
                    // the USE-SITE type, as the Java front end gives a call: `lazy.value` on a `Lazy<Entry>` is an Entry,
                    // not the erased T -- a destructuring of it found no componentN (javalin's JettyServer)
                    // a Java getter K2 names: `getSQLState()` for `e.sqlState`, which no capitalization of the property
                    // name reaches (Exposed's ExposedSQLException, JdbcIdentifierManager, maddi#220)
                    else -> receiverType?.let { t ->
                        syntheticJavaProperty(selector)?.javaGetterSymbol
                            ?.name?.asString()?.let { resolveCallee(t, it, listOf()) }
                            ?: resolveAccessor(t, name, selector.expressionType?.let { mapType(it, method.typeInfo()) }
                                ?.takeIf { it.typeInfo() != null && it.typeParameter() == null }?.erasedForFQN()?.fullyQualifiedName()) }?.let { getter ->
                        accessorCall(receiver, getter, selector.expressionType?.let { mapType(it, method.typeInfo()) }
                            ?.takeIf { useSiteReturnType(getter, it) }) }
                        // an EXTENSION property is not a member of the receiver's type, so neither lookup
                        // above can find it: `o.doubled` failed for a property declared in the same file,
                        // and `c.java`/`s.lastIndex` for every library one. It compiles to a static getter
                        // on the facade, exactly as an extension FUNCTION compiles to a static function.
                        ?: extensionPropertyAccess(selector, name, receiver, method, locals)
                        ?: memberExtensionPropertyAccess(selector, name, receiver, method, locals)
                        // a field the receiver's type inherits: `o.modCount`, `this.actual`
                        ?: receiverType?.let { inheritedField(it, name) }
                            ?.let { variableExpression(runtime.newFieldReference(it, receiver, it.type())) }
                        ?: valueClassMember(selector.mainReference.resolveToSymbol() as? KaCallableSymbol,
                            listOf(if (name.startsWith("is")) name else "get" + name.replaceFirstChar { it.uppercaseChar() }),
                            receiver, listOf(), selector, method)
                        ?: placeholder("k2-unresolved-access:$name", selector)
                }
            }
            else -> placeholder("k2-unsupported-selector", expression)
        }
        // safe call `x?.foo()` -> `if (x == null) null else x.foo()`, marked NULL_SAFE at the `?.` token.
        // The receiver stands in the test as well as in the call, and the CST is a tree: it is converted a second
        // time for the test rather than shared, as the elvis operand above (#32).
        // the caller is making the null test a STATEMENT (`b?.f()` alone on a line): hand back the call
        if (expression is KtSafeQualifiedExpression && unwrappedSafeCalls.containsKey(expression)) return selectorResult
        return if (expression is KtSafeQualifiedExpression) runtime.newInlineConditionalBuilder()
            .setCondition(runtime.newEquals(convertExpression(expression.receiverExpression, method, locals),
                    runtime.nullConstant()))
            .setIfTrue(runtime.nullConstant()).setIfFalse(selectorResult)
            .setSource(runtime.noSource().withDetailedSources(marker(DetailedSources.NULL_SAFE, expression.operationTokenNode.psi)))
            .build(runtime)
        else selectorResult
    }

    /**
     * The supertype a `super.member` dispatches to. `super`'s own expression type is the superclass only while the class
     * has ONE supertype: detekt's `class R : Rule(…), RequiresAnalysisApi` got a type in which `visitCallExpression`
     * was not found, and 112 of its 333 `super.visitX(…)` calls were placeholders. K2's resolved call names the
     * supertype on its dispatch receiver. Null for any other receiver.
     */
    /**
     * The type to look a member up on when the receiver's K2 type is not a class: a SMART CAST, typed as the
     * intersection of the declared and the tested type (`c` after `is Validatable` is `Config & Validatable`), or a
     * TYPE PARAMETER, whose members are its bounds'. Each mapped to a type without a TypeInfo, and the member was
     * looked up on Object. The component chosen is the one that declares or inherits the class K2 resolved the member
     * to; the first, when K2 names none. Null for a receiver of a class type: the caller's own mapping applies.
     */
    private fun KaSession.narrowedReceiverType(receiver: KtExpression, selector: KtExpression?, method: MethodInfo): TypeInfo? {
        val type = receiver.expressionType ?: return null
        val declaring = when (selector) {
            is KtCallExpression -> selector.resolveToCall()?.singleFunctionCallOrNull()?.symbol?.callableId?.classId
            is KtNameReferenceExpression -> (selector.mainReference.resolveToSymbol() as? KaCallableSymbol)?.callableId?.classId
            else -> null
        }
        return narrowedLookupType(type, declaring, method)
    }

    /**
     * [type]'s class component to look a member declared in [declaring] up on, when [type] is an intersection or a
     * type parameter (possibly behind `T!` or `T & Any`); null for any other type.
     */
    private fun KaSession.narrowedLookupType(type: KaType, declaring: ClassId?, method: MethodInfo): TypeInfo? {
        // `T!` from a Java signature (`ServiceLoader<T>`'s elements), `T & Any`: the same question underneath
        var core: KaType = type
        while (true) core = when (core) {
            is KaFlexibleType -> core.lowerBound
            is KaDefinitelyNotNullType -> core.original
            else -> break
        }
        if (core !is KaIntersectionType && core !is KaTypeParameterType) return null
        val candidates = classComponents(type, HashSet())
        val chosen = declaring?.let { d ->
            candidates.firstOrNull { c -> c.classId == d || c.allSupertypes.any { (it as? KaClassType)?.classId == d } }
        } ?: candidates.firstOrNull() ?: return null
        return mapType(chosen, method.typeInfo()).typeInfo()
    }

    /** The class types a smart-cast intersection or a type parameter stands for: conjuncts and bounds, recursively. */
    private fun KaSession.classComponents(type: KaType, seen: MutableSet<KaTypeParameterType>): List<KaClassType> = when (type) {
        is KaClassType -> listOf(type)
        is KaIntersectionType -> type.conjuncts.flatMap { classComponents(it, seen) }
        is KaDefinitelyNotNullType -> classComponents(type.original, seen)
        is KaFlexibleType -> classComponents(type.lowerBound, seen)
        is KaTypeParameterType -> if (seen.add(type)) type.symbol.upperBounds.flatMap { classComponents(it, seen) } else listOf()
        else -> listOf()
    }

    private fun KaSession.superDispatchType(expression: KtQualifiedExpression, method: MethodInfo): TypeInfo? {
        if (expression.receiverExpression !is KtSuperExpression) return null
        val call = expression.selectorExpression?.resolveToCall() ?: return null
        val dispatch = call.singleFunctionCallOrNull()?.partiallyAppliedSymbol?.dispatchReceiver
            ?: call.successfulVariableAccessCall()?.partiallyAppliedSymbol?.dispatchReceiver
        return dispatch?.type?.let { mapType(it, method.typeInfo()).typeInfo() }
    }

    /**
     * A call on a type rather than a value, `Type.method(args)`, when the method is static on the JVM: the object is
     * a type expression, as the Java front end builds it. Null when the receiver is not a type, the type is not
     * known, or the callee is an instance method (a Kotlin `object`'s or companion's member, which
     * [KotlinBodyConverter.convertCall] routes through its singleton).
     */
    @OptIn(KaExperimentalApi::class) // resolveSymbol(KtNameReferenceExpression)
    private fun KaSession.staticCall(receiverExpression: KtExpression, call: KtCallExpression, method: MethodInfo,
                                     locals: Map<String, Variable>): Expression? {
        // the type in any spelling: `TestUtil`, or `ExtensionContext.Namespace` (a nested Java class)
        val receiverName = when (receiverExpression) {
            is KtNameReferenceExpression -> receiverExpression
            is KtDotQualifiedExpression -> receiverExpression.selectorExpression as? KtNameReferenceExpression
            else -> null
        }
        val receiverClass = receiverName?.resolveSymbol() as? KaNamedClassSymbol ?: return null
        if ((call.resolveSymbol() as? KaNamedFunctionSymbol)?.isStatic != true) return null
        val fqn = receiverClass.classId?.asFqNameString() ?: return null
        val type = infoByFqn.getType(fqn, sourceSet) ?: with(typeMapper) { loadLibraryClass(receiverClass) } ?: return null
        val scope = staticQualifier(type)
        return convertCall(call, scope to type, false, method, locals)
    }

    /**
     * `String.format(f, args)`: an `@InlineOnly` extension on `String.Companion`, so no class file has a method to
     * call; kotlinc inlines it to the Java static `java.lang.String.format(f, args)`, and that is what it becomes.
     */
    private fun KaSession.stringFormat(call: KtCallExpression, method: MethodInfo, locals: Map<String, Variable>): Expression? {
        val symbol = call.resolveToCall()?.singleFunctionCallOrNull()?.symbol ?: return null
        if (symbol.callableId?.asSingleFqName()?.asString() != "kotlin.text.format") return null
        val receiverClass = (symbol.receiverParameter?.returnType as? KaClassType)?.classId?.asFqNameString()
        if (receiverClass != "kotlin.String.Companion") return null
        // a spread `*args` IS the Object[]: not handled, so not guessed at
        if (call.valueArguments.any { it.getSpreadElement() != null }) return null
        val arguments = call.valueArguments.map { a ->
            a.getArgumentExpression()?.let { convertExpression(it, method, locals) } ?: return null
        }
        // ⚠ not through convertCall: that asks K2 for the callee, and K2's answer is the inline extension
        val string = runtime.stringTypeInfo()
        val format = resolveCallee(string, "format", arguments)?.takeIf { it.isStatic } ?: return null
        return runtime.newMethodCallBuilder()
            .setObject(staticQualifier(string))
            .setObjectIsImplicit(false).setMethodInfo(format).setParameterExpressions(arguments)
            .setConcreteReturnType(format.returnType()).setTypeArguments(listOf())
            .setSource(runtime.noSource()).build()
    }

    /**
     * `Type.member` where the receiver is a type (not a value): a static field (`Color.RED`, a Java
     * static, a `const` companion forwarder), a nested object used as a value (`Event.Close` ->
     * `Close.INSTANCE`), or a (non-const) companion property (`Point.ORIGIN` -> `Point.Companion.ORIGIN`).
     * Returns null when the receiver isn't a known type or the member can't be located (so the caller
     * falls back to the ordinary value-receiver handling).
     */
    @OptIn(KaExperimentalApi::class) // resolveSymbol(KtNameReferenceExpression)
    private fun KaSession.staticMemberAccess(expression: KtQualifiedExpression, method: MethodInfo): Expression? {
        val selector = expression.selectorExpression as? KtNameReferenceExpression ?: return null
        val name = selector.getReferencedName()
        enumEntryValue(selector)?.let { return it }
        // the receiver names a type in any spelling: `Level`, `Notification.Level`, `sv.Note.Level` -- the last
        // name of a qualified receiver is the type; a qualifier chain was read as a VALUE, and failed
        val receiverName = when (val r = expression.receiverExpression) {
            is KtNameReferenceExpression -> r
            is KtDotQualifiedExpression -> r.selectorExpression as? KtNameReferenceExpression
            else -> null
        }
        val receiverClass = receiverName?.resolveSymbol() as? KaNamedClassSymbol ?: return null
        // K2 resolves `JvmTarget` in `JvmTarget.DEFAULT` to the COMPANION when the member is the companion's. A
        // `const val` or `@JvmField` there is a static field of the OUTER class, with no field or getter on the
        // companion at all: a library companion's model came back empty (`LanguageVersion.LATEST_STABLE`)
        // Every companion property's field is there since #73, but only a `const`, a @JvmField and a private one are
        // READ as the field; any other is read through the companion's getter, as kotlinc compiles it (below).
        // ⛔ A read from COMMON code resolves to the `expect` property, which carries no @JvmField even when the JVM
        // `actual` does (coil's `EventListener.Factory.NONE`): then the companion has no getter to call, and the
        // field is the read.
        if (receiverClass.classKind == KaClassKind.COMPANION_OBJECT
            && (readAsField(selector) || !companionHasGetter(receiverClass, name))) {
            val outer = receiverClass.classId?.outerClassId?.let { findClass(it) } as? KaNamedClassSymbol
            outer?.let { classTypeInfo(it) }?.let { members(it) }?.let { outerType ->
                outerType.fields().firstOrNull { it.name() == name && it.isStatic }?.let { return staticFieldRef(it, outerType) }
            }
        }
        // a source type (enum, companion holder) is already registered; a library type (`java.lang.System`
        // behind `System.out`) is loaded on demand so its static members are available.
        val receiverType = infoByFqn.getType(receiverClass.classId?.asFqNameString() ?: return null, sourceSet)
            ?: with(typeMapper) { loadLibraryClass(receiverClass) }
            ?: return null
        // a field on the type: a static field (enum entry, Java static, `const` companion forwarder) is a
        // direct static access; an instance field of a singleton (`Point.ORIGIN`, where Kotlin resolves the
        // `Point` receiver to its companion) is reached through the singleton handle
        members(receiverType).fields().firstOrNull { it.name() == name }?.let { field ->
            if (field.isStatic) return staticFieldRef(field, receiverType)
            singletonHandle(receiverType, receiverClass)?.let { handle ->
                return variableExpression(runtime.newFieldReference(field, handle, field.type()))
            }
        }
        // a nested object used as a value: `Event.Close` -> the object's `INSTANCE` singleton
        receiverType.subTypes().firstOrNull { it.simpleName() == name }?.let { nested ->
            nested.fields().firstOrNull { it.name() == "INSTANCE" }?.let { return staticFieldRef(it, nested) }
        }
        // ...a library type's nested object, or a nested class's companion: asked of K2, not of the loaded model
        return classAsValue(selector)
    }

    /**
     * A class NAME used as a value: Kotlin means its companion object (`ClassId.fromString(…)` is
     * `ClassId.Companion.fromString(…)`, 18× on detekt, a library class) or, for an `object`, the object itself --
     * the static `Companion` / `INSTANCE` field its class file declares. K2 resolves such a name to the companion
     * symbol directly; the class's own symbol is handled too. Null for a class with no companion.
     */
    @OptIn(KaExperimentalApi::class) // resolveSymbol(KtNameReferenceExpression)
    private fun KaSession.classAsValue(expression: KtNameReferenceExpression): Expression? {
        val symbol = expression.resolveSymbol() as? KaNamedClassSymbol ?: return null
        return singletonOf(symbol)
    }

    /** The static field holding [symbol]'s instance -- `Outer.Companion`, `Object.INSTANCE` -- or its class's companion. */
    private fun KaSession.singletonOf(symbol: KaNamedClassSymbol): Expression? {
        builtinCompanion(symbol)?.let { return it }
        // the companion's holder: its outer class, reached through K2 -- a LIBRARY companion is loaded as a type of
        // its own, with no enclosing type to walk up to
        val (holderSymbol, fieldName) = when (symbol.classKind) {
            KaClassKind.COMPANION_OBJECT -> (symbol.classId?.outerClassId?.let { findClass(it) } as? KaNamedClassSymbol
                ?: return null) to symbol.name.asString()
            KaClassKind.OBJECT -> symbol to "INSTANCE"
            else -> symbol to (symbol.companionObject?.name?.asString() ?: return null)
        }
        val holder = classTypeInfo(holderSymbol)?.let { members(it) } ?: return null
        return holder.fields().firstOrNull { it.name() == fieldName && it.isStatic }?.let { staticFieldRef(it, holder) }
    }

    /**
     * A BUILTIN's companion (`Float` in `Float.fromBits(i)`, `Int.MAX_VALUE`'s holder): on the JVM it is
     * `kotlin.jvm.internal.FloatCompanionObject.INSTANCE`, as kotlinc compiles it -- `kotlin.Float` maps to the
     * primitive, which has no `Companion` field (CodeLaser/maddi#219).
     */
    private fun KaSession.builtinCompanion(symbol: KaNamedClassSymbol): Expression? {
        val classId = symbol.classId ?: return null
        val owner = when (symbol.classKind) {
            KaClassKind.COMPANION_OBJECT -> classId.outerClassId ?: return null
            else -> classId.takeIf { symbol.companionObject != null } ?: return null
        }
        if (owner.packageFqName.asString() != "kotlin" || owner.shortClassName.asString() !in BUILTIN_COMPANIONS) return null
        val holder = typeNamed("kotlin.jvm.internal.${owner.shortClassName.asString()}CompanionObject") ?: return null
        return holder.fields().firstOrNull { it.name() == "INSTANCE" && it.isStatic }?.let { staticFieldRef(it, holder) }
    }

    /**
     * An enum constant, named however it is written: bare after an import (`IGNORE_CASE`, `NONE`), or qualified by
     * any chain of types. It is the static field of that name on the enum's class, which a library enum's model
     * carries as well as a source one's. Null when the name is not an enum entry.
     */
    @OptIn(KaExperimentalApi::class) // resolveSymbol(KtNameReferenceExpression)
    private fun KaSession.enumEntryValue(reference: KtNameReferenceExpression): Expression? {
        val entry = reference.resolveSymbol() as? KaEnumEntrySymbol ?: return null
        val enumClass = entry.callableId?.classId?.let { findClass(it) } as? KaNamedClassSymbol ?: return null
        val enumType = classTypeInfo(enumClass)?.let { members(it) } ?: return null
        val name = entry.name.asString()
        return enumType.fields().firstOrNull { it.name() == name && it.isStatic }?.let { staticFieldRef(it, enumType) }
    }

    /**
     * The constructor K2 resolved, by ITS parameter list: a Java varargs constructor takes any number of arguments
     * (jetty's `ServerConnector(Server, ConnectionFactory...)` called with five, `ALPNServerConnectionFactory()` with
     * none), which the arity match cannot see. Same-arity overloads are told apart by erased parameter types. The
     * arguments stay loose, as the Java front end passes varargs.
     */
    private fun KaSession.resolvedConstructor(call: KtCallExpression, type: TypeInfo, method: MethodInfo): MethodInfo? {
        val symbol = call.resolveToCall()?.singleFunctionCallOrNull()?.symbol as? KaConstructorSymbol ?: return null
        return constructorOf(symbol, type, method)
    }

    /** [resolvedConstructor] for a constructor symbol K2 has already resolved (a call's, or a `::Foo` reference's). */
    internal fun KaSession.constructorOf(symbol: KaConstructorSymbol, type: TypeInfo, method: MethodInfo): MethodInfo? {
        val candidates = type.constructors().filter { !it.isSynthetic && it.parameters().size == symbol.valueParameters.size }
        if (candidates.size <= 1) return candidates.singleOrNull()
        // a vararg parameter is typed as its element (a Kotlin symbol) or already as the array (a Java one): either
        fun erasure(t: ParameterizedType) = t.erasedForFQN().fullyQualifiedName() + "[]".repeat(t.arrays())
        val wanted = symbol.valueParameters.map { p -> mapType(p.returnType, method.typeInfo()).let { t ->
            if (p.isVararg) setOf(erasure(t), erasure(t.copyWithArrays(t.arrays() + 1))) else setOf(erasure(t)) } }
        return candidates.firstOrNull { c -> c.parameters().map { erasure(it.parameterizedType()) }.zip(wanted).all { (have, want) -> have in want } }
    }

    /**
     * `::p.isInitialized` / `this::p.isInitialized` on a `lateinit` property is what kotlinc compiles it to, a null
     * test of the backing field -- no reference, no getter (a `private lateinit var` has none: javalin's
     * `if (::driver.isInitialized)`).
     */
    private fun KaSession.lateinitCheck(expression: KtQualifiedExpression, method: MethodInfo,
                                        locals: Map<String, Variable>): Expression? {
        if ((expression.selectorExpression as? KtNameReferenceExpression)?.getReferencedName() != "isInitialized") return null
        val reference = expression.receiverExpression as? KtCallableReferenceExpression ?: return null
        val property = reference.callableReference.mainReference.resolveToSymbol() as? KaPropertySymbol ?: return null
        if ((property as? org.jetbrains.kotlin.analysis.api.symbols.KaKotlinPropertySymbol)?.isLateInit != true) return null
        val owner = reference.receiverExpression?.let { convertExpression(it, method, locals) } ?: self(method)
        val type = owner.parameterizedType().typeInfo()?.let { members(it) } ?: return null
        val field = type.fields().firstOrNull { it.name() == property.name.asString() } ?: inheritedField(type, property.name.asString())
            ?: return null
        return runtime.newBinaryOperatorBuilder()
            .setLhs(variableExpression(runtime.newFieldReference(field, owner, field.type()))).setRhs(runtime.nullConstant())
            .setOperator(runtime.notEqualsOperatorObject()).setPrecedence(runtime.precedenceEquality())
            .setParameterizedType(runtime.booleanParameterizedType()).setSource(runtime.noSource()).build()
    }

    /** The singleton-instance handle for an object/companion type: `Object.INSTANCE`, or `Outer.Companion`. */
    private fun singletonHandle(type: TypeInfo, symbol: KaNamedClassSymbol): Expression? = when (symbol.classKind) {
        KaClassKind.COMPANION_OBJECT -> type.compilationUnitOrEnclosingType().let { if (it.isRight) it.right else null }
            ?.let { enclosing -> enclosing.fields().firstOrNull { it.name() == type.simpleName() && it.isStatic }
                ?.let { staticFieldRef(it, enclosing) } }
        KaClassKind.OBJECT -> type.fields().firstOrNull { it.name() == "INSTANCE" && it.isStatic }
            ?.let { staticFieldRef(it, type) }
        else -> null
    }

    /** A static-field access `Holder.field`, with the holder type as the (type-expression) scope. */
    private fun staticFieldRef(field: FieldInfo, holder: TypeInfo): Expression =
        variableExpression(runtime.newFieldReference(field,
            staticQualifier(holder), field.type()))

    /**
     * `Foo(args)` -> a CST [ConstructorCall]: the constructed type's constructor matching the argument count, or
     * [defaults], the `$default` synthetic constructor, when the call omits an argument. [outer] is the explicit
     * outer instance of an `inner` class's creation, `outer.Inner()`.
     */
    /**
     * `Array<Any?>(n) { UNCACHED }`: an init lambda that ignores the index and yields a stable read puts the SAME
     * object in every element, which an expression can say: `Collections.nCopies(n, v).toArray(new T[0])`. Where
     * no statement can be hoisted -- a property initializer, Exposed's `ResultRowCache.cacheData` (maddi#220) --
     * this is the filling loop's value. A reference element type only; the value is the converted lambda's return.
     */
    private fun KaSession.sameElementArray(call: KtCallExpression, type: ParameterizedType,
                                           arguments: List<Expression>): Expression? {
        if (type.arrays() != 1 || type.copyWithOneFewerArrays().isPrimitiveExcludingVoid) return null
        val literal = (call.lambdaArguments.singleOrNull()?.getLambdaExpression()
            ?: call.valueArguments.lastOrNull()?.getArgumentExpression() as? KtLambdaExpression) ?: return null
        val body = literal.bodyExpression?.statements?.singleOrNull() ?: return null
        if (!isStableReference(body)
            && !(body is org.jetbrains.kotlin.psi.KtStringTemplateExpression && !body.hasInterpolation())) return null
        val index = literal.valueParameters.singleOrNull()?.name ?: "it"
        if (PsiTreeUtil.collectElementsOfType(body, KtNameReferenceExpression::class.java)
                .any { it.getReferencedName() == index }) return null
        val value = ((arguments[1] as? Lambda)?.methodInfo()?.methodBody()?.statements()?.singleOrNull() as? ReturnStatement)
            ?.expression() ?: return null
        val copies = staticCallOn("java.util.Collections", "nCopies", listOf(arguments[0], value)) ?: return null
        val empty = runtime.newConstructorCallBuilder().setSource(runtime.noSource())
            .setConstructor(arrayCreationConstructor(type)).setConcreteReturnType(type)
            .setDiamond(runtime.diamondNo()).setParameterExpressions(listOf(runtime.newInt(0))).build()
        return instanceCall(copies, "toArray", listOf(empty))?.let { runtime.newCast(it, type) }
    }

    private fun KaSession.convertConstructorCall(call: KtCallExpression, arguments: List<Expression>, method: MethodInfo,
                                                 defaults: MethodInfo?, outer: Expression? = null): Expression {
        val type = call.expressionType?.let { mapType(it, method.typeInfo()) }
            ?: return placeholder("k2-ctor-type", call)
        // `IntArray(n)` / `ByteArray(n)` / `Array<T?>(n)`: a JVM array, `new int[n]`, as the Java front end builds it.
        // With an init lambda (`IntArray(n) { i -> … }`) kotlinc inlines a filling loop no Java expression spells:
        // that stays a placeholder, named for what it is.
        if (type.arrays() > 0) {
            if (arguments.size == 2) sameElementArray(call, type, arguments)?.let { return it }
            if (arguments.size != 1) return placeholder("k2-array-constructor-with-init", call)
            return runtime.newConstructorCallBuilder()
                .setSource(runtime.noSource())
                .setConstructor(arrayCreationConstructor(type))
                .setConcreteReturnType(type)
                .setDiamond(runtime.diamondNo())
                .setParameterExpressions(arguments)
                .build()
        }
        // ⛔ the constructor K2 resolved FIRST, by its parameter types; the first of the right arity only when that fails.
        // Arity first picked `ArrayList(int)` for `ArrayList(xs)` as soon as the JDK model listed that overload first
        // (the shared-JDK materialisation of 7d26ab464 did): a CST that says `new ArrayList(capacity)` compiles,
        // counts no placeholder, and links nothing to xs.
        val constructor = defaults
            ?: type.typeInfo()?.let { resolvedConstructor(call, members(it), method) }
            ?: type.typeInfo()?.let { members(it) }?.constructors()?.firstOrNull { !it.isSynthetic && it.parameters().size == arguments.size }
            // a Java class that declares none: javac's default constructor, which the Java front end builds typed
            // SYNTHETIC_CONSTRUCTOR -- callable, unlike Kotlin's `$default`/overload constructors (javalin's `WsConfig()`)
            ?: type.typeInfo()?.let { members(it) }?.constructors()
                ?.firstOrNull { it.methodType().isSyntheticConstructor && it.parameters().size == arguments.size }
            ?: return placeholder("k2-ctor-unresolved:${type.typeInfo()?.simpleName()}", call)
        return runtime.newConstructorCallBuilder()
            .setObject(outer)
            .setConstructor(constructor)
            .setConcreteReturnType(type)
            .setParameterExpressions(arguments)
            .setDiamond(runtime.diamondNo())
            .setTypeArguments(listOf())
            .setSource(runtime.noSource())
            .build()
    }

    /** `x as T` / `x as? T` -> a CST [io.codelaser.maddi.cst.api.expression.Cast] to T. */
    private fun KaSession.convertCastOrSafeCast(expression: KtBinaryExpressionWithTypeRHS, method: MethodInfo,
                                                locals: Map<String, Variable>): Expression {
        val value = convertExpression(expression.left, method, locals)
        val type = expression.right?.type?.let { mapType(it, method.typeInfo()) }
            ?: return placeholder("k2-cast", expression)
        return runtime.newCast(value, type)
    }

    /** `x is T` / `x !is T` -> a CST [io.codelaser.maddi.cst.api.expression.InstanceOf] (`!is` negated by a logical-not). */
    private fun KaSession.convertIsExpression(expression: KtIsExpression, method: MethodInfo,
                                              locals: Map<String, Variable>): Expression {
        val value = convertExpression(expression.leftHandSide, method, locals)
        val testType = expression.typeReference?.type?.let { mapType(it, method.typeInfo()) }
            ?: return placeholder("k2-is", expression)
        val instanceOf = runtime.newInstanceOfBuilder().setExpression(value).setTestType(testType)
            .setSource(runtime.noSource()).build()
        return if (expression.isNegated) runtime.newUnaryOperator(listOf(), runtime.noSource(),
            runtime.logicalNotOperatorBool(), instanceOf, runtime.precedenceUnary()) else instanceOf
    }

    /**
     * `a[i]` / `a[i] = v` through an EXTENSION `get`/`set` operator (detekt's `operator fun ByteArray.set(c: Char,
     * v: Byte)`, the stdlib's `MutableMap.set`): the facade static with the receiver first, as any extension call.
     */
    @OptIn(KaExperimentalApi::class)
    private fun KaSession.indexOperatorExtension(expression: KtArrayAccessExpression, receiver: Expression,
                                                 arguments: List<Expression>, method: MethodInfo,
                                                 locals: Map<String, Variable> = emptyMap()): Expression? {
        val resolved = expression.resolveToCall()?.singleFunctionCallOrNull() ?: return null
        val symbol = resolved.symbol as? KaNamedFunctionSymbol ?: return null
        if (symbol.receiverParameter == null) return null
        // a MEMBER extension operator (detekt's `private operator fun ByteArray.set(c: Char, value: Byte)` inside an
        // `object`): an instance method of the declaring type, the array first, on the implicit dispatch receiver
        resolved.partiallyAppliedSymbol.dispatchReceiver?.let { dispatch ->
            val obj = implicitReceiverValue(dispatch, method, locals) ?: return null
            val type = receiverLookupType(dispatch, obj, method) ?: return null
            val memberArgs = listOf(receiver) + arguments
            val callee = resolveCallee(type, symbol.name.asString(), memberArgs) ?: return null
            return runtime.newMethodCallBuilder()
                .setObject(obj).setObjectIsImplicit(true).setMethodInfo(callee).setParameterExpressions(memberArgs)
                .setConcreteReturnType(callee.returnType()).setTypeArguments(listOf())
                .setSource(runtime.noSource().withDetailedSources(marker(DetailedSources.INDEX_ACCESS, expression.leftBracket)))
                .build()
        }
        val facade = extensionFacade(symbol) ?: with(typeMapper) { loadLibraryFacadeFor(symbol) } ?: return null
        val facadeArgs = listOf(receiver) + arguments
        val callee = resolveCallee(facade, symbol.name.asString(), facadeArgs) ?: return null
        return runtime.newMethodCallBuilder()
            .setObject(staticQualifier(facade))
            .setObjectIsImplicit(false).setMethodInfo(callee).setParameterExpressions(facadeArgs)
            .setConcreteReturnType(callee.returnType()).setTypeArguments(listOf())
            .setSource(runtime.noSource().withDetailedSources(marker(DetailedSources.INDEX_ACCESS, expression.leftBracket)))
            .build()
    }

    /**
     * Is `a[i]` the BUILT-IN `get`/`set` of a Kotlin array class? On the JVM that is an array load/store, not a call:
     * `IntArray` is `int[]` and `Array<T>` is `T[]`. A user's operator extension on an array type
     * (`operator fun ByteArray.set(c: Char, v: Byte)`) is a call and stays one.
     */
    private fun KaSession.isJvmArrayAccess(expression: KtArrayAccessExpression): Boolean {
        if (expression.indexExpressions.size != 1) return false
        val owner = expression.resolveToCall()?.singleFunctionCallOrNull()?.symbol?.callableId?.classId ?: return false
        return owner.packageFqName.asString() == "kotlin" && owner.shortClassName.asString() in JVM_ARRAY_CLASSES
    }

    /** `value.invoke(arguments)`, on [value]'s functional type; null when that type has no fitting `invoke`. */
    /**
     * A call whose callee is an EXPRESSION, not a name: `defaultValueFun!!()`, `(f ?: g)(x)`. It invokes the value,
     * `defaultValueFun.invoke()`, as kotlinc compiles it (Exposed's ResultRow and EntityClass, maddi#220).
     */
    private fun KaSession.calleeValueCall(call: KtCallExpression, method: MethodInfo, locals: Map<String, Variable>): Expression? {
        if (call.valueArguments.any { it.getSpreadElement() != null || it.getArgumentName() != null }) return null
        val callee = call.calleeExpression ?: return null
        val value = convertExpression(callee, method, locals).takeUnless { isPlaceholder(it) || containsPlaceholder(it) }
            ?: return null
        val arguments = call.valueArguments.mapNotNull { it.getArgumentExpression()?.let { e -> convertExpression(e, method, locals) } }
        return invokeValue(value, arguments, call, method)
            // an `invoke` that is a member extension of an implicit receiver (detekt's ConsumeGeneratedConfig, maddi#221)
            ?: memberExtensionCall(call, "invoke", value, listOf(), arguments, method, locals)
    }

    private fun KaSession.invokeValue(value: Expression, arguments: List<Expression>, call: KtCallExpression,
                                      method: MethodInfo): Expression? {
        val invoke = value.parameterizedType().typeInfo()?.let { resolveCallee(members(it), "invoke", arguments) } ?: return null
        return runtime.newMethodCallBuilder().setObject(value).setObjectIsImplicit(false)
            .setMethodInfo(invoke).setParameterExpressions(arguments)
            .setConcreteReturnType(callType(call, invoke, method))
            .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
    }

    /**
     * `a.get(i)` or `a.set(i, v)` spelled as a call, on a Kotlin array class: the JVM array load or store, as `a[i]`
     * and `a[i] = v` are (see [isJvmArrayAccess]). The receiver may be implicit: `set(c.code, v)` inside an extension
     * on `ByteArray`. Null for anything else.
     */
    @OptIn(KaExperimentalApi::class)
    private fun KaSession.jvmArrayCall(call: KtCallExpression, name: String, callee: KaFunctionSymbol?,
                                       receiver: Expression?, arguments: List<Expression>, method: MethodInfo,
                                       locals: Map<String, Variable>): Expression? {
        val owner = callee?.callableId?.classId ?: return null
        if (owner.packageFqName.asString() != "kotlin" || owner.shortClassName.asString() !in JVM_ARRAY_CLASSES) return null
        if (!(name == "get" && arguments.size == 1) && !(name == "set" && arguments.size == 2)) return null
        val array = receiver ?: implicitReceiverValue(
            call.resolveToCall()?.singleFunctionCallOrNull()?.partiallyAppliedSymbol?.dispatchReceiver, method, locals)
            ?: return null
        val element = runtime.newVariableExpressionBuilder()
            .setVariable(runtime.newDependentVariable(array, arguments[0])).setSource(runtime.noSource()).build()
        if (name == "get") return element
        return runtime.newAssignmentBuilder().setTarget(element).setValue(arguments[1]).setSource(runtime.noSource()).build()
    }

    /** `a[i]` -> `a.get(i)` method call (when `get` resolves on the receiver type); an array element for an array. */
    private fun KaSession.convertArrayAccess(expression: KtArrayAccessExpression, method: MethodInfo,
                                             locals: Map<String, Variable>): Expression {
        // `a?.m[k]`: the PSI is `(a?.m)[k]`, but the index belongs to the safe-call chain -- K2 dispatches `get` on
        // the non-null `m` and types `a?.m` as the chain's result. Guard the whole access, as kotlinc does:
        // `a == null ? null : a.m.get(k)` (detekt SleepInsteadOfDelay, `…?.valueArgumentMapping[arg]`).
        val chained = expression.arrayExpression as? KtSafeQualifiedExpression
        if (chained != null && !unwrappedSafeCalls.containsKey(chained) && chainsTheIndex(expression)) {
            unwrappedSafeCalls[chained] = true
            val access = try { convertArrayAccess(expression, method, locals) } finally { unwrappedSafeCalls.remove(chained) }
            return runtime.newInlineConditionalBuilder()
                .setCondition(runtime.newEquals(convertExpression(chained.receiverExpression, method, locals),
                    runtime.nullConstant()))
                .setIfTrue(runtime.nullConstant()).setIfFalse(access)
                .setSource(runtime.noSource().withDetailedSources(marker(DetailedSources.NULL_SAFE, chained.operationTokenNode.psi)))
                .build(runtime)
        }
        val array = expression.arrayExpression?.let { convertExpression(it, method, locals) }
            ?: return placeholder("k2-index", expression)
        val indices = expression.indexExpressions.map { convertExpression(it, method, locals) }
        // `a[i]` on a JVM array: the element, a DependentVariable, exactly as the Java parser builds `a[i]`
        if (isJvmArrayAccess(expression)) {
            return runtime.newVariableExpressionBuilder()
                .setVariable(runtime.newDependentVariable(array, indices.single()))
                .setSource(source(expression, "-")).build()
        }
        val arrayType = expression.arrayExpression?.expressionType?.let { mapType(it, method.typeInfo()).typeInfo() }
        // Kotlin's indexed get is the `get` operator on most types (List/array/Map/custom), but on a String it
        // is an intrinsic that maps to the JVM `charAt(int)` -- java.lang.String has no `get`. Fall back to it so
        // `s[i]` resolves (and its receiver read is tracked) rather than collapsing to a placeholder.
        // an `operator fun get` renamed by @JvmName is found under its JVM name (withJvmName), as a written call is
        val getSymbol = expression.resolveToCall()?.singleFunctionCallOrNull()?.symbol
        var castTo: TypeInfo? = null
        val get = arrayType?.let { withJvmName("get", getSymbol) { resolveCallee(it, "get", indices) } } // String: charAt
            // on detekt K2 types a chained `a?.m` as the ELEMENT (the chain's result); the resolved `get` knows the map
            ?: expression.resolveToCall()?.singleFunctionCallOrNull()?.partiallyAppliedSymbol?.dispatchReceiver?.type
                ?.let { mapType(it, method.typeInfo()).typeInfo() }?.let { resolveCallee(it, "get", indices) }
            // the receiver SMART-CAST to an intersection with a type parameter (`value as CompositeID` on a `REF`:
            // `REF & CompositeID`), which maps to the type parameter: the class declaring the operator K2 resolved,
            // the receiver cast to it as kotlinc's CHECKCAST does (Exposed's Referrers.getValue, maddi#220)
            ?: getSymbol?.callableId?.classId?.let { findClass(it) as? KaNamedClassSymbol }?.let { classTypeInfo(it) }
                ?.let { owner -> resolveCallee(members(owner), "get", indices)?.also { castTo = owner } }
            // `sb[i]` on another CharSequence than a String: Kotlin's `CharSequence.get` is the JVM's `charAt`
            ?: arrayType?.takeIf { getSymbol?.callableId?.classId?.asFqNameString() in CHAR_SEQUENCES }
                ?.let { resolveCallee(members(it), "charAt", indices) }
            ?: return indexOperatorExtension(expression, array, indices, method, locals)
                ?: placeholder("k2-index-get-unresolved", expression)
        // use-site element type (List<Int>[i] -> Int), falling back to the declared (erased) return type
        val returnType = callType(expression, get, method)
        val receiver = castTo?.takeIf { array.parameterizedType().typeInfo() != it }
            ?.let { runtime.newCast(array, it.asSimpleParameterizedType()) } ?: array
        // marked INDEX_ACCESS at the `[` so the engine knows this get() was written as indexing
        return runtime.newMethodCallBuilder().setObject(receiver).setObjectIsImplicit(false).setMethodInfo(get)
            .setParameterExpressions(indices).setConcreteReturnType(returnType).setTypeArguments(listOf())
            .setSource(runtime.noSource().withDetailedSources(marker(DetailedSources.INDEX_ACCESS, expression.leftBracket)))
            .build()
    }

    /** Whether the `get` of `a?.m[k]` dispatches on a NON-null receiver: the index is inside the safe chain. */
    private fun KaSession.chainsTheIndex(expression: KtArrayAccessExpression): Boolean {
        val receiver = expression.resolveToCall()?.singleFunctionCallOrNull()?.partiallyAppliedSymbol
            ?.let { it.dispatchReceiver ?: it.extensionReceiver } ?: return false
        return !receiver.type.isMarkedNullable
    }

    /** `a[i] = v` -> `a.set(i, v)` method call (when `set` resolves), marked INDEX_ACCESS at the `[`. */
    private fun KaSession.convertIndexedSet(arrayAccess: KtArrayAccessExpression, value: Expression,
                                            method: MethodInfo, locals: Map<String, Variable>): Expression {
        val array = arrayAccess.arrayExpression?.let { convertExpression(it, method, locals) }
            ?: return placeholder("k2-indexed-set", arrayAccess)
        val arguments = arrayAccess.indexExpressions.map { convertExpression(it, method, locals) } + value
        val arrayType = arrayAccess.arrayExpression?.expressionType?.let { mapType(it, method.typeInfo()).typeInfo() }
        // `set` on List/arrays is a member; on a Map, Kotlin's `map[k]=v` set-operator is a stdlib extension
        // that delegates to `put`, so fall back to put (same key,value arguments)
        // an `operator fun set` renamed by @JvmName -- Exposed's CompositeID has three, `setWithEntityID` and two more,
        // whose erasures would clash -- is found under its JVM name (withJvmName), as a written call is (maddi#220)
        val setSymbol = arrayAccess.resolveToCall()?.singleFunctionCallOrNull()?.symbol
        val set = arrayType?.let {
            withJvmName("set", setSymbol) { resolveCallee(it, "set", arguments) } ?: resolveCallee(it, "put", arguments) }
            ?: return indexOperatorExtension(arrayAccess, array, arguments, method, locals)
                ?: placeholder("k2-indexed-set-unresolved", arrayAccess)
        return runtime.newMethodCallBuilder().setObject(array).setObjectIsImplicit(false).setMethodInfo(set)
            .setParameterExpressions(arguments).setConcreteReturnType(set.returnType()).setTypeArguments(listOf())
            .setSource(source(arrayAccess, "-").withDetailedSources(marker(DetailedSources.INDEX_ACCESS, arrayAccess.leftBracket)))
            .build()
    }

    /**
     * Convert a Kotlin lambda `{ x -> … }` to a CST [Lambda]: a synthetic anonymous type implementing the
     * lambda's functional-interface type, with a single `invoke` method carrying the parameters, the
     * (concrete) return type, and the converted body. The three [ParameterizedType]s — functional
     * interface, return type, parameter types — come from the lambda's resolved function type. The
     * lambda's own parameters resolve via the SAM method; outer locals are captured (outer parameters are
     * not yet resolved). Implicit `it` is materialised when the function type has one parameter.
     */
    private fun KaSession.convertLambda(lambda: KtLambdaExpression, method: MethodInfo,
                                        locals: Map<String, Variable>, samType: ParameterizedType? = null): Expression =
        preservingHoistedReads { convertLambdaBody(lambda, method, locals, samType) }

    private fun KaSession.convertLambdaBody(lambda: KtLambdaExpression, method: MethodInfo,
                                            locals: Map<String, Variable>, samType: ParameterizedType?): Expression {
        val enclosingType = method.typeInfo()
        val anonymousType = runtime.newAnonymousType(enclosingType, enclosingType.builder().getAndIncrementAnonymousTypes())
        anonymousType.builder()
            .setAccess(runtime.accessPrivate())
            .setTypeNature(runtime.typeNatureClass())
            .setParentClass(runtime.objectParameterizedType())

        val functionType = lambda.expressionType as? KaFunctionType
        // [samType] is the interface a SAM constructor names; otherwise the lambda's own Kotlin function type
        val functionalType = samType ?: lambda.expressionType?.let { mapType(it, enclosingType) }
            ?: runtime.objectParameterizedType()
        val samName = samType?.typeInfo()
            ?.let { t -> runCatching { t.methods().singleOrNull { m -> m.isAbstract }?.name() }.getOrNull() }
            ?: "invoke"
        val sam = runtime.newMethod(anonymousType, samName, runtime.methodTypeMethod())
        val samBuilder = sam.builder()
        val outputVariants = mutableListOf<Lambda.OutputVariant>()

        // ⛔ A RECEIVER LAMBDA'S RECEIVER IS ITS FIRST PARAMETER, as kotlinc compiles it: `T.() -> R` IS a
        // `Function1<T, R>`, and while the parameter was missing the SAM contradicted the interface it claimed to
        // implement (arity 0 against Function1), and the body had nothing to resolve `append` in
        // `sb.apply { append("x") }` against -- a placeholder, swallowing whatever that call's arguments declared.
        functionType?.receiverType?.let {
            samBuilder.addParameter("\$receiver", mapType(it, enclosingType))
            outputVariants.add(runtime.lambdaOutputVariantEmpty())
        }
        val parameters = lambda.valueParameters
        if (parameters.isNotEmpty()) {
            parameters.forEachIndexed { i, p ->
                val type = (p.symbol as? KaVariableSymbol)?.let { mapType(it.returnType, enclosingType) }
                    ?: functionType?.parameterTypes?.getOrNull(i)?.let { mapType(it, enclosingType) }
                    ?: runtime.objectParameterizedType()
                // a destructured parameter `(a, b) ->` is ONE parameter on the JVM; its entries become locals below
                val parameterInfo =
                    samBuilder.addParameter(p.name ?: if (p.destructuringDeclaration != null) "\$dstr$i" else "p$i", type)
                if (p.destructuringDeclaration == null && p.nameIdentifier != null) lambdaParameterDeclared(p, parameterInfo)
                outputVariants.add(runtime.lambdaOutputVariantEmpty())
            }
        } else if (functionType != null && functionType.parameterTypes.size == 1) {
            samBuilder.addParameter("it", mapType(functionType.parameterTypes[0], enclosingType)) // implicit `it`
            // ⛔ ONE PER PARAMETER, OR LambdaImpl.print READS PAST THE END. Unreachable while `x.let { … }` was a
            // placeholder: nothing built a Lambda for a call that did not resolve, so nothing ever printed one.
            outputVariants.add(runtime.lambdaOutputVariantEmpty())
        }
        val kotlinReturnType = functionType?.returnType?.let { mapReturnType(it, enclosingType) } ?: runtime.objectParameterizedType()
        // a SUSPEND lambda is `invoke(…, Continuation<R> $completion): Object`, the JVM shape of its function type; a
        // suspend call in its body passes that continuation on (continuationArguments)
        val returnType = if (functionType?.isSuspend == true && samType == null)
            with(typeMapper) { continuationParameter(samBuilder, kotlinReturnType) }
                ?.also { outputVariants.add(runtime.lambdaOutputVariantEmpty()) } ?: kotlinReturnType
        else kotlinReturnType
        samBuilder.setReturnType(returnType).setAccess(runtime.accessPublic()).setSynthetic(true).commitParameters()

        // body: the lambda's block; its last expression becomes the (implicit) return value.
        // Converted in the *enclosing* method's context (so captured outer params/fields resolve), with
        // the lambda's own parameters added to the in-scope variables.
        val block = runtime.newBlockBuilder()
        val bodyScope: MutableMap<String, Variable> = locals.toMutableMap()
        sam.parameters().forEach { bodyScope[it.name()] = it }
        // `$receiver` is the INNERMOST receiver only: an outer lambda's stays reachable under its own key, which is
        // how implicitReceiverValue finds the receiver K2 names inside `with(session) { … }` nested in another one
        if (functionType?.receiverType != null) bodyScope[receiverKey(lambda.functionLiteral)] = sam.parameters()[0]
        val statements = lambda.bodyExpression?.statements.orEmpty()
        val voidReturn = kotlinReturnType == runtime.voidParameterizedType() // a suspend lambda's JVM return is Object
        // `{ (key, value) -> … }`: the body starts by reading each entry from the parameter, as kotlinc compiles it
        val prologue = parameters.mapIndexedNotNull { i, p ->
            val declaration = p.destructuringDeclaration ?: return@mapIndexedNotNull null
            val parameter = sam.parameters()[i + (if (functionType?.receiverType != null) 1 else 0)]
            val variables = destructure(declaration.entries, { variableExpression(parameter) }, declaration, method, bodyScope)
            variables.takeIf { it.isNotEmpty() }?.let { vs ->
                val builder = runtime.newLocalVariableCreationBuilder().setLocalVariable(vs.first())
                vs.drop(1).forEach { builder.addOtherLocalVariable(it) }
                builder.setSource(runtime.noSource()).build()
            }
        }
        val total = prologue.size + statements.size
        prologue.forEachIndexed { k, st -> block.addStatement(indexed(st, pad(k, total))) }
        val enclosingIndex = statementIndex // a lambda's statements are its own method's; the enclosing one resumes after
        statements.forEachIndexed { i, stmt ->
            val index = pad(i + prologue.size, total)
            statementIndex = index
            val isResult = i == statements.lastIndex && !voidReturn && isLambdaResultExpression(stmt)
            // a lambda body is a statement list like any other: `val map = try { … } catch { … }` inside one
            // is lowered here too. ⛔ never the result expression — that is the lambda's value, not a statement.
            val lowered = if (isResult) null else loweredStatements(stmt, method, bodyScope, index)
            // the lambda's value is `x ?: return v` (the return leaving the enclosing function, as a non-local
            // return does): the guard and the value's return, as a function's expression body is lowered
            // (detekt UseDataClass.visitKlass: `it.typeReference?.type ?: return` inside a `map` under `analyze`)
            val resultElvis = if (isResult && isControlFlowElvis(unannotated(stmt)))
                controlFlowElvisLowering(unannotated(stmt), method, bodyScope, index, returnValue = true) else null
            when {
                lowered != null -> lowered.forEach { block.addStatement(it) }
                resultElvis != null -> resultElvis.forEach { block.addStatement(it) }
                // a lambda whose value is an `if` with a multi-statement branch: each branch returns the lambda's value
                // or one that jumps: `{ s -> if (s == null) return@f 0 else return@f s.length }`
                isResult && stmt is KtIfExpression && (stmt.hasAMultiStatementBranch() || stmt.`else` != null && stmt.hasAJumpBranch()) ->
                    block.addStatement(convertValueIf(stmt, method, bodyScope, index, returning = true, assignTo = null))
                // `runCatching { try { a() } catch (_: E) { b() } }`: each arm returns the lambda's value
                isResult && stmt is KtTryExpression ->
                    block.addStatement(indexed(convertTry(stmt, method, bodyScope, index, returning = true), index))
                isResult -> {
                    val (hoisted, tailIndex) = hoistBefore(stmt, method, bodyScope, index)
                    hoisted.forEach { block.addStatement(it) }
                    block.addStatement(
                        indexed(runtime.newReturnStatement(convertExpression(stmt, method, bodyScope)), tailIndex))
                    hoistedReads.clear()
                }
                // ⭐ a lambda body is where detekt's worst chains live: the 32× site is a chained value elvis
                // inside an `analyze(this) { … }` block, and wiring only the method-body loop missed it
                else -> convertHoisting(stmt, method, bodyScope, index).forEach { block.addStatement(it) }
            }
        }
        statementIndex = enclosingIndex
        samBuilder.setMethodBody(normalizeIndices(block.build())).commit()

        anonymousType.builder()
            .addMethod(sam)
            .addInterfaceImplemented(functionalType)
            .setEnclosingMethod(method)
            .setSingleAbstractMethod(sam)
            .commit()
        return runtime.newLambdaBuilder().setMethodInfo(sam).setOutputVariants(outputVariants).setSource(runtime.noSource()).build()
    }

    /**
     * Resolve the callee by name + arity on [type] or its supertypes (so inherited callees resolve), then
     * disambiguate overloads by matching the parameter types against the argument types: an exact
     * [ParameterizedType] match wins, then a match on the erased [TypeInfo], else the first candidate.
     */
    /**
     * The no-arg accessor method behind a Kotlin property idiom on a Java type: `size`->`size()`,
     * `name`->`getName()`, `empty`->`isEmpty()`. Used when `obj.x` has no field of that name.
     */
    // [returnTypeFqn]: the erasure of the type K2 resolved the read to, which picks between getters that differ by
    // return type only (kotlinx-datetime's compat `LocalDate.getMonth()`: kotlinx.datetime.Month and java.time.Month)
    private fun resolveAccessor(type: TypeInfo, propertyName: String, returnTypeFqn: String? = null): MethodInfo? {
        val capitalized = propertyName.replaceFirstChar { it.uppercaseChar() }
        return resolveCallee(type, propertyName, listOf(), returnTypeFqn)          // size(), length()
            ?: resolveCallee(type, "get$capitalized", listOf(), returnTypeFqn)     // getName()
            ?: resolveCallee(type, "is$capitalized", listOf(), returnTypeFqn)      // isEmpty() (boolean)
            ?: MAPPED_PROPERTIES[propertyName]?.let { resolveCallee(type, it, listOf(), returnTypeFqn) } // map.keys -> keySet()
    }

    /**
     * A STATIC Kotlin property, `C.x` or a bare `x` inside `C`: a static getter on `C` in the class file. In practice
     * an enum's `entries` (`E.getEntries()`); K2 models it as a static property, where a class-file type has only
     * the method. It was read on the enum's companion, or on the class name typed `Unit`.
     */
    private fun KaSession.staticPropertyAccess(reference: KtNameReferenceExpression): Expression? {
        val property = reference.mainReference.resolveToSymbol() as? KaPropertySymbol ?: return null
        if (!property.isStatic) return null
        val owner = property.callableId?.classId?.let { findClass(it) as? KaNamedClassSymbol }
            ?.let { classTypeInfo(it) }?.let { members(it) } ?: return null
        val getter = resolveAccessor(owner, reference.getReferencedName())?.takeIf { it.isStatic }
            ?: return javaEnumEntries(reference, owner)
        return runtime.newMethodCallBuilder()
            .setObject(staticQualifier(owner))
            .setObjectIsImplicit(false).setMethodInfo(getter).setParameterExpressions(listOf())
            .setConcreteReturnType(getter.returnType()).setTypeArguments(listOf())
            .setSource(runtime.noSource()).build()
    }

    /**
     * `E.entries` on a JAVA enum, which has no `getEntries()`: kotlinc reads it from a synthetic mapping class of the
     * caller; its value is the stdlib's `EnumEntriesKt.enumEntries(E.values())` (Spring's `MemberCategory.entries` in
     * Exposed, maddi#220).
     */
    private fun KaSession.javaEnumEntries(reference: KtNameReferenceExpression, owner: TypeInfo): Expression? {
        if (reference.getReferencedName() != "entries" || !owner.typeNature().isEnum) return null
        val values = owner.methods().firstOrNull { it.isStatic && it.name() == "values" && it.parameters().isEmpty() }
            ?: return null
        val array = runtime.newMethodCallBuilder().setObject(staticQualifier(owner)).setObjectIsImplicit(false)
            .setMethodInfo(values).setParameterExpressions(listOf()).setConcreteReturnType(values.returnType())
            .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
        // a top-level stdlib function: on its facade, which K2 does not list as a class
        return stdlibStatic("kotlin.enums", "enumEntries", null, listOf(array))
    }

    /**
     * A property of an `object` (or companion) named bare after an import, `import kotlin.text.Charsets.UTF_8`: a
     * `@JvmField`/`const` one is a static field -- on the object's class, or for a companion on its outer class -- and
     * any other is read through the singleton's getter (javalin's `readBytes().toString(UTF_8)`).
     */
    private fun KaSession.objectPropertyAccess(reference: KtNameReferenceExpression): Expression? {
        val property = reference.mainReference.resolveToSymbol() as? KaPropertySymbol ?: return null
        // a getter first; none (an `expect` read of a @JvmField `actual`, see staticMemberAccess) falls through to the field
        if (!readAsField(reference)) singletonGetter(reference, property)?.let { return it }
        if (property.receiverParameter != null) return null
        val holder = property.callableId?.classId?.let { findClass(it) as? KaNamedClassSymbol } ?: return null
        if (holder.classKind != KaClassKind.OBJECT && holder.classKind != KaClassKind.COMPANION_OBJECT) return null
        val name = reference.getReferencedName()
        val objectType = classTypeInfo(holder)?.let { members(it) } ?: return null
        val fieldHolder = if (holder.classKind == KaClassKind.COMPANION_OBJECT)
            holder.classId?.outerClassId?.let { findClass(it) as? KaNamedClassSymbol }?.let { classTypeInfo(it) }?.let { members(it) }
        else objectType
        fieldHolder?.fields()?.firstOrNull { it.name() == name && it.isStatic }?.let { return staticFieldRef(it, fieldHolder) }
        return singletonGetter(reference, property)
    }

    /** Whether [companion] declares a getter for its property [name]; a @JvmField or `const` one has none. */
    private fun KaSession.companionHasGetter(companion: KaNamedClassSymbol, name: String): Boolean =
        classTypeInfo(companion)?.let { members(it) }?.let { resolveAccessor(it, name) } != null

    /** `Object.INSTANCE.getX()` / `Outer.Companion.getX()`: a property of an `object` or companion, read through its getter. */
    private fun KaSession.singletonGetter(reference: KtNameReferenceExpression, property: KaPropertySymbol): Expression? {
        if (property.receiverParameter != null) return null
        val holder = property.callableId?.classId?.let { findClass(it) as? KaNamedClassSymbol } ?: return null
        if (holder.classKind != KaClassKind.OBJECT && holder.classKind != KaClassKind.COMPANION_OBJECT) return null
        val objectType = classTypeInfo(holder)?.let { members(it) } ?: return null
        val getter = resolveAccessor(objectType, reference.getReferencedName()) ?: return null
        return singletonOf(holder)?.let { accessorCall(it, getter) }
    }

    /**
     * Whether a read of the property [reference] names is a read of its FIELD: a `const val` and a @JvmField, whose
     * field is the JVM surface, and a private property, which has no accessor. Any other has a getter, and a read
     * from outside its declaration is a call to it. True when the reference is not a property.
     */
    private fun KaSession.readAsField(reference: KtNameReferenceExpression): Boolean {
        val property = reference.mainReference.resolveToSymbol() as? KaPropertySymbol ?: return true
        return (property as? KaKotlinPropertySymbol)?.isConst == true
            || property.backingFieldSymbol?.annotations?.any { it.classId?.asFqNameString() == "kotlin.jvm.JvmField" } == true
            || property.annotations.any { it.classId?.asFqNameString() == "kotlin.jvm.JvmField" }
            || property.visibility == KaSymbolVisibility.PRIVATE
    }

    /**
     * `recv.extProp` where `extProp` is an extension property: `Facade.getExtProp(recv)`. Source and library
     * alike — a source facade is already built with the getter on it (`PKt.getDoubled/1`), and a library
     * facade grows one in `loadLibraryFacadeForProperty`.
     */
    @OptIn(KaExperimentalApi::class) // resolveSymbol(KtNameReferenceExpression)
    private fun KaSession.extensionPropertyAccess(selector: KtNameReferenceExpression, name: String,
                                                  receiver: Expression, method: MethodInfo,
                                                  locals: Map<String, Variable>): Expression? {
        val property = selector.resolveSymbol() as? KaPropertySymbol ?: return null
        if (property.receiverParameter == null) return null
        val contexts = contextArguments(selector.resolveToCall()?.successfulVariableAccessCall()
            ?.partiallyAppliedSymbol?.contextArguments, method, locals) ?: return null
        val getterArgs = contexts + listOf(receiver)
        val facade = (property.psi as? KtProperty)?.containingKtFile?.let { facadeOf(it) }
            ?: with(typeMapper) { loadLibraryFacadeForProperty(property) } ?: return null
        val beanName = "get" + name.replaceFirstChar { it.uppercaseChar() }
        val jvmName = with(typeMapper) { libraryGetterName(property) }
        // ⛔ BY THE RECEIVER'S ERASURE FIRST: `T.javaClass` and `KClass<T>.java` are both `getJavaClass` on one facade,
        // one argument each, and the argument tiers of resolveCallee cannot tell a type parameter from a KClass --
        // all 16 of detekt's `x.javaClass` bound to the KClass getter once the stdlib carried its JVM names (#15)
        val receiverErasure = mapType(property.receiverParameter!!.returnType, method.typeInfo(), method)
            .erasedForFQN().fullyQualifiedName()
        val callee = getterByReceiver(facade, jvmName, getterArgs.size, receiverErasure)
            ?: resolveCallee(facade, jvmName, getterArgs)
            ?: (if (jvmName != beanName) resolveCallee(facade, beanName, getterArgs) else null)
            ?: resolveCallee(facade, name, getterArgs) // a @JvmName'd getter keeps the property's name
            ?: return null
        return runtime.newMethodCallBuilder()
            .setObject(staticQualifier(facade))
            .setObjectIsImplicit(false).setMethodInfo(callee)
            .setParameterExpressions(getterArgs)
            .setConcreteReturnType(callee.returnType())
            .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
    }

    /**
     * `n.milliseconds` (imported from `Duration.Companion`): an @InlineOnly getter, private in the class file, which
     * kotlinc inlines to `DurationKt.toDuration(n, DurationUnit.MILLISECONDS)` (Exposed's `retryDelay.milliseconds`,
     * `nanoseconds`, maddi#220).
     */
    private fun KaSession.durationOf(property: KaCallableSymbol, receiver: Expression): Expression? {
        val id = property.callableId ?: return null
        if (id.classId?.asFqNameString() != "kotlin.time.Duration.Companion") return null
        val unitName = DURATION_UNITS[id.callableName.asString()] ?: return null
        val receiverClass = (property.receiverParameter?.returnType as? KaClassType)?.classId?.asFqNameString() ?: return null
        val unitType = typeNamed("kotlin.time.DurationUnit") ?: return null
        val unit = unitType.fields().firstOrNull { it.isStatic && it.name() == unitName } ?: return null
        return stdlibStatic("kotlin.time", "toDuration", receiverClass, listOf(receiver, staticFieldRef(unit, unitType)))
    }

    /**
     * `recv.extProp` where `extProp` is a MEMBER extension property -- declared inside a type, so it has a dispatch
     * receiver as well as an extension receiver: detekt's `expression.expressionType` inside `analyze(…) { }` is
     * `$receiver.getExpressionType(expression)` on the JVM, an instance getter of the session with the extension
     * receiver as its argument.
     */
    @OptIn(KaExperimentalApi::class)
    private fun KaSession.memberExtensionPropertyAccess(selector: KtNameReferenceExpression, name: String,
                                                        receiver: Expression, method: MethodInfo,
                                                        locals: Map<String, Variable>): Expression? {
        val access = selector.resolveToCall()?.successfulVariableAccessCall() ?: return null
        if (access.partiallyAppliedSymbol.symbol.receiverParameter == null) return null
        durationOf(access.partiallyAppliedSymbol.symbol, receiver)?.let { return it }
        val dispatch = access.partiallyAppliedSymbol.dispatchReceiver
        val obj = implicitReceiverValue(dispatch, method, locals) ?: return null
        val type = receiverLookupType(dispatch, obj, method) ?: return null
        val getterName = "get" + name.replaceFirstChar { it.uppercaseChar() }
        val callee = resolveCallee(type, getterName, listOf(receiver))
            ?: resolveCallee(type, name, listOf(receiver)) // an `is…` property keeps its name
            ?: return null
        val returnType = callType(selector, callee, method)
        return runtime.newMethodCallBuilder()
            .setObject(obj).setObjectIsImplicit(true).setMethodInfo(callee)
            .setParameterExpressions(listOf(receiver)).setConcreteReturnType(returnType)
            .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
    }

    /**
     * A top-level property of ANOTHER file or of a library, by its bare name (`NL`, ktlint's `INDENT_SIZE_PROPERTY`):
     * read through its facade, as Java reads it -- a `const val` or `@JvmField` as the static field, anything else
     * through the static getter (`CoreKt.getNL()`). Its own file's facade holds the field, and [resolveReference] has
     * already found it there.
     */
    @OptIn(KaExperimentalApi::class)
    private fun KaSession.topLevelPropertyAccess(expression: KtNameReferenceExpression, method: MethodInfo): Expression? {
        val access = expression.resolveToCall()?.successfulVariableAccessCall() ?: return null
        val property = access.partiallyAppliedSymbol.symbol as? KaPropertySymbol ?: return null
        if (property.receiverParameter != null || access.partiallyAppliedSymbol.dispatchReceiver != null) return null
        if (property.callableId?.classId != null) return null // a member, not top-level
        val facade = (property.psi as? KtProperty)?.containingKtFile?.let { facadeOf(it) }
            ?: with(typeMapper) { loadLibraryFacadeForProperty(property) } ?: return null
        val name = expression.getReferencedName()
        val asField = (property as? KaKotlinPropertySymbol)?.let { it.isConst || it.backingFieldSymbol?.annotations
            ?.any { a -> a.classId?.asFqNameString() == "kotlin.jvm.JvmField" } == true } == true
        val field = facade.fields().firstOrNull { it.name() == name && it.isStatic }
        if (asField && field != null) return staticFieldRef(field, facade)
        val getterName = if (name.startsWith("is") && name.getOrNull(2)?.isUpperCase() == true) name
                         else "get" + name.replaceFirstChar { it.uppercaseChar() }
        // a library getter carries its JVM name (@get:JvmName), the one the facade was built with (#15)
        val jvmName = with(typeMapper) { libraryGetterName(property) }
        val getter = listOf(jvmName, getterName).firstNotNullOfOrNull { n ->
            members(facade).methods().firstOrNull { it.isStatic && it.name() == n && it.parameters().isEmpty() } }
            ?: return field?.let { staticFieldRef(it, facade) }
        return runtime.newMethodCallBuilder()
            .setObject(staticQualifier(facade))
            .setObjectIsImplicit(false).setMethodInfo(getter).setParameterExpressions(listOf())
            .setConcreteReturnType(getter.returnType()).setTypeArguments(listOf()).setSource(runtime.noSource()).build()
    }

    /** The file facade TypeInfo for a source file, as `extensionFacade` computes it for a function. */
    private fun facadeOf(ktFile: KtFile): TypeInfo? {
        val pkg = ktFile.packageFqName
        val fqn = (if (pkg.isRoot) "" else pkg.asString() + ".") + facadeSimpleName(ktFile)
        return infoByFqn.getType(fqn, sourceSet)
    }

    /** [type], with its members if it is a class-file shell the Java front end has not completed yet. */
    private fun members(type: TypeInfo): TypeInfo = typeMapper.withMembers(type)

    /**
     * Whether a getter call takes the USE-SITE type [useSite] rather than the getter's declared return type: when that
     * is a type parameter (`lazy.value`, a `T`), or a parameterized type of the same class (`m.values`, declared
     * `Collection<V>`). With the declared `Collection<V>`, the call's elements were not the map's `U` values, and a
     * modification through them did not reach the map: `for (u in units.values) u.save()` left `units` unmodified,
     * as Java's `units.values()` does not (fernflower's StructContext.saveContext, maddi-mod#145).
     */
    private fun useSiteReturnType(getter: MethodInfo, useSite: ParameterizedType): Boolean {
        val declared = getter.returnType()
        return declared.typeParameter() != null
            || declared.parameters().isNotEmpty() && useSite.typeInfo() != null && useSite.typeInfo() == declared.typeInfo()
            && useSite.arrays() == declared.arrays()
    }

    /** A no-arg getter call `receiver.getter()` (the desugaring of a property idiom). */
    private fun accessorCall(receiver: Expression, getter: MethodInfo, concrete: ParameterizedType? = null): Expression =
        runtime.newMethodCallBuilder().setObject(receiver).setObjectIsImplicit(false).setMethodInfo(getter)
            .setParameterExpressions(listOf()).setConcreteReturnType(concrete ?: getter.returnType()).setTypeArguments(listOf())
            .setSource(runtime.noSource()).build()

    /**
     * A member of a Kotlin primitive, as the Java a human writes for it -- and as kotlinc compiles it, measured with
     * javap on 2.4.0, except where noted: `i.toString()` is `String.valueOf(i)`, `b.not()` is `!b`, `i.toLong()` a
     * primitive conversion (`i2l`), `i.hashCode()` `Integer.hashCode(i)`, `i.compareTo(j)` `Integer.compare(i, j)`
     * (kotlinc: `Intrinsics.compare`), `i.equals(j)` `i == j` (kotlinc boxes both), `i.inv()` `~i`, and `i.plus(j)` `i + j`.
     * Overloads are chosen by the EXACT parameter type, so that no widening can pick `valueOf(char[])`; a shape not
     * listed here, or a mixed-type one (`i.compareTo(l)`), returns null and keeps its placeholder.
     */
    private fun KaSession.primitiveMember(name: String, receiver: Expression, arguments: List<Expression>,
                                          call: KtCallExpression, method: MethodInfo, memberOfPrimitive: Boolean): Expression? {
        // a BOXED receiver is the primitive when the callee is the primitive class's own MEMBER: `oldValue?.plus(1)`,
        // `x?.not()` -- a safe call types its receiver `Integer`/`Boolean`, and Kotlin calls a member of `Int` only on
        // a value that is not null. ⛔ Not for an extension on `Any?`: `i.toString()` on an `Int?` is
        // `String.valueOf(Object)` and prints "null"; unboxed, it would throw
        val written = receiver.parameterizedType()
        val type = if (memberOfPrimitive && written.isBoxedExcludingVoid && written.arrays() == 0)
            written.typeInfo()?.let { runtime.unboxed(it).asParameterizedType() } ?: written else written
        if (!type.isPrimitiveExcludingVoid || type.arrays() > 0) return null
        val primitive = type.typeInfo() ?: return null
        val resultType = call.expressionType?.let { mapType(it, method.typeInfo()) }
        val argument = arguments.singleOrNull()
        val sameType = argument != null && argument.parameterizedType() == type
        fun static(owner: TypeInfo, methodName: String, args: List<Expression>): Expression? {
            val callee = members(owner).methods().firstOrNull { m ->
                m.isStatic && m.name() == methodName && m.parameters().size == args.size &&
                    // the receiver as the primitive it is taken for (an `Int?` smart-cast is a boxed Integer to the
                    // CST); any other argument, a cast say, by its own type
                    m.parameters().zip(args).all { (p, a) -> p.parameterizedType() == (if (a === receiver) type else a.parameterizedType()) }
            } ?: return null
            return runtime.newMethodCallBuilder()
                .setObject(staticQualifier(owner))
                .setObjectIsImplicit(false).setMethodInfo(callee).setParameterExpressions(args)
                .setConcreteReturnType(callee.returnType()).setTypeArguments(listOf()).setSource(runtime.noSource()).build()
        }
        fun binary(operator: MethodInfo, precedence: io.codelaser.maddi.cst.api.expression.Precedence): Expression =
            runtime.newBinaryOperatorBuilder().setLhs(receiver).setRhs(argument).setOperator(operator)
                .setPrecedence(precedence).setParameterizedType(resultType ?: operator.returnType())
                .setSource(runtime.noSource()).build()
        return when {
            arguments.isEmpty() && name == "toString" -> static(runtime.stringTypeInfo(), "valueOf", listOf(receiver))
                // Java has no valueOf(byte)/valueOf(short): kotlinc passes the value as the int it already is
                ?: if (primitive.isByte || primitive.isShort) static(runtime.stringTypeInfo(), "valueOf",
                    listOf(runtime.newCast(receiver, runtime.intParameterizedType()))) else null
            arguments.isEmpty() && name == "not" && type.isBooleanOrBoxedBoolean -> logicalNot(receiver)
            arguments.isEmpty() && name == "inv" -> runtime.newUnaryOperator(listOf(), runtime.noSource(),
                runtime.bitWiseNotOperatorInt(), receiver, runtime.precedenceUnary())
            arguments.isEmpty() && name == "hashCode" -> static(runtime.boxed(primitive), "hashCode", listOf(receiver))
            arguments.isEmpty() && name in PRIMITIVE_CONVERSIONS && resultType?.isPrimitiveExcludingVoid == true ->
                if (resultType == type) receiver else runtime.newCast(receiver, resultType)
            sameType && name == "compareTo" -> static(runtime.boxed(primitive), "compare", listOf(receiver, argument!!))
            sameType && name == "equals" -> binary(runtime.equalsOperatorInt(), runtime.precedenceEquality())
            // `i.equals(x)`, x an `Int?` or an `Any?`: equality of the boxed values, on a receiver that is not null
            argument != null && memberOfPrimitive && name == "equals" ->
                staticCallOn("java.util.Objects", "equals", listOf(receiver, argument))
            argument != null && type.isNumeric && argument.isNumeric -> when (name) {
                "plus" -> binary(runtime.plusOperatorInt(), runtime.precedenceAdditive())
                "minus" -> binary(runtime.minusOperatorInt(), runtime.precedenceAdditive())
                "times" -> binary(runtime.multiplyOperatorInt(), runtime.precedenceMultiplicative())
                "div" -> binary(runtime.divideOperatorInt(), runtime.precedenceMultiplicative())
                "rem" -> binary(runtime.remainderOperatorInt(), runtime.precedenceMultiplicative())
                else -> null
            }
            else -> null
        }
    }

    /**
     * `arrayOf(a, b)` / `intArrayOf(1, 2)` as `new T[]{a, b}`: an array-creation constructor with one empty dimension
     * and an initializer, the shape the Java front end gives `new String[]{"a", "b"}`. Only for `kotlin.arrayOf` and
     * the primitive `…ArrayOf` builders, and not with a spread argument (`arrayOf(*xs)` copies an array).
     */
    private fun KaSession.arrayLiteral(call: KtCallExpression, calleeSymbol: KaNamedFunctionSymbol?,
                                       arguments: List<Expression>, method: MethodInfo): Expression? {
        val id = calleeSymbol?.callableId ?: return null
        if (id.packageName.asString() != "kotlin" || id.className != null) return null
        val arrayType = call.expressionType?.let { mapType(it, method.typeInfo()) }?.takeIf { it.arrays() > 0 } ?: return null
        // `arrayOfNulls<T>(n)` is `new T[n]`
        if (id.callableName.asString() == "arrayOfNulls" && arguments.size == 1) {
            return runtime.newConstructorCallBuilder().setSource(runtime.noSource())
                .setConstructor(arrayCreationConstructor(arrayType)).setConcreteReturnType(arrayType)
                .setDiamond(runtime.diamondNo()).setParameterExpressions(arguments).build()
        }
        if (id.callableName.asString() !in ARRAY_LITERALS || call.valueArguments.any { it.getSpreadElement() != null }) return null
        val initializer = runtime.newArrayInitializerBuilder().setSource(runtime.noSource())
            .setCommonType(arrayType.copyWithArrays(arrayType.arrays() - 1)).setExpressions(arguments).build()
        return runtime.newConstructorCallBuilder()
            .setSource(runtime.noSource())
            .setConstructor(arrayCreationConstructor(arrayType))
            .setConcreteReturnType(arrayType)
            .setDiamond(runtime.diamondNo())
            .setParameterExpressions(listOf(runtime.newEmptyExpression()))
            .setArrayInitializer(initializer)
            .build()
    }

    /**
     * The Java class literal `X.class` for a Kotlin `X::class` -- null for a reified type parameter (`T::class` in an
     * inline function), which has no Java spelling: kotlinc substitutes the argument at each inlined call site.
     */
    /**
     * `x::class` on a VALUE (a bound class reference: `entity::class`, `this::class`) is the class of the object, `x.getClass()`,
     * which kotlinc wraps in `Reflection.getOrCreateKotlinClass` (Exposed's References and executables, maddi#220).
     */
    private fun KaSession.boundClass(expression: KtClassLiteralExpression, method: MethodInfo,
                                     locals: Map<String, Variable>): Expression? {
        val receiver = expression.receiverExpression ?: return null
        val isValue = receiver is KtThisExpression
            || (receiver as? KtNameReferenceExpression)?.mainReference?.resolveToSymbol() is KaVariableSymbol
        if (!isValue) return null
        val value = convertExpression(receiver, method, locals)
        // a value typed by a type parameter (`entity::class` for `entity: SRC`) has no type to look getClass() up
        // on: it is java.lang.Object's, whatever the value
        if (value.parameterizedType().typeInfo() == null || value.parameterizedType().typeParameter() != null) {
            val getClass = members(runtime.objectTypeInfo()).methods()
                .firstOrNull { it.name() == "getClass" && it.parameters().isEmpty() } ?: return null
            return runtime.newMethodCallBuilder().setObject(value).setObjectIsImplicit(false).setMethodInfo(getClass)
                .setParameterExpressions(listOf()).setConcreteReturnType(getClass.returnType()).setTypeArguments(listOf())
                .setSource(runtime.noSource()).build()
        }
        return instanceCall(value, "getClass", listOf())
    }

    private fun KaSession.javaClassLiteral(expression: KtClassLiteralExpression, method: MethodInfo): Expression? {
        val kClass = expression.expressionType as? KaClassType ?: return null
        val classified = kClass.typeArguments.singleOrNull()?.type ?: return null
        // `T::class` on a REIFIED type parameter: the inline function's own compiled body loads the erasure's class
        // (after a reifiedOperationMarker); every call site gets its own copy with the real type, which we do not
        // model. Exposed's `resolveColumnType(T::class)`, `enumSetOf<T>()`: 19 placeholders.
        if (classified is KaTypeParameterType && !classified.symbol.isReified) return null
        val erasure = (classified as? KaTypeParameterType)?.let { it.symbol.upperBounds.firstOrNull() ?: builtinTypes.any }
        val type = mapType(erasure ?: classified, method.typeInfo()).let { if (erasure != null) it.erasedForFQN() else it }
            .takeIf { it.typeInfo() != null } ?: return null
        return runtime.newClassExpressionBuilder(type).setSource(runtime.noSource()).build()
    }

    /**
     * A Kotlin `X::class` (a `KClass`): `Reflection.getOrCreateKotlinClass(X.class)`, the stdlib call kotlinc emits.
     * Null when the stdlib's `kotlin.jvm.internal.Reflection` is not on the class path.
     */
    private fun KaSession.kotlinClassLiteral(expression: KtClassLiteralExpression, method: MethodInfo,
                                             locals: Map<String, Variable> = mapOf()): Expression? {
        val classLiteral = boundClass(expression, method, locals) ?: javaClassLiteral(expression, method) ?: return null
        val reflection = (findClass(REFLECTION) as? KaNamedClassSymbol)?.let { classTypeInfo(it) }?.let { members(it) }
            ?: return null
        val callee = reflection.methods().firstOrNull {
            it.isStatic && it.name() == "getOrCreateKotlinClass" && it.parameters().size == 1
        } ?: return null
        return runtime.newMethodCallBuilder()
            .setObject(staticQualifier(reflection))
            .setObjectIsImplicit(false).setMethodInfo(callee).setParameterExpressions(listOf(classLiteral))
            .setConcreteReturnType(callType(expression, callee, method))
            .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
    }

    /** `!e` as a boolean UnaryOperator. */
    private fun logicalNot(e: Expression): Expression =
        runtime.newUnaryOperator(listOf(), runtime.noSource(), runtime.logicalNotOperatorBool(), e, runtime.precedenceUnary())

    private fun resolveCallee(type: TypeInfo, name: String, arguments: List<Expression>,
                             returnTypeFqn: String? = null): MethodInfo? {
        val all = mutableListOf<MethodInfo>()
        // Kotlin's `String.get(i)` (and `s[i]`) is `charAt(i)` on the JVM, so that is tried FIRST. ⚠ Not only as a
        // fallback: depending on where java.lang.String was built it may carry kotlin.String's `get(int)`, which the
        // class file does not have (a String built from K2 has `get` and no `charAt`, whence the second lookup).
        renamed?.takeIf { it.first == name }?.let { collectMethods(type, it.second, arguments.size, mutableSetOf(), all) }
        val jvmName = if (name == "get" && arguments.size == 1 && type == runtime.stringTypeInfo()) "charAt" else name
        if (all.isEmpty()) collectMethods(type, jvmName, arguments.size, mutableSetOf(), all)
        if (all.isEmpty() && jvmName != name) collectMethods(type, name, arguments.size, mutableSetOf(), all)
        // Kotlin's `MutableList.removeAt(i)` is `java.util.List.remove(int)`; the argument's type picks that overload
        if (all.isEmpty() && name == "removeAt" && arguments.size == 1) collectMethods(type, "remove", 1, mutableSetOf(), all)
        // Kotlin's `Number.toLong()` is `java.lang.Number.longValue()` on the JVM, on a `Number` or any subclass of it
        // (`(x as? Number)?.toLong()`, `is Number -> value.toInt()`: Exposed, 17 placeholders)
        if (all.isEmpty() && arguments.isEmpty()) NUMBER_CONVERSIONS[name]?.let { collectMethods(type, it, 0, mutableSetOf(), all) }
        // a function that takes or returns an inline (value) class is MANGLED in the class file: `Duration.parse(s)` is
        // `Duration.Companion.parse-UwyO8pc(String)` there. A type K2 builds keeps the Kotlin name; one loaded from
        // bytecode (a Kotlin-only project's stdlib) has only the mangled one (Exposed's DurationColumnType)
        if (all.isEmpty() && !name.contains('-')) collectMethods(type, name, arguments.size, mutableSetOf(), all, mangled = true)
        if (all.size <= 1) return all.firstOrNull()
        // an overload kotlinc adds (KotlinScan.overloadMethods) is Java's to call: a Kotlin call binds to a declaration
        // of the same type. (Not to an inherited one: a data class's synthesized `equals` is the callee, not Object's.)
        all.removeIf { m -> m.isSynthetic && all.any { !it.isSynthetic && it.typeInfo() === m.typeInfo() } }
        if (all.size == 1) return all.first()
        // overloads that share erased params but differ by return type (Kotlin inline numeric specializations,
        // e.g. maxOf((T)->Double):Double vs :Float vs :R): pick the one whose erased return type matches the
        // resolved declaration, else of the resolved call (`minOrNull()` on a List<String> is a String, but no overload
        // returns one: the generic one returns a Comparable). Then disambiguate any remainder by argument type.
        val resolved = resolvedParameters?.takeIf { name in it.names }
        val candidates = resolved?.let { d -> all.filter { erasure(it.returnType()) == d.returnType }.ifEmpty { null } }
            ?: returnTypeFqn?.let { rt -> all.filter { it.returnType().erasedForFQN().fullyQualifiedName() == rt }.ifEmpty { null } }
            ?: all
        if (candidates.size == 1) return candidates.first()
        // the overload K2 resolved: its value parameters, in order, inside the candidate's (which may add a receiver
        // before them and a Continuation after them)
        resolved?.let { d ->
            fun List<MethodInfo>.having(wanted: List<String>) = filter { c ->
                val have = c.parameters().map { erasure(it.parameterizedType()) }
                (0..have.size - wanted.size).any { o -> have.subList(o, o + wanted.size) == wanted }
            }
            val byParameters = candidates.having(d.parameters)
            byParameters.singleOrNull()?.let { return it }
            // `IntArray.maxOf { }` beside `Array<T>.maxOf { }`: only the receiver, a parameter of the static, differs
            d.receiver?.let { r -> byParameters.having(listOf(r) + d.parameters).singleOrNull()?.let { return it } }
        }
        val argTypes = arguments.map { it.parameterizedType() }
        // indexed by ARGUMENT, not by parameter: a varargs candidate has fewer parameters than the call has
        // arguments, and `typeOfParameterHandleVarargs` is what answers "what type does argument i go to".
        fun matches(predicate: (ParameterizedType, ParameterizedType) -> Boolean) = candidates.firstOrNull { c ->
            argTypes.withIndex().all { (i, a) -> predicate(c.typeOfParameterHandleVarargs(i), a) }
        }
        return matches { p, a -> p == a }
            ?: matches { p, a -> p.typeInfo() != null && p.typeInfo() == a.typeInfo() }
            // ⛔ RULE OUT THE IMPOSSIBLE, before the guess. Measured: `s.replace("a", "b")` bound to
            // `java.lang.String.replace(char, char)` — two String literals against two chars — because the
            // first two tiers want an exact type and the fallback took whichever overload came first.
            // ⚠ Assignability is NOT the test here, deliberately: `isAssignableFrom(CharSequence, String)`
            // is FALSE in this front end, because the predefined `java.lang.String` is bootstrapped without
            // its hierarchy — so an assignability tier rejects the right overload along with the wrong one
            // (measured: it left `replace(char,char)` in place). What can be proven without a hierarchy is
            // the other direction: a reference argument can never reach a primitive parameter unless it is
            // that primitive's box.
            ?: matches { p, a -> !cannotBePassed(p, a) }
            // ⚠ Still a guess, and now a COUNTED one. A wrong callee is worse than a placeholder: no walk
            // over the CST can find it afterwards, because a resolved call looks the same either way.
            ?: candidates.first().also { ++ambiguousBindings }
    }

    /**
     * Whether argument type [a] provably cannot reach parameter type [p]. Conservative on purpose: it says
     * true only for the case no type hierarchy is needed to decide — a reference where a primitive is
     * required, its own box excepted (Kotlin unboxes `Int` into `int`, and never `String` into `char`).
     * Everything else is "cannot prove", which leaves the later tiers exactly as they were.
     */
    private fun cannotBePassed(p: ParameterizedType, a: ParameterizedType): Boolean {
        if (!p.isPrimitiveExcludingVoid || p.arrays() > 0) return false
        if (a.isPrimitiveExcludingVoid && a.arrays() == 0) return false // primitive->primitive: widening, not here
        val argumentType = a.typeInfo() ?: return false // unknown argument type proves nothing
        val boxOfParameter = p.typeInfo()?.let { runtime.boxed(it) } ?: return false
        return argumentType != boxOfParameter
    }

    /** The erased-FQN of a call's resolved result type, used to disambiguate return-type overloads. */
    private fun KaSession.callReturnFqn(call: KtCallExpression, method: MethodInfo): String? =
        call.expressionType?.let { mapReturnType(it, method.typeInfo(), method).erasedForFQN().fullyQualifiedName() }

    /**
     * The [TypeInfo] on which to resolve a member of [expr]'s value. Normally that is the expression's
     * own type; for a type-parameter type `T : Comparable<T>` we fall back to the first upper bound that
     * has a [TypeInfo] (so `a > b`, `a in c`, `a == b` on a bounded `T` resolve against the bound).
     */
    private fun KaSession.receiverTypeInfo(expr: KtExpression?, method: MethodInfo): TypeInfo? {
        val pt = expr?.expressionType?.let { mapType(it, method.typeInfo(), method) } ?: return null
        return pt.typeInfo()
            ?: pt.typeParameter()?.typeBounds()?.firstNotNullOfOrNull { it.typeInfo() }
    }

    /**
     * A call's arguments in the callee's parameter order. When the call omits one, [defaults] is the callee's
     * `$default` synthetic, the method the call binds to: it takes the omitted argument's zero value, a bit mask of
     * the omitted parameters (`$mask`), and for a constructor a `null` marker, and evaluates each omitted default in
     * the callee's scope, as kotlinc compiles it (see KotlinScan.defaultsMethod).
     */
    internal class Arguments(val expressions: List<Expression>, val defaults: MethodInfo?)

    /**
     * [call]'s arguments for [callee]: positional arguments fill the leading parameters, named arguments fill by
     * name, a trailing lambda the last parameter. Null when a parameter is filled neither by an argument nor by a
     * default, or when the declaration with the defaults has no `$default` in this project (a library function):
     * the caller falls back to the written arguments.
     */
    internal fun KaSession.callArguments(call: KtCallElement?, callee: KaFunctionSymbol, method: MethodInfo,
                                         locals: Map<String, Variable>): Arguments? {
        // a null [call] writes no argument at all: an enum entry without parentheses (`P` in `enum class G(a: Int = 7)`)
        val written = call?.valueArguments ?: emptyList()
        val lambda = written.lastOrNull()?.takeIf { it is KtLambdaArgument }
        val positional = written.filter { it.getArgumentName() == null && it !== lambda }
        val byName = written.mapNotNull { va ->
            va.getArgumentName()?.asName?.asString()?.let { it to va }
        }.toMap()
        val parameters = callee.valueParameters
        val declaring = declaringDefaults(callee)
        val masks = IntArray((parameters.size + 31) / 32)
        // a VARARG parameter takes every positional argument from its index on (Kotlin passes a parameter after it
        // by name, or as the trailing lambda), or one named spread `p = *arr`
        val varargIndex = parameters.indexOfFirst { it.isVararg }
        val defaultsMethod = defaultsOf(declaring?.psi) ?: generatedCopyDefaults(callee)
        val bound: List<List<Expression>> = parameters.mapIndexed { i, p ->
            if (i == varargIndex) {
                val named = byName[p.name.asString()]
                val items = named?.let { listOf(it) } ?: positional.drop(i)
                val converted = items.map { a -> a.getArgumentExpression()?.let { convertExpression(it, method, locals) } ?: return null }
                // a vararg's K2 returnType is the ELEMENT type (`vararg xs: IntArray` is an int[][])
                val element = mapType(p.returnType, method.typeInfo(), method)
                // `*arr`, or a NAMED argument of the array type (`lead(parts = arr)`): the array itself
                val spread = items.singleOrNull()?.getSpreadElement() != null
                    || (named != null && converted.single().parameterizedType().arrays() > element.arrays())
                // ⚠ loose, Java-style, when the vararg is the JVM signature's last parameter (as every vararg call
                // is written elsewhere); an ARRAY, as kotlinc passes it, where the JVM parameter is a plain array:
                // a parameter follows it, or the call binds `$default`, whose masks follow it
                val packed = !spread && (i != parameters.lastIndex || defaultsMethod != null)
                return@mapIndexed if (!packed) converted else {
                    val arrayType = element.copyWithArrays(element.arrays() + 1)
                    val initializer = runtime.newArrayInitializerBuilder().setSource(runtime.noSource())
                        .setCommonType(arrayType.copyWithArrays(arrayType.arrays() - 1)).setExpressions(converted).build()
                    listOf(runtime.newConstructorCallBuilder().setSource(runtime.noSource())
                        .setConstructor(arrayCreationConstructor(arrayType)).setConcreteReturnType(arrayType)
                        .setDiamond(runtime.diamondNo()).setParameterExpressions(listOf(runtime.newEmptyExpression()))
                        .setArrayInitializer(initializer).build())
                }
            }
            val argument = when {
                (varargIndex < 0 || i < varargIndex) && i < positional.size -> positional[i]
                p.name.asString() in byName -> byName[p.name.asString()]
                i == parameters.lastIndex && lambda != null -> lambda
                else -> null
            }
            if (argument != null) {
                listOf(argument.getArgumentExpression()?.let { convertExpression(it, method, locals) } ?: return null)
            } else {
                // ⛔ The test used to be "the DECLARATION's PSI has a default", which is null for every
                // library function — so `x.joinToString(",")` (7 JVM parameters, 1 written) found no
                // 2-parameter method and became a placeholder. K2 knows a library parameter is optional
                // without any PSI, and that is the question being asked here.
                if (!p.hasDefaultValue
                    && (declaring?.valueParameters?.get(i)?.psi as? KtParameter)?.defaultValue == null) return null
                // a LOCAL function has no `$default` (it is a function value, convertLocalFunction): an omitted
                // argument whose default is a constant is that constant, which is what the call evaluates
                ((declaring?.psi as? KtNamedFunction)?.takeIf { it.isLocal }
                    ?.let { (declaring.valueParameters[i].psi as? KtParameter)?.defaultValue as? KtConstantExpression })
                    ?.let { return@mapIndexed listOf(convertExpression(it, method, locals)) }
                masks[i / 32] = masks[i / 32] or (1 shl (i % 32))
                listOf(runtime.nullValue(mapType(p.returnType, method.typeInfo(), method)))
            }
        }
        val expressions = bound.flatten()
        val continuation = continuationArguments(callee, method, locals)
        if (masks.all { it == 0 }) return Arguments(expressions + continuation, null)
        val defaults = defaultsMethod
            // ⭐ A LIBRARY callee has no `$default` in this parse, and synthesizing one would be the wrong
            // trade: the AAPI's annotations are keyed to the REAL signature (`joinToString(Iterable,
            // CharSequence, …)`), so binding that method with the omitted parameters filled by their zero
            // value keeps every contract reachable. The mask is dropped with it — it is an argument of
            // `$default`, and there is no `$default` here.
            ?: return Arguments(expressions + continuation, null)
        val marker = if (callee is KaConstructorSymbol) listOf(runtime.nullConstant()) else listOf()
        return Arguments(expressions + continuation + masks.map { runtime.newInt(it) } + marker, defaults)
    }

    /**
     * The continuation a call to a `suspend` [callee] passes as its last argument, as kotlinc compiles it: the
     * caller's own -- a suspend lambda's `$completion` (in [locals]), else the enclosing suspend function's
     * `$completion` parameter (a non-suspend lambda inlined into it, `forEach { suspendCall() }`, reads that one too).
     * `null` where neither exists: the call is then in a context K2 accepted and this model has no continuation for.
     */
    internal fun continuationArguments(callee: KaFunctionSymbol?, method: MethodInfo,
                                       locals: Map<String, Variable>): List<Expression> {
        if ((callee as? KaNamedFunctionSymbol)?.isSuspend != true) return listOf()
        val continuation = locals["\$completion"] ?: method.parameters().lastOrNull { it.name() == "\$completion" }
        return listOf(continuation?.let { variableExpression(it) } ?: runtime.nullConstant())
    }

    /**
     * The declaration whose default values a call to [symbol] uses: its own, or those of the member it overrides (an
     * override cannot declare defaults of its own). Null for a library declaration: its defaults are not source.
     */
    /**
     * The `copy$default` of a data class's generated `copy` (#81); its parameters default to the properties. Looked
     * up by the CLASS symbol's PSI, the key KotlinScan registered it under (the callee's own `psi` is not reliably
     * that element).
     */
    private fun KaSession.generatedCopyDefaults(callee: KaFunctionSymbol): MethodInfo? {
        if (callee !is KaNamedFunctionSymbol || callee.name.asString() != "copy") return null
        val dataClass = callee.callableId?.classId?.let { findClass(it) } as? KaNamedClassSymbol ?: return null
        return if (dataClass.isData) copyDefaultsOf(dataClass.psi) else null
    }

    private fun KaSession.declaringDefaults(symbol: KaFunctionSymbol): KaFunctionSymbol? =
        (sequenceOf(symbol) + symbol.allOverriddenSymbols.filterIsInstance<KaFunctionSymbol>())
            .firstOrNull { s -> s.valueParameters.any { (it.psi as? KtParameter)?.defaultValue != null } }

    /** Collect every method named [name] with [arity] parameters on [type] and its supertypes. */
    /**
     * `::f`, `this::f`, `Type::f`, `::Type` — a Kotlin callable reference is Java's method reference, and the CST
     * has one. Two fields carry the meaning, and both come straight from K2: `methodInfo()`, and whether
     * `scope()` yields a links primary — which IS the bound/unbound distinction the link engine reads
     * (`ExpressionVisitor.methodReference`: a TypeExpression has no primary and its receiver is treated as
     * internal; a value expression has one and its modifications reach the caller).
     *
     * ⚠ `expression.expressionType` is `kotlin.reflect.KFunction1`, a compiler-synthesized type with no class file.
     * It is recorded in its JVM shape, `Function1<A, R>` ([KotlinTypeMapper.reflectFunctionType], #92): as a class
     * type it degraded to `KFunction<A, R>`, not a functional interface, and the engine, which types the synthetic
     * functional-interface variable with it, took the reference off the functional-interface path Java's `sb::append`
     * takes. A property reference's `KProperty1` is a class type and keeps its mapping.
     *
     * A PROPERTY reference (`Q::i`, `String::length`) is its getter — see [propertyReference].
     */
    private fun KaSession.convertCallableReference(expression: KtCallableReferenceExpression, method: MethodInfo,
                                                   locals: Map<String, Variable>): Expression {
        val symbol = expression.callableReference.mainReference.resolveToSymbol()
        val functionalType = expression.expressionType?.let { mapType(it, method.typeInfo()) }
            ?: runtime.objectParameterizedType()

        // `::Foo` — the scope is the type, the callee its constructor, and the engine has a dedicated arm for it
        // (a constructor reference's SAM returns the new object).
        if (symbol is KaConstructorSymbol) {
            // ...also through a typealias: `::LinkedHashSet` is kotlin.collections.LinkedHashSet, an alias of
            // java.util.LinkedHashSet (retrofit's `getOrPut(serviceType, ::LinkedHashSet)`, maddi#220)
            val owner = (symbol.containingDeclaration as? KaNamedClassSymbol
                    ?: ((symbol.containingDeclaration as? KaTypeAliasSymbol)?.expandedType as? KaClassType)?.symbol as? KaNamedClassSymbol
                    ?: symbol.containingClassId?.let { findClass(it) as? KaNamedClassSymbol })
                ?.let { classTypeInfo(it) }
                ?: return placeholder("k2-callable-ref-constructor-owner", expression)
            val ctor = constructorOf(symbol, members(owner), method)
                ?: members(owner).constructors().firstOrNull { it.parameters().size == symbol.valueParameters.size }
                ?: return placeholder("k2-callable-ref-constructor", expression)
            return methodReference(staticQualifier(owner),
                ctor, functionalType, expression)
        }
        if (symbol is KaPropertySymbol) return propertyReference(symbol, expression, functionalType, method, locals)
        val fn = symbol as? KaNamedFunctionSymbol
            ?: return placeholder("k2-callable-ref-unsupported", expression)
        // a local function (`fun f() { fun g() {}; ::g }`) is not modelled by this front end at all
        // a local function is a local variable holding its function object (convertLocalFunction): `::g` is that value
        if ((fn.psi as? KtNamedFunction)?.isLocal == true) {
            return locals[fn.name.asString()]?.let { variableExpression(it) }
                ?: placeholder("k2-callable-ref-local-function", expression)
        }
        if (fn.receiverParameter != null) return extensionReference(fn, expression, functionalType, method, locals)

        val receiver = expression.receiverExpression
        // (scope expression, the type to resolve the callee on)
        val scopeAndOwner: Pair<Expression, TypeInfo>? = when {
            // `::f` with no receiver: a top-level function lives on the file facade (a type), a member of the
            // enclosing class is implicitly `this` (a value). The difference is exactly bound vs unbound.
            receiver == null -> {
                if ((fn.psi as? KtNamedFunction)?.containingClassOrObject == null) {
                    val facade = extensionFacade(fn) ?: with(typeMapper) { loadLibraryFacadeFor(fn) }
                    facade?.let { staticQualifier(it) to it }
                } else implicitReferenceScope(expression, method, locals) ?: method.typeInfo().let { self(method) to it }
            }
            // `this::m`: whichever `this` it names -- inside `Server().apply { … }` the lambda's receiver, not the class
            receiver is KtThisExpression -> convertExpression(receiver, method, locals).let { value ->
                value to (value.parameterizedType().typeInfo() ?: method.typeInfo()) }
            else -> explicitReceiverScope(receiver, method, locals)
        }
        val (scope, owner) = scopeAndOwner ?: return placeholder("k2-callable-ref-scope", expression)
        primitiveMemberReference(fn, owner, functionalType, expression)?.let { return it }
        val callee = resolveCalleeByArity(owner, fn.name.asString(), fn.valueParameters.size, declaredReturnErasure(fn, method))
            ?: return placeholder("k2-callable-ref-unresolved:${fn.name.asString()}", expression)
        return methodReference(scope, callee, functionalType, expression)
    }

    /**
     * `Int::plus` (unbound, two operands): a primitive's operator member has no JVM method, but the boxed class has its
     * exact static twin, `Integer::sum`; `Int::compareTo` is `Integer::compare` (Exposed's `reduce(Int::plus)`, maddi#220).
     */
    private fun KaSession.primitiveMemberReference(fn: KaNamedFunctionSymbol, owner: TypeInfo, functionalType: ParameterizedType,
                                                   expression: KtCallableReferenceExpression): Expression? {
        val classId = fn.callableId?.classId ?: return null
        if (classId.packageFqName.asString() != "kotlin" || classId.shortClassName.asString() !in KOTLIN_PRIMITIVES) return null
        if (expression.receiverExpression?.let { it is KtNameReferenceExpression &&
                it.mainReference.resolveToSymbol() is KaClassifierSymbol } != true) return null // a BOUND `x::plus`
        val jvmName = when (fn.name.asString()) {
            "plus" -> "sum"
            "compareTo" -> "compare"
            else -> return null
        }
        // the scope of `Int::` may be the primitive `int`, which declares nothing: the statics are on `Integer`
        val boxed = members(if (owner.isPrimitiveExcludingVoid) runtime.boxed(owner) else owner)
        val callee = boxed.methods().firstOrNull { it.isStatic && it.name() == jvmName && it.parameters().size == 2 }
            ?: return null
        return methodReference(staticQualifier(boxed), callee, functionalType, expression)
    }

    /**
     * `::draw` naming a member of an implicit receiver other than the class's own `this`: coil's
     * `fun Image.toBitmap(…) = Canvas(bitmap).apply(::draw)` binds `draw` to the extension's `Image`. K2 names the
     * receiver; the reference is bound to it (`$receiver::draw`), as a written `this::draw` would be.
     */
    private fun KaSession.implicitReferenceScope(expression: KtCallableReferenceExpression, method: MethodInfo,
                                                 locals: Map<String, Variable>): Pair<Expression, TypeInfo>? {
        val dispatch = (expression.callableReference.resolveToCall() ?: expression.resolveToCall())
            ?.singleFunctionCallOrNull()?.partiallyAppliedSymbol?.dispatchReceiver
        if (dispatch != null) {
            val receiver = generateSequence(dispatch) { (it as? KaSmartCastedReceiverValue)?.original }
                .filterIsInstance<KaImplicitReceiverValue>().firstOrNull() ?: return null
            if (receiver.symbol !is KaReceiverParameterSymbol) return null // the class's own `this`: the default path
            val obj = implicitReceiverValue(dispatch, method, locals) ?: return null
            return receiverLookupType(dispatch, obj, method)?.let { obj to it }
        }
        // no resolved call for a reference: the enclosing extension's receiver, when its type declares the member
        val fn = expression.callableReference.mainReference.resolveToSymbol() as? KaNamedFunctionSymbol ?: return null
        val receiverParameter = receiverParam(method) ?: return null
        val type = receiverParameter.parameterizedType().typeInfo() ?: return null
        if (resolveCalleeByArity(type, fn.name.asString(), fn.valueParameters.size) == null) return null
        return variableExpression(receiverParameter) to type
    }

    /**
     * A BOUND extension reference, `::printRule` inside an extension on `YamlNode` or `node::printRule`: no Java method
     * reference binds a static method's first argument, but a lambda does, and it is what kotlinc compiles the bound
     * reference to in effect: `rule -> YamlNodeKt.printRule($receiver, rule)`, over an anonymous `FunctionN` exactly
     * as a local function's value is ([convertLocalFunction]). ⚠ Only for a receiver the lambda may read again at
     * each call: an implicit one K2 names, or an explicit stable reference -- kotlinc evaluates the receiver ONCE, at
     * the reference. And only for a top-level extension (a facade static); a member extension also needs its
     * dispatch receiver, and keeps the placeholder.
     */
    @OptIn(KaExperimentalApi::class)
    private fun KaSession.boundExtensionReference(fn: KaNamedFunctionSymbol, expression: KtCallableReferenceExpression,
                                                  method: MethodInfo, locals: Map<String, Variable>): Expression? {
        val written = expression.receiverExpression
        val receiver = if (written != null) {
            if (!isStableReference(written)) return null
            convertExpression(written, method, locals)
        } else {
            if ((fn.psi as? KtNamedFunction)?.containingClassOrObject != null) return null // a member extension
            // K2 names no receivers for a callable reference the way it does for a call: the innermost implicit
            // receiver in scope whose type the extension accepts -- a receiver lambda's `$receiver`, then the
            // extension function's own
            innermostReceiverOf(fn, method, locals) ?: return null
        }
        val facade = extensionFacade(fn) ?: with(typeMapper) { loadLibraryFacadeFor(fn) } ?: return null
        val enclosingType = method.typeInfo()
        val parameters = fn.valueParameters.map { it.name.asString() to mapType(it.returnType, enclosingType, method) }
        val returnType = mapReturnType(fn.returnType, enclosingType, method)
        val functionN = (findClass(ClassId.fromString("kotlin/jvm/functions/Function${parameters.size}"))
            as? KaNamedClassSymbol)?.let { classTypeInfo(it) } ?: return null
        val boxedReturn = if (returnType == runtime.voidParameterizedType()) runtime.objectParameterizedType()
                          else returnType.ensureBoxed(runtime)
        val functionalType = runtime.newParameterizedType(functionN, parameters.map { it.second.ensureBoxed(runtime) } + boxedReturn)

        val anonymousType = runtime.newAnonymousType(enclosingType, enclosingType.builder().getAndIncrementAnonymousTypes())
        anonymousType.builder().setAccess(runtime.accessPrivate()).setTypeNature(runtime.typeNatureClass())
            .setParentClass(runtime.objectParameterizedType())
        val sam = runtime.newMethod(anonymousType, "invoke", runtime.methodTypeMethod())
        val samBuilder = sam.builder()
        parameters.forEach { (n, t) -> samBuilder.addParameter(n, t) }
        samBuilder.setReturnType(returnType).setAccess(runtime.accessPublic()).setSynthetic(true).commitParameters()
        val arguments = listOf(receiver) + sam.parameters().map { variableExpression(it) }
        val callee = resolveCallee(facade, fn.name.asString(), arguments) ?: return null
        val call = runtime.newMethodCallBuilder()
            .setObject(staticQualifier(facade))
            .setObjectIsImplicit(false).setMethodInfo(callee).setParameterExpressions(arguments)
            .setConcreteReturnType(returnType).setTypeArguments(listOf()).setSource(runtime.noSource()).build()
        val body = runtime.newBlockBuilder().addStatement(indexed(
            if (returnType == runtime.voidParameterizedType()) runtime.newExpressionAsStatement(call)
            else runtime.newReturnStatement(call), "0")).build()
        samBuilder.setMethodBody(normalizeIndices(body)).commit()
        anonymousType.builder().addMethod(sam).addInterfaceImplemented(functionalType).setEnclosingMethod(method)
            .setSingleAbstractMethod(sam).commit()
        return runtime.newLambdaBuilder().setMethodInfo(sam)
            .setOutputVariants(parameters.map { runtime.lambdaOutputVariantEmpty() }).setSource(runtime.noSource()).build()
    }

    /** The innermost `$receiver` in scope (a receiver lambda's, then the function's) that [fn]'s receiver accepts. */
    private fun KaSession.innermostReceiverOf(fn: KaNamedFunctionSymbol, method: MethodInfo,
                                              locals: Map<String, Variable>): Expression? {
        val wanted = fn.receiverParameter?.let { mapType(it.returnType, method.typeInfo(), method) } ?: return null
        return listOfNotNull(locals["\$receiver"], method.parameters().firstOrNull { it.name() == "\$receiver" })
            .firstOrNull { wanted.isAssignableFrom(runtime, it.parameterizedType()) }?.let { variableExpression(it) }
    }

    /**
     * `String::toRegex`, `Q::ext` -- an EXTENSION function referenced through its receiver type is the static method
     * kotlinc compiles it to, on its file facade, with the receiver as parameter 0: `(String) -> Regex` is what a Java
     * author writes `StringsKt::toRegex`. So the scope is the facade TYPE (unbound) and the callee has one parameter
     * more than the Kotlin function declares. Found by the corpus: `String::toRegex` and detekt's own
     * `String::pathGlobToRegex` were 26 of detekt's 34 unresolved references.
     *
     * ⛔ A BOUND extension reference -- `s::ext`, or `::ext` inside a function whose implicit receiver supplies it --
     * binds the facade method's first argument, which no Java method reference can spell; it keeps a named
     * placeholder.
     */
    private fun KaSession.extensionReference(fn: KaNamedFunctionSymbol, expression: KtCallableReferenceExpression,
                                             functionalType: ParameterizedType, method: MethodInfo,
                                             locals: Map<String, Variable>): Expression {
        val receiver = expression.receiverExpression
        val unbound = receiver != null && explicitReceiverScope(receiver, method, locals)?.first is TypeExpression
        if (!unbound) return boundExtensionReference(fn, expression, method, locals)
            ?: placeholder("k2-callable-ref-bound-extension", expression)
        val facade = extensionFacade(fn) ?: with(typeMapper) { loadLibraryFacadeFor(fn) }
            ?: return placeholder("k2-callable-ref-extension-facade", expression)
        val callee = resolveCalleeByArity(facade, fn.name.asString(), fn.valueParameters.size + 1, declaredReturnErasure(fn, method))
            ?: return placeholder("k2-callable-ref-unresolved:${fn.name.asString()}", expression)
        return methodReference(staticQualifier(facade),
            callee, functionalType, expression)
    }

    /**
     * The written receiver of a callable reference, as (scope, the type to resolve the callee on): a TYPE name
     * (`Q::f`, unbound — a [TypeExpression], which the engine reads as having no links-primary) or a VALUE
     * (`q::f`, bound — the value itself, whose modifications reach the caller).
     */
    private fun KaSession.explicitReceiverScope(receiver: KtExpression, method: MethodInfo,
                                                locals: Map<String, Variable>): Pair<Expression, TypeInfo>? {
        // the class a TYPE receiver names, however it is spelled: `Q`, `a.b.Q` (the class is the last selector)
        // or `ArrayList<String>` (a call-shaped node whose callee is the name)
        fun className(e: KtExpression?): KtNameReferenceExpression? = when (e) {
            is KtNameReferenceExpression -> e
            is KtDotQualifiedExpression -> className(e.selectorExpression)
            is KtCallExpression -> e.calleeExpression as? KtNameReferenceExpression
            else -> null
        }
        val asClass = className(receiver)?.mainReference?.resolveToSymbol() as? KaNamedClassSymbol
        return if (asClass != null) classTypeInfo(asClass)?.let {
            staticQualifier(it) to it
        } else {
            val value = convertExpression(receiver, method, locals)
            value.parameterizedType().typeInfo()?.let { value to it }
        }
    }

    /**
     * `Q::i`, `q::i`, `::i`, `String::length`, `Q::ext`, `::top` — a property reference used as a function IS its
     * getter: `Q::i` is `(Q) -> Int`, which a Java author writes `Q::getI`. So it becomes a method reference to the
     * getter the front end already builds for the property (or, for a library property, the JVM accessor K2's
     * property stands for — `String::length` is `length()`), with the same bound/unbound scope rule as a function
     * reference. The getter is found exactly as a property ACCESS finds it (`resolveAccessor`), so `q::i` and
     * `{ q.i }` reach the same method.
     *
     * ⛔ Still a named placeholder: a property with no getter method (`private`, `const`: the front end reads those
     * as the field, and a method reference cannot name a field), a bound extension reference (`s::lastIndex`, which
     * has no Java spelling), and a top-level non-extension LIBRARY property (its facade is built from getters of
     * extension properties only).
     */
    private fun KaSession.propertyReference(property: KaPropertySymbol, expression: KtCallableReferenceExpression,
                                            functionalType: ParameterizedType, method: MethodInfo,
                                            locals: Map<String, Variable>): Expression {
        val name = property.name.asString()
        val getterName = "get" + name.replaceFirstChar { it.uppercaseChar() }
        val receiver = expression.receiverExpression
        val sourceFacade = (property.psi as? KtProperty)?.containingKtFile?.let { facadeOf(it) }

        // an extension property: a static getter on its facade, the receiver its first parameter (`Q::ext` is
        // `PKt::getExt`). Only the unbound form has a Java spelling.
        if (property.receiverParameter != null) {
            val facade = sourceFacade ?: with(typeMapper) { loadLibraryFacadeForProperty(property) }
                ?: return placeholder("k2-callable-ref-property-facade", expression)
            val typeReceiver = receiver != null && explicitReceiverScope(receiver, method, locals)?.first is TypeExpression
            if (!typeReceiver) return placeholder("k2-callable-ref-property-bound-extension", expression)
            val jvmName = with(typeMapper) { libraryGetterName(property) }
            val getter = resolveCalleeByArity(facade, jvmName, 1) ?: resolveCalleeByArity(facade, getterName, 1)
                ?: resolveCalleeByArity(facade, name, 1)
                ?: return placeholder("k2-callable-ref-property-no-getter", expression)
            return methodReference(staticQualifier(facade),
                getter, functionalType, expression)
        }

        val scopeAndOwner: Pair<Expression, TypeInfo>? = when {
            // `::p` with no receiver: a top-level property lives on the file facade, a member is implicitly `this`
            receiver == null -> if (property.callableId?.classId == null) {
                sourceFacade?.let { staticQualifier(it) to it }
            } else method.typeInfo().let { self(method) to it }
            // `this::m`: whichever `this` it names -- inside `Server().apply { … }` the lambda's receiver, not the class
            receiver is KtThisExpression -> convertExpression(receiver, method, locals).let { value ->
                value to (value.parameterizedType().typeInfo() ?: method.typeInfo()) }
            else -> explicitReceiverScope(receiver, method, locals)
        }
        val (scope, owner) = scopeAndOwner ?: return placeholder("k2-callable-ref-scope", expression)
        val getter = resolveAccessor(owner, name)
            ?: return placeholder("k2-callable-ref-property-no-getter", expression)
        return methodReference(scope, getter, functionalType, expression)
    }

    private fun methodReference(scope: Expression, callee: MethodInfo, functionalType: ParameterizedType,
                                expression: KtCallableReferenceExpression): Expression =
        runtime.newMethodReferenceBuilder()
            .setScope(scope)
            .setMethod(callee)
            .setConcreteFunctionalType(functionalType)
            .setConcreteParameterTypes(callee.parameters().map { it.parameterizedType() })
            .setConcreteReturnType(callee.returnType())
            .setSource(source(expression, "-"))
            .build()

    /** A class symbol's TypeInfo: from this compilation if it is ours, else loaded from the classpath. */
    private fun KaSession.classTypeInfo(symbol: KaNamedClassSymbol): TypeInfo? {
        val fqn = symbol.classId?.asFqNameString() ?: return null
        return infoByFqn.getType(fqn, sourceSet) ?: with(typeMapper) { loadLibraryClass(symbol) }
    }

    /**
     * [resolveCallee] disambiguates overloads by ARGUMENT expressions; a callable reference has none, only an
     * arity. Overloads that differ only in parameter types are therefore not distinguishable here; those that differ
     * in return type are, by [returnErasure], the declared one's (`List<String>::minOrNull`).
     */
    private fun resolveCalleeByArity(type: TypeInfo, name: String, arity: Int, returnErasure: String? = null): MethodInfo? {
        val all = mutableListOf<MethodInfo>()
        collectMethods(type, name, arity, mutableSetOf(), all)
        all.removeIf { m -> m.isSynthetic && all.any { !it.isSynthetic && it.typeInfo() === m.typeInfo() } }
        if (all.size > 1 && returnErasure != null && all.any { erasure(it.returnType()) == returnErasure })
            all.removeIf { erasure(it.returnType()) != returnErasure }
        if (all.size > 1) ++ambiguousBindings
        return all.firstOrNull()
    }

    /** The one getter named [name] whose receiver, its last parameter, erases to [receiverErasure]; else null. */
    private fun getterByReceiver(facade: TypeInfo, name: String, arity: Int, receiverErasure: String): MethodInfo? {
        val all = mutableListOf<MethodInfo>()
        collectMethods(facade, name, arity, mutableSetOf(), all)
        if (all.size <= 1) return all.firstOrNull()
        return all.singleOrNull {
            it.parameters().lastOrNull()?.parameterizedType()?.erasedForFQN()?.fullyQualifiedName() == receiverErasure
        }
    }

    private fun collectMethods(type: TypeInfo, name: String, arity: Int, visited: MutableSet<TypeInfo>,
                               acc: MutableList<MethodInfo>, mangled: Boolean = false) {
        if (!visited.add(type)) return
        // ⚠ A varargs callee is matched the way the Java front end represents one: the arguments stay
        // WRITTEN OUT, so a call carries more expressions than the method has parameters (hence
        // MethodInfo.typeOfParameterHandleVarargs). Without this, `listOf("a", "b")` — 2 written against 1
        // array parameter — found nothing and became a placeholder.
        members(type).methods().filterTo(acc) {
            (it.name() == name || mangled && it.name().startsWith("$name-"))
            && (it.parameters().size == arity || (it.isVarargs && arity >= it.parameters().size - 1))
        }
        type.parentClass()?.typeInfo()?.let { collectMethods(it, name, arity, visited, acc, mangled) }
        type.interfacesImplemented().forEach { iface ->
            iface.typeInfo()?.let { collectMethods(it, name, arity, visited, acc, mangled) }
        }
    }

    /**
     * Convert an anonymous `object : Super { … }` expression to a CST [ConstructorCall] of a synthetic
     * anonymous type (the JVM model — like a lambda's type, but with arbitrary members and supertypes).
     * The supertypes are split into a parent class + implemented interfaces; the members become the
     * anonymous type's members. A member function's body captures the enclosing method's [locals] (parameters and
     * locals), as a Java anonymous class's does: before, `child.sup = x` read `child` as an unresolved reference and
     * the modification of the captured parameter was lost (fernflower's NestedClassProcessor, maddi-mod#145).
     */
    private fun KaSession.convertObjectLiteral(expression: KtObjectLiteralExpression, method: MethodInfo,
                                               locals: Map<String, Variable>): Expression =
        preservingHoistedReads { convertObjectLiteralBody(expression, method, locals) }

    private fun KaSession.convertObjectLiteralBody(expression: KtObjectLiteralExpression, method: MethodInfo,
                                                   locals: Map<String, Variable>): Expression {
        val symbol = expression.objectDeclaration.symbol as? KaClassSymbol
        val enclosing = method.typeInfo()
        val anon = runtime.newAnonymousType(enclosing, enclosing.builder().getAndIncrementAnonymousTypes())
        objectLiteralTypes[expression.objectDeclaration] = anon
        val builder = anon.builder()
            .setTypeNature(runtime.typeNatureClass())
            .setAccess(runtime.accessPrivate())
            .setEnclosingMethod(method)

        var parentClass: ParameterizedType? = null
        val interfaces = mutableListOf<ParameterizedType>()
        symbol?.superTypes?.forEach { superType ->
            val pt = mapType(superType, enclosing)
            if (pt.isJavaLangObject) return@forEach
            val kind = (superType as? KaClassType)?.symbol?.let { (it as? KaClassSymbol)?.classKind }
            if (kind == KaClassKind.INTERFACE) interfaces.add(pt) else parentClass = pt
        }
        builder.setParentClass(parentClass ?: runtime.objectParameterizedType())
        interfaces.forEach { builder.addInterfaceImplemented(it) }
        val concreteReturnType = parentClass ?: interfaces.firstOrNull() ?: runtime.objectParameterizedType()

        // as a local class captures ([convertLocalType]): the enclosing method's parameters, which are not in
        // `locals`, and its locals
        val captured = method.parameters().associateBy { it.name() } + locals
        symbol?.declaredMemberScope?.declarations?.filterIsInstance<KaPropertySymbol>()
            ?.forEach { property -> with(memberConverter) { buildAnonProperty(anon, property) } }
        symbol?.declaredMemberScope?.declarations?.filterIsInstance<KaNamedFunctionSymbol>()?.toList()
            ?.let { functions -> with(memberConverter) { buildAnonMethods(anon, functions, captured) } }
        with(memberConverter) { finishAnonMembers(anon, expression.objectDeclaration, captured) }
        builder.commit()

        // `object : Point(6) { … }`: the superclass constructor that runs, with its arguments, as the Java front end
        // records `new Point(6) { … }` (#194); converted as an enum entry's `A(1)` is (CodeLaser/maddi#213). An object
        // that only implements interfaces has no such call.
        val superCall = expression.objectDeclaration.superTypeListEntries.filterIsInstance<KtSuperTypeCallEntry>().firstOrNull()
        val superSymbol = superCall?.resolveToCall()?.singleFunctionCallOrNull()?.symbol as? KaConstructorSymbol
        val superArguments = superCall?.let { call ->
            superSymbol?.let { callArguments(call, it, method, locals) }
                ?: Arguments(call.valueArguments.mapNotNull { va ->
                    va.getArgumentExpression()?.let { e -> convertExpression(e, method, locals) } }, null)
        }
        val superConstructor = superArguments?.let { arguments ->
            arguments.defaults ?: parentClass?.typeInfo()?.let { members(it) }?.let { parent ->
                superSymbol?.let { constructorOf(it, parent, method) }
                    ?: parent.constructors().firstOrNull { !it.isSynthetic && it.parameters().size == arguments.expressions.size }
            }
        } ?: if (superCall == null && parentClass == null) // interfaces only: Object's, as the Java front end sets
            members(runtime.objectTypeInfo()).constructors().firstOrNull { it.parameters().isEmpty() } else null

        return runtime.newConstructorCallBuilder()
            .setConcreteReturnType(concreteReturnType)
            .setAnonymousClass(anon)
            .setDiamond(runtime.diamondNo())
            .also { b -> superConstructor?.let { b.setConstructor(it) } }
            .setParameterExpressions(superArguments?.expressions.orEmpty())
            .setTypeArguments(listOf())
            .setSource(runtime.noSource())
            .build()
    }

    /** Whether a lambda's last statement is a value-producing expression (so it becomes the return value). */
    private fun isLambdaResultExpression(statement: KtExpression): Boolean = when (statement) {
        is KtProperty, is KtReturnExpression, is KtForExpression, is KtWhileExpression, is KtDoWhileExpression,
        is KtBreakExpression, is KtContinueExpression, is KtThrowExpression -> false
        is KtAnnotatedExpression -> statement.baseExpression?.let { isLambdaResultExpression(it) } ?: false
        is KtBinaryExpression -> !isAssignment(statement.operationToken)
        else -> true
    }

    /**
     * Build a CST [io.codelaser.maddi.cst.api.expression.MethodCall]. The callee [MethodInfo] is resolved
     * by name + arity on the receiver's type (or the enclosing type for an implicit `this`), searching
     * supertypes and disambiguating overloads by argument type (see [resolveCallee]); an unresolved call
     * falls back to a placeholder.
     */
    @OptIn(KaExperimentalApi::class) // resolveSymbol(KtCallElement)
    private fun KaSession.convertCall(
        call: KtCallExpression, receiver: Pair<Expression, TypeInfo?>?, implicitThis: Boolean, method: MethodInfo,
        locals: Map<String, Variable>,
    ): Expression {
        val written = (call.calleeExpression as? KtNameReferenceExpression)?.getReferencedName()
            ?.let { unaliased(it, call) }
        val symbol = call.resolveSymbol() as? KaCallableSymbol
        val savedResolved = resolvedParameters
        resolvedParameters = (symbol as? KaFunctionSymbol)?.let { resolvedOverload(it, written, method) }
        try {
            return withJvmName(written, symbol) {
                convertResolvedCall(call, receiver, implicitThis, method, locals)
            }
        } finally {
            resolvedParameters = savedResolved
        }
    }

    /**
     * The overload K2 resolved the current call to: its names (written and JVM) and the erasures of its VALUE
     * parameters, for [resolveCallee] to break a tie its argument tiers cannot. `yieldAll(list)` has three candidates
     * of one arity -- Iterable, Iterator, Sequence -- and an argument typed `List` matches none of them exactly, so the
     * first was taken: the Iterator overload, which drains (modifies) its argument (#15). Saved and restored per call,
     * so an argument's call never sees its enclosing call's.
     */
    private var resolvedParameters: ResolvedOverload? = null

    /**
     * [receiver] and [returnType] are the erasures of the DECLARED types: `fun <T : Comparable<T>> Iterable<T>.minOrNull(): T?`
     * returns a Comparable, whatever T is in the call. The stdlib has it beside a Double and a Float one, which differ
     * in nothing but that.
     */
    private class ResolvedOverload(val names: Set<String>, val parameters: List<String>, val receiver: String?,
                                   val returnType: String)

    private fun KaSession.resolvedOverload(f: KaFunctionSymbol, written: String?, method: MethodInfo): ResolvedOverload =
        ResolvedOverload(setOfNotNull(written, jvmNameOf(f)), f.valueParameters.map { p ->
            val t = mapType(p.returnType, method.typeInfo(), method)
            erasure(if (p.isVararg) t.copyWithArrays(t.arrays() + 1) else t)
        }, f.receiverParameter?.let { declaredErasure(it.returnType, method) }, declaredReturnErasure(f, method))

    /** The erasure of a type as a declaration writes it: a type parameter's is that of its first bound. */
    private fun KaSession.declaredErasure(type: KaType, method: MethodInfo): String =
        if (type is KaTypeParameterType) type.symbol.upperBounds.firstOrNull()?.let { declaredErasure(it, method) }
            ?: erasure(runtime.objectParameterizedType())
        else erasure(mapReturnType(type, method.typeInfo(), method))

    private fun KaSession.declaredReturnErasure(function: KaFunctionSymbol, method: MethodInfo): String =
        if ((function as? KaNamedFunctionSymbol)?.isSuspend == true) erasure(runtime.objectParameterizedType()) // see continuationParameter
        else declaredErasure(function.returnType, method)

    private fun erasure(t: ParameterizedType): String = t.erasedForFQN().fullyQualifiedName() + "[]".repeat(t.arrays())

    // A call's callee renamed for the JVM by `@JvmName` (written name to JVM name), for [resolveCallee] to try first;
    // set for exactly one call's resolution at a time -- see [withJvmName].
    private var renamed: Pair<String, String>? = null

    /**
     * Run [block] with [renamed] naming [symbol]'s JVM name, when `@JvmName` gives it one other than [written]. okio's
     * `operator fun Path.div(child: String)` is `resolve` in the class file, `fun String.toPath()` is `get`; a source
     * function carries its `@JvmName` as its CST name. Both names are tried, the JVM one first: a library type BUILT
     * from K2 (the unit world's stdlib) keeps the Kotlin name. Every call resets it, so an argument's call never
     * inherits an enclosing call's rename.
     */
    private inline fun <T> KaSession.withJvmName(written: String?, symbol: KaCallableSymbol?, block: () -> T): T {
        val saved = renamed
        renamed = jvmNameOf(symbol)?.takeIf { written != null && it != written }?.let { written!! to it }
        try {
            return block()
        } finally {
            renamed = saved
        }
    }

    /**
     * The declared name behind an import alias: `import org.x.wrap as topLevelWrap` makes `topLevelWrap(t)` a call of
     * `wrap`, and every lookup by name below needs `wrap` (Exposed's SQLExpressionBuilder: 35 placeholders).
     */
    private fun unaliased(written: String, element: KtElement): String =
        element.containingKtFile.importDirectives.firstOrNull { it.aliasName == written }
            ?.importedFqName?.shortName()?.asString() ?: written

    @OptIn(KaExperimentalApi::class) // resolveSymbol(KtCallElement)
    private fun KaSession.convertResolvedCall(
        call: KtCallExpression, receiver: Pair<Expression, TypeInfo?>?, implicitThis: Boolean, method: MethodInfo,
        locals: Map<String, Variable>,
    ): Expression {
        val name = (call.calleeExpression as? KtNameReferenceExpression)?.getReferencedName()
            ?.let { unaliased(it, call) }
            ?: return calleeValueCall(call, method, locals) ?: placeholder("k2-unsupported-callee", call)
        // `call.valueArguments` already includes a trailing lambda (a KtLambdaArgument IS a KtValueArgument),
        // so it must NOT be appended again from `call.lambdaArguments` (that double-counts the lambda).
        val valueArgs = call.valueArguments.mapNotNull { it.getArgumentExpression()?.let { e -> convertExpression(e, method, locals) } }
        val resolved = call.resolveSymbol()
        val calleeSymbol = resolved as? KaNamedFunctionSymbol
        // named and/or omitted arguments (`f(1, c = 5)`): rebuild the list in declaration order; a call omitting
        // one binds to the callee's `f$default` (see callArguments). Not for a vararg; a trailing lambda fills the
        // last parameter. A constructor needs it as much as a function: `Finding(e, "m")` against a third,
        // defaulted parameter otherwise finds no two-parameter constructor and becomes a placeholder, arguments
        // and all.
        val ordered = (resolved as? KaFunctionSymbol)?.takeIf {
            // a vararg callee too: `path.writeText(s)` omits a charset BEFORE its vararg options, and
            // `getParentOfTypesAndPredicate(strict, A::class.java, B::class.java, p)` has a parameter after one
            val varargIndex = it.valueParameters.indexOfFirst { p -> p.isVararg }
            call.valueArguments.any { a -> a.getArgumentName() != null } ||
                (varargIndex < 0 && call.valueArguments.size < it.valueParameters.size) ||
                (varargIndex >= 0 && (varargIndex != it.valueParameters.lastIndex ||
                    call.valueArguments.size < it.valueParameters.size - 1))
        }?.let { callArguments(call, it, method, locals) }
        val defaults = ordered?.defaults
        // a callee with context parameters takes them FIRST, ahead of an extension receiver (KotlinScan.contextParameters);
        // K2 names the value each one is bound to. One this converter cannot express leaves a named placeholder.
        val contexts = contextArguments(call.resolveToCall()?.singleFunctionCallOrNull()?.partiallyAppliedSymbol?.contextArguments,
            method, locals) ?: return placeholder("k2-context-argument-unresolved:$name", call)
        val arguments = contexts + (ordered?.expressions ?: (valueArgs + continuationArguments(calleeSymbol, method, locals)))

        // a conversion member of an unsigned type is @InlineOnly: the JVM arithmetic on its bits, see unsignedConversion
        if (arguments.isEmpty()) receiver?.first?.let { unsignedConversion(calleeSymbol, it, call, method) }?.let { return it }
        // an @InlineOnly stdlib member has no method in the class file: the call kotlinc inlines, see inlineOnlyCall
        // (named arguments, in declaration order, only for `Result.fold`, which is mostly written with them)
        val inlineArguments = when {
            call.valueArguments.any { it.getSpreadElement() != null } -> null
            call.valueArguments.none { it.getArgumentName() != null } -> valueArgs
            calleeSymbol?.callableId?.asSingleFqName()?.asString() == "kotlin.fold" && defaults == null -> ordered?.expressions
            else -> null
        }
        if (contexts.isEmpty() && inlineArguments != null) {
            // an extension's receiver, or a MEMBER's (`uuid.toLongs { … }`, or `toLongs { … }` on an implicit `this`)
            val inlineReceiver = if (calleeSymbol?.receiverParameter != null) receiver?.first ?: implicitExtensionReceiver(call, method, locals)
                                 else if (calleeSymbol?.dispatchReceiverType != null) receiver?.first
                                     ?: implicitReceiverValue(call.resolveToCall()?.singleFunctionCallOrNull()?.partiallyAppliedSymbol?.dispatchReceiver, method, locals)
                                 else null
            inlineOnlyCall(calleeSymbol, inlineReceiver, inlineArguments, call, method, locals)?.let { return it }
        }

        // a call of a LOCAL function, `g(x)` or `x.g()` for a local extension: `g.invoke([x,] args)` on its variable
        if ((calleeSymbol?.psi as? KtNamedFunction)?.isLocal == true) {
            val recv = if (calleeSymbol.receiverParameter != null) receiver?.first ?: implicitExtensionReceiver(call, method, locals)
                       else null
            if (calleeSymbol.receiverParameter == null || recv != null) {
                locals[name]?.let { fnValue ->
                    val invokeArgs = listOfNotNull(recv) + arguments
                    fnValue.parameterizedType().typeInfo()?.let { resolveCallee(members(it), "invoke", invokeArgs) }?.let { invoke ->
                        return runtime.newMethodCallBuilder().setObject(variableExpression(fnValue)).setObjectIsImplicit(false)
                            .setMethodInfo(invoke).setParameterExpressions(invokeArgs)
                            .setConcreteReturnType(callType(call, invoke, method))
                            .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
                    }
                }
            }
        }

        // a member of a primitive (`i.toString()`, `b.not()`, `i.toLong()`): no Java type declares it
        if (receiver != null) primitiveMember(name, receiver.first, arguments, call, method,
            calleeSymbol?.callableId?.classId?.let { it.packageFqName.asString() == "kotlin" && it.shortClassName.asString() in KOTLIN_PRIMITIVES } == true)
            ?.let { return it }
        // `s.plus(x)` on a String: the concatenation `s + x`, as the operator spelling is
        if (receiver != null && name == "plus" && arguments.size == 1
            && calleeSymbol?.callableId?.asSingleFqName()?.asString() == "kotlin.String.plus") {
            return runtime.newStringConcat(receiver.first, arguments.single())
        }
        // `a.get(i)` / `a.set(i, v)` written as CALLS on a JVM array: the element load or store, as `a[i]` is
        jvmArrayCall(call, name, calleeSymbol, receiver?.first, arguments, method, locals)?.let { return it }

        // `a.clone()` on a JVM array is Object's, returning the array's own type, as in Java
        if (receiver != null && name == "clone" && arguments.isEmpty() && receiver.first.parameterizedType().arrays() > 0) {
            members(runtime.objectTypeInfo()).methods().firstOrNull { it.name() == "clone" && it.parameters().isEmpty() }?.let { clone ->
                return runtime.newMethodCallBuilder().setObject(receiver.first).setObjectIsImplicit(false)
                    .setMethodInfo(clone).setParameterExpressions(listOf())
                    .setConcreteReturnType(receiver.first.parameterizedType()).setTypeArguments(listOf())
                    .setSource(runtime.noSource()).build()
            }
        }

        // `arrayOf(a, b)`: an intrinsic with no bytecode of its own -- `new T[]{a, b}`, as the Java front end builds it
        if (receiver == null) arrayLiteral(call, calleeSymbol, arguments, method)?.let { return it }

        // `RuleSet(id, rules)` where RuleSet's COMPANION (or an `object`) declares `operator fun invoke`: not the
        // constructor, but `RuleSet.Companion.invoke(id, rules)` -- the class name used as a value, then invoked
        if (receiver == null && calleeSymbol?.name?.asString() == "invoke") {
            (call.calleeExpression as? KtNameReferenceExpression)?.let { classAsValue(it) }?.let { holder ->
                holder.parameterizedType().typeInfo()?.let { resolveCallee(members(it), "invoke", arguments) }?.let { callee ->
                    return runtime.newMethodCallBuilder().setObject(holder).setObjectIsImplicit(false)
                        .setMethodInfo(callee).setParameterExpressions(arguments)
                        .setConcreteReturnType(callType(call, callee, method))
                        .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
                }
            }
        }

        // a SAM constructor, `Runnable { … }`: what it makes IS the lambda, whose anonymous type implements the
        // interface -- so the lambda is the expression, carrying that interface rather than its Kotlin function type.
        // Unhandled, the call fell through to an unresolved placeholder that swallowed the lambda and every
        // declaration inside it (javalin's censuses lost the overrides declared in one).
        if (resolved is KaSamConstructorSymbol) {
            val lambda = call.valueArguments.singleOrNull()?.getArgumentExpression() as? KtLambdaExpression
            if (lambda != null) {
                return convertLambda(lambda, method, locals, call.expressionType?.let { mapType(it, method.typeInfo()) })
            }
        }
        // a constructor call `Foo(args)` -> ConstructorCall (the call resolves to a constructor, not a method)
        // `outer.Inner()` on an `inner` class: the receiver is the outer instance, Java's `outer.new Inner()`, so it is
        // the call's object. On anything else a receiver is a qualifier (`a.b.Outer.Nested()`), never an instance.
        if (resolved is KaConstructorSymbol) {
            val outer = receiver?.first?.takeIf {
                (resolved.containingDeclaration as? KaNamedClassSymbol)?.isInner == true && it !is TypeExpression
            }
            return convertConstructorCall(call, arguments, method, defaults, outer)
        }

        // a value called through an `invoke` that is a MEMBER EXTENSION of an implicit receiver: Gradle's
        // `dependencies { driverConfiguration(it) }`, where kotlin-dsl's DependencyHandlerScope declares
        // `operator fun Configuration.invoke(…)`. The value is the extension receiver, the scope the dispatch
        // receiver: `$receiver.invoke(driverConfiguration, it)`, as the written `driverConfiguration.invoke(it)` is (maddi#221)
        if (calleeSymbol?.name?.asString() == "invoke" && name != "invoke" && calleeSymbol.receiverParameter != null) {
            val value = if (receiver == null) resolveReference(name, method, locals)
                ?: call.calleeExpression?.let { convertExpression(it, method, locals) }
            else receiver.second?.let { holder ->
                resolveAccessor(holder, name)?.let { accessorCall(receiver.first, it) }
                    ?: members(holder).fields().firstOrNull { it.name() == name }
                        ?.let { variableExpression(runtime.newFieldReference(it, receiver.first, it.type())) }
            }
            value?.takeUnless { isPlaceholder(it) || containsPlaceholder(it) }?.let { v ->
                memberExtensionCall(call, "invoke", v, contexts, arguments.drop(contexts.size), method, locals, defaults)
                    ?.let { return it }
            }
        }
        // an extension call `recv.ext(args)` routes to the facade's static `ext(recv, args)` (receiver as arg 0).
        // The receiver need not be written: `run { … }` inside a member is `this.run { … }`.
        if (calleeSymbol?.receiverParameter != null) {
            (receiver?.first ?: implicitExtensionReceiver(call, method, locals))?.let { recv ->
                val valueArguments = arguments.drop(contexts.size)
                extensionCall(name, recv, contexts, valueArguments, calleeSymbol, call, method, defaults)?.let { return it }
                memberExtensionCall(call, name, recv, contexts, valueArguments, method, locals, defaults)?.let { return it }
            }
        }
        // a companion call `Outer.member(args)` routes through the singleton: `Outer.Companion.member(args)`
        companionCall(name, calleeSymbol, arguments, call, method, defaults, implicit = receiver == null)?.let { return it }
        // a qualified call on a named object `Object.member(args)` routes through `Object.INSTANCE`
        if (receiver != null) objectCall(name, calleeSymbol, arguments, call, method, defaults)?.let { return it }
        // a top-level function `f(args)` called from another type -> the file facade's static `<File>Kt.f(args)`
        if (receiver == null) facadeCall(name, calleeSymbol, arguments, call, method, defaults)?.let { return it }
        // an imported Java STATIC called by its simple name (`import …DiagnosticUtils.getLineAndColumnInPsiFile`):
        // a static call on the declaring class, as Java's own static import is
        if (receiver == null && calleeSymbol?.isStatic == true) importedStaticCall(name, calleeSymbol, arguments, call, method)
            ?.let { return it }

        // invoking a function-typed value `action()` -> `action.invoke(args)` (Kotlin's invoke-operator
        // sugar): the callee is a variable in scope, not a method. Resolve `invoke` on its functional type.
        if (receiver == null) resolveReference(name, method, locals)?.let { fnValue ->
            invokeValue(fnValue, localVarargs(calleeSymbol, call, arguments, method) ?: arguments, call, method)?.let { return it }
            // a function type WITH a receiver, invoked with that receiver implicit: `init()` for
            // `init: XMLStreamWriter.() -> Unit` is `init.invoke($receiver)`
            implicitExtensionReceiver(call, method, locals)
                ?.let { invokeValue(fnValue, listOf(it) + arguments, call, method) }?.let { return it }
        }
        // a LOCAL value of a function type WITH a receiver, called on a written receiver: `url?.openConnection()?.getter()`
        // for `getter: URLConnection.() -> T` is `getter.invoke(connection)` (javalin's ClasspathResource)
        if (receiver != null && calleeSymbol?.name?.asString() == "invoke" && name != "invoke") {
            val value = (call.calleeExpression as? KtNameReferenceExpression)?.mainReference?.resolveToSymbol()
            if (value is KaValueParameterSymbol || value is KaLocalVariableSymbol) resolveReference(name, method, locals)
                ?.let { invokeValue(it, listOf(receiver.first) + arguments, call, method) }?.let { return it }
        }
        // a PROPERTY of function type called like a method: `d.ruleProvider(config)` is
        // `d.getRuleProvider().invoke(config)` -- K2's callee is `invoke`, the written name the property's
        if (receiver != null && calleeSymbol?.name?.asString() == "invoke" && name != "invoke") receiver.second?.let { holder ->
            val value = resolveAccessor(holder, name)?.let { accessorCall(receiver.first, it) }
                ?: members(holder).fields().firstOrNull { it.name() == name }
                    ?.let { variableExpression(runtime.newFieldReference(it, receiver.first, it.type())) }
            value?.let { invokeValue(it, arguments, call, method) }?.let { return it }
        }

        // a member called on the receiver of the lambda it is written in -- `append` in `sb.apply { append("x") }`,
        // which Kotlin source never spells a receiver for. convertLambda holds it as the lambda's `$receiver`.
        if (receiver == null) locals["\$receiver"]?.let { lambdaReceiver ->
            lambdaReceiver.parameterizedType().typeInfo()
                ?.let { resolveCallee(it, name, arguments, callReturnFqn(call, method)) }?.let { callee ->
                    return runtime.newMethodCallBuilder()
                        .setObject(variableExpression(lambdaReceiver)).setObjectIsImplicit(true)
                        .setMethodInfo(callee).setParameterExpressions(arguments)
                        .setConcreteReturnType(callType(call, callee, method))
                        .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
                }
        }

        // a member called on an implicit receiver that is not this class's own `this`: the receiver of the extension
        // function the call is written in (`append(…)` inside `fun Md.h1()` is `$receiver.append(…)`), or an
        // enclosing receiver. K2 names the receiver; the name-based routes above could only guess at it.
        if (receiver == null) implicitDispatchCall(call, name, arguments, method, locals, defaults)?.let { return it }

        val ownerType = receiver?.second ?: method.typeInfo()
        val callee = defaults ?: resolveCallee(ownerType, name, arguments, callReturnFqn(call, method))
            ?: return receiver?.let { valueClassMember(calleeSymbol, listOf(name), it.first, arguments, call, method) }
                ?: placeholder("k2-unresolved-call:$name", call)
        val obj = receiver?.first
            ?: if (callee.isStatic) staticQualifier(callee.typeInfo())
            else self(method)
        val returnType = callType(call, callee, method)
        // DetailedSources (layer 2), mirroring exactly what the Java parser records for a method call: the
        // closing parenthesis (END_OF_ARGUMENT_LIST) and the argument commas (ARGUMENT_COMMAS) -- both shared
        // marker singletons, hence language-unaware. Java reads these from its 2nd-pass scanResult; the K2
        // PSI gives them faithfully from this single parse. (Java records no call-site *name* here.)
        val argumentList = call.valueArgumentList
        val dsb = runtime.newDetailedSourcesBuilder()
        // the call-site method name, keyed by callee.name() (the MethodInfo's String -- as the Java parser
        // does, so consumers look it up via methodCall.methodInfo().name())
        call.calleeExpression?.let { dsb.put(callee.name(), source(it, "-")) }
        argumentList?.rightParenthesis?.let { dsb.put(DetailedSources.END_OF_ARGUMENT_LIST, source(it, "-")) }
        val commas = argumentList?.node?.getChildren(null).orEmpty()
            .filter { it.elementType == KtTokens.COMMA }.map { source(it.psi, "-") }
        if (commas.isNotEmpty()) dsb.putList(DetailedSources.ARGUMENT_COMMAS, commas)
        return runtime.newMethodCallBuilder()
            .setObject(obj)
            .setObjectIsImplicit(implicitThis)
            .setMethodInfo(callee)
            .setParameterExpressions(arguments)
            .setConcreteReturnType(returnType)
            .setTypeArguments(listOf())
            .setSource(runtime.noSource().withDetailedSources(dsb.build()))
            .build()
    }

    /**
     * The value an extension call with no written receiver applies to: `run { … }` in a member of `C` is
     * `this.run { … }`, and inside `fun String.f()` it is that function's own `$receiver`. K2 says which, and
     * nothing is guessed: an implicit receiver this converter cannot name returns null, and the call stays a
     * placeholder rather than being given the wrong object.
     */
    @OptIn(KaExperimentalApi::class)
    private fun KaSession.implicitExtensionReceiver(call: KtCallExpression, method: MethodInfo,
                                                    locals: Map<String, Variable>): Expression? =
        implicitReceiverValue(call.resolveToCall()?.singleFunctionCallOrNull()?.extensionReceiver, method, locals)

    /**
     * The CST value an IMPLICIT receiver stands for -- `this` of the class or of one enclosing it, or the `$receiver`
     * of the lambda or extension function K2 says it is -- or null when [value] is not implicit, or names a receiver
     * this converter cannot express (then the caller keeps its placeholder rather than picking the wrong object).
     */
    @OptIn(KaExperimentalApi::class) // KaContextParameterSymbol
    private fun KaSession.implicitReceiverValue(value: KaReceiverValue?, method: MethodInfo,
                                                locals: Map<String, Variable>): Expression? {
        val implicit = generateSequence(value) { (it as? KaSmartCastedReceiverValue)?.original }
            .filterIsInstance<KaImplicitReceiverValue>().firstOrNull() ?: return null
        return when (val symbol = implicit.symbol) {
            // `this` of the class the call is written in, or of one enclosing it
            is KaClassSymbol -> symbol.classId?.asFqNameString()?.let { infoByFqn.getType(it, sourceSet) }?.let {
                if (it == method.typeInfo()) self(method) else variableExpression(runtime.newThis(it.asParameterizedType()))
            }
            // an enclosing receiver: a lambda's, by the function literal K2 says owns it (receivers nest, and inside
            // `with(a) { with(b) { … } }` the innermost is not always the one meant), or the extension function's
            // own `$receiver`. Failing an exact owner, the innermost in scope -- only when its type is the one wanted.
            is KaReceiverParameterSymbol -> {
                // ...or a LOCAL extension function's, keyed the same way (convertLocalFunction)
                (symbol.owningCallableSymbol.psi as? KtDeclaration)
                    ?.takeIf { it is KtFunctionLiteral || (it as? KtNamedFunction)?.isLocal == true }
                    ?.let { locals[receiverKey(it)] }
                    ?.let { return variableExpression(it) }
                // ⚠ compared ERASED: `this` of `fun <T : Rule> T.f()` is typed `T`, whose typeInfo is null, while the
                // `$receiver` parameter carries T's erasure (its first bound)
                val wanted = mapType(implicit.type, method.typeInfo(), method).bestTypeInfo()
                listOfNotNull(locals["\$receiver"], method.parameters().firstOrNull { it.name() == "\$receiver" })
                    .firstOrNull { it.parameterizedType().bestTypeInfo() == wanted }?.let { variableExpression(it) }
            }
            // a context parameter passed on as a context argument: the enclosing function's parameter of that name
            is KaContextParameterSymbol -> resolveReference(symbol.name.asString(), method, locals)
            else -> null
        }
    }

    /**
     * The CST values of a call's context arguments, in order, or null when one names a value this converter cannot
     * express. Empty for a callee without context parameters.
     */
    private fun KaSession.contextArguments(values: List<KaReceiverValue>?, method: MethodInfo,
                                           locals: Map<String, Variable>): List<Expression>? =
        values.orEmpty().map { implicitReceiverValue(it, method, locals) ?: return null }

    /**
     * The value a written `this` names, as K2 resolves it: inside `Server().apply { … }` the lambda's receiver, not the
     * class the method is in -- `this` had been the enclosing extension's receiver or the class's own, whatever the
     * lambdas around it (javalin's `forEach(this::addConnector)`). A receiver parameter maps as an implicit receiver
     * does ([implicitReceiverValue]); a class, to its `this`. Null leaves the caller's default.
     */
    private fun KaSession.thisValue(expression: KtThisExpression, method: MethodInfo, locals: Map<String, Variable>): Expression? =
        when (val symbol = expression.instanceReference.mainReference.resolveToSymbol()) {
            is KaReceiverParameterSymbol -> (symbol.owningCallableSymbol.psi as? KtDeclaration)
                ?.takeIf { it is KtFunctionLiteral || (it as? KtNamedFunction)?.isLocal == true }
                ?.let { locals[receiverKey(it)] }?.let { variableExpression(it) }
            // the class's own `this`, also when it is the method's own class: inside a MEMBER EXTENSION
            // (`fun Composite.default(…)` in `class Table`) the caller's default for `this` is the extension receiver,
            // so `this@Table` -- and through it `with(this@Table) { col.default(v) }` -- became the Composite
            // (Exposed's Table.default, maddi#220)
            is KaClassSymbol -> symbol.classId?.asFqNameString()?.let { infoByFqn.getType(it, sourceSet) }
                ?.let { if (it == method.typeInfo()) self(method) else variableExpression(runtime.newThis(it.asParameterizedType())) }
            else -> null
        }

    /** The scope key under which a receiver lambda's `$receiver` stays reachable from lambdas nested in it. */
    private fun receiverKey(owner: KtDeclaration): String = "\$receiver@${owner.textOffset}"

    /**
     * The type to look a member up in, for an implicit receiver [value] standing for [obj]: a SMART-CAST receiver's
     * narrowed type (`is KaClassSymbol -> classId`), as for a written smart-cast receiver, whose expressionType
     * convertQualified uses; otherwise the value's own.
     */
    private fun KaSession.receiverLookupType(value: KaReceiverValue?, obj: Expression, method: MethodInfo,
                                             declaring: ClassId? = null): TypeInfo? =
        // an intersection (a smart cast to two types) or a type parameter (`this` typed `T : Rule`): the component
        // declaring the member, as for a written receiver (narrowedReceiverType)
        value?.let { narrowedLookupType(it.type, declaring, method) }
            ?: (value as? KaSmartCastedReceiverValue)?.let { mapType(it.type, method.typeInfo()).typeInfo() }
            ?: obj.parameterizedType().typeInfo()

    /**
     * A member called on an implicit receiver, or null when that is the class's own `this`, the caller's default.
     * [defaults], the member's `$default`, when the call omits an argument: it is called on the same receiver.
     */
    @OptIn(KaExperimentalApi::class)
    private fun KaSession.implicitDispatchCall(call: KtCallExpression, name: String, arguments: List<Expression>,
                                               method: MethodInfo, locals: Map<String, Variable>,
                                               defaults: MethodInfo? = null): Expression? {
        val resolved = call.resolveToCall()?.singleFunctionCallOrNull()
        val dispatch = resolved?.partiallyAppliedSymbol?.dispatchReceiver
        val obj = implicitReceiverValue(dispatch, method, locals) ?: return null
        val type = receiverLookupType(dispatch, obj, method, resolved?.symbol?.callableId?.classId) ?: return null
        // this class's own `this` is the fallback's business below, unchanged
        if (obj is VariableExpression && obj.variable() is This && type == method.typeInfo()) return null
        val callee = defaults ?: resolveCallee(members(type), name, arguments, callReturnFqn(call, method)) ?: return null
        return runtime.newMethodCallBuilder()
            .setObject(obj).setObjectIsImplicit(true)
            .setMethodInfo(callee).setParameterExpressions(arguments)
            .setConcreteReturnType(callType(call, callee, method))
            .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
    }

    /**
     * Inside a lambda WITH A RECEIVER, a bare name is K2's to resolve, after locals and parameters: the innermost
     * implicit receiver wins, and the name-based lookup tries the enclosing extension function's receiver and the
     * class's own fields first. ⛔ detekt's `fun CliArgs.createSpec()` writes `compiler { jvmTarget = ... }`, which
     * is CompilerSpecBuilder's jvmTarget; by name it bound to CliArgs.jvmTarget -- a write to the wrong object, and
     * CompilerSpecBuilder's var looked never assigned (diagnose.sarif called it a val, and detekt then did not
     * compile). Outside a receiver lambda the name-based order stands.
     */
    private fun KaSession.receiverLambdaMember(expression: KtNameReferenceExpression, method: MethodInfo,
                                               locals: Map<String, Variable>): Expression? {
        if (!locals.containsKey("\$receiver")) return null
        val name = expression.getReferencedName()
        if (locals.containsKey(name) || method.parameters().any { it.name() == name }) return null
        return implicitMemberAccess(expression, method, locals)
    }

    /**
     * A bare name that is a member of an implicit receiver the name-based lookup cannot see: `length` inside
     * `fun String.f()` is `$receiver.length()`, a METHOD on the JVM, where [resolveReference] only looks for a field
     * of the extension receiver. K2 says which receiver and which member; the member is the field when the type has
     * one of that name, else its accessor, exactly as a qualified `obj.x` is converted.
     */
    @OptIn(KaExperimentalApi::class)
    private fun KaSession.implicitMemberAccess(expression: KtNameReferenceExpression, method: MethodInfo,
                                               locals: Map<String, Variable>): Expression? {
        val resolved = expression.resolveToCall()
        // the left of `x += v` is a compound access, whose variable is the property (maddi#221)
        val access = resolved?.successfulVariableAccessCall()
            ?: resolved?.successfulCallOrNull<org.jetbrains.kotlin.analysis.api.resolution.KaCompoundVariableAccessCall>()
                ?.variableCall ?: return null
        val name = expression.getReferencedName()
        // an EXTENSION property on an implicit receiver (`containingClassOrObject` inside `fun KtProperty.f()`): the
        // same getter a written `recv.prop` converts to, top-level or member extension, with that receiver
        if (access.partiallyAppliedSymbol.symbol.receiverParameter != null) {
            val receiver = implicitReceiverValue(access.partiallyAppliedSymbol.extensionReceiver, method, locals)
                ?: return null
            return extensionPropertyAccess(expression, name, receiver, method, locals)
                ?: memberExtensionPropertyAccess(expression, name, receiver, method, locals)
        }
        val dispatch = access.partiallyAppliedSymbol.dispatchReceiver
        val obj = implicitReceiverValue(dispatch, method, locals) ?: return null
        val type = receiverLookupType(dispatch, obj, method, access.partiallyAppliedSymbol.symbol.callableId?.classId)
            ?.let { members(it) } ?: return null
        // an inherited field too: javalin's `@JvmField protected var pluginConfig` is declared on `Plugin`, and read
        // from an inner class of a subclass has no getter to fall back to
        if (access.partiallyAppliedSymbol.symbol !is KaSyntheticJavaPropertySymbol)
        (type.fields().firstOrNull { it.name() == name } ?: inheritedField(type, name))?.let { field ->
            return runtime.newVariableExpressionBuilder()
                .setVariable(runtime.newFieldReference(field, obj, field.type())).setSource(runtime.noSource()).build()
        }
        return resolveAccessor(type, name)?.let { accessorCall(obj, it) }
    }

    /**
     * `new E[]` for an array of [arrayType]. The constructor belongs to the element's type, and a type parameter has
     * none: a packed `vararg xs: T` (Exposed's generic builders), `arrayOf<T>(…)` and `arrayOfNulls<T>(n)` threw a
     * NullPointerException in the CST factory. On the JVM that array IS the erasure -- javac creates `Object[]` for a
     * `T...` call -- so the constructor is the erasure's: the leftmost bound, else Object. The expression keeps
     * [arrayType] as its concrete type.
     */
    private fun arrayCreationConstructor(arrayType: ParameterizedType): MethodInfo =
        runtime.newArrayCreationConstructor(erasedElement(arrayType).copyWithArrays(arrayType.arrays()))

    private fun erasedElement(type: ParameterizedType): ParameterizedType {
        if (type.typeInfo() != null) return type
        val bound = type.typeParameter()?.typeBounds()?.firstOrNull()?.let { erasedElement(it) }
        return (bound?.takeIf { it.typeInfo() != null } ?: runtime.objectParameterizedType()).copyWithArrays(0)
    }

    /**
     * Build an extension-function call as a static call on the file facade with the receiver as argument 0
     * (the JVM shape): `recv.ext(args)` → `<File>Kt.ext(recv, args)`. A library extension has no source facade;
     * its JVM one is loaded from the class path, as a top-level library function's is. Returns null when neither
     * the facade nor the static method can be resolved.
     */
    private fun KaSession.extensionCall(name: String, receiverExpr: Expression, contexts: List<Expression>,
                                        arguments: List<Expression>, symbol: KaNamedFunctionSymbol,
                                        call: KtCallExpression, method: MethodInfo, defaults: MethodInfo?): Expression? {
        // ⛔ a MEMBER extension is never a facade static, even when its file HAS a facade: Exposed's Expression.kt
        // declares QueryBuilder's member `Iterable<T>.appendTo` beside a top-level `appendTo`, and the member's
        // `$default` was called on `ExpressionKt` -- an instance method on a type expression. [memberExtensionCall]
        if (symbol.containingDeclaration is KaClassSymbol) return null
        val facade = extensionFacade(symbol) ?: with(typeMapper) { loadLibraryFacadeFor(symbol) } ?: return null
        val facadeArgs = contexts + listOf(receiverExpr) + arguments
        val callee = defaults ?: resolveCallee(facade, name, facadeArgs, callReturnFqn(call, method)) ?: return null
        val returnType = callType(call, callee, method)
        return runtime.newMethodCallBuilder()
            .setObject(staticQualifier(facade))
            .setObjectIsImplicit(false)
            .setMethodInfo(callee)
            .setParameterExpressions(facadeArgs)
            .setConcreteReturnType(returnType)
            .setTypeArguments(listOf())
            .setSource(runtime.noSource())
            .build()
    }

    /**
     * `recv.ext(args)` where `ext` is a MEMBER extension -- declared inside a type, so the call has two receivers:
     * the extension receiver [receiverExpr], and the dispatch receiver, always implicit (detekt's
     * `expression.resolveToCall()` inside `analyze(…) { }` dispatches on the lambda's `KaSession`). On the JVM it is
     * an instance method of the declaring type with the extension receiver as argument 0:
     * `$receiver.resolveToCall(expression)`. Null when K2 names a dispatch receiver this converter cannot express.
     */
    @OptIn(KaExperimentalApi::class)
    private fun KaSession.memberExtensionCall(call: KtCallExpression, name: String, receiverExpr: Expression,
                                              contexts: List<Expression>, arguments: List<Expression>,
                                              method: MethodInfo, locals: Map<String, Variable>,
                                              defaults: MethodInfo? = null): Expression? {
        val dispatch = call.resolveToCall()?.singleFunctionCallOrNull()?.partiallyAppliedSymbol?.dispatchReceiver
            ?: return null
        // a member extension of an `object` or companion, called from outside it through an import (okio's
        // `ByteString.Companion.encodeUtf8`): the dispatch receiver is the singleton, not a lexical `this`
        val singleton = objectDispatch(dispatch, method)
        val (obj, type) = singleton
            ?: implicitReceiverValue(dispatch, method, locals)?.let { o -> receiverLookupType(dispatch, o, method)?.let { o to it } }
            ?: return null
        val memberArgs = contexts + listOf(receiverExpr) + arguments
        // an omitted argument: the member's own `$default`, an instance method of the same type, as a member call's is
        val callee = defaults ?: resolveCallee(type, name, memberArgs, callReturnFqn(call, method)) ?: return null
        return runtime.newMethodCallBuilder()
            .setObject(obj).setObjectIsImplicit(singleton == null)
            .setMethodInfo(callee).setParameterExpressions(memberArgs)
            .setConcreteReturnType(callType(call, callee, method))
            .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
    }

    /** Whether [method] is a member of [type] or of a type nested in it. */
    private fun insideType(method: MethodInfo, type: TypeInfo): Boolean =
        generateSequence(method.typeInfo()) { t -> t.compilationUnitOrEnclosingType().let { if (it.isRight) it.right else null } }
            .any { it == type }

    private fun KaSession.objectDispatch(dispatch: KaReceiverValue, method: MethodInfo): Pair<Expression, TypeInfo>? {
        val symbol = (dispatch.type as? KaClassType)?.symbol as? KaNamedClassSymbol ?: return null
        if (symbol.classKind != KaClassKind.OBJECT && symbol.classKind != KaClassKind.COMPANION_OBJECT) return null
        val type = classTypeInfo(symbol) ?: return null
        // written inside the object (or a type nested in it): its own `this` is the receiver, the default path
        if (generateSequence(method.typeInfo()) { t -> t.compilationUnitOrEnclosingType().let { if (it.isRight) it.right else null } }
                .any { it == type }) return null
        return singletonOf(symbol)?.let { it to members(type) }
    }

    /**
     * Build a companion-member call `Outer.member(args)` as `Outer.Companion.member(args)`: the call's
     * object is a field access of the `Companion` singleton on the enclosing class. Returns null when the
     * callee isn't a companion member or its types aren't in this compilation.
     */
    private fun KaSession.companionCall(name: String, calleeSymbol: KaNamedFunctionSymbol?, arguments: List<Expression>,
                                        call: KtCallExpression, method: MethodInfo, defaults: MethodInfo?,
                                        implicit: Boolean = false): Expression? {
        val companionDecl = (calleeSymbol?.psi as? KtNamedFunction)?.containingClassOrObject as? KtObjectDeclaration ?: return null
        if (!companionDecl.isCompanion()) return null
        val enclosingFqn = (companionDecl.containingClassOrObject?.symbol as? KaNamedClassSymbol)?.classId?.asFqNameString()
            ?: return null
        val enclosing = infoByFqn.getType(enclosingFqn, sourceSet) ?: return null
        val companionName = companionDecl.name ?: "Companion"
        val companion = enclosing.subTypes().firstOrNull { it.simpleName() == companionName } ?: return null
        // written inside the companion (or a type nested in it) with no receiver: its own `this`, the default path, as
        // kotlinc compiles it and as [objectDispatch] leaves a named object's. Through `Outer.Companion` a call to a
        // modifying member was a modification of the outer type's own static state: fernflower's IfHelper, whose
        // companion calls an abandoned reorderIf, read every @JvmStatic facade as modifying (maddi-mod#145)
        if (implicit && insideType(method, companion)) return null
        val companionField = enclosing.fields().firstOrNull { it.name() == companionName } ?: return null
        val callee = defaults ?: resolveCallee(companion, name, arguments, callReturnFqn(call, method)) ?: return null
        return singletonMemberCall(enclosing, companionField, callee, arguments, call, method)
    }

    /**
     * Build a call `Object.member(args)` through a singleton: `<holder>.<field>.member(args)`, where the
     * call's object is a field access of the singleton (`Outer.Companion` or `Object.INSTANCE`).
     */
    private fun KaSession.objectCall(name: String, calleeSymbol: KaNamedFunctionSymbol?, arguments: List<Expression>,
                                     call: KtCallExpression, method: MethodInfo, defaults: MethodInfo?): Expression? {
        val objectDecl = (calleeSymbol?.psi as? KtNamedFunction)?.containingClassOrObject as? KtObjectDeclaration ?: return null
        if (objectDecl.isCompanion()) return null // companions go through companionCall
        val fqn = (objectDecl.symbol as? KaNamedClassSymbol)?.classId?.asFqNameString() ?: return null
        val objectType = infoByFqn.getType(fqn, sourceSet) ?: return null
        val instanceField = objectType.fields().firstOrNull { it.name() == "INSTANCE" } ?: return null
        val callee = defaults ?: resolveCallee(objectType, name, arguments, callReturnFqn(call, method)) ?: return null
        return singletonMemberCall(objectType, instanceField, callee, arguments, call, method)
    }

    /** The `MethodCall` of a singleton member: object = a field access of [singletonField] on [holder]. */
    private fun KaSession.singletonMemberCall(holder: TypeInfo, singletonField: FieldInfo, callee: MethodInfo,
                                              arguments: List<Expression>, call: KtCallExpression, method: MethodInfo): Expression {
        val returnType = callType(call, callee, method)
        // an object's `@JvmStatic` function is static (KotlinScan.isJvmStatic): called on the type, not the instance
        val scope = if (callee.isStatic) staticQualifier(callee.typeInfo())
                    else singletonAccess(holder, singletonField)
        return runtime.newMethodCallBuilder()
            .setObject(scope).setObjectIsImplicit(false).setMethodInfo(callee)
            .setParameterExpressions(arguments).setConcreteReturnType(returnType)
            .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
    }

    /** A field-access expression `Holder.field` of the singleton [field] (scoped to the [holder] type). */
    internal fun singletonAccess(holder: TypeInfo, field: FieldInfo): Expression =
        runtime.newVariableExpressionBuilder()
            .setVariable(runtime.newFieldReference(field,
                staticQualifier(holder), field.type()))
            .setSource(runtime.noSource()).build()

    /** The file-facade [TypeInfo] that holds a (source) top-level extension function, via its containing file. */
    /**
     * A top-level function call `f(args)` made from ANOTHER type resolves to the file facade's static
     * method `<File>Kt.f(args)`. Returns null when the callee isn't a top-level (non-extension) function,
     * when the enclosing method already is that facade (the normal path handles it), or when unresolved.
     */
    private fun KaSession.facadeCall(name: String, calleeSymbol: KaNamedFunctionSymbol?, arguments: List<Expression>,
                                     call: KtCallExpression, method: MethodInfo, defaults: MethodInfo?): Expression? {
        if (calleeSymbol == null || calleeSymbol.receiverParameter != null) return null
        if ((calleeSymbol.psi as? KtNamedFunction)?.containingClassOrObject != null) return null // a member, not top-level
        // a same-compilation top-level function lives on a source facade; a library one (e.g. kotlin.io.println)
        // has no source facade -- load its JVM file-facade class (kotlin.io.ConsoleKt) from the classpath instead.
        val facade = extensionFacade(calleeSymbol)?.takeIf { it != method.typeInfo() }
            ?: with(typeMapper) { loadLibraryFacadeFor(calleeSymbol) }
            ?: return null
        val callee = defaults ?: resolveCallee(facade, name, arguments, callReturnFqn(call, method)) ?: return null
        val returnType = callType(call, callee, method)
        return runtime.newMethodCallBuilder()
            .setObject(staticQualifier(facade))
            .setObjectIsImplicit(false).setMethodInfo(callee).setParameterExpressions(arguments)
            .setConcreteReturnType(returnType).setTypeArguments(listOf()).setSource(runtime.noSource()).build()
    }

    /** A static method of a class, called unqualified after a static import: `Declaring.f(args)`. */
    private fun KaSession.importedStaticCall(name: String, callee: KaNamedFunctionSymbol, arguments: List<Expression>,
                                             call: KtCallExpression, method: MethodInfo): Expression? {
        val classId = callee.callableId?.classId ?: return null
        val symbol = findClass(classId) as? KaNamedClassSymbol ?: return null
        val type = infoByFqn.getType(classId.asFqNameString(), sourceSet) ?: with(typeMapper) { loadLibraryClass(symbol) }
            ?: return null
        // the DECLARED name: `import java.lang.Enum.valueOf as enumValueOf` is written by its alias (javalin's Validation)
        val method0 = resolveCallee(members(type), callee.name.asString(), arguments, callReturnFqn(call, method))?.takeIf { it.isStatic }
            ?: return null
        return runtime.newMethodCallBuilder()
            .setObject(staticQualifier(type))
            .setObjectIsImplicit(false).setMethodInfo(method0).setParameterExpressions(arguments)
            .setConcreteReturnType(callType(call, method0, method))
            .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
    }

    // ---- unsigned types: a `UInt` is an `int` on the JVM, and its conversions and comparisons are @InlineOnly ----
    //
    // The CST types an unsigned value as its Kotlin class (`kotlin.UInt`), which is a class-file shell without members
    // once anything Java names it, and K2's own model (Kotlin member names, no `-impl` statics) otherwise. Neither has
    // a member to bind `v.toLong()` to, so each of these is lowered to what kotlinc inlines: arithmetic on the BITS,
    // which a cast to the primitive of the same width stands for (Exposed's unsigned column types, maddi#220).

    private fun unsignedBits(type: KaType?): Int? =
        (type as? KaClassType)?.classId?.asFqNameString()?.let { UNSIGNED_BITS[it] }

    private fun primitiveOfBits(bits: Int): ParameterizedType = when (bits) {
        8 -> runtime.byteParameterizedType()
        16 -> runtime.shortParameterizedType()
        32 -> runtime.intParameterizedType()
        else -> runtime.longParameterizedType()
    }

    /** [value]'s bits, an unsigned value read as the signed primitive of its width. */
    private fun bitsOf(value: Expression, bits: Int): Expression = runtime.newCast(value, primitiveOfBits(bits))

    /** [v], [from] bits wide, as an unsigned value [to] bits wide, in a signed primitive: zero-extended, or truncated. */
    private fun KaSession.resize(v: Expression, from: Int, to: Int): Expression? = when {
        to == from -> v
        to < from -> runtime.newCast(v, primitiveOfBits(to))
        from == 8 && to == 16 -> staticCallOn("java.lang.Byte", "toUnsignedInt", listOf(v))
            ?.let { runtime.newCast(it, runtime.shortParameterizedType()) }
        from == 8 -> staticCallOn("java.lang.Byte", if (to == 32) "toUnsignedInt" else "toUnsignedLong", listOf(v))
        from == 16 -> staticCallOn("java.lang.Short", if (to == 32) "toUnsignedInt" else "toUnsignedLong", listOf(v))
        else -> staticCallOn("java.lang.Integer", "toUnsignedLong", listOf(v))
    }

    /** `1u`, `0uL`: the signed constant of the same bits, typed as the unsigned class. */
    private fun KaSession.unsignedConstant(value: Any?, expression: KtExpression, method: MethodInfo): Expression? {
        val bits = when (value) {
            is UInt -> runtime.newInt(value.toInt())
            is ULong -> runtime.newLong(value.toLong())
            is UShort -> runtime.newShort(value.toShort())
            is UByte -> runtime.newByte(value.toByte())
            else -> return null
        }
        val type = expression.expressionType?.takeIf { unsignedBits(it) != null }?.let { mapType(it, method.typeInfo()) }
            ?: return bits
        return runtime.newCast(bits, type)
    }

    /** `v.toLong()` on a `UInt` is `Integer.toUnsignedLong(v)`; `v.toUShort()` the low 16 bits, typed `UShort`. */
    private fun KaSession.unsignedConversion(symbol: KaCallableSymbol?, receiver: Expression, call: KtCallExpression,
                                             method: MethodInfo): Expression? {
        val classId = symbol?.callableId?.classId?.asFqNameString() ?: return null
        val from = UNSIGNED_BITS[classId] ?: return null
        val (to, unsigned) = UNSIGNED_CONVERSIONS[symbol.callableId?.callableName?.asString()] ?: return null
        val converted = resize(bitsOf(receiver, from), from, to) ?: return null
        if (!unsigned) return converted
        val type = call.expressionType?.let { mapType(it, method.typeInfo()) } ?: return null
        return runtime.newCast(converted, type)
    }

    /** `a < b` on two unsigned values of one width: `Integer.compareUnsigned(a, b)`, as kotlinc compiles it. */
    private fun KaSession.unsignedComparison(expression: KtBinaryExpression, left: Expression, right: Expression): Expression? {
        val bits = unsignedBits(expression.left?.expressionType) ?: return null
        if (unsignedBits(expression.right?.expressionType) != bits) return null
        val a = bitsOf(left, bits)
        val b = bitsOf(right, bits)
        return when (bits) {
            64 -> staticCallOn("java.lang.Long", "compareUnsigned", listOf(a, b))
            32 -> staticCallOn("java.lang.Integer", "compareUnsigned", listOf(a, b))
            else -> {
                val wa = resize(a, bits, 32) ?: return null
                val wb = resize(b, bits, 32) ?: return null
                staticCallOn("java.lang.Integer", "compare", listOf(wa, wb))
            }
        }
    }

    /**
     * A member of a VALUE class (`kotlin.Result`): kotlinc compiles it to a static on the class taking the unboxed value
     * first, `Result.isSuccess-impl(Object)`. The class-file model has those statics, and neither the property nor a
     * getter, so `runCatching { … }.isSuccess` found nothing. Null when [symbol]'s class is no value class, or has no
     * such static -- an `@InlineOnly` member (`Result.getOrNull()`) is inlined by kotlinc and has none.
     */
    private fun KaSession.valueClassMember(symbol: KaCallableSymbol?, jvmNames: List<String>, receiver: Expression,
                                           arguments: List<Expression>, psi: KtExpression, method: MethodInfo): Expression? {
        val classId = symbol?.callableId?.classId ?: return null
        val cls = findClass(classId) as? KaNamedClassSymbol ?: return null
        if (!cls.isInline) return null
        val type = (infoByFqn.getType(classId.asFqNameString(), sourceSet) ?: with(typeMapper) { loadLibraryClass(cls) })
            ?.let { members(it) } ?: return null
        val all = listOf(receiver) + arguments
        val callee = jvmNames.firstNotNullOfOrNull { n -> resolveCallee(type, "$n-impl", all)?.takeIf { it.isStatic } }
            ?: return null
        return runtime.newMethodCallBuilder()
            .setObject(staticQualifier(type))
            .setObjectIsImplicit(false).setMethodInfo(callee).setParameterExpressions(all)
            .setConcreteReturnType(callType(psi, callee, method))
            .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
    }

    // top-level `actual` functions by package, name, receiver and arity: see [registerActuals]
    private val actualFileOf = HashMap<String, KtFile>()

    private fun actualKey(pkg: String, name: String?, extension: Boolean, arity: Int) = "$pkg/$name/$extension/$arity"

    /**
     * Index [ktFiles]' top-level `actual` functions. K2 resolves a call written in `commonMain` to the `expect`, for
     * which kotlinc emits nothing: on the JVM the callee is the `actual`, on ITS file's facade (coil's
     * `internal expect fun ioCoroutineDispatcher()` in `coroutines.kt`, actual in `coroutines.nonJsCommon.kt`).
     */
    internal fun registerActuals(ktFiles: List<KtFile>) {
        ktFiles.forEach { f ->
            f.declarations.filterIsInstance<KtNamedFunction>().filter { it.hasModifier(KtTokens.ACTUAL_KEYWORD) }.forEach { fn ->
                actualFileOf[actualKey(f.packageFqName.asString(), fn.name, fn.receiverTypeReference != null,
                    fn.valueParameters.size)] = f
            }
        }
    }

    private fun extensionFacade(symbol: KaNamedFunctionSymbol): TypeInfo? {
        val declaration = symbol.psi as? KtNamedFunction ?: return null
        val ktFile = (if (symbol.isExpect) actualFileOf[actualKey(declaration.containingKtFile.packageFqName.asString(),
            declaration.name, declaration.receiverTypeReference != null, declaration.valueParameters.size)] else null)
            ?: declaration.containingKtFile
        val pkg = ktFile.packageFqName
        val fqn = (if (pkg.isRoot) "" else pkg.asString() + ".") + facadeSimpleName(ktFile)
        return infoByFqn.getType(fqn, sourceSet)
    }


    /**
     * Prefix/postfix unary: `++`/`--` become an [io.codelaser.maddi.cst.api.expression.Assignment]
     * (`prefixPrimitiveOperator` distinguishes `++i` from `i++`); `-x` and `!x` become a `UnaryOperator`.
     */
    private fun KaSession.convertUnary(expression: KtUnaryExpression, base: KtExpression?, token: com.intellij.psi.tree.IElementType,
                                       prefix: Boolean, method: MethodInfo, locals: Map<String, Variable>): Expression {
        val operand = base?.let { convertExpression(it, method, locals) } ?: return runtime.newEmptyExpression("k2-unary")
        return when (token) {
            // `v++` on a type with `operator fun inc()` calls it (#55); only a primitive's is Java's `++`
            KtTokens.PLUSPLUS if !isPrimitiveOperator(expression) -> userIncrement(expression, base, operand, prefix, method, locals)
            KtTokens.MINUSMINUS if !isPrimitiveOperator(expression) -> userIncrement(expression, base, operand, prefix, method, locals)
            KtTokens.PLUSPLUS, KtTokens.MINUSMINUS -> {
                val isPlus = token == KtTokens.PLUSPLUS
                val target = operand as? VariableExpression
                    ?: return getterIncrement(expression, base, operand, isPlus, method, locals)
                        ?: runtime.newEmptyExpression("k2-incr-target")
                runtime.newAssignmentBuilder()
                    .setAssignmentOperator(if (isPlus) runtime.assignPlusOperatorInt() else runtime.assignMinusOperatorInt())
                    .setPrefixPrimitiveOperator(prefix)
                    .setAssignmentOperatorIsPlus(isPlus)
                    .setBinaryOperator(if (isPlus) runtime.plusOperatorInt() else runtime.minusOperatorInt())
                    .setTarget(target)
                    .setValue(runtime.intOne(runtime.noSource()))
                    .setSource(runtime.noSource()).build()
            }
            // `x!!` non-null assertion: transparent for the CST (same value/type), but marked NON_NULL_ASSERTION
            KtTokens.EXCLEXCL -> if (operand is EmptyExpression) operand
            else operand.withSource(operand.source().mergeDetailedSources(marker(DetailedSources.NON_NULL_ASSERTION, base)))
            // `-v` on a user type is its `unaryMinus()` operator, not Java's `-`
            KtTokens.MINUS if !isPrimitiveOperator(expression) -> unaryOperatorCall(expression, operand, method, locals)
                ?: runtime.newEmptyExpression("k2-unsupported-unary:$token")
            KtTokens.MINUS -> runtime.newUnaryOperator(listOf(), runtime.noSource(),
                runtime.unaryMinusOperatorInt(), operand, runtime.precedenceUnary())
            KtTokens.EXCL -> runtime.newUnaryOperator(listOf(), runtime.noSource(),
                runtime.logicalNotOperatorBool(), operand, runtime.precedenceUnary())
            else -> unaryOperatorCall(expression, operand, method, locals)
                ?: runtime.newEmptyExpression("k2-unsupported-unary:$token")
        }
    }

    /**
     * `statementCount++` on a property read through its getter (an inherited `var`, Exposed's Transaction subclasses):
     * `setStatementCount(getStatementCount() + 1)`, as kotlinc compiles it. Only as a statement, whose value is not
     * used, and on a receiver free to re-read; the read is converted afresh, a CST node never being shared (#32).
     */
    private fun KaSession.getterIncrement(expression: KtUnaryExpression, base: KtExpression?, operand: Expression,
                                          isPlus: Boolean, method: MethodInfo, locals: Map<String, Variable>): Expression? {
        val getter = operand as? MethodCall ?: return null
        if (base == null || expression.isUsedAsExpression || !rereadable(getter.`object`())) return null
        val read = convertExpression(base, method, locals) as? MethodCall ?: return null
        val sum = runtime.newBinaryOperatorBuilder().setLhs(read).setRhs(runtime.intOne(runtime.noSource()))
            .setOperator(if (isPlus) runtime.plusOperatorInt() else runtime.minusOperatorInt())
            .setPrecedence(runtime.precedenceAdditive()).setParameterizedType(read.parameterizedType())
            .setSource(runtime.noSource()).build()
        return setterCall(getter, sum)
    }

    /**
     * `v++` / `--v` on a type whose `inc()` / `dec()` is a user operator: `v = v.inc()`, as kotlinc compiles it (#55).
     * It was lowered as an int increment, the operator never called and the object treated as a number. That is the
     * value of a PREFIX increment, and of a postfix one whose value is unused; a postfix increment whose OLD value is
     * used needs a temporary this does not build, so it is a named placeholder rather than a wrong value.
     */
    private fun KaSession.userIncrement(expression: KtUnaryExpression, base: KtExpression?, operand: Expression,
                                        prefix: Boolean, method: MethodInfo, locals: Map<String, Variable>): Expression {
        val target = operand as? VariableExpression ?: return placeholder("k2-incr-target", expression)
        if (!prefix && expression.isUsedAsExpression) return placeholder("k2-postfix-operator-value", expression)
        // the operand is read again as the call's receiver: only a target free to re-read (a local, a field of `this`)
        if (base == null || !rereadable(target)) return placeholder("k2-incr-target", expression)
        val call = unaryOperatorCall(expression, convertExpression(base, method, locals), method, locals)
            ?: return placeholder("k2-unsupported-unary:${expression.operationToken}", expression)
        return runtime.newAssignmentBuilder().setTarget(target).setValue(call).setSource(runtime.noSource()).build()
    }

    /** Whether [expression]'s operator is a member of a Kotlin primitive (or does not resolve): Java's own operator. */
    private fun KaSession.isPrimitiveOperator(expression: KtUnaryExpression): Boolean {
        val symbol = unaryOperator(expression)?.symbol ?: return true
        val owner = symbol.callableId?.classId ?: return false // a top-level extension operator
        return owner.packageFqName.asString() == "kotlin" && owner.shortClassName.asString() in KOTLIN_PRIMITIVES
    }

    /**
     * An overloaded unary operator: `+"text"` inside a kotlinx.html builder is `Tag.unaryPlus(String)`, a MEMBER
     * extension called on the implicit tag; `+x` on a primitive is `x` itself. A member operator is `operand.op()`,
     * a top-level extension `Facade.op(operand)`.
     */
    /**
     * The operator a unary expression calls. `-x` resolves to a plain call; `v++` / `--v` to a COMPOUND ACCESS (read,
     * operate, write back), whose operation is `inc` / `dec` -- consulting only the plain form left every `++` looking
     * unresolved, hence primitive (#55).
     */
    private fun KaSession.unaryOperator(expression: KtUnaryExpression) =
        expression.resolveToCall().let { resolved ->
            resolved?.singleFunctionCallOrNull()?.partiallyAppliedSymbol
                ?: resolved?.successfulCallOrNull<org.jetbrains.kotlin.analysis.api.resolution.KaCompoundVariableAccessCall>()
                    ?.compoundOperation?.operationPartiallyAppliedSymbol
        }

    private fun KaSession.unaryOperatorCall(expression: KtUnaryExpression, operand: Expression, method: MethodInfo,
                                            locals: Map<String, Variable>): Expression? {
        val resolved = unaryOperator(expression) ?: return null
        val symbol = resolved.symbol as? KaNamedFunctionSymbol ?: return null
        val name = symbol.name.asString()
        if (name == "unaryPlus" && isPrimitiveOperator(expression)) return operand
        val returnType = expression.expressionType?.let { mapType(it, method.typeInfo()) }
        fun call(obj: Expression, implicit: Boolean, callee: MethodInfo, arguments: List<Expression>) =
            runtime.newMethodCallBuilder().setObject(obj).setObjectIsImplicit(implicit).setMethodInfo(callee)
                .setParameterExpressions(arguments).setConcreteReturnType(returnType?.takeUnless { callee.returnType().isVoid } ?: callee.returnType())
                .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
        if (symbol.receiverParameter == null) {
            val callee = operand.parameterizedType().typeInfo()?.let { resolveCallee(it, name, listOf()) } ?: return null
            return call(operand, false, callee, listOf())
        }
        resolved.dispatchReceiver?.let { dispatch ->
            val obj = implicitReceiverValue(dispatch, method, locals) ?: return null
            val type = receiverLookupType(dispatch, obj, method) ?: return null
            val callee = resolveCallee(type, name, listOf(operand)) ?: return null
            return call(obj, true, callee, listOf(operand))
        }
        val facade = extensionFacade(symbol) ?: with(typeMapper) { loadLibraryFacadeFor(symbol) } ?: return null
        val callee = resolveCallee(facade, name, listOf(operand)) ?: return null
        return call(staticQualifier(facade), false, callee, listOf(operand))
    }

    /**
     * Convert a binary expression to a CST [io.codelaser.maddi.cst.api.expression.BinaryOperator] whose
     * operator is the corresponding `Runtime` operator method (e.g. `plusOperatorInt`). Only built-in
     * operators on primitive/String operands are emitted; overloaded operators (and Kotlin `==` on
     * objects, which is `.equals()`) fall back to a placeholder, to be handled as method calls.
     */
    private fun KaSession.convertBinary(expression: KtBinaryExpression, method: MethodInfo,
                                        locals: Map<String, Variable>): Expression {
        val left = expression.left?.let { convertExpression(it, method, locals) }
        val right = expression.right?.let { convertExpression(it, method, locals) }
        if (left == null || right == null) return placeholder("k2-binary-operand", expression)
        // elvis `a ?: b` -> `if (a == null) b else a`, marked NULL_COALESCING at the `?:` token.
        // The left operand stands in the lowering TWICE, and the CST is a TREE: the same instance in both places
        // makes every consumer that walks it visit its statements twice, and prep then throws "Trying to overwrite
        // a value for property variableData" -- 7 of the 8 methods it isolated on detekt (#32). So it is converted
        // a second time, which is also what the lowering says: `a` is written in the test and in the branch.
        if (expression.operationToken == KtTokens.ELVIS) return runtime.newInlineConditionalBuilder()
            .setCondition(runtime.newEquals(left, runtime.nullConstant()))
            .setIfTrue(right).setIfFalse(expression.left!!.let { convertExpression(it, method, locals) })
            .setSource(runtime.noSource().withDetailedSources(marker(DetailedSources.NULL_COALESCING, expression.operationReference)))
            .build(runtime)
        // `x in 0.0..1.0`: a floating-point range has no class to construct (ClosedDoubleRange is internal); kotlinc
        // compiles the membership as two comparisons, and so does this -- for a stable `x`, read twice at no cost
        // (coil's `require(percent in 0.0..1.0)`)
        floatingRangeMembership(expression, left, method, locals)?.let { return it }
        // `a in coll` -> `coll.contains(a)`; `a !in coll` -> `!coll.contains(a)` (receiver is the RIGHT operand)
        if (expression.operationToken == KtTokens.IN_KEYWORD || expression.operationToken == KtTokens.NOT_IN) {
            // ⛔ WHAT K2 RESOLVED FIRST: an extension `contains` wins over the member lookup by name, which cannot see
            // one. detekt's `name !in excludedFunctions` calls `private operator fun Iterable<Regex>.contains(String?)`;
            // looked up by name it bound to the collection's own contains, the private extension had no caller, and
            // diagnose.sarif called it unused. The facade call takes the collection as argument 0.
            // an @InlineOnly `contains` (`k in map` is `map.containsKey(k)`): see inlineOnlyCall
            (expression.resolveToCall()?.singleFunctionCallOrNull()?.symbol as? KaFunctionSymbol)
                ?.let { inlineOnlyCall(it, right, listOf(left), null, method, locals) }?.let { call ->
                    return if (expression.operationToken == KtTokens.NOT_IN) not(call) else call
                }
            extensionOperatorCall(expression, "contains", right, left, runtime.booleanParameterizedType())?.let { call ->
                return if (expression.operationToken == KtTokens.NOT_IN) runtime.newUnaryOperator(listOf(),
                    runtime.noSource(), runtime.logicalNotOperatorBool(), call, runtime.precedenceUnary()) else call
            }
            val collectionType = receiverTypeInfo(expression.right, method)
            val contains = collectionType?.let { resolveCallee(it, "contains", listOf(left)) }
                ?: return placeholder("k2-in-unresolved", expression)
            val call = runtime.newMethodCallBuilder().setObject(right).setObjectIsImplicit(false).setMethodInfo(contains)
                .setParameterExpressions(listOf(left)).setConcreteReturnType(contains.returnType()).setTypeArguments(listOf())
                .setSource(runtime.noSource()).build()
            return if (expression.operationToken == KtTokens.NOT_IN) runtime.newUnaryOperator(listOf(),
                runtime.noSource(), runtime.logicalNotOperatorBool(), call, runtime.precedenceUnary()) else call
        }
        // range `a..b` -> a constructor call of the range type (`1..10` -> IntRange(1, 10)); the range type
        // comes from the use-site expressionType and its 2-arg constructor (Int/Long/Char ranges)
        // `a..<b` -> `IntRange(a, b - 1)` (Int/Long), the Java a human writes for the half-open range
        val rangeUntil = expression.operationToken == KtTokens.RANGE_UNTIL && left.isNumeric && right.isNumeric
            && right.parameterizedType().let { it.isInt || it.isLong || it.typeInfo()?.isInteger == true || it.typeInfo()?.isBoxedLong == true }
        if (expression.operationToken == KtTokens.RANGE || rangeUntil) {
            val rangeType = expression.expressionType?.let { mapType(it, method.typeInfo()) }
            val upper = if (!rangeUntil) right else runtime.newBinaryOperatorBuilder().setLhs(right)
                .setRhs(runtime.newInt(1)).setOperator(runtime.minusOperatorInt()).setPrecedence(runtime.precedenceAdditive())
                .setParameterizedType(right.parameterizedType()).setSource(runtime.noSource()).build()
            rangeType?.typeInfo()?.let { members(it) }?.constructors()?.firstOrNull { it.parameters().size == 2 }?.let { ctor ->
                return runtime.newConstructorCallBuilder().setConstructor(ctor).setConcreteReturnType(rangeType)
                    .setParameterExpressions(listOf(left, upper)).setDiamond(runtime.diamondNo())
                    .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
            }
        }
        val numeric = left.isNumeric && right.isNumeric
        val stringPlus = left.parameterizedType().isJavaLangString || right.parameterizedType().isJavaLangString
        // comparison on Comparable objects (not primitives): `a < b` -> `a.compareTo(b) < 0`
        val comparisonToZero = if (numeric) null else when (expression.operationToken) {
            KtTokens.LT -> runtime.lessOperatorInt()
            KtTokens.GT -> runtime.greaterOperatorInt()
            KtTokens.LTEQ -> runtime.lessEqualsOperatorInt()
            KtTokens.GTEQ -> runtime.greaterEqualsOperatorInt()
            else -> null
        }
        if (comparisonToZero != null) unsignedComparison(expression, left, right)?.let { cmp ->
            return runtime.newBinaryOperatorBuilder().setLhs(cmp).setRhs(runtime.intZero())
                .setOperator(comparisonToZero).setPrecedence(runtime.precedenceRelational())
                .setParameterizedType(runtime.booleanParameterizedType()).setSource(runtime.noSource()).build()
        }
        if (comparisonToZero != null) {
            val leftType = receiverTypeInfo(expression.left, method)
            leftType?.let { resolveCallee(it, "compareTo", listOf(right)) }?.let { compareTo ->
                val cmp = runtime.newMethodCallBuilder().setObject(left).setObjectIsImplicit(false).setMethodInfo(compareTo)
                    .setParameterExpressions(listOf(right)).setConcreteReturnType(runtime.intParameterizedType())
                    .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
                return runtime.newBinaryOperatorBuilder().setLhs(cmp).setRhs(runtime.intZero())
                    .setOperator(comparisonToZero).setPrecedence(runtime.precedenceRelational())
                    .setParameterizedType(runtime.booleanParameterizedType()).setSource(runtime.noSource()).build()
            }
        }
        // referential identity `a === b`/`a !== b` -> the CST Equals node (== operator = reference equality)
        if (expression.operationToken == KtTokens.EQEQEQ) return runtime.newEquals(left, right)
        if (expression.operationToken == KtTokens.EXCLEQEQEQ) return logicalNot(runtime.newEquals(left, right))
        // Structural equality on objects: Kotlin `a == b` maps to the value-equality `a.equals(b)` call
        // (`!=` negated) -- the CST Equals node is REFERENCE identity (Kotlin `===`), so it must not be used
        // for `==`. APPROXIMATION (accepted, documented): Kotlin's `==` is null-safe -- really
        // `if (a == null) b == null else a.equals(b)` -- but we emit the plain `a.equals(b)` call. That is
        // exact when the receiver is non-null and drops only the null short-circuit otherwise; adequate for
        // modification/immutability analysis, which cares about the equals call, not the null guard.
        // A literal-null operand (`a == null`) is itself a reference null-check, so it maps to the Equals
        // node instead. Numeric `==` keeps the primitive equalsOperatorInt path (handled below).
        if (!numeric && (expression.operationToken == KtTokens.EQEQ || expression.operationToken == KtTokens.EXCLEQ)) {
            val negate = expression.operationToken == KtTokens.EXCLEQ
            val nullComparison = left is NullConstant || right is NullConstant
            val equality: Expression? = if (nullComparison) runtime.newEquals(left, right) else {
                val leftType = receiverTypeInfo(expression.left, method)
                leftType?.let { resolveCallee(it, "equals", listOf(right)) }?.let { equals ->
                    runtime.newMethodCallBuilder().setObject(left).setObjectIsImplicit(false).setMethodInfo(equals)
                        .setParameterExpressions(listOf(right)).setConcreteReturnType(runtime.booleanParameterizedType())
                        .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
                }
                // a left operand with no `equals` to bind to -- a type parameter, or `Any?` against the predefined
                // java.lang.Object, which carries none of kotlin.Any's members -- is what kotlinc compiles every
                // nullable `==` to: `Intrinsics.areEqual(a, b)`, null-safe (Exposed's `raw == NotInitializedValue`,
                // `currentValue != value`, maddi#220). ⛔ Not for two primitives (`a == b == c` on booleans): that is
                // Java's own `==`, below.
                    ?: if (left.parameterizedType().isPrimitiveExcludingVoid && right.parameterizedType().isPrimitiveExcludingVoid) null
                    else staticCallOn("kotlin.jvm.internal.Intrinsics", "areEqual", listOf(left, right))
                        ?: staticCallOn("java.util.Objects", "equals", listOf(left, right))
            }
            if (equality != null) return if (negate) logicalNot(equality) else equality
        }
        // `==` between two non-numeric primitives (booleans): Java's primitive `==`, which its parser builds with the
        // object-equality operator since the operands are not numeric -- there is no `equals` to call on a boolean
        val primitives = left.parameterizedType().isPrimitiveExcludingVoid && right.parameterizedType().isPrimitiveExcludingVoid
        if (!numeric && primitives && (expression.operationToken == KtTokens.EQEQ || expression.operationToken == KtTokens.EXCLEQ)) {
            val operator = if (expression.operationToken == KtTokens.EQEQ) runtime.equalsOperatorObject()
            else runtime.notEqualsOperatorObject()
            return runtime.newBinaryOperatorBuilder().setLhs(left).setRhs(right).setOperator(operator)
                .setPrecedence(runtime.precedenceEquality()).setParameterizedType(runtime.booleanParameterizedType())
                .setSource(runtime.noSource()).build()
        }
        val opAndPrecedence = when (expression.operationToken) {
            KtTokens.PLUS -> when {
                stringPlus -> runtime.plusOperatorString() to runtime.precedenceAdditive()
                numeric -> runtime.plusOperatorInt() to runtime.precedenceAdditive()
                else -> null
            }
            KtTokens.MINUS -> if (numeric) runtime.minusOperatorInt() to runtime.precedenceAdditive() else null
            KtTokens.MUL -> if (numeric) runtime.multiplyOperatorInt() to runtime.precedenceMultiplicative() else null
            KtTokens.DIV -> if (numeric) runtime.divideOperatorInt() to runtime.precedenceMultiplicative() else null
            KtTokens.PERC -> if (numeric) runtime.remainderOperatorInt() to runtime.precedenceMultiplicative() else null
            KtTokens.LT -> if (numeric) runtime.lessOperatorInt() to runtime.precedenceRelational() else null
            KtTokens.GT -> if (numeric) runtime.greaterOperatorInt() to runtime.precedenceRelational() else null
            KtTokens.LTEQ -> if (numeric) runtime.lessEqualsOperatorInt() to runtime.precedenceRelational() else null
            KtTokens.GTEQ -> if (numeric) runtime.greaterEqualsOperatorInt() to runtime.precedenceRelational() else null
            KtTokens.EQEQ -> if (numeric) runtime.equalsOperatorInt() to runtime.precedenceEquality() else null
            KtTokens.EXCLEQ -> if (numeric) runtime.notEqualsOperatorInt() to runtime.precedenceEquality() else null
            KtTokens.ANDAND -> runtime.andOperatorBool() to runtime.precedenceLogicalAnd()
            KtTokens.OROR -> runtime.orOperatorBool() to runtime.precedenceLogicalOr()
            else -> null
        } ?: return operatorFunctionCall(expression, left, right, method)
        val (operator, precedence) = opAndPrecedence
        val resultType = callType(expression, operator, method)
        return runtime.newBinaryOperatorBuilder()
            .setLhs(left).setRhs(right).setOperator(operator)
            .setPrecedence(precedence).setParameterizedType(resultType)
            .setSource(runtime.noSource()).build()
    }

    private fun KaSession.floatingRangeMembership(expression: KtBinaryExpression, value: Expression, method: MethodInfo,
                                                  locals: Map<String, Variable>): Expression? {
        if (expression.operationToken != KtTokens.IN_KEYWORD && expression.operationToken != KtTokens.NOT_IN) return null
        val range = (expression.right?.let { unannotated(it) } as? KtBinaryExpression)
            ?.takeIf { it.operationToken == KtTokens.RANGE } ?: return null
        if (!isStableReference(expression.left ?: return null)) return null
        val low = range.left?.let { convertExpression(it, method, locals) } ?: return null
        val high = range.right?.let { convertExpression(it, method, locals) } ?: return null
        if (listOf(value, low, high).any { !it.parameterizedType().let { t -> t.isDouble || t.isFloat } }) return null
        fun compare(l: Expression, r: Expression) = runtime.newBinaryOperatorBuilder().setLhs(l).setRhs(r)
            .setOperator(runtime.lessEqualsOperatorInt()).setPrecedence(runtime.precedenceRelational())
            .setParameterizedType(runtime.booleanParameterizedType()).setSource(runtime.noSource()).build()
        val within = runtime.newBinaryOperatorBuilder()
            .setLhs(compare(low, value)).setRhs(compare(convertExpression(expression.left!!, method, locals), high))
            .setOperator(runtime.andOperatorBool()).setPrecedence(runtime.precedenceLogicalAnd())
            .setParameterizedType(runtime.booleanParameterizedType()).setSource(runtime.noSource()).build()
        return if (expression.operationToken == KtTokens.NOT_IN) logicalNot(within) else within
    }

    /**
     * Fallback for a binary expression that is not a built-in operator: an overloaded operator
     * (`a + b` → `a.plus(b)`) or a named infix call (`a foo b` → `a.foo(b)`). The Kotlin operator-function
     * name is fixed per token; an infix call uses the reference name. Resolved on the left operand's type.
     */
    /**
     * `p = v` that the assignment compiler plugin resolved to a call of `assign`, not a write. ⚠ The plugin rewrites
     * the FIR, so `resolveToCall` on the PSI finds no call at all; the `=` itself resolves to the `assign` function.
     */
    private fun KaSession.isPluginAssignment(statement: KtBinaryExpression): Boolean =
        statement.operationToken == KtTokens.EQ && pluginAssign(statement) != null

    private fun KaSession.pluginAssign(statement: KtBinaryExpression): KaNamedFunctionSymbol? =
        statement.operationReference.mainReference?.resolveToSymbols()?.singleOrNull()
            ?.let { it as? KaNamedFunctionSymbol }?.takeIf { it.name.asString() == "assign" }

    /** The function a binary operator calls: what the expression resolves to, or the plugin's `assign`. */
    private fun KaSession.operatorSymbol(expression: KtBinaryExpression): KaFunctionSymbol? =
        expression.resolveToCall()?.singleFunctionCallOrNull()?.symbol
            ?: if (expression.operationToken == KtTokens.EQ) pluginAssign(expression) else null

    private fun KaSession.operatorFunctionCall(expression: KtBinaryExpression, left: Expression, right: Expression,
                                               method: MethodInfo): Expression {
        val symbol = operatorSymbol(expression)
        return withJvmName(symbol?.callableId?.callableName?.asString(), symbol) {
            resolvedOperatorFunctionCall(expression, left, right, method)
        }
    }

    private fun KaSession.resolvedOperatorFunctionCall(expression: KtBinaryExpression, left: Expression, right: Expression,
                                                       method: MethodInfo): Expression {
        val functionName = when (expression.operationToken) {
            KtTokens.PLUS -> "plus"
            KtTokens.MINUS -> "minus"
            KtTokens.MUL -> "times"
            KtTokens.DIV -> "div"
            KtTokens.PERC -> "rem"
            KtTokens.IDENTIFIER -> unaliased(expression.operationReference.getReferencedName(), expression) // infix
            KtTokens.EQ -> "assign".takeIf { isPluginAssignment(expression) } // the assignment compiler plugin's
            else -> null
        } ?: return placeholder("k2-unsupported-operator:${expression.operationToken}", expression)
        val returnType = expression.expressionType?.let { mapType(it, method.typeInfo()) }
        // an infix @InlineOnly extension (`a contentEquals b`): the call kotlinc inlines, as for a written call
        if (expression.operationToken == KtTokens.IDENTIFIER) {
            (expression.resolveToCall()?.singleFunctionCallOrNull()?.symbol as? KaNamedFunctionSymbol)
                ?.takeIf { it.receiverParameter != null }
                ?.let { inlineOnlyCall(it, left, listOf(right), null, method, mapOf()) }
                ?.let { return it }
        }
        // `a xor b`, `x shl 2`: an infix MEMBER of a primitive class is the Java operator, which the Java front end
        // maps to the `…OperatorInt` operator whatever the operands' type (`^` on booleans included)
        val owner = expression.operationReference.resolveToCall()?.singleFunctionCallOrNull()?.symbol?.callableId?.classId
        if (owner != null && owner.packageFqName.asString() == "kotlin" && owner.shortClassName.asString() in KOTLIN_PRIMITIVES) {
            when (functionName) {
                "xor" -> runtime.xorOperatorInt() to runtime.precedenceBitwiseXor()
                "and" -> runtime.andOperatorInt() to runtime.precedenceBitwiseAnd()
                "or" -> runtime.orOperatorInt() to runtime.precedenceBitwiseOr()
                "shl" -> runtime.leftShiftOperatorInt() to runtime.precedenceShift()
                "shr" -> runtime.signedRightShiftOperatorInt() to runtime.precedenceShift()
                "ushr" -> runtime.unsignedRightShiftOperatorInt() to runtime.precedenceShift()
                // `pair.second + 1` with `Pair<*, Int>`: the operand is a boxed Integer to the CST, and Java unboxes
                "plus" -> runtime.plusOperatorInt() to runtime.precedenceAdditive()
                "minus" -> runtime.minusOperatorInt() to runtime.precedenceAdditive()
                "times" -> runtime.multiplyOperatorInt() to runtime.precedenceMultiplicative()
                "div" -> runtime.divideOperatorInt() to runtime.precedenceMultiplicative()
                "rem" -> runtime.remainderOperatorInt() to runtime.precedenceMultiplicative()
                else -> null
            }?.let { (operator, precedence) ->
                return runtime.newBinaryOperatorBuilder().setLhs(left).setRhs(right).setOperator(operator)
                    .setPrecedence(precedence).setParameterizedType(returnType ?: operator.returnType())
                    .setSource(runtime.noSource()).build()
            }
        }
        left.parameterizedType().typeInfo()?.let { resolveCallee(it, functionName, listOf(right)) }?.let { callee ->
            return runtime.newMethodCallBuilder()
                .setObject(left).setObjectIsImplicit(false).setMethodInfo(callee)
                .setParameterExpressions(listOf(right))
                .setConcreteReturnType(returnType?.takeUnless { callee.returnType().isVoid } ?: callee.returnType())
                .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
        }
        // ⛔ An operator or infix function declared as an EXTENSION is not a member of the left operand's
        // type, so the lookup above can never find it: `"a" to 1` failed while `"a".to(1)` resolved, the
        // same call written two ways. It routes to the facade exactly as `extensionCall` routes a written
        // call, with the left operand as argument 0.
        // ⚠ Measured on detekt: `to` was the single biggest placeholder kind (347) once `mapOf(…)` started
        // resolving and stopped swallowing its arguments.
        extensionOperatorCall(expression, functionName, left, right, returnType)?.let { return it }
        return placeholder("k2-unresolved-operator:$functionName", expression)
    }

    /**
     * `a <op> b` where the operator/infix function is a library EXTENSION: `Facade.op(a, b)`.
     * ⚠ The symbol comes from `resolveToCall` on the binary expression — an operator IS a call — rather
     * than from `resolveSymbol` on the operation reference, which is a different experimental overload that
     * this module's opt-in does not cover.
     */
    private fun KaSession.extensionOperatorCall(expression: KtBinaryExpression, functionName: String,
                                                left: Expression, right: Expression,
                                                returnType: ParameterizedType?): Expression? {
        val symbol = operatorSymbol(expression) as? KaNamedFunctionSymbol ?: return null
        if (symbol.receiverParameter == null) return null
        val facade = extensionFacade(symbol) ?: with(typeMapper) { loadLibraryFacadeFor(symbol) } ?: return null
        val facadeArgs = listOf(left, right)
        val callee = resolveCallee(facade, functionName, facadeArgs) ?: return null
        return runtime.newMethodCallBuilder()
            .setObject(staticQualifier(facade))
            .setObjectIsImplicit(false).setMethodInfo(callee)
            .setParameterExpressions(facadeArgs)
            .setConcreteReturnType(returnType?.takeUnless { callee.returnType().isVoid } ?: callee.returnType())
            .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
    }

    /** The synthetic extension-receiver parameter (`$receiver`) of an extension method, or null. */
    private fun receiverParam(method: MethodInfo): ParameterInfo? =
        method.parameters().firstOrNull()?.takeIf { it.name() == "\$receiver" }

    /** Resolve a bare name: a local, else a parameter, else a field (locals shadow params shadow fields). */
    /** Does K2 resolve [reference] to a member of a lambda's or an extension function's receiver (not a class's `this`)? */
    @OptIn(KaExperimentalApi::class)
    private fun KaSession.readsAReceiverMember(reference: KtNameReferenceExpression): Boolean {
        val access = reference.resolveToCall()?.successfulVariableAccessCall() ?: return false
        val implicit = generateSequence(access.partiallyAppliedSymbol.dispatchReceiver) { (it as? KaSmartCastedReceiverValue)?.original }
            .filterIsInstance<KaImplicitReceiverValue>().firstOrNull() ?: return false
        return implicit.symbol is KaReceiverParameterSymbol
    }

    /**
     * Whether the bare name [reference] reads a PROPERTY through its field (a @JvmField, a `const`): an inherited one is
     * the superclass's field, even when a method of the getter's name exists. fernflower's `@JvmField var first` beside
     * an explicit `fun getFirst() { checkCanceled(); return first }`: `lst.add(first)` in a subclass read as
     * `this.getFirst()`, and every getSequentialObjects() as modifying (maddi-mod#145).
     */
    private fun KaSession.readAsInheritedField(reference: KtNameReferenceExpression): Boolean =
        reference.mainReference.resolveToSymbol() is KaPropertySymbol && readAsField(reference)

    /** [fieldFirst]: an inherited field before a getter, see [readAsInheritedField]. */
    private fun resolveReference(name: String, method: MethodInfo, locals: Map<String, Variable>,
                                 fieldFirst: Boolean = false): Expression? {
        locals[name]?.let { return variableExpression(it) }
        method.parameters().firstOrNull { it.name() == name }?.let { return variableExpression(it) }
        method.typeInfo().fields().firstOrNull { it.name() == name }?.let { field ->
            return variableExpression(if (field.isStatic || !method.isStatic) runtime.newFieldReference(field)
                                      else runtime.newFieldReference(field, self(method), field.type()))
        }
        // unqualified access to a member of the extension receiver: `name` means `$receiver.name`
        receiverParam(method)?.let { receiver ->
            receiver.parameterizedType().typeInfo()?.fields()?.firstOrNull { it.name() == name }?.let { field ->
                return runtime.newVariableExpressionBuilder()
                    .setVariable(runtime.newFieldReference(field, variableExpression(receiver), field.type()))
                    .setSource(runtime.noSource()).build()
            }
        }
        // a field of an enclosing type accessed from a (non-static) inner class: `label` -> `Outer.this.label`; a static
        // one of any enclosing type: `Outer.label`
        var enclosing = method.typeInfo().compilationUnitOrEnclosingType()
        while (enclosing.isRight) {
            val outer = enclosing.right
            outer.fields().firstOrNull { it.name() == name }?.let { field ->
                // a static one needs no instance: a companion's `const val`, declared on its enclosing class (#73)
                if (field.isStatic) return staticFieldRef(field, outer)
                val outerThis = variableExpression(runtime.newThis(outer.asParameterizedType(), outer, false))
                return variableExpression(runtime.newFieldReference(field, outerThis, field.type()))
            }
            enclosing = outer.compilationUnitOrEnclosingType()
        }
        if (fieldFirst && !method.isStatic) inheritedField(method.typeInfo(), name)?.let { field ->
            return variableExpression(runtime.newFieldReference(field, self(method), field.type()))
        }
        // a property with no backing field (interface/abstract/computed) accessed unqualified: `name` in a
        // default method means `this.getName()` -- resolve the accessor on the enclosing type via `this`
        if (!method.isStatic || singleton(method.typeInfo()) != null) resolveAccessor(method.typeInfo(), name)?.let { accessor ->
            // a STATIC one is read on the type: a bare `entries` in a member of its own enum is `E.getEntries()`, and
            // `this.getEntries()` made prep isolate the method (maddi-kotlin-demo Color.next(), 2026-10-27)
            return accessorCall(if (accessor.isStatic) staticQualifier(method.typeInfo()) else self(method), accessor)
        }
        // a field INHERITED from a superclass: `modCount` in a subclass of java.util.AbstractList
        if (!method.isStatic) inheritedField(method.typeInfo(), name)?.let { field ->
            return variableExpression(runtime.newFieldReference(field, self(method), field.type()))
        }
        return null
    }

    /**
     * A non-private field named [name] of a superclass of [type], nearest first; null if none. ⚠ LAST, after every
     * other way a name resolves: a source type's own fields are all its lookups used to search, so an inherited Java
     * field (`AbstractList.modCount`, AssertJ's `actual`) became a placeholder. A Kotlin property of a supertype is
     * NOT found here first -- its field is private, or, on a library type, it has an accessor that resolved before
     * this runs -- so nothing that resolved before resolves differently now.
     */
    private fun inheritedField(type: TypeInfo, name: String): FieldInfo? {
        var parent = type.parentClass()?.bestTypeInfo()
        val seen = HashSet<TypeInfo>()
        while (parent != null && seen.add(parent) && !parent.isJavaLangObject) {
            parent.fields().firstOrNull { it.name() == name && !it.access().isPrivate }?.let { return it }
            parent = parent.parentClass()?.bestTypeInfo()
        }
        return null
    }

    /**
     * What `this` is in [method]: `this`, but in a static function of an `object` (`@JvmStatic`, see
     * KotlinScan.isJvmStatic) the object's `INSTANCE`, which is how kotlinc compiles it.
     */
    private fun self(method: MethodInfo): Expression {
        val type = method.typeInfo()
        if (method.isStatic) singleton(type)?.let { return singletonAccess(type, it) }
        return variableExpression(runtime.newThis(type.asParameterizedType()))
    }

    /** An `object`'s `INSTANCE` field, or null. */
    private fun singleton(type: TypeInfo): FieldInfo? = type.fields().firstOrNull { it.name() == "INSTANCE" && it.isStatic }

    internal fun variableExpression(variable: Variable): Expression =
        runtime.newVariableExpressionBuilder().setVariable(variable).setSource(runtime.noSource()).build()

    /**
     * The delegate read, for a member (`this.x$delegate`) and a local (`x$delegate`) alike. Kotlin's convention is
     * the `getValue(thisRef, property)` operator, which is what a hand-written delegate declares; `kotlin.Lazy` — the
     * `by lazy` case — declares `val value` instead, a FIELD in the K2-built model, so `x$delegate.value` is the
     * spelling there. The `KProperty` argument of the operator form is not modelled; `null` stands in for it.
     * Null when the delegate type offers none of the three.
     */
    internal fun delegateGetValue(delegate: Expression, thisRef: Expression, type: ParameterizedType): Expression? {
        val delegateType = delegate.parameterizedType().typeInfo()
        delegateType?.methods()?.firstOrNull { it.name() == "getValue" && it.parameters().size == 2 }?.let { getValue ->
            return runtime.newMethodCallBuilder()
                .setObject(delegate).setObjectIsImplicit(false).setMethodInfo(getValue)
                .setParameterExpressions(listOf(thisRef, runtime.nullConstant()))
                .setConcreteReturnType(type).setTypeArguments(listOf()).setSource(runtime.noSource()).build()
        }
        delegateType?.fields()?.firstOrNull { it.name() == "value" }?.let { valueField ->
            return runtime.newVariableExpressionBuilder()
                .setVariable(runtime.newFieldReference(valueField, delegate, type))
                .setSource(runtime.noSource()).build()
        }
        // ⛔ the CLASS-FILE `kotlin.Lazy` has neither: it is an interface whose `val value` is the abstract getter
        // `getValue()`, which is what kotlinc calls. Which model a run holds depends on who loaded `Lazy` first, so
        // on detekt ten `by lazy` reads fell through both branches above
        (delegateType?.let { typeMapper.withMembers(it) } ?: delegateType)?.methods()
            ?.firstOrNull { it.name() == "getValue" && it.parameters().isEmpty() }?.let { getValue ->
                return runtime.newMethodCallBuilder()
                    .setObject(delegate).setObjectIsImplicit(false).setMethodInfo(getValue)
                    .setParameterExpressions(listOf()).setConcreteReturnType(type).setTypeArguments(listOf())
                    .setSource(runtime.noSource()).build()
            }
        return null
    }

    /** The delegate write, `x$delegate.setValue(thisRef, null, value)`; null when the delegate has no setValue. */
    internal fun delegateSetValue(delegate: Expression, thisRef: Expression, value: Expression): Expression? {
        val setValue = delegate.parameterizedType().typeInfo()?.methods()
            ?.firstOrNull { it.name() == "setValue" && it.parameters().size == 3 } ?: return null
        return runtime.newMethodCallBuilder()
            .setObject(delegate).setObjectIsImplicit(false).setMethodInfo(setValue)
            .setParameterExpressions(listOf(thisRef, runtime.nullConstant(), value))
            .setConcreteReturnType(runtime.voidParameterizedType())
            .setTypeArguments(listOf()).setSource(runtime.noSource()).build()
    }

    /**
     * An enum entry's field initializer, `new E(args)`, as the Java front end builds `A(true, "s")` (#53). The entry's
     * `A(1)` is a super-type call to the enum's constructor; its arguments are ordered and defaulted as any call's
     * ([callArguments]). An entry with no parentheses calls the constructor with none. A null result means the
     * constructor could not be matched; the caller leaves a named placeholder, never a silent empty initializer.
     */
    internal fun KaSession.enumEntryInitializer(entry: org.jetbrains.kotlin.psi.KtEnumEntry, owner: TypeInfo,
                                                context: MethodInfo): Expression {
        val call = entry.initializerList?.initializers?.firstOrNull() as? KtSuperTypeCallEntry
        // without parentheses there is no call to resolve: the constructor every parameter of which can be omitted
        val symbol = call?.resolveToCall()?.singleFunctionCallOrNull()?.symbol
            ?: (entry.containingClassOrObject?.symbol as? KaNamedClassSymbol)?.declaredMemberScope?.constructors
                ?.firstOrNull { c -> c.valueParameters.all { it.hasDefaultValue } }
        val arguments = symbol?.let { callArguments(call, it, context, emptyMap()) }
            ?: Arguments(call?.valueArguments.orEmpty().mapNotNull { va ->
                va.getArgumentExpression()?.let { convertExpression(it, context, emptyMap()) } }, null)
        val constructor = arguments.defaults
            ?: members(owner).constructors().firstOrNull { !it.isSynthetic && it.parameters().size == arguments.expressions.size }
            // a VARARG constructor, its arguments written out as a varargs call's are (`ORACLE("a", "b", "c")` for
            // `enum class E(vararg val prefixes: String)`, Exposed's MigrationGenerator.SupportedImage)
            ?: members(owner).constructors().firstOrNull { !it.isSynthetic && it.isVarargs
                && arguments.expressions.size >= it.parameters().size - 1 }
            ?: return placeholder("k2-enum-entry-constructor:${entry.name}", entry)
        // `B(2) { override fun g() = 9 }`: kotlinc compiles the body to a subclass of the enum; as a Java enum constant
        // with a body, an anonymous subtype of E, its members converted as an `object :` expression's are
        val body = entry.body?.let {
            (entry.symbol as? org.jetbrains.kotlin.analysis.api.symbols.KaEnumEntrySymbol)?.enumEntryInitializer
        }?.let { initializer ->
            val anon = runtime.newAnonymousType(owner, owner.builder().getAndIncrementAnonymousTypes())
            anon.builder().setTypeNature(runtime.typeNatureClass()).setAccess(runtime.accessPrivate())
                .setEnclosingMethod(context).setParentClass(owner.asParameterizedType())
            initializer.declaredMemberScope.declarations.filterIsInstance<KaPropertySymbol>()
                .forEach { property -> with(memberConverter) { buildAnonProperty(anon, property) } }
            with(memberConverter) {
                buildAnonMethods(anon, initializer.declaredMemberScope.declarations.filterIsInstance<KaNamedFunctionSymbol>().toList(),
                    emptyMap())
            }
            with(memberConverter) { finishAnonMembers(anon, entry, emptyMap()) }
            anon.builder().commit()
            anon
        }
        return runtime.newConstructorCallBuilder()
            .setAnonymousClass(body)
            .setConstructor(constructor)
            .setConcreteReturnType(owner.asParameterizedType())
            .setParameterExpressions(arguments.expressions)
            .setDiamond(runtime.diamondNo())
            .setTypeArguments(listOf())
            .setSource(runtime.noSource())
            .build()
    }

    /**
     * A LOCAL delegated property (`val x by lazy { 5 }`, #52): the declaration → its `x$delegate` local and the
     * property's own type. Keyed by the declaration, not the name, so shadowing cannot confuse two of them.
     */
    private val delegatedLocals = mutableMapOf<KtProperty, Pair<LocalVariable, ParameterizedType>>()

    /**
     * <b>A `var` a lambda assigns is a `Ref` holder (#72)</b>, as kotlinc compiles it: `var n = 0; xs.forEach { n++ }`
     * is `Ref.IntRef n = new Ref.IntRef(); n.element = 0;`, and every read and write of `n`, in the function and in its
     * lambdas, is one of `n.element`. The CST models a lambda as a lambda, inline function or not, and the analysis
     * follows a write to a field of a captured final holder; an assignment to the enclosing function's own local, which
     * Java cannot write, it did not see, so after `forEach { n++ }` the function's `n` was still 0. The name binds to
     * the element in [locals] -- what every read and write, and every lambda's copy of the scope, resolves -- and the
     * declared local is the holder. The initial value is assigned by a second statement, which [loweredStatements] and
     * [convertHoisting] append ([pendingRefInits]).
     */
    private fun KaSession.refHolderCreation(statement: KtProperty, name: String, type: ParameterizedType,
                                            initializer: Expression, locals: MutableMap<String, Variable>): Statement? {
        if (!isAssignedInACapture(statement)) return null
        val (holderType, element, constructor) = refHolder(type) ?: return null
        val newHolder = runtime.newConstructorCallBuilder().setSource(runtime.noSource()).setConstructor(constructor)
            .setConcreteReturnType(holderType).setDiamond(runtime.diamondNo()).setParameterExpressions(listOf()).build()
        val holder = hiding(runtime.newLocalVariable(name, holderType, newHolder), statement, locals)
        val elementRef = runtime.newFieldReference(element, variableExpression(holder) as VariableExpression, type)
        locals[name] = elementRef
        localDeclared(statement, holder)
        if (!(initializer is EmptyExpression && !isPlaceholder(initializer))) {
            val assignment = runtime.newAssignmentBuilder().setTarget(variableExpression(elementRef) as VariableExpression).setValue(initializer)
                .setSource(runtime.noSource()).build()
            pendingRefInits[statement] = runtime.newExpressionAsStatement(assignment)
        }
        val dsb = runtime.newDetailedSourcesBuilder()
        statement.nameIdentifier?.let { nameId ->
            val nameSource = source(nameId, "-")
            dsb.put(holder.simpleName(), nameSource).put(holder, nameSource)
        }
        return runtime.newLocalVariableCreation(holder).withSource(runtime.noSource().withDetailedSources(dsb.build()))
    }

    /** The `n.element = v` of a `Ref` holder declared by a statement, appended after it (see [refHolderCreation]). */
    private val pendingRefInits = java.util.IdentityHashMap<KtExpression, Statement>()

    private fun withRefInit(statement: KtExpression, converted: List<Statement>, index: String): List<Statement> =
        pendingRefInits.remove(statement)?.let { converted + indexed(it, "$index.~") } ?: converted

    private val assignedInACapture = java.util.IdentityHashMap<KtProperty, Boolean>()

    /**
     * Whether a lambda, a local function or an `object :` declared after the local `var` [statement], in its scope,
     * assigns it (`=`, a compound assignment, `++`/`--`).
     */
    private fun KaSession.isAssignedInACapture(statement: KtProperty): Boolean = assignedInACapture.getOrPut(statement) {
        if (!statement.isLocal || !statement.isVar) return@getOrPut false
        val scope = statement.parent ?: return@getOrPut false
        val name = statement.name ?: return@getOrPut false
        val symbol = statement.symbol
        PsiTreeUtil.collectElementsOfType(scope, KtNameReferenceExpression::class.java).any { reference ->
            reference.getReferencedName() == name && isAssignmentTarget(reference) && crossesACapture(reference, scope) { isLoweredLiteral(it) }
                && reference.mainReference.resolveToSymbol() == symbol
        }
    }

    private fun isAssignmentTarget(reference: KtNameReferenceExpression): Boolean =
        when (val parent = reference.parent) {
            is KtBinaryExpression -> parent.left === reference && parent.operationToken in KtTokens.ALL_ASSIGNMENTS
            is KtUnaryExpression -> parent.baseExpression === reference
                && (parent.operationToken == KtTokens.PLUSPLUS || parent.operationToken == KtTokens.MINUSMINUS)
            else -> false
        }

    private fun crossesACapture(reference: KtExpression, scope: com.intellij.psi.PsiElement,
                                lowered: (KtFunctionLiteral) -> Boolean): Boolean =
        generateSequence(reference.parent) { it.parent }.takeWhile { it !== scope }
            .any { it is KtFunctionLiteral && !lowered(it) || it is KtNamedFunction || it is KtClassOrObject }

    /**
     * `kotlin.jvm.internal.Ref.IntRef` (and the other primitives') or `Ref.ObjectRef<T>` for a local of [type], with
     * its `element` field and no-argument constructor; null without the stdlib.
     */
    private fun KaSession.refHolder(type: ParameterizedType): Triple<ParameterizedType, FieldInfo, MethodInfo>? {
        val simple = when {
            type.arrays() > 0 -> "ObjectRef"
            type == runtime.intParameterizedType() -> "IntRef"
            type == runtime.longParameterizedType() -> "LongRef"
            type == runtime.shortParameterizedType() -> "ShortRef"
            type == runtime.byteParameterizedType() -> "ByteRef"
            type == runtime.charParameterizedType() -> "CharRef"
            type == runtime.floatParameterizedType() -> "FloatRef"
            type == runtime.doubleParameterizedType() -> "DoubleRef"
            type == runtime.booleanParameterizedType() -> "BooleanRef"
            else -> "ObjectRef"
        }
        val symbol = findClass(org.jetbrains.kotlin.name.ClassId.fromString("kotlin/jvm/internal/Ref.$simple"))
            as? KaNamedClassSymbol ?: return null
        val refType = with(typeMapper) { loadLibraryClass(symbol) }?.let { members(it) } ?: return null
        val element = refType.fields().firstOrNull { it.name() == "element" } ?: return null
        val constructor = refType.constructors().firstOrNull { it.parameters().isEmpty() } ?: return null
        val holderType = if (simple == "ObjectRef") runtime.newParameterizedType(refType, listOf(type.ensureBoxed(runtime)))
                         else refType.asParameterizedType()
        return Triple(holderType, element, constructor)
    }

    private fun KaSession.delegatedLocal(expression: KtNameReferenceExpression): Pair<LocalVariable, ParameterizedType>? {
        if (delegatedLocals.isEmpty()) return null
        val declaration = expression.mainReference.resolveToSymbol()?.psi as? KtProperty ?: return null
        return delegatedLocals[declaration]
    }
}

