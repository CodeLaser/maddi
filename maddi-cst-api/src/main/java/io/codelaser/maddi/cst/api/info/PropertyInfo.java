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

package io.codelaser.maddi.cst.api.info;

import java.util.Map;
import java.util.function.UnaryOperator;

import io.codelaser.maddi.cst.api.element.Source;
import io.codelaser.maddi.cst.api.type.ParameterizedType;

/**
 * A property, an indexer or an event: a member that languages beyond Java declare as one, accessed with field syntax
 * ({@code x.Name}, {@code x.Name = v}, {@code x[i]}, {@code x.Changed += h}), and that the CST models by its
 * accessors. The accessors stay ordinary {@link MethodInfo}s of the {@link #owner()}, so the analysis reads a property
 * access as the method call it is; this declaration groups them, so that a printer writes the access syntax and a
 * refactoring renames the property as one (CodeLaser/maddi#239).
 * <p>
 * A property is not an {@link Info}: what the analysis says about it, it says about its accessors and its
 * {@link #backingField()}. It belongs to its owner, which copies it when it is rewired or translated
 * ({@link #withMembers}).
 */
public interface PropertyInfo {

    /** What the member is: a named property, an indexer ({@code this[int i]}: accessors with parameters), an event. */
    enum Kind {
        PROPERTY, INDEXER, EVENT
    }

    /**
     * What an accessor does: read ({@code get}), write ({@code set}), write during initialization only
     * ({@code init}), or subscribe and unsubscribe an event's handler ({@code add}, {@code remove}).
     */
    enum Role {
        GET, SET, INIT, ADD, REMOVE
    }

    /** The property's name; an indexer's is the language's (C#'s {@code Item}). */
    String name();

    TypeInfo owner();

    /** The type of the property's value: what {@code get} returns, {@code set} takes, an event's handler type. */
    ParameterizedType type();

    Kind kind();

    /** The accessors, by role, in declaration order. */
    Map<Role, MethodInfo> accessors();

    /** The field that holds the value: an auto-property's, or Kotlin's backed property's; null for a computed one. */
    FieldInfo backingField();

    /** The position of the property's name, where the source has one; else null. */
    Source source();

    default MethodInfo accessor(Role role) {
        return accessors().get(role);
    }

    default MethodInfo getter() {
        return accessor(Role.GET);
    }

    /** The accessor that writes outside initialization; null when there is none (see {@link Role#INIT}). */
    default MethodInfo setter() {
        return accessor(Role.SET);
    }

    /** The role {@code methodInfo} has in this property; null when it is not one of its accessors. */
    default Role roleOf(MethodInfo methodInfo) {
        for (Map.Entry<Role, MethodInfo> e : accessors().entrySet()) {
            if (e.getValue() == methodInfo) return e.getKey();
        }
        return null;
    }

    default boolean isStatic() {
        return accessors().values().stream().anyMatch(MethodInfo::isStatic);
    }

    /**
     * This property for another generation of its owner: its accessors, backing field and type mapped. For
     * {@code TypeInfo}'s rewiring and translation, which create the new accessors and fields first.
     */
    PropertyInfo withMembers(TypeInfo owner, UnaryOperator<MethodInfo> methods, UnaryOperator<FieldInfo> fields,
                             UnaryOperator<ParameterizedType> types);
}
