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

import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.kdoc.psi.impl.KDocName
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtImportDirective
import org.jetbrains.kotlin.psi.KtImportList
import org.jetbrains.kotlin.psi.KtPackageDirective
import org.jetbrains.kotlin.psi.KtSimpleNameExpression
import org.jetbrains.kotlin.psi.KtTreeVisitorVoid

/**
 * The verdict on each import of a Kotlin file, for `ImportStatement.unused()`: true when nothing in the file spells
 * the name it brings in, false when something does, null for a star import (no name to look for).
 *
 * Neither kotlinc nor the Analysis API reports an unused import (it is an IDE inspection), so the verdict is read off
 * the file's own tree, conservatively: a name spelled anywhere outside the import list and the package directive --
 * code, a string template, a label, a KDoc link -- counts as a use, even one that resolves elsewhere. What Kotlin
 * uses WITHOUT spelling it is never reported: an import named after an operator or another convention (`plus`,
 * `getValue` for a delegate, `componentN` for destructuring, `iterator` for a `for`). A second identical import
 * (same name, same alias) is unused.
 */
internal object KotlinUnusedImports {

    private val CONVENTIONS = setOf(
        "plus", "minus", "times", "div", "rem", "mod", "rangeTo", "rangeUntil", "unaryPlus", "unaryMinus", "not",
        "inc", "dec", "contains", "get", "set", "invoke", "compareTo", "equals", "plusAssign", "minusAssign",
        "timesAssign", "divAssign", "remAssign", "modAssign", "iterator", "next", "hasNext", "getValue", "setValue",
        "provideDelegate")
    private val COMPONENT = Regex("component\\d+")

    fun verdicts(file: KtFile): Map<KtImportDirective, Boolean?> {
        val spelled = HashSet<String>()
        file.accept(object : KtTreeVisitorVoid() {
            override fun visitImportList(importList: KtImportList) {} // what is imported is not a use
            override fun visitPackageDirective(directive: KtPackageDirective) {}
            override fun visitSimpleNameExpression(expression: KtSimpleNameExpression) {
                spelled.add(expression.getReferencedName())
                super.visitSimpleNameExpression(expression)
            }
        })
        PsiTreeUtil.collectElementsOfType(file, KDocName::class.java).forEach { spelled.add(it.getNameText()) }
        val seen = HashSet<String>()
        return file.importDirectives.associateWith { directive ->
            val fqName = directive.importedFqName
            if (fqName == null || directive.isAllUnder) return@associateWith null
            val short = fqName.shortName().asString()
            if (!seen.add(fqName.asString() + " as " + directive.aliasName)) return@associateWith true
            if (short in CONVENTIONS || COMPONENT.matches(short)) return@associateWith false
            (directive.aliasName ?: short) !in spelled
        }
    }
}
