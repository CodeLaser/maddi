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

package io.codelaser.maddi.annotation.rare;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A method (or constructor) has an effect outside the heap: on the file system, on processes, on the network, or it
 * initializes a class. Modification is about the heap only, so a method can be non-modifying and still not be
 * removable: {@code File.delete()} modifies no object, {@code File} stays immutable, yet a call whose result is unused
 * cannot be dropped (CodeLaser/deduplication#13). The values name the kinds:
 * <ul>
 *     <li>{@value #FILE_SYSTEM}: creates, deletes, renames or writes files or directories, or changes their
 *     attributes;</li>
 *     <li>{@value #PROCESS}: starts or ends a process or a thread;</li>
 *     <li>{@value #NETWORK}: opens a connection, sends or receives;</li>
 *     <li>{@value #CLASS_INIT}: loads and initializes a class ({@code Class.forName}), running its static
 *     initializers.</li>
 * </ul>
 * Like {@link StaticSideEffects}, this annotation is contracted on a library surface (an AAPI declaration, see
 * {@code maddi-aapi-archive .../jdk/JavaIo.java}); on source methods the kinds are computed, from the methods and
 * constructors they call, and never trusted from an annotation.
 */
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.METHOD, ElementType.CONSTRUCTOR})
public @interface ExternalEffects {
    String FILE_SYSTEM = "fileSystem";
    String PROCESS = "process";
    String NETWORK = "network";
    String CLASS_INIT = "classInit";

    /**
     * The kinds of effect, among {@link #FILE_SYSTEM}, {@link #PROCESS}, {@link #NETWORK} and {@link #CLASS_INIT};
     * written as string literals in a hint file.
     */
    String[] value();

    /**
     * Any explanation for the presence of this annotation in this particular place.
     */
    String comment() default "";
}
