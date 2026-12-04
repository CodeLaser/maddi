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
 * #98: a scope function whose literal destructures its parameter, `let { (k, v) -> … }`, is inlined as the other
 * literals are (#88): the receiver is bound once, and the body opens by reading each entry from it, as kotlinc compiles
 * it. A modification of an entry in the body is then one of the receiver's component.
 */
class ScopeFunctionDestructuringTest : KotlinScanTestBase() {

    private val types: List<TypeInfo> by lazy {
        KotlinScan(runtime, sourceSet).parse("sfd/Sfd.kt", """
            package sfd
            class D {
                fun pair(): Pair<String, StringBuilder> = "a" to StringBuilder()
                fun onParam(p: Pair<String, StringBuilder>): Int = p.let { (a, b) -> b.append(a); b.length }
                fun onCall(): Pair<String, StringBuilder> = pair().also { (a, b) -> b.append(a) }
                fun entry(m: Map<String, StringBuilder>) { m.entries.first().also { (k, v) -> v.append(k) } }
                fun safe(p: Pair<StringBuilder, StringBuilder>?): Int = p?.let { (a, _) -> a.length } ?: 0
                fun labelled(p: Pair<StringBuilder, StringBuilder>): Int = p.let { (a, b) -> if (a.isEmpty()) return@let 0; b.length }
                fun shadowsLocal(p: Pair<StringBuilder, StringBuilder>): Int { val a = 1; return a + p.let { (a, b) -> b.length } }
                fun shadowsInside(p: Pair<StringBuilder, StringBuilder>): Int = p.let { (a, b) -> listOf(b).sumOf { a -> a.length } }
            }
            """.trimIndent() + "\n")
    }

    private fun body(name: String): String = types.flatMap { it.recursiveSubTypeStream().toList() }
        .first { it.simpleName() == "D" }.methods().first { it.name() == name }.methodBody().statements()
        .joinToString(" ")

    @Test
    fun theShapes() {
        val census = PlaceholderCensus.of(types)
        val names = listOf("onParam", "onCall", "entry", "safe", "labelled", "shadowsLocal", "shadowsInside")
        val actual = names.joinToString("\n") { "$it: ${body(it)}" }
        assertEquals(0, census.total, census.dumpLines().joinToString("\n"))
        // a stable receiver (a parameter) is read directly; a call is evaluated once into `$dstr`. `_` declares
        // nothing. An entry that would shadow a local outside, or a declaration inside the body, keeps the call.
        assertEquals("""
            onParam: int ${'$'}let0; {String a=p.component1(),b=p.component2();b.append(a);${'$'}let0=b.length;} return ${'$'}let0;
            onCall: Pair<String,StringBuilder> ${'$'}dstr=pair(); {String a=${'$'}dstr.component1(),b=${'$'}dstr.component2();b.append(a);} return ${'$'}dstr;
            entry: Entry<String,StringBuilder> ${'$'}dstr=CollectionsKt.first(m.entrySet()); {String k=MapsKt.component1(${'$'}dstr),v=MapsKt.component2(${'$'}dstr);v.append(k);}
            safe: Integer ${'$'}let1=null; if(!(p==null)){StringBuilder a=p.component1();${'$'}let1=a.length;} return ${'$'}let1==null?0:${'$'}let1;
            labelled: int ${'$'}let2; {StringBuilder a=p.component1(),b=p.component2();if(a.length()==0){${'$'}let2=0;}else{${'$'}let2=b.length;}} return ${'$'}let2;
            shadowsLocal: int a=1; return a+StandardKt.let(p,${'$'}dstr0->{StringBuilder a=${'$'}dstr0.component1(),b=${'$'}dstr0.component2();return b.length;});
            shadowsInside: return StandardKt.let(p,${'$'}dstr0->{StringBuilder a=${'$'}dstr0.component1(),b=${'$'}dstr0.component2();return CollectionsKt.sumOfInt(CollectionsKt.map(CollectionsKt.listOf(b),a->a.length));});
            """.trimIndent(), actual)
    }
}
