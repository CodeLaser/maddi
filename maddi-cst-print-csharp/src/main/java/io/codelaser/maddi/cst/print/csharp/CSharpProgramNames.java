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
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.print.translate.CstQueries;

/**
 * The names that clash in C# and not in Java, decided for the whole program: of namespaces and types, of types in
 * several namespaces or in the BCL, of hoisted types, and of a generic type's companion class.
 */
final class CSharpProgramNames {

    private CSharpProgramNames() {
    }

    /** {@code Exception} → {@code Exceptions}: the segments of the program's namespaces that are a type's name too. */
    static Map<String, String> namespaceSegments(Collection<TypeInfo> primaryTypes, List<TypeInfo> all,
                                                 CSharpLibraries libraries) {
        Set<String> typeNames = new HashSet<>(libraries.typeNames());
        all.stream().filter(t -> !t.isAnonymous()).forEach(t -> typeNames.add(CSharpNames.pascal(t.simpleName())));
        Map<String, String> renamed = new HashMap<>();
        for (TypeInfo t : primaryTypes) {
            if (!CSharpNames.translated(t) || t.packageName() == null) continue;
            // C#'s own namespaces are C#'s already, and other assemblies name them so (Serilog.Sinks.File)
            if (t.compilationUnit() != null && t.compilationUnit().language() == CompilationUnit.Language.CSHARP) continue;
            for (String segment : t.packageName().split("\\.")) {
                String pascal = CSharpNames.pascal(segment);
                if (typeNames.contains(pascal)) renamed.put(pascal, plural(pascal));
            }
        }
        return Map.copyOf(renamed);
    }

    private static String plural(String word) {
        if (word.endsWith("y") && word.length() > 1 && "aeiou".indexOf(word.charAt(word.length() - 2)) < 0) {
            return word.substring(0, word.length() - 1) + "ies";
        }
        if (word.endsWith("s") || word.endsWith("x") || word.endsWith("ch") || word.endsWith("sh")) return word + "es";
        return word + "s";
    }

    /**
     * Types of {@code System}, which nearly every file has a using of, that no mapping names but a program may declare
     * too: iText's {@code HashCode}. The printer writes {@code HashCode.Combine} itself.
     */
    private static final Set<String> SYSTEM_TYPES = Set.of("Action", "Activator", "Array", "Attribute",
                                                           "BitConverter", "Buffer", "Console", "Convert", "DateTime", "Delegate", "Enum", "Environment", "Func",
            "GC", "Guid", "HashCode", "Index", "Lazy", "Math", "MathF", "Memory", "Nullable", "Predicate", "Random",
            "Range", "Span", "TimeSpan", "Tuple", "Type", "Uri", "ValueTuple", "Version");

    /** One of System's types, which a file's {@code using System;} brings into scope beside the program's. */
    static boolean systemTypeName(String simpleName) {
        return SYSTEM_TYPES.contains(simpleName);
    }

