/*
 * Copyright 2020-2026, CodeLaser BV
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
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.expression.Assignment;
import io.codelaser.maddi.cst.api.expression.BinaryOperator;
import io.codelaser.maddi.cst.api.expression.Cast;
import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.InlineConditional;
import io.codelaser.maddi.cst.api.expression.Lambda;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.expression.NullConstant;
import io.codelaser.maddi.cst.api.expression.UnaryOperator;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.FieldInfo;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.ParameterInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.statement.Block;
import io.codelaser.maddi.cst.api.statement.BreakOrContinueStatement;
import io.codelaser.maddi.cst.api.statement.ExplicitConstructorInvocation;
import io.codelaser.maddi.cst.api.statement.IfElseStatement;
import io.codelaser.maddi.cst.api.statement.LocalVariableCreation;
import io.codelaser.maddi.cst.api.statement.ReturnStatement;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.statement.ThrowStatement;
import io.codelaser.maddi.cst.api.type.NullableState;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.api.variable.FieldReference;
import io.codelaser.maddi.cst.api.variable.LocalVariable;
import io.codelaser.maddi.cst.api.variable.Variable;
import io.codelaser.maddi.cst.print.translate.CstQueries;

/**
 * Where null reaches a value of a type that is a reference in Java and a value type in C#: an enum C# declares as an
 * enum, a struct the mapping makes of a JDK type ({@code Map.Entry}'s {@code KeyValuePair}), where the policy does not
 * already make every use of it {@code X?} ({@link CSharpTypeName#valueReference}). Such a variable (a local, a
 * parameter, a field) or a method's result is {@code X?} only where a null may reach it, as sharpen's translation of
 * iText has it ({@code UnicodeScript? firstScript = null}); everywhere else it is the value type, and a value that may
 * be null is cast to it where the value type is expected ({@code (X) v}), which throws where Java's would, on its use.
 * <p>
 * A null reaches what it is assigned to, passed to, or returned from, and, over the program's code, what that is
 * assigned to in turn: the variables of an assignment, the parameters of a call of a method of the program, the
 * results of the methods; an override's parameters and result are its family's. A variable that is compared with null
 * is one too, whatever reaches it: the code expects a null there (a field Java leaves null, a property a map may not
 * have). A nullability analysis's verdicts ({@link CSharpFacts}) are more such starting points. A generic method's
 * result whose type argument is such a value type ({@code this.<OverflowPropertyValue>getProperty(…)}) is called with
 * {@code X?} as its type argument where it goes into such a variable.
 * <p>
 * A read that the code has just compared with null is not one that brings a null: the non-null side of a
 * {@code ?:}, an {@code if}, a {@code &&} or a {@code ||} on {@code v != null} or {@code v == null}, the statements
 * after an {@code if (v == null) return …;} (where neither reassigns {@code v}). Its variable is still {@code X?},
 * and the read cast where an {@code X} is expected.
 * <p>
 * Locals are keyed by their object, as the CST has one per declaration.
 */
final class CSharpValueNulls {

    /** A local variable, by its object. */
    private record Local(LocalVariable variable) {
        @Override
        public boolean equals(Object o) {
            return o instanceof Local l && l.variable == variable;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(variable);
        }
    }

    /** A call of a generic method whose result is its type parameter: nullable when its type argument is. */
    private record Call(MethodCall call) {
        @Override
        public boolean equals(Object o) {
            return o instanceof Call c && c.call == call;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(call);
        }
    }

    static final CSharpValueNulls NONE = new CSharpValueNulls(Set.of());

    private final Set<Object> nullable;

    private CSharpValueNulls(Set<Object> nullable) {
        this.nullable = nullable;
    }

    /** The program's, computed once. */
    static CSharpValueNulls current() {
        CSharpProgram program = CSharpContext.program();
        if (program == CSharpProgram.NONE) return NONE;
        CSharpProgram.Memo memo = CSharpContext.memo();
        CSharpValueNulls known = memo.valueNulls;
        if (known == null) {
            synchronized (memo) {
                known = memo.valueNulls;
                if (known == null) {
                    known = compute(program, false);
                    memo.valueNulls = known;
                }
            }
        }
        return known;
    }

