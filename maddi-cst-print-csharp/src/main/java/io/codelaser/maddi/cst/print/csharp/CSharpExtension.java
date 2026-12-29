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

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.print.translate.CstQueries;
import io.codelaser.maddi.cst.print.translate.CstSupertypes;

/**
 * What the program itself extends and implements: its {@code extended} classes, the types that are {@code bounds} of type
 * parameters, the {@code overridden} methods, and the functional interfaces that C# can have as {@code delegates}, as
 * nothing but a lambda implements them.
 */
record CSharpExtension(Set<TypeInfo> extended, Set<TypeInfo> bounds, Set<MethodInfo> overridden, Set<TypeInfo> delegates) {

    /**
     * Of the program's types {@code all}. A type of {@code leftOut}, which the mappings leave out, has a counterpart
     * (iText's hand-written BouncyCastleDigest), which implements its interfaces: an interface it implements is no
     * delegate (IExternalDigest).
     */
    static CSharpExtension analyze(List<TypeInfo> all, Collection<TypeInfo> leftOut) {
        Set<TypeInfo> delegates = new HashSet<>();
        Set<TypeInfo> implemented = new HashSet<>();
        Set<TypeInfo> extended = new HashSet<>();
        Set<TypeInfo> bounds = new HashSet<>();
        Set<MethodInfo> overridden = new HashSet<>();
        for (TypeInfo t : all) {
            if (delegateShape(t)) delegates.add(t);
            if (t.parentClass() != null && t.parentClass().typeInfo() != null) extended.add(t.parentClass().typeInfo());
            Stream.concat(t.typeParameters().stream(), t.methods().stream().flatMap(m -> m.typeParameters().stream()))
                    .flatMap(tp -> tp.typeBounds().stream()).filter(bd -> bd.typeInfo() != null && bd.arrays() == 0)
                    .forEach(bd -> bounds.add(bd.typeInfo()));
            Stream.concat(t.methods().stream(), t.constructors().stream())
                    .forEach(m -> m.overrides().stream().filter(o -> o != m).forEach(overridden::add));
            // an anonymous class that becomes a lambda is no implementation
            if (!(t.isAnonymous() && CSharpAnonymous.lambdaLike(t))) implemented(t, implemented);
        }
        leftOut.stream().flatMap(t -> CstQueries.allTypes(t).stream()).forEach(t -> implemented(t, implemented));
        delegates.removeAll(implemented);
        // C# constrains a type parameter by an interface, not by a delegate (CS0701)
        delegates.removeAll(bounds);
        return new CSharpExtension(Set.copyOf(extended), Set.copyOf(bounds), Set.copyOf(overridden), Set.copyOf(delegates));
    }

    private static void implemented(TypeInfo t, Set<TypeInfo> into) {
        for (ParameterizedType i : t.interfacesImplemented()) {
            if (i.typeInfo() != null) into.add(i.typeInfo());
        }
    }

    /** One abstract method, no type parameters of its own, and nothing else: no fields, other methods, nested types. */
    private static boolean delegateShape(TypeInfo t) {
        if (!t.isInterface() || t.typeNature().isAnnotation() || !CSharpNames.translated(t)) return false;
        if (!t.interfacesImplemented().isEmpty()) return false;
        MethodInfo sam = CstSupertypes.singleAbstractMethod(t);
        return sam != null && sam.typeParameters().isEmpty()
               && t.methods().stream().filter(m -> !m.isSynthetic()).count() == 1
               && t.fields().stream().allMatch(FieldInfo::isSynthetic)
               && t.subTypes().stream().allMatch(TypeInfo::isSynthetic);
    }
}
