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
import java.util.function.Supplier;
import java.util.regex.Pattern;

import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.Lambda;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.expression.MethodReference;
import io.codelaser.maddi.cst.api.expression.TypeExpression;
import io.codelaser.maddi.cst.api.expression.StringConstant;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.output.element.Symbol;
import io.codelaser.maddi.cst.api.statement.Statement;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.impl.output.OutputBuilderImpl;
import io.codelaser.maddi.cst.impl.output.SpaceEnum;
import io.codelaser.maddi.cst.impl.output.SymbolEnum;
import io.codelaser.maddi.cst.impl.output.TextImpl;
import io.codelaser.maddi.cst.print.translate.CstQueries;

/**
 * Renders a {@link CSharpBcl} template. The pieces are printed when the template names them, and only then: printing
 * declares pattern variables, so an argument a template drops must not be printed.
 *
 * @param receiver   {@code $0}, as an atom
 * @param arguments  {@code $1}, {@code $2}, …
 * @param operands   {@code @1}, {@code @2}, …: the arguments as operands
 * @param call       the call, for {@code $1.2} (an argument of an argument); null for a method reference
 * @param returnType {@code {R}}, {@code {R0}}, … and {@code {R0.1}}, a type argument of a type argument
 * @param receiverType {@code {T0}}, …: the type arguments of the receiver's type; {@code {M}} is the call's own type
 *                     arguments, {@code <int>}, or nothing; {@code {B}} is C#'s type of Java's byte, {@code sbyte} or,
 *                     under {@link CSharpProgram.Bytes#UNSIGNED}, {@code byte}
 */
