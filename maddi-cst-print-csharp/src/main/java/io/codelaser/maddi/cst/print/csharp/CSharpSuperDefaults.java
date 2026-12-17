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

import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.expression.MethodCall;
import io.codelaser.maddi.cst.api.expression.VariableExpression;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.variable.This;
import io.codelaser.maddi.cst.print.translate.CstQueries;

/**
 * {@code Named.super.name(x)}: Java calls the default method of an interface that the type overrides. C# has no such
 * call, {@code ((INamed) base).Name(x)} is CS0175, and a cast of {@code this} calls the override back. The type gets a
 * private method with the default method's body, {@code NameOfINamed(x)}, in which {@code this} is what it is in Java.
 *
 * <p>Not of a generic interface, whose body is in its own type parameters, nor of one whose body calls a private
 * method of the interface, which the type cannot.
 */
final class CSharpSuperDefaults {

    private CSharpSuperDefaults() {
    }

    /** The call is of a default method through {@code super} that the calling type has as a method of its own. */
    static boolean applies(MethodCall mc) {
        MethodInfo m = mc.methodInfo();
        return mc.object() instanceof VariableExpression ve && ve.variable() instanceof This t && t.writeSuper()
               && m.isDefault() && m.typeInfo().isInterface() && CSharpNames.translated(m.typeInfo())
               && m.typeInfo().typeParameters().isEmpty() && m.methodBody() != null && !callsPrivate(m);
    }

    private static boolean callsPrivate(MethodInfo m) {
        boolean[] found = {false};
        m.methodBody().visit((Element e) -> {
            if (e instanceof MethodCall mc && mc.methodInfo().typeInfo().equals(m.typeInfo())
                && mc.methodInfo().access() != null && mc.methodInfo().access().isPrivate()) {
                found[0] = true;
            }
            return !found[0];
        });
        return found[0];
    }

    static String name(MethodInfo m) {
        return CSharpNames.pascal(m.name()) + "Of" + CSharpNames.type(m.typeInfo());
    }

    /** The default methods {@code t} calls so, and those that their bodies call so in turn. */
    static List<MethodInfo> called(TypeInfo t) {
        List<MethodInfo> called = new ArrayList<>();
        for (Element element : CstQueries.code(t)) collect(element, called);
        for (int i = 0; i < called.size(); i++) collect(called.get(i).methodBody(), called);
        return called;
    }

    private static void collect(Element code, List<MethodInfo> called) {
        code.visit((Element e) -> {
            if (e instanceof MethodCall mc && applies(mc) && !called.contains(mc.methodInfo())) called.add(mc.methodInfo());
            return true;
        });
    }
}
