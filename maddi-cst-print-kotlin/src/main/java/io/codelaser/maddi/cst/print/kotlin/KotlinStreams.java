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
package io.codelaser.maddi.cst.print.kotlin;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.impl.output.OutputBuilderImpl;
import io.codelaser.maddi.cst.impl.output.SpaceEnum;
import io.codelaser.maddi.cst.impl.output.SymbolEnum;
import io.codelaser.maddi.cst.impl.output.TextImpl;

/**
 * A stream over a collection as Kotlin's collection operations (CodeLaser/maddi#233):
 * {@code names.stream().filter(n -> n.length() > 3).map(String::trim).collect(Collectors.toList())} is
 * {@code names.filter { it.length > 3 }.map { it.trim() }}. A chain from {@code Collection.stream()} through
 * {@code filter}, {@code map}, {@code distinct} and {@code sorted}, into a terminal Kotlin has: collected into a list
 * or a set, joined, matched, or iterated. Anything else stays Java's stream, which Kotlin calls as it is.
 * <p>
 * Kotlin's operations are eager, Java's stream lazy. A collecting terminal visits every element anyway; a matching one
 * stops at the first that decides, and {@code forEach} interleaves the stages per element: after a stage, those go
 * through {@code asSequence()}, which keeps Java's order of evaluation.
 */
final class KotlinStreams {

    private KotlinStreams() {
    }

    private static final String STREAM = "java.util.stream.Stream";
    private static final String COLLECTORS = "java.util.stream.Collectors";

    private enum Terminal {LIST, SET, JOINING, ANY, ALL, NONE, FOR_EACH}

    private record Chain(Expression source, MethodCall streamCall, List<MethodCall> stages, Terminal terminal,
                         MethodCall terminalCall) {
        boolean lazy() {
            return !stages.isEmpty() && terminal != Terminal.LIST && terminal != Terminal.SET && terminal != Terminal.JOINING;
        }
    }

    static boolean applies(MethodCall mc) {
        return chain(mc) != null;
    }

    private static Chain chain(MethodCall terminalCall) {
        if (!KotlinContext.translatingJava()) return null;
        MethodInfo m = terminalCall.methodInfo();
        if (m == null || !STREAM.equals(m.typeInfo().fullyQualifiedName())) return null;
        Terminal terminal = terminal(terminalCall);
        if (terminal == null) return null;
        if ((terminal == Terminal.LIST || terminal == Terminal.SET) && widened(terminalCall)) return null;
        List<MethodCall> stages = new ArrayList<>();
        Expression object = KotlinExpressionPrinter.unwrap(terminalCall.object());
        while (object instanceof MethodCall stage && stage.methodInfo() != null
               && STREAM.equals(stage.methodInfo().typeInfo().fullyQualifiedName())) {
            if (!stage(stage)) return null;
            stages.addFirst(stage);
            object = KotlinExpressionPrinter.unwrap(stage.object());
        }
        if (!(object instanceof MethodCall streamCall) || !collectionStream(streamCall)) return null;
        Expression source = streamCall.object();
        if (source == null || streamCall.objectIsImplicit()
            || KotlinNullability.nullableInKotlin(source)
               && KotlinContext.options().nullCheck() == KotlinPrintOptions.NullCheck.SAFE_CALL) {
            return null;
        }
        return new Chain(source, streamCall, stages, terminal, terminalCall);
    }

    /*
    List<Object> all = names.stream().collect(Collectors.toList()): Java's collector takes its element type from the
    target, Kotlin's toMutableList() from the receiver, and a MutableList<String> is no MutableList<Any>
     */
    private static boolean widened(MethodCall terminalCall) {
        ParameterizedType result = terminalCall.parameterizedType();
        ParameterizedType stream = terminalCall.object() == null ? null : terminalCall.object().parameterizedType();
        return result == null || stream == null || result.parameters().size() != 1 || stream.parameters().size() != 1
               || !KotlinExpressionPrinter.sameUpToStatesAndWildcards(result.parameters().getFirst(),
                stream.parameters().getFirst());
    }

    private static boolean collectionStream(MethodCall mc) {
        MethodInfo m = mc.methodInfo();
        return m != null && "stream".equals(m.name()) && m.parameters().isEmpty() && !m.isStatic()
               && "java.util.Collection".equals(m.typeInfo().fullyQualifiedName());
    }

    private static boolean stage(MethodCall mc) {
        int n = mc.parameterExpressions().size();
        return switch (mc.methodInfo().name()) {
            case "filter", "map" -> n == 1;
            case "distinct" -> n == 0;
            // Kotlin's sorted() wants Comparable elements, Java's throws at run time without them
            case "sorted" -> n == 1 || n == 0 && comparableElements(mc);
            default -> false;
        };
    }

    private static boolean comparableElements(MethodCall mc) {
        ParameterizedType stream = mc.parameterizedType();
        if (stream == null || stream.parameters().size() != 1) return false;
        ParameterizedType element = stream.parameters().getFirst();
        TypeInfo t = element.typeInfo();
        return t != null && element.wildcard() == null && element.arrays() == 0
               && t.meAndMyRecursiveSuperTypeStream().anyMatch(s -> "java.lang.Comparable".equals(s.fullyQualifiedName()));
    }

    private static Terminal terminal(MethodCall mc) {
        List<Expression> args = mc.parameterExpressions();
        return switch (mc.methodInfo().name()) {
            case "toList" -> args.isEmpty() ? Terminal.LIST : null;
            case "anyMatch" -> args.size() == 1 ? Terminal.ANY : null;
            case "allMatch" -> args.size() == 1 ? Terminal.ALL : null;
            case "noneMatch" -> args.size() == 1 ? Terminal.NONE : null;
            case "forEach" -> args.size() == 1 ? Terminal.FOR_EACH : null;
            case "collect" -> args.size() == 1 ? collector(args.getFirst()) : null;
            default -> null;
        };
    }

