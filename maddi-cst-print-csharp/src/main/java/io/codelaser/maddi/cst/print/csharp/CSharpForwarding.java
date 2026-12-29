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

import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.impl.output.OutputBuilderImpl;
import io.codelaser.maddi.cst.impl.output.TextImpl;

/**
 * A member that calls another with its own parameters, one of the bridges and adapters C# needs where Java's types
 * suffice: {@code IScore IHolder.Best(object x) => Best((T) x);}. It collects each parameter with the argument that is
 * passed on for it, and has the signature and the call of them.
 */
final class CSharpForwarding {

    private final String name;
    private final String typeParameters;
    /** The parameters' types, with {@code ref} and the like: what tells overloads apart. */
    private final List<String> types = new ArrayList<>();
    private final List<String> parameters = new ArrayList<>();
    private final List<String> arguments = new ArrayList<>();

    CSharpForwarding(String name) {
        this(name, "");
    }

    CSharpForwarding(String name, String typeParameters) {
        this.name = name;
        this.typeParameters = typeParameters;
    }

    /** {@code type name}, passed on as {@code argument}. */
    CSharpForwarding parameter(String type, String name, String argument) {
        types.add(type);
        parameters.add(type + " " + name);
        arguments.add(argument);
        return this;
    }

    /** {@code Best<T>(object x, int i)} */
    String signature() {
        return name + typeParameters + "(" + String.join(", ", parameters) + ")";
    }

    /** {@code Best<T>((T) x, i)} */
    String call() {
        return call(name + typeParameters);
    }

    /** {@code callee}, another name or one with a receiver, called with the arguments. */
    String call(String callee) {
        return callee + "(" + String.join(", ", arguments) + ")";
    }

    /** The same for two members that C# takes for one: the name and the parameters' types. */
    String key() {
        return name + "/" + String.join(",", types);
    }

    /** {@code type?} when {@code nullable}, and {@code type} has no {@code ?} yet. */
    static String nullable(String type, boolean nullable) {
        return nullable && !type.endsWith("?") ? type + "?" : type;
    }

    /** One line of C#. */
    static OutputBuilder line(String text) {
        return new OutputBuilderImpl().add(new TextImpl(text));
    }
}
