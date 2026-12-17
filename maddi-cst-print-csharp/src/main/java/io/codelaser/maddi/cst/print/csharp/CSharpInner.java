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

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.Map;
import java.util.Set;

import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.element.Source;
import io.codelaser.maddi.cst.api.expression.ConstantExpression;
import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.expression.MethodReference;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.EnclosingInstance;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.api.variable.This;
import io.codelaser.maddi.cst.impl.output.OutputBuilderImpl;
import io.codelaser.maddi.cst.impl.output.SymbolEnum;
import io.codelaser.maddi.cst.impl.output.TextImpl;
import io.codelaser.maddi.cst.print.translate.CstQueries;

/**
 * A Java inner class, a non-static member class, has an enclosing instance; a C# nested class has none. One that uses
 * its enclosing instance gets it as a field, {@code outer}, which every constructor takes first:
 * {@code private readonly LongValueRange outer;}, {@code internal Iterator(LongValueRange outer, …)}. Its uses of
 * the enclosing instance's members go through it ({@code outer.to}), {@code Outer.this} is {@code outer}, and a
 * creation passes it: {@code new Iterator(this, …)} in the enclosing type's code, {@code outer} in a sibling inner
 * class's, the scope of {@code range.new Iterator()}. A class whose superclass takes an outer takes one too, to pass it
 * on. As {@link CSharpAnonymous}'s hoisted classes do for anonymous ones.
 */
final class CSharpInner {

    private CSharpInner() {
    }

    /** An inner class of the program that uses its enclosing instance, or whose superclass does. */
    static boolean withOuter(TypeInfo t) {
        if (t == null || !t.isInnerClass() || t.isAnonymous() || t.enclosingMethod() != null
            || !CSharpNames.translated(t)) {
            return false;
        }
        Map<TypeInfo, Boolean> cache = CSharpContext.memo().inner;
        Boolean known = cache.get(t);
        if (known != null) return known;
        List<TypeInfo> stack = CSharpContext.innerInProgress();
        Set<TypeInfo> provisional = CSharpContext.innerProvisional();
        int at = stack.indexOf(t);
        if (at >= 0) {
            // a cycle of creations: t is without, for now; what was decided on top of that is provisional. The
            // answer is the least one (true only when a class of the cycle uses its enclosing instance itself).
            for (int i = at + 1; i < stack.size(); i++) provisional.add(stack.get(i));
            return false;
        }
        stack.add(t);
        try {
            boolean computed = usesOuter(t);
            // true is final; false is, unless it rests on a class still being decided
            if (computed || !provisional.contains(t)) cache.put(t, computed);
            return computed;
        } finally {
            stack.removeLast();
            provisional.remove(t);
        }
    }

    /** {@code Outer<T>}, the type of the {@code outer} field and parameter. */
    static String outerTypeName(TypeInfo t) {
        TypeInfo outer = CstQueries.enclosing(t);
        return CSharpNames.type(outer) + CSharpNames.typeParameters(outer.typeParameters());
    }

    private static boolean usesOuter(TypeInfo t) {
        ParameterizedType parent = t.parentClass();
        if (parent != null && parent.typeInfo() != null && withOuter(parent.typeInfo())) return true;
        boolean[] uses = {false};
        for (Element element : CstQueries.code(t)) {
            element.visit((Element e) -> {
                if (uses[0]) return false;
                switch (e) {
                    case VariableExpression ve when ve.variable() instanceof FieldReference fr -> {
                        if (!fr.fieldInfo().isStatic() && CstQueries.onThis(fr)
                            && CSharpNames.foreign(fr.fieldInfo().owner(), t)) {
                            uses[0] = true;
                        }
                    }
                    // Outer.this as a value, Outer.this.m(), a member Outer inherits: maddi's rule (EnclosingInstance).
                    // The written form was tested the wrong way round here, so a written Outer.this was never one.
                    case VariableExpression ve when ve.variable() instanceof This th -> {
                        if (!th.writeSuper() && EnclosingInstance.captures(th, t)) uses[0] = true;
                    }
                    case MethodCall mc -> {
                        if (!mc.methodInfo().isStatic() && mc.objectIsImplicit()
                            && CSharpNames.foreign(mc.methodInfo().typeInfo(), t)) {
                            uses[0] = true;
                        }
                    }
                    // a sibling inner class with an outer, created with this one's enclosing instance: new Sibling(),
                    // new Sibling() {…}, Sibling::new (EnclosingInstance.createdInnerClass)
                    case ConstructorCall cc when createsSiblingWithOuter(cc, t) -> uses[0] = true;
                    case MethodReference mr when createsSiblingWithOuter(mr, t) -> uses[0] = true;
                    default -> {
                    }
                }
                return true;
            });
            if (uses[0]) return true;
        }
        return false;
    }


    private static boolean createsSiblingWithOuter(Element creation, TypeInfo t) {
        TypeInfo created = EnclosingInstance.createdInnerClass(creation);
        if (created == null || !withOuter(created)) return false;
        TypeInfo needed = CstQueries.enclosing(created);
        return needed != null && !needed.equals(t) && !CSharpNames.inherits(t, needed);
    }

