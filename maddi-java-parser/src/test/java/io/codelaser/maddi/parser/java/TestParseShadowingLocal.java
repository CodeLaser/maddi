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
package io.codelaser.maddi.parser.java;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.variable.LocalVariable;

/*
 CodeLaser/maddi#241, as TestShadowingLocal in maddi-java-openjdk (jenkins Launcher.decorateByEnv): a method of an
 anonymous class declares a local with the name of a local of the enclosing method that it captures. Locals are equal
 by name, so without a shadow index the two were one variable in the inner method's analysis.
 */
public class TestParseShadowingLocal extends CommonTestParse {

    @Language("java")
    private static final String INPUT = """
            package a.b;
            import java.util.function.Function;
            class C {
              public Function<String[], String> decorate(String prefix) {
                final String env = prefix;
                String s = env;
                return new Function<>() {
                  @Override
                  public String apply(String[] envs) {
                    String e = env;
                    for (String env : envs) e = env;
                    String s = e;
                    return s;
                  }
                };
              }
              public String siblings(String[] a, String[] b) {
                String r = null;
                for (String x : a) r = x;
                for (String x : b) r = x;
                return r;
              }
            }
            """;

    private static List<LocalVariable> locals(MethodInfo methodInfo, String name) {
        List<LocalVariable> list = new ArrayList<>();
        methodInfo.methodBody().visit(e -> {
            if (e instanceof LocalVariable lv && name.equals(lv.simpleName()) && !list.contains(lv)) list.add(lv);
            return true;
        });
        return list;
    }

    @Test
    public void test() {
        TypeInfo c = parse(INPUT);
        MethodInfo decorate = c.findUniqueMethod("decorate", 1);
        List<TypeInfo> anonymousTypes = new ArrayList<>();
        decorate.methodBody().visit(e -> {
            if (e instanceof ConstructorCall cc && cc.anonymousClass() != null) anonymousTypes.add(cc.anonymousClass());
            return true;
        });
        MethodInfo apply = anonymousTypes.getFirst().findUniqueMethod("apply", 1);

        List<LocalVariable> envs = locals(apply, "env");
        assertEquals(2, envs.size(), "the captured one and the loop's: " + envs);
        LocalVariable captured = envs.stream().filter(lv -> lv.shadowIndex() == 0).findFirst().orElseThrow();
        LocalVariable loop = envs.stream().filter(lv -> lv.shadowIndex() == 1).findFirst().orElseThrow();
        assertNotEquals(captured, loop);
        assertEquals("env'1", loop.fullyQualifiedName());
        assertEquals("env", loop.simpleName());

        // a local declaration with an initializer, which the parser declares twice ("replace!")
        List<LocalVariable> ss = locals(apply, "s");
        assertEquals(1, ss.size(), ss.toString());
        assertEquals("s'1", ss.getFirst().fullyQualifiedName());
        String printed = apply.print(runtime.qualificationQualifyFromPrimaryType()).toString();
        assertTrue(printed.contains("for(String env:envs){e=env;}") || printed.contains("for(String env:envs)e=env;"), printed);
        assertTrue(printed.contains("String s=e;"), printed);

        // sibling scopes of one method hide nothing; nor does the enclosing method's own 's'
        assertTrue(locals(c.findUniqueMethod("siblings", 2), "x").stream().allMatch(lv -> lv.shadowIndex() == 0));
        assertTrue(locals(decorate, "s").stream().allMatch(lv -> lv.shadowIndex() == 0));
    }
}
