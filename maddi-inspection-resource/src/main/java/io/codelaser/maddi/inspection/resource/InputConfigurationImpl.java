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

package io.codelaser.maddi.inspection.resource;

import java.net.URI;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import io.codelaser.maddi.annotation.Container;
import io.codelaser.maddi.annotation.Fluent;
import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.inspection.api.resource.BuildFiles;
import io.codelaser.maddi.inspection.api.resource.InputConfiguration;

public record InputConfigurationImpl(Path workingDirectory,
                                     List<SourceSet> sourceSets,
                                     List<SourceSet> classPathParts,
                                     Path alternativeJREDirectory,
                                     int sourceRelease,
                                     BuildFiles buildFiles) implements InputConfiguration {

    /** Without build files: nothing declared ({@link BuildFiles}). */
    public InputConfigurationImpl(Path workingDirectory, List<SourceSet> sourceSets, List<SourceSet> classPathParts,
                                  Path alternativeJREDirectory, int sourceRelease) {
        this(workingDirectory, sourceSets, classPathParts, alternativeJREDirectory, sourceRelease, null);
    }

    @Override
    public InputConfiguration withBuildFiles(BuildFiles buildFiles) {
        return new InputConfigurationImpl(workingDirectory, sourceSets, classPathParts, alternativeJREDirectory,
                sourceRelease, buildFiles);
    }

    public static final String MAVEN_MAIN = "src/main/java";
    public static final String MAVEN_TEST = "src/test/java";

    public static final String[] DEFAULT_MODULES = {
            "jmod:java.base",
            "jmod:java.datatransfer",
            "jmod:java.desktop",
            "jmod:java.logging",
            "jmod:java.net.http",
            "jmod:java.sql",
            "jmod:java.xml",
    };
    public static final String[] DEFAULT_MODULES_WITHOUT_PREFIX = {
            "java.base",
            "java.datatransfer",
            "java.desktop",
            "java.logging",
            "java.net.http",
            "java.sql",
            "java.xml",
    };

    static final String NL_TAB = "\n    ";

    @Override
    public InputConfiguration withDefaultModules() {
        Stream<SourceSet> defaultModuleStream = Arrays.stream(DEFAULT_MODULES).map(mod ->
                new SourceSetImpl.Builder().setName(mod).setUri(URI.create(mod))
                        .setExternalLibrary(true).setPartOfJdk(true).setModule(true).build());
        return new InputConfigurationImpl(workingDirectory, sourceSets, Stream.concat(classPathParts.stream(),
                defaultModuleStream).toList(), alternativeJREDirectory, sourceRelease, buildFiles);
    }

    @Override
    public InputConfiguration withMaddiSupportFromClasspath() {
        return withSupportFromClasspath(Map.of("maddiSupport", "io/codelaser/maddi/annotation"));
    }


    @Override
    public InputConfiguration withSupportFromClasspath(Map<String, String> sourceSetNameToPackageDir) {
        List<SourceSet> support = sourceSetNameToPackageDir.entrySet().stream().map(e ->
                (SourceSet) new SourceSetImpl.Builder()
                        .setName(e.getKey())
                        .setUri(URI.create("jar-on-classpath:" + e.getValue()))
                        .setLibrary(true).setExternalLibrary(true)
                        .build()).toList();
        List<SourceSet> modifiedSourceSets = sourceSets.stream().map(set ->
                        set.withDependencies(Stream.concat(set.dependencies().stream(), support.stream())
                                .toList()))
                .toList();
        return new InputConfigurationImpl(workingDirectory, modifiedSourceSets,
                Stream.concat(classPathParts.stream(), support.stream()).toList(),
                alternativeJREDirectory, sourceRelease, buildFiles);
    }

    @Override
    public List<SourceSet> findMostLikelySourceSet(String name) {
        List<SourceSet> exact = Stream.concat(classPathParts.stream(), sourceSets.stream())
                .filter(sourceSet -> sourceSet.name().equals(name))
                .toList();
        if (exact.size() == 1) return exact;
        return Stream.concat(classPathParts.stream(), sourceSets.stream())
                .filter(sourceSet -> sourceSet.name().contains(name))
                .toList();
    }

    @Override
    public String toString() {
        return "InputConfiguration:" +
               NL_TAB + "sourcesSets=" + sourceSets +
               NL_TAB + "classPathParts=" + classPathParts +
               NL_TAB + "alternativeJREDirectory=" + (alternativeJREDirectory == null ? "<default>"
                : alternativeJREDirectory) +
               NL_TAB + "sourceRelease=" + (sourceRelease <= 0 ? "<running JDK>" : sourceRelease);
    }

    private record SourceSetNamePath(String name, String path) {
    }

    @Container
    public static class Builder implements InputConfiguration.Builder {
        private final List<SourceSet> sourceSets = new ArrayList<>();
        private final List<SourceSet> classPathParts = new ArrayList<>();
        private final List<SourceSetNamePath> sourceDirs = new ArrayList<>();
        private final List<SourceSetNamePath> testSourceDirs = new ArrayList<>();
        private final List<String> classPathStringParts = new ArrayList<>();
        private final List<String> runtimeClassPathParts = new ArrayList<>();
        private final List<String> testClassPathParts = new ArrayList<>();
        private final List<String> testRuntimeClassPathParts = new ArrayList<>();

        private final Set<String> restrictSourceToPackages = new HashSet<>();
        private final Set<String> restrictTestSourceToPackages = new HashSet<>();

        private String workingDirectory;
        private String alternativeJREDirectory;
        // <= 0 means "not known": the parse then uses the release of the JDK it runs on. See
        // InputConfiguration.sourceRelease() for why that default is dangerous rather than merely imprecise.
        private int sourceRelease;
        private String sourceEncoding;

        public InputConfiguration build() {
            Charset sourceCharset = sourceEncoding == null ? StandardCharsets.UTF_8 : Charset.forName(sourceEncoding);

            for (String cpp : classPathStringParts) {
                String cppName = removeJmod(cpp);
                boolean jmod = isJmod(cpp);
                classPathParts.add(new SourceSetImpl.Builder()
                        .setName(cppName)
                        .setUri(createURI(cpp))
                        .setLibrary(true)
                        .setExternalLibrary(true)
                        .setPartOfJdk(jmod)
                        .setModule(jmod)
                        .build());
            }
            for (String cpp : runtimeClassPathParts) {
                String cppName = removeJmod(cpp);
                boolean jmod = isJmod(cpp);
                classPathParts.add(new SourceSetImpl.Builder()
                        .setName(cppName)
                        .setUri(createURI(cpp))
                        .setLibrary(true)
                        .setExternalLibrary(true)
                        .setPartOfJdk(jmod)
                        .setModule(jmod)
                        .setRuntimeOnly(true)
                        .build());
            }
            for (String cpp : testClassPathParts) {
                String cppName = removeJmod(cpp);
                boolean jmod = isJmod(cpp);
                classPathParts.add(new SourceSetImpl.Builder()
                        .setName(cppName)
                        .setUri(createURI(cpp))
                        .setLibrary(true)
                        .setExternalLibrary(true)
                        .setPartOfJdk(jmod)
                        .setModule(jmod)
                        .setTest(true)
                        .build());
            }
            for (String cpp : testRuntimeClassPathParts) {
                String cppName = removeJmod(cpp);
                boolean jmod = isJmod(cpp);
                classPathParts.add(new SourceSetImpl.Builder()
                        .setName(cppName)
                        .setUri(createURI(cpp))
                        .setLibrary(true)
                        .setExternalLibrary(true)
                        .setPartOfJdk(jmod)
                        .setModule(jmod)
                        .setRuntimeOnly(true)
                        .setTest(true)
                        .build());
            }
            for (SourceSetNamePath sourceDir : sourceDirs) {
                List<SourceSet> allDependencies = Stream.concat(classPathParts.stream(),
                        sourceSets.stream()).toList();
                URI uri = createURI(sourceDir.path);
                List<Path> list = uri.getScheme().equals("file") ? List.of(Path.of(sourceDir.path)) : List.of();
                sourceSets.add(new SourceSetImpl.Builder()
                        .setName(sourceDir.name)
                        .setSourceDirectories(list)
                        .setUri(uri)
                        .setSourceEncoding(sourceCharset)
                        .setRestrictToPackages(restrictSourceToPackages)
                        .setDependencies(allDependencies)
                        .build());
            }
            for (SourceSetNamePath sourceDir : testSourceDirs) {
                List<SourceSet> allDependencies = Stream.concat(classPathParts.stream(),
                        sourceSets.stream()).toList();
                URI uri = createURI(sourceDir.path);
                List<Path> list = uri.getScheme().equals("file") ? List.of(Path.of(sourceDir.path)) : List.of();
                sourceSets.add(new SourceSetImpl.Builder()
                        .setName(sourceDir.name)
                        .setSourceDirectories(list)
                        .setUri(uri)
                        .setSourceEncoding(sourceCharset)
                        .setTest(true)
                        // CodeLaser/maddi#201: the test sources had the main restriction, and
                        // --test-source-packages was read and never used. Without a test list, the main one still
                        // applies, as before.
                        .setRestrictToPackages(restrictTestSourceToPackages.isEmpty()
                                ? restrictSourceToPackages : restrictTestSourceToPackages)
                        .setDependencies(allDependencies)
                        .build());
            }
            return new InputConfigurationImpl(workingDirectory == null || workingDirectory.isBlank()
                    ? Path.of(".") : Path.of(workingDirectory),
                    List.copyOf(sourceSets), List.copyOf(classPathParts),
                    alternativeJREDirectory == null || alternativeJREDirectory.isBlank()
                            ? null : Path.of(alternativeJREDirectory),
                    sourceRelease);
        }

        // so that InputConfiguration.javaBase() recognizes the java.base java module
        // when DEFAULT_MODULES is used in a test setup
        private String removeJmod(String cpp) {
            if (cpp.startsWith("jmod:")) return cpp.substring(5);
            int lastIndex = WINDOWS_DRIVE.matcher(cpp).lookingAt()
                    ? Math.max(cpp.lastIndexOf('/'), cpp.lastIndexOf('\\')) : cpp.lastIndexOf('/');
            if (lastIndex >= 0 && cpp.endsWith(".jar")) {
                return cpp.substring(lastIndex + 1);
            }
            return cpp;
        }

        private static final Pattern SCHEME = Pattern.compile("([A-Za-z-]+):.+");

        private static final Pattern WINDOWS_DRIVE = Pattern.compile("[A-Za-z]:[\\\\/]");

        static URI createURI(String path) {
            // C:\x is file:/C:/x, not a URI with the scheme C
            if (WINDOWS_DRIVE.matcher(path).lookingAt()) return createURI("/" + path.replace('\\', '/'));
            if (SCHEME.matcher(path).matches()) {
                return URI.create(path);
            }
            try {
                return URI.create("file:" + path);
            } catch (IllegalArgumentException e) {
                // a path with a space (quarkus's "simple with space"): percent-encoded, the same URI otherwise
                try {
                    return new URI("file", null, path, null);
                } catch (java.net.URISyntaxException e2) {
                    throw new IllegalArgumentException("Cannot make a file URI of " + path, e2);
                }
            }
        }

        private static boolean isJmod(String classPathPart) {
            return classPathPart.startsWith("jmod:");
        }

        @Override
        public Builder setWorkingDirectory(String workingDirectory) {
            this.workingDirectory = workingDirectory;
            return this;
        }

        @Override
        public Builder addSourceSets(SourceSet... sourceSets) {
            this.sourceSets.addAll(Arrays.asList(sourceSets));
            return this;
        }

        @Override
        public Builder addClassPathParts(SourceSet... classPathParts) {
            this.classPathParts.addAll(Arrays.asList(classPathParts));
            return this;
        }

        @Override
        public Builder addClassPathParts(Collection<SourceSet> classPathParts) {
            this.classPathParts.addAll(classPathParts);
            return this;
        }

        @Override
        public Builder addSourceSets(Collection<SourceSet> sourceSets) {
            this.sourceSets.addAll(sourceSets);
            return this;
        }

        @Override
        @Fluent
        public Builder addSources(String... sources) {
            Arrays.stream(sources).forEach(s -> sourceDirs.add(new SourceSetNamePath(s, s)));
            return this;
        }

        @Override
        @Fluent
        public Builder addSource(String sourceSetName, String sourceSetPath) {
            sourceDirs.add(new SourceSetNamePath(sourceSetName, sourceSetPath));
            return this;
        }

        @Override
        @Fluent
        public Builder addTestSources(String... sources) {
            Arrays.stream(sources).forEach(s -> testSourceDirs.add(new SourceSetNamePath(s, s)));
            return this;
        }

        @Override
        @Fluent
        public Builder addTestSource(String sourceSetName, String sourceSetPath) {
            testSourceDirs.add(new SourceSetNamePath(sourceSetName, sourceSetPath));
            return this;
        }

        @Override
        @Fluent
        public Builder addClassPath(String... sources) {
            classPathStringParts.addAll(Arrays.asList(sources));
            return this;
        }

        @Fluent
        @Override
        public Builder addJmodToClassPath(String... sources) {
            classPathStringParts.addAll(Arrays.stream(sources).map(s -> "jmod:" + s).toList());
            return this;
        }

        @Override
        @Fluent
        public Builder addRuntimeClassPath(String... sources) {
            runtimeClassPathParts.addAll(Arrays.asList(sources));
            return this;
        }

        @Override
        @Fluent
        public Builder addTestClassPath(String... sources) {
            testClassPathParts.addAll(Arrays.asList(sources));
            return this;
        }

        @Override
        @Fluent
        public Builder addTestRuntimeClassPath(String... sources) {
            testRuntimeClassPathParts.addAll(Arrays.asList(sources));
            return this;
        }

        @Override
        @Fluent
        public Builder setAlternativeJREDirectory(String alternativeJREDirectory) {
            this.alternativeJREDirectory = alternativeJREDirectory;
            return this;
        }

        @Override
        @Fluent
        public Builder setSourceRelease(int sourceRelease) {
            this.sourceRelease = sourceRelease;
            return this;
        }

        @Override
        @Fluent
        public Builder setSourceEncoding(String sourceEncoding) {
            this.sourceEncoding = sourceEncoding;
            return this;
        }

        @Override
        @Fluent
        public Builder addRestrictSourceToPackages(String... packages) {
            restrictSourceToPackages.addAll(Arrays.asList(packages));
            return this;
        }

        @Override
        @Fluent
        public Builder addRestrictTestSourceToPackages(String... packages) {
            restrictTestSourceToPackages.addAll(Arrays.asList(packages));
            return this;
        }
    }
}