record CSharpTemplate(Supplier<OutputBuilder> receiver, List<Supplier<OutputBuilder>> arguments,
                      List<Supplier<OutputBuilder>> operands, MethodCall call, ParameterizedType returnType,
                      ParameterizedType receiverType, Qualification q) {

    /** The namespaces of the rule being rendered, where a type the template names is ({@link #qualified}). */
    private static final ThreadLocal<List<String>> NAMESPACES = ThreadLocal.withInitial(List::of);

    /** As {@link #render(String)}, of a rule whose types are in {@code namespaces}. */
    OutputBuilder render(String template, List<String> namespaces) {
        List<String> before = NAMESPACES.get();
        NAMESPACES.set(namespaces);
        try {
            return render(template);
        } finally {
            NAMESPACES.set(before);
        }
    }

    /**
     * {@code word}, a type the template names before a dot, in full where a member of the class hides it: Array.Copy
     * with a property Array, Encoding.UTF8 with a property Encoding (CS0176, CS1061). A System type's namespace is
     * System, another's the rule's one namespace besides System and the compatibility library's; else as it is.
     */
    private static String qualified(String word) {
        if (!Character.isUpperCase(word.charAt(0)) || !CSharpTypeName.memberHides(word)) return word;
        if (CSharpProgram.systemTypeName(word)) return "global::System." + word;
        List<String> candidates = NAMESPACES.get().stream()
                .filter(n -> !"System".equals(n) && !CSharpCompat.NAMESPACE.equals(n)).toList();
        return candidates.size() == 1 ? "global::" + candidates.getFirst() + "." + word : word;
    }

    OutputBuilder render(String template) {
        OutputBuilder b = new OutputBuilderImpl();
        StringBuilder literal = new StringBuilder();
        int i = 0;
        while (i < template.length()) {
            char c = template.charAt(i);
            if ((c == '$' || c == '@') && i + 1 < template.length()) {
                char d = template.charAt(i + 1);
                if (c == '$' && d == '#' && i + 2 < template.length() && Character.isDigit(template.charAt(i + 2))) {
                    // $#1: a message template, slf4j's {} holes named after the arguments that fill them
                    int j = i + 2;
                    while (j < template.length() && Character.isDigit(template.charAt(j))) j++;
                    flush(b, literal);
                    b.add(messageTemplate(Integer.parseInt(template.substring(i + 2, j))));
                    i = j;
                    continue;
                }
                if (c == '$' && (d == '*' || d == '+')) {
                    flush(b, literal);
                    b.add(join(d == '*' ? 0 : 1));
                    i += 2;
                    continue;
                }
                if (Character.isDigit(d)) {
                    int j = i + 1;
                    while (j < template.length() && Character.isDigit(template.charAt(j))) j++;
                    int index = Integer.parseInt(template.substring(i + 1, j));
                    flush(b, literal);
                    if (c == '$' && j + 1 < template.length() && template.charAt(j) == '.'
                        && Character.isDigit(template.charAt(j + 1))) {
                        int k = j + 1;
                        while (k < template.length() && Character.isDigit(template.charAt(k))) k++;
                        b.add(inner(index, Integer.parseInt(template.substring(j + 1, k))));
                        i = k;
                        continue;
                    }
                    if (c == '$' && index > 0 && call != null && index <= call.parameterExpressions().size()
                        && j + 1 < template.length() && template.charAt(j) == '.'
                        && Character.isLetter(template.charAt(j + 1))
                        && CSharpContext.takeNullConditional(call.parameterExpressions().get(index - 1))) {
                        // a holder's member, $1.Substring($2), of a?.b's a (maddi#239): a?.Substring(1)
                        b.add(CSharpExpressionPrinter.receiver(call.parameterExpressions().get(index - 1), q))
                                .add(CSharpNullability.NULL_CONDITIONAL_MARK);
                        i = j;
                        continue;
                    }
                    if (c == '$' && index > 0 && call != null && index <= call.parameterExpressions().size()
                        && j + 1 < template.length() && template.charAt(j) == '.'
                        && Character.isLetter(template.charAt(j + 1))
                        && !CSharpExpressionPrinter.templateReceiverAtom(call.parameterExpressions().get(index - 1))) {
                        // $1.ToString(): the argument as a receiver, (weight + 1).ToString(), as $0 is
                        b.add(SymbolEnum.LEFT_PARENTHESIS).add(arguments.get(index - 1).get())
                                .add(SymbolEnum.RIGHT_PARENTHESIS);
                        i = j;
                        continue;
                    }
                    if (c == '$' && index > 0 && call != null && template.startsWith("()", j)) {
                        // $1(): the supplier argument, called; a lambda's body or a constructor reference's creation
                        OutputBuilder supplied = supplied(index);
                        if (supplied != null) {
                            b.add(supplied);
                            i = j + 2;
                            continue;
                        }
                    }
                    if (c == '$' && index > 0 && call != null && index <= call.parameterExpressions().size()
                        && besideOperator(template, i, j)
                        && !CSharpExpressionPrinter.templateReceiverAtom(call.parameterExpressions().get(index - 1))) {
                        // #190: $1 ?? throw … of a conditional, (c ? "here" : default) ?? throw …; unlike @1, which
                        // also unboxes a nullable value type
                        b.add(SymbolEnum.LEFT_PARENTHESIS).add(arguments.get(index - 1).get())
                                .add(SymbolEnum.RIGHT_PARENTHESIS);
                        i = j;
                        continue;
                    }
                    b.add(index == 0 ? receiver.get() : (c == '@' ? operands : arguments).get(index - 1).get());
                    i = j;
                    continue;
                }
            }
            if (template.startsWith("{B}", i)) {
                literal.append(CSharpTypeName.byteName());
                i += 3;
                continue;
            }
            if (template.startsWith("{M}", i)) {
                // {M}: the call's own type arguments, <int> of FromException<int>(e), or nothing (maddi#239)
                if (call != null && call.typeArguments() != null && !call.typeArguments().isEmpty()) {
                    literal.append(call.typeArguments().stream().map(t -> CSharpTypeName.argument(t, q))
                            .collect(java.util.stream.Collectors.joining(", ", "<", ">")));
                }
                i += 3;
                continue;
            }
            if (c == '{' && i + 2 < template.length() && (template.charAt(i + 1) == 'R' || template.charAt(i + 1) == 'T')) {
                int close = template.indexOf('}', i);
                String token = template.substring(i + 1, close);
                if (TYPE_TOKEN.matcher(token).matches()) {
                    literal.append(type(token));
                    i = close + 1;
                    continue;
                }
            }
            literal.append(c);
            i++;
        }
        flush(b, literal);
        return b;
    }

    /**
     * Argument {@code index}, a string literal with slf4j's {@code {}} holes, as a .NET message template: each hole is
     * named after the argument that fills it ({@code "output: {}", llmResponse} is {@code "output: {LlmResponse}"}),
     * and a brace that is no hole is doubled. Any other argument is printed as it is.
     */
    private OutputBuilder messageTemplate(int index) {
        Expression arg = call == null ? null : CSharpExpressionPrinter.unwrap(call.parameterExpressions().get(index - 1));
        if (!(arg instanceof StringConstant sc)) return arguments.get(index - 1).get();
        String text = sc.constant();
        StringBuilder sb = new StringBuilder();
        Set<String> used = new HashSet<>();
        int hole = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '{' && i + 1 < text.length() && text.charAt(i + 1) == '}') {
                int argument = index + hole++;
                String name = argument < call.parameterExpressions().size()
                        ? holeName(call.parameterExpressions().get(argument)) : "Arg" + hole;
                String unique = name;
                for (int n = 2; !used.add(unique); n++) unique = name + n;
                sb.append('{').append(unique).append('}');
                i++;
            } else if (ch == '{' || ch == '}') {
                sb.append(ch).append(ch);
            } else {
                sb.append(ch);
            }
        }
        return new OutputBuilderImpl().add(new TextImpl(CSharpExpressionPrinter.stringLiteral(sb.toString())));
    }

    /** The name of a message template's hole: the variable, or the getter, that fills it. */
    private static String holeName(Expression e) {
        Expression x = CSharpExpressionPrinter.unwrap(e);
        String name = switch (x) {
            case VariableExpression ve -> ve.variable().simpleName();
            case MethodCall mc -> ACCESSOR_PREFIX.matcher(mc.methodInfo().name()).replaceFirst("");
            default -> "Value";
        };
        int dot = name.lastIndexOf('.');
        if (dot >= 0) name = name.substring(dot + 1);
        name = NOT_IN_NAME.matcher(name).replaceAll("");
        return name.isEmpty() ? "Value" : CSharpNames.pascal(name);
    }

    /** All arguments, from {@code from} on, separated by commas. */
    private OutputBuilder join(int from) {
        OutputBuilder b = new OutputBuilderImpl();
        for (int i = from; i < arguments.size(); i++) {
            if (i > from) b.add(SymbolEnum.COMMA);
            b.add(arguments.get(i).get());
        }
        return b;
    }

    /**
     * The value of calling argument {@code index}, a supplier, when it is written in place: {@code () -> x} is
     * {@code x}, {@code ArrayList::new} is {@code new List<T>()}. C# cannot call a lambda where it is written. Null
     * for any other argument, which {@code $1()} calls.
     */
    private OutputBuilder supplied(int index) {
        Expression arg = CSharpExpressionPrinter.unwrap(call.parameterExpressions().get(index - 1));
        if (arg instanceof Lambda lambda && lambda.parameters().isEmpty()) {
            List<Statement> statements = CstQueries.own(lambda.methodBody().statements());
            Expression returnedValue = CstQueries.returnedValue(statements);
            if (returnedValue != null) {
                return CSharpExpressionPrinter.receiver(returnedValue, q);
            }
            // a block body: the delegate it is, called, ((Func<T>) (() => { … }))()
            ParameterizedType functional = lambda.concreteFunctionalType();
            LibraryMapping.TypeMapping mapping = functional == null || functional.typeInfo() == null ? null
                    : CSharpContext.libraries().type(functional.typeInfo());
            if (mapping == null || !mapping.function()) return null;
            String type = CSharpTypeName.of(functional, q);
            return new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(new TextImpl(type)).add(SymbolEnum.RIGHT_PARENTHESIS_AFTER_CAST).add(SymbolEnum.LEFT_PARENTHESIS)
                    .add(CSharpExpressionPrinter.print(lambda, q)).add(SymbolEnum.RIGHT_PARENTHESIS)
                    .add(SymbolEnum.RIGHT_PARENTHESIS).add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
        }
        if (arg instanceof MethodReference mr && mr.methodInfo().isConstructor() && mr.concreteParameterTypes().isEmpty()
            && mr.concreteReturnType() != null && mr.concreteReturnType().arrays() == 0) {
            return new OutputBuilderImpl().add(new TextImpl("new " + CSharpTypeName.of(mr.concreteReturnType(), q)))
                    .add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
        }
        if (arg instanceof MethodReference mr && mr.methodInfo().isStatic() && mr.concreteParameterTypes().isEmpty()) {
            // List::of is List.of(), translated
            var method = mr.methodInfo();
            String owner = CSharpTypeName.name(method.typeInfo(), q);
            LibraryMapping.Rule rule = CSharpNames.translated(method.typeInfo()) ? null
                    : CSharpContext.libraries().call(method, null);
            if (rule == null) {
                return new OutputBuilderImpl().add(new TextImpl(owner + "." + CSharpNames.method(method)))
                        .add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
            }
            rule.namespaces().forEach(CSharpContext::using);
            return new CSharpTemplate(() -> new OutputBuilderImpl().add(new TextImpl(owner)), List.of(), List.of(), null,
                    mr.concreteReturnType(), null, q).render(rule.template(false));
        }
        if (arg instanceof MethodReference mr && !mr.methodInfo().isStatic() && !mr.methodInfo().isConstructor()
            && mr.concreteParameterTypes().isEmpty() && !(mr.scope() instanceof TypeExpression)) {
            return boundSupplied(mr);
        }
        return null;
    }

    /**
     * A bound method reference without parameters, called: {@code s::trim} is {@code s.Trim()}, where the reference
     * itself is the lambda {@code () => s.Trim()} (#190); a member C# has as a property, {@code location.ClassName}.
     * Null for any other member, whose method group {@code $1()} calls.
     */
    private OutputBuilder boundSupplied(MethodReference mr) {
        var method = mr.methodInfo();
        LibraryMapping.Rule rule = CSharpNames.translated(method.typeInfo()) ? null
                : CSharpContext.libraries().call(method, null);
        if (rule != null) {
            rule.namespaces().forEach(CSharpContext::using);
            OutputBuilder called = new CSharpTemplate(() -> CSharpExpressionPrinter.receiver(mr.scope(), q), List.of(),
                    List.of(), null, mr.concreteReturnType(), mr.scope().parameterizedType(), q)
                    .render(rule.template(false));
            if (!rule.nullableResult() || !CSharpContext.program().facts().nullabilityAnalysed()) return called;
            OutputBuilder b = rule.template(false).contains(" ")
                    ? new OutputBuilderImpl().add(SymbolEnum.LEFT_PARENTHESIS).add(called).add(SymbolEnum.RIGHT_PARENTHESIS)
                    : called;
            return b.add(CSharpNullability.NULL_FORGIVING);
        }
        String property = CSharpExpressionPrinter.propertyOf(method);
        if (property == null) return null;
        return new OutputBuilderImpl().add(CSharpExpressionPrinter.receiver(mr.scope(), q)).add(SymbolEnum.DOT)
                .add(new TextImpl(property));
    }

    /** {@code $1.2}: argument 2 of argument 1, a call. */
    private OutputBuilder inner(int argument, int index) {
        Expression arg = CSharpExpressionPrinter.unwrap(call.parameterExpressions().get(argument - 1));
        MethodCall inner = (MethodCall) arg;
        return CSharpExpressionPrinter.print(inner.parameterExpressions().get(index - 1), q);
    }

    private String type(String token) {
        ParameterizedType t = token.charAt(0) == 'R' ? returnType : receiverType;
        if (t == null) return "object";
        if (token.length() == 1) return CSharpTypeName.of(t, q);
        // {RE}: the element of the array the call returns, toArray(new X509Certificate[0])'s
        if ("RE".equals(token)) return t.arrays() > 0 ? CSharpTypeName.argument(t.copyWithOneFewerArrays(), q) : "object";
        // {R0.1}: the second type argument of the first type argument
        for (String index : token.substring(1).split("\\.")) {
            int i = Integer.parseInt(index);
            if (i >= t.parameters().size()) return "object";
            t = t.parameters().get(i);
        }
        return CSharpTypeName.argument(t, q);
    }

    static final Symbol NULL_CONDITIONAL = new SymbolEnum("?.", SpaceEnum.NONE, SpaceEnum.NONE, null);
    private static final Symbol RANGE = new SymbolEnum("..", SpaceEnum.NONE, SpaceEnum.NONE, null);
    /** An initializer's closing brace: a space before it, also after a call's parenthesis, {@code { F(x) }}. */
    private static final Symbol CLOSE_BRACE = new SymbolEnum("}", SpaceEnum.ONE, SpaceEnum.NONE, null);
    /**
     * {@code {R}}, {@code {T1}}, {@code {R0.1}}: the call's return or receiver type, or one of its arguments;
     * {@code {RE}} the element of the array it returns.
     */
    private static final Pattern TYPE_TOKEN = Pattern.compile("[RT](\\d+(\\.\\d+)*)?|RE");
    private static final Pattern NOT_IN_NAME = Pattern.compile("[^A-Za-z0-9_]");
    private static final Pattern ACCESSOR_PREFIX = Pattern.compile("^(get|is)(?=[A-Z])");

    private static final Set<String> OPERATORS = Set.of("=>", "==", "!=", "??", "+", "-", "*", "/", "<", ">", "<=",
            ">=", "||", "&&", "=", "or", "is", "&", "|", "%");

    /**
     * The template's literal text, as the formatter's own elements: symbols for punctuation and operators, which carry
     * their spacing, words as text. Two text elements in a row get a space between them from the formatter; a
     * symbol decides for itself.
     */
    private static void flush(OutputBuilder b, StringBuilder literal) {
        String text = literal.toString();
        literal.setLength(0);
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == ' ') {
                i++;
                continue;
            }
            if (c == '"') {
                int end = i + 1;
                while (end < text.length() && text.charAt(end) != '"') end += text.charAt(end) == '\\' ? 2 : 1;
                b.add(new TextImpl(text.substring(i, end + 1)));
                i = end + 1;
                continue;
            }
            if (Character.isLetterOrDigit(c) || c == '_' || c == '^') {
                int end = i;
                while (end < text.length() && (Character.isLetterOrDigit(text.charAt(end)) || text.charAt(end) == '_'
                                               || text.charAt(end) == '^')) {
                    end++;
                }
                if (end < text.length() && text.charAt(end) == '<' && Character.isLetter(c)) {
                    // a generic type: List<int>, up to the matching >
                    int depth = 0;
                    do {
                        if (text.charAt(end) == '<') depth++;
                        else if (text.charAt(end) == '>') depth--;
                        end++;
                    } while (end < text.length() && depth > 0);
                }
                // a nullable type, int?: the ? is the word's, not the conditional's (which stands apart) nor ?.
                if (end + 1 < text.length() && text.charAt(end) == '?' && text.charAt(end + 1) != '.'
                    && text.charAt(end + 1) != ' ' || end + 1 == text.length() && end < text.length()
                                                     && text.charAt(end) == '?') {
                    end++;
                }
                String word = text.substring(i, end);
                // Array.Copy in a class with a property Array: the member's, so the type in full
                if (end < text.length() && text.charAt(end) == '.' && (i == 0 || text.charAt(i - 1) != '.')) {
                    word = qualified(word);
                }
                b.add(OPERATORS.contains(word) ? SymbolEnum.binaryOperator(word) : new TextImpl(word));
                i = end;
                continue;
            }
            String two = i + 1 < text.length() ? text.substring(i, i + 2) : "";
            if ("?.".equals(two)) {
                b.add(NULL_CONDITIONAL);
                i += 2;
            } else if ("..".equals(two)) {
                b.add(RANGE);
                i += 2;
            } else if (OPERATORS.contains(two)) {
                b.add(SymbolEnum.binaryOperator(two));
                i += 2;
            } else if (c == '.') {
                b.add(SymbolEnum.DOT);
                i++;
            } else if (c == '(') {
                b.add(SymbolEnum.LEFT_PARENTHESIS);
                i++;
            } else if (c == ')') {
                // (int) x: a cast's parenthesis keeps its space
                boolean cast = i + 1 < text.length() && text.charAt(i + 1) == ' ';
                b.add(cast ? SymbolEnum.RIGHT_PARENTHESIS_AFTER_CAST : SymbolEnum.RIGHT_PARENTHESIS);
                i++;
            } else if (c == '[') {
                b.add(SymbolEnum.LEFT_BRACKET);
                i++;
            } else if (c == ']') {
                b.add(SymbolEnum.RIGHT_BRACKET);
                i++;
            } else if (c == ',') {
                b.add(SymbolEnum.COMMA);
                i++;
            } else if (c == '?') {
                b.add(SymbolEnum.QUESTION_MARK);
                i++;
            } else if (c == ':') {
                b.add(SymbolEnum.COLON);
                i++;
            } else if (c == '!') {
                b.add(SymbolEnum.UNARY_BOOLEAN_NOT);
                i++;
            } else if (c == '-' && prefixPosition(text, i, b.isEmpty())) {
                b.add(SymbolEnum.UNARY_MINUS);
                i++;
            } else if (OPERATORS.contains(String.valueOf(c))) {
                b.add(SymbolEnum.binaryOperator(String.valueOf(c)));
                i++;
            } else if (c == '}' && i > 0) {
                b.add(CLOSE_BRACE);
                i++;
            } else {
                b.add(new TextImpl(String.valueOf(c))); // { } ;
                i++;
            }
        }
    }

    /** The binary operators an argument beside them binds looser than, or may: {@code ??}, {@code ||}, … */
    private static final List<String> BINARY = List.of("??", "||", "&&", "==", "!=", "<=", ">=", "?.", "+", "-", "*",
            "/", "%", "<", ">", "&", "|", "^", "?", "is ", "or ", "as ");

    /**
     * #190: the placeholder at {@code [start, end)} of the template has a binary operator next to it, before or after:
     * a conditional or an assignment argument there needs its parentheses. Not {@code =} or {@code =>}, after which
     * any expression stands as it is.
     */
    static boolean besideOperator(String template, int start, int end) {
        // $1() a callee, $1.M a receiver, $1[i]: not an operand ((range.GetStart)() is no method call, CS0149)
        if (end < template.length() && "(.[".indexOf(template.charAt(end)) >= 0) return false;
        int a = end;
        while (a < template.length() && template.charAt(a) == ' ') a++;
        String after = template.substring(a);
        if (!after.startsWith("=>") && !after.startsWith("= ") && BINARY.stream().anyMatch(after::startsWith)) {
            return true;
        }
        int b = start;
        while (b > 0 && template.charAt(b - 1) == ' ') b--;
        String before = template.substring(0, b);
        if (before.endsWith("=>") || before.endsWith("=") && !before.endsWith("==") && !before.endsWith("!=")
                                     && !before.endsWith("<=") && !before.endsWith(">=")) {
            return false;
        }
        return BINARY.stream().map(String::strip).anyMatch(op -> before.endsWith(op)
                && (!Character.isLetter(op.charAt(0)) || before.length() == op.length()
                    || !Character.isLetterOrDigit(before.charAt(before.length() - op.length() - 1))));
    }

    /**
     * The {@code -} at {@code i} of a literal part of a template is a prefix: at the start of the template, or after
     * an opening bracket, a comma or =; not after an argument ({@code $3 - $2}), which is what the output holds when
     * the literal part starts there.
     */
    private static boolean prefixPosition(String text, int i, boolean startOfTemplate) {
        int j = i - 1;
        while (j >= 0 && text.charAt(j) == ' ') j--;
        return j < 0 ? startOfTemplate : "([,=".indexOf(text.charAt(j)) >= 0;
    }

    /**
     * True for a template whose result is an atom; false for one with an operator outside brackets, a cast or a prefix
     * operator ({@code -@0}), whose result needs parentheses as a receiver or operand.
     */
    /** A template's leading type: {@code StringUtil} of {@code StringUtil.Split($0, $1)}, of {@code new Regex($1)}. */
    private static final Pattern LEADING_TYPE = Pattern.compile("^(new\\s+)?([A-Z]\\w*)\\s*([.<(])");

    /**
     * The template, its leading type qualified with the rule's namespace where C# would find that name ambiguous: the
     * program or another mapping has a type of that name ({@code iText.Commons.Utils.StringUtil.Split} beside jsoup's
     * StringUtil, CS0104).
     */
    static String qualifiedLead(String template, List<String> namespaces) {
        if (template == null || namespaces.isEmpty()) return template;
        java.util.regex.Matcher m = LEADING_TYPE.matcher(template);
        if (!m.find() || "(".equals(m.group(3)) && m.group(1) == null) return template;
        String name = m.group(2);
        CSharpProgram program = CSharpContext.program();
        if (!program.ambiguous(name) && !program.libraries().ambiguous(name)) return template;
        return template.substring(0, m.start(2)) + namespaces.getFirst() + "." + template.substring(m.start(2));
    }

    static boolean atomic(String template) {
        // an object creation, new FileInfo($1): C# takes new X(…).Member as the member of the creation
        if (template.startsWith("new ") && template.length() > 4 && Character.isLetter(template.charAt(4))
            && template.endsWith(")") && template.indexOf('[') < 0 && atomic(template.substring(4))) {
            return true;
        }
        if (!template.isEmpty() && "!-+~".indexOf(template.charAt(0)) >= 0
            || template.startsWith("(") && !template.startsWith("($")) {
            return false;
        }
        int depth = 0;
        for (char c : template.toCharArray()) {
            if (c == '(' || c == '[' || c == '{' || c == '<') depth++;
            else if (c == ')' || c == ']' || c == '}' || c == '>') depth--;
            else if (c == ' ' && depth == 0) return false;
        }
        return true;
    }
}
