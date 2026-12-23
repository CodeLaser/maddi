package io.codelaser.maddi.kotlin.k2

import io.codelaser.maddi.cst.api.info.TypeInfo
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.pointers.KaSymbolPointer
import java.util.IdentityHashMap

/**
 * The library types first reached too deep to load their members, each with its symbol: left open, so that a later
 * visit from a shallower depth can still give it members ([KotlinTypeMapper]). Which visit came first used to decide
 * for good: loading `java.lang.String` reaches `java.util.Iterator` at depth 2, through `Charset`, so a later
 * `list.iterator().next()` found no `next()` -- unless something else happened to load `Iterator` sooner, as
 * `kotlin.ByteArray`'s `ByteIterator` did while that was a type of its own.
 *
 * One per PROJECT, shared by the scans of its source sets, and committed when the K2 session closes: committed at the
 * end of each scan, a type that an upstream set merely mentioned had no members for the sets after it (#221: Gradle's
 * `Directory`, mentioned in Exposed's buildSrc and called in its Gradle plugin). A scan on its own has its own.
 */
internal class LibraryShells {
    private val symbols = IdentityHashMap<TypeInfo, KaSymbolPointer<KaNamedClassSymbol>>()

    operator fun set(typeInfo: TypeInfo, symbol: KaSymbolPointer<KaNamedClassSymbol>) {
        symbols[typeInfo] = symbol
    }

    operator fun contains(typeInfo: TypeInfo): Boolean = typeInfo in symbols

    fun remove(typeInfo: TypeInfo): KaSymbolPointer<KaNamedClassSymbol>? = symbols.remove(typeInfo)

    /**
     * Commit every type still waiting, memberless: its visits are over. Not one the Java front end's
     * `CompiledTypesManager` has completed in the meantime, from its class file.
     */
    fun commit() {
        symbols.keys.filterNot { it.hasBeenInspected() }.forEach { it.builder().commit() }
        symbols.clear()
    }
}