    /**
     * A type that Java has as a reference and C# as a value type that is not nullable as it is used: a C# enum of
     * the program or of a library, a struct the mapping makes of a library type.
     */
    static boolean candidate(ParameterizedType pt) {
        if (pt == null || pt.arrays() != 0 || pt.isTypeParameter() || pt.typeInfo() == null
            || pt.isPrimitiveExcludingVoid() || pt.isBoxedExcludingVoid() || pt.isVoid()) {
            return false;
        }
        if (CSharpTypeName.valueReference(pt)) return false;
        TypeInfo t = pt.typeInfo();
        if (CSharpContext.program().struct(t)) return false;
        if (t.typeNature().isEnum()) {
            return CSharpNames.translated(t) ? CSharpNames.simpleEnum(t) : CSharpContext.libraries().type(t) != null;
        }
        if (CSharpNames.translated(t)) return false;
        LibraryMapping.TypeMapping bcl = CSharpContext.libraries().type(t);
        return bcl != null && !bcl.ofArgument() && CSharpTypeName.valueTypeName(bcl.name());
    }

    // ---------------------------------------------------------------- the questions of the printer

    static boolean nullable(FieldInfo field) {
        return current().nullable.contains(field);
    }

    static boolean nullable(ParameterInfo parameter) {
        return current().nullable.contains(parameter);
    }

    /** The method's result. */
    static boolean nullable(MethodInfo method) {
        return current().nullable.contains(method);
    }

    static boolean nullable(LocalVariable local) {
        return current().nullable.contains(new Local(local));
    }

    static boolean nullable(Variable variable) {
        Object key = key(variable);
        return key != null && current().nullable.contains(key);
    }

    /** The call's type argument is {@code X?}: its result goes into a variable that a null may reach. */
    static boolean nullableTypeArgument(MethodCall call) {
        return current().nullable.contains(new Call(call));
    }

    /** {@code type}, the printed type of a declaration of {@code pt}, as {@code type?} when a null reaches it. */
    static String declared(boolean nullable, ParameterizedType pt, String type) {
        return nullable && !type.endsWith("?") && candidate(pt) ? type + "?" : type;
    }

    /** {@code target}, marked NULLABLE when the variable it is the type of is reached by a null. */
    static ParameterizedType target(ParameterizedType target, boolean nullable) {
        return target != null && nullable && candidate(target) ? target.withNullable(NullableState.NULLABLE) : target;
    }

    /** A value that may be null, of the variable, method or call it reads ({@link #nullable}). */
    static boolean read(Expression e) {
        Expression inner = CSharpExpressionPrinter.unwrap(e);
        CSharpValueNulls current = current();
        if (current.nullable.isEmpty()) return false;
        Object key = source(inner);
        return key != null && current.nullable.contains(key);
    }

    private static boolean reference(ParameterizedType pt) {
        return pt != null && !pt.isVoid() && !pt.isPrimitiveExcludingVoid() && !pt.isBoxedExcludingVoid() && !candidate(pt);
    }

    /**
     * A map's key that a null may reach, over the program's code: Java's maps look a null up, and do not find it,
     * where a {@code Dictionary} throws.
     */
    static boolean mayBeNullKey(Expression e) {
        Expression inner = CSharpExpressionPrinter.unwrap(e);
        CSharpProgram program = CSharpContext.program();
        if (program == CSharpProgram.NONE || !reference(inner.parameterizedType())) return false;
        CSharpProgram.Memo memo = CSharpContext.memo();
        CSharpValueNulls known = memo.referenceNulls;
        if (known == null) {
            known = compute(program, true);
            memo.referenceNulls = known;
        }
        Object key = source(inner);
        return key != null && known.nullable.contains(key);
    }

    /** A value that may be null where its value type is expected, not nullable there: cast to it. */
    static boolean unboxes(Expression value, ParameterizedType target) {
        return target != null && target.nullable() != NullableState.NULLABLE && candidate(target) && read(value);
    }

    // ---------------------------------------------------------------- the analysis

    private static Object key(Variable v) {
        return switch (v) {
            case LocalVariable lv -> new Local(lv);
            case FieldReference fr -> fr.fieldInfo();
            case ParameterInfo pi -> pi;
            case null, default -> null;
        };
    }

