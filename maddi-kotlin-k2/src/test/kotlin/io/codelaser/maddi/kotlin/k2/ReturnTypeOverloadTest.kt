package io.codelaser.maddi.kotlin.k2

import io.codelaser.maddi.cst.api.expression.MethodCall
import io.codelaser.maddi.cst.api.expression.MethodReference
import io.codelaser.maddi.cst.api.info.MethodInfo
import io.codelaser.maddi.cst.api.info.TypeInfo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * The stdlib's `minOrNull`, `maxOf`, … exist three times with one erased parameter list: for Double, for Float and
 * generic. Only the return type tells them apart, which [MethodInfo] equality compares. The library type kept the
 * first, so `listOf("a").minOrNull()` was a call of the overload returning a Double.
 */
class ReturnTypeOverloadTest : KotlinScanTestBase() {

    private val types: List<TypeInfo> by lazy {
        KotlinScan(runtime, sourceSet).parse("ro/Ro.kt", """
            package ro
            fun strings(xs: List<String>) = xs.minOrNull()
            fun doubles(xs: List<Double>) = xs.minOrNull()
            fun floats(xs: List<Float>) = xs.minOrNull()
            fun <T : Comparable<T>> generic(xs: List<T>) = xs.max()
            fun ofString(xs: List<String>) = xs.minOfOrNull { it }
            fun ofInt(xs: List<String>) = xs.maxOf { it.length }
            fun ofFloat(xs: List<String>) = xs.maxOf { it.length * 1f }
            fun ofDouble(xs: List<String>) = xs.maxOf { it.length * 1.0 }
            fun inSequence(xs: Sequence<String>) = xs.maxOf { it.length }
            fun inMap(xs: Map<String, Int>) = xs.maxOf { it.value }
            fun inInts(xs: IntArray) = xs.maxOf { it }
            fun inArray(xs: Array<String>) = xs.maxOf { it }
            fun reference(): (List<String>) -> String? = List<String>::minOrNull
            class A { constructor(x: Int) { println(x) }
                      constructor(x: UInt) { println(x) } }
            """.trimIndent() + "\n")
    }

    /** The first parameter and the return type, erased, of the min or max method that [function] calls or refers to. */
    private fun callee(function: String): String {
        var found: MethodInfo? = null
        types.flatMap { it.methods() }.first { it.name() == function }.methodBody().visit { e ->
            val m = when (e) {
                is MethodCall -> e.methodInfo()
                is MethodReference -> e.methodInfo()
                else -> null
            }
            if (found == null && m != null && (m.name().startsWith("min") || m.name().startsWith("max"))) found = m
            true
        }
        val receiver = found!!.parameters().first().parameterizedType().erasedForFQN()
        return "${receiver.fullyQualifiedName()} -> ${found!!.returnType().erasedForFQN().fullyQualifiedName()}"
    }

    @Test
    fun theDeclaredReturnTypePicksTheOverload() {
        val iterable = "Iterable"
        val comparable = "Comparable"
        assertEquals("$iterable -> $comparable", callee("strings"))
        assertEquals("$iterable -> Double", callee("doubles"))
        assertEquals("$iterable -> Float", callee("floats"))
        assertEquals("$iterable -> $comparable", callee("generic"))
        assertEquals("$iterable -> $comparable", callee("ofString"))
        assertEquals("$iterable -> $comparable", callee("ofInt"))
        assertEquals("$iterable -> float", callee("ofFloat"))
        assertEquals("$iterable -> double", callee("ofDouble"))
        assertEquals("kotlin.sequences.Sequence -> $comparable", callee("inSequence"))
        assertEquals("java.util.Map -> $comparable", callee("inMap"))
        assertEquals("$iterable -> $comparable", callee("reference"))
    }

    @Test
    fun theReceiverPicksAmongArrays() {
        assertEquals("int[] -> Comparable", callee("inInts"))
        assertEquals("Object[] -> Comparable", callee("inArray"))
    }

    /** Kotlin needs no `MethodInfo.identity()` for its constructors: a value class keeps its own name in the CST. */
    @Test
    fun constructorsOfOneJvmSignature() {
        val constructors = types.first { it.simpleName() == "A" }.constructors()
        assertEquals(2, constructors.toSet().size)
        assertEquals(2, constructors.map { it.fullyQualifiedName() }.toSet().size)
    }
}
