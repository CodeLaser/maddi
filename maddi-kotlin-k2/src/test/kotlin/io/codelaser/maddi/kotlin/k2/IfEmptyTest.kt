package io.codelaser.maddi.kotlin.k2

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** `ifEmpty` and `ifBlank` have no method in the class file: they are the conditional kotlinc inlines (#276). */
class IfEmptyTest : KotlinScanTestBase() {

    private val bodies: Map<String, String> by lazy {
        KotlinScan(runtime, sourceSet).parse("X.kt", """
            class X {
                private val held = HashSet<String>()
                val getter: Set<String> get() = held.ifEmpty { error("none") }
                fun list(l: List<String>, d: List<String>): List<String> = l.ifEmpty { d }
                fun map(l: Map<String, Int>, d: Map<String, Int>): Map<String, Int> = l.ifEmpty { d }
                fun array(l: Array<String>, d: Array<String>): Array<String> = l.ifEmpty { d }
                fun text(s: String): String = s.ifEmpty { "x" }
                fun blank(s: String): String = s.ifBlank { "x" }
                fun once(l: List<String>, d: List<String>): List<String> = l.filter { it == "a" }.ifEmpty { d }
            }
            """.trimIndent()).first().methods()
            .associate { m -> m.name() to m.methodBody().statements().joinToString(" ") }
    }

    @Test
    fun collections() {
        assertEquals("return l.isEmpty()?(List<String>)(()->d).invoke():l;", bodies["list"])
        assertEquals("return l.isEmpty()?(Map<String,Integer>)(()->d).invoke():l;", bodies["map"])
        assertEquals("return l.length==0?(String[])(()->d).invoke():l;", bodies["array"])
    }

    @Test
    fun aFieldAndAJump() {
        assertEquals("return this.held.isEmpty()?(HashSet<String>)(()->PreconditionsKt.error(\"none\")).invoke():this.held;",
            bodies["getGetter"])
    }

    @Test
    fun text() {
        assertEquals("return s.isEmpty()?(String)(()->\"x\").invoke():s;", bodies["text"])
        assertEquals("return StringsKt.isBlank(s)?(String)(()->\"x\").invoke():s;", bodies["blank"])
    }

    /** A receiver that is not free to read twice is evaluated once, into a temporary. */
    @Test
    fun receiverEvaluatedOnce() {
        assertEquals("List<String> \$nullSafe0=CollectionsKt.filter(l,it->it.equals(\"a\")); "
                + "return \$nullSafe0.isEmpty()?(List<String>)(()->d).invoke():\$nullSafe0;", bodies["once"])
    }
}
