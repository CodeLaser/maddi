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

import com.intellij.openapi.util.TextRange
import org.jetbrains.kotlin.kdoc.psi.impl.KDocName
import com.intellij.psi.PsiElement
import io.codelaser.maddi.cst.api.element.DetailedSources
import io.codelaser.maddi.cst.api.element.Source
import io.codelaser.maddi.cst.api.runtime.Runtime
import io.codelaser.maddi.cst.api.type.ParameterizedType
import org.jetbrains.kotlin.lexer.KtModifierKeywordToken
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtModifierListOwner
import org.jetbrains.kotlin.psi.KtNullableType
import org.jetbrains.kotlin.psi.KtTypeReference
import org.jetbrains.kotlin.psi.KtUserType

/**
 * Real 1-based source positions (end column inclusive — maddi's convention) for a PSI element, carrying
 * a statement [index]. Computed from the file's IntelliJ `Document` (line offsets cached, so O(log n) per
 * element); the K2 PSI gives every token a faithful `textRange`, which is what makes detailed sub-element
 * sources possible from this single parse. Falls back to an indexed `noSource()` for elements without a
 * document (e.g. synthetic ones). Shared by `KotlinScan` (declarations) and `KotlinBodyConverter` (bodies).
 */
internal fun sourceOf(runtime: Runtime, psi: PsiElement, index: String): Source =
    sourceOf(runtime, psi, psi.textRange, index)

/** Where a KDoc name spells its last segment: `subConfig` of `[Config.subConfig]`. */
internal fun nameSourceOf(runtime: Runtime, name: KDocName): Source =
    sourceOf(runtime, name, name.getNameTextRange().shiftRight(name.textRange.startOffset), "-")

/** The source of [range], absolute offsets in [psi]'s file. */
internal fun sourceOf(runtime: Runtime, psi: PsiElement, range: TextRange?, index: String): Source {
    val document = psi.containingFile?.viewProvider?.document ?: return runtime.noSource().withIndex(index)
    if (range == null) return runtime.noSource().withIndex(index)
    val lastOffset = (range.endOffset - 1).coerceAtLeast(range.startOffset) // inclusive last character
    val startLine = document.getLineNumber(range.startOffset)
    val endLine = document.getLineNumber(lastOffset)
    return runtime.newParserSource(index,
        startLine + 1, range.startOffset - document.getLineStartOffset(startLine) + 1,
        endLine + 1, lastOffset - document.getLineStartOffset(endLine) + 1)
}

/** Put `key -> position of [psi]` into this builder, if [psi] is present. */
internal fun DetailedSources.Builder.putPsi(runtime: Runtime, key: Any, psi: PsiElement?) {
    if (psi != null) put(key, sourceOf(runtime, psi, "-"))
}

/**
 * Record the source position of each EXPLICIT modifier keyword of [owner], keyed by the runtime modifier
 * object [mapper] maps it to (mirroring java-openjdk's `attachModifiers`: keyed by the same singleton the
 * builder holds). Modifiers that are implicit in Kotlin (e.g. the default `public`/`final`, or `val` as
 * finality) have no keyword, so they correctly get no source. A `null` from [mapper] is skipped.
 */
internal fun DetailedSources.Builder.attachModifiers(runtime: Runtime, owner: KtModifierListOwner,
                                                     mapper: Runtime.(KtModifierKeywordToken) -> Any?) {
    val modifierList = owner.modifierList ?: return
    KtTokens.MODIFIER_KEYWORDS_ARRAY.forEach { token ->
        val keyword = modifierList.getModifier(token) ?: return@forEach
        runtime.mapper(token)?.let { put(it, sourceOf(runtime, keyword, "-")) }
    }
}

/**
 * Record the position of [owner]'s `override` keyword, if it has one, under [DetailedSources.OVERRIDE]. It is a
 * modifier in Kotlin where Java has an annotation, so there is no modifier object for [attachModifiers] to key it by.
 */
