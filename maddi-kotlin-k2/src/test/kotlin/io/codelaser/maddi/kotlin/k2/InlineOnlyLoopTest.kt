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

import io.codelaser.maddi.cst.api.expression.MethodCall
import io.codelaser.maddi.cst.api.info.TypeInfo
import io.codelaser.maddi.cst.api.statement.ReturnStatement
import io.codelaser.maddi.kotlin.api.PlaceholderCensus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * An @InlineOnly stdlib function whose body is a loop has no method to call or to contract: it becomes the chain of
 * public calls computing the same value, each contracted in the kotlin archive (#15).
 */
class InlineOnlyLoopTest : KotlinScanTestBase() {

    private val types: List<TypeInfo> by lazy {
        KotlinScan(runtime, sourceSet).parse("il/Il.kt", """
            package il
            class K {
                fun fnn(l: List<String>): Int? = l.firstNotNullOfOrNull { it.toIntOrNull() }
                fun last(l: List<String>): String? = l.findLast { it.isEmpty() }
                fun total(l: List<String>): Int = l.sumOf { it.hashCode() }
                fun totalL(l: List<String>): Long = l.sumOf { it.hashCode().toLong() }
                fun least(l: List<String>): Int = l.minOf { it.hashCode() }
                fun most(l: List<String>): Double = l.maxOf { it.hashCode().toDouble() }
                fun arr(a: Array<String>?): Array<String> = a.orEmpty()
                fun lastA(a: Array<String>): String? = a.findLast { it.isEmpty() }
                fun findI(a: IntArray): Int? = a.find { it > 3 }
                fun lastI(a: IntArray): Int? = a.findLast { it > 3 }
                fun findB(a: ByteArray): Byte? = a.find { it > 3 }
            }
            """.trimIndent() + "\n")
    }

    private fun body(name: String): String {
        val k = types.flatMap { it.recursiveSubTypeStream().toList() }.first { it.simpleName() == "K" }
        return k.methods().first { it.name() == name }.methodBody().statements().joinToString(" ")
    }

    @Test
    fun noPlaceholder() {
        val census = PlaceholderCensus.of(types)
        assertEquals(0, census.total, census.dumpLines().joinToString("\n"))
    }

    /** The overload is the receiver's own: `firstOrNull(int[], ..)`, not the one of `T[]`. */
    @Test
    fun thePrimitiveArraysOwnOverload() {
        val k = types.flatMap { it.recursiveSubTypeStream().toList() }.first { it.simpleName() == "K" }
        assertEquals("lastA Type param T[], findI Type int[], lastI Type int[], findB Type byte[]",
            listOf("lastA", "findI", "lastI", "findB").joinToString { name ->
                val statement = k.methods().first { it.name() == name }.methodBody().statements().first()
                val call = (statement as ReturnStatement).expression() as MethodCall
                "$name ${call.methodInfo().parameters().first().parameterizedType()}" })
    }

    @Test
    fun theChains() {
        assertEquals("""
            fnn: return CollectionsKt.firstOrNull(CollectionsKt.mapNotNull(l,it->StringsKt.toIntOrNull(it)));
            last: return CollectionsKt.lastOrNull(l,it->StringsKt.isEmpty(it));
            total: return CollectionsKt.sumOfInt(CollectionsKt.map(l,it->it.hashCode()));
            totalL: return CollectionsKt.sumOfLong(CollectionsKt.map(l,it->(long)it.hashCode()));
            least: return CollectionsKt.minOrThrow(CollectionsKt.map(l,it->it.hashCode()));
            most: return CollectionsKt.maxOrThrow(CollectionsKt.map(l,it->(double)it.hashCode()));
            arr: return a==null?new String[0]:a;
            lastA: return ArraysKt.lastOrNull(a,it->StringsKt.isEmpty(it));
            findI: return ArraysKt.firstOrNull(a,it->it>3);
            lastI: return ArraysKt.lastOrNull(a,it->it>3);
            findB: return ArraysKt.firstOrNull(a,it->it>3);
            """.trimIndent(), listOf("fnn", "last", "total", "totalL", "least", "most", "arr", "lastA", "findI", "lastI", "findB")
            .joinToString("\n") { "$it: ${body(it)}" })
    }
}
