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

package io.codelaser.maddi.cst.print.rust;

import java.util.List;
import java.util.Set;

import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.print.translate.CstQueries;

/**
 * Rust's names for Java's: snake case for functions, fields and locals, the type's own name for a type, a module per
 * package. Rust has no overloading, so the second and later same-named methods of a type get a numeric suffix, in
 * declaration order, as constructors do ({@code new}, {@code new_2}, …): the declaration and every call agree.
 */
public final class RustNames {

    private static final Set<String> KEYWORDS = Set.of("as", "async", "await", "break", "const", "continue", "crate",
            "dyn", "else", "enum", "extern", "false", "fn", "for", "if", "impl", "in", "let", "loop", "match", "mod",
            "move", "mut", "pub", "ref", "return", "static", "struct", "super", "trait", "true", "type", "unsafe",
            "use", "where", "while", "abstract", "become", "box", "do", "final", "macro", "override", "priv", "try",
            "typeof", "unsized", "virtual", "yield", "gen");

    /** Names that cannot be raw identifiers either. */
    private static final Set<String> NOT_RAW = Set.of("self", "Self", "super", "crate");

    private RustNames() {
    }

    /** {@code getValueAt} becomes {@code get_value_at}, {@code URLParser} {@code url_parser}. */
    public static String snake(String javaName) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < javaName.length(); i++) {
            char c = javaName.charAt(i);
            if (Character.isUpperCase(c)) {
                boolean previousLower = i > 0 && (Character.isLowerCase(javaName.charAt(i - 1))
                                                  || Character.isDigit(javaName.charAt(i - 1)));
                boolean nextLower = i + 1 < javaName.length() && Character.isLowerCase(javaName.charAt(i + 1));
                boolean previousUpper = i > 0 && Character.isUpperCase(javaName.charAt(i - 1));
                if (i > 0 && javaName.charAt(i - 1) != '_' && (previousLower || previousUpper && nextLower)) {
                    sb.append('_');
                }
                sb.append(Character.toLowerCase(c));
            } else {
                sb.append(c);
            }
        }
        return identifier(sb.toString());
    }

    /** A constant's name: Java's {@code MAX_SIZE} is already Rust's. */
    public static String constant(String javaName) {
        return javaName.equals(javaName.toUpperCase()) ? javaName : snake(javaName).toUpperCase();
    }

    /** A keyword as a raw identifier: {@code type} becomes {@code r#type}. */
    public static String identifier(String name) {
        if (NOT_RAW.contains(name)) return name + "_";
        return KEYWORDS.contains(name) ? "r#" + name : name;
    }

    /**
     * The method's name, with the suffix of its rank among the same-named methods of its type; a method of a closed
     * hierarchy's member the name of its family, an associated function of the root ({@link RustHierarchies}).
     */
    public static String method(MethodInfo method) {
        if (interfaceStatic(method)) return snake(type(method.typeInfo())) + "_" + ownMethod(method);
        String inHierarchy = RustHierarchies.current().callName(method);
        return inHierarchy != null ? inHierarchy : ownMethod(method);
    }

    /**
     * A static method of a source interface: a function beside the trait, named after both ({@code
     * IFernflowerPreferences.getDefaults()} is {@code i_fernflower_preferences_get_defaults()}); a trait has no
     * function a call can name without a type implementing it ({@code IFernflowerPreferences::get_defaults()}, E0782).
     */
    static boolean interfaceStatic(MethodInfo method) {
        return method.isStatic() && method.typeInfo().isInterface()
               && !method.typeInfo().compilationUnit().externalLibrary();
    }

    /** {@link #method} as the method's own type has it, whatever hierarchy that type is in. */
    static String ownMethod(MethodInfo method) {
        if (method.isConstructor()) return "new" + suffix(method, method.typeInfo().constructors());
        List<MethodInfo> sameName = method.typeInfo().methods().stream()
                .filter(m -> m.name().equals(method.name())).toList();
        // #198: a source clone() named clone would be Clone::clone on a Shared receiver, the handle's: the same
        // object, where Java makes a copy. Under a name of its own a call reaches the type's method, or fails to compile
        String name = "clone".equals(method.name()) ? "java_clone" : snake(method.name());
        return name + suffix(method, sameName);
    }

    private static String suffix(MethodInfo method, List<MethodInfo> overloads) {
        int index = overloads.indexOf(method);
        return index <= 0 ? "" : "_" + (index + 1);
    }

    /** An enum constant as a variant: {@code DARK_GREEN} becomes {@code DarkGreen}. */
    public static String variant(String constant) {
        StringBuilder sb = new StringBuilder();
        for (String part : constant.toLowerCase().split("_")) {
            if (part.isEmpty()) continue;
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.toString();
    }

    /** The module of a package: {@code com.example.util} becomes {@code com_example_util}. */
    public static String module(String packageName) {
        return packageName.isEmpty() ? "root" : identifier(packageName.replace('.', '_'));
    }

    /**
     * The module a type's items are in: its package's, except for a member of a closed hierarchy, which is printed
     * with the hierarchy's root (RustHierarchies), also when the member is in another package.
     */
    public static String module(TypeInfo typeInfo) {
        TypeInfo root = RustHierarchies.current().root(typeInfo);
        return module((root != null ? root : typeInfo).packageName());
    }

    /** The path from the crate root: {@code crate::com_example_util::Parser}. */
    public static String path(TypeInfo typeInfo) {
        return "crate::" + module(typeInfo) + "::" + type(typeInfo);
    }

    /**
     * A nested type's name joins the enclosing ones: {@code Outer.Inner} becomes {@code OuterInner}. A name that is
     * one of Rust's own types, which the translation names unqualified, gets a {@code J} in front: a class {@code Box}
     * printed as {@code Box} made every {@code Box<dyn Fn…>} of its module that struct (E0618, E0277).
     */
    public static String type(TypeInfo typeInfo) {
        // a member of a closed hierarchy is an object of the root's struct (RustHierarchies)
        TypeInfo root = RustHierarchies.current().root(typeInfo);
        return ownType(root != null ? root : typeInfo);
    }

    /** {@link #type} of the type itself, whatever hierarchy it is in. */
    static String ownType(TypeInfo typeInfo) {
        TypeInfo enclosing = CstQueries.enclosing(typeInfo);
        String name = enclosing == null ? typeInfo.simpleName() : ownType(enclosing) + typeInfo.simpleName();
        return RUST_TYPES.contains(name) ? "J" + name : name;
    }

    /** The prelude's types and traits, and the standard types the translation uses without a path. */
    private static final Set<String> RUST_TYPES = Set.of("Box", "Vec", "String", "Option", "Result", "Some", "None",
            "Ok", "Err", "Self", "Rc", "RefCell", "Cell", "LazyLock", "PhantomData", "Any", "HashMap", "HashSet",
            "BTreeMap", "BTreeSet", "VecDeque", "SystemTime", "Duration", "Fn", "FnMut", "FnOnce", "Clone", "Copy",
            "Send", "Sync", "Sized", "Drop", "Default", "Iterator", "IntoIterator", "ToString", "ToOwned", "From",
            "Into", "AsRef", "AsMut", "Eq", "PartialEq", "Ord", "PartialOrd", "Hash", "Debug", "Display", "Extend");

    /**
     * A type parameter's name. A method's that has the name of one of its type's gets a {@code 2}: Java's method
     * {@code <T>} shadows the class's {@code T}, Rust refuses it in the {@code impl<T>} (E0403).
     */
    static String typeParameter(TypeParameter tp) {
        String name = tp.simpleName();
        if (tp.getOwner() != null && tp.getOwner().isRight()) {
            TypeInfo type = tp.getOwner().getRight().typeInfo();
            if (type.typeParameters().stream().anyMatch(t -> t.simpleName().equals(name))) return name + "2";
        }
        return name;
    }
}
