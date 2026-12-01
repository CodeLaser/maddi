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

package io.codelaser.maddi.aapi.archive.libs.commonscollections4;

import io.codelaser.maddi.annotation.NotModified;

/**
 * commons-collections4 (4.5.0), side-loaded (COMMONSCOLLECTIONS4.md; CodeLaser/maddi-mod#56). Without hints a
 * collection or map only tested for emptiness, {@code CollectionUtils.isEmpty(ids)}, counted as modified, and with it
 * every parameter that reaches such a guard: on dolphinscheduler, 73 parameters. The queries of {@code CollectionUtils}
 * and {@code MapUtils} read their collections and maps; the set operations ({@code subtract}, {@code union}, ...)
 * read their arguments and return a new collection. Generated from the jar with javap, so only the members that
 * carry an annotation are here; names types in full and imports none, like libs/commonsio.
 */
public class OrgApacheCommonsCollections4 {
    public static final String PACKAGE_NAME = "org.apache.commons.collections4";

    //public class org.apache.commons.collections4.CollectionUtils
    // the emptiness, size, containment and equality tests, and the set operations: they read their arguments
    class CollectionUtils$ {
        static <O> int cardinality(O p0, @NotModified java.lang.Iterable<? super O> p1) { return 0; }
        static boolean containsAll(@NotModified java.util.Collection<?> p0, @NotModified java.util.Collection<?> p1) { return false; }
        static boolean containsAny(@NotModified java.util.Collection<?> p0, @NotModified java.util.Collection<?> p1) { return false; }
        static <T> boolean containsAny(@NotModified java.util.Collection<?> p0, @NotModified T... p1) { return false; }
        static <O> java.util.Collection<O> disjunction(@NotModified java.lang.Iterable<? extends O> p0, @NotModified java.lang.Iterable<? extends O> p1) { return null; }
        static <O> java.util.Map<O, java.lang.Integer> getCardinalityMap(@NotModified java.lang.Iterable<? extends O> p0) { return null; }
        static <O> java.util.Collection<O> intersection(@NotModified java.lang.Iterable<? extends O> p0, @NotModified java.lang.Iterable<? extends O> p1) { return null; }
        static boolean isEmpty(@NotModified java.util.Collection<?> p0) { return false; }
        static boolean isEqualCollection(@NotModified java.util.Collection<?> p0, @NotModified java.util.Collection<?> p1) { return false; }
        static <E> boolean isEqualCollection(@NotModified java.util.Collection<? extends E> p0, @NotModified java.util.Collection<? extends E> p1, org.apache.commons.collections4.Equator<? super E> p2) { return false; }
        static boolean isFull(@NotModified java.util.Collection<? extends java.lang.Object> p0) { return false; }
        static boolean isNotEmpty(@NotModified java.util.Collection<?> p0) { return false; }
        static boolean isProperSubCollection(@NotModified java.util.Collection<?> p0, @NotModified java.util.Collection<?> p1) { return false; }
        static boolean isSubCollection(@NotModified java.util.Collection<?> p0, @NotModified java.util.Collection<?> p1) { return false; }
        static int maxSize(@NotModified java.util.Collection<? extends java.lang.Object> p0) { return 0; }
        static int size(@NotModified java.lang.Object p0) { return 0; }
        static boolean sizeIsEmpty(@NotModified java.lang.Object p0) { return false; }
        static <O> java.util.Collection<O> subtract(@NotModified java.lang.Iterable<? extends O> p0, @NotModified java.lang.Iterable<? extends O> p1) { return null; }
        static <O> java.util.Collection<O> subtract(@NotModified java.lang.Iterable<? extends O> p0, @NotModified java.lang.Iterable<? extends O> p1, org.apache.commons.collections4.Predicate<O> p2) { return null; }
        static <O> java.util.Collection<O> union(@NotModified java.lang.Iterable<? extends O> p0, @NotModified java.lang.Iterable<? extends O> p1) { return null; }
    }

