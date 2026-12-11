package io.codelaser.maddi.kotlin.k2

import io.codelaser.maddi.cst.api.info.TypeInfo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** ImportStatement.unused() on Kotlin: read off the file's tree (KotlinUnusedImports). */
class UnusedImportTest : KotlinScanTestBase() {

    private fun parse(source: String): List<TypeInfo> = KotlinScan(runtime, sourceSet).parse("a/P.kt", source)

    @Test
    fun verdicts() {
        val types = parse("""
            package a
            import java.util.ArrayList
            import java.util.LinkedList
            import java.util.HashMap as Table
            import java.util.TreeMap as Sorted
            import java.util.concurrent.atomic.AtomicInteger
            import java.util.concurrent.atomic.AtomicLong
            import kotlin.math.max
            import kotlin.properties.Delegates
            import kotlin.reflect.KProperty
            import java.util.ArrayList
            import java.util.concurrent.*
            import java.math.BigDecimal
            import java.math.BigInteger

            /** See [BigDecimal]. */
            class P {
                val a = ArrayList<String>()
                val t = Table<String, Int>()
                val n = "${'$'}{AtomicInteger(1)}"
                fun m(x: Int) = max(x, 1)
                operator fun getValue(r: Any?, p: KProperty<*>): Int = 1
            }
        """.trimIndent())
        val verdicts = types.first().compilationUnit().importStatements()
            .map { (it.importString() + (it.alias()?.let { a -> " as $a" } ?: "")) to it.unused() }
        assertEquals(listOf(
            "java.util.ArrayList" to false,
            "java.util.LinkedList" to true,
            "java.util.HashMap as Table" to false,
            "java.util.TreeMap as Sorted" to true,
            "java.util.concurrent.atomic.AtomicInteger" to false, // in a string template
            "java.util.concurrent.atomic.AtomicLong" to true,
            "kotlin.math.max" to false,
            "kotlin.properties.Delegates" to true,
            "kotlin.reflect.KProperty" to false,
            "java.util.ArrayList" to true, // a second identical import
            "java.util.concurrent.*" to null,
            "java.math.BigDecimal" to false, // a KDoc link
            "java.math.BigInteger" to true,
        ), verdicts)
    }

    @Test
    fun aConventionIsNeverUnused() {
        val types = parse("""
            package a
            import kotlin.collections.component1
            import kotlin.properties.getValue
            import java.math.BigDecimal
            import kotlin.plus

            class P
        """.trimIndent())
        assertEquals(listOf(false, false, true, false),
            types.first().compilationUnit().importStatements().map { it.unused() })
    }
}
