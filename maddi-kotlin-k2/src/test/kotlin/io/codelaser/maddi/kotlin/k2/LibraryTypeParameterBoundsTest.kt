package io.codelaser.maddi.kotlin.k2

import io.codelaser.maddi.cst.api.expression.MethodCall
import io.codelaser.maddi.cst.api.info.MethodInfo
import io.codelaser.maddi.cst.api.statement.ReturnStatement
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * A Kotlin library function's type parameters have their bounds, as in the class file (#276): `onEach`'s
 * `C : Iterable<T>` says that its first argument holds the `T`s which the lambda is handed.
 */
class LibraryTypeParameterBoundsTest : KotlinScanTestBase() {

    private fun callee(expression: String, parameters: String): MethodInfo {
        val type = KotlinScan(runtime, sourceSet).parse("X.kt", "class X { fun m($parameters) = $expression }\n").first()
        val body = type.methods().first { it.name() == "m" }.methodBody()
        return ((body.statements().last() as ReturnStatement).expression() as MethodCall).methodInfo()
    }

    private fun bounds(method: MethodInfo) = method.typeParameters().associate { tp ->
        tp.simpleName() to tp.typeBounds().map { b ->
            b.typeInfo().fullyQualifiedName() + b.parameters().mapNotNull { it.typeParameter()?.simpleName() }
        }
    }

    @Test
    fun ofTheReceiver() {
        val onEach = callee("list.onEach { }", "list: List<String>")
        assertEquals(mapOf("T" to listOf(), "C" to listOf("java.lang.Iterable[T]")), bounds(onEach))
    }

    @Test
    fun ofADestination() {
        val filterTo = callee("list.filterTo(target) { true }", "list: List<String>, target: MutableList<String>")
        assertEquals(mapOf("T" to listOf(), "C" to listOf("java.util.Collection[T]")), bounds(filterTo))
    }

    @Test
    fun recursive() {
        val sorted = callee("list.sorted()", "list: List<String>")
        assertEquals(mapOf("T" to listOf("java.lang.Comparable[T]")), bounds(sorted))
    }
}
