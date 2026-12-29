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

package io.codelaser.maddi.inspection.mixed

import io.codelaser.maddi.cst.api.expression.ConstructorCall
import io.codelaser.maddi.cst.api.expression.MethodCall
import io.codelaser.maddi.cst.api.info.TypeInfo
import io.codelaser.maddi.inspection.api.integration.JavaInspector
import io.codelaser.maddi.inspection.api.integration.JavaInspector.InvalidationState.INVALID
import io.codelaser.maddi.inspection.api.integration.JavaInspector.InvalidationState.UNCHANGED
import io.codelaser.maddi.inspection.openjdk.JavaInspectorImpl
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl
import io.codelaser.maddi.inspection.resource.SourceSetImpl
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

/**
 * After a mixed parse, the Java inspector parses a changed Java file again; the Kotlin types of the same source set are
 * not parsed again, and keep their objects. The Java inspector records no file for a Kotlin type, and took it for what a
 * dropped file left behind: it forgot the type, and the Java that calls it got another object, loaded from its stub.
 */
class TestMixedJavaReparse {
    @field:TempDir
    lateinit var root: Path

    private val caller = "package j;\nimport k.Greeter;\npublic class Caller {\n" +
            "    public String hi() { return new Greeter().greet(\"x\"); }\n}\n"

    private fun write(path: String, content: String) {
        val file = root.resolve(path)
        Files.createDirectories(file.parent)
        Files.writeString(file, content)
    }

    /** one source set with this Java and one Kotlin class; Caller is edited and parsed again */
    private fun callerParsedAgain() {
        write("j/Caller.java", caller)
        write("k/Greeter.kt", "package k\n\nclass Greeter {\n    fun greet(n: String): String = \"hi \" + n\n}\n")
        val jar = Path.of(JvmOverloads::class.java.protectionDomain.codeSource.location.toURI())
        val stdlib = SourceSetImpl.Builder().setName(jar.fileName.toString()).setSourceDirectories(listOf())
            .setUri(jar.toUri()).setLibrary(true).setExternalLibrary(true).build()
        val main = SourceSetImpl.Builder().setName("main").setSourceDirectories(listOf(root)).setUri(root.toUri())
            .setDependencies(listOf(stdlib)).build()
        val first = MixedProjectInspector(
            MixedProjectInspector.Settings(newJavaInspector = { JavaInspectorImpl(true, true) })
        ).parse(InputConfigurationImpl.Builder().addClassPathParts(stdlib).addSourceSets(main).build())
        val greeter = first.kotlinTypes.single { it.fullyQualifiedName() == "k.Greeter" }
        assertCallsLiveGreeter(first.javaTypes, greeter)

        write("j/Caller.java", caller.replace("\"x\"", "\"y\""))
        val sourceSet = first.javaTypes.first().compilationUnit().sourceSet()
        val changed = first.javaInspector.reloadSources(
            InputConfigurationImpl.Builder().addSourceSets(sourceSet).build(), mapOf()
        ).sourceHasChanged()
        val again = first.javaInspector.parse(mapOf(), JavaInspector.ParseOptions.Builder()
            .setInvalidated { if (changed.contains(it)) INVALID else UNCHANGED }.build())
        assertCallsLiveGreeter(again.parseResult().primaryTypes(), greeter)
    }

    private fun assertCallsLiveGreeter(java: Collection<TypeInfo>, greeter: TypeInfo) {
        val called = mutableListOf<TypeInfo>()
        java.single { it.simpleName() == "Caller" }.findUniqueMethod("hi", 0).methodBody().visit { e ->
            if (e is MethodCall) called += e.methodInfo().typeInfo()
            if (e is ConstructorCall) called += e.constructor().typeInfo()
            true
        }
        assertEquals(2, called.size, "new Greeter() and greet()")
        called.forEach { assertSame(greeter, it, "Caller must refer to the Greeter that the Kotlin parse made") }
    }

    @DisplayName("one of two Java files is parsed again: the Kotlin type it calls keeps its object")
    @Test
    fun oneFile() {
        write("j/Other.java", "package j;\npublic class Other {\n}\n")
        callerParsedAgain()
    }

    @DisplayName("every Java file of the source set is parsed again: the Kotlin type they call keeps its object")
    @Test
    fun wholeSourceSet() {
        callerParsedAgain()
    }
}
