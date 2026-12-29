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
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;

import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.type.NullableState;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.print.translate.CstQueries;
import io.codelaser.maddi.cst.print.translate.PrintMessage;
import io.codelaser.maddi.cst.print.translate.TranslationState;

/**
 * The state of one print, a file's or a fragment's, shared by the printers: they are created through the cst-api
 * factories, whose signatures carry no context. One per thread and print ({@link #scoped}). What every
 * Java-to-X printer keeps (the types, methods, statements and calls being printed, the referenced types, the
 * messages) is a {@link TranslationState}.
 */
final class CSharpContext {

    /**
     * A value that holds while a part of a print is printed ({@link #with}), and that the class declaring the slot asks
     * for: kept in the print's own state, so that a print opened within another starts with {@code initial}.
     */
    record Slot<V>(String name, V initial) {
    }

    private static final class State {
        final Map<Slot<?>, Object> slots = new HashMap<>();
        /** The types whose wildcard interface is being decided ({@link CSharpWildcardInterfaces#removed}). */
        final Set<TypeInfo> wildcardInProgress = new HashSet<>();
        final TranslationState<CSharpPrintCode> base = new TranslationState<>();
        TypeInfo companion;
        final CSharpProgram.Memo memo = new CSharpProgram.Memo();
        /** The inner classes {@link CSharpInner#withOuter} is deciding, outermost first. */
        final List<TypeInfo> innerInProgress = new ArrayList<>();
        /** Those of them whose answer so far rests on a class deeper in the stack being taken as without its outer. */
        final Set<TypeInfo> innerProvisional = new HashSet<>();
        /** The raw types whose arguments {@link CSharpTypeName} is printing: an F-bounded parameter refers back. */
        final Set<TypeInfo> rawInProgress = new HashSet<>();
        /** The selectors of the switches being printed, innermost first: a char selector's int labels are chars. */
        final Deque<Expression> selectors = new ArrayDeque<>();
        /** The library rules of the calls printed, null included: a call's is asked for more than once. */
        final Map<MethodCall, LibraryMapping.Rule> rules = new IdentityHashMap<>();
        /** The lambdas passed where the delegate's type is fixed, its result a value type ({@link #fixedDelegate}). */
        final Set<MethodInfo> fixedDelegates = new HashSet<>();
        final Set<String> usings = new TreeSet<>();
        Set<Object> privateReachedFromOutside = Set.of();
        CSharpProgram program = CSharpProgram.NONE;
        final Map<ConstructorCall, ParameterizedType>
                created = new IdentityHashMap<>();
        /** The type a generic call's raw result goes into: its type arguments ({@link CSharpExpressionPrinter#converted}). */
        final Map<MethodCall, ParameterizedType> callTargets = new IdentityHashMap<>();
        final Map<TypeInfo, CSharpAnonymous.Hoisted> hoisted = new HashMap<>();
        final Deque<Scope> scopes = new ArrayDeque<>();
        /** The receiver a null-conditional access being printed tests, a?.b: its dereference prints a?. */
        Expression nullConditional;
        /** In an accessor of a property with a backing field: that field, which C# 14 calls {@code field}. */
        FieldInfo fieldKeyword;
        /** A print is in progress in this state ({@link #scoped}). */
        boolean printing;
    }

    /** The slot's value in the print in progress: the innermost {@link #with}'s, else its initial one. */
    @SuppressWarnings("unchecked") // with() puts a V
    static <V> V get(Slot<V> slot) {
        return (V) STATE.get().slots.getOrDefault(slot, slot.initial());
    }

    /** {@code print}, during which the slot has {@code value}. */
    static <V, T> T with(Slot<V> slot, V value, Supplier<T> print) {
        Map<Slot<?>, Object> slots = STATE.get().slots;
        V outer = get(slot);
        slots.put(slot, value);
        try {
            return print.get();
        } finally {
            slots.put(slot, outer);
        }
    }

