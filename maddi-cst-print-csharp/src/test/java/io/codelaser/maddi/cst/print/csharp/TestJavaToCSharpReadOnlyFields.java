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

import static org.junit.jupiter.api.Assertions.assertFalse;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.Test;

/** maddi#243: a field Java does not declare final, assigned only where C# allows it, is {@code readonly}. */
public class TestJavaToCSharpReadOnlyFields extends CommonJavaToCSharp {

    @Language("java")
    private static final String FIELDS = """
            package a;
            import java.util.ArrayList;
            import java.util.List;
            public class Fields {
                private int inConstructor;
                private int twice;
                private List<String> initialized = new ArrayList<>();
                private static int inStaticBlock;
                private static int constantLooking = 5;
                int packagePrivate;
                protected int shared;
                private int inMethod;
                private int inHelper;
                private int inLambda;
                private int inInitializerLambda;
                private int ofAnother;
                private int inAnonymous;
                private volatile int isVolatile = 3;
                private int never;
                private static int counter;
                @Deprecated private int harmless;
                private Runnable later = () -> inInitializerLambda = 7;

                static { inStaticBlock = 11; }

                public Fields(int x, Fields other) {
                    inConstructor = x;
                    this.twice = 1;
                    this.twice += x;
                    packagePrivate = x + 2;
                    shared = x + 3;
                    harmless = x + 4;
                    helper(x);
                    Runnable r = () -> inLambda = x;
                    r.run();
                    if (other != null) other.ofAnother = x;
                    new Object() { void go() { inAnonymous = x; } }.go();
                    counter++;
                    initialized.add("x" + x);
                    later.run();
                }

                private void helper(int x) { inHelper = 2 * x; }
                public void change() { inMethod++; }

                public String show() {
                    return inConstructor + " " + twice + " " + initialized + " " + inStaticBlock + " " + constantLooking
                           + " " + packagePrivate + " " + shared + " " + inMethod + " " + inHelper + " " + inLambda + " "
                           + inInitializerLambda + " " + ofAnother + " " + inAnonymous + " " + isVolatile + " " + never
                           + " " + counter + " " + harmless;
                }

                public static void main(String[] args) {
                    Fields f = new Fields(3, null);
                    Fields g = new Fields(4, f);
                    f.change();
                    System.out.println(f.show());
                    System.out.println(g.show());
                }
            }
            """;

    @Test
    public void closedWorld() {
        String cs = behaves("Fields", FIELDS);
        contains(cs, "private readonly int inConstructor;");
        contains(cs, "private readonly int twice;");
        contains(cs, "private readonly List<string> initialized;");
        contains(cs, "private static readonly int inStaticBlock;");
        contains(cs, "private static readonly int constantLooking = 5;");
        contains(cs, "readonly int packagePrivate;");
        contains(cs, "readonly int shared;");
        contains(cs, "readonly int harmless;");
        contains(cs, "private volatile int isVolatile;");
        for (String f : new String[]{"inMethod", "inHelper", "inLambda", "inInitializerLambda", "ofAnother",
                "inAnonymous", "never", "counter"}) {
            assertFalse(cs.contains("readonly int " + f + ";"), f + " in " + cs);
        }
    }

    /** Code outside the program may assign a protected field of a public class. */
    @Test
    public void openPublicApi() {
        policy = new CSharpProgram.Policy(CSharpProgram.FunctionalInterfaces.DELEGATE_WHERE_POSSIBLE,
                CSharpProgram.Inheritance.OPEN_PUBLIC_API);
        String cs = csharp(FIELDS);
        contains(cs, "private readonly int inConstructor;");
        contains(cs, "readonly int packagePrivate;");
        assertFalse(cs.contains("readonly int shared;"), cs);
    }

    /** Code outside the program may assign any field but a private one. */
    @Test
    public void open() {
        policy = new CSharpProgram.Policy(CSharpProgram.FunctionalInterfaces.DELEGATE_WHERE_POSSIBLE,
                CSharpProgram.Inheritance.OPEN);
        String cs = csharp(FIELDS);
        contains(cs, "private readonly int inConstructor;");
        assertFalse(cs.contains("readonly int packagePrivate;"), cs);
        assertFalse(cs.contains("readonly int shared;"), cs);
    }

    /** A getter's field assigned in a lambda, or on another object, is no get-only property (CS0200). */
    @Test
    public void properties() {
        String cs = behaves("Props", """
                package a;
                public class Props {
                    private int plain;
                    private int lazy;
                    private int copied;
                    public int getPlain() { return plain; }
                    public int getLazy() { return lazy; }
                    public int getCopied() { return copied; }
                    Props(int x, Props to) {
                        plain = x;
                        Runnable r = () -> lazy = x + 1;
                        r.run();
                        if (to != null) to.copied = x;
                    }
                    public static void main(String[] args) {
                        Props p = new Props(1, null);
                        Props q = new Props(2, p);
                        System.out.println(p.getPlain() + " " + p.getLazy() + " " + p.getCopied() + " " + q.getCopied());
                    }
                }
                """);
        contains(cs, "public int Plain { get; }");
        contains(cs, "public int Lazy { get; private set; }");
        contains(cs, "public int Copied { get; private set; }");
    }
}
