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
package io.codelaser.maddi.run.j2cs;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.print.csharp.CSharpProgram;

/**
 * What iText's own Java → C# translation (sharpen) knows, as maddi's translation takes it (CodeLaser/maddi#245): from
 * itext-core's {@code sharpenConfiguration.xml} and the paired itext-dotnet checkout (the commit autoported from
 * itext-core's pin), a mapping and the hand-written C# that goes with the translation.
 * <ul>
 *   <li>the namespaces: {@code com.itextpdf} is {@code iText}, with the segments sharpen spells otherwise
 *   ({@code io} is {@code IO}, {@code xmp} is {@code XMP}, ...), measured on itext-dotnet: of its 262 packages, these
 *   are the ones that are not maddi's PascalCase of the Java segment;</li>
 *   <li>the files {@code sharpenConfiguration.xml} leaves out ({@code <ignored>}), each a primary type of a main
 *   source set: excluded from the translation; one whose hand-written counterpart itext-dotnet has is used through it,
 *   its members the Java ones in PascalCase ({@code pascal});</li>
 *   <li>the hand-written C# of the modules: in each itext-dotnet project, the files that are not the translation of
 *   a translated Java file, under its name or the one {@code mapType} gives it ({@code IDerBitString.cs} for
 *   {@code IASN1BitString}) (the counterparts of the left-out files, and the .NET-only helpers sharpen's mapping
 *   targets, such as {@code JavaUtil}), without {@code Properties/};</li>
 *   <li>the NuGet packages those projects reference;</li>
 *   <li>the directives of every module's {@code src/sharpenconfig}, as sharpen applies them all at once, the
 *   translated modules' first ({@code mapType}, {@code mapMethod}, ...), those a
 *   library mapping can carry ({@link SharpenDirectives}); a left-out type that {@code mapType} renames
 *   ({@code IASN1Primitive} is {@code IAsn1Object}) is used through the counterpart it names.</li>
 * </ul>
 *
 * @param summary per sharpen directive, how many were converted and how many not
 * @param bytes        what Java's byte is: UNSIGNED where the configuration says {@code mapByteToSbyte(false)}, as
 *                     iText's does
 * @param dotnet       per translated module, every C# file of its itext-dotnet project: compiled together, the
 *                     reference API resolves
 * @param counterparts per translated module, the files of its itext-dotnet project that are sharpen's translation of
 *                     a Java file maddi translates too: the reference of the API comparison
 *                     ({@link JavaToCSharpRatchet#withApiReference})
 */