    /** Print {@code backing} as C#'s {@code field} (in its property's accessors); null: none. Returns the previous. */
    static FieldInfo fieldKeyword(FieldInfo backing) {
        State state = STATE.get();
        FieldInfo previous = state.fieldKeyword;
        state.fieldKeyword = backing;
        return previous;
    }

    static boolean isFieldKeyword(FieldInfo field) {
        return field != null && field.equals(STATE.get().fieldKeyword);
    }

    /** Print the next dereference of {@code receiver} as C#'s null-conditional one, {@code a?.b}; null: none. */
    static Expression nullConditional(Expression receiver) {
        State state = STATE.get();
        Expression previous = state.nullConditional;
        state.nullConditional = receiver;
        return previous;
    }

    /** True once, for the receiver {@link #nullConditional} named: the dereference that prints {@code a?.}. */
    static boolean takeNullConditional(Expression e) {
        State state = STATE.get();
        if (state.nullConditional == null || !state.nullConditional.equals(e) && !sameWritten(state.nullConditional, e)) {
            return false;
        }
        state.nullConditional = null;
        return true;
    }

    /*
     The two copies of a?.b's a, which a front end lowered to a == null ? null : a.b: a call with a lambda argument is
     not equal to its copy (each has its own lambda), but both are the same source text.
     */
    private static Expression withoutCasts(Expression e) {
        Expression x = CSharpExpressionPrinter.unwrap(e);
        while (x instanceof io.codelaser.maddi.cst.api.expression.Cast c) x = CSharpExpressionPrinter.unwrap(c.expression());
        return x;
    }

    private static boolean sameWritten(Expression a0, Expression b0) {
        // one copy may carry a conversion the other has not (a generic call's T, cast to string)
        Expression a = withoutCasts(a0);
        Expression b = withoutCasts(b0);
        if (a.equals(b)) return true;
        if (a.getClass() != b.getClass() || a.source() == null || b.source() == null) return false;
        var sa = a.source();
        var sb = b.source();
        return !sa.isNoSource() && !sb.isNoSource() && sa.beginLine() > 0 && sa.beginLine() == sb.beginLine()
               && sa.beginPos() == sb.beginPos() && sa.endLine() == sb.endLine() && sa.endPos() == sb.endPos();
    }

    /**
     * A block's locals: the Java name to the C# name, and the names it declares at its own level, later ones too;
     * the Java name to the local's nullability, as the analysis has it ({@link CSharpNullability}); every C# name it
     * declared, also those a later declaration of the same Java name replaced in {@code names} ({@code v}, {@code v2},
     * then {@code v} again: three arms of a switch expression, MessagePack's ObjectParser); and every C# name its nested
     * scopes declared, which C# does not let it declare after them either ({@code for (int i2 …)}, then {@code int i2}
     * at the block's level: CS0136, MessagePack's BufferConstraintsGenerator).
     */
    private record Scope(Map<String, String> names, Set<String> pending,
                         Map<String, NullableState> states, Set<String> declared, Set<String> inner) {
    }

    /*
     The state of the print in progress on this thread; a state that is not 'printing' is the one outside any print,
     which nothing prints in: a printer's entry point called there opens a print of its own (printing(), scoped).
     */
    private static final ThreadLocal<State> STATE = ThreadLocal.withInitial(State::new);

    private CSharpContext() {
    }

    /** Whether a print is in progress on this thread: a file's, or one a printer's entry point opened. */
    static boolean printing() {
        return STATE.get().printing;
    }

    /**
     * {@code print} as one print of its own, under {@code program}: a fresh state (no locals, types, messages or usings
     * of an earlier print), which ends with it; the state of a print in progress, if any, is back afterwards. Every
     * printer's entry point that is called outside a print opens one, so that one print's names do not leak into the
     * next ({@code sum2} for a parameter {@code sum}, because a statement printed earlier declared a local {@code sum}).
     */
    static <T> T scoped(CSharpProgram program, Supplier<T> print) {
        State previous = STATE.get();
        State state = new State();
        state.program = program;
        state.printing = true;
        STATE.set(state);
        try {
            return print.get();
        } finally {
            STATE.set(previous);
        }
    }

