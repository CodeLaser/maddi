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
import java.util.Set;
import java.util.function.Function;

import io.codelaser.maddi.cst.api.expression.AnnotationExpression;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.print.translate.CstQueries;

/**
 * The part of the {@code junit:xunit} mapping that a template cannot write (the rest is {@code junit-xunit.csmap}).
 * <ul>
 *   <li>{@code @Test} is {@code [Fact]}, {@code @Disabled}, on the method or its class, its {@code Skip};</li>
 *   <li>{@code @BeforeEach} and {@code @AfterEach} methods are called by xUnit's {@code IAsyncLifetime}, not by a
 *   constructor and {@code Dispose}: JUnit calls them on the constructed object, a superclass's first, and they may call
 *   what a subclass overrides. A class that declares or overrides one implements the interface itself, with its
 *   superclasses' methods, as the last implementation is the one xUnit calls;</li>
 *   <li>a test class and its tests are public: JUnit takes package-private ones, xUnit does not.</li>
 * </ul>
 * Both make a new object per test. JUnit runs test classes one after another, xUnit side by side unless told
 * otherwise, which the compatibility source {@code JavaJUnit.cs} does. An annotation of Jupiter's that is not
 * mapped ({@code @ParameterizedTest}, {@code @BeforeAll}) is reported, as its tests would be lost without a word.
 */
final class JUnitXunit implements LibraryMapping {

    static final JUnitXunit INSTANCE = new JUnitXunit();

    private static final String API = "org.junit.jupiter.api.";
    private static final String TEST = API + "Test";
    private static final String DISABLED = API + "Disabled";
    private static final String DISPLAY_NAME = API + "DisplayName";
    private static final String BEFORE_EACH = API + "BeforeEach";
    private static final String AFTER_EACH = API + "AfterEach";
    private static final String TAG = API + "Tag";
    /** Read where the test is printed, or without a counterpart: xUnit's Timeout is of asynchronous tests only. */
    private static final Set<String> NOT_ATTRIBUTES = Set.of(DISABLED, DISPLAY_NAME, BEFORE_EACH, AFTER_EACH, API + "Timeout");

    private JUnitXunit() {
    }

    @Override
    public String id() {
        return "junit:xunit";
    }

    @Override
    public AttributeMapping annotation(AnnotationExpression use, Target target, Function<Expression, String> print) {
        String name = use.typeInfo().fullyQualifiedName();
        if (TEST.equals(name)) {
            MethodInfo test = CSharpContext.currentMethod();
            List<String> arguments = new ArrayList<>();
            AnnotationExpression displayName = annotation(test, DISPLAY_NAME);
            if (displayName != null) arguments.add("DisplayName = " + print.apply(CSharpAttributes.element(displayName, "value")));
            AnnotationExpression disabled = annotation(test, DISABLED);
            if (disabled == null) disabled = annotation(test.typeInfo(), DISABLED);
            if (disabled != null) {
                Expression reason = CSharpAttributes.element(disabled, "value");
                arguments.add("Skip = " + (reason == null ? "\"disabled\"" : print.apply(reason)));
            }
            return new AttributeMapping(List.of("Fact" + (arguments.isEmpty() ? "" : "(" + String.join(", ", arguments) + ")")),
                    List.of("Xunit"));
        }
        if (TAG.equals(name)) {
            return new AttributeMapping(List.of("Trait(\"Category\", "
                                                + print.apply(CSharpAttributes.element(use, "value")) + ")"), List.of("Xunit"));
        }
        if (NOT_ATTRIBUTES.contains(name)) return AttributeMapping.DROPPED;
        if (name.startsWith("org.junit.jupiter.")) {
            CSharpContext.message(CSharpPrintCode.UNMAPPED_JDK, null, name);
            return AttributeMapping.DROPPED;
        }
        return null;
    }

    @Override
    public boolean requiresPublic(TypeInfo type) {
        return CstQueries.classChain(type).stream().flatMap(t -> t.methods().stream()).anyMatch(this::requiresPublic);
    }

    @Override
    public boolean requiresPublic(MethodInfo method) {
        return annotation(method, TEST) != null;
    }

    @Override
    public Additions additions(TypeInfo typeInfo, Qualification q) {
        if (!declaresLifecycle(typeInfo)) return null;
        List<MethodInfo> before = lifecycle(typeInfo, BEFORE_EACH);
        List<MethodInfo> after = lifecycle(typeInfo, AFTER_EACH).reversed(); // a subclass's first
        return new Additions(List.of(), List.of(member("InitializeAsync", before), member("DisposeAsync", after)),
                List.of("Xunit", "System.Threading.Tasks"), List.of("IAsyncLifetime"));
    }

    private static AddedMember member(String name, List<MethodInfo> methods) {
        StringBuilder sb = new StringBuilder("Task IAsyncLifetime.").append(name).append("()");
        if (methods.isEmpty()) return new AddedMember(List.of(), sb.append(" => Task.CompletedTask;").toString());
        sb.append(" { ");
        for (MethodInfo m : methods) sb.append(CSharpNames.method(m)).append("(); ");
        return new AddedMember(List.of(), sb.append("return Task.CompletedTask; }").toString());
    }

    /** The methods of the class with the annotation, its superclasses' first, without those a subclass overrides. */
    private static List<MethodInfo> lifecycle(TypeInfo type, String annotation) {
        List<MethodInfo> found = new ArrayList<>();
        List<MethodInfo> below = new ArrayList<>();
        for (TypeInfo t : CstQueries.classChain(type)) {
            List<MethodInfo> here = new ArrayList<>();
            for (MethodInfo m : t.methods()) {
                if (annotation(m, annotation) == null || below.stream().anyMatch(b -> b.overrides().contains(m))) continue;
                if (m.parameters().isEmpty()) here.add(m);
                else CSharpContext.message(CSharpPrintCode.UNMAPPED_JDK, m, annotation + " of a method with parameters");
            }
            found.addAll(0, here);
            below.addAll(t.methods());
        }
        return found;
    }

    private static boolean declaresLifecycle(TypeInfo type) {
        return type.methods().stream().anyMatch(m -> lifecycle(m)
                                                     || m.overrides().stream().anyMatch(JUnitXunit::lifecycle));
    }

    private static boolean lifecycle(MethodInfo m) {
        return annotation(m, BEFORE_EACH) != null || annotation(m, AFTER_EACH) != null;
    }

    private static AnnotationExpression annotation(MethodInfo m, String name) {
        return m.annotations().stream().filter(a -> name.equals(a.typeInfo().fullyQualifiedName())).findFirst().orElse(null);
    }

    private static AnnotationExpression annotation(TypeInfo t, String name) {
        return t.annotations().stream().filter(a -> name.equals(a.typeInfo().fullyQualifiedName())).findFirst().orElse(null);
    }
}
