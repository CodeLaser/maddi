/*
 * Copyright 2020-2026, CodeLaser BV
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

package io.codelaser.maddi.run.j2cs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The public API of a translation against a reference translation of the same Java (CodeLaser/maddi#245: maddi's of
 * itext-core against itext-dotnet's, sharpen's), each as csharp-check's {@code A} lines have it ({@code -api:}): per
 * type, fully qualified, its members by key (a name, with the parameter types for a method).
 * <p>
 * A type of both is <em>matched</em>; one of the reference only is <em>missing</em>, one of the translation only
 * <em>extra</em>. A member of a matched type is the same, missing, extra, or different, and a difference has a
 * category:
 * <ul>
 *   <li>{@code accessor}: a getter or setter of the one is a property of the other ({@code GetName()} and
 *   {@code Name}), counted once per property;</li>
 *   <li>{@code accessibility}: public against protected;</li>
 *   <li>{@code modifiers}: static, abstract, virtual, override, sealed;</li>
 *   <li>{@code type}: the member's type or kind (a field against a property, a readonly field against a const).</li>
 * </ul>
 * A type's own line (its kind and base types) differs as {@code base} when the base types do, as {@code modifiers}
 * otherwise. The numbers go into the ratchet's report, the type-by-type differences into {@code api-diff.txt}.
 */
public final class CSharpApiComparison {

    /** A type's members, by key; the key {@code .} is the type itself. */
    private record Api(Map<String, Map<String, String>> types) {
    }

    private final Api translation;
    private final Api reference;

    private CSharpApiComparison(Api translation, Api reference) {
        this.translation = translation;
        this.reference = reference;
    }

    /** The comparison of the {@code A} lines in the two csharp-check outputs. */
    public static CSharpApiComparison of(Path translationOut, Path referenceOut) throws IOException {
        return new CSharpApiComparison(read(translationOut), read(referenceOut));
    }

    private static Api read(Path out) throws IOException {
        Map<String, Map<String, String>> types = new TreeMap<>();
        for (String line : Files.readAllLines(out)) {
            if (!line.startsWith("A\t")) continue;
            String[] f = line.split("\t", 5);
            if (f.length < 5) continue;
            types.computeIfAbsent(f[2], t -> new TreeMap<>()).put(f[3], f[4]);
        }
        return new Api(types);
    }

    private static final Pattern ACCESSOR = Pattern.compile("(Get|Is|Set)([A-Z]\\w*)\\((.*)\\)");
    private static final Set<String> MODIFIERS = Set.of("static", "abstract", "virtual", "override", "sealed");

    /** The counts, per category, and the differences type by type. */
    public record Result(SortedMap<String, Integer> counts, String details) {

        /** The counts as lines of the ratchet's report. */
        public String report() {
            StringBuilder sb = new StringBuilder(String.format("%nAPI against the reference translation"
                                                               + " (api-diff.txt has them type by type):%n"));
            counts.forEach((k, v) -> sb.append(String.format("  %-28s %6d%n", k, v)));
            return sb.toString();
        }
    }

    public Result compare() {
        SortedMap<String, Integer> counts = new TreeMap<>();
        StringBuilder details = new StringBuilder();
        Map<String, Integer> categories = new TreeMap<>();
        for (String type : reference.types.keySet()) {
            if (!translation.types.containsKey(type)) {
                counts.merge("types missing", 1, Integer::sum);
                counts.merge("members of missing types", reference.types.get(type).size() - 1, Integer::sum);
                details.append("- type ").append(type).append('\n');
            }
        }
        for (String type : translation.types.keySet()) {
            if (!reference.types.containsKey(type)) {
                counts.merge("types extra", 1, Integer::sum);
                details.append("+ type ").append(type).append('\n');
            }
        }
        for (String type : reference.types.keySet()) {
            Map<String, String> ref = reference.types.get(type);
            Map<String, String> tr = translation.types.get(type);
            if (tr == null) continue;
            counts.merge("types matched", 1, Integer::sum);
            List<String> lines = new ArrayList<>();
            Set<String> missing = new TreeSet<>(ref.keySet());
            missing.removeAll(tr.keySet());
            Set<String> extra = new TreeSet<>(tr.keySet());
            extra.removeAll(ref.keySet());
            // a getter or setter of the one that is a property of the other: an accessor difference, not two
            accessors(missing, extra, tr, lines, categories, "reference's method, translation's property");
            accessors(extra, missing, ref, lines, categories, "translation's method, reference's property");
            for (String key : ref.keySet()) {
                String r = ref.get(key);
                String t = tr.get(key);
                if (t == null) continue;
                if (r.equals(t)) {
                    counts.merge(".".equals(key) ? "types same" : "members same", 1, Integer::sum);
                    continue;
                }
                String category = category(key, r, t);
                categories.merge(category, 1, Integer::sum);
                lines.add("  ~ " + category + " " + key + ": " + r + "  =>  " + t);
            }
            missing.forEach(k -> lines.add("  - " + k + ": " + ref.get(k)));
            extra.forEach(k -> lines.add("  + " + k + ": " + tr.get(k)));
            counts.merge("members missing", missing.size(), Integer::sum);
            counts.merge("members extra", extra.size(), Integer::sum);
            if (!lines.isEmpty()) {
                details.append("type ").append(type).append('\n');
                lines.forEach(l -> details.append(l).append('\n'));
            }
        }
        categories.forEach((c, n) -> counts.put("different: " + c, n));
        return new Result(counts, details.toString());
    }

    /**
     * Pairs the methods {@code GetX()}, {@code IsX()} and {@code SetX(T)} of {@code methods} with the property
     * {@code X} of {@code properties} (whose signatures {@code signatures} has): each pair leaves both sets, a
     * property once.
     */
    private static void accessors(Set<String> methods, Set<String> properties, Map<String, String> signatures,
                                  List<String> lines, Map<String, Integer> categories, String what) {
        Set<String> paired = new TreeSet<>();
        for (Iterator<String> it = methods.iterator(); it.hasNext(); ) {
            String key = it.next();
            Matcher m = ACCESSOR.matcher(key);
            if (!m.matches()) continue;
            boolean set = "Set".equals(m.group(1));
            if (set == m.group(3).isEmpty()) continue; // a getter has no parameter, a setter has
            String property = m.group(2);
            if (!properties.contains(property) || !signatures.get(property).contains("property")) continue;
            it.remove();
            if (paired.add(property)) {
                categories.merge("accessor", 1, Integer::sum);
                lines.add("  ~ accessor " + key + " / " + property + " (" + what + ")");
            }
        }
        properties.removeAll(paired);
    }

    private static String category(String key, String reference, String translation) {
        List<String> r = List.of(reference.split(" "));
        List<String> t = List.of(translation.split(" "));
        if (".".equals(key)) {
            int rc = reference.indexOf(": ");
            int tc = translation.indexOf(": ");
            String rb = rc < 0 ? "" : reference.substring(rc);
            String tb = tc < 0 ? "" : translation.substring(tc);
            return rb.equals(tb) ? "modifiers" : "base";
        }
        if (!r.getFirst().equals(t.getFirst())) return "accessibility";
        List<String> rest = r.stream().skip(1).filter(w -> !MODIFIERS.contains(w)).toList();
        List<String> trest = t.stream().skip(1).filter(w -> !MODIFIERS.contains(w)).toList();
        return rest.equals(trest) ? "modifiers" : "type";
    }
}
