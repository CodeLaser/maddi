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

package io.codelaser.maddi.aapi.archive.libs.kotlin;

import io.codelaser.maddi.annotation.Identity;
import io.codelaser.maddi.annotation.Independent;
import io.codelaser.maddi.annotation.Modified;
import io.codelaser.maddi.annotation.NotModified;
import io.codelaser.maddi.annotation.NotNull;
import kotlin.Pair;
import kotlin.Unit;
import kotlin.jvm.functions.Function1;
import kotlin.jvm.functions.Function2;
import kotlin.ranges.IntRange;
import kotlin.sequences.Sequence;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;

/**
 * The annotated API for {@code kotlin.collections}: the extension functions every Kotlin codebase calls on a
 * collection. Each is a static whose first parameter is the receiver — what kotlinc emits, and what maddi
 * models since #43.
 * <p>
 * ⛔ NAME THE PART CLASS, NOT THE FACADE. {@code kotlin.collections.CollectionsKt} is a multifile class facade:
 * it declares NOTHING (a private constructor) and {@code extends CollectionsKt___CollectionsKt}, from which it
 * inherits every method. A contract written against the facade is dropped — "Ignoring method … not found in
 * target type" — leaving a {@code .json} that holds the type with no method contracts at all, and a green
 * build. The part class is also what a CALL names: {@code jvmFacadeClassId} reads the symbol's FIR
 * containerSource, whose ClassId for a multifile part is the part
 * ({@code FacadeAndExtensionTest.aMultifileFacadeCallNamesTheClassThatDeclaresIt} pins it).
 */
public class KotlinCollections {
    public static final String PACKAGE_NAME = "kotlin.collections";

    /*
    public inline fun <T, R> Iterable<T>.map(transform: (T) -> R): List<R>

    A fresh list of transformed elements: the receiver is read, never written. What `transform` modifies is the
    caller's business, and its own contract's -- not this one's.
    */
    class CollectionsKt___CollectionsKt$ {

        /* census 2026-12-23 (maddi#268): the receiver is read and never written */
        @Independent(hc = true)
        @NotNull
        static <T> List<T> filterIndexed(@NotModified Iterable<? extends T> receiver,
                                         Function2<? super Integer, ? super T, Boolean> predicate) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T, R> List<R> mapIndexedNotNull(@NotModified Iterable<? extends T> receiver,
                                                Function2<? super Integer, ? super T, ? extends R> transform) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T, K, V> Map<K, V> associateBy(@NotModified Iterable<? extends T> receiver,
                                               Function1<? super T, ? extends K> keySelector,
                                               Function1<? super T, ? extends V> valueTransform) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T, K, V> Map<K, List<V>> groupBy(@NotModified Iterable<? extends T> receiver,
                                                 Function1<? super T, ? extends K> keySelector,
                                                 Function1<? super T, ? extends V> valueTransform) {
            return null;
        }

        /* the destination is written and returned */
        static <T, C extends Collection<? super T>> C filterTo(@NotModified Iterable<? extends T> receiver, @Modified C destination,
                                                               Function1<? super T, Boolean> predicate) {
            return null;
        }

        static <T, K, V, M extends Map<? super K, ? super V>> M associateTo(@NotModified Iterable<? extends T> receiver, @Modified M destination,
                Function1<? super T, ? extends Pair<? extends K, ? extends V>> transform) {
            return null;
        }

        /* census 2026-11-16 (maddi-mod#15): fresh copies; the receiver is only read */
        @Independent(hc = true)
        @NotNull
        static <T> HashSet<T> toHashSet(@NotModified Iterable<? extends T> receiver) {
            return null;
        }

        @Independent
        @NotNull
        static float[] toFloatArray(@NotModified Collection<Float> receiver) {
            return null;
        }

        /* census 2026-11-15 (maddi-mod#15): read-only, the receiver is read and never written */
        /* the destination is written (the defaults say so); the receiver only read. Returns the destination. */
        static <T, R, C extends Collection<? super R>> C flatMapTo(@NotModified Iterable<? extends T> receiver,
                C destination, Function1<? super T, ? extends Iterable<? extends R>> transform) {
            return null;
        }

        /* a lazy indexing VIEW of the receiver: dependent, so no @Independent */
        @NotNull
        static <T> Iterable<kotlin.collections.IndexedValue<T>> withIndex(@NotModified Iterable<? extends T> receiver) {
            return null;
        }

        /* as joinToString, into a buffer, which is written; returns the buffer */
        static <T, A extends Appendable> A joinTo(@NotModified Iterable<? extends T> receiver, A buffer,
                                                  @NotModified CharSequence separator, @NotModified CharSequence prefix,
                                                  @NotModified CharSequence postfix, int limit,
                                                  @NotModified CharSequence truncated,
                                                  Function1<? super T, ? extends CharSequence> transform) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T, R> List<R> map(@NotModified Iterable<? extends T> receiver,
                                  Function1<? super T, ? extends R> transform) {
            return null;
        }

        /*
        public inline fun <T> Iterable<T>.forEach(action: (T) -> Unit): Unit

        Reads the receiver and hands each element to `action`. It writes nothing itself; whether `action`
        modifies what it is given is `action`'s contract, not this one's.
        */
        static <T> void forEach(@NotModified Iterable<? extends T> receiver,
                                Function1<? super T, Unit> action) {
        }

        /*
        public inline fun <T> Iterable<T>.filter(predicate: (T) -> Boolean): List<T>

        A fresh list holding the elements that passed; the receiver is read, never written. The result shares
        the receiver's ELEMENTS, which is exactly what @Independent(hc=true) says.
        */
        @Independent(hc = true)
        @NotNull
        static <T> List<T> filter(@NotModified Iterable<? extends T> receiver,
                                  Function1<? super T, Boolean> predicate) {
            return null;
        }

