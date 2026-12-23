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
 * #267: the last placeholders of fernflower's Kotlin translation. Members of Kotlin's built-in types that no Java type
 * declares under that name (`i.inv()` is `~i`, `a.clone()` on an array, `i.equals(boxed)`),
 * and a lambda whose value is an `if` whose branches jump.
 * `sb[i]`, which is `sb.charAt(i)`, needs the JDK's own StringBuilder: TestPrimitiveMembers in maddi-run-kotlin.
 */
class BuiltinMemberShapesTest : KotlinScanTestBase() {

    private val types: List<TypeInfo> by lazy {
        KotlinScan(runtime, sourceSet).parse("bm/Bm.kt", """
            package bm
            class B {
                fun invInt(i: Int): Int = i.inv()
                fun invLong(l: Long): Long = l.inv()
                fun mask(a: IntArray, i: Int) { a[0] = a[0] and (i.inv()) }
                fun cloned(a: IntArray): IntArray = a.clone()
                fun clonedSafely(a: IntArray?): IntArray? = a?.clone()
                fun clonedObjects(a: Array<String>): Array<String> = a.clone()
                fun boxedEquals(a: Int?, b: Int?): Boolean = a!!.equals(b)
                fun primitiveEquals(a: Int, b: Int?): Boolean = a.equals(b)
                fun anyEquals(a: Int, b: Any): Boolean = a.equals(b)
                fun sameEquals(a: Int, b: Int): Boolean = a.equals(b)
                fun returningIf(xs: List<String?>): List<Int> = xs.map label@ { s ->
                    val t = s
                    if (t == null) { return@label 0 } else { return@label t.hashCode() }
                }
                fun returningOneBranch(xs: List<String?>): List<Int> = xs.map label@ { s -> if (s == null) return@label 0 else s.hashCode() }
            }
            """.trimIndent() + "\n")
    }

    @Test
    fun shapes() {
        val census = PlaceholderCensus.of(types)
        assertEquals(0, census.total, census.dumpLines().joinToString("\n"))
        val actual = types.single().methods().joinToString("\n") { "${it.name()}: ${it.methodBody().statements().joinToString(" ")}" }
        assertEquals("""
            invInt: return ~i;
            invLong: return ~l;
            mask: a[0]=a[0]&~i;
            cloned: return a.clone();
            clonedSafely: return a==null?null:a.clone();
            clonedObjects: return a.clone();
            boxedEquals: return Objects.equals(a,b);
            primitiveEquals: return Objects.equals(a,b);
            anyEquals: return Objects.equals(a,b);
            sameEquals: return a==b;
            returningIf: return CollectionsKt.map(xs,s->{String t=s;if(t==null){return 0;}else{return t.hashCode();}});
            returningOneBranch: return CollectionsKt.map(xs,s->{if(s==null){return 0;}else{return s.hashCode();}});
            """.trimIndent(), actual)
    }
}