    static void hoisted(CSharpAnonymous.Hoisted hoisted) {
        STATE.get().hoisted.put(hoisted.type(), hoisted);
    }

    /** The hoisted form of an anonymous class; null when it is not hoisted (yet). */
    static CSharpAnonymous.Hoisted hoisted(TypeInfo anonymous) {
        return STATE.get().hoisted.get(anonymous);
    }

    /** The type being printed is a hoisted anonymous class that uses its enclosing instance: its {@code outer}. */
    static CSharpAnonymous.Hoisted hoistedWithOuter() {
        TypeInfo current = currentType();
        CSharpAnonymous.Hoisted h = current == null ? null : STATE.get().hoisted.get(current);
        return h != null && h.outer() ? h : null;
    }

    /** The per-type answers of the program ({@link CSharpProgram.Memo}); the file's own without one. */
    static CSharpProgram.Memo memo() {
        State state = STATE.get();
        return state.program == CSharpProgram.NONE ? state.memo : state.program.memo();
    }

    /**
     * The lambda of {@code method} is passed to a parameter whose type has no type parameter, {@code Function<Query,
     * Integer>}, C#'s {@code Func<Query, int>}: no inference makes its result {@code int?}, and a boxed result is
     * unboxed into it.
     */
    static void fixedDelegate(MethodInfo lambda) {
        STATE.get().fixedDelegates.add(lambda);
    }

    static boolean isFixedDelegate(MethodInfo lambda) {
        return STATE.get().fixedDelegates.contains(lambda);
    }

    /** The library mappings' rule for {@code call}, of a library's method; null when they have none. */
    static LibraryMapping.Rule rule(MethodCall call) {
        Map<MethodCall, LibraryMapping.Rule> rules = STATE.get().rules;
        if (rules.containsKey(call)) return rules.get(call);
        LibraryMapping.Rule rule = libraries().call(call.methodInfo(), call);
        rules.put(call, rule);
        return rule;
    }

    static List<TypeInfo> innerInProgress() {
        return STATE.get().innerInProgress;
    }

    static Set<TypeInfo> innerProvisional() {
        return STATE.get().innerProvisional;
    }

    static Set<TypeInfo> wildcardInProgress() {
        return STATE.get().wildcardInProgress;
    }

    static Set<TypeInfo> rawInProgress() {
        return STATE.get().rawInProgress;
    }

    static Deque<Expression> selectors() {
        return STATE.get().selectors;
    }

    static void program(CSharpProgram program) {
        STATE.get().program = program;
    }

    /** The whole program's facts, {@link CSharpProgram#NONE} when the printer was given none. */
    static CSharpProgram program() {
        return STATE.get().program;
    }

    /** The library mappings of the translation: the program's. */
    static CSharpLibraries libraries() {
        return STATE.get().program.libraries();
    }

    static void pushType(TypeInfo typeInfo) {
        STATE.get().base.pushType(typeInfo);
    }

    static void popType() {
        STATE.get().base.popType();
    }

    /** The type whose companion class is being printed ({@link CSharpNames#hasCompanion}); null when none. */
    static TypeInfo companion() {
        return STATE.get().companion;
    }

    static void companion(TypeInfo typeInfo) {
        STATE.get().companion = typeInfo;
    }

    static TypeInfo currentType() {
        return STATE.get().base.currentType();
    }

    /**
     * The code being printed was written in C# (maddi#239): what it says, it says in C#'s terms, so the printer does
     * not reproduce Java's semantics in it (string conversion, == of references). Java's code, translated, is false.
     */
    static boolean csharpSource() {
        TypeInfo t = currentType();
        return t != null && t.compilationUnit() != null
               && t.compilationUnit().language() == io.codelaser.maddi.cst.api.element.CompilationUnit.Language.CSHARP;
    }

    static void pushMethod(MethodInfo methodInfo) {
        STATE.get().base.pushMethod(methodInfo);
    }

    static void popMethod() {
        STATE.get().base.popMethod();
    }

