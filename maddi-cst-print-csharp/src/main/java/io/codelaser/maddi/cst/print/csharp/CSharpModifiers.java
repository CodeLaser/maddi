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

import io.codelaser.maddi.cst.api.info.Access;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.FieldModifier;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeModifier;
import io.codelaser.maddi.cst.print.translate.CstQueries;

/**
 * Access and inheritance modifiers. C# code writes its access modifiers out, so every declaration gets one, except
 * where C# forbids it (the public members of an interface).
 * <ul>
 *   <li>Java's package access is {@code internal}: a translated code base is one assembly;</li>
 *   <li>Java's {@code protected} grants the package access too, which is C#'s {@code protected internal};</li>
 *   <li>a Java method can be overridden unless it is final, static or private, so it is {@code virtual} in a class
 *   that can be extended; an override of a class's method is {@code override} ({@code sealed override} when final),
 *   an implementation of an interface's method is not.</li>
 * </ul>
 */
final class CSharpModifiers {

    private CSharpModifiers() {
    }

    private enum Declared {PUBLIC, PROTECTED, PACKAGE, PRIVATE}

    /**
     * A field's access as declared. Not {@link FieldInfo#access()}, which is combined with its type's: a protected
     * field of a package-private class reads as package access there. An annotation type's constant is public without
     * the modifier, as an interface's (JLS 9.3); its attribute class has it.
     */
    static String access(FieldInfo f) {
        Declared declared = f.owner().isAnnotation() ? Declared.PUBLIC : Declared.PACKAGE;
        for (FieldModifier m : f.modifiers()) {
            if (m.isPublic()) declared = Declared.PUBLIC;
            else if (m.isProtected()) declared = Declared.PROTECTED;
            else if (m.isPrivate()) declared = Declared.PRIVATE;
        }
        return csharp(declared, f.owner(), f);
    }

    /** A nested type's access as declared, as for a field. */
    static String access(TypeInfo t, TypeInfo enclosing) {
        Declared declared = Declared.PACKAGE;
        for (TypeModifier m : t.typeModifiers()) {
            if (m.isPublic()) declared = Declared.PUBLIC;
            else if (m.isProtected()) declared = Declared.PROTECTED;
            else if (m.isPrivate()) declared = Declared.PRIVATE;
        }
        if (declared != Declared.PUBLIC && (CSharpContext.reachedFromOutside(new CSharpAccess.Exposed(t))
                                            || CSharpContext.program().exposedBase(t))) {
            return "public";
        }
        return csharp(declared, enclosing, t);
    }

    /**
     * A method's access: as declared, an interface's abstract, default and static methods public. An override has
     * the access of the class method it overrides: Java may widen it, C# may not.
     */
    static String access(MethodInfo m, TypeInfo owner) {
        MethodInfo overridden = m.overrides().stream()
                .filter(o -> o != m && !o.typeInfo().isInterface() && CSharpNames.translated(o.typeInfo()))
                .findFirst().orElse(null);
        if (overridden != null) return access(overridden, overridden.typeInfo());
        if (CSharpContext.libraries().requiresPublic(m)) return csharp(Declared.PUBLIC, owner, m);
        Access access = m.access();
        Declared declared = access == null || access.isPackage() ? Declared.PACKAGE : access.isPublic() ? Declared.PUBLIC
                : access.isProtected() ? Declared.PROTECTED : access.isPrivate() ? Declared.PRIVATE : Declared.PACKAGE;
        // a protected override of a library class's method: protected, as C# overrides a member of another assembly
        // (CS0507), its protected internal too; not one of Object's that C# cannot override, which is no override
        if (declared == Declared.PROTECTED && m.overrides().stream().anyMatch(o -> o != m && !o.typeInfo().isInterface()
                && !CSharpNames.translated(o.typeInfo())
                && !("java.lang.Object".equals(o.typeInfo().fullyQualifiedName()) && !CSharpBcl.objectOverridable(o)))) {
            return "protected";
        }
        return csharp(declared, owner, m);
    }

