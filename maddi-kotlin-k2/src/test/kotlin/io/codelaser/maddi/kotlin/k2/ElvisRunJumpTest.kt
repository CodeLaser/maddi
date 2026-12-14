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
 * #98: `a ?: run { … } ?: error(…)`, Exposed's `override val dialect by lazy { … }` in Database and R2dbcDatabase. The
 * jump elvis is lowered to a guard on a temporary ([controlFlowElvisLowering]); its left operand, itself an elvis with
 * a scope function on the right, used to be converted as one expression, so the `run` stayed a call. Its statements
 * now come first, as for any value evaluated unconditionally. A left operand that needs none (`plain`) is unchanged.
 */
class ElvisRunJumpTest : KotlinScanTestBase() {

    private val types: List<TypeInfo> by lazy {
        KotlinScan(runtime, sourceSet).parse("erj/Erj.kt", """
            package erj
            class Cfg(val explicit: StringBuilder?)
            class E(private val cfg: Cfg, private val m: Map<String, () -> StringBuilder>) {
                val lazyValue: StringBuilder by lazy {
                    cfg.explicit
                        ?: run { m["k"]?.invoke() }
                        ?: error("none")
                }
                fun declared(): StringBuilder { val v = cfg.explicit ?: run { m["k"]?.invoke() } ?: error("none"); return v }
                fun returned(): StringBuilder = cfg.explicit ?: run { val f = m["k"]; f?.invoke() } ?: throw IllegalStateException()
                fun plain(): StringBuilder = cfg.explicit ?: m["k"]?.invoke() ?: error("none")
            }
            """.trimIndent() + "\n")
    }

    private fun type(name: String) = types.flatMap { it.recursiveSubTypeStream().toList() }.first { it.simpleName() == name }

    @Test
    fun theShapes() {
        val census = PlaceholderCensus.of(types)
        val e = type("E")
        val lambda = "lazy: " + e.fields().first { it.name().startsWith("lazyValue") }.initializer()
        val actual = listOf("declared", "returned", "plain").joinToString("\n") { n ->
            "$n: " + e.methods().first { it.name() == n }.methodBody().statements().joinToString(" ")
        } + "\n" + lambda
        assertEquals(0, census.total, census.dumpLines().joinToString("\n"))
        assertEquals("""
            declared: StringBuilder ${'$'}elvis1; if(this.cfg.explicit!=null){${'$'}elvis1=this.cfg.explicit;}else{StringBuilder ${'$'}run0;{Function0<StringBuilder> ${'$'}nullSafe0=this.m.get("k");${'$'}run0=${'$'}nullSafe0==null?null:${'$'}nullSafe0.invoke();}${'$'}elvis1=${'$'}run0;} StringBuilder ${'$'}elvis0=${'$'}elvis1; if(${'$'}elvis0==null){throw new IllegalStateException(String.valueOf("none"));} StringBuilder v=${'$'}elvis0; return v;
            returned: StringBuilder ${'$'}elvis3; if(this.cfg.explicit!=null){${'$'}elvis3=this.cfg.explicit;}else{StringBuilder ${'$'}run1;{Function0<StringBuilder> f=this.m.get("k");${'$'}run1=f==null?null:f.invoke();}${'$'}elvis3=${'$'}run1;} StringBuilder ${'$'}elvis2=${'$'}elvis3; if(${'$'}elvis2==null){throw new IllegalStateException();} return ${'$'}elvis2;
            plain: StringBuilder ${'$'}elvis4=this.cfg.explicit==null?this.m.get("k")==null?null:this.m.get("k").invoke():this.cfg.explicit; if(${'$'}elvis4==null){throw new IllegalStateException(String.valueOf("none"));} return ${'$'}elvis4;
            lazy: LazyKt.lazy(()->{StringBuilder ${'$'}elvis6;if(cfg.explicit!=null){${'$'}elvis6=cfg.explicit;}else{StringBuilder ${'$'}run2;{Function0<StringBuilder> ${'$'}nullSafe1=this.m.get("k");${'$'}run2=${'$'}nullSafe1==null?null:${'$'}nullSafe1.invoke();}${'$'}elvis6=${'$'}run2;}StringBuilder ${'$'}elvis5=${'$'}elvis6;if(${'$'}elvis5==null){throw new IllegalStateException(String.valueOf("none"));}return ${'$'}elvis5;})
            """.trimIndent(), actual)
    }
}