    /**
     * The simple names of the program's top-level types that two namespaces declare, or the BCL does: where usings
     * bring both into scope, C# finds the name ambiguous. Also those that are a segment of a program's namespace, as
     * the mapping names it or as it follows the package: C# finds a namespace in an enclosing one before a using's
     * type (langchain4j's internal Exceptions, beside dev.langchain4j.exception's namespace Dev.Langchain4j.Exceptions).
     */
    static Set<String> ambiguous(Collection<TypeInfo> primaryTypes, CSharpLibraries libraries,
                                 CSharpProgram.InterfaceNames interfaceNames, Map<String, String> namespaceSegments) {
        Map<String, Set<String>> namespaces = new HashMap<>();
        Set<String> segments = new HashSet<>();
        for (TypeInfo t : primaryTypes) {
            if (!CSharpNames.translated(t)) continue;
            String simple = t.simpleName();
            String renamed = libraries.renamed(t);
            String name = renamed != null ? renamed
                    : interfaceNames == CSharpProgram.InterfaceNames.PREFIXED && t.isInterface() && !t.typeNature().isAnnotation()
                      && !(simple.length() > 1 && simple.charAt(0) == 'I' && Character.isUpperCase(simple.charAt(1)))
                    ? "I" + simple : simple;
            namespaces.computeIfAbsent(name, n -> new HashSet<>()).add(t.packageName());
            // a namespace the mapping names keeps its segments (sharpen's iText.Layout.Hyphenation), which hide a
            // type of that name outside it (CS0118)
            String mapped = t.packageName() == null ? null : libraries.namespace(t.packageName());
            if (mapped != null) {
                segments.addAll(List.of(mapped.split("\\.")));
            } else if (t.packageName() != null) {
                // as CSharpNames.namespace has it: each segment in Pascal case, renamed where a type has its name
                for (String segment : t.packageName().split("\\.")) {
                    String pascal = CSharpNames.pascal(segment);
                    segments.add(namespaceSegments.getOrDefault(pascal, pascal));
                }
            }
        }
        Set<String> bcl = libraries.typeNames();
        Set<String> ambiguous = new HashSet<>();
        namespaces.forEach((name, packages) -> {
            if (packages.size() > 1 || bcl.contains(name) || SYSTEM_TYPES.contains(name) || segments.contains(name)) {
                ambiguous.add(name);
            }
        });
        return Set.copyOf(ambiguous);
    }

    /**
     * The hoisted types ({@link CSharpNames#hoisted}) whose simple name another type of their namespace has too:
     * {@code RequestContext.Add} and {@code ResponseContext.Add} both land in the namespace.
     */
    static Set<TypeInfo> prefixedHoisted(List<TypeInfo> all) {
        Map<String, List<TypeInfo>> byName = new HashMap<>();
        for (TypeInfo t : all) {
            if (t.isAnonymous() || !CSharpNames.translated(t)) continue;
            if (CstQueries.enclosing(t) != null && !CSharpNames.hoisted(t)) continue;
            byName.computeIfAbsent(t.packageName() + "." + t.simpleName(), n -> new ArrayList<>()).add(t);
        }
        Set<TypeInfo> prefixed = new HashSet<>();
        byName.values().stream().filter(ts -> ts.size() > 1)
                .forEach(ts -> ts.stream().filter(CSharpNames::hoisted).forEach(prefixed::add));
        return Set.copyOf(prefixed);
    }

    /**
     * Generic types beside a non-generic type of their C# name, which C# tells apart by arity: a C# front end's
     * ResiliencePipeline_1, renamed ResiliencePipeline, beside Polly's ResiliencePipeline. The companion class would be
     * a second declaration of that name (CS0101, CodeLaser/csharp#11).
     */
    static Set<TypeInfo> companionNameTaken(List<TypeInfo> all) {
        Set<String> nonGeneric = new HashSet<>();
        for (TypeInfo t : all) {
            if (!t.isAnonymous() && t.typeParameters().isEmpty()) nonGeneric.add(scopedName(t));
        }
        Set<TypeInfo> taken = new HashSet<>();
        for (TypeInfo t : all) {
            if (!t.isAnonymous() && !t.typeParameters().isEmpty() && nonGeneric.contains(scopedName(t))) taken.add(t);
        }
        return Set.copyOf(taken);
    }

    /** A type's name where it is declared: in its enclosing type, or in its package when at namespace level (hoisted). */
    private static String scopedName(TypeInfo t) {
        TypeInfo enclosing = CstQueries.enclosing(t);
        String scope = enclosing != null && !CSharpNames.hoisted(t) ? enclosing.fullyQualifiedName() : t.packageName();
        String renamed = CSharpNames.translated(t) ? CSharpContext.libraries().renamed(t) : null;
        return scope + "|" + (renamed != null ? renamed : t.simpleName());
    }
}