    /** What a read of {@code e} is the value of: a variable, a program method's result, a generic call. */
    private static Object source(Expression e) {
        return switch (e) {
            case VariableExpression ve -> key(ve.variable());
            case MethodCall mc when typeParameterResult(mc) -> new Call(mc);
            case MethodCall mc when CSharpNames.translated(mc.methodInfo().typeInfo()) -> mc.methodInfo();
            default -> null;
        };
    }

    private static boolean typeParameterResult(MethodCall mc) {
        ParameterizedType r = mc.methodInfo().returnType();
        return r != null && r.isTypeParameter() && r.arrays() == 0 && r.typeParameter().isMethodTypeParameter()
               && candidate(mc.parameterizedType());
    }

    private static final class Graph {
        /** The references of a map's keys, rather than the value types C# makes of references. */
        final boolean references;
        final Map<Object, List<Object>> edges = new HashMap<>();
        final Set<Object> seeds = new HashSet<>();
        /** A method's result and parameters that override a library's: its signature, never X?. */
        final Set<Object> pinned = new HashSet<>();
        final CSharpFacts facts = CSharpContext.program().facts();
        /** The reads the code has compared with null just before: not null there. */
        final Set<VariableExpression> guarded = Collections.newSetFromMap(new IdentityHashMap<>());

        Graph(boolean references) {
            this.references = references;
        }

        private boolean wanted(ParameterizedType pt) {
            return references ? reference(pt) : candidate(pt);
        }

        void edge(Object from, Object to) {
            if (from != null && to != null && !from.equals(to)) {
                edges.computeIfAbsent(from, k -> new ArrayList<>()).add(to);
            }
        }

        /** {@code value} flows into {@code target}, whose type is {@code type}. */
        void flow(Expression value, Object target, ParameterizedType type) {
            if (value == null || target == null || !wanted(type)) return;
            Expression e = CSharpExpressionPrinter.unwrap(value);
            switch (e) {
                case NullConstant nc -> seeds.add(target);
                case InlineConditional ic -> {
                    flow(ic.ifTrue(), target, type);
                    flow(ic.ifFalse(), target, type);
                }
                case Cast c -> flow(c.expression(), target, type);
                case Assignment a -> {
                    Object assigned = key(a.variableTarget());
                    if (assigned != null) edge(assigned, target);
                    else flow(a.value(), target, type);
                }
                case MethodCall mc when typeParameterResult(mc) -> edge(target, new Call(mc)); // X? as its argument
                case VariableExpression ve when guarded.contains(ve) -> {
                    // compared with null just before: not null here
                }
                default -> edge(source(e), target);
            }
        }

        void compared(Expression e) {
            Object key = source(CSharpExpressionPrinter.unwrap(e));
            if (key == null || key instanceof Call) return;
            ParameterizedType type = CSharpExpressionPrinter.unwrap(e).parameterizedType();
            if (wanted(type)) seeds.add(key);
        }

        void arguments(MethodInfo method, List<Expression> arguments) {
            if (method == null || !CSharpNames.translated(method.typeInfo())) return;
            List<ParameterInfo> parameters = method.parameters();
            for (int i = 0; i < Math.min(parameters.size(), arguments.size()); i++) {
                ParameterInfo p = parameters.get(i);
                if (p.isVarArgs()) break;
                flow(arguments.get(i), p, p.parameterizedType());
            }
        }

        void code(Element element, MethodInfo method) {
            guards(element);
            element.visit((Element e) -> {
                switch (e) {
                    case Lambda lambda -> {
                        if (lambda.methodBody() != null) code(lambda.methodBody(), lambda.methodInfo());
                        return false;
                    }
                    case LocalVariableCreation lvc -> lvc.localVariableStream().forEach(lv -> {
                        if (!wanted(lv.parameterizedType())) return;
                        // var entry = map.FloorEntry(k): the JavaEntry? it is, which a null reaches as it is
                        if (!lvc.isVar() && CSharpStatementPrinter.implicitlyTyped(lvc)) {
                            pinned.add(new Local(lv));
                            return;
                        }
                        flow(lv.assignmentExpression(), new Local(lv), lv.parameterizedType());
                        if (method != null && facts.nullable(method, lvc, lv) == NullableState.NULLABLE) {
                            seeds.add(new Local(lv));
                        }
                    });
                    case Assignment a when a.assignmentOperator() == null -> {
                        Object target = key(a.variableTarget());
                        if (target != null) flow(a.value(), target, a.variableTarget().parameterizedType());
                    }
                    case MethodCall mc -> arguments(mc.methodInfo(), mc.parameterExpressions());
                    case ConstructorCall cc -> arguments(cc.constructor(), cc.parameterExpressions());
                    case ExplicitConstructorInvocation eci -> arguments(eci.methodInfo(), eci.parameterExpressions());
                    case ReturnStatement rs when method != null && !rs.hasNoValue() ->
                            flow(rs.expression(), method, method.returnType());
                    case BinaryOperator bo when equality(bo) -> {
                        if (CSharpExpressionPrinter.unwrap(bo.lhs()) instanceof NullConstant) compared(bo.rhs());
                        if (CSharpExpressionPrinter.unwrap(bo.rhs()) instanceof NullConstant) compared(bo.lhs());
                    }
                    default -> {
                    }
                }
                return true;
            });
        }

