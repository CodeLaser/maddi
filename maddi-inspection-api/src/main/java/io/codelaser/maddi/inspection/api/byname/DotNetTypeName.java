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

package io.codelaser.maddi.inspection.api.byname;

/**
 * The binary name ({@link io.codelaser.maddi.cst.api.info.TypeInfo#binaryName()}) that a .NET type name string
 * denotes, so that a by-name literal handed to {@code Type.GetType}, {@code Assembly.GetType} or
 * {@code Activator.CreateInstance} resolves like a Java one handed to {@code Class.forName}.
 * <p>
 * .NET spells the same type differently from the JVM:
 * <ul>
 *     <li>assembly-qualified: {@code Ns.Outer+Inner, MyAssembly, Version=1.0.0.0, Culture=neutral,
 *     PublicKeyToken=null} -- everything from the first top-level comma on is the assembly;</li>
 *     <li>{@code +} separates a nested type from its enclosing type, where the binary name has {@code $};</li>
 *     <li>a generic type carries its arity, {@code Ns.Box`1}, and may carry its arguments in brackets,
 *     {@code Ns.Box`1[[System.Int32, System.Private.CoreLib]]}; an array type ends in {@code []} or {@code [,]},
 *     a by-ref or pointer type in {@code &} or {@code *}. The arguments, the rank and the suffix name other
 *     types, or none: what the literal names is the generic (or element) type, and they are dropped.</li>
 * </ul>
 * ⚠ The arity becomes {@code _n}: the C# front end makes every CST name a legal Java identifier, and {@code Box`1}
 * is the type {@code Box_1} there. A name that front end changes otherwise (a Java keyword gets a trailing
 * {@code _}) is not mapped here, and stays dangling.
 * <p>
 * A Java binary name holds none of {@code , + ` [ & *} outside an array descriptor, so a name without them, or
 * one that starts with {@code [} (the JVM's {@code [Ljava.lang.String;}), is returned unchanged: this can run on
 * every literal of every language.
 */
public final class DotNetTypeName {

    private DotNetTypeName() {
    }

    /** The binary name {@code name} denotes, or {@code name} itself when it is not written the .NET way. */
    public static String binaryName(String name) {
        if (name == null || name.isEmpty() || name.charAt(0) == '[' || !isDotNet(name)) return name;
        StringBuilder sb = new StringBuilder(name.length());
        int depth = 0;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c == '[') {
                ++depth;
            } else if (c == ']') {
                --depth;
            } else if (depth == 0) {
                if (c == ',') break; // the assembly part
                if (c == '+') sb.append('$');
                else if (c == '`') sb.append('_');
                else if (c != '&' && c != '*') sb.append(c);
            }
        }
        return sb.toString().strip();
    }

    private static boolean isDotNet(String name) {
        for (int i = 0; i < name.length(); i++) {
            switch (name.charAt(i)) {
                case ',', '+', '`', '[', '&', '*' -> {
                    return true;
                }
                default -> {
                }
            }
        }
        return false;
    }
}