    private static Terminal collector(Expression e) {
        if (!(KotlinExpressionPrinter.unwrap(e) instanceof MethodCall c) || c.methodInfo() == null
            || !COLLECTORS.equals(c.methodInfo().typeInfo().fullyQualifiedName())) {
            return null;
        }
        int n = c.parameterExpressions().size();
        return switch (c.methodInfo().name()) {
            case "toList" -> n == 0 ? Terminal.LIST : null;
            case "toSet" -> n == 0 ? Terminal.SET : null;
            case "joining" -> n <= 3 && n != 2 ? Terminal.JOINING : null;
            default -> null;
        };
    }

    static OutputBuilder print(MethodCall mc, Qualification q) {
        Chain chain = chain(mc);
        OutputBuilder b = new OutputBuilderImpl();
        b.add(inCall(chain.streamCall(), () -> KotlinNullability.receiverWithDot(chain.source(), q)));
        boolean first = true;
        if (chain.lazy()) {
            b.add(call("asSequence")).add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
            first = false;
        }
        String last = null;
        for (MethodCall stage : chain.stages()) {
            if (!first) b.add(SymbolEnum.DOT);
            first = false;
            last = stage(b, stage, q);
        }
        String lastStage = last;
        OutputBuilder terminal = inCall(mc, () -> terminal(chain, lastStage, q));
        if (terminal != null) {
            if (!first) b.add(SymbolEnum.DOT);
            b.add(terminal);
        } else if (first) {
            throw new UnsupportedOperationException("a chain prints at least one call");
        }
        return b;
    }

    private static final Set<String> LIST_STAGES = Set.of("filter", "filterNotNull", "map", "distinct", "sorted",
            "sortedWith");

    /** Prints the stage, returns the name of the last Kotlin call it printed. */
    private static String stage(OutputBuilder b, MethodCall stage, Qualification q) {
        String name = stage.methodInfo().name();
        List<Expression> args = stage.parameterExpressions();
        return inCall(stage, () -> {
            if ("filter".equals(name) && KotlinExpressionPrinter.onlyNonNullPredicate(args.getFirst())) {
                b.add(call("filterNotNull")).add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
                return "filterNotNull";
            }
            String kotlin = "sorted".equals(name) && !args.isEmpty() ? "sortedWith" : name;
            b.add(call(kotlin)).add(KotlinExpressionPrinter.arguments(args, stage.methodInfo(), stage, q));
            if ("filter".equals(name) && KotlinExpressionPrinter.nonNullPredicate(KotlinExpressionPrinter.unwrap(args.getFirst()))) {
                // x -> x != null && ok(x): the elements that pass are non-null, which Kotlin's filter does not know
                b.add(SymbolEnum.DOT).add(call("map")).add(KotlinSymbols.TRAILING_LAMBDA_BRACE)
                        .add(SpaceEnum.ONE).add(new TextImpl("it!!")).add(SpaceEnum.ONE).add(KotlinSymbols.LAMBDA_CLOSE);
                return "map";
            }
            return kotlin;
        });
    }

    /** The terminal, null when nothing needs printing: a read-only list that the last stage already made. */
    private static OutputBuilder terminal(Chain chain, String last, Qualification q) {
        MethodCall mc = chain.terminalCall();
        return switch (chain.terminal()) {
            case LIST -> KotlinReadOnly.boundToReadOnly(mc)
                    ? last != null && LIST_STAGES.contains(last) ? null : noArguments("toList")
                    : noArguments("toMutableList");
            case SET -> noArguments(KotlinReadOnly.boundToReadOnly(mc) ? "toSet" : "toMutableSet");
            case JOINING -> joining(mc, q);
            case ANY -> withArgument("any", mc, q);
            case ALL -> withArgument("all", mc, q);
            case NONE -> withArgument("none", mc, q);
            case FOR_EACH -> withArgument("forEach", mc, q);
        };
    }

    private static OutputBuilder joining(MethodCall mc, Qualification q) {
        MethodCall collector = (MethodCall) KotlinExpressionPrinter.unwrap(mc.parameterExpressions().getFirst());
        List<Expression> args = collector.parameterExpressions();
        OutputBuilder b = new OutputBuilderImpl().add(call("joinToString")).add(SymbolEnum.LEFT_PARENTHESIS);
        if (args.isEmpty()) {
            b.add(new TextImpl("\"\""));
        } else {
            for (int i = 0; i < args.size(); i++) {
                if (i > 0) b.add(SymbolEnum.COMMA);
                Expression a = args.get(i);
                b.add(inCall(collector, () -> KotlinNullability.asserted(a, KotlinPrintCode.ASSERT_INTO_NON_NULL, q)));
            }
        }
        return b.add(SymbolEnum.RIGHT_PARENTHESIS);
    }

    private static OutputBuilder withArgument(String name, MethodCall mc, Qualification q) {
        return new OutputBuilderImpl().add(call(name))
                .add(KotlinExpressionPrinter.arguments(mc.parameterExpressions(), mc.methodInfo(), mc, q));
    }

    private static OutputBuilder noArguments(String name) {
        return new OutputBuilderImpl().add(call(name)).add(SymbolEnum.OPEN_CLOSE_PARENTHESIS);
    }

    private static OutputBuilder call(String name) {
        return new OutputBuilderImpl().add(new TextImpl(name));
    }

    private static <T> T inCall(Expression call, Supplier<T> printer) {
        KotlinContext.pushCall(call);
        try {
            return printer.get();
        } finally {
            KotlinContext.popCall();
        }
    }
}
