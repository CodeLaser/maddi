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
 * #98: a scope function given a bound callable REFERENCE that is not a plain method reference is inlined as the call a
 * written `r.f(x)` makes: an extension's (`also(fs::createFile)`, coil's DiskLruCache) is the facade static with the
 * receiver first, and one omitting a defaulted parameter (`let(fs::delete)`) binds `$default` with the mask, exactly
 * as `written` does. A Unit value that is used (`scoped { b?.let(cb) }`, the lambda's value; detekt's
 * `analyze(e) { …?.let(updateCallback) }`) is the `kotlin.Unit` singleton, as kotlinc compiles it: the body runs as
 * statements and the result is `Unit.INSTANCE`, null when the safe call skips -- so an elvis after it still tests the
 * receiver (`elvisValue`).
 */
class ScopeFunctionValueShapesTest : KotlinScanTestBase() {

    private val types: List<TypeInfo> by lazy {
        KotlinScan(runtime, sourceSet).parse("sfv/Sfv.kt", """
            package sfv
            class Fs {
                fun touch(s: StringBuilder) { s.append("t") }
                fun delete(s: StringBuilder, mustExist: Boolean = false) { if (mustExist) s.setLength(0) }
            }
            fun Fs.createFile(file: StringBuilder, mustCreate: Boolean = false) { if (mustCreate) file.append("c") }
            fun Fs.mark(file: StringBuilder) { file.append("m") }
            fun <R> scoped(block: () -> R): R = block()
            class V(private val fs: Fs) {
                fun boundExtensionDefault(b: StringBuilder): StringBuilder = b.also(fs::createFile)
                fun boundExtension(b: StringBuilder): StringBuilder = b.also(fs::mark)
                fun memberDefault(b: StringBuilder?) { b?.let(fs::delete) }
                fun libraryDefault(b: StringBuilder, xs: MutableList<StringBuilder>): StringBuilder = b.also(xs::add)
                fun boundMember(b: StringBuilder): StringBuilder = b.also(fs::touch)
                fun lambdaTail(b: StringBuilder?, cb: (StringBuilder) -> Unit) { scoped { b?.let(cb) } }
                fun literalTail(b: StringBuilder?) { scoped { b?.let { fs.touch(it) } } }
                fun elvisValue(b: StringBuilder?, cb: (StringBuilder) -> Unit, o: StringBuilder): Any = b?.let(cb) ?: o
                fun written(b: StringBuilder) { fs.delete(b); fs.createFile(b) }
                fun statementLet(b: StringBuilder?, cb: (StringBuilder) -> Unit) { b?.let(cb) }
            }
            """.trimIndent() + "\n")
    }

    private fun body(name: String): String = types.flatMap { it.recursiveSubTypeStream().toList() }
        .first { it.simpleName() == "V" }.methods().first { it.name() == name }.methodBody().statements()
        .joinToString(" ")

    @Test
    fun theShapes() {
        val census = PlaceholderCensus.of(types)
        val names = listOf("boundExtensionDefault", "boundExtension", "memberDefault", "libraryDefault", "boundMember", "lambdaTail", "literalTail", "elvisValue", "written",
            "statementLet")
        val actual = names.joinToString("\n") { "$it: ${body(it)}" }
        assertEquals(0, census.total, census.dumpLines().joinToString("\n"))
        assertEquals("""
            boundExtensionDefault: {SfvKt.createFile${'$'}default(this.fs,b,false,2);} return b;
            boundExtension: {SfvKt.mark(this.fs,b);} return b;
            memberDefault: if(!(b==null)){this.fs.delete${'$'}default(b,false,2);}
            libraryDefault: {xs.add(b);} return b;
            boundMember: {this.fs.touch(b);} return b;
            lambdaTail: SfvKt.scoped(()->{Unit ${'$'}let0=null;if(!(b==null)){cb.invoke(b);${'$'}let0=Unit.INSTANCE;}return ${'$'}let0;});
            literalTail: SfvKt.scoped(()->{Unit ${'$'}let1=null;if(!(b==null)){this.fs.touch(b);${'$'}let1=Unit.INSTANCE;}return ${'$'}let1;});
            elvisValue: Unit ${'$'}let2=null; if(!(b==null)){cb.invoke(b);${'$'}let2=Unit.INSTANCE;} return ${'$'}let2==null?o:${'$'}let2;
            written: this.fs.delete${'$'}default(b,false,2); SfvKt.createFile${'$'}default(this.fs,b,false,2);
            statementLet: if(!(b==null)){cb.invoke(b);}
            """.trimIndent(), actual)
    }
}