        /*
        public fun <T> Iterable<T>.any(): Boolean
        public inline fun <T> Iterable<T>.any(predicate: (T) -> Boolean): Boolean
        public inline fun <T> Iterable<T>.all(predicate: (T) -> Boolean): Boolean
        public fun <T> Iterable<T>.none(): Boolean
        public inline fun <T> Iterable<T>.none(predicate: (T) -> Boolean): Boolean

        The read-only predicates: each walks the receiver and answers a boolean, writing nothing. Uncontracted,
        `includes?.any { it.matches(path) }` marked a field modified that Java's `stream().anyMatch(..)` does not.
        */
        static <T> boolean any(@NotModified Iterable<? extends T> receiver) {
            return false;
        }

        static <T> boolean any(@NotModified Iterable<? extends T> receiver,
                               Function1<? super T, Boolean> predicate) {
            return false;
        }

        static <T> boolean all(@NotModified Iterable<? extends T> receiver,
                               Function1<? super T, Boolean> predicate) {
            return false;
        }

        static <T> boolean none(@NotModified Iterable<? extends T> receiver) {
            return false;
        }

        static <T> boolean none(@NotModified Iterable<? extends T> receiver,
                                Function1<? super T, Boolean> predicate) {
            return false;
        }

        /*
        public operator fun <T> Iterable<T>.contains(element: T): Boolean

        What `x in coll` calls when the element's type is not the collection's (`text in knownAnys`, a String? in a
        Set<String>): K2 resolves the extension, not Set.contains. Once maddi followed K2 there, detekt's
        MethodSignatureKt, SuppressionsKt and StringListSupport went @Immutable(hc=true) -> @FinalFields.
        */
        static <T> boolean contains(@NotModified Iterable<? extends T> receiver, T element) {
            return false;
        }

        /*
        THE READ-ONLY EXTENSIONS, ranked by the library-call census (-Dmaddi.libraryCallDump over detekt, coil and
        javalin): the calls into kotlin.collections that pass a receiver the defaults would call MODIFIED. Measured
        before these existed (TestKotlinCollectionReadsVsJava): a field only read through `s.joinToString()`,
        `l.firstOrNull()`, `s.mapNotNull { .. }` and 17 more was reported modified, where the Java twin -- the same
        read -- is not.

        Each reads its receiver and writes nothing. A fresh collection is @Independent(hc=true): it shares the
        receiver's elements and nothing else. An ELEMENT returned is @Independent(hc=true) too, as java.util.List.get
        is. A VIEW over the receiver (asSequence, withIndex) is dependent, so it carries no @Independent; nor does
        fold, which returns its accumulator. What a lambda argument does is its own contract's business, as for map.

        ⛔ Not here: the @InlineOnly members (isNotEmpty, orEmpty, find, error, require, ...). kotlinc inlines them and
        emits no method, so there is nothing for a contract to name; the front end lowers them instead.
        */
        @NotNull
        static <T> String joinToString(@NotModified Iterable<? extends T> receiver, @NotModified CharSequence separator,
                                       @NotModified CharSequence prefix, @NotModified CharSequence postfix, int limit,
                                       @NotModified CharSequence truncated,
                                       Function1<? super T, ? extends CharSequence> transform) {
            return null;
        }

        @Independent(hc = true)
        static <T> T first(@NotModified Iterable<? extends T> receiver) {
            return null;
        }

        @Independent(hc = true)
        static <T> T first(@NotModified List<? extends T> receiver) {
            return null;
        }

        @Independent(hc = true)
        static <T> T first(@NotModified Iterable<? extends T> receiver, Function1<? super T, Boolean> predicate) {
            return null;
        }

        @Independent(hc = true)
        static <T> T firstOrNull(@NotModified Iterable<? extends T> receiver) {
            return null;
        }

        @Independent(hc = true)
        static <T> T firstOrNull(@NotModified List<? extends T> receiver) {
            return null;
        }

        @Independent(hc = true)
        static <T> T firstOrNull(@NotModified Iterable<? extends T> receiver, Function1<? super T, Boolean> predicate) {
            return null;
        }

        @Independent(hc = true)
        static <T> T last(@NotModified Iterable<? extends T> receiver) {
            return null;
        }

        @Independent(hc = true)
        static <T> T last(@NotModified List<? extends T> receiver) {
            return null;
        }

        @Independent(hc = true)
        static <T> T lastOrNull(@NotModified Iterable<? extends T> receiver) {
            return null;
        }

        @Independent(hc = true)
        static <T> T lastOrNull(@NotModified List<? extends T> receiver) {
            return null;
        }

        /*
        public fun Iterable<Double>.min(): Double     @JvmName("minOrThrow"), and the Float and Comparable overloads;
        `minOf { }` / `maxOf { }` (@InlineOnly) are lowered to `minOrThrow(map(..))` / `maxOrThrow(map(..))`.

        The three erase to one `minOrThrow(Iterable)` and differ only by type argument and return type, which Java
        cannot declare side by side (a name clash). The `$Tag` suffix names the same target method: the hints parser
        strips it and matches the overload on its full signature (type arguments and return type).
        */
        static double minOrThrow$Double(@NotModified Iterable<Double> receiver) {
            return 0d;
        }

        static float minOrThrow$Float(@NotModified Iterable<Float> receiver) {
            return 0f;
        }

        @Independent(hc = true)
        static <T extends Comparable<? super T>> T minOrThrow$Comparable(@NotModified Iterable<? extends T> receiver) {
            return null;
        }

        static double maxOrThrow$Double(@NotModified Iterable<Double> receiver) {
            return 0d;
        }

        static float maxOrThrow$Float(@NotModified Iterable<Float> receiver) {
            return 0f;
        }

        @Independent(hc = true)
        static <T extends Comparable<? super T>> T maxOrThrow$Comparable(@NotModified Iterable<? extends T> receiver) {
            return null;
        }

        /* the predicate forms: `findLast` (@InlineOnly) is lowered to them */
        @Independent(hc = true)
        static <T> T lastOrNull(@NotModified Iterable<? extends T> receiver, Function1<? super T, Boolean> predicate) {
            return null;
        }

        @Independent(hc = true)
        static <T> T lastOrNull(@NotModified List<? extends T> receiver, Function1<? super T, Boolean> predicate) {
            return null;
        }

        @Independent(hc = true)
        static <T> T single(@NotModified Iterable<? extends T> receiver) {
            return null;
        }

