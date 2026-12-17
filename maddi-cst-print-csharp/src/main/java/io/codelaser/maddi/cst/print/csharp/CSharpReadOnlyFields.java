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

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.expression.Assignment;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.Lambda;
import io.codelaser.maddi.cst.api.expression.SwitchExpression;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.api.variable.This;
import io.codelaser.maddi.cst.impl.analysis.NullAnnotations;

/**
 * The Java fields that are not declared {@code final}, yet are assigned only where C# lets a {@code readonly} field
 * be: in the constructors and initializers of their own class, on the object under construction (maddi#243). Decided
 * on the code of the whole program, not on the analysis's {@code FINAL_FIELD}: that one also counts a private method
 * that only constructors call as construction, where C# allows no assignment (CS0191), and says nothing without an
 * analysis. Not:
 * <ul>
 *   <li>a {@code volatile} field, which C# cannot have {@code readonly} (CS0678);</li>
 *   <li>a field never assigned, or with an annotation other than a nullability one: something the program does not
 *       show, a framework or reflection, may set it;</li>
 *   <li>a field that code outside the program may assign, under the policy's {@link CSharpProgram.Inheritance}.</li>
 * </ul>
 */
final class CSharpReadOnlyFields {

    private CSharpReadOnlyFields() {
    }

    static Set<FieldInfo> analyze(List<TypeInfo> all, CSharpProgram.Inheritance inheritance) {
        Set<FieldInfo> assigned = new HashSet<>();
        Set<FieldInfo> outside = assignedOutsideConstruction(all, assigned);
        Set<FieldInfo> readOnly = new HashSet<>();
        for (TypeInfo t : all) {
            if (!CSharpNames.translated(t) || t.isInterface()) continue;
            for (FieldInfo f : t.fields()) {
                if (!f.isFinal() && !f.isVolatile() && !f.isSynthetic() && !outside.contains(f)
                    && (assigned.contains(f) || f.initializer() != null && !f.initializer().isEmpty())
                    && f.annotations().stream().allMatch(a -> harmless(a.typeInfo()))
                    && !assignableElsewhere(f, inheritance)) {
                    readOnly.add(f);
                }
            }
        }
        return Set.copyOf(readOnly);
    }

    private static boolean harmless(TypeInfo annotation) {
        return "java.lang".equals(annotation.packageName())
               || NullAnnotations.NULLABLE.contains(annotation.simpleName())
               || NullAnnotations.NON_NULL.contains(annotation.simpleName());
    }

    /** Code that is not in the program may assign the field. */
    private static boolean assignableElsewhere(FieldInfo f, CSharpProgram.Inheritance inheritance) {
        if (f.access().isPrivate()) return false;
        return switch (inheritance) {
            case CLOSED_WORLD -> false;
            case OPEN_PUBLIC_API -> f.owner().isPubliclyAccessible()
                                    && (f.access().isPublic() || f.access().isProtected());
            case OPEN -> true;
        };
    }

    /**
     * The fields assigned where C# does not allow it for a {@code readonly} field or a get-only property: anywhere
     * but in a constructor or initializer of the field's own class (a static field's: its static initializers), on
     * {@code this}, and not in a lambda there (CS1673, CS0191), nor in a switch expression, which may be printed as
     * one. An anonymous or local class is a type of its own.
     *
     * @param assigned receives every field assigned anywhere; null when not needed
     */
    static Set<FieldInfo> assignedOutsideConstruction(List<TypeInfo> all, Set<FieldInfo> assigned) {
        Set<FieldInfo> outside = new HashSet<>();
        for (TypeInfo t : all) {
            t.constructorAndMethodStream().filter(m -> m.methodBody() != null)
                    .forEach(m -> walk(m.methodBody(), m, outside, assigned));
            for (FieldInfo f : t.fields()) {
                // an assignment in a field's initializer, C# allows none: x = (y = 3), () -> y = 3
                if (f.initializer() != null && !f.initializer().isEmpty()) walk(f.initializer(), null, outside, assigned);
            }
        }
        return outside;
    }

    /** {@code in}: the method or constructor whose code this is; null where no assignment is construction. */
    private static void walk(Element code, MethodInfo in, Set<FieldInfo> outside, Set<FieldInfo> assigned) {
        code.visit((Element e) -> {
            if (in != null && e != code && (e instanceof Lambda || e instanceof SwitchExpression)) {
                walk(e, null, outside, assigned);
                return false;
            }
            if (e instanceof Assignment a && a.variableTarget() instanceof FieldReference fr) {
                if (assigned != null) assigned.add(fr.fieldInfo());
                if (in == null || !constructs(in, fr)) outside.add(fr.fieldInfo());
            }
            return true;
        });
    }

    private static boolean constructs(MethodInfo in, FieldReference fr) {
        FieldInfo f = fr.fieldInfo();
        if (!f.owner().equals(in.typeInfo())) return false;
        if (f.isStatic()) return in.isStaticInitializer();
        // a synthetic constructor is printed where it is called, as an object initializer: new Box { x = 3 }
        return (in.isConstructor() && !in.isSynthetic() || in.isInstanceInitializer()) && onThis(fr);
    }

    private static boolean onThis(FieldReference fr) {
        if (fr.isDefaultScope() || fr.scope() == null) return true;
        Expression scope = CSharpExpressionPrinter.unwrap(fr.scope());
        return scope instanceof VariableExpression ve && ve.variable() instanceof This;
    }
}
