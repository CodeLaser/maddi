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
 * JUnit 3's assertions, from the 4.13.2 jar, which still has them (CodeLaser/maddi#304): they compare, and modify
 * nothing. {@code TestCase} repeats the methods of {@code Assert} in JUnit 4's jar, and inherits them in JUnit 3.8's.
 */
public class JunitFramework {
    public static final String PACKAGE_NAME = "junit.framework";

    //public class junit.framework.Assert
    class Assert$ {
        static void assertTrue(String message, boolean condition) { }
        static void assertTrue(boolean condition) { }
        static void assertFalse(String message, boolean condition) { }
        static void assertFalse(boolean condition) { }
        static void fail(String message) { }
        static void fail() { }
        static void assertEquals(String message, @NotModified Object expected, @NotModified Object actual) { }
        static void assertEquals(@NotModified Object expected, @NotModified Object actual) { }
        static void assertEquals(String message, String expected, String actual) { }
        static void assertEquals(String expected, String actual) { }
        static void assertEquals(String message, double expected, double actual, double delta) { }
        static void assertEquals(double expected, double actual, double delta) { }
        static void assertEquals(String message, float expected, float actual, float delta) { }
        static void assertEquals(float expected, float actual, float delta) { }
        static void assertEquals(String message, long expected, long actual) { }
        static void assertEquals(long expected, long actual) { }
        static void assertEquals(String message, boolean expected, boolean actual) { }
        static void assertEquals(boolean expected, boolean actual) { }
        static void assertEquals(String message, byte expected, byte actual) { }
        static void assertEquals(byte expected, byte actual) { }
        static void assertEquals(String message, char expected, char actual) { }
        static void assertEquals(char expected, char actual) { }
        static void assertEquals(String message, short expected, short actual) { }
        static void assertEquals(short expected, short actual) { }
        static void assertEquals(String message, int expected, int actual) { }
        static void assertEquals(int expected, int actual) { }
        static void assertNotNull(@NotModified Object object) { }
        static void assertNotNull(String message, @NotModified Object object) { }
        static void assertNull(@NotModified Object object) { }
        static void assertNull(String message, @NotModified Object object) { }
        static void assertSame(String message, @NotModified Object expected, @NotModified Object actual) { }
        static void assertSame(@NotModified Object expected, @NotModified Object actual) { }
        static void assertNotSame(String message, @NotModified Object unexpected, @NotModified Object actual) { }
        static void assertNotSame(@NotModified Object unexpected, @NotModified Object actual) { }
        static void failSame(String message) { }
        static void failNotSame(String message, @NotModified Object expected, @NotModified Object actual) { }
        static void failNotEquals(String message, @NotModified Object expected, @NotModified Object actual) { }
        static String format(String message, @NotModified Object expected, @NotModified Object actual) { return null; }
    }

    //public class junit.framework.TestCase
    class TestCase$ {
        static void assertTrue(String message, boolean condition) { }
        static void assertTrue(boolean condition) { }
        static void assertFalse(String message, boolean condition) { }
        static void assertFalse(boolean condition) { }
        static void fail(String message) { }
        static void fail() { }
        static void assertEquals(String message, @NotModified Object expected, @NotModified Object actual) { }
        static void assertEquals(@NotModified Object expected, @NotModified Object actual) { }
        static void assertEquals(String message, String expected, String actual) { }
        static void assertEquals(String expected, String actual) { }
        static void assertEquals(String message, double expected, double actual, double delta) { }
        static void assertEquals(double expected, double actual, double delta) { }
        static void assertEquals(String message, float expected, float actual, float delta) { }
        static void assertEquals(float expected, float actual, float delta) { }
        static void assertEquals(String message, long expected, long actual) { }
        static void assertEquals(long expected, long actual) { }
        static void assertEquals(String message, boolean expected, boolean actual) { }
        static void assertEquals(boolean expected, boolean actual) { }
        static void assertEquals(String message, byte expected, byte actual) { }
        static void assertEquals(byte expected, byte actual) { }
        static void assertEquals(String message, char expected, char actual) { }
        static void assertEquals(char expected, char actual) { }
        static void assertEquals(String message, short expected, short actual) { }
        static void assertEquals(short expected, short actual) { }
        static void assertEquals(String message, int expected, int actual) { }
        static void assertEquals(int expected, int actual) { }
        static void assertNotNull(@NotModified Object object) { }
        static void assertNotNull(String message, @NotModified Object object) { }
        static void assertNull(@NotModified Object object) { }
        static void assertNull(String message, @NotModified Object object) { }
        static void assertSame(String message, @NotModified Object expected, @NotModified Object actual) { }
        static void assertSame(@NotModified Object expected, @NotModified Object actual) { }
        static void assertNotSame(String message, @NotModified Object unexpected, @NotModified Object actual) { }
        static void assertNotSame(@NotModified Object unexpected, @NotModified Object actual) { }
        static void failSame(String message) { }
        static void failNotSame(String message, @NotModified Object expected, @NotModified Object actual) { }
        static void failNotEquals(String message, @NotModified Object expected, @NotModified Object actual) { }
        static String format(String message, @NotModified Object expected, @NotModified Object actual) { return null; }
    }
}