        @Independent(hc = true)
        static <T> T single(@NotModified List<? extends T> receiver) {
            return null;
        }

        @Independent(hc = true)
        static <T> T singleOrNull(@NotModified Iterable<? extends T> receiver) {
            return null;
        }

        @Independent(hc = true)
        static <T> T singleOrNull(@NotModified List<? extends T> receiver) {
            return null;
        }

        @Independent(hc = true)
        static <T> T singleOrNull(@NotModified Iterable<? extends T> receiver, Function1<? super T, Boolean> predicate) {
            return null;
        }

        @Independent(hc = true)
        static <T> T elementAt(@NotModified Iterable<? extends T> receiver, int index) {
            return null;
        }

        @Independent(hc = true)
        static <T> T getOrNull(@NotModified List<? extends T> receiver, int index) {
            return null;
        }

        static <T> int count(@NotModified Iterable<? extends T> receiver) {
            return 0;
        }

        static <T> int count(@NotModified Iterable<? extends T> receiver, Function1<? super T, Boolean> predicate) {
            return 0;
        }

        static <T> int indexOf(@NotModified Iterable<? extends T> receiver, @NotModified T element) {
            return 0;
        }

        static <T> int indexOf(@NotModified List<? extends T> receiver, @NotModified T element) {
            return 0;
        }

        @Independent(hc = true)
        @NotNull
        static <T, R> List<R> mapNotNull(@NotModified Iterable<? extends T> receiver,
                                         Function1<? super T, ? extends R> transform) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T, R> List<R> flatMap(@NotModified Iterable<? extends T> receiver,
                                      Function1<? super T, ? extends Iterable<? extends R>> transform) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> filterNot(@NotModified Iterable<? extends T> receiver,
                                     Function1<? super T, Boolean> predicate) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> toList(@Independent(hc = true) @NotModified Iterable<? extends T> receiver) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> Set<T> toSet(@Independent(hc = true) @NotModified Iterable<? extends T> receiver) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> toMutableList(@Independent(hc = true) @NotModified Iterable<? extends T> receiver) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> toMutableList(@Independent(hc = true) @NotModified Collection<? extends T> receiver) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> Set<T> toMutableSet(@Independent(hc = true) @NotModified Iterable<? extends T> receiver) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> distinct(@NotModified Iterable<? extends T> receiver) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> reversed(@NotModified Iterable<? extends T> receiver) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> take(@NotModified Iterable<? extends T> receiver, int n) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> drop(@NotModified Iterable<? extends T> receiver, int n) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> takeWhile(@NotModified Iterable<? extends T> receiver,
                                     Function1<? super T, Boolean> predicate) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> sortedWith(@NotModified Iterable<? extends T> receiver,
                                      @NotModified Comparator<? super T> comparator) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T, R extends Comparable<? super R>> List<T> sortedBy(@NotModified Iterable<? extends T> receiver,
                                                                     Function1<? super T, ? extends R> selector) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T, R extends Comparable<? super R>> List<T> sortedByDescending(
                @NotModified Iterable<? extends T> receiver, Function1<? super T, ? extends R> selector) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T extends Comparable<? super T>> List<T> sorted(@NotModified Iterable<? extends T> receiver) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T, K> Map<K, List<T>> groupBy(@NotModified Iterable<? extends T> receiver,
                                              Function1<? super T, ? extends K> keySelector) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T, K> Map<K, T> associateBy(@NotModified Iterable<? extends T> receiver,
                                            Function1<? super T, ? extends K> keySelector) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T, K, V> Map<K, V> associate(@NotModified Iterable<? extends T> receiver,
                                             Function1<? super T, ? extends Pair<? extends K, ? extends V>> transform) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> Pair<List<T>, List<T>> partition(@NotModified Iterable<? extends T> receiver,
                                                   Function1<? super T, Boolean> predicate) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> plus(@NotModified Iterable<? extends T> receiver, @NotModified T element) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> plus(@NotModified Collection<? extends T> receiver, @NotModified T element) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> plus(@NotModified Iterable<? extends T> receiver,
                                @NotModified Iterable<? extends T> elements) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> plus(@NotModified Collection<? extends T> receiver,
                                @NotModified Iterable<? extends T> elements) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> minus(@NotModified Iterable<? extends T> receiver, @NotModified T element) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> minus(@NotModified Iterable<? extends T> receiver,
                                 @NotModified Iterable<? extends T> elements) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> Set<T> union(@NotModified Iterable<? extends T> receiver, @NotModified Iterable<? extends T> other) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> Set<T> intersect(@NotModified Iterable<? extends T> receiver,
                                    @NotModified Iterable<? extends T> other) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> Set<T> subtract(@NotModified Iterable<? extends T> receiver,
                                   @NotModified Iterable<? extends T> other) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T, R> List<Pair<T, R>> zip(@NotModified Iterable<? extends T> receiver,
                                           @NotModified Iterable<? extends R> other) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<List<T>> chunked(@NotModified Iterable<? extends T> receiver, int size) {
            return null;
        }

        /*
        public fun Iterable<Double>.maxOrNull(): Double?, and the Float and Comparable overloads: tagged as minOrThrow
        is. Until the parser matched on the full signature, the one untagged Comparable contract landed on the Double
        overload; with it, Double and Float had none.
        */
        static Double maxOrNull$Double(@NotModified Iterable<Double> receiver) {
            return null;
        }

        static Float maxOrNull$Float(@NotModified Iterable<Float> receiver) {
            return null;
        }

        @Independent(hc = true)
        static <T extends Comparable<? super T>> T maxOrNull$Comparable(@NotModified Iterable<? extends T> receiver) {
            return null;
        }

        static Double minOrNull$Double(@NotModified Iterable<Double> receiver) {
            return null;
        }

        static Float minOrNull$Float(@NotModified Iterable<Float> receiver) {
            return null;
        }

        @Independent(hc = true)
        static <T extends Comparable<? super T>> T minOrNull$Comparable(@NotModified Iterable<? extends T> receiver) {
            return null;
        }

