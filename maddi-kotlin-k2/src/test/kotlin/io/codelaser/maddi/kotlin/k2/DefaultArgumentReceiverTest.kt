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
import io.codelaser.maddi.cst.api.expression.MethodCall
import io.codelaser.maddi.cst.api.expression.VariableExpression
import io.codelaser.maddi.cst.api.info.MethodInfo
import io.codelaser.maddi.cst.api.info.TypeInfo
import io.codelaser.maddi.cst.api.statement.ReturnStatement
import io.codelaser.maddi.cst.api.variable.This
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * A member called without a receiver, on an implicit receiver that is not the class's own `this`, and omitting an
 * argument. The object of the call to `exec$default` had been `this`, whatever K2 said: in Exposed's `SchemaUtils`,
 * an `object` whose extension functions on `JdbcTransaction` call `exec(statement)`, the modification of the
 * transaction became one of the object (maddi-mod#336).
 */
class DefaultArgumentReceiverTest : KotlinScanTestBase() {

    private val source = """
        package d

        open class Tx {
            var last: String = ""
            fun exec(s: String, n: Int = 0) { last = s + n }
            fun own(s: String) { exec(s) }
            fun Tx.other(s: String) { exec(s) }
            inner class Step { fun go(s: String) { exec(s) } }
            fun anonymous() = object : Runnable { override fun run() { exec("a") } }
        }
        class SubTx : Tx() { fun inherited(s: String) { exec(s) } }
        object Utils {
            fun Tx.all(s: String) { exec(s) }
            fun Tx.twice(s: String) { exec(s, 1); exec(s) }
            fun inWith(x: Tx, s: String) { with(x) { exec(s) } }
            fun inApply(x: Tx, s: String) = x.apply { exec(s) }
            fun Tx.nested(y: Tx, s: String) { with(y) { this@nested.exec(s); exec(s) } }
            fun Tx.inLambda(l: List<String>) { l.forEach { exec(it) } }
            fun <T : Tx> T.generic(s: String) { exec(s) }
            fun smartCast(o: Any) { with(o) { if (this is Tx) exec("a") } }
            fun Any.smartCastReceiver() { if (this is Tx) exec("a") }
        }
        fun Tx.topLevel(s: String) { exec(s) }
        """.trimIndent() + "\n"

    private lateinit var types: List<TypeInfo>

    private fun type(name: String) =
        types.flatMap { it.recursiveSubTypeStream().toList() }.first { it.simpleName() == name }

    private fun method(type: String, name: String) = type(type).methods().single { it.name() == name }

    /** The calls to `exec` and `exec$default` in the method, in order, as `object:method`; a `this` with its type. */
    private fun calls(type: String, method: String): String = calls(method(type, method))

    private fun calls(method: MethodInfo): String {
        val result = mutableListOf<String>()
        method.methodBody().visit { e ->
            if (e is MethodCall && e.methodInfo().name().startsWith("exec")) {
                val variable = (e.`object`() as VariableExpression).variable()
                val name = if (variable is This) variable.typeInfo().simpleName() + ".this" else variable.simpleName()
                result += name + ":" + e.methodInfo().name()
            }
            true
        }
        return result.joinToString()
    }

    @BeforeEach
    fun parse() {
        types = KotlinScan(runtime, sourceSet).parse("d/D.kt", source)
    }

    @Test
    fun anExtensionReceiver() {
        assertEquals("\$receiver:exec\$default", calls("Utils", "all"))
        assertEquals("\$receiver:exec, \$receiver:exec\$default", calls("Utils", "twice"))
        assertEquals("\$receiver:exec\$default", calls("DKt", "topLevel"))
        assertEquals("\$receiver:exec\$default", calls("Utils", "generic"))
        assertEquals("\$receiver:exec\$default", calls("Utils", "inLambda"))
        assertEquals("\$receiver:exec\$default", calls("Utils", "smartCastReceiver"))
        // two receivers of the type itself: the extension's is the inner one
        assertEquals("\$receiver:exec\$default", calls("Tx", "other"))
    }

    @Test
    fun aLambdasReceiver() {
        assertEquals("x:exec\$default", calls("Utils", "inWith"))
        assertEquals("x:exec\$default", calls("Utils", "inApply"))
        assertEquals("\$receiver:exec\$default, y:exec\$default", calls("Utils", "nested"))
        assertEquals("o:exec\$default", calls("Utils", "smartCast"))
    }

    @Test
    fun theClasssOwnThis() {
        assertEquals("Tx.this:exec\$default", calls("Tx", "own"))
        assertEquals("SubTx.this:exec\$default", calls("SubTx", "inherited"))
    }

    @Test
    fun anEnclosingClass() {
        assertEquals("Tx.this:exec\$default", calls("Step", "go"))
        val made = method("Tx", "anonymous").methodBody().statements().single() as ReturnStatement
        val anonymous = (made.expression() as ConstructorCall).anonymousClass()
        assertEquals("Tx.this:exec\$default", calls(anonymous.methods().single { it.name() == "run" }))
    }
}