public record ItextSharpen(String mapping, List<Path> handWritten, List<String> notFound, String summary,
                           CSharpProgram.Bytes bytes, Map<String, List<Path>> dotnet,
                           Map<String, List<Path>> counterparts) {

    /** The segments sharpen spells otherwise than maddi's PascalCase, under {@code com.itextpdf}. */
    private static final Map<String, String> NAMESPACES = new LinkedHashMap<>();

    static {
        NAMESPACES.put("com.itextpdf", "iText");
        NAMESPACES.put("com.itextpdf.io", "iText.IO");
        NAMESPACES.put("com.itextpdf.styledxmlparser", "iText.StyledXmlParser");
        NAMESPACES.put("com.itextpdf.kernel.di", "iText.Kernel.DI");
        NAMESPACES.put("com.itextpdf.kernel.pdf.annot.da", "iText.Kernel.Pdf.Annot.DA");
        NAMESPACES.put("com.itextpdf.kernel.xmp", "iText.Kernel.XMP");
        NAMESPACES.put("com.itextpdf.kernel.xmp.impl.xpath", "iText.Kernel.XMP.Impl.XPath");
        NAMESPACES.put("com.itextpdf.kernel.pdf.canvas.parser.clipper", "iText.Kernel.Pdf.Canvas.Parser.ClipperLib");
        NAMESPACES.put("com.itextpdf.test.annotations", "iText.Test.Attributes");
    }

    private static final Pattern IGNORED_FILE = Pattern.compile("<file path=\"([^\"]+)\\.java\"");
    private static final Pattern PACKAGE_REFERENCE =
            Pattern.compile("<PackageReference Include=\"([^\"]+)\"[^>]*Version=\"([^\"]+)\"");

    /**
     * @param itextCore   the itext-core checkout
     * @param itextDotnet the itext-dotnet checkout
     * @param modules     the itext-core modules translated and compiled: their directory names ({@code commons},
     *                    {@code io}); their hand-written C# goes with the translation
     */
    public static ItextSharpen of(Path itextCore, Path itextDotnet, Collection<String> modules) {
        return of(itextCore, itextDotnet, modules, fqn -> null);
    }

    /**
     * @param sources the Java source's types by fully qualified name: a directive on a left-out type's method
     *                ({@code SystemUtil.getPropertyOrEnvironmentVariable}) needs its static-ness and arities
     */
    public static ItextSharpen of(Path itextCore, Path itextDotnet, Collection<String> modules,
                                  Function<String, TypeInfo> sources) {
        try {
            String configuration = Files.readString(itextCore.resolve("sharpenConfiguration.xml"));
            Set<String> ignored = new HashSet<>();
            Matcher m = IGNORED_FILE.matcher(configuration);
            while (m.find()) ignored.add(m.group(1));

            SharpenDirectives directives = new SharpenDirectives(fqn -> ignored.contains(file(fqn)), sources);
            // sharpen applies every module's configuration at once (each declares no dependencies): kernel's C# has
            // sign's MessageDigest, IMessageDigest. The translated modules' first, so that theirs win a conflict.
            List<String> configured = new ArrayList<>(modules);
            try (Stream<Path> dirs = Files.list(itextCore)) {
                dirs.filter(d -> Files.isDirectory(d.resolve("src/sharpenconfig"))).map(d -> d.getFileName().toString())
                        .sorted().filter(d -> !configured.contains(d)).forEach(configured::add);
            }
            for (String module : configured) {
                Path config = itextCore.resolve(module).resolve("src/sharpenconfig");
                if (!Files.isDirectory(config)) continue;
                try (Stream<Path> walk = Files.walk(config)) {
                    for (Path java : walk.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
                        directives.read(SharpenDirectives.parse(Files.readString(java)));
                    }
                }
            }
            Map<String, String> counterparts = directives.counterparts();

            StringBuilder sb = new StringBuilder("mapping itext:sharpen\n");
            NAMESPACES.forEach((p, n) -> sb.append("namespace ").append(p).append(" -> ").append(n).append('\n'));
            Set<String> packages = new TreeSet<>();
            List<Path> handWritten = new ArrayList<>();
            List<String> notFound = new ArrayList<>();
            Map<String, List<Path>> dotnet = new TreeMap<>();
            Map<String, List<Path>> translations = new TreeMap<>();
            List<String> moduleDirs;
            try (Stream<Path> dirs = Files.list(itextCore)) {
                moduleDirs = dirs.filter(d -> Files.isDirectory(d.resolve("src/main/java")))
                        .map(d -> d.getFileName().toString()).sorted().toList();
            }
            for (String module : moduleDirs) {
                Path javaRoot = itextCore.resolve(module).resolve("src/main/java");
                Set<String> javaFiles = javaFiles(javaRoot);
                Path project = dotnetProject(itextDotnet, module);
                Map<String, Path> csFiles = project == null ? Map.of() : csFiles(project);
                Set<String> declared = declared(csFiles);
                boolean compiled = modules.contains(module);
                if (compiled && project == null) notFound.add(module + ": no itext-dotnet project");
                for (String file : javaFiles) {
                    if (!ignored.contains(file)) continue;
                    String fqn = file.replace('/', '.');
                    sb.append("exclude ").append(fqn).append('\n');
                    // sharpen makes a Map.Entry's getKey and getValue the properties Key and Value: the hand-written
                    // C# has them so (jsoup's Attribute)
                    TypeInfo source = sources.apply(fqn);
                    if (source != null && source.interfacesImplemented().stream()
                            .anyMatch(i -> i.typeInfo() != null
                                           && "java.util.Map.Entry".equals(i.typeInfo().fullyQualifiedName()))) {
                        sb.append("member ").append(fqn).append(".getKey/0 -> $0.Key\n");
                        sb.append("member ").append(fqn).append(".getValue/0 -> $0.Value\n");
                    }
                    String target = counterparts.get(fqn);
                    String alias = directives.aliases().get(fqn.substring(fqn.lastIndexOf('.') + 1));
                    if (target != null && target.contains("<")) {
                        // a generic .NET type, its simple type arguments in the left-out package's namespace
                        // (List<IntPoint>): written qualified, as a type line has one namespace
                        int lt = target.indexOf('<');
                        String outer = target.substring(0, lt);
                        int dot = outer.lastIndexOf('.');
                        String ns = namespace(fqn.substring(0, fqn.lastIndexOf('.')));
                        String arguments = target.substring(lt).replaceAll("(?<=[<,\\s])([A-Z]\\w*)(?=[>,])", ns + ".$1");
                        sb.append("type ").append(fqn).append(" -> ").append(outer, dot + 1, lt).append(arguments)
                                .append(" using ").append(outer, 0, dot).append('\n');
                    } else if (target == null && alias != null) {
                        // a using alias sharpen declares where it is used (Paths in ContrastAnalyzer): its type
                        sb.append("type ").append(fqn).append(" -> ").append(alias).append('\n');
                    } else if (target != null) {
                        int dot = target.lastIndexOf('.');
                        sb.append("pascal ").append(fqn).append(" -> ").append(target.substring(dot + 1))
                                .append(" using ").append(target, 0, dot).append('\n');
                    } else if (csFiles.containsKey(csKey(file)) || declared.contains(csKey(file))) {
                        int dot = fqn.lastIndexOf('.');
                        sb.append("pascal ").append(fqn).append(" -> ").append(fqn.substring(dot + 1)).append(" using ")
                                .append(namespace(fqn.substring(0, dot))).append('\n');
                    } else if (compiled) {
                        notFound.add(fqn + ": left out, no hand-written counterpart");
                        // sharpen's own: the name kept, the members in PascalCase, which the hand-written C# reaches
                        // through calls that sharpen maps to its counterpart (commons' IExtension, of which
                        // createExtension() is CreateExtensions(), an IX509Extensions with GetIssuingDistributionPoint);
                        // only where the namespace has hand-written C#, which a using of it needs
                        String key = csKey(file);
                        String folder = key.substring(0, key.lastIndexOf('/') + 1);
                        if (csFiles.keySet().stream().anyMatch(k -> k.startsWith(folder) && k.indexOf('/', folder.length()) < 0)) {
                            int dot = fqn.lastIndexOf('.');
                            sb.append("pascal ").append(fqn).append(" -> ").append(fqn.substring(dot + 1)).append(" using ")
                                    .append(namespace(fqn.substring(0, dot))).append('\n');
                        }
                    }
                }
                if (!compiled || project == null) continue;
                Set<String> translated = new HashSet<>();
                javaFiles.stream().filter(f -> !ignored.contains(f)).forEach(f -> {
                    translated.add(csKey(f));
                    // a translated type that mapType renames (IASN1BitString is IDerBitString): sharpen's file has the
                    // new name, and is the translation's counterpart, not hand-written beside it
                    String target = counterparts.get(f.replace('/', '.'));
                    if (target != null && !target.contains("<") && target.startsWith("iText.")) {
                        translated.add(("com/itextpdf/" + target.substring("iText.".length()).replace('.', '/'))
                                .toLowerCase(Locale.ROOT));
                    }
                });
                List<Path> moduleCounterparts = new ArrayList<>();
                csFiles.forEach((key, cs) -> {
                    if (translated.contains(key)) moduleCounterparts.add(cs);
                    else handWritten.add(cs);
                });
                dotnet.put(module, List.copyOf(csFiles.values()));
                translations.put(module, List.copyOf(moduleCounterparts));
                try (Stream<Path> projects = Files.list(project)) {
                    for (Path csproj : projects.filter(p -> p.toString().endsWith(".csproj")).toList()) {
                        Matcher pr = PACKAGE_REFERENCE.matcher(Files.readString(csproj));
                        while (pr.find()) packages.add(pr.group(1) + " " + pr.group(2));
                    }
                }
            }
            // a nested type of a left-out file (IClipper.PolyType): its own counterpart
            counterparts.forEach((fqn, target) -> {
                String file = file(fqn);
                if (!file.equals(fqn.replace('.', '/')) && ignored.contains(file)) {
                    int dot = target.lastIndexOf('.');
                    sb.append("pascal ").append(fqn).append(" -> ").append(target.substring(dot + 1))
                            .append(" using ").append(target, 0, dot).append('\n');
                }
            });
            packages.forEach(p -> sb.append("nuget ").append(p).append('\n'));
            sb.append(directives.lines());
            Collections.sort(handWritten);
            // the hand-written C#'s types are in scope where a using names their namespace (iText.Commons.Utils'
            // StringUtil): a translated type of the same name is ambiguous there, so it is qualified
            Set<String> handWrittenNames = new TreeSet<>();
            for (Path cs : handWritten) {
                String text = Files.readString(cs);
                Matcher ns = NAMESPACE_DECLARATION.matcher(text);
                String using = ns.find() ? " using " + ns.group(1) : "";
                Matcher td = TYPE_DECLARATION.matcher(text);
                while (td.find()) handWrittenNames.add(td.group(1) + using);
            }
            handWrittenNames.forEach(n -> sb.append("name ").append(n).append('\n'));
            return new ItextSharpen(sb.toString(), List.copyOf(handWritten), List.copyOf(notFound), directives.summary(),
                    directives.unsignedBytes() ? CSharpProgram.Bytes.UNSIGNED : CSharpProgram.Bytes.SIGNED,
                    Collections.unmodifiableMap(dotnet), Collections.unmodifiableMap(translations));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The namespace sharpen gives a package. */
    static String namespace(String packageName) {
        String best = null;
        for (String p : NAMESPACES.keySet()) {
            if ((packageName.equals(p) || packageName.startsWith(p + "."))
                && (best == null || p.length() > best.length())) best = p;
        }
        if (best == null) return packageName;
        StringBuilder sb = new StringBuilder(NAMESPACES.get(best));
        String rest = packageName.substring(best.length());
        if (!rest.isEmpty()) {
            for (String s : rest.substring(1).split("\\.")) {
                sb.append('.').append(Character.toUpperCase(s.charAt(0))).append(s.substring(1));
            }
        }
        return sb.toString();
    }

    /** The file of a type: {@code com/itextpdf/x/IClipper} for {@code com.itextpdf.x.IClipper.PolyType}. */
    static String file(String fqn) {
        String[] parts = fqn.split("\\.");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (!sb.isEmpty()) sb.append('/');
            sb.append(part);
            if (!part.isEmpty() && Character.isUpperCase(part.charAt(0))) break;
        }
        return sb.toString();
    }

    /**
     * The key of {@link #csFiles} for a Java file {@code com/itextpdf/x/Y}: the folder of its sharpen namespace, so
     * that {@code parser/clipper/ClipperBridge} is itext-dotnet's {@code parser/clipperlib/ClipperBridge.cs}.
     */
    static String csKey(String javaFile) {
        int slash = javaFile.lastIndexOf('/');
        String ns = namespace(javaFile.substring(0, slash).replace('/', '.'));
        String folder = ns.startsWith("iText.") ? "com/itextpdf/" + ns.substring("iText.".length()).replace('.', '/')
                : javaFile.substring(0, slash);
        return (folder + javaFile.substring(slash)).toLowerCase(Locale.ROOT);
    }

    /** The Java files under {@code root}, as {@code com/itextpdf/x/Y} (no extension). */
    private static Set<String> javaFiles(Path root) throws IOException {
        try (Stream<Path> walk = Files.walk(root)) {
            Set<String> files = new TreeSet<>();
            walk.filter(p -> p.toString().endsWith(".java")).forEach(p -> {
                String rel = root.relativize(p).toString().replace('\\', '/');
                files.add(rel.substring(0, rel.length() - ".java".length()));
            });
            return files;
        }
    }

    /**
     * The C# files of an itext-dotnet project, keyed as the Java file they would translate, lower case:
     * {@code itext/commons/utils/X.cs} is {@code com/itextpdf/commons/utils/x}. Not {@code Properties/}.
     */
    private static Map<String, Path> csFiles(Path project) throws IOException {
        Path root = project.resolve("itext");
        if (!Files.isDirectory(root)) return Map.of();
        try (Stream<Path> walk = Files.walk(root)) {
            Map<String, Path> files = new TreeMap<>();
            walk.filter(p -> p.toString().endsWith(".cs")).forEach(p -> {
                String rel = root.relativize(p).toString().replace('\\', '/');
                files.put(("com/itextpdf/" + rel.substring(0, rel.length() - ".cs".length())).toLowerCase(Locale.ROOT),
                        p.toAbsolutePath().normalize());
            });
            return files;
        }
    }

    private static final Pattern NAMESPACE_DECLARATION = Pattern.compile("(?m)^\\s*namespace\\s+([\\w.]+)");

    private static final Pattern TYPE_DECLARATION = Pattern.compile(
            "\\b(?:class|interface|struct|enum)\\s+(\\w+)");

    /**
     * The keys, as {@link #csKey} has them, of the types the C# files declare, where a file declares more than its
     * own: itext-dotnet's Clipper.cs has ClipperOffset, PolyNode, ... of the left-out clipper files.
     */
    private static Set<String> declared(Map<String, Path> csFiles) throws IOException {
        Set<String> keys = new HashSet<>();
        for (Map.Entry<String, Path> e : csFiles.entrySet()) {
            String dir = e.getKey().substring(0, e.getKey().lastIndexOf('/') + 1);
            Matcher m = TYPE_DECLARATION.matcher(Files.readString(e.getValue()));
            while (m.find()) keys.add(dir + m.group(1).toLowerCase(Locale.ROOT));
        }
        return keys;
    }

    /** itext-core's {@code styled-xml-parser} is itext-dotnet's {@code itext/itext.styledxmlparser}. */
    private static Path dotnetProject(Path itextDotnet, String module) {
        for (String name : List.of("itext." + module, "itext." + module.replace("-", ""))) {
            Path p = itextDotnet.resolve("itext").resolve(name);
            if (Files.isDirectory(p)) return p;
        }
        return null;
    }
}
