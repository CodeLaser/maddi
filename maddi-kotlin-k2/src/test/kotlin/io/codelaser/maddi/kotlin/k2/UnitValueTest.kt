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
 * #240: `Unit` is `void` as a function's return type and nowhere else, as kotlinc compiles it. A local, a field, a
 * parameter, a getter and a `Unit?` return are `kotlin.Unit`; a call that is `void` on the JVM and whose value is used
 * is a statement, and its value is `Unit.INSTANCE`.
 */
class UnitValueTest : KotlinScanTestBase() {

    private val types: List<TypeInfo> by lazy {
        KotlinScan(runtime, sourceSet).parse("uv/Uv.kt", """
            package uv
            class Fs { fun touch(s: StringBuilder) { s.append("t") }; infix fun mark(s: StringBuilder) { s.append("m") } }
            fun <T> id(t: T): T = t
            fun two(a: Any?, b: Any?): Any? = a
            fun takesUnit(u: Unit): Int = 3
            class G<T>(val t: T)
            abstract class A<T> { abstract fun make(): T }
            class B(val fs: Fs) : A<Unit>() { override fun make() { fs.touch(StringBuilder()) } }
            class V(private val fs: Fs) {
                val field = fs.touch(StringBuilder())
                val computed: Unit get() = fs.touch(StringBuilder())
                fun unitLocal(o: StringBuilder): Any { val u = fs.touch(o); return u }
                fun unusedLocal(o: StringBuilder) { val u = fs.touch(o) }
                fun infixLocal(o: StringBuilder): Any { val u = fs mark o; return u }
                fun elvisFallback(b: StringBuilder?, cb: (StringBuilder) -> Unit, o: StringBuilder): Any { val u = b?.let(cb) ?: fs.touch(o); return u }
                fun safeCall(f: Fs?, o: StringBuilder): Boolean { val u = f?.touch(o); return u == null }
                fun safeElvis(f: Fs?, o: StringBuilder): Any { return f?.touch(o) ?: "none" }
                fun safeStatement(f: Fs?, o: StringBuilder) { f?.touch(o) }
                fun elvisStatement(b: Any?, o: StringBuilder) { b ?: fs.touch(o) }
                fun ifLocal(c: Boolean, o: StringBuilder): Any { val u = if (c) fs.touch(o) else Unit; return u }
                fun ifMixed(c: Boolean, o: StringBuilder): Any { val u = if (c) fs.touch(o) else "x"; return u }
                fun ifAssigns(c: Boolean, o: StringBuilder): Any { var i = 0; val u = if (c) { fs.touch(o); i = 1 } else { fs.touch(o) }; return u }
                fun ifStatement(c: Boolean, o: StringBuilder) { if (c) fs.touch(o) else fs.mark(o) }
                fun whenLocal(c: Int, o: StringBuilder): Any { val u = when (c) { 1 -> fs.touch(o); else -> Unit }; return u }
                fun whenStatement(c: Int, o: StringBuilder) { when (c) { 1 -> fs.touch(o); else -> fs.mark(o) } }
                fun tryLocal(o: StringBuilder): Any { val u = try { fs.touch(o) } catch (e: Exception) { }; return u }
                fun tryBody(o: StringBuilder): Any = try { fs.touch(o) } catch (e: Exception) { "x" }
                fun direct(o: StringBuilder): Any = fs.touch(o)
                fun directReturn(o: StringBuilder): Any { return fs.touch(o) }
                fun argGeneric(o: StringBuilder): Any = id(fs.touch(o))
                fun argOrder(o: StringBuilder): Any? = two(o.append("a"), fs.touch(o))
                fun argUnit(o: StringBuilder): Int = takesUnit(fs.touch(o))
                fun ctorArg(o: StringBuilder): G<Unit> = G(fs.touch(o))
                fun explicitUnit(): Any { val u = Unit; return u }
                fun template(o: StringBuilder): String = "a${'$'}{fs.touch(o)}"
                fun isUnit(o: StringBuilder): Boolean = fs.touch(o) == Unit
                fun runTail(o: StringBuilder): Any = run { fs.touch(o) }
                fun generic(g: G<Unit>): Any { val u = g.t; return u }
                fun callback(cb: () -> Unit): Any { val u = cb(); return u }
                fun callbackStatement(cb: () -> Unit) { cb() }
                fun reassigned(o: StringBuilder): Any { var u = Unit; u = fs.touch(o); return u }
                fun returnUnit(o: StringBuilder): Unit = fs.touch(o)
                fun returnUnitCall(o: StringBuilder) { return fs.touch(o) }
                fun returnUnitIf(c: Boolean, o: StringBuilder) { return if (c) fs.touch(o) else fs.mark(o) }
                fun returnUnitTry(o: StringBuilder) { return try { fs.touch(o) } catch (e: Exception) { fs.mark(o) } }
                fun returnUnitLocal(o: StringBuilder) { val u = fs.touch(o); return u }
                fun nullableReturn(f: Fs?, o: StringBuilder): Unit? = f?.touch(o)
                fun lambdaUnit(o: StringBuilder): () -> Unit = { fs.touch(o) }
                fun lambdaAny(o: StringBuilder): () -> Any = { fs.touch(o) }
                fun localFunction(o: StringBuilder): Any { fun g() { fs.touch(o) }; g(); val u = g(); return u }
                suspend fun s(o: StringBuilder) { fs.touch(o) }
                suspend fun suspended(o: StringBuilder): Any { s(o); val u = s(o); return u }
                fun nothing(): Unit { return error("no") }
            }
            """.trimIndent() + "\n")
    }

