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

package io.codelaser.maddi.cst.api.info;

import java.util.List;
import java.util.stream.Stream;

import io.codelaser.maddi.annotation.Fluent;
import io.codelaser.maddi.cst.api.element.Comment;
import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.element.Element;
import io.codelaser.maddi.cst.api.element.JavaDoc;
import io.codelaser.maddi.cst.api.element.Source;
import io.codelaser.maddi.cst.api.expression.AnnotationExpression;
import io.codelaser.maddi.cst.api.translate.TranslationMap;

/**
 * Base interface for all named, inspectable program elements: types, methods, fields, and parameters.
 * <p>
 * An {@code Info} object progresses through two lifecycle phases, both managed through its
 * {@link Builder}: <em>inspection</em> (structural data populated from source or bytecode,
 * finalised by {@link Builder#commit()}, queried via {@link #hasBeenInspected()}) and
 * <em>analysis</em> (semantic properties attached by the analyzer, queried via
 * {@link #hasBeenAnalyzed()}).
 * <p>
 * <b>Identity invariant.</b> Once inspected, an {@code Info} is immutable, and there is exactly one
 * instance per (fully-qualified name, source set): no part of the system should ever hold two distinct
 * {@code Info} objects for the same element. Consequently {@code Info} objects are meant to be compared
 * by identity ({@code ==}). The value-based {@link Object#equals(Object) equals()}/{@code hashCode()}
 * implementations (keyed on fully-qualified name and source set) are a consistency backstop that happens
 * to agree with identity; they are not the contract. Any component that creates {@code Info} objects
 * (a parser, a type loader) is responsible for de-duplicating to a single instance per name and source
 * set.
 */
public interface Info extends Element {

    /**
     * Returns {@code true} once the builder has been committed and all structural data is frozen.
     */
    boolean hasBeenInspected();

    /**
     * Returns a short type-discriminator string ({@code "type"}, {@code "method"},
     * {@code "field"}, {@code "parameter"}, {@code "typeParameter"}, {@code "module"}).
     */
    String info();

    /**
     * The access this element is declared with: its modifier, or the language's default where it has none (an
     * interface's member is public). For a member that is its own, whatever its type's: a {@code public} method of a
     * {@code private} nested class is public here. For a type, the narrowest of its own and of the types enclosing it.
     * What code outside the element can reach is {@link #effectiveAccess()}.
     */
    Access access();

    /**
     * From where outside its own declaration this element can be used: the narrowest of its {@link #access()} and
     * that of everything it is declared in. A {@code public} method of a {@code private} nested class is private; a
     * constant of a package-private interface is package-private. The same as {@link #access()} for what is declared
     * in nothing.
     */
    default Access effectiveAccess() {
        return access();
    }

    /**
     * Returns the compilation unit that directly or transitively owns this element.
     */
    CompilationUnit compilationUnit();

    /**
     * The file this element is declared in: the first {@link Source#uri()} from the element outwards (a parameter's
     * method, a member's type, a nested type's enclosing type), else its compilation unit's URI. For a Java or Kotlin
     * element that is always its compilation unit's. It differs for a member of a C# partial type declared in another
     * file than the type's compilation unit; a statement or expression of a body is in its member's file. What shows
     * an element's position, an IDE or a culprit chain, asks this rather than {@code compilationUnit().uri()}.
     */
    default java.net.URI declaredIn() {
        Source source = source();
        if (source != null && source.uri() != null) return source.uri();
        Info outer = switch (this) {
            case ParameterInfo pi -> pi.methodInfo();
            case TypeInfo ti -> ti.compilationUnitOrEnclosingType().isRight()
                    ? ti.compilationUnitOrEnclosingType().getRight() : null;
            default -> typeInfo();
        };
        if (outer != null && outer != this) return outer.declaredIn();
        CompilationUnit compilationUnit = compilationUnit();
        return compilationUnit == null ? null : compilationUnit.uri();
    }