    /**
     * The C# modifier; null for a public member of an interface, where C# writes none. A private declaration that code
     * outside its owner reaches is {@code internal} ({@link CSharpAccess}).
     */
    private static String csharp(Declared declared, TypeInfo owner, Object info) {
        if (declared == Declared.PRIVATE && CSharpContext.reachedFromOutside(info)) return "internal";
        // an interface's static member in its companion class, which is no interface
        if (owner != null && owner.isInterface() && owner.equals(CSharpContext.companion())
            && (declared == Declared.PUBLIC || declared == Declared.PACKAGE)) return "public";
        if (owner != null && owner.isInterface() && (declared == Declared.PUBLIC || declared == Declared.PACKAGE)) {
            return null;
        }
        return switch (declared) {
            case PUBLIC -> "public";
            // a static class has no protected members (CS1057): a generic class's companion's protected static,
            // which Java's subclasses reach, is the program's
            // nor does a struct, which has no subclasses (CS0666)
            case PROTECTED -> owner != null && (owner.equals(CSharpContext.companion())
                                                || CSharpContext.program().struct(owner)) ? "internal" : "protected internal";
            case PRIVATE -> "private";
            case PACKAGE -> "internal";
        };
    }

    /** {@code virtual}, {@code override}, {@code sealed override}, {@code abstract}; null when none applies. */
    static String inheritance(MethodInfo m, TypeInfo owner) {
        if (m.isStatic() || m.isConstructor() || owner.isInterface()) return null;
        // C#'s object has ToString, Equals and GetHashCode to override, not Java's clone or finalize
        boolean overridesClassMethod = m.overrides().stream().anyMatch(o -> o != m && !o.typeInfo().isInterface()
                && !("java.lang.Object".equals(o.typeInfo().fullyQualifiedName()) && !CSharpBcl.objectOverridable(o)));
        // or an interface's method that an abstract superclass redeclares abstract
        if (!overridesClassMethod) overridesClassMethod = redeclaredAbove(m, owner);
        // a method of a class that implements Set itself, which JavaSet declares (CSharpBcl.directSet)
        if (!overridesClassMethod && CSharpBcl.directSet(owner)) {
            overridesClassMethod = CSharpBcl.JAVA_SET_METHODS.contains(m.name() + "/" + m.parameters().size())
                                   && m.typeParameters().isEmpty();
        }
        // and of one that implements Map itself, which JavaMap declares (CSharpBcl.directMap)
        if (!overridesClassMethod && CSharpBcl.directMap(owner)) {
            overridesClassMethod = CSharpBcl.JAVA_MAP_METHODS.contains(m.name() + "/" + m.parameters().size())
                                   && m.typeParameters().isEmpty();
        }
        CSharpProgram program = CSharpContext.program();
        if (overridesClassMethod) {
            if (m.isAbstract()) return "abstract override";
            return m.isFinal() && CstQueries.isExtensible(owner) && program.open(owner) ? "sealed override" : "override";
        }
        if (m.isAbstract()) return "abstract";
        if (m.isFinal() || m.access() != null && m.access().isPrivate() || !CstQueries.isExtensible(owner)) return null;
        // C#'s methods are not virtual unless declared so: only those a subclass overrides, see CSharpProgram
        return program.open(owner) && program.overridable(m) ? "virtual" : null;
    }

    private static boolean redeclaredAbove(MethodInfo m, TypeInfo owner) {
        if (m.overrides().stream().noneMatch(o -> o != m && o.typeInfo().isInterface())) return false;
        // iterator(), which an abstract superclass declares for its interface's GetEnumerator
        if ("iterator".equals(m.name()) && m.parameters().isEmpty() && !m.isStatic()) {
            if (CstQueries.superclasses(owner).stream().anyMatch(CSharpHierarchy::needsAbstractIterator)) return true;
        }
        return CstQueries.superclasses(owner).stream().anyMatch(s -> CSharpHierarchy.leftAbstract(s).stream()
                .anyMatch(l -> m.overrides().contains(l.method())));
    }
}
