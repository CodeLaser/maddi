package io.codelaser.maddi.run.config.javac;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.codelaser.maddi.run.config.compile.CompileInvocation;
import io.codelaser.maddi.run.config.util.PluginSourceSets;

public record Javac(int sourceRelease,
                    int targetRelease,
                    int release,
                    String destination, // -d
                    String generatedHeadersDestination, // -h
                    String generatedSourceFilesDestination, // -s
                    List<String> classpath,
                    List<String> modulePath,
                    List<String> sourcePath, // sources
                    List<String> sourceFiles,
                    List<String> processorPath,
                    String annotationProcessing,
                    String encoding,
                    List<String> addModules,
                    List<String> addExports,
                    List<String> warningFlags,
                    boolean enablePreview) implements CompileInvocation {
    public static class Builder {
        int sourceRelease;
        int targetRelease;
        int release;
        String destination; // -d
        String generatedHeadersDestination; // -h
        String generatedSourceFilesDestination; // -s
        List<String> classpath;
        List<String> modulePath; // dirs or jars in the build/libs/ of the project
        List<String> sourcePath; // sources
        final List<String> sourceFiles = new LinkedList<>();
        List<String> processorPath;
        String annotationProcessing;

        String encoding;
        List<String> addModules = List.of();
        final List<String> addExports = new ArrayList<>();
        final Set<String> warningFlags = new LinkedHashSet<>();
        boolean enablePreview;

        // the builder's lists stay changeable after build(): the record keeps copies
        private static List<String> copy(List<String> list) {
            return list == null ? null : List.copyOf(list);
        }

        public Javac build() {
            return new Javac(sourceRelease, targetRelease, release,
                    destination, generatedHeadersDestination, generatedSourceFilesDestination,
                    copy(classpath), copy(modulePath), sourcePath, List.copyOf(sourceFiles),
                    processorPath, annotationProcessing,
                    encoding, addModules, List.copyOf(addExports), List.copyOf(warningFlags), enablePreview);
        }
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(Javac.class);

    private static int parseJavaVersion(String version) {
        try {
            // Handle decimal versions like "1.8", "1.7"
            if (version.startsWith("1.")) {
                String[] parts = version.split("\\.");
                if (parts.length >= 2) {
                    return Integer.parseInt(parts[1]); // "1.8" -> 8, "1.7" -> 7
                }
            }
            // Handle direct integer versions like "11", "17", "21"
            return Integer.parseInt(version);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid Java version format: '" + version + "'. Expected formats: '1.8', '11', '17', etc.", e);
        }
    }

    public static Javac parse(String line) {
        String[] split = rejoinPathsWithSpaces(line.split("\\s+"));
        int i = 0;
        Builder builder = new Builder();

        while (i < split.length) {
            String option = split[i];
            if (option.endsWith(".java")) {
                builder.sourceFiles.add(option);
            } else if ("--enable-preview".equals(option)) {
                // a flag without a value: the language level's preview features, with -source/--release N
                builder.enablePreview = true;
            } else if (option.startsWith("-proc:")) {
                // -proc:only, -proc:none, -proc:full: whether this run compiles or only processes annotations (#222)
                builder.annotationProcessing = option.substring("-proc:".length());
            } else if (PluginSourceSets.isWarningFlag(option)) {
                // ⛔ BEFORE the -X branch below, which would swallow every -Xlint in silence. -Werror and -nowarn
                // would fall through to the final `else` and be logged as unknown. This is javac's OWN line, so
                // what it records is what the build actually passed -- after Gradle's root append and every
                // subproject's subtraction, which is the only place that arithmetic can be observed.
                builder.warningFlags.add(option.trim());
            } else if (option.startsWith("-X") || option.startsWith("-J")) {
                LOGGER.debug("Ignoring -X,-J {}", option);
            } else if (isLongOptionWithEquals(option)) {
                // ⛔ A GNU-STYLE `--option=value` USED TO BE DROPPED IN SILENCE, and it is not hypothetical: Gradle
                // writes `--module-path=<path>` on every modular compile it logs. Today that is harmless only BY
                // LUCK — Gradle happens to emit the space form on the same line first, so the value is set anyway —
                // and worse, the `default` branch below consumed the NEXT token as if this option took one, which
                // swallowed the `--module-version=...` that followed. javac accepts both spellings for every long
                // option, so a build tool that emits only the `=` form would have produced a source set with an
                // EMPTY module path and no complaint. Split on the first '=' and route it through the same table.
                int eq = option.indexOf('=');
                applyValuedOption(builder, option.substring(0, eq), option.substring(eq + 1));
            } else if (VALUED_OPTIONS.contains(option) && i < split.length - 1) {
                applyValuedOption(builder, option, split[i + 1]);
                ++i;
            } else {
                // ⛔ ONLY A KNOWN OPTION CONSUMES THE TOKEN AFTER IT. This used to be inverted: every option not on
                // a hard-coded parameter-less list was ASSUMED to take a value, so an unlisted flag ate its
                // successor — and on a javac line the successor is very often the first SOURCE FILE. A dropped
                // source file is invisible: the source set still parses, with one type fewer.
                // ⚠ MEASURED BEFORE CHANGING IT, and it is prevention rather than repair: over 48 real Gradle
                // javac lines from the Elasticsearch corpus this swallowed **0** source files, because an -X option
                // happens to sit last on every one of them. The fixture found it; the corpus says it does not fire
                // here. *A list of parameter-less options records what somebody remembered; the valued table is the
                // one that has to be right, so it is the only one kept.*
                // An unknown option's VALUE, now examined on its own, is a path or a module spec and falls through
                // here harmlessly — see the --patch-module and -Akey=value controls in TestJavacGradleLine.
                LOGGER.debug("Ignoring {}", option);
            }
            ++i;
        }
        return builder.build();
    }

    private static final Set<String> VALUED_OPTIONS = Set.of("-d", "-h", "-s",
            "--encoding", "-encoding",
            "--source", "-source", "--target", "-target", "--release", "-release",
            "--module-path", "-p",
            "-classpath", "-cp", "--class-path",
            "-sourcepath", "--source-path",
            // ⚠ VALUED: `--add-modules jdk.incubator.vector`. Without it here the module name is read as a
            // source FILE, so the flag is lost AND a bogus compilation unit is added.
            "--add-modules",
            // ⚠ VALUED AND REPEATABLE: `--add-exports jdk.compiler/com.sun.tools.javac.code=ALL-UNNAMED`, once per
            // package. Absent from this table it was dropped, and the module that compiles against javac's internals
            // (maddi-java-openjdk: five of them) lost 8 of its 17 compilation units in the parse.
            "--add-exports");

    /**
     * A long option carrying its value inline. Restricted to {@code --} so that a value containing an {@code '='}
     * — {@code --patch-module java.base=some.jar}, or a {@code -Akey=value} annotation-processor option — is not
     * mistaken for one, and so a short option's separate value is left to the caller's lookahead.
     */
    private static boolean isLongOptionWithEquals(String option) {
        return option.startsWith("--") && option.indexOf('=') > 2;
    }

    private static void applyValuedOption(Builder builder, String option, String value) {
        switch (option) {
            case "-d" -> builder.destination = value;
            case "-h" -> builder.generatedHeadersDestination = value;
            case "-s" -> builder.generatedSourceFilesDestination = value;
            case "--encoding", "-encoding" -> builder.encoding = value;
            case "--source", "-source" -> builder.sourceRelease = parseJavaVersion(value);
            case "--target", "-target" -> builder.targetRelease = parseJavaVersion(value);
            case "--release", "-release" -> builder.release = parseJavaVersion(value);
            case "--module-path", "-p" -> builder.modulePath = splitPath(value);
            case "-classpath", "-cp", "--class-path" -> builder.classpath = splitPath(value);
            case "-sourcepath", "--source-path" -> builder.sourcePath = splitPath(value);
            // comma-separated, per javac's own grammar; ALL/ALL-MODULE-PATH and friends are carried through
            // unchanged -- this records what the build said, it does not interpret it
            case "--add-modules" -> builder.addModules = Arrays.stream(value.split(","))
                    .map(String::strip).filter(m -> !m.isBlank()).toList();
            // one entry per occurrence, as javac spells it: <module>/<package>=<target>[,<target>...]
            case "--add-exports" -> builder.addExports.add(value.strip());
            default -> LOGGER.debug("Ignoring parameter option {}", option);
        }
    }

    // FileSystem.getSeparator()
    /**
     * Maven's -X logs javac's arguments UNQUOTED, so a path with a space in it ("integration-tests/simple with
     * space", quarkus's own test of exactly that) arrived as several tokens: `-d .../simple` then two unknown words,
     * and main and test both wrote to ".../simple". The log alone cannot tell; the file system can. A token that
     * looks like an absolute path and whose last path element does not exist is joined with the following words
     * (none an option) when the joined element does exist. A path that exists, or a log read away from the build
     * (where nothing exists), is left as it was.
     */
    static String[] rejoinPathsWithSpaces(String[] tokens) {
        return rejoinPathsWithSpaces(tokens, File.pathSeparatorChar, Javac::exists);
    }

    /* the path separator and the file system as parameters: Windows paths are tested on every system */
    static String[] rejoinPathsWithSpaces(String[] tokens, char pathSeparator, Predicate<String> exists) {
        List<String> result = new ArrayList<>(tokens.length);
        for (int i = 0; i < tokens.length; i++) {
            String t = tokens[i];
            // repeated: a class path can hold several split paths ("…/simple with space/target/test-classes:…/simple
            // with space/target/classes"), and the first join leaves the next one's start as its last element
            while (looksLikeMissingAbsolutePath(t, pathSeparator, exists)) {
                int joined = 0;
                StringBuilder candidate = new StringBuilder(t);
                String prefix = lastElement(t, pathSeparator); // the split path so far
                for (int k = 1; k <= 8 && i + k < tokens.length && !tokens[i + k].startsWith("-"); k++) {
                    String word = tokens[i + k];
                    candidate.append(' ').append(word);
                    int c = word.indexOf(pathSeparator);
                    String path = prefix + " " + (c < 0 ? word : word.substring(0, c));
                    if (exists.test(path)) {
                        joined = k;
                        t = candidate.toString();
                        break;
                    }
                    if (c >= 0) break; // the path ended at the separator without existing
                    prefix = path;
                }
                if (joined == 0) break;
                i += joined;
            }
            result.add(t);
        }
        return result.toArray(String[]::new);
    }

    private static boolean looksLikeMissingAbsolutePath(String token, char pathSeparator, Predicate<String> exists) {
        if (token.startsWith("-")) return false;
        String last = lastElement(token, pathSeparator);
        if (!last.startsWith("/") && !WINDOWS_ABSOLUTE.matcher(last).lookingAt()) return false;
        return !exists.test(last);
    }

    /* a drive (with either slash), or a network share */
    private static final Pattern WINDOWS_ABSOLUTE = Pattern.compile("[A-Za-z]:[\\\\/]|\\\\\\\\");

    /** The last element of a path list ("a.jar:/x/simple" -> "/x/simple"). */
    private static String lastElement(String token, char pathSeparator) {
        int c = token.lastIndexOf(pathSeparator);
        return c < 0 ? token : token.substring(c + 1);
    }

    private static boolean exists(String path) {
        try {
            return Files.exists(Path.of(path));
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static List<String> splitPath(String path) {
        if ("\"\"".equals(path)) return List.of();
        return Arrays.stream(path.split(File.pathSeparator)).filter(s -> !s.isBlank()).toList();
    }

    /**
     * Two consecutive runs into one destination as one (#222). maven-compiler-plugin logs them on the quarkus
     * reactor: the same compile twice, the second with the annotation processor's generated directory added to
     * the source path ({@code kotlin-maven-invoker/target/test-classes}); and a {@code -proc:only} pass followed by
     * the real compile, {@code -proc:none}, over the generated sources too ({@code grpc-stork-recovery/target/classes}).
     * One output directory is one source set, so the paths are the union, and the options are the compile's: the
     * run that is not {@code -proc:only}, else the first.
     */
    public static Javac fold(Javac a, Javac b) {
        boolean aOnlyProcesses = "only".equals(a.annotationProcessing());
        Javac main = aOnlyProcesses && !"only".equals(b.annotationProcessing()) ? b : a;
        Javac other = main == a ? b : a;
        return new Javac(main.sourceRelease, main.targetRelease, main.release, main.destination,
                main.generatedHeadersDestination != null ? main.generatedHeadersDestination : other.generatedHeadersDestination,
                main.generatedSourceFilesDestination != null ? main.generatedSourceFilesDestination
                        : other.generatedSourceFilesDestination,
                union(main.classpath, other.classpath), union(main.modulePath, other.modulePath),
                // no source path is "infer the directories from the files", which a union with one would undo
                main.sourcePath == null || other.sourcePath == null ? null : union(main.sourcePath, other.sourcePath),
                union(main.sourceFiles, other.sourceFiles), union(main.processorPath, other.processorPath),
                main.annotationProcessing, main.encoding != null ? main.encoding : other.encoding,
                union(main.addModules, other.addModules), union(main.addExports, other.addExports),
                main.warningFlags, main.enablePreview);
    }

    private static List<String> union(List<String> first, List<String> second) {
        if (first == null) return second;
        if (second == null) return first;
        Set<String> all = new LinkedHashSet<>(first);
        all.addAll(second);
        return List.copyOf(all);
    }
}
