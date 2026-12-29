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

package io.codelaser.maddi.aapi.archive.libs.junit4;

import io.codelaser.maddi.annotation.NotModified;

/**
 * JUnit 4.13.2's assertions (CodeLaser/maddi#304): they compare, and modify nothing. The matcher of {@code assertThat}
 * only reads, as in libs/hamcrest. {@code assertThrows} has no annotation: it runs the code it is given, and what that
 * code modifies is computed where the lambda is written, as for JUnit 5 (libs/test).
 * Names types in full and imports none, like libs/assertj.
 */
public class OrgJunit {
    public static final String PACKAGE_NAME = "org.junit";

    //public class org.junit.Assert
    class Assert$ {
        static void assertTrue(String message, boolean condition) { }
        static void assertTrue(boolean condition) { }
        static void assertFalse(String message, boolean condition) { }
        static void assertFalse(boolean condition) { }
        static void fail(String message) { }
        static void fail() { }
        static void assertEquals(String message, @NotModified Object expected, @NotModified Object actual) { }
        static void assertEquals(@NotModified Object expected, @NotModified Object actual) { }
        static void assertNotEquals(String message, @NotModified Object unexpected, @NotModified Object actual) { }
        static void assertNotEquals(@NotModified Object unexpected, @NotModified Object actual) { }
        static void assertNotEquals(String message, long unexpected, long actual) { }
        static void assertNotEquals(long unexpected, long actual) { }
        static void assertNotEquals(String message, double unexpected, double actual, double delta) { }
        static void assertNotEquals(double unexpected, double actual, double delta) { }
        static void assertNotEquals(float unexpected, float actual, float delta) { }
        static void assertArrayEquals(String message, @NotModified Object[] expected, @NotModified Object[] actual) { }
        static void assertArrayEquals(@NotModified Object[] expected, @NotModified Object[] actual) { }
        static void assertArrayEquals(String message, @NotModified boolean[] expected, @NotModified boolean[] actual) { }
        static void assertArrayEquals(@NotModified boolean[] expected, @NotModified boolean[] actual) { }
        static void assertArrayEquals(String message, @NotModified byte[] expected, @NotModified byte[] actual) { }
        static void assertArrayEquals(@NotModified byte[] expected, @NotModified byte[] actual) { }
        static void assertArrayEquals(String message, @NotModified char[] expected, @NotModified char[] actual) { }
        static void assertArrayEquals(@NotModified char[] expected, @NotModified char[] actual) { }
        static void assertArrayEquals(String message, @NotModified short[] expected, @NotModified short[] actual) { }
        static void assertArrayEquals(@NotModified short[] expected, @NotModified short[] actual) { }
        static void assertArrayEquals(String message, @NotModified int[] expected, @NotModified int[] actual) { }
        static void assertArrayEquals(@NotModified int[] expected, @NotModified int[] actual) { }
        static void assertArrayEquals(String message, @NotModified long[] expected, @NotModified long[] actual) { }
        static void assertArrayEquals(@NotModified long[] expected, @NotModified long[] actual) { }
        static void assertArrayEquals(String message, @NotModified double[] expected, @NotModified double[] actual, double delta) { }
        static void assertArrayEquals(@NotModified double[] expected, @NotModified double[] actual, double delta) { }
        static void assertArrayEquals(String message, @NotModified float[] expected, @NotModified float[] actual, float delta) { }
        static void assertArrayEquals(@NotModified float[] expected, @NotModified float[] actual, float delta) { }
        static void assertEquals(String message, double expected, double actual, double delta) { }
        static void assertEquals(String message, float expected, float actual, float delta) { }
        static void assertNotEquals(String message, float unexpected, float actual, float delta) { }
        static void assertEquals(long expected, long actual) { }
        static void assertEquals(String message, long expected, long actual) { }
        static void assertEquals(double expected, double actual) { }
        static void assertEquals(String message, double expected, double actual) { }
        static void assertEquals(double expected, double actual, double delta) { }
        static void assertEquals(float expected, float actual, float delta) { }
        static void assertNotNull(String message, @NotModified Object object) { }
        static void assertNotNull(@NotModified Object object) { }
        static void assertNull(String message, @NotModified Object object) { }
        static void assertNull(@NotModified Object object) { }
        static void assertSame(String message, @NotModified Object expected, @NotModified Object actual) { }
        static void assertSame(@NotModified Object expected, @NotModified Object actual) { }
        static void assertNotSame(String message, @NotModified Object unexpected, @NotModified Object actual) { }
        static void assertNotSame(@NotModified Object unexpected, @NotModified Object actual) { }
        static void assertEquals(String message, @NotModified Object[] expected, @NotModified Object[] actual) { }
        static void assertEquals(@NotModified Object[] expected, @NotModified Object[] actual) { }
        static <T> void assertThat(@NotModified T actual, @NotModified org.hamcrest.Matcher<? super T> matcher) { }
        static <T> void assertThat(String message, @NotModified T actual, @NotModified org.hamcrest.Matcher<? super T> matcher) { }
        static <T extends Throwable> T assertThrows(Class<T> expectedThrowable, org.junit.function.ThrowingRunnable runnable) { return null; }
        static <T extends Throwable> T assertThrows(String message, Class<T> expectedThrowable, org.junit.function.ThrowingRunnable runnable) { return null; }
    }
}