    /**
     * This element is declared in a source file that was parsed: the program's own code, which can be edited. False
     * for an element of the JDK or of a library on the class path, and for one without a compilation unit or a
     * source set (a primitive, a type that could not be loaded): see {@link CompilationUnit#externalLibrary()} and
     * {@link CompilationUnit#partOfJdk()}, both asked, as a source set states the two separately.
     */
    default boolean parsedFromSource() {
        CompilationUnit compilationUnit = compilationUnit();
        return compilationUnit != null && !compilationUnit.externalLibrary() && !compilationUnit.partOfJdk();
    }

    /**
     * Returns the unqualified name, e.g. {@code "ArrayList"} or {@code "add"}.
     */
    String simpleName();

    /**
     * Returns the fully qualified name, e.g. {@code "java.util.ArrayList"} or
     * {@code "java.util.ArrayList.add(java.lang.Object)"}.
     */
    String fullyQualifiedName();

    /**
     * Returns a unique identifier for this element.
     * <p>
     * Fully qualified names of fields can be misinterpreted; in a codebase spanning multiple source sets,
     * multiple types can have the same fully qualified name, etc. This format allows no ambiguity.
     * <p>
     * Format rules: a {@code ::} prefix carries the source-set name; enclosed types are separated by a
     * DOT (e.g. {@code main::a.b.X.Y}) — a simple name cannot contain a dot, so the separator is not
     * needed to tell them apart; a field is separated from its owner by {@code :}; type parameters are
     * enclosed in {@code []}. (This said {@code $} until 2026-08-05 and never matched the implementation:
     * see {@code TypeInfoImpl.descriptor}. {@code $} is the separator of the refactor DSL's glob grammar,
     * which is a different thing on a different layer.)
     */
    String descriptor();

    /**
     * Returns {@code true} if this element was generated by the compiler rather than written in source.
     */
    boolean isSynthetic();

    /**
     * Returns the type that directly owns this element.
     * For a {@link TypeInfo} this returns {@code this}.
     */
    TypeInfo typeInfo();

    /**
     * Returns {@code true} once semantic-analysis properties have been attached to this element.
     */
    boolean hasBeenAnalyzed();

    /**
     * Returns the JavaDoc comment attached to this element, or {@code null} if absent.
     */
    JavaDoc javaDoc();

    /**
     * Returns translated copies of this element as described by {@code translationMap}.
     * The list typically contains a single element; it may be empty if the element is dropped by the map.
     */
    List<? extends Info> translate(TranslationMap translationMap);

    /**
     * Builder for constructing and finalising an {@link Info} element during the inspection phase.
     */
    interface Builder<B extends Builder<?>> extends Element.Builder<B> {

        /**
         * Streams the annotations accumulated in the builder so far.
         */
        Stream<AnnotationExpression> annotationStream();

        /**
         * Returns the comments accumulated in the builder so far.
         */
        List<Comment> comments();

        /**
         * Sets the visibility of the element being built.
         */
        @Fluent
        B setAccess(Access access);

        /**
         * Replaces the annotation at the given index.
         */
        @Fluent
        B setAnnotationExpression(int index, AnnotationExpression annotationExpression);

        /**
         * Returns the annotation whose type has the given fully qualified name,
         * or {@code null} if no such annotation is present.
         */
        AnnotationExpression haveAnnotation(String fullyQualifiedName);

        /**
         * Marks the element as compiler-generated ({@link Info#isSynthetic()} will return {@code true}).
         */
        @Fluent
        B setSynthetic(boolean synthetic);

        /**
         * Returns {@code true} if {@link #commit()} has already been called.
         */
        boolean hasBeenCommitted();

        /**
         * Derives and sets the effective access level from the accumulated modifiers.
         * Call this once all modifier-setting calls are done, before {@link #commit()}.
         */
        @Fluent
        B computeAccess();

        /**
         * Attaches a JavaDoc comment to the element being built.
         */
        @Fluent
        B setJavaDoc(JavaDoc javaDoc);

        /**
         * Finalises inspection, freezing all structural data.
         * After this call {@link Info#hasBeenInspected()} returns {@code true}.
         */
        void commit();
    }

}
