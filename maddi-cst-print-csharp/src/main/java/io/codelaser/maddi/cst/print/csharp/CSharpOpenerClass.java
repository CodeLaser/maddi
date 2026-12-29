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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;

import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.info.TypeParameter;
import io.codelaser.maddi.cst.api.output.OutputBuilder;
import io.codelaser.maddi.cst.api.output.Qualification;
import io.codelaser.maddi.cst.api.type.ParameterizedType;
import io.codelaser.maddi.cst.impl.output.OutputBuilderImpl;
import io.codelaser.maddi.cst.impl.output.SpaceEnum;
import io.codelaser.maddi.cst.impl.output.TextImpl;
import io.codelaser.maddi.cst.print.translate.CstQueries;
import io.codelaser.maddi.cst.print.translate.CstSupertypes;

/**
 * What the openers of creations ({@link CSharpOpeners}) and of calls ({@link CSharpCallOpeners}) share: the search for
 * their sites in a type's code, and the class of a site, which implements the opened type's opener interface.
 */
final class CSharpOpenerClass {

    private CSharpOpenerClass() {
    }

    /** The names of the opener classes of one type, each given once. */
    static final class Names {
        private final Set<String> taken = new HashSet<>();

        /** {@code base_}, or {@code base2_}, {@code base3_} where that is taken. */
        String unique(String base) {
            String name = base + "_";
            for (int n = 2; !taken.add(name); n++) name = base + n + "_";
            return name;
        }
    }

    /**
     * The sites of {@code t}'s own code, in order: of each {@code kind} of element for which {@code site} has one, which
     * is kept with its element in {@code byElement}, too.
     */
    static <E extends Element, S> List<S> sites(TypeInfo t, Class<E> kind, BiFunction<E, Names, S> site, Map<E, S> byElement) {
        List<S> sites = new ArrayList<>();
        Names names = new Names();
        for (Element code : CstQueries.code(t)) {
            code.visit((Element e) -> {
                if (kind.isInstance(e)) {
                    E element = kind.cast(e);
                    S found = site.apply(element, names);
                    if (found != null) {
                        sites.add(found);
                        byElement.put(element, found);
                    }
                }
                return true;
            });
        }
        return List.copyOf(sites);
    }

    /** Adds the type parameters {@code pt} mentions, not those that are only the bound of an unbound wildcard. */
    static void typeParameters(ParameterizedType pt, Set<TypeParameter> into) {
        if (pt == null || pt.wildcard() != null && pt.wildcard().isUnbound()) return;
        if (pt.isTypeParameter()) into.add(pt.typeParameter());
        pt.parameters().forEach(a -> typeParameters(a, into));
    }

    /**
     * The opened type, a {@code Collector<A, ?, I>}, as the opener class sees it: its {@code type} with the type
     * parameter that {@code With} names where the wildcard is, {@code Collector<A, R, I>}, and the arguments it passes
     * to the opener interface, {@code A} and {@code I}.
     */
    record Opened(ParameterizedType type, List<String> arguments) {
        static Opened of(TypeInfo x, ParameterizedType actual, Qualification q) {
            List<TypeParameter> removed = CSharpWildcardInterfaces.removed(x);
            List<String> arguments = new ArrayList<>();
            Map<TypeParameter, ParameterizedType> map = new HashMap<>();
            for (int j = 0; j < x.typeParameters().size(); j++) {
                TypeParameter tp = x.typeParameters().get(j);
                if (removed.contains(tp)) continue;
                arguments.add(CSharpTypeName.argument(actual.parameters().get(j), q));
                map.put(tp, actual.parameters().get(j));
            }
            return new Opened(CstSupertypes.substitute(x.asParameterizedType(), map), arguments);
        }

        /** {@code ICollectorOpener_<A, I, result>} */
        String openerInterface(String result, Qualification q) {
            List<String> all = new ArrayList<>(arguments);
            all.add(result);
            return CSharpOpeners.interfaceName(type.typeInfo(), q) + "<" + String.join(", ", all) + ">";
        }
    }

    /** {@code access sealed class name<typeParameters>(fields) : opener where … { members }} */
    static OutputBuilder declaration(String access, String name, List<TypeParameter> typeParameters, List<String> fields,
                                     String opener, List<String> members, Qualification q) {
        String header = access + " sealed class " + name + CSharpNames.typeParameters(typeParameters)
                        + (fields.isEmpty() ? "" : "(" + String.join(", ", fields) + ")") + " : " + opener
                        + CSharpTypeName.constraintClauses(typeParameters, q);
        return new OutputBuilderImpl().add(new TextImpl(header)).add(SpaceEnum.ONE)
                .add(CSharpStatementPrinter.braces(members.stream().map(CSharpForwarding::line).toList()));
    }
}
