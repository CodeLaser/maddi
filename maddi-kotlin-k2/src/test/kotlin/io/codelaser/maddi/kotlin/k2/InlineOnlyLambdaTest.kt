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

import io.codelaser.maddi.cst.api.info.TypeInfo
import io.codelaser.maddi.kotlin.api.PlaceholderCensus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * The @InlineOnly stdlib calls with a lambda that the library-call census (2026-11-16) still read as modifying (#15):
 * `List`/`Map.getOrElse`, lowered to what kotlinc inlines. A receiver that is not free to read twice is
 * evaluated once, into a temporary (#268). Result's getOrDefault/getOrElse need the stdlib on the class path: maddi-run-kotlin's TestResultGetOrNull.
 */
class InlineOnlyLambdaTest : KotlinScanTestBase() {

    private val types: List<TypeInfo> by lazy {
        KotlinScan(runtime, sourceSet).parse("il/Il.kt", """
            package il
            class K {
                fun listOr(xs: List<String>, i: Int): String = xs.getOrElse(i) { "none" }
                fun mapOr(m: Map<String, String>, k: String): String = m.getOrElse(k) { "none" }
                fun notRereadable(xs: List<String>, i: Int): String = xs.subList(0, 1).getOrElse(i) { "none" }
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

    @Test
    fun lowered() {
        assertEquals("""
            listOr: return i>=0&&i<xs.size()?xs.get(i):(it->"none").invoke(i);
            mapOr: return m.get(k)==null?(()->"none").invoke():m.get(k);
            notRereadable: List<String> ${'$'}nullSafe0=xs.subList(0,1); return i>=0&&i<${'$'}nullSafe0.size()?${'$'}nullSafe0.get(i):(it->"none").invoke(i);
            """.trimIndent(), listOf("listOr", "mapOr", "notRereadable")
            .joinToString("\n") { "$it: ${body(it)}" })
    }
}
