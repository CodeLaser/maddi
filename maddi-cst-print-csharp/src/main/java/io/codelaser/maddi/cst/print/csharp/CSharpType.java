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

package io.codelaser.maddi.cst.print.csharp;

/**
 * A type as C# writes it: its {@code name} with its type arguments, {@code IList<string?>}, and whether it is
 * {@code nullable}, {@code IList<string?>?}: a reference type that may be null, or a value type's {@code Nullable<T>}.
 * What {@code T?} means for a type, and whether it may have it, is {@link CSharpTypeName}'s; this only knows that a type
 * has one {@code ?} or none.
 */
record CSharpType(String name, boolean nullable) {

    /** A type without {@code ?}. */
    static CSharpType of(String name) {
        return new CSharpType(name, false);
    }

    /** From text that may end with the type's {@code ?}: a library mapping's template, {@code {0?}}. */
    static CSharpType text(String printed) {
        return printed.endsWith("?") ? new CSharpType(printed.substring(0, printed.length() - 1), true) : of(printed);
    }

    /** {@code T?} */
    CSharpType orNull() {
        return nullable ? this : new CSharpType(name, true);
    }

    /** {@code T?} when {@code mayBeNull}, else the type as it is. */
    CSharpType orNull(boolean mayBeNull) {
        return mayBeNull ? orNull() : this;
    }

    /** As it is written. */
    @Override
    public String toString() {
        return nullable ? name + "?" : name;
    }
}
