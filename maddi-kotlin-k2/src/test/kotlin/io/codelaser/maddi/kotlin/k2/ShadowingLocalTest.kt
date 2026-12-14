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

import io.codelaser.maddi.cst.api.expression.ConstructorCall
import io.codelaser.maddi.cst.api.info.MethodInfo
import io.codelaser.maddi.cst.api.info.TypeInfo
import io.codelaser.maddi.cst.api.variable.LocalVariable
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * CodeLaser/maddi#241: a local that HIDES a visible local gets a shadow index, so that the two, equal by name, are two
 * variables to the analysis (`x'1`), while both print as `x`. Kotlin hides more than Java: besides a local of an
 * object's method (jenkins' `Launcher.decorateByEnv` shape), a lambda's, a local function's, and one of an inner block
 * of the same function, also once an inlined scope function or `forEach` has moved it there. Sibling blocks hide
 * nothing.
 */
class ShadowingLocalTest : KotlinScanTestBase() {

    private val types: List<TypeInfo> by lazy {
        KotlinScan(runtime, sourceSet).parse("shl/Shl.kt", """
            package shl
            fun <R> scoped(block: () -> R): R = block()
            class C {
                fun objectMethod(xs: List<StringBuilder>): Runnable {
                    val env = StringBuilder()
                    return object : Runnable { override fun run() { for (env in xs) env.append("i"); env.append("o") } }
                }
                fun lambda(a: StringBuilder) { val y = StringBuilder(); scoped { val y = StringBuilder(); y.append(a) }; y.append("o") }
                fun localFun() { val x = StringBuilder(); fun g() { val x = StringBuilder(); x.append("g") }; g(); x.append("o") }
                fun nestedBlock(c: Boolean) { val x = StringBuilder(); if (c) { val x = StringBuilder(); x.append("i") }; x.append("o") }
                fun twice(c: Boolean) {
                    val x = StringBuilder()
                    if (c) { val x = StringBuilder(); scoped { val x = StringBuilder(); x.append("2") }; x.append("1") }
                    x.append("0")
                }
                fun inlinedLet(a: StringBuilder) { val x = StringBuilder(); a.let { val x = StringBuilder(); x.append(it) }; x.append("o") }
                fun inlinedForEach() { val x = StringBuilder(); scoped { listOf(StringBuilder()).forEach { x -> x.append("p") } }; x.append("o") }
                fun capturedVar(xs: List<Int>) { var n = 0; xs.forEach { n += it }; scoped { val n = StringBuilder(); n.append("i") } }
                fun siblings(c: Boolean) { if (c) { val x = StringBuilder(); x.append("a") } else { val x = StringBuilder(); x.append("b") } }
            }
            """.trimIndent() + "\n")
    }

    private fun method(name: String): MethodInfo = types.flatMap { it.recursiveSubTypeStream().toList() }
        .first { it.simpleName() == "C" }.methods().first { it.name() == name }

    /** The locals of [m]'s body, lambdas included, by fully qualified name; then those of an object's methods. */
    private fun locals(m: MethodInfo): String {
        val anonymous = ArrayList<MethodInfo>()
        m.methodBody().visit { e -> if (e is ConstructorCall && e.anonymousClass() != null) anonymous.addAll(e.anonymousClass().methods()); true }
        return (listOf(m) + anonymous).joinToString(" | ") { mi ->
            mi.methodBody().variableStreamDescend().filter { it is LocalVariable }.map { it.fullyQualifiedName() }
                .distinct().sorted().toList().joinToString(",")
        }
    }

    @Test
    fun hidingLocals() {
        val names = listOf("objectMethod", "lambda", "localFun", "nestedBlock", "twice", "inlinedLet", "inlinedForEach",
            "capturedVar", "siblings")
        assertEquals("""
            objectMethod:  | env,env'1
            lambda: y,y'1
            localFun: g,x,x'1
            nestedBlock: x,x'1
            twice: x,x'1,x'2
            inlinedLet: x,x'1
            inlinedForEach: x,x'1
            capturedVar: it,n,n'1
            siblings: x
            """.trimIndent(), names.joinToString("\n") { "$it: ${locals(method(it))}" })
    }

    @Test
    fun printedUnderTheirOwnName() {
        assertEquals("StringBuilder x=new StringBuilder(); if(c){StringBuilder x=new StringBuilder();x.append(\"i\");} x.append(\"o\");",
            method("nestedBlock").methodBody().statements().joinToString(" "))
    }
}
