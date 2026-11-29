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
 * Two of the K2 gaps Gradle build logic left (maddi#221), without Gradle: a value called through an `invoke` that is a
 * member extension of an implicit receiver (kotlin-dsl's `dependencies { driverConfiguration(it) }`), and a compound
 * assignment through a Java getter/setter pair whose operator is a Java `plus` (`classpath += files(…)` in a `Test`).
 */
class MemberExtensionInvokeAndJavaSetterTest : KotlinScanTestBase() {

    private fun parse(source: String): List<TypeInfo> = KotlinScan(runtime, sourceSet).parse("a/P.kt", source)

    private fun body(types: List<TypeInfo>, type: String, name: String, n: Int): String =
        types.first { it.simpleName() == type }.findUniqueMethod(name, n).methodBody().toString()

    @Test
    fun aValueInvokedThroughAMemberExtension() {
        val types = parse("""
            package a
            class Cfg
            class Scope { operator fun Cfg.invoke(x: Any): Int = 1 }
            class Holder { val cfg = Cfg() }
            class InScope(val c: Cfg) { fun Scope.use(): Int = c(4) }
            fun named(c: Cfg, s: Scope): Int = with(s) { c("x") }
            fun property(h: Holder, s: Scope): Int = s.run { h.cfg(2) }
            fun expression(cs: List<Cfg>, s: Scope): Int = with(s) { cs[0]("y") }
            fun written(c: Cfg, s: Scope): Int = with(s) { c.invoke(3) }
        """.trimIndent())
        assertEquals(0, PlaceholderCensus.of(types).total, PlaceholderCensus.of(types).byKind.toString())
        assertEquals("{int \$with0;{\$with0=s.invoke(c,\"x\");}return \$with0;}", body(types, "PKt", "named", 2))
        assertEquals("{int \$run1;{\$run1=s.invoke(h.getCfg(),2);}return \$run1;}", body(types, "PKt", "property", 2))
        assertEquals("{int \$with2;{\$with2=s.invoke(cs.get(0),\"y\");}return \$with2;}", body(types, "PKt", "expression", 2))
        // the written form, which already converted: the sugar now says the same
        assertEquals("{int \$with3;{\$with3=s.invoke(c,3);}return \$with3;}", body(types, "PKt", "written", 2))
        assertEquals("{return \$receiver.invoke(this.c,4);}", body(types, "InScope", "use", 1))
    }

    /**
     * `java.util.logging.LogRecord` has `getInstant`/`setInstant` AND a private field `instant`: `r.instant += d` was a
     * compound assignment to that field, and with an implicit receiver a `k2-assign-target` placeholder.
     */
    @Test
    fun aCompoundAssignmentThroughAJavaSetterWithAJavaPlus() {
        val types = parse("""
            package a
            import java.time.Duration
            import java.util.logging.LogRecord
            fun implicit(r: LogRecord) { with(r) { instant += Duration.ofSeconds(1) } }
            fun explicit(r: LogRecord) { r.instant += Duration.ofSeconds(2) }
            fun numeric(d: java.util.Date) { with(d) { time += 5 } }
        """.trimIndent())
        assertEquals(0, PlaceholderCensus.of(types).total, PlaceholderCensus.of(types).byKind.toString())
        assertEquals("{{r.setInstant(r.getInstant().plus(Duration.ofSeconds(1L)));}}", body(types, "PKt", "implicit", 1))
        assertEquals("{r.setInstant(r.getInstant().plus(Duration.ofSeconds(2L)));}", body(types, "PKt", "explicit", 1))
        assertEquals("{{d.setTime(d.getTime()+5);}}", body(types, "PKt", "numeric", 1))
    }
}