        void declarations(TypeInfo t) {
            for (FieldInfo f : t.fields()) {
                if (!wanted(f.type())) continue;
                if (f.initializer() != null && !f.initializer().isEmpty()) flow(f.initializer(), f, f.type());
                if (facts.nullable(f) == NullableState.NULLABLE) seeds.add(f);
            }
            List<MethodInfo> methods = new ArrayList<>(t.constructors());
            methods.addAll(t.methods());
            for (MethodInfo m : methods) {
                for (ParameterInfo p : m.parameters()) {
                    if (wanted(p.parameterizedType()) && facts.nullable(p) == NullableState.NULLABLE) seeds.add(p);
                }
                if (!m.isConstructor() && wanted(m.returnType()) && facts.nullable(m) == NullableState.NULLABLE) {
                    seeds.add(m);
                }
                // an override's signature is its family's: both ways; a library's it keeps
                for (MethodInfo o : m.overrides()) {
                    if (!CSharpNames.translated(o.typeInfo())) {
                        pinned.add(m);
                        pinned.addAll(m.parameters());
                        continue;
                    }
                    // contains(BigInteger) of AbstractValueRange<BigInteger>'s contains(T): C#'s override is of the
                    // type argument itself, never its X?
                    if (!m.isConstructor() && !wanted(o.returnType())) pinned.add(m);
                    edge(m, o);
                    edge(o, m);
                    for (int i = 0; i < Math.min(m.parameters().size(), o.parameters().size()); i++) {
                        if (!wanted(o.parameters().get(i).parameterizedType())) pinned.add(m.parameters().get(i));
                        edge(m.parameters().get(i), o.parameters().get(i));
                        edge(o.parameters().get(i), m.parameters().get(i));
                    }
                }
            }
            for (Element code : CstQueries.code(t)) {
                MethodInfo owner = code instanceof io.codelaser.maddi.cst.api.statement.Block b ? ownerOf(t, b) : null;
                code(code, owner);
            }
        }

        private static MethodInfo ownerOf(TypeInfo t, io.codelaser.maddi.cst.api.statement.Block body) {
            for (MethodInfo m : t.constructors()) if (m.methodBody() == body) return m;
            for (MethodInfo m : t.methods()) if (m.methodBody() == body) return m;
            return null;
        }

        // ---------------------------------------------------------------- reads compared with null just before

        /** The variables, by {@link #guardKey}, that are not null where {@code condition} is {@code value}. */
        private static Set<Object> nonNull(Expression condition, boolean value) {
            Expression c = CSharpExpressionPrinter.unwrap(condition);
            Set<Object> keys = new HashSet<>();
            switch (c) {
                case UnaryOperator uo when "!".equals(uo.operator().name()) -> keys.addAll(nonNull(uo.expression(), !value));
                case BinaryOperator bo -> {
                    String op = bo.operator().name();
                    if ("&&".equals(op) && value || "||".equals(op) && !value) {
                        keys.addAll(nonNull(bo.lhs(), value));
                        keys.addAll(nonNull(bo.rhs(), value));
                    } else if ("!=".equals(op) && value || "==".equals(op) && !value) {
                        Expression l = CSharpExpressionPrinter.unwrap(bo.lhs());
                        Expression r = CSharpExpressionPrinter.unwrap(bo.rhs());
                        Expression other = l instanceof NullConstant ? r : r instanceof NullConstant ? l : null;
                        if (other instanceof VariableExpression ve) {
                            Object key = guardKey(ve.variable());
                            if (key != null) keys.add(key);
                        }
                    }
                }
                default -> {
                }
            }
            return keys;
        }