    //public class org.apache.commons.collections4.MapUtils
    // the emptiness and size tests and the typed getters: they read the map
    class MapUtils$ {
        static <K> java.lang.Boolean getBoolean(@NotModified java.util.Map<? super K, ?> p0, K p1) { return null; }
        static <K> java.lang.Boolean getBoolean(@NotModified java.util.Map<? super K, ?> p0, K p1, java.lang.Boolean p2) { return null; }
        static <K> java.lang.Boolean getBoolean(@NotModified java.util.Map<? super K, ?> p0, K p1, java.util.function.Function<K, java.lang.Boolean> p2) { return null; }
        static <K> boolean getBooleanValue(@NotModified java.util.Map<? super K, ?> p0, K p1) { return false; }
        static <K> boolean getBooleanValue(@NotModified java.util.Map<? super K, ?> p0, K p1, boolean p2) { return false; }
        static <K> boolean getBooleanValue(@NotModified java.util.Map<? super K, ?> p0, K p1, java.util.function.Function<K, java.lang.Boolean> p2) { return false; }
        static <K> java.lang.Byte getByte(@NotModified java.util.Map<? super K, ?> p0, K p1) { return null; }
        static <K> java.lang.Byte getByte(@NotModified java.util.Map<? super K, ?> p0, K p1, java.lang.Byte p2) { return null; }
        static <K> java.lang.Byte getByte(@NotModified java.util.Map<? super K, ?> p0, K p1, java.util.function.Function<K, java.lang.Byte> p2) { return null; }
        static <K> byte getByteValue(@NotModified java.util.Map<? super K, ?> p0, K p1) { return 0; }
        static <K> byte getByteValue(@NotModified java.util.Map<? super K, ?> p0, K p1, byte p2) { return 0; }
        static <K> byte getByteValue(@NotModified java.util.Map<? super K, ?> p0, K p1, java.util.function.Function<K, java.lang.Byte> p2) { return 0; }
        static <K> java.lang.Double getDouble(@NotModified java.util.Map<? super K, ?> p0, K p1) { return null; }
        static <K> java.lang.Double getDouble(@NotModified java.util.Map<? super K, ?> p0, K p1, java.lang.Double p2) { return null; }
        static <K> java.lang.Double getDouble(@NotModified java.util.Map<? super K, ?> p0, K p1, java.util.function.Function<K, java.lang.Double> p2) { return null; }
        static <K> double getDoubleValue(@NotModified java.util.Map<? super K, ?> p0, K p1) { return 0; }
        static <K> double getDoubleValue(@NotModified java.util.Map<? super K, ?> p0, K p1, double p2) { return 0; }
        static <K> double getDoubleValue(@NotModified java.util.Map<? super K, ?> p0, K p1, java.util.function.Function<K, java.lang.Double> p2) { return 0; }
        static <K> java.lang.Float getFloat(@NotModified java.util.Map<? super K, ?> p0, K p1) { return null; }
        static <K> java.lang.Float getFloat(@NotModified java.util.Map<? super K, ?> p0, K p1, java.lang.Float p2) { return null; }
        static <K> java.lang.Float getFloat(@NotModified java.util.Map<? super K, ?> p0, K p1, java.util.function.Function<K, java.lang.Float> p2) { return null; }
        static <K> float getFloatValue(@NotModified java.util.Map<? super K, ?> p0, K p1) { return 0; }
        static <K> float getFloatValue(@NotModified java.util.Map<? super K, ?> p0, K p1, float p2) { return 0; }
        static <K> float getFloatValue(@NotModified java.util.Map<? super K, ?> p0, K p1, java.util.function.Function<K, java.lang.Float> p2) { return 0; }
        static <K> java.lang.Integer getInteger(@NotModified java.util.Map<? super K, ?> p0, K p1) { return null; }
        static <K> java.lang.Integer getInteger(@NotModified java.util.Map<? super K, ?> p0, K p1, java.util.function.Function<K, java.lang.Integer> p2) { return null; }
        static <K> java.lang.Integer getInteger(@NotModified java.util.Map<? super K, ?> p0, K p1, java.lang.Integer p2) { return null; }
        static <K> int getIntValue(@NotModified java.util.Map<? super K, ?> p0, K p1) { return 0; }
        static <K> int getIntValue(@NotModified java.util.Map<? super K, ?> p0, K p1, java.util.function.Function<K, java.lang.Integer> p2) { return 0; }
        static <K> int getIntValue(@NotModified java.util.Map<? super K, ?> p0, K p1, int p2) { return 0; }
        static <K> java.lang.Long getLong(@NotModified java.util.Map<? super K, ?> p0, K p1) { return null; }
        static <K> java.lang.Long getLong(@NotModified java.util.Map<? super K, ?> p0, K p1, java.util.function.Function<K, java.lang.Long> p2) { return null; }
        static <K> java.lang.Long getLong(@NotModified java.util.Map<? super K, ?> p0, K p1, java.lang.Long p2) { return null; }
        static <K> long getLongValue(@NotModified java.util.Map<? super K, ?> p0, K p1) { return 0; }
        static <K> long getLongValue(@NotModified java.util.Map<? super K, ?> p0, K p1, java.util.function.Function<K, java.lang.Long> p2) { return 0; }
        static <K> long getLongValue(@NotModified java.util.Map<? super K, ?> p0, K p1, long p2) { return 0; }
        static <K> java.util.Map<?, ?> getMap(@NotModified java.util.Map<? super K, ?> p0, K p1) { return null; }
        static <K> java.util.Map<?, ?> getMap(@NotModified java.util.Map<? super K, ?> p0, K p1, java.util.function.Function<K, java.util.Map<?, ?>> p2) { return null; }
        static <K> java.util.Map<?, ?> getMap(@NotModified java.util.Map<? super K, ?> p0, K p1, @NotModified java.util.Map<?, ?> p2) { return null; }
        static <K> java.lang.Number getNumber(@NotModified java.util.Map<? super K, ?> p0, K p1) { return null; }
        static <K> java.lang.Number getNumber(@NotModified java.util.Map<? super K, ?> p0, K p1, java.util.function.Function<K, java.lang.Number> p2) { return null; }
        static <K> java.lang.Number getNumber(@NotModified java.util.Map<? super K, ?> p0, K p1, java.lang.Number p2) { return null; }
        static <K, V> V getObject(@NotModified java.util.Map<? super K, V> p0, K p1) { return null; }
        static <K, V> V getObject(@NotModified java.util.Map<K, V> p0, K p1, V p2) { return null; }
        static <K> java.lang.Short getShort(@NotModified java.util.Map<? super K, ?> p0, K p1) { return null; }
        static <K> java.lang.Short getShort(@NotModified java.util.Map<? super K, ?> p0, K p1, java.util.function.Function<K, java.lang.Short> p2) { return null; }
        static <K> java.lang.Short getShort(@NotModified java.util.Map<? super K, ?> p0, K p1, java.lang.Short p2) { return null; }
        static <K> short getShortValue(@NotModified java.util.Map<? super K, ?> p0, K p1) { return 0; }
        static <K> short getShortValue(@NotModified java.util.Map<? super K, ?> p0, K p1, java.util.function.Function<K, java.lang.Short> p2) { return 0; }
        static <K> short getShortValue(@NotModified java.util.Map<? super K, ?> p0, K p1, short p2) { return 0; }
        static <K> java.lang.String getString(@NotModified java.util.Map<? super K, ?> p0, K p1) { return null; }
        static <K> java.lang.String getString(@NotModified java.util.Map<? super K, ?> p0, K p1, java.util.function.Function<K, java.lang.String> p2) { return null; }
        static <K> java.lang.String getString(@NotModified java.util.Map<? super K, ?> p0, K p1, java.lang.String p2) { return null; }
        static boolean isEmpty(@NotModified java.util.Map<?, ?> p0) { return false; }
        static boolean isNotEmpty(@NotModified java.util.Map<?, ?> p0) { return false; }
        static int size(@NotModified java.util.Map<?, ?> p0) { return 0; }
    }
}
