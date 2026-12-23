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

plugins {
    id("java-library-conventions")
}
java {
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}
dependencies {
    api(project(":maddi-cst-api"))
    // the Kotlin printers reuse the OutputElement building blocks (OutputBuilderImpl, SymbolEnum, KeywordImpl,
    // TextImpl, …) and the import computation, exactly as the Java printers in cst-impl do
    implementation(project(":maddi-cst-impl"))
    // the analyzer's NULLABILITY_* properties: the default nullability verdicts
    api(project(":maddi-cst-analysis"))
    // what the Java-to-X printers share: print messages, the per-thread state, CST queries
    api(project(":maddi-cst-print-translate"))
    // the language-neutral formatter: KotlinTranslator writes files
    implementation(project(":maddi-cst-print"))

    // the tests print Java parsed by the openjdk front end (Java -> Kotlin translation)
    testImplementation(project(":maddi-inspection-api"))
    testImplementation(project(":maddi-inspection-openjdk"))
    testImplementation(project(":maddi-inspection-resource"))
    // org.jspecify.annotations for the snippets' type-use @Nullable/@NonNull, handed to the inspector as a
    // jar-on-classpath (CommonJavaToKotlin): javac 27 recovers a missing annotation import under its written name,
    // javac 26 does not, so without the jar those tests passed on 27 only
    testRuntimeOnly("org.jspecify:jspecify:1.0.0")
    // the JUnit params package for the snippets that use @ParameterizedTest/@MethodSource, the same way: the
    // conventions put junit-jupiter-api on the class path, not params, so 'jar-on-classpath:org/junit/jupiter/params'
    // resolved to nothing and the test passed on javac 27 alone (on 26 the unit is dropped, maddi test gate on laser1)
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-params")
    // a @NullMarked library for the snippets that call one (guava's packages are, since 33.4), handed to the inspector
    // and to kotlinc as a jar-on-classpath: what a library declares non-null or @Nullable, as Spring Security 7 does
    testRuntimeOnly("com.google.guava:guava:33.6.0-jre")
}

tasks.test {
    maxHeapSize = "2g" // kotlinc runs in this JVM
    jvmArgs(
        "--add-exports", "jdk.compiler/com.sun.tools.javac.api=ALL-UNNAMED",
        "--add-exports", "jdk.compiler/com.sun.tools.javac.tree=ALL-UNNAMED",
        "--add-exports", "jdk.compiler/com.sun.tools.javac.code=ALL-UNNAMED",
        "--add-exports", "jdk.compiler/com.sun.tools.javac.parser=ALL-UNNAMED",
        "--add-exports", "jdk.compiler/com.sun.tools.javac.util=ALL-UNNAMED"
    )
}
// The snippet tests' judge: kotlinc 2.4.0, the ratchets' compiler (see maddi-run-openjdk), in the test JVM but in a
// class loader of its own (KotlinCompiler).
// CommonJavaToKotlin.compiles(kotlin) checks that the printed Kotlin compiles, not only that it reads as intended.
val kotlinCompiler = configurations.create("kotlinCompiler") {
    isCanBeResolved = true
    isCanBeConsumed = false
}
dependencies {
    kotlinCompiler("org.jetbrains.kotlin:kotlin-compiler-embeddable:2.4.0")
}
tasks.withType<Test>().configureEach {
    inputs.files(kotlinCompiler).withPropertyName("kotlinCompiler")
    jvmArgumentProviders.add(CommandLineArgumentProvider {
        listOf("-Dmaddi.test.kotlinCompilerClasspath=" + kotlinCompiler.asPath)
    })
}