    static MethodInfo currentMethod() {
        return STATE.get().base.currentMethod();
    }

    /** The type a creation is printed with, its diamond resolved: what its arguments' diamonds are inferred from. */
    static void created(ConstructorCall cc,
                        ParameterizedType type) {
        STATE.get().created.put(cc, type);
    }

    static ParameterizedType created(ConstructorCall cc) {
        return STATE.get().created.get(cc);
    }

    /** The type a generic call's raw result goes into ({@link CSharpExpressionPrinter#converted}). */
    static void callTarget(MethodCall mc, ParameterizedType target) {
        STATE.get().callTargets.put(mc, target);
    }

    static ParameterizedType callTarget(MethodCall mc) {
        return STATE.get().callTargets.get(mc);
    }

    /**
     * Whether C# can name {@code tp} where the printer is: a type parameter of a method being printed (not erased), or
     * of the current type or one it is nested in, or of one of their supertypes, short of a hoisted type and of a
     * companion class's static members.
     */
    static boolean inScope(TypeParameter tp) {
        State state = STATE.get();
        var owner = tp.getOwner();
        if (owner == null) return false;
        if (owner.isRight()) {
            MethodInfo m = owner.getRight();
            return state.base.methods().stream().anyMatch(m::equals) && !m.isConstructor() && !state.program.erasedGeneric(m);
        }
        TypeInfo t = owner.getLeft();
        for (TypeInfo at = currentType(); at != null; at = CSharpNames.hoisted(at) ? null : CstQueries.enclosing(at)) {
            if (at.equals(state.companion)) return false; // the companion class is not generic
            // a supertype's, as an inherited field's type has it: the subclass passes its own, of the same name, on
            if (at.equals(t) || CSharpNames.inherits(at, t)) return true;
        }
        return capturedName(tp) != null;
    }

    /**
     * The name of the type parameter a method being printed captures for {@code tp}: {@code TK} for the {@code K} of
     * an {@code Unpacker<?> u} the method prints as {@code Unpacker<TK> u} ({@link CSharpWildcards#captured}), which
     * Java's capture of the wildcard is. Null when {@code tp} is the current type's own, or no single captured
     * parameter of its type has a wildcard there.
     */
    static String capturedName(TypeParameter tp) {
        if (tp.getOwner() == null || !tp.getOwner().isLeft()) return null;
        TypeInfo generic = tp.getOwner().getLeft();
        for (TypeInfo at = currentType(); at != null; at = CstQueries.enclosing(at)) {
            if (at.equals(generic) || CSharpNames.inherits(at, generic)) return null;
        }
        String found = null;
        for (MethodInfo m : STATE.get().base.methods()) {
            for (ParameterInfo p : m.parameters()) {
                ParameterizedType pt = p.parameterizedType();
                int k = tp.getIndex();
                if (!generic.equals(pt.typeInfo()) || pt.arrays() != 0 || pt.parameters().size() <= k
                    || pt.parameters().get(k).wildcard() == null || !CSharpWildcards.capturedParameter(m, p.index())) {
                    continue;
                }
                List<String> names = CSharpWildcards.captured(m, null).names().get(p.index());
                int wildcard = (int) pt.parameters().subList(0, k).stream().filter(a -> a.wildcard() != null).count();
                if (names == null || wildcard >= names.size()) continue;
                if (found != null && !found.equals(names.get(wildcard))) return null;
                found = names.get(wildcard);
            }
        }
        return found;
    }

