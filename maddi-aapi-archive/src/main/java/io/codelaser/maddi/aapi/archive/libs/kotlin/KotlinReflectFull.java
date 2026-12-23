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

import io.codelaser.maddi.annotation.NotModified;

/** The annotated API for {@code kotlin.reflect.full}: asking a class a question changes nothing (maddi#268). */
public class KotlinReflectFull {
    public static final String PACKAGE_NAME = "kotlin.reflect.full";

    class KClasses$ {
        static <T> kotlin.reflect.KFunction<T> getPrimaryConstructor(@NotModified kotlin.reflect.KClass<T> receiver) { return null; }

        static <T> java.util.Collection<kotlin.reflect.KProperty1<T, ?>> getMemberProperties(@NotModified kotlin.reflect.KClass<T> receiver) { return null; }

        static boolean isSubclassOf(@NotModified kotlin.reflect.KClass<?> receiver, @NotModified kotlin.reflect.KClass<?> base) { return false; }
    }
}