        /* the accumulator comes back: dependent on `initial`, so no @Independent */
        static <T, R> R fold(@NotModified Iterable<? extends T> receiver, R initial,
                             Function2<? super R, ? super T, ? extends R> operation) {
            return null;
        }

        /* VIEWS over the receiver: they read it later, so they are dependent on it -- no @Independent */
        @NotNull
        static <T> Sequence<T> asSequence(@NotModified Iterable<? extends T> receiver) {
            return null;
        }

        /* the tail ranked by the census after the Sequence/Array round: each only reads the receiver */
        @Independent(hc = true)
        @NotNull
        static <T> List<T> filterNotNull(@NotModified Iterable<? extends T> receiver) {
            return null;
        }

        static <T> int indexOfFirst(@NotModified Iterable<? extends T> receiver, Function1<? super T, Boolean> predicate) {
            return 0;
        }

        static <T> int indexOfFirst(@NotModified List<? extends T> receiver, Function1<? super T, Boolean> predicate) {
            return 0;
        }

        @Independent
        @NotNull
        static byte[] toByteArray(@NotModified Collection<Byte> receiver) {
            return null;
        }

        /*
        @JvmName("sumOfInt") public fun Iterable<Int>.sum(): Int
        ... and the Byte, Short, Long, Float and Double overloads, each with its own @JvmName

        Walks the receiver and adds; it writes nothing. The six erase to one `sum(Iterable)`, so only their JVM names
        tell them apart, and a contract could not reach them until the front end built the stdlib under those names
        (#15). The `sumOf { .. }` forms are @InlineOnly: no method for a contract to name.
        */
        static int sumOfByte(@NotModified Iterable<Byte> receiver) {
            return 0;
        }

        static int sumOfShort(@NotModified Iterable<Short> receiver) {
            return 0;
        }

        static int sumOfInt(@NotModified Iterable<Integer> receiver) {
            return 0;
        }

        static long sumOfLong(@NotModified Iterable<Long> receiver) {
            return 0L;
        }

        static float sumOfFloat(@NotModified Iterable<Float> receiver) {
            return 0f;
        }

        static double sumOfDouble(@NotModified Iterable<Double> receiver) {
            return 0d;
        }

        /*
        THE SECOND CENSUS BATCH (detekt, 2026-10-10, #15): read-only extensions an uncontracted call made modify their
        receiver. flatMapSequence was bound to flatMap's contract until the front end kept the JVM names apart.
        mapTo writes its destination, which is left at the default (modified).
        */
        @Independent(hc = true)
        @NotNull
        static <T, R> List<R> flatMapSequence(@NotModified Iterable<? extends T> receiver, Function1<? super T, ? extends Sequence<? extends R>> transform) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T, R> List<R> mapIndexed(@NotModified Iterable<? extends T> receiver, Function2<? super Integer, ? super T, ? extends R> transform) {
            return null;
        }

        static <T, R extends Comparable<? super R>> T maxByOrNull(@NotModified Iterable<? extends T> receiver, Function1<? super T, ? extends R> selector) {
            return null;
        }

        static <T, R extends Comparable<? super R>> T minByOrNull(@NotModified Iterable<? extends T> receiver, Function1<? super T, ? extends R> selector) {
            return null;
        }

        static <S, T extends S> S reduce(@NotModified Iterable<? extends T> receiver, Function2<? super S, ? super T, ? extends S> operation) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T, R> List<R> scan(@NotModified Iterable<? extends T> receiver, R initial, Function2<? super R, ? super T, ? extends R> operation) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T, R> List<Pair<T, R>> zip(@NotModified Iterable<? extends T> receiver, @NotModified R[] other) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<Pair<T, T>> zipWithNext(@NotModified Iterable<? extends T> receiver) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<List<T>> windowed(@NotModified Iterable<? extends T> receiver, int size, int step, boolean partialWindows) {
            return null;
        }

        @Independent
        @NotNull
        static int[] toIntArray(@NotModified Collection<Integer> receiver) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> takeLastWhile(@NotModified List<? extends T> receiver, Function1<? super T, Boolean> predicate) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> dropLastWhile(@NotModified List<? extends T> receiver, Function1<? super T, Boolean> predicate) {
            return null;
        }

        static <T> T single(@NotModified Iterable<? extends T> receiver, Function1<? super T, Boolean> predicate) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T, K> List<T> distinctBy(@NotModified Iterable<? extends T> receiver, Function1<? super T, ? extends K> selector) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <K, V> Map<K, V> associateWith(@NotModified Iterable<? extends K> receiver, Function1<? super K, ? extends V> valueSelector) {
            return null;
        }

        static <T> void forEachIndexed(@NotModified Iterable<? extends T> receiver, Function2<? super Integer, ? super T, Unit> action) {
        }

        /* returns its receiver: what `action` does to the elements is `action`'s contract */
        @Identity
        @NotNull
        static <T, C extends Iterable<? extends T>> C onEach(@NotModified C receiver, Function1<? super T, Unit> action) {
            return null;
        }

        static <T, R, C extends Collection<? super R>> C mapTo(@NotModified Iterable<? extends T> receiver, C destination, Function1<? super T, ? extends R> transform) {
            return null;
        }
    }

    /*
    public fun <K, V> mapOf(vararg pairs: Pair<K, V>): Map<K, V>

    Builds a map holding the pairs' contents as hidden content; it modifies none of them.
    */
    class MapsKt__MapsKt$ {

        /* census 2026-12-23 (maddi#268): the receiver is read and never written */
        @Independent(hc = true)
        @NotNull
        static <K, V> Map<K, V> filterNot(@NotModified Map<? extends K, ? extends V> receiver,
                                          Function1<? super Map.Entry<? extends K, ? extends V>, Boolean> predicate) {
            return null;
        }

        /* the map is written, the pairs are only read */
        static <K, V> void putAll(@Modified Map<? super K, ? super V> receiver,
                                  @NotModified Pair<? extends K, ? extends V>[] pairs) {
        }

        static <K, V> void putAll(@Modified Map<? super K, ? super V> receiver,
                                  @NotModified Iterable<? extends Pair<? extends K, ? extends V>> pairs) {
        }