    /**
     * The type of {@code e} as C# has it where it reads a captured parameter ({@link #capturedName}): its wildcards
     * the generic type's own type parameters, which print as the capture's names. Null for any other expression.
     */
    static ParameterizedType capturedType(Expression e) {
        if (!(e instanceof VariableExpression ve) || !(ve.variable() instanceof ParameterInfo p)) return null;
        MethodInfo m = p.methodInfo();
        ParameterizedType pt = p.parameterizedType();
        if (pt.typeInfo() == null || pt.arrays() != 0 || STATE.get().base.methods().stream().noneMatch(m::equals)
            || !CSharpWildcards.capturedParameter(m, p.index())
            || CSharpWildcards.captured(m, null).names().get(p.index()) == null) {
            return null;
        }
        List<ParameterizedType> arguments = new ArrayList<>();
        for (int k = 0; k < pt.parameters().size(); k++) {
            ParameterizedType a = pt.parameters().get(k);
            if (a.wildcard() == null) {
                arguments.add(a);
            } else {
                TypeParameter own = pt.typeInfo().typeParameters().get(k);
                if (!pt.typeInfo().equals(own.getOwner().isLeft() ? own.getOwner().getLeft() : null)
                    || capturedName(own) == null) {
                    return null;
                }
                arguments.add(own.asParameterizedType());
            }
        }
        return pt.withParameters(arguments);
    }

    /**
     * The type parameters of the enclosing methods that C# prints erased ({@link CSharpProgram#erasedGeneric}), and
     * of a generic constructor: C# has none.
     */
    static List<TypeParameter> erasedTypeParameters() {
        State state = STATE.get();
        List<TypeParameter> erased = List.of();
        for (MethodInfo m : state.base.methods()) {
            if (!m.typeParameters().isEmpty() && (m.isConstructor() || state.program.erasedGeneric(m))) {
                if (erased.isEmpty()) erased = new ArrayList<>();
                erased.addAll(m.typeParameters());
            }
        }
        return erased;
    }

    /** A {@code using} directive the printed code needs: a BCL namespace a mapped type lives in. */
    static void using(String namespace) {
        STATE.get().usings.add(namespace);
    }

    /** {@code question}, which prints type names to compare them: what they need, a {@code using}, is not kept. */
    static <T> T asking(Supplier<T> question) {
        Set<String> usings = Set.copyOf(usings());
        Set<TypeInfo> referenced = Set.copyOf(referenced());
        try {
            return question.get();
        } finally {
            usings().retainAll(usings);
            referenced().retainAll(referenced);
        }
    }

    static Set<String> usings() {
        return STATE.get().usings;
    }

    /** The private declarations of the file that code outside their owner reaches: see {@link CSharpAccess}. */
    static void privateReachedFromOutside(Set<Object> reached) {
        STATE.get().privateReachedFromOutside = reached;
    }

    static boolean reachedFromOutside(Object info) {
        return STATE.get().privateReachedFromOutside.contains(info);
    }

    /** A new scope, which declares {@code pending} at its own level (see {@link CSharpLocals}). */
    static void enterScope(Set<String> pending) {
        STATE.get().scopes.push(new Scope(new HashMap<>(), pending, new HashMap<>(), new HashSet<>(), new HashSet<>()));
    }

    static void exitScope() {
        Deque<Scope> scopes = STATE.get().scopes;
        Scope closed = scopes.pop();
        Scope enclosing = scopes.peek();
        if (enclosing != null) {
            enclosing.inner.addAll(closed.declared);
            enclosing.inner.addAll(closed.inner);
        }
    }

    /**
     * Declares a local, a parameter or a pattern variable in the current scope: its C# name, escaped. The Java name,
     * unless C# would see a clash: with a name of an enclosing scope (declared already, or later at that scope's own
     * level), or with a name declared already in this scope. Then {@code name2}, {@code name3}, ….
     */
    static String declare(String javaName) {
        Deque<Scope> scopes = STATE.get().scopes;
        if (scopes.isEmpty()) enterScope(Set.of());
        Scope current = scopes.peek();
        // Java's unnamed variable, ":" in the CST (LocalVariableImpl.UNNAMED): C#'s '_' (maddi#237)
        String base = ":".equals(javaName) || javaName.isEmpty() ? "_" : javaName;
        String candidate = base;
        for (int i = 2; taken(candidate, current, scopes); i++) candidate = base + i;
        current.names.put(javaName, candidate);
        current.declared.add(candidate);
        return CSharpNames.name(candidate);
    }

