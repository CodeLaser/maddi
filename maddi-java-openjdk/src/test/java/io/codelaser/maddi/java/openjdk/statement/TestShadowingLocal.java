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
package io.codelaser.maddi.java.openjdk.statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.variable.LocalVariable;
import io.codelaser.maddi.java.openjdk.CommonTest;

/*
 jenkins Launcher.decorateByEnv: a method of an anonymous class declares a local with the name of a local of the
 enclosing method that it captures. Locals are equal by name, so the two were one variable in the inner method's
 analysis.
 */
public class TestShadowingLocal extends CommonTest {

    @Language("java")
    private static final String INPUT = """
            package a.b;
            import java.util.ArrayList;
            import java.util.List;
            class C {
              interface Launcher { int launch(String[] envs); }
              static Launcher decorate(List<String> source) {
                final List<String> env = new ArrayList<>(source);
                return new Launcher() {
                  @Override public int launch(String[] envs) {
                    List<String> e = env;
                    for (String env : envs) e.add(env);
                    return e.size();
                  }
                };
              }
              static int siblings(String[] a, String[] b) {
                int n = 0;
                for (String s : a) n += s.length();
                for (String s : b) n += s.length();
                return n;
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

    @DisplayName("a local hiding a captured local of the enclosing method is another variable, printed with its own name")
    @Test
    public void test() {
        TypeInfo c = scan("a.b.C", INPUT);
        MethodInfo decorate = c.findUniqueMethod("decorate", 1);
        List<TypeInfo> anonymousTypes = new ArrayList<>();
        decorate.methodBody().visit(e -> {
            if (e instanceof ConstructorCall cc && cc.anonymousClass() != null) anonymousTypes.add(cc.anonymousClass());
            return true;
        });
        TypeInfo anonymous = anonymousTypes.getFirst();
        MethodInfo launch = anonymous.findUniqueMethod("launch", 1);
        List<LocalVariable> envs = locals(launch, "env");
        assertEquals(2, envs.size(), "the captured one and the loop's: " + envs);
        LocalVariable captured = envs.stream().filter(lv -> lv.shadowIndex() == 0).findFirst().orElseThrow();
        LocalVariable loop = envs.stream().filter(lv -> lv.shadowIndex() == 1).findFirst().orElseThrow();
        assertNotEquals(captured, loop);
        assertEquals("env", captured.fullyQualifiedName());
        assertEquals("env'1", loop.fullyQualifiedName());
        assertEquals("env", loop.simpleName());
        assertTrue(launch.print(runtime.qualificationQualifyFromPrimaryType()).toString()
                .contains("for(String env:envs)e.add(env)"), launch.print(runtime
                .qualificationQualifyFromPrimaryType()).toString());

        // sibling scopes of one method hide nothing: both keep the plain name
        List<LocalVariable> ss = locals(c.findUniqueMethod("siblings", 2), "s");
        assertTrue(ss.stream().allMatch(lv -> lv.shadowIndex() == 0), ss.toString());
    }
}
