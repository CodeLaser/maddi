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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import io.codelaser.maddi.cst.api.info.Access;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeModifier;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.print.translate.CstQueries;

/** The types that C# needs as visible as the public types that name them ({@link CSharpProgram#exposedBase}). */
final class CSharpExposedBases {

    private CSharpExposedBases() {
    }

    /**
     * Java's public class may extend a package-private one, {@code public final class Group0Mapping1CollectorBiNode
     * extends AbstractGroupBiNode}; C#'s base class, and an interface's base interface, is at least as accessible as
     * the type (CS0060, CS0061). Those of a public type that are not public, transitively, are printed public. So are
     * the types that the signature of its public or protected member names: Java's {@code public XMPMetaImpl(XMPNode
     * tree)} may take a package-private type, C#'s may not (CS0050–CS0053; iText kernel's XMPMetaImpl, Clipper's OutRec).
     */
    static Set<TypeInfo> analyze(List<TypeInfo> all, CSharpLibraries libraries) {
        Set<TypeInfo> exposed = new HashSet<>();
        Deque<TypeInfo> todo = new ArrayDeque<>();
        for (TypeInfo t : all) {
            if (publicThroughout(t)) {
                todo.push(t);
            } else if (libraries.requiresPublic(t)) {
                // a package-private test class, with the types it is nested in
                for (TypeInfo x = t; x != null; x = CstQueries.enclosing(x)) exposed.add(x);
                todo.push(t);
            }
        }
        Set<TypeInfo> seen = new HashSet<>();
        while (!todo.isEmpty()) {
            TypeInfo t = todo.pop();
            if (!seen.add(t)) continue;
            // a class's base class (CS0060), an interface's base interfaces (CS0061); a class's interfaces may be less
            // accessible than it (Spectre.Console's public SelectionPrompt<T> implements an internal interface)
            List<ParameterizedType> supers = new ArrayList<>(t.isInterface() ? t.interfacesImplemented() : List.of());
            if (t.parentClass() != null) supers.add(t.parentClass());
            for (ParameterizedType s : supers) {
                TypeInfo st = s.typeInfo();
                if (st == null || !CSharpNames.translated(st)) continue;
                // a nested base needs the types it is nested in as visible
                for (TypeInfo x = st; x != null && !publicThroughout(x); x = CstQueries.enclosing(x)) {
                    exposed.add(x);
                    todo.push(x);
                }
                todo.push(st);
            }
            List<TypeInfo> named = new ArrayList<>();
            for (MethodInfo m : Stream.concat(t.constructors().stream(), t.methods().stream()).toList()) {
                if (m.isSynthetic() || !outside(m.access(), t)) continue;
                signatureTypes(m.returnType(), named);
                m.parameters().forEach(p -> signatureTypes(p.parameterizedType(), named));
            }
            for (FieldInfo f : t.fields()) {
                if (f.isSynthetic()) continue;
                boolean component = t.typeNature().isRecord() && !f.isStatic();
                if (component || t.isInterface() || t.isAnnotation() || f.modifiers().stream().anyMatch(m -> m.isPublic() || m.isProtected())) {
                    signatureTypes(f.type(), named);
                }
            }
            for (TypeInfo n : named) {
                // a type the signature names, as visible as the member, and the types it is nested in
                for (TypeInfo x = n; x != null && !publicThroughout(x); x = CstQueries.enclosing(x)) {
                    if (exposed.add(x)) todo.push(x);
                }
            }
        }
        return Set.copyOf(exposed);
    }

    /** A member C# sees outside the assembly: public or protected, or any but a private one of an interface. */
    private static boolean outside(Access access, TypeInfo owner) {
        if (access == null) return owner.isInterface();
        return access.isPublic() || access.isProtected() || owner.isInterface() && !access.isPrivate();
    }

    /** The program's types {@code pt} names, its type arguments' too. */
    private static void signatureTypes(ParameterizedType pt, List<TypeInfo> named) {
        if (pt == null) return;
        TypeInfo t = pt.typeInfo();
        if (t != null && !pt.isTypeParameter() && CSharpNames.translated(t) && !t.isAnonymous()
            && t.enclosingMethod() == null) {
            named.add(t);
        }
        pt.parameters().forEach(p -> signatureTypes(p, named));
    }

    /** Public, as declared or as a member of an interface, and so is every type it is nested in. */
    private static boolean publicThroughout(TypeInfo t) {
        for (TypeInfo x = t; x != null; x = CstQueries.enclosing(x)) {
            TypeInfo enclosing = CstQueries.enclosing(x);
            if (x.typeModifiers().stream().noneMatch(TypeModifier::isPublic)
                && (enclosing == null || !enclosing.isInterface())) {
                return false;
            }
        }
        return true;
    }
}