    private static boolean taken(String candidate, Scope current, Deque<Scope> scopes) {
        for (Scope scope : scopes) {
            if (scope.names.containsValue(candidate) || scope.declared.contains(candidate)) return true;
            if (scope != current && scope.pending.contains(candidate)) return true;
            if (scope == current && scope.inner.contains(candidate)) return true;
        }
        return methodNamed(currentType(), candidate, new HashSet<>());
    }

    /**
     * A method of the type, a supertype's too, whose C# name is {@code name}: a local of that name would hide it, and a
     * call {@code result()} in its scope is the local's (CS0149). Methods are PascalCase; one keeps its Java name where
     * a nested type takes the PascalCase one (GuardrailResult's {@code result()} beside its {@code Result} enum).
     */
    private static boolean methodNamed(TypeInfo t, String name, Set<TypeInfo> seen) {
        if (t == null || !seen.add(t) || !CSharpNames.translated(t)) return false;
        for (MethodInfo m : t.methods()) {
            // a method C# prints as one, not a property (a record's accessor, a getter)
            if (!m.isConstructor() && m.name().equals(name) && !CstQueries.isRecordAccessor(m)
                && program().accessorOf(m) == null && program().propertyRead(m) == null
                && name.equals(CSharpNames.method(m))) {
                return true;
            }
        }
        if (t.parentClass() != null && methodNamed(t.parentClass().typeInfo(), name, seen)) return true;
        for (var i : t.interfacesImplemented()) {
            if (methodNamed(i.typeInfo(), name, seen)) return true;
        }
        return false;
    }

    /** The C# name of a use of the local {@code javaName}: what its innermost declaration was called. */
    static String local(String javaName) {
        for (Scope scope : STATE.get().scopes) {
            String name = scope.names.get(javaName);
            if (name != null) return CSharpNames.name(name);
        }
        return CSharpNames.name(javaName);
    }

    /** The nullability of the local {@code javaName} just declared, for its uses. */
    static void localState(String javaName, NullableState state) {
        Deque<Scope> scopes = STATE.get().scopes;
        if (scopes.isEmpty()) enterScope(Set.of());
        scopes.peek().states.put(javaName, state);
    }

    /** The nullability of the innermost declaration of the local {@code javaName}; UNSPECIFIED when not known. */
    static NullableState localState(String javaName) {
        for (Scope scope : STATE.get().scopes) {
            if (scope.names.containsKey(javaName)) {
                return scope.states.getOrDefault(javaName, NullableState.UNSPECIFIED);
            }
        }
        return NullableState.UNSPECIFIED;
    }

    static void pushStatement(Statement statement) {
        STATE.get().base.pushStatement(statement);
    }

    static void popStatement() {
        STATE.get().base.popStatement();
    }

    static void pushCall(Expression call) {
        STATE.get().base.pushCall(call);
    }

    static void popCall() {
        STATE.get().base.popCall();
    }

    /** The innermost call or field access being printed; null when none. */
    static Expression currentCall() {
        return STATE.get().base.currentCall();
    }

    /** The call around the innermost one: {@code share(…)} while printing its argument {@code new Bridge<>(…)}. */
    static Expression enclosingCall() {
        return STATE.get().base.enclosingCall();
    }

    /** A type the printed code names by its simple name: it must be in scope, through a {@code using}. */
    static void referenced(TypeInfo typeInfo) {
        STATE.get().base.referenced(typeInfo);
    }

    static Set<TypeInfo> referenced() {
        return STATE.get().base.referenced();
    }

    /** The shared part of the state: see {@link TranslationState}. */
    static TranslationState<CSharpPrintCode> state() {
        return STATE.get().base;
    }

    /** Records a message about {@code subject}, an element of the type being printed. */
    static void message(CSharpPrintCode code, Element subject, String detail) {
        STATE.get().base.message(code, subject, detail);
    }

    /** The messages recorded since the last reset. */
    static List<PrintMessage<CSharpPrintCode>> messages() {
        return STATE.get().base.messages();
    }

    /** An element in a message: its Java text, on one line, shortened. */
    static String describe(Element e) {
        return TranslationState.describe(e);
    }
}
