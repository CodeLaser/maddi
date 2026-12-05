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
package io.codelaser.maddi.inspection.api.frontend;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;
import java.util.stream.Stream;

import io.codelaser.maddi.cst.api.element.SourceSet;

/**
 * The front ends of a directory ({@code -Dmaddi.frontends=<dir>}): each subdirectory one front end, its jars in a class
 * loader of their own whose parent is the host's, so that two front ends never see each other's classes while both
 * build the host's CST. A subdirectory without a front end is reported, not skipped silently.
 */
public final class SourceFrontEnds {

    /** The system property naming the directory. */
    public static final String PROPERTY = "maddi.frontends";

    /** A front end and the directory it was loaded from. */
    public record Loaded(SourceFrontEnd frontEnd, Path home) {
    }

    private final List<Loaded> loaded;
    private final List<String> problems;

    private SourceFrontEnds(List<Loaded> loaded, List<String> problems) {
        this.loaded = List.copyOf(loaded);
        this.problems = List.copyOf(problems);
    }

    /** None: the system property is not set. */
    public static final SourceFrontEnds NONE = new SourceFrontEnds(List.of(), List.of());

    /** The front ends of the directory {@link #PROPERTY} names; {@link #NONE} when it names none. */
    public static SourceFrontEnds fromSystemProperty() {
        String dir = System.getProperty(PROPERTY);
        return dir == null || dir.isBlank() ? NONE : load(Path.of(dir));
    }

    public static SourceFrontEnds load(Path dir) {
        List<Loaded> loaded = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        if (!Files.isDirectory(dir)) {
            return new SourceFrontEnds(loaded, List.of("front-end directory " + dir + " does not exist"));
        }
        try (Stream<Path> homes = Files.list(dir)) {
            for (Path home : homes.filter(Files::isDirectory).sorted().toList()) {
                List<URL> jars = jars(home);
                if (jars.isEmpty()) {
                    problems.add("front-end directory " + home + " holds no jar");
                    continue;
                }
                ClassLoader loader = new URLClassLoader("front end " + home.getFileName(), jars.toArray(URL[]::new),
                        SourceFrontEnds.class.getClassLoader());
                int before = loaded.size();
                for (SourceFrontEnd frontEnd : ServiceLoader.load(SourceFrontEnd.class, loader)) {
                    loaded.add(new Loaded(frontEnd, home));
                }
                if (loaded.size() == before) problems.add("front-end directory " + home + " holds no front end");
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return new SourceFrontEnds(loaded, problems);
    }

    private static List<URL> jars(Path home) throws IOException {
        try (Stream<Path> files = Files.list(home)) {
            return files.filter(p -> p.getFileName().toString().endsWith(".jar")).sorted().map(p -> {
                try {
                    return p.toUri().toURL();
                } catch (MalformedURLException e) {
                    throw new IllegalStateException(e);
                }
            }).toList();
        }
    }

    public List<Loaded> loaded() {
        return loaded;
    }

    /** What went wrong while loading, for the user: a directory without a front end, say. */
    public List<String> problems() {
        return problems;
    }

    /** The first front end that claims the source set; null when none does (it is Java's). */
    public Loaded claiming(SourceSet sourceSet, Path workingDirectory) {
        for (Loaded l : loaded) {
            if (l.frontEnd().claims(sourceSet, workingDirectory)) return l;
        }
        return null;
    }
}