        static <K, V> void putAll(@Modified Map<? super K, ? super V> receiver,
                                  @NotModified Sequence<? extends Pair<? extends K, ? extends V>> pairs) {
        }

        /* census 2026-11-15 (maddi-mod#15): read-only, the receiver is read and never written */
        @Independent(hc = true)
        @NotNull
        static <K, V> Map<K, V> plus(@NotModified Map<? extends K, ? extends V> receiver,
                                     @NotModified Map<? extends K, ? extends V> map) {
            return null;
        }

        /* the value for the key, or NoSuchElementException */
        @Independent(hc = true)
        static <K, V> V getValue(@NotModified Map<K, ? extends V> receiver, K key) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        @SafeVarargs
        static <K, V> Map<K, V> mutableMapOf(@Independent(hc = true) @NotModified Pair<? extends K, ? extends V>... pairs) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        @SafeVarargs
        static <K, V> Map<K, V> mapOf(@Independent(hc = true) @NotModified Pair<? extends K, ? extends V>... pairs) {
            return null;
        }

        /* a fresh mutable copy: shares the receiver's keys and values, nothing else */
        @Independent(hc = true)
        @NotNull
        static <K, V> Map<K, V> toMutableMap(@NotModified Map<? extends K, ? extends V> receiver) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <K, V> Map<K, V> emptyMap() {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <K, V, R> Map<K, R> mapValues(@NotModified Map<? extends K, ? extends V> receiver,
                                             Function1<? super Map.Entry<? extends K, ? extends V>, ? extends R> transform) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <K, V> Map<K, V> filterValues(@NotModified Map<? extends K, ? extends V> receiver, Function1<? super V, Boolean> predicate) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <K, V> Map<K, V> filterKeys(@NotModified Map<? extends K, ? extends V> receiver, Function1<? super K, Boolean> predicate) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <K, V, R> Map<R, V> mapKeys(@NotModified Map<? extends K, ? extends V> receiver, Function1<? super Map.Entry<? extends K, ? extends V>, ? extends R> transform) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <K, V> Map<K, V> toMap(@NotModified Iterable<? extends Pair<? extends K, ? extends V>> receiver) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <K, V> Map<K, V> toMap(@NotModified Pair<? extends K, ? extends V>[] receiver) {
            return null;
        }

        /* a fresh read-only copy ('val entries = entries.toMap()'): shares the receiver's keys and values */
        @Independent(hc = true)
        @NotNull
        static <K, V> Map<K, V> toMap(@NotModified Map<? extends K, ? extends V> receiver) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <K, V> Map<K, V> plus(@NotModified Map<? extends K, ? extends V> receiver, @NotModified Pair<? extends K, ? extends V> pair) {
            return null;
        }
    }

    /*
    The read-only collection factories. `listOf`, `setOf` and their empty forms are the most-called functions in
    any Kotlin codebase, and a `val x = setOf(..)` or `= emptySet()` field stays @Dependent without them — which
    caps its type. Each returns a fresh (or, for the empty forms, a shared constant) read-only collection holding
    the arguments as hidden content, and modifies nothing it is given.

    ⛔ The single-element overloads live in the JVM part class, not the common one.
    */
    class CollectionsKt__CollectionsKt$ {
        @Independent(hc = true)
        @NotNull
        @SafeVarargs
        static <T> List<T> listOf(@Independent(hc = true) @NotModified T... elements) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> emptyList() {
            return null;
        }

        /* `collection.indices`: a fresh IntRange, reading only the size */
        @Independent
        @NotNull
        static IntRange getIndices(@NotModified Collection<?> receiver) {
            return null;
        }

        /* `list.lastIndex` */
        static <T> int getLastIndex(@NotModified List<? extends T> receiver) {
            return 0;
        }

        /* vararg builders: they copy the array, never write it */
        @Independent(hc = true)
        @NotNull
        static <T> List<T> listOfNotNull(@NotModified T... elements) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> mutableListOf(@NotModified T... elements) {
            return null;
        }
    }

    /*
    public fun <K, V> mapOf(pair: Pair<K, V>): Map<K, V>

    The single-pair overload lives in the JVM part class, like listOf(element); 96 calls over the three corpora
    reached it uncontracted while the vararg one was contracted.
    */
    class MapsKt__MapsJVMKt$ {
        @Independent(hc = true)
        @NotNull
        static <K, V> Map<K, V> mapOf(@Independent(hc = true) @NotModified Pair<? extends K, ? extends V> pair) {
            return null;
        }
    }

    /*
    The read-only extensions on a Map: the receiver is read, never written.
    */
    class MapsKt___MapsKt$ {

        /* census 2026-12-23 (maddi#268): the receiver is read and never written */
        static <K, V> boolean none(@NotModified Map<? extends K, ? extends V> receiver) {
            return false;
        }

        static <K, V> boolean none(@NotModified Map<? extends K, ? extends V> receiver,
                                   Function1<? super Map.Entry<? extends K, ? extends V>, Boolean> predicate) {
            return false;
        }

        /* the destination is written and returned */
        static <K, V, R, C extends Collection<? super R>> C flatMapTo(@NotModified Map<? extends K, ? extends V> receiver, @Modified C destination,
                Function1<? super Map.Entry<? extends K, ? extends V>, ? extends Iterable<? extends R>> transform) {
            return null;
        }

        /* census 2026-11-15 (maddi-mod#15): read-only, the receiver is read and never written */
        @Independent(hc = true)
        @NotNull
        static <K, V, R> List<R> mapNotNull(@NotModified Map<? extends K, ? extends V> receiver,
                Function1<? super Map.Entry<? extends K, ? extends V>, ? extends R> transform) {
            return null;
        }

        static <K, V> boolean all(@NotModified Map<? extends K, ? extends V> receiver,
                                  Function1<? super Map.Entry<? extends K, ? extends V>, Boolean> predicate) {
            return false;
        }

        static <K, V> void forEach(@NotModified Map<? extends K, ? extends V> receiver,
                                   Function1<? super Map.Entry<? extends K, ? extends V>, Unit> action) {
        }