        /** A local, a parameter, or a field of one of them or of this: {@code range.script}. */
        private static Object guardKey(Variable v) {
            if (v instanceof FieldReference fr) {
                Expression scope = fr.scope() == null ? null : CSharpExpressionPrinter.unwrap(fr.scope());
                if (CstQueries.onThis(fr)) return List.of(fr.fieldInfo());
                if (scope instanceof VariableExpression sv && !(sv.variable() instanceof FieldReference)) {
                    Object s = key(sv.variable());
                    return s == null ? null : List.of(fr.fieldInfo(), s);
                }
                return null;
            }
            return key(v);
        }

        /** Marks the reads of {@code keys} in {@code regions}, of those that none of the regions assigns. */
        private void mark(Set<Object> keys, List<? extends Element> regions) {
            if (keys.isEmpty()) return;
            Set<Object> live = new HashSet<>(keys);
            for (Element region : regions) {
                region.visit((Element e) -> {
                    if (e instanceof Assignment a) live.remove(guardKey(a.variableTarget()));
                    return true;
                });
            }
            if (live.isEmpty()) return;
            for (Element region : regions) {
                region.visit((Element e) -> {
                    if (e instanceof VariableExpression ve && live.contains(guardKey(ve.variable()))) guarded.add(ve);
                    return true;
                });
            }
        }

        private void guards(Element element) {
            element.visit((Element e) -> {
                switch (e) {
                    case IfElseStatement ife -> {
                        mark(nonNull(ife.expression(), true), List.of(ife.block()));
                        if (ife.elseBlock() != null) mark(nonNull(ife.expression(), false), List.of(ife.elseBlock()));
                    }
                    case InlineConditional ic -> {
                        mark(nonNull(ic.condition(), true), List.of(ic.ifTrue()));
                        mark(nonNull(ic.condition(), false), List.of(ic.ifFalse()));
                    }
                    case BinaryOperator bo when "&&".equals(bo.operator().name()) ->
                            mark(nonNull(bo.lhs(), true), List.of(bo.rhs()));
                    case BinaryOperator bo when "||".equals(bo.operator().name()) ->
                            mark(nonNull(bo.lhs(), false), List.of(bo.rhs()));
                    case Block block -> {
                        List<Statement> statements = block.statements();
                        for (int i = 0; i < statements.size(); i++) {
                            // if (v == null) return …; and what follows
                            if (statements.get(i) instanceof IfElseStatement ife
                                && (ife.elseBlock() == null || ife.elseBlock().isEmpty()) && exits(ife.block())) {
                                mark(nonNull(ife.expression(), false), statements.subList(i + 1, statements.size()));
                            }
                        }
                    }
                    default -> {
                    }
                }
                return true;
            });
        }

        private static boolean exits(Block block) {
            List<Statement> statements = block.statements();
            if (statements.isEmpty()) return false;
            Statement last = statements.getLast();
            return last instanceof ReturnStatement || last instanceof ThrowStatement
                   || last instanceof BreakOrContinueStatement;
        }

        Set<Object> closure() {
            Set<Object> reached = new HashSet<>(seeds);
            Deque<Object> todo = new ArrayDeque<>(seeds);
            while (!todo.isEmpty()) {
                for (Object next : edges.getOrDefault(todo.poll(), List.of())) {
                    if (reached.add(next)) todo.add(next);
                }
            }
            return reached;
        }
    }

    private static boolean equality(BinaryOperator bo) {
        String op = bo.operator().name();
        return "==".equals(op) || "!=".equals(op);
    }

    private static CSharpValueNulls compute(CSharpProgram program, boolean references) {
        Graph g = new Graph(references);
        for (TypeInfo primary : program.types()) {
            if (!CSharpNames.translated(primary)) continue;
            for (TypeInfo t : CstQueries.allTypes(primary)) g.declarations(t);
        }
        Set<Object> reached = g.closure();
        if (!references) reached.removeAll(g.pinned);
        return reached.isEmpty() ? NONE : new CSharpValueNulls(Set.copyOf(reached));
    }
}