internal fun DetailedSources.Builder.attachOverride(runtime: Runtime, owner: KtModifierListOwner) {
    val keyword = owner.modifierList?.getModifier(KtTokens.OVERRIDE_KEYWORD) ?: return
    put(DetailedSources.OVERRIDE, sourceOf(runtime, keyword, "-"))
}

/** A Kotlin visibility keyword to its runtime type modifier (shared shape; per-element families differ). */
private inline fun <T> KtModifierKeywordToken.visibility(pub: () -> T, priv: () -> T, prot: () -> T, internal: () -> T): T? =
    when (this) {
        KtTokens.PUBLIC_KEYWORD -> pub()
        KtTokens.PRIVATE_KEYWORD -> priv()
        KtTokens.PROTECTED_KEYWORD -> prot()
        KtTokens.INTERNAL_KEYWORD -> internal()
        else -> null
    }

internal fun Runtime.typeModifierFor(token: KtModifierKeywordToken): Any? =
    token.visibility(::typeModifierPublic, ::typeModifierPrivate, ::typeModifierProtected, ::typeModifierInternal)
        ?: when (token) {
            KtTokens.ABSTRACT_KEYWORD -> typeModifierAbstract()
            KtTokens.SEALED_KEYWORD -> typeModifierSealed()
            KtTokens.FINAL_KEYWORD -> typeModifierFinal()
            else -> null
        }

internal fun Runtime.methodModifierFor(token: KtModifierKeywordToken): Any? =
    token.visibility(::methodModifierPublic, ::methodModifierPrivate, ::methodModifierProtected, ::methodModifierInternal)
        ?: when (token) {
            KtTokens.ABSTRACT_KEYWORD -> methodModifierAbstract()
            KtTokens.FINAL_KEYWORD -> methodModifierFinal()
            else -> null
        }

internal fun Runtime.fieldModifierFor(token: KtModifierKeywordToken): Any? =
    token.visibility(::fieldModifierPublic, ::fieldModifierPrivate, ::fieldModifierProtected, ::fieldModifierInternal)
        ?: when (token) {
            KtTokens.FINAL_KEYWORD -> fieldModifierFinal()
            else -> null
        }

/**
 * Recursively detail a type reference (mirroring java-openjdk's `convertTree`): each nested type's
 * `TypeInfo` (or `TypeParameter` for a type variable) keyed to its identifier position, plus
 * `TYPE_ARGUMENT_COMMAS` per generic argument list (e.g. the comma in `Map<K, V>`). Shared by KotlinScan
 * (declarations) and KotlinBodyConverter (local variables).
 *
 * Each written type is also keyed BY ITSELF, the [ParameterizedType], to its whole text -- `Map<String, Broker>`,
 * qualifier and arguments included -- as java-openjdk keys it: a refactoring that replaces a written type, or one of
 * its arguments, splices that span (refactor-base `TypeArgumentSpans`). A nullable type is seen through: its span is
 * the type's without the `?`, so a replacement keeps it, as the C# front end does for `T?` and `T[]`.
 */
internal fun DetailedSources.Builder.putTypeReference(runtime: Runtime, type: ParameterizedType, typeReference: KtTypeReference?) {
    var element = typeReference?.typeElement
    while (element is KtNullableType) element = element.innerType
    val userType = element as? KtUserType ?: return
    putPsi(runtime, type, userType)
    val referenceExpression = userType.referenceExpression
    type.typeInfo()?.let { putPsi(runtime, it, referenceExpression) }
    type.typeParameter()?.let { putPsi(runtime, it, referenceExpression) }
    val argumentList = userType.typeArgumentList ?: return
    val commas = argumentList.node.getChildren(null).orEmpty()
        .filter { it.elementType == KtTokens.COMMA }.map { sourceOf(runtime, it.psi, "-") }
    if (commas.isNotEmpty()) putList(DetailedSources.TYPE_ARGUMENT_COMMAS, commas)
    argumentList.arguments.forEachIndexed { i, projection ->
        type.parameters().getOrNull(i)?.let { putTypeReference(runtime, it, projection.typeReference) }
    }
}
