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

import io.codelaser.maddi.cst.api.expression.Lambda
import io.codelaser.maddi.cst.api.info.MethodInfo
import io.codelaser.maddi.cst.api.info.ParameterInfo
import io.codelaser.maddi.cst.api.info.TypeInfo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * A lambda's explicitly declared parameter is a declaration like a function's: its source has its declared name
 * (`detail(parameter.name())`), and each use is a reference recorded on the member the lambda is written in -- a
 * lambda is not a reference host. The implicit `it` declares nothing.
 */
class LambdaParameterReferenceTest : KotlinScanTestBase() {

    private val source = """
        package l

        fun m(map: Map<String, Int>): Int {
            var s = 0
            map.forEach { k, v -> s += k.length + v }
            val a = listOf(1).map { it + 1 }
            val b = listOf(1).map { x -> 2 }
            val c = listOf(1).map { x: Int -> x * x }
            val h: (Int) -> Int = { z -> z + 1 }
            return s + a[0] + b[0] + c[0] + h(1)
        }
        """.trimIndent() + "\n"

    private lateinit var types: List<TypeInfo>

    private fun parse() {
        types = KotlinScan(runtime, sourceSet).parse("l/L.kt", source)
    }

    private fun method(): MethodInfo = types.single { it.simpleName() == "LKt" }.methods().first { it.name() == "m" }

    private fun Lambda.parameter(): List<ParameterInfo> = methodInfo().parameters()

    private fun lambdas(host: MethodInfo): List<Lambda> {
        val list = ArrayList<Lambda>()
        host.methodBody().visit { e -> if (e is Lambda) list += e; true }
        return list
    }

    private fun declared(p: ParameterInfo): String? =
        p.source()?.detailedSources()?.detail(p.name())?.let { "${it.beginLine()}:${it.beginPos()}" }

    /** `line:column` of every reference [host] records to [target]. */
    private fun references(host: MethodInfo, target: ParameterInfo): List<String> =
        host.source().detailedSources()?.references(target).orEmpty().map { "${it.beginLine()}:${it.beginPos()}" }.sorted()

    @Test
    fun aLambdasParametersAreDeclaredAndReferencedOnItsHost() {
        parse()
        val m = method()
        val byName = lambdas(m).flatMap { it.parameter() }.groupBy { it.name() }
        val (k) = byName.getValue("k")
        val (v) = byName.getValue("v")
        assertEquals("5:19", declared(k))
        assertEquals("5:22", declared(v))
        assertEquals(listOf("5:32"), references(m, k))
        assertEquals(listOf("5:43"), references(m, v))

        val xs = byName.getValue("x")
        assertEquals(2, xs.size)
        val (unused, typed) = xs.sortedBy { declared(it) }
        assertEquals("7:29", declared(unused))
        assertEquals(listOf<String>(), references(m, unused), "declared, never used")
        assertEquals("8:29", declared(typed))
        assertEquals(listOf("8:39", "8:43"), references(m, typed))
        assertTrue(typed.source().detailedSources().detail(typed.parameterizedType().typeInfo()) != null,
            "`x: Int` writes its type")

        val (z) = byName.getValue("z")
        assertEquals("9:29", declared(z))
        assertEquals(listOf("9:34"), references(m, z))
    }

    @Test
    fun theImplicitItDeclaresNothing() {
        parse()
        val (it) = lambdas(method()).flatMap { it.parameter() }.filter { it.name() == "it" }
        assertNull(declared(it))
        assertEquals(listOf<String>(), references(method(), it))
    }
}