        @Independent(hc = true)
        @NotNull
        static <K, V> List<Pair<K, V>> toList(@Independent(hc = true) @NotModified Map<? extends K, ? extends V> receiver) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <K, V, R> List<R> map(@NotModified Map<? extends K, ? extends V> receiver,
                                     Function1<? super Map.Entry<? extends K, ? extends V>, ? extends R> transform) {
            return null;
        }

        static <K, V> boolean any(@NotModified Map<? extends K, ? extends V> receiver, Function1<? super Map.Entry<? extends K, ? extends V>, Boolean> predicate) {
            return false;
        }

        @Independent(hc = true)
        @NotNull
        static <K, V, R> List<R> flatMap(@NotModified Map<? extends K, ? extends V> receiver, Function1<? super Map.Entry<? extends K, ? extends V>, ? extends Iterable<? extends R>> transform) {
            return null;
        }
    }

    class CollectionsKt__CollectionsJVMKt$ {
        @Independent(hc = true)
        @NotNull
        static <T> List<T> listOf(@Independent(hc = true) @NotModified T element) {
            return null;
        }
    }

    class SetsKt__SetsKt$ {
        @Independent(hc = true)
        @NotNull
        @SafeVarargs
        static <T> Set<T> setOf(@Independent(hc = true) @NotModified T... elements) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> Set<T> emptySet() {
            return null;
        }

        @NotNull
        static <T> Set<T> setOfNotNull(@Independent(hc = true) @NotModified T... elements) {
            return null;
        }

        /* census 2026-11-16 (maddi-mod#15): a fresh LinkedHashSet of the elements; the vararg array is only read */
        @Independent(hc = true)
        @NotNull
        @SafeVarargs
        static <T> Set<T> mutableSetOf(@Independent(hc = true) @NotModified T... elements) {
            return null;
        }
    }

    class SetsKt__SetsJVMKt$ {
        @Independent(hc = true)
        @NotNull
        static <T> Set<T> setOf(@Independent(hc = true) @NotModified T element) {
            return null;
        }
    }

    /*
    public fun <T> Array<out T>.firstOrNull(predicate: (T) -> Boolean): T?

    An array is mutable, so the defaults call every array argument MODIFIED. These only read it. `find` is
    @InlineOnly (`firstOrNull(predicate)` by another name); the front end lowers it to the call below.
    ⛔ No filterIsInstance here or on Iterable/Sequence: a REIFIED inline function is ACC_SYNTHETIC in the class
    file, so javac does not see it and the contract is dropped ("Ignoring method … not found in target type").
    */
    class ArraysKt___ArraysKt$ {

        /* census 2026-12-23 (maddi#268): the array is read and never written */
        @Independent(hc = true)
        @NotNull
        static <T> List<T> filterIndexed(@NotModified T[] receiver, Function2<? super Integer, ? super T, Boolean> predicate) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T, K> Map<K, List<T>> groupBy(@NotModified T[] receiver, Function1<? super T, ? extends K> keySelector) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T, K, V> Map<K, List<V>> groupBy(@NotModified T[] receiver, Function1<? super T, ? extends K> keySelector,
                                                 Function1<? super T, ? extends V> valueTransform) {
            return null;
        }

        /* as joinToString, into a buffer, which is written; returns the buffer */
        static <T, A extends Appendable> A joinTo(@NotModified T[] receiver, @Modified A buffer,
                                                  @NotModified CharSequence separator, @NotModified CharSequence prefix,
                                                  @NotModified CharSequence postfix, int limit,
                                                  @NotModified CharSequence truncated,
                                                  Function1<? super T, ? extends CharSequence> transform) {
            return null;
        }

        /* census 2026-11-15 (maddi-mod#15): read-only, the receiver is read and never written */
        @Independent(hc = true)
        @NotNull
        static <T> List<T> distinct(@NotModified T[] receiver) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <K, V> Map<K, V> associateWith(@NotModified K[] receiver, Function1<? super K, ? extends V> valueSelector) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> Pair<List<T>, List<T>> partition(@NotModified T[] receiver, Function1<? super T, Boolean> predicate) {
            return null;
        }

        @Independent(hc = true)
        static <T> T firstOrNull(@NotModified T[] receiver) {
            return null;
        }

        /* census 2026-11-16 (maddi-mod#15): read-only, the array is read and never written */
        @Independent(hc = true)
        static <T> T last(@NotModified T[] receiver) {
            return null;
        }

        @Independent
        @NotNull
        static int[] toIntArray(@NotModified Integer[] receiver) {
            return null;
        }

        @Independent
        @NotNull
        static float[] toFloatArray(@NotModified Float[] receiver) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T, R> List<Pair<T, R>> zip(@NotModified T[] receiver, @NotModified R[] other) {
            return null;
        }

        /* the destination is written and returned; the array only read */
        static <T, C extends Collection<? super T>> C toCollection(@NotModified T[] receiver, @Modified C destination) {
            return null;
        }

        @Independent(hc = true)
        static <T> T firstOrNull(@NotModified T[] receiver, Function1<? super T, Boolean> predicate) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> T first(@NotModified T[] receiver) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> T first(@NotModified T[] receiver, Function1<? super T, Boolean> predicate) {
            return null;
        }

        @Independent(hc = true)
        static <T> T lastOrNull(@NotModified T[] receiver) {
            return null;
        }

        @Independent(hc = true)
        static <T> T singleOrNull(@NotModified T[] receiver) {
            return null;
        }

        @Independent(hc = true)
        static <T> T getOrNull(@NotModified T[] receiver, int index) {
            return null;
        }

        static <T> boolean contains(@NotModified T[] receiver, T element) {
            return false;
        }

        static <T> int indexOf(@NotModified T[] receiver, T element) {
            return 0;
        }

        static <T> boolean any(@NotModified T[] receiver) {
            return false;
        }

        static <T> boolean any(@NotModified T[] receiver, Function1<? super T, Boolean> predicate) {
            return false;
        }

        static <T> boolean all(@NotModified T[] receiver, Function1<? super T, Boolean> predicate) {
            return false;
        }

        static <T> boolean none(@NotModified T[] receiver) {
            return false;
        }

