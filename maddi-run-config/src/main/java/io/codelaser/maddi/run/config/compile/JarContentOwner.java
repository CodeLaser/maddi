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

package io.codelaser.maddi.run.config.compile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Which compile destination a packaged jar was built from, decided by what the jar CONTAINS rather than by its
 * name or its directory.
 *
 * <p>⛔ <b>NAME AND PATH ARE CONVENTIONS, AND ANT HAS NEITHER.</b> {@link CompileListToSourceSets} maps a jar to a
 * sibling source set by path (maven's {@code target/}) and by name (gradle's {@code build/libs/<module>-1.0.jar}).
 * Cassandra's Ant build broke both at once (2026-09-18):
 * <ul>
 *   <li>the root build unit is called {@code cassandra}, so the name rule claimed {@code cassandra-accord-*.jar}
 *       and {@code cassandra-driver-core-*.jar} — third-party libraries Ant copies into {@code build/lib/jars},
 *       inside the build root — for {@code cassandra/main}. A claimed jar is never made a library, so both left
 *       the parse, and with them every {@code accord.*} type ~200 main files import;</li>
 *   <li>the unit tests compile against {@code build/apache-cassandra-7.0-SNAPSHOT.jar}, which neither rule maps to
 *       {@code build/classes/main}; it became a library, so the whole of main entered the parse twice, once from
 *       source and once from bytecode.</li>
 * </ul>
 *
 * <p>When the jar and the destinations exist on disk, their contents answer the question exactly: a jar is a
 * destination's output iff most of its class files are that destination's class files. When they do not exist
 * (a compile log read away from its build, or a unit-test fixture) the answer is {@link Optional#empty()} and
 * the caller keeps its naming rules — this can only correct them, never replace them with a guess.
 */
class JarContentOwner {
    private static final Logger LOGGER = LoggerFactory.getLogger(JarContentOwner.class);

    /** A jar whose class files are mostly (more than half) in one destination belongs to it. */
    private static final double MAJORITY = 0.5;

    private final List<String> destinations;
    private final Map<String, Integer> classCount = new HashMap<>();
    private Map<String, List<String>> destinationsByClassFile;

    JarContentOwner(Collection<String> destinations) {
        this.destinations = List.copyOf(new LinkedHashSet<>(destinations));
    }

    /**
     * {@code Optional.empty()}: the contents cannot decide (jar unreadable, or no destination exists on disk).
     * {@code Optional.of(Owner.NONE)}: they decide that the jar belongs to no destination.
     */
    Optional<Owner> ownerOf(String jar) {
        Map<String, List<String>> index = index();
        if (index.isEmpty()) return Optional.empty();
        List<String> classFiles = classFiles(jar);
        if (classFiles == null || classFiles.isEmpty()) return Optional.empty();
        Map<String, Integer> hits = new HashMap<>();
        for (String classFile : classFiles) {
            for (String destination : index.getOrDefault(classFile, List.of())) {
                hits.merge(destination, 1, Integer::sum);
            }
        }
        // ⚠ ONE CLASS FILE CAN LIVE IN SEVERAL DESTINATIONS: cassandra's unit-test javac recompiles the simulator
        // sources, so build/test/classes holds every class of simulator-asm.jar too. Of the destinations holding
        // most of the jar, the jar's own is the one it covers most completely.
        return Optional.of(hits.entrySet().stream()
                .filter(e -> e.getValue() > MAJORITY * classFiles.size())
                .max(Comparator.comparingDouble(e -> (double) e.getValue() / classCount.get(e.getKey())))
                .map(e -> new Owner(e.getKey()))
                .orElse(Owner.NONE));
    }

    /**
     * The destinations that hold at least one of the jar's class files, most first; empty when the contents cannot
     * tell or no destination contributed. Asked of a jar that {@link #ownerOf} gives to no destination: a SHADED jar
     * (pulsar-client-shaded) bundles several destinations' classes unrelocated beside third-party code of its own,
     * so none of them is the majority, and yet each of them is in it.
     */
    List<String> contributorsOf(String jar) {
        Map<String, List<String>> index = index();
        if (index.isEmpty()) return List.of();
        List<String> classFiles = classFiles(jar);
        if (classFiles == null) return List.of();
        Map<String, Integer> hits = new HashMap<>();
        for (String classFile : classFiles) {
            for (String destination : index.getOrDefault(classFile, List.of())) {
                hits.merge(destination, 1, Integer::sum);
            }
        }
        return hits.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .map(Map.Entry::getKey).toList();
    }

    /**
     * The OTHER destinations a jar owned by {@code owner} holds classes of: the fewest destinations that together
     * hold every class file of the jar that some destination holds and the owner does not, most first.
     *
     * <p>⛔ <b>A MAJORITY IS NOT ALL OF IT.</b> Caffeine's jar (2026-12-15) packages {@code build/classes/java/main}
     * (207 classes) and {@code build/classes/java/codeGen} (528 generated node classes); codeGen is the majority and
     * owns the jar. guava compiled against that jar alone, so javac saw {@code Caffeine} and {@code Cache} through
     * it -- and with the owner as guava's only dependency the parse could not resolve them.
     *
     * <p>⚠ Only class files the owner does NOT hold count, and each is counted once: cassandra's unit tests recompile
     * every class of simulator-asm.jar into build/test/classes, and a destination that merely repeats the owner's
     * classes is not a second source of the jar.
     */
    List<String> othersOf(String jar, String owner) {
        Map<String, List<String>> index = index();
        if (index.isEmpty()) return List.of();
        List<String> classFiles = classFiles(jar);
        if (classFiles == null) return List.of();
        Map<String, Set<String>> heldBy = new HashMap<>();
        for (String classFile : classFiles) {
            List<String> holders = index.getOrDefault(classFile, List.of());
            if (holders.contains(owner)) continue;
            for (String destination : holders) {
                heldBy.computeIfAbsent(destination, d -> new HashSet<>()).add(classFile);
            }
        }
        List<String> result = new ArrayList<>();
        Set<String> covered = new HashSet<>();
        while (true) {
            String best = null;
            int bestCount = 0;
            for (Map.Entry<String, Set<String>> e : new TreeMap<>(heldBy).entrySet()) {
                int count = (int) e.getValue().stream().filter(c -> !covered.contains(c)).count();
                if (count > bestCount) {
                    best = e.getKey();
                    bestCount = count;
                }
            }
            if (best == null) return result;
            result.add(best);
            covered.addAll(heldBy.remove(best));
        }
    }

    /** The owning destination, or {@code null} for {@link #NONE}. */
    record Owner(String destination) {
        static final Owner NONE = new Owner(null);
    }

    private Map<String, List<String>> index() {
        if (destinationsByClassFile == null) {
            destinationsByClassFile = new HashMap<>();
            for (String destination : destinations) {
                Path root = Path.of(destination);
                if (!Files.isDirectory(root)) continue;
                try (Stream<Path> walk = Files.walk(root)) {
                    walk.filter(p -> p.toString().endsWith(".class")).forEach(p -> {
                        destinationsByClassFile.computeIfAbsent(root.relativize(p).toString().replace('\\', '/'),
                                k -> new ArrayList<>(1)).add(destination);
                        classCount.merge(destination, 1, Integer::sum);
                    });
                } catch (IOException | RuntimeException e) {
                    LOGGER.warn("Cannot index class files of {}: {}", destination, e.toString());
                }
            }
        }
        return destinationsByClassFile;
    }

    private static List<String> classFiles(String jar) {
        if (!Files.isRegularFile(Path.of(jar))) return null;
        try (ZipFile zip = new ZipFile(jar)) {
            return zip.stream().map(ZipEntry::getName)
                    .filter(n -> n.endsWith(".class") && !n.startsWith("META-INF/"))
                    .toList();
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Cannot read {} to decide which source set built it: {}", jar, e.toString());
            return null;
        }
    }
}