    /**
     * A class whose instance fields are initialized in its constructors, as Java does after {@code super(…)}: an inner
     * class with an outer, one with an instance initializer, which runs in order with them, and one with an initializer that uses {@code this}, explicitly or through an instance member
     * ({@code getLogger(getClass())}), which a C# field initializer cannot (CS0027, CS0236).
     */
    static boolean initializedInConstructor(TypeInfo t) {
        if (t == null || t.isInterface() || t.isAnonymous() || t.typeNature().isRecord() || t.typeNature().isEnum()
            || !CSharpNames.translated(t)) {
            return false;
        }
        if (withOuter(t)) return true;
        if (initializedAfterBase(t) || hasInitializer(t)) return true;
        for (FieldInfo f : t.fields()) {
            if (f.isStatic() || f.isSynthetic() || f.initializer() == null || f.initializer().isEmpty()) continue;
            boolean[] uses = {false};
            f.initializer().visit((Element e) -> {
                if (uses[0]) return false;
                switch (e) {
                    case VariableExpression ve when ve.variable() instanceof This -> uses[0] = true;
                    case VariableExpression ve when ve.variable() instanceof FieldReference fr
                                                    && !fr.fieldInfo().isStatic() && CstQueries.onThis(fr) ->
                            uses[0] = true;
                    case MethodCall mc when !mc.methodInfo().isStatic() && mc.objectIsImplicit() -> uses[0] = true;
                    default -> {
                    }
                }
                return true;
            });
            if (uses[0]) return true;
        }
        return false;
    }

    /**
     * Java runs a class's field initializers after its superclass's constructor, C# before it. The difference shows
     * where the class extends one of the program's classes and an initializer calls one of the program's methods (its
     * side effects come before the superclass constructor's in C#), or a superclass constructor calls an overridable
     * method (which in Java sees the field's default, in C# its initialized value).
     */
    private static boolean initializedAfterBase(TypeInfo t) {
        ParameterizedType parent = t.parentClass();
        if (parent == null || parent.isJavaLangObject() || parent.typeInfo() == null || !CSharpNames.translated(parent.typeInfo())) {
            return false;
        }
        List<FieldInfo> initialized = t.fields().stream().filter(f -> !f.isStatic() && !f.isSynthetic()
                && f.initializer() != null && !f.initializer().isEmpty()).toList();
        if (initialized.isEmpty()) return false;
        if (initialized.stream().anyMatch(f -> callsAMethod(f.initializer()))) return true;
        // a final field of a constant is a constant in Java too: the override sees its value
        boolean nonConstant = initialized.stream().anyMatch(f -> !(f.isFinal()
                && f.initializer() instanceof ConstantExpression<?>));
        return nonConstant && superConstructorCallsOverridable(parent.typeInfo());
    }

    /** A call of one of the program's methods, whose side effects Java orders after the superclass constructor's. */
    private static boolean callsAMethod(Element code) {
        boolean[] calls = {false};
        code.visit((Element e) -> {
            if (e instanceof MethodCall mc && CSharpNames.translated(mc.methodInfo().typeInfo())) calls[0] = true;
            return !calls[0];
        });
        return calls[0];
    }

    /** A constructor of {@code s} or of its superclasses calls an instance method of its own a subclass may override. */
    private static boolean superConstructorCallsOverridable(TypeInfo s) {
        for (TypeInfo c = s; c != null && CSharpNames.translated(c); ) {
            for (MethodInfo constructor : c.constructors()) {
                if (constructor.methodBody() == null) continue;
                boolean[] calls = {false};
                constructor.methodBody().visit((Element e) -> {
                    if (e instanceof MethodCall mc && !mc.methodInfo().isStatic() && !mc.methodInfo().isConstructor()
                        && (mc.objectIsImplicit() || mc.object() instanceof VariableExpression ve && ve.variable() instanceof This)
                        && !mc.methodInfo().isFinal() && !(mc.methodInfo().access() != null && mc.methodInfo().access().isPrivate())) {
                        calls[0] = true;
                    }
                    return !calls[0];
                });
                if (calls[0]) return true;
            }
            ParameterizedType p = c.parentClass();
            c = p == null || p.isJavaLangObject() ? null : p.typeInfo();
        }
        return false;
    }

    /**
     * What a constructor of {@code t} starts with, before its own statements: {@code this.outer = outer;} when it takes
     * the enclosing instance, then the {@link #fieldInitializers}. In these a field's simple name that a parameter of
     * {@code constructor} (null for the implicit one) has too is qualified: {@code this.id}.
     */
    static List<OutputBuilder> prologue(TypeInfo t, MethodInfo constructor, boolean outer, Qualification q) {
        List<OutputBuilder> prologue = new ArrayList<>();
        if (outer) prologue.add(outerAssignment());
        Set<String> before = SHADOWED.get();
        SHADOWED.set(constructor == null ? Set.of() : constructor.parameters().stream()
                .map(p -> CSharpNames.name(p.name())).collect(Collectors.toSet()));
        try {
            prologue.addAll(fieldInitializers(t, q));
        } finally {
            SHADOWED.set(before);
        }
        return prologue;
    }