        static <T> boolean none(@NotModified T[] receiver, Function1<? super T, Boolean> predicate) {
            return false;
        }

        static <T> void forEach(@NotModified T[] receiver, Function1<? super T, Unit> action) {
        }

        static <T> void forEachIndexed(@NotModified T[] receiver, Function2<? super Integer, ? super T, Unit> action) {
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> filter(@NotModified T[] receiver, Function1<? super T, Boolean> predicate) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T, R> List<R> map(@NotModified T[] receiver, Function1<? super T, ? extends R> transform) {
            return null;
        }

        /*
        public inline fun <R> ByteArray.map(transform: (Byte) -> R): List<R>, and joinToString: the primitive arrays'
        overloads. Until the Kotlin front end picked by the receiver, a call on a ByteArray bound to the Array<T> one
        and had its contract.
        */
        @Independent(hc = true)
        @NotNull
        static <R> List<R> map(@NotModified boolean[] receiver, Function1<? super Boolean, ? extends R> transform) {
            return null;
        }

        @NotNull
        static String joinToString(@NotModified boolean[] receiver, @NotModified CharSequence separator,
                                   @NotModified CharSequence prefix, @NotModified CharSequence postfix, int limit,
                                   @NotModified CharSequence truncated,
                                   Function1<? super Boolean, ? extends CharSequence> transform) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <R> List<R> map(@NotModified byte[] receiver, Function1<? super Byte, ? extends R> transform) {
            return null;
        }

        @NotNull
        static String joinToString(@NotModified byte[] receiver, @NotModified CharSequence separator,
                                   @NotModified CharSequence prefix, @NotModified CharSequence postfix, int limit,
                                   @NotModified CharSequence truncated,
                                   Function1<? super Byte, ? extends CharSequence> transform) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <R> List<R> map(@NotModified char[] receiver, Function1<? super Character, ? extends R> transform) {
            return null;
        }

        @NotNull
        static String joinToString(@NotModified char[] receiver, @NotModified CharSequence separator,
                                   @NotModified CharSequence prefix, @NotModified CharSequence postfix, int limit,
                                   @NotModified CharSequence truncated,
                                   Function1<? super Character, ? extends CharSequence> transform) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <R> List<R> map(@NotModified short[] receiver, Function1<? super Short, ? extends R> transform) {
            return null;
        }

        @NotNull
        static String joinToString(@NotModified short[] receiver, @NotModified CharSequence separator,
                                   @NotModified CharSequence prefix, @NotModified CharSequence postfix, int limit,
                                   @NotModified CharSequence truncated,
                                   Function1<? super Short, ? extends CharSequence> transform) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <R> List<R> map(@NotModified int[] receiver, Function1<? super Integer, ? extends R> transform) {
            return null;
        }

        @NotNull
        static String joinToString(@NotModified int[] receiver, @NotModified CharSequence separator,
                                   @NotModified CharSequence prefix, @NotModified CharSequence postfix, int limit,
                                   @NotModified CharSequence truncated,
                                   Function1<? super Integer, ? extends CharSequence> transform) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <R> List<R> map(@NotModified long[] receiver, Function1<? super Long, ? extends R> transform) {
            return null;
        }

        @NotNull
        static String joinToString(@NotModified long[] receiver, @NotModified CharSequence separator,
                                   @NotModified CharSequence prefix, @NotModified CharSequence postfix, int limit,
                                   @NotModified CharSequence truncated,
                                   Function1<? super Long, ? extends CharSequence> transform) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <R> List<R> map(@NotModified float[] receiver, Function1<? super Float, ? extends R> transform) {
            return null;
        }

        @NotNull
        static String joinToString(@NotModified float[] receiver, @NotModified CharSequence separator,
                                   @NotModified CharSequence prefix, @NotModified CharSequence postfix, int limit,
                                   @NotModified CharSequence truncated,
                                   Function1<? super Float, ? extends CharSequence> transform) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <R> List<R> map(@NotModified double[] receiver, Function1<? super Double, ? extends R> transform) {
            return null;
        }

        @NotNull
        static String joinToString(@NotModified double[] receiver, @NotModified CharSequence separator,
                                   @NotModified CharSequence prefix, @NotModified CharSequence postfix, int limit,
                                   @NotModified CharSequence truncated,
                                   Function1<? super Double, ? extends CharSequence> transform) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T, R> List<R> mapNotNull(@NotModified T[] receiver, Function1<? super T, ? extends R> transform) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> toList(@Independent(hc = true) @NotModified T[] receiver) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> toMutableList(@Independent(hc = true) @NotModified T[] receiver) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> Set<T> toSet(@Independent(hc = true) @NotModified T[] receiver) {
            return null;
        }

        @NotNull
        static <T> String joinToString(@NotModified T[] receiver, @NotModified CharSequence separator,
                                       @NotModified CharSequence prefix, @NotModified CharSequence postfix, int limit,
                                       @NotModified CharSequence truncated,
                                       Function1<? super T, ? extends CharSequence> transform) {
            return null;
        }

        @Independent(hc = true)
        static <T> T singleOrNull(@NotModified T[] receiver, Function1<? super T, Boolean> predicate) {
            return null;
        }

        /* the census's array batch: each reads the array, and a List it returns is fresh; asSequence is a view */
        @Independent(hc = true)
        @NotNull
        static <T> List<T> takeWhile(@NotModified T[] receiver, Function1<? super T, Boolean> predicate) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> takeLastWhile(@NotModified T[] receiver, Function1<? super T, Boolean> predicate) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> filterNot(@NotModified T[] receiver, Function1<? super T, Boolean> predicate) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T, R> List<R> flatMap(@NotModified T[] receiver, Function1<? super T, ? extends Iterable<? extends R>> transform) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> HashSet<T> toHashSet(@NotModified T[] receiver) {
            return null;
        }

        static <S, T extends S> S reduce(@NotModified T[] receiver, Function2<? super S, ? super T, ? extends S> operation) {
            return null;
        }

        static int reduce(@NotModified int[] receiver, Function2<? super Integer, ? super Integer, Integer> operation) {
            return 0;
        }

        @NotNull
        static IntRange getIndices(@NotModified int[] receiver) {
            return null;
        }

        @NotNull
        static <T> IntRange getIndices(@NotModified T[] receiver) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static List<Integer> dropLast(@NotModified int[] receiver, int n) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static List<Character> drop(@NotModified char[] receiver, int n) {
            return null;
        }

        @NotNull
        static <T> Sequence<T> asSequence(@NotModified T[] receiver) {
            return null;
        }
    }

