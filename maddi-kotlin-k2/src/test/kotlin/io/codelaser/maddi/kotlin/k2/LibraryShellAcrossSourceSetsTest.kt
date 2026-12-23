package io.codelaser.maddi.kotlin.k2

import io.codelaser.maddi.inspection.resource.InfoByFqn
import io.codelaser.maddi.inspection.resource.SourceSetImpl
import io.codelaser.maddi.kotlin.api.PlaceholderCensus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * A library type that one source set only reaches through another type's signatures, too deep to load its members, gets
 * them when a later source set calls one (#221). Exposed's buildSrc reaches Gradle's `Directory` that way; frozen
 * without members at the end of that set, it left `layout.projectDirectory.dir("…")` unresolved in the Gradle plugin.
 */
class LibraryShellAcrossSourceSetsTest : KotlinScanTestBase() {

    private fun directory(root: Path, set: String, text: String): Path {
        val dir = Files.createDirectories(root.resolve(set))
        Files.writeString(dir.resolve("$set.kt"), text.trimIndent() + "\n")
        return dir
    }

    @Test
    fun deepenedByALaterSet(@TempDir root: Path) {
        // FileSystem -> WatchService -> WatchKey, named by poll()
        val up = SourceSetImpl.Builder().setName("up").setUri(root.resolve("up").toUri())
            .setSourceDirectories(listOf(directory(root, "up", """
                package up
                class U { fun open(f: java.nio.file.FileSystem): Boolean = f.isOpen }
                """))).build()
        val down = SourceSetImpl.Builder().setName("down").setUri(root.resolve("down").toUri())
            .setDependencies(listOf(up))
            .setSourceDirectories(listOf(directory(root, "down", """
                package down
                class D { fun reset(k: java.nio.file.WatchKey): Boolean = k.reset() }
                """))).build()
        val infoByFqn = InfoByFqn()
        val types = KotlinProjectScan(runtime, infoByFqn)
            .parse(listOf(up, down), emptyList(), Paths.get(System.getProperty("java.home")), emptyList(), listOf())
        val census = PlaceholderCensus.of(types.getValue(down))
        assertEquals(0, census.total, census.dumpLines().joinToString("\n"))
        val key = infoByFqn.allTypes("java.nio.file.WatchKey").single()
        assertTrue(key.methods().any { it.name() == "reset" })
        // the parse leaves no library type open
        assertTrue(listOf("FileSystem", "WatchService", "WatchKey", "WatchEvent", "Path")
            .flatMap { infoByFqn.allTypes("java.nio.file.$it") }.all { it.hasBeenInspected() })
    }
}
