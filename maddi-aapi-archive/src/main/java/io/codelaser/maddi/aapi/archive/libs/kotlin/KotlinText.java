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

import io.codelaser.maddi.annotation.ImmutableContainer;
import io.codelaser.maddi.annotation.Independent;
import io.codelaser.maddi.annotation.Modified;
import io.codelaser.maddi.annotation.NotModified;
import io.codelaser.maddi.annotation.NotNull;
import kotlin.sequences.Sequence;
import kotlin.ranges.IntRange;
import kotlin.text.MatchGroup;
import kotlin.text.MatchGroupCollection;
import kotlin.text.MatchResult;
import kotlin.text.RegexOption;

import java.util.List;

/**
 * The annotated API for {@code kotlin.text}. The type that matters here is {@link kotlin.text.Regex}, the exact
 * analogue of {@code java.util.regex.Pattern} in {@code jdk/JavaUtilRegex}: it wraps a compiled {@code Pattern}
 * and every method on it is read-only. A {@code private val} of type {@code Regex} is a common shape in Kotlin —
 * a file-level compiled pattern — and without this contract every type holding one is capped at
 * {@code @FinalFields}.
 * <p>
 * ⛔ NAME THE PART CLASS, NOT THE FACADE — see {@link KotlinCollections} for why. {@code kotlin.text.StringsKt}
 * is a multifile facade; {@code replace}/{@code matches} are declared in {@code StringsKt__StringsKt} and
 * {@code toRegex} in {@code StringsKt__RegexExtensionsKt}.
 */
public class KotlinText {
    public static final String PACKAGE_NAME = "kotlin.text";

    /* census 2026-12-23 (maddi#268): `sb.append(*parts)`: the builder is written and returned, the array only read */
    class StringsKt__StringBuilderKt$ {
        static StringBuilder append(@Modified StringBuilder receiver, @NotModified String... value) {
            return null;
        }

        static StringBuilder append(@Modified StringBuilder receiver, @NotModified Object... value) {
            return null;
        }
    }

    /*
    public actual class Regex actual constructor(private val nativePattern: Pattern) : Serializable

    A compiled regular expression is a final, thread-safe immutable value and all of its methods are read-only --
    the same contract JavaUtilRegex gives java.util.regex.Pattern, which is what this wraps. It is a CONTAINER
    rather than plainly immutable for the same reason Pattern is: nothing it is handed is modified either.
    */
    @ImmutableContainer
    class Regex$ {
        /* `s.toRegex()` and `s.toRegex(option)` are @InlineOnly, lowered to these */
        Regex$(String pattern) {
        }

        Regex$(String pattern, @NotModified RegexOption option) {
        }

        String getPattern() {
            return null;
        }

        boolean matches(@NotModified CharSequence input) {
            return false;
        }

        boolean containsMatchIn(@NotModified CharSequence input) {
            return false;
        }

        MatchResult matchEntire(@NotModified CharSequence input) {
            return null;
        }

        String replace(@NotModified CharSequence input, String replacement) {
            return null;
        }

        String replaceFirst(@NotModified CharSequence input, String replacement) {
            return null;
        }

        List<String> split(@NotModified CharSequence input, int limit) {
            return null;
        }

        //override from java.lang.Object
        public String toString() {
            return null;
        }
    }

    /*
    public fun CharSequence.split(vararg delimiters: String, ignoreCase: Boolean = false, limit: Int = 0): List<String>

    Only the ARRAY parameters need a contract. A String or CharSequence argument is already unmodified by default
    (CharSequence is @Immutable(hc=true) in jdk/JavaLang), which is why most StringsKt calls the library-call census
    lists as uncontracted are harmless. A vararg is an array, and an array argument the defaults call MODIFIED.
    */
    class StringsKt__StringsKt$ {
        @Independent(hc = true)
        @NotNull
        static List<String> split(@NotModified CharSequence receiver, @NotModified String[] delimiters,
                                  boolean ignoreCase, int limit) {
            return null;
        }

        @Independent(hc = true)
        @NotNull
        static List<String> split(@NotModified CharSequence receiver, @NotModified char[] delimiters,
                                  boolean ignoreCase, int limit) {
            return null;
        }

        /* a lazy view over the receiver: dependent, so no @Independent */
        @NotNull
        static Sequence<String> splitToSequence(@NotModified CharSequence receiver, @NotModified String[] delimiters,
                                                boolean ignoreCase, int limit) {
            return null;
        }

        @NotNull
        static String trim(String receiver, @NotModified char... chars) {
            return null;
        }

        /* census 2026-11-16 (maddi-mod#15): the CharSequence overload, as the String one */
        @NotNull
        static CharSequence trim(CharSequence receiver, @NotModified char... chars) {
            return null;
        }

        @NotNull
        static String trimStart(String receiver, @NotModified char... chars) {
            return null;
        }

        @NotNull
        static String trimEnd(String receiver, @NotModified char... chars) {
            return null;
        }
    }

    /* public fun ByteArray.decodeToString(): String -- reads the array */
    class StringsKt__StringsJVMKt$ {
        @NotNull
        static String decodeToString(@NotModified byte[] receiver) {
            return null;
        }

        @NotNull
        static String decodeToString(@NotModified byte[] receiver, int startIndex, int endIndex,
                                     boolean throwOnInvalidSequence) {
            return null;
        }
    }

    /* a regex match is a finished value: every accessor only reads it (next() finds the NEXT match, a new object) */
    interface MatchResult$ {
        @NotModified
        IntRange getRange();

        @NotModified
        String getValue();

        @NotModified
        MatchGroupCollection getGroups();

        @NotModified
        List<String> getGroupValues();

        @NotModified
        MatchResult.Destructured getDestructured();

        /* `val (a, b) = m.destructured`: a view of the match's groups; componentN is @InlineOnly and lowered */
        class Destructured {
            @NotModified
            MatchResult getMatch() {
                return null;
            }
        }
    }

    interface MatchGroupCollection$ {
        @NotModified
        MatchGroup get(int index);
    }
}