    /*
    public fun <T> MutableCollection<in T>.addAll(elements: Iterable<T>): Boolean, and removeAll / retainAll, each with
    an Iterable, an Array and a Sequence argument: the receiver changes, the argument is only read. The
    (Collection, Collection) forms and `plusAssign` are @InlineOnly.
    */
    class CollectionsKt__MutableCollectionsKt$ {
        static <T> boolean addAll(@Modified Collection<? super T> receiver, @NotModified Iterable<? extends T> elements) {
            return false;
        }

        static <T> boolean addAll(@Modified Collection<? super T> receiver, @NotModified Sequence<? extends T> elements) {
            return false;
        }

        static <T> boolean addAll(@Modified Collection<? super T> receiver, @NotModified T[] elements) {
            return false;
        }

        static <T> boolean removeAll(@Modified Collection<? super T> receiver, @NotModified Iterable<? extends T> elements) {
            return false;
        }

        static <T> boolean removeAll(@Modified Collection<? super T> receiver, @NotModified Sequence<? extends T> elements) {
            return false;
        }

        static <T> boolean removeAll(@Modified Collection<? super T> receiver, @NotModified T[] elements) {
            return false;
        }

        static <T> boolean retainAll(@Modified Collection<? super T> receiver, @NotModified Iterable<? extends T> elements) {
            return false;
        }

        static <T> boolean retainAll(@Modified Collection<? super T> receiver, @NotModified Sequence<? extends T> elements) {
            return false;
        }

        static <T> boolean retainAll(@Modified Collection<? super T> receiver, @NotModified T[] elements) {
            return false;
        }
    }

    /* public fun <T> Iterable<Iterable<T>>.flatten(): List<T> -- a fresh list of the inner elements */
    /* public actual inline fun <reified T> Collection<T>.toTypedArray(): Array<T> -- a fresh array of the elements */
    class ArraysKt__ArraysJVMKt$ {
        @Independent(hc = true)
        @NotNull
        static <T> T[] toTypedArray(@NotModified Collection<? extends T> receiver) {
            return null;
        }
    }

    class CollectionsKt__IterablesKt$ {
        /* census 2026-11-15 (maddi-mod#15): read-only, the receiver is read and never written */
        @Independent(hc = true)
        @NotNull
        static <T, R> Pair<List<T>, List<R>> unzip(
                @NotModified Iterable<? extends Pair<? extends T, ? extends R>> receiver) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> List<T> flatten(@NotModified Iterable<? extends Iterable<? extends T>> receiver) {
            return null;
        }
    }

    /*
    public fun <R> Iterable<*>.filterIsInstance(klass: Class<R>): List<R>

    The JVM overloads taking a Class. The reified `filterIsInstance<R>()` is ACC_SYNTHETIC and cannot carry a
    contract; the front end lowers it to these.
    */
    class CollectionsKt___CollectionsJvmKt$ {
        @Independent(hc = true)
        @NotNull
        static <R> List<R> filterIsInstance(@NotModified Iterable<?> receiver, Class<R> klass) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T extends Comparable<? super T>> SortedSet<T> toSortedSet(@NotModified Iterable<? extends T> receiver) {
            return null;
        }
    }

    class ArraysKt___ArraysJvmKt$ {
        @Independent(hc = true)
        @NotNull
        static <R> List<R> filterIsInstance(@NotModified Object[] receiver, Class<R> klass) {
            return null;
        }

        /* asList is a VIEW of the array: no @Independent */
        @NotNull
        static <T> List<T> asList(@NotModified T[] receiver) {
            return null;
        }

        static int binarySearch(@NotModified int[] receiver, int element, int fromIndex, int toIndex) {
            return 0;
        }

        static <T> int binarySearch(@NotModified T[] receiver, T element, int fromIndex, int toIndex) {
            return 0;
        }

        /* census 2026-11-16 (maddi-mod#15): each returns a fresh array; the receiver is only read */
        @Independent(hc = true)
        @NotNull
        static <T> T[] plus(@NotModified T[] receiver, T element) {
            return null;
        }

        @Independent
        @NotNull
        static Integer[] toTypedArray(@NotModified int[] receiver) {
            return null;
        }

        @Independent
        @NotNull
        static Float[] toTypedArray(@NotModified float[] receiver) {
            return null;
        }
    }

    /* public operator fun <T> Set<T>.plus(element: T): Set<T> -- a fresh LinkedHashSet */
    class SetsKt___SetsKt$ {
        /* census 2026-11-15 (maddi-mod#15): read-only, the receiver is read and never written */
        @Independent(hc = true)
        @NotNull
        static <T> Set<T> minus(@NotModified Set<? extends T> receiver, T element) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> Set<T> plus(@NotModified Set<? extends T> receiver, T element) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static <T> Set<T> plus(@NotModified Set<? extends T> receiver, @NotModified Iterable<? extends T> elements) {
            return null;
        }
    }

    /* kotlin.collections.ArrayDeque: the reading members (add/remove* modify, as the defaults say) */
    class ArrayDeque$<E> {
        @NotModified
        E first() { return null; }

        @NotModified
        E firstOrNull() { return null; }

        @NotModified
        E last() { return null; }

        @NotModified
        E lastOrNull() { return null; }

        @NotModified
        E get(int index) { return null; }

        @NotModified
        boolean isEmpty() { return false; }
    }

    /* public data class IndexedValue<out T>(public val index: Int, public val value: T): `withIndex()`'s element */
    class IndexedValue$<T> {
        @NotModified
        int getIndex() {
            return 0;
        }

        @NotModified
        T getValue() {
            return null;
        }

        @NotModified
        int component1() {
            return 0;
        }

        @NotModified
        T component2() {
            return null;
        }
    }
}