    @Test
    fun shapes() {
        val census = PlaceholderCensus.of(types)
        assertEquals(0, census.total, census.dumpLines().joinToString("\n"))
        val all = types.flatMap { it.recursiveSubTypeStream().toList() }
        val actual = all.flatMap { t ->
            t.fields().map { "${t.simpleName()}.${it.name()}: ${it.type().simpleString()} ${it.initializer()}" } +
                t.constructorAndMethodStream().toList().map { m -> "${m.name()}(${m.parameters().joinToString { it.parameterizedType().simpleString() }})" +
                    ": ${if (m.isConstructor) "" else m.returnType().simpleString()} ${m.methodBody().statements().joinToString(" ")}" }
        }.joinToString("\n")
        assertEquals("""
            <init>():  
            touch(StringBuilder): void s.append("t");
            mark(StringBuilder): void s.append("m");
            G.t: T <empty>
            <init>(T):  this.t=t;
            getT(): T return this.t;
            <init>():  
            make(): T 
            B.fs: Fs <empty>
            <init>(Fs):  super(); this.fs=fs;
            getFs(): Fs return this.fs;
            make(): void this.fs.touch(new StringBuilder());
            V.fs: Fs <empty>
            V.field: Unit <empty>
            <init>(Fs):  this.fs=fs; {fs.touch(new StringBuilder());this.field=Unit.INSTANCE;}
            getField(): Unit return this.field;
            getComputed(): Unit this.fs.touch(new StringBuilder()); return Unit.INSTANCE;
            unitLocal(StringBuilder): Object this.fs.touch(o); Unit u=Unit.INSTANCE; return u;
            unusedLocal(StringBuilder): void this.fs.touch(o); Unit u=Unit.INSTANCE;
            infixLocal(StringBuilder): Object this.fs.mark(o); Unit u=Unit.INSTANCE; return u;
            elvisFallback(StringBuilder, Function1<StringBuilder,Unit>, StringBuilder): Object Unit ${'$'}let0=null; if(!(b==null)){cb.invoke(b);${'$'}let0=Unit.INSTANCE;} Unit ${'$'}elvis0; if(${'$'}let0!=null){${'$'}elvis0=${'$'}let0;}else{this.fs.touch(o);${'$'}elvis0=Unit.INSTANCE;} Unit u=${'$'}elvis0; return u;
            safeCall(Fs, StringBuilder): boolean Unit ${'$'}safe0=null; if(!(f==null)){f.touch(o);${'$'}safe0=Unit.INSTANCE;} Unit u=${'$'}safe0; return u==null;
            safeElvis(Fs, StringBuilder): Object Unit ${'$'}safe1=null; if(!(f==null)){f.touch(o);${'$'}safe1=Unit.INSTANCE;} return ${'$'}safe1==null?"none":${'$'}safe1;
            safeStatement(Fs, StringBuilder): void if(!(f==null)){f.touch(o);}
            elvisStatement(Object, StringBuilder): void if(b==null){this.fs.touch(o);}
            ifLocal(boolean, StringBuilder): Object Unit ${'$'}if1; if(c){this.fs.touch(o);${'$'}if1=Unit.INSTANCE;}else{${'$'}if1=Unit.INSTANCE;} Unit u=${'$'}if1; return u;
            ifMixed(boolean, StringBuilder): Object Object ${'$'}if2; if(c){this.fs.touch(o);${'$'}if2=Unit.INSTANCE;}else{${'$'}if2="x";} Object u=${'$'}if2; return u;
            ifAssigns(boolean, StringBuilder): Object int i=0; Unit u; if(c){this.fs.touch(o);i=1;u=Unit.INSTANCE;}else{this.fs.touch(o);u=Unit.INSTANCE;} return u;
            ifStatement(boolean, StringBuilder): void if(c){this.fs.touch(o);}else{this.fs.mark(o);}
            whenLocal(int, StringBuilder): Object Unit u=switch(c){case 1->{this.fs.touch(o);yield Unit.INSTANCE;}default->Unit.INSTANCE;}; return u;
            whenStatement(int, StringBuilder): void switch(c){case 1->{this.fs.touch(o);}default->{this.fs.mark(o);}}
            tryLocal(StringBuilder): Object Unit u; try{this.fs.touch(o);u=Unit.INSTANCE;}catch(Exception e){u=Unit.INSTANCE;} return u;
            tryBody(StringBuilder): Object try{this.fs.touch(o);return Unit.INSTANCE;}catch(Exception e){return "x";}
            direct(StringBuilder): Object this.fs.touch(o); return Unit.INSTANCE;
            directReturn(StringBuilder): Object this.fs.touch(o); return Unit.INSTANCE;
            argGeneric(StringBuilder): Object this.fs.touch(o); return UvKt.id(Unit.INSTANCE);
            argOrder(StringBuilder): Object StringBuilder ${'$'}value0=o.append("a"); this.fs.touch(o); return UvKt.two(${'$'}value0,Unit.INSTANCE);
            argUnit(StringBuilder): int this.fs.touch(o); return UvKt.takesUnit(Unit.INSTANCE);
            ctorArg(StringBuilder): G<Unit> this.fs.touch(o); return new G(Unit.INSTANCE);
            explicitUnit(): Object Unit u=Unit.INSTANCE; return u;
            template(StringBuilder): String this.fs.touch(o); return "a"+Unit.INSTANCE;
            isUnit(StringBuilder): boolean this.fs.touch(o); return Unit.INSTANCE.equals(Unit.INSTANCE);
            runTail(StringBuilder): Object Unit ${'$'}run1; {this.fs.touch(o);${'$'}run1=Unit.INSTANCE;} return ${'$'}run1;
            generic(G<Unit>): Object Unit u=g.t; return u;
            callback(Function0<Unit>): Object Unit u=cb.invoke(); return u;
            callbackStatement(Function0<Unit>): void cb.invoke();
            reassigned(StringBuilder): Object Unit u=Unit.INSTANCE; this.fs.touch(o); u=Unit.INSTANCE; return u;
            returnUnit(StringBuilder): void this.fs.touch(o);
            returnUnitCall(StringBuilder): void this.fs.touch(o); return;
            returnUnitIf(boolean, StringBuilder): void if(c){this.fs.touch(o);}else{this.fs.mark(o);} return;
            returnUnitTry(StringBuilder): void try{this.fs.touch(o);}catch(Exception e){this.fs.mark(o);} return;
            returnUnitLocal(StringBuilder): void this.fs.touch(o); Unit u=Unit.INSTANCE; return;
            nullableReturn(Fs, StringBuilder): Unit Unit ${'$'}safe2=null; if(!(f==null)){f.touch(o);${'$'}safe2=Unit.INSTANCE;} return ${'$'}safe2;
            lambdaUnit(StringBuilder): Function0<Unit> return ()->this.fs.touch(o);
            lambdaAny(StringBuilder): Function0<Object> return ()->this.fs.touch(o);
            localFunction(StringBuilder): Object Function0<Object> g=()->this.fs.touch(o); g.invoke(); g.invoke(); Unit u=Unit.INSTANCE; return u;
            s(StringBuilder, Continuation<Object>): Object this.fs.touch(o);
            suspended(StringBuilder, Continuation<Object>): Object s(o,${'$'}completion); s(o,${'$'}completion); Unit u=Unit.INSTANCE; return u;
            nothing(): void return PreconditionsKt.error("no");
            id(T): T return t;
            two(Object, Object): Object return a;
            takesUnit(Unit): int return 3;
            """.trimIndent(), actual)
    }
}
