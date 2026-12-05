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

package io.codelaser.maddi.cst.api.element;

import io.codelaser.maddi.cst.api.info.InfoMapView;

/**
 * A source-position range describing where a CST element appears in source.
 * <p>
 * Coordinates are 1-based line numbers and 1-based column positions.
 * A {@code Source} is attached to every {@link Element} for error reporting and IDE navigation;
 * it may optionally carry {@link DetailedSources} with fine-grained positions for individual
 * tokens within the element.
 * <p>
 * The special sentinel returned by {@link #isNoSource()} signals that no position information
 * is available (e.g. for synthesised or predefined elements).
 */
public interface Source extends Comparable<Source> {

    /** Returns {@code true} for the sentinel that represents the absence of source information. */
    boolean isNoSource();

    /** Returns the 1-based line number where this element begins. */
    int beginLine();

    /** Returns the 1-based column position where this element begins. */
    int beginPos();

    /** Returns the 1-based line number where this element ends. */
    int endLine();

    /** Returns the 1-based column position where this element ends (inclusive). */
    int endPos();

    /**
     * Returns the hierarchical index of this statement within its enclosing block
     * (e.g. {@code "0.1.2"}). Only meaningful for statements; returns {@code null} or {@code "-"} otherwise.
     */
    String index();

    /**
     * The file this element was declared in, where that is not its compilation unit's; {@code null} (the default)
     * where it is, which is every element of a Java or Kotlin source.
     * <p>
     * It represents the members of C# partial types: a C# type can be declared in several files, each declaring some
     * of its members, while a {@link io.codelaser.maddi.cst.api.info.TypeInfo} has one compilation unit. Each member
     * still lives in exactly one file, so a member's source names its file here, and whatever its body contains is in
     * that file too. Who shows an element's position (an IDE) takes the first URI found from the element outwards (a
     * parameter's method, a member's type) and the compilation unit's only when there is none.
     * <p>
     * Not part of {@link #equals}, {@link #hashCode} or {@link #compareTo}, as {@link #index()} is not.
     */
    default java.net.URI uri() {
        return null;
    }

    /** Returns a copy of this source declared in the given file; {@code null} for its compilation unit's. */
    default Source withUri(java.net.URI uri) {
        throw new UnsupportedOperationException();
    }

    /** Returns {@code true} if this source originates from a compiled {@code .class} file rather than parsed source. */
    boolean isCompiledClass();

    /** Returns fine-grained token-level source positions, or {@code null} if not available. */
    DetailedSources detailedSources();

    /** Returns the combination of this source and {@code other}, based on concatenation of sources. */
    Source max(Source other);

    /**
     * Returns the character span on a single line, or {@link Integer#MAX_VALUE} if the
     * element spans multiple lines.
     */
    default int posDiff() {
        if (beginLine() == endLine()) {
            return endPos() - beginPos() + 1;
        }
        return Integer.MAX_VALUE;
    }

    /** Returns a copy of this source with a different begin column. */
    Source withBeginPos(int beginPos);

    /** Returns a copy of this source with a different end column. */
    Source withEndPos(int endPos);

    /**
     * This source for a rewired element: its detailed sources keyed by the rewired objects (see
     * {@link DetailedSources#rewire}). Itself when it has no detailed sources.
     */
    default Source rewire(InfoMapView infoMap) {
        DetailedSources detailedSources = detailedSources();
        if (detailedSources == null) return this;
        DetailedSources rewired = detailedSources.rewire(infoMap);
        return rewired == detailedSources ? this : withDetailedSources(rewired);
    }

    /** Returns a copy of this source with the given detailed sources replacing any existing ones. */
    Source withDetailedSources(DetailedSources detailedSources);

    /** Returns a copy of this source with the given detailed sources merged into any existing ones. */
    Source mergeDetailedSources(DetailedSources detailedSources);

    /** Returns a short {@code "line-col"} string for logging purposes. */
    default String compact() {
        return beginLine() + "-" + beginPos();
    }

    /** Returns a {@code "beginLine-beginCol:endLine-endCol"} string for logging purposes. */
    default String compact2() {
        return beginLine() + "-" + beginPos() + ":" + endLine() + "-" + endPos();
    }

    /** Returns a copy of this source with the given statement index. */
    Source withIndex(String newIndex);

    /** Returns {@code true} if the given {@code line}:{@code pos} coordinate falls inside this range. */
    default boolean isContainedIn(int line, int pos) {
        if (line > beginLine() && line < endLine()) return true;
        if (line < beginLine() || line > endLine()) return false;
        if (line == beginLine() && line == endLine()) return beginPos() <= pos && pos <= endPos();
        if (line == beginLine()) return beginPos() <= pos;
        return pos <= endPos();
    }

    /** Returns the number of source lines spanned by this element. */
    default int lines() {
        return endLine() - beginLine() + 1;
    }

    default Source ofIndex(String string, int from, int toExcl) {
        throw new UnsupportedOperationException();
    }

}
