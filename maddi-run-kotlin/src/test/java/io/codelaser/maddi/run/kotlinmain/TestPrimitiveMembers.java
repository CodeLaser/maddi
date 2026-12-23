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
package io.codelaser.maddi.run.kotlinmain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.inspection.mixed.MixedProjectInspector;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;
import io.codelaser.maddi.kotlin.api.PlaceholderCensus;

/**
 * A member of a Kotlin primitive (`i.toString()` 72x on detekt, `b.not()` 17x) has no Java declaration to bind to; each
 * becomes the Java a human writes, which is also what kotlinc compiles (javap, 2.4.0) but for `compareTo`
 * (kotlinc: `Intrinsics.compare`) and `equals` (kotlinc boxes both sides). A nullable receiver is boxed, and keeps
 * binding to the box's own member. `arrayOf(…)` (an intrinsic, no bytecode) is `new T[]{…}`. A class literal
 * `X::class.java` is the Java `X.class`; a bare `X::class` (a KClass) is `Reflection.getOrCreateKotlinClass(X.class)`,
 * as kotlinc compiles it (89 on detekt). ⚠ `.simpleName` reads as a field: the K2-built model of a library Kotlin
 * type keeps properties as fields (pre-existing).
 */
public class TestPrimitiveMembers {
    @Test
    public void eachBecomesTheJavaAHumanWrites(@TempDir Path tmp) throws Exception {
        Path kDir = tmp.resolve("src/main/kotlin");
        Path jDir = tmp.resolve("src/main/java");
        Files.createDirectories(kDir.resolve("a"));
        Files.createDirectories(jDir.resolve("s"));
        Files.writeString(jDir.resolve("s/Trivial.java"), "package s;\npublic class Trivial { public int n; }\n");
        Files.writeString(kDir.resolve("a/K.kt"), """
                package a
                class K {
                    fun d(i: Int): Double = i.toDouble()
                    fun l(i: Int): Long = i.toLong()
                    fun s(i: Int): String = i.toString()
                    fun sd(x: Double): String = x.toString()
                    fun sb(b: Boolean): String = b.toString()
                    fun n(b: Boolean): Boolean = b.not()
                    fun c(i: Int, j: Int): Int = i.compareTo(j)
                    fun p(i: Int, j: Int): Int = i.plus(j)
                    fun h(i: Int): Int = i.hashCode()
                    fun e(i: Int, j: Int): Boolean = i.equals(j)
                    fun sn(i: Int?): String = i.toString()
                    fun cs(c: Char): String = c.toString()
                    fun ci(c: Char): Int = c.code
                    fun arr(): Array<String> = arrayOf("a", "b")
                    fun ints(): IntArray = intArrayOf(1, 2)
                    fun jc(): Class<*> = String::class.java
                    fun kc(): Any = K::class
                    fun pc(): Any = Int::class
                    fun ksn(): String? = K::class.simpleName
                    fun sg(s: String): Char = s.get(0)
                    fun si(s: String): Char = s[0]
                    fun ia(a: IntArray): Int { a[0] = 1; a[1] += 2; return a[1] }
                    fun bi(b: StringBuilder): Char = b[b.length - 1]
                    fun qi(q: CharSequence): Char = q[0]
                    fun inv(i: Int): Int = i.inv()
                    fun cl(a: IntArray): IntArray = a.clone()
                    fun eb(i: Int?, j: Int?): Boolean = i!!.equals(j)
                }
                """);
        SourceSet javaSet = new SourceSetImpl.Builder().setName("java/main")
                .setSourceDirectories(List.of(jDir)).setUri(jDir.toUri()).build();
        SourceSet kotlinSet = new SourceSetImpl.Builder().setName("kotlin/main")
                .setSourceDirectories(List.of(kDir)).setUri(kDir.toUri()).setDependencies(List.of(javaSet)).build();
        String cp = System.getProperty("maddi.k2.classpath", "");
        String stdlib = Stream.of(cp.split(File.pathSeparator))
                .filter(p -> Path.of(p).getFileName().toString().matches("kotlin-stdlib-\\d[^-]*\\.jar")).findFirst().orElseThrow();
        MixedProjectInspector.Result parsed = new MixedProjectInspector().parse(new InputConfigurationImpl.Builder()
                .addSourceSets(javaSet).addSourceSets(kotlinSet).addClassPath(stdlib).build());
        PlaceholderCensus census = PlaceholderCensus.of(parsed.getKotlinTypes());
        assertEquals(0, census.getTotal(), String.join("\n", census.dumpLines()));
        TypeInfo k = parsed.getKotlinTypes().stream().filter(t -> t.simpleName().equals("K")).findFirst().orElseThrow();
        StringBuilder actual = new StringBuilder();
        k.methods().forEach(m -> {
            StringBuilder calls = new StringBuilder();
            m.methodBody().visit((Element e) -> {
                if (e instanceof MethodCall mc) calls.append(" -> ").append(mc.methodInfo().fullyQualifiedName());
                return true;
            });
            actual.append(m.name()).append(": ").append(m.methodBody().statements()).append(calls).append('\n');
        });
        assertEquals("""
                d: [return (double)i;]
                l: [return (long)i;]
                s: [return String.valueOf(i);] -> java.lang.String.valueOf(int)
                sd: [return String.valueOf(x);] -> java.lang.String.valueOf(double)
                sb: [return String.valueOf(b);] -> java.lang.String.valueOf(boolean)
                n: [return !b;]
                c: [return Integer.compare(i,j);] -> java.lang.Integer.compare(int,int)
                p: [return i+j;]
                h: [return Integer.hashCode(i);] -> java.lang.Integer.hashCode(int)
                e: [return i==j;]
                sn: [return i.toString();] -> java.lang.Integer.toString()
                cs: [return String.valueOf(c);] -> java.lang.String.valueOf(char)
                ci: [return CharCodeKt.getCode(c);] -> kotlin.CharCodeKt.getCode(char)
                arr: [return new String[]{"a","b"};]
                ints: [return new int[]{1,2};]
                jc: [return String.class;]
                kc: [return Reflection.getOrCreateKotlinClass(K.class);] -> kotlin.jvm.internal.Reflection.getOrCreateKotlinClass(Class)
                pc: [return Reflection.getOrCreateKotlinClass(int.class);] -> kotlin.jvm.internal.Reflection.getOrCreateKotlinClass(Class)
                ksn: [return Reflection.getOrCreateKotlinClass(K.class).simpleName;] -> kotlin.jvm.internal.Reflection.getOrCreateKotlinClass(Class)
                sg: [return s.charAt(0);] -> java.lang.String.charAt(int)
                si: [return s.charAt(0);] -> java.lang.String.charAt(int)
                ia: [a[0]=1;, a[1]+=2;, return a[1];]
                bi: [return b.charAt(b.length()-1);] -> java.lang.AbstractStringBuilder.charAt(int) -> java.lang.AbstractStringBuilder.length()
                qi: [return q.charAt(0);] -> java.lang.CharSequence.charAt(int)
                inv: [return ~i;]
                cl: [return a.clone();] -> java.lang.Object.clone()
                eb: [return Objects.equals(i,j);] -> java.util.Objects.equals(Object,Object)
                """, actual.toString());
    }
}