    /** The names a constructor's parameters take from the fields, in the initializers printed in it. */
    private static final ThreadLocal<Set<String>> SHADOWED = ThreadLocal.withInitial(Set::of);

    static boolean shadowed(String name) {
        return SHADOWED.get().contains(name);
    }

    /** The type has an instance initializer, {@code { id = next(); }}. */
    static boolean hasInitializer(TypeInfo t) {
        return !initializers(t).isEmpty();
    }

    /** An anonymous class's is a constructor to the Java front end, which the class cannot have otherwise. */
    private static List<MethodInfo> initializers(TypeInfo t) {
        return (t.isAnonymous() ? t.constructors() : t.methods()).stream().filter(CSharpInner::initializer).toList();
    }

    private static boolean initializer(MethodInfo m) {
        return (m.isInstanceInitializer() || m.typeInfo().isAnonymous() && m.isConstructor() && !m.isSynthetic())
               && m.methodBody() != null && !CstQueries.own(m.methodBody().statements()).isEmpty();
    }

    /**
     * The instance initializers of {@code t} are in a constructor C# prints: not those of an enum without a written
     * constructor, nor of an anonymous class that is not hoisted.
     */
    static boolean initializersPrinted(TypeInfo t) {
        if (!hasInitializer(t)) return true;
        if (t.isAnonymous()) return CSharpContext.hoisted(t) != null;
        return initializedInConstructor(t) || t.constructors().stream()
                .anyMatch(c -> !c.isSynthetic() && !CSharpTypePrinter.isImplicitDefaultConstructor(c));
    }

    static OutputBuilder outerAssignment() {
        return new OutputBuilderImpl().add(new TextImpl("this.outer = outer;"));
    }

    /**
     * The instance fields' initializers, as assignments in the constructor after {@code this.outer = outer;}: Java runs
     * them there, and they may use the enclosing instance, which a C# field initializer cannot (CS0236). With them, in
     * the order of the source as Java runs them, the code of the instance initializers.
     */
    static List<OutputBuilder> fieldInitializers(TypeInfo t, Qualification q) {
        List<OutputBuilder> assignments = new ArrayList<>();
        List<MethodInfo> blocks = new ArrayList<>(initializers(t));
        // an enum's fields have their initializers (initializedInConstructor)
        for (FieldInfo f : t.typeNature().isEnum() ? List.<FieldInfo>of() : t.fields()) {
            while (!blocks.isEmpty() && before(blocks.getFirst().methodBody().source(), f.source())) {
                assignments.addAll(CSharpStatementPrinter.initializer(blocks.removeFirst().methodBody(), q));
            }
            if (f.isSynthetic() || f.isStatic() || f.initializer() == null || f.initializer().isEmpty()) continue;
            assignments.add(new OutputBuilderImpl()
                    .add(new TextImpl("this." + CSharpNames.field(f)))
                    .add(SymbolEnum.assignment("="))
                    .add(CSharpExpressionPrinter.initializer(f.initializer(), f.type(), q))
                    .add(SymbolEnum.SEMICOLON));
        }
        blocks.forEach(m -> assignments.addAll(CSharpStatementPrinter.initializer(m.methodBody(), q)));
        return assignments;
    }

    private static boolean before(Source a, Source b) {
        return a != null && b != null && (a.beginLine() < b.beginLine()
                                          || a.beginLine() == b.beginLine() && a.beginPos() < b.beginPos());
    }

    /** The type being printed has an enclosing instance in C#: an inner class's, or a hoisted anonymous class's. */
    private static boolean hasOuter(TypeInfo at) {
        if (withOuter(at)) return true;
        CSharpAnonymous.Hoisted h = at.isAnonymous() ? CSharpContext.hoisted(at) : null;
        return h != null && h.outer();
    }

    /**
     * The path from the code being printed to the instance whose member of {@code owner} it uses implicitly:
     * {@code outer}, {@code outer.outer}; null when that is {@code this}, or no outer leads there.
     */
    static String pathTo(TypeInfo owner) {
        TypeInfo at = CSharpContext.currentType();
        String path = null;
        while (at != null && CSharpNames.foreign(owner, at)) {
            if (!hasOuter(at)) return null;
            path = path == null ? "outer" : path + ".outer";
            at = CstQueries.enclosing(at);
        }
        return at == null ? null : path;
    }

    /**
     * The enclosing instance of a new {@code created}, an inner class with an outer, from the code being printed:
     * {@code this}, {@code outer}, {@code outer.outer}; null when none leads there.
     */
    static String enclosingInstance(TypeInfo created) {
        TypeInfo needed = CstQueries.enclosing(created);
        TypeInfo at = CSharpContext.currentType();
        String path = "this";
        while (at != null) {
            if (at.equals(needed) || CSharpNames.inherits(at, needed)) return path;
            if (!hasOuter(at)) return null;
            path = "this".equals(path) ? "outer" : path + ".outer";
            at = CstQueries.enclosing(at);
        }
        return null;
    }
}
