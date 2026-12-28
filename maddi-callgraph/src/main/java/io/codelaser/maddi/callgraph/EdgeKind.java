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

package io.codelaser.maddi.callgraph;

/**
 * What an edge of the call graph means, where its weight in {@link ComputeCallGraph} only says how strong it is
 * (CodeLaser/maddi-mod#337). Each kind adds to exactly one lane of that weight, so that the weight can be computed from
 * the counts per kind ({@link EdgeKinds#weight()}), and not the other way round.
 * <p>
 * Every edge points from what depends to what it depends on, <b>also a member's access to a field of its own type</b>,
 * which the graph itself stores backwards ({@link #isFieldAccess()}).
 */
public enum EdgeKind {
    // code structure

    /** A type and its members and nested types; a member and a lambda, anonymous or local type in its body. */
    CONTAINS(ComputeCallGraph.CODE_STRUCTURE),
    /** A method and each method it overrides. */
    OVERRIDES(ComputeCallGraph.CODE_STRUCTURE),
    /** A constructor and the one its {@code this(..)} or {@code super(..)} invokes, written or implicit. */
    CONSTRUCTOR_CHAIN(ComputeCallGraph.CODE_STRUCTURE),

    // type hierarchy

    EXTENDS(ComputeCallGraph.TYPE_HIERARCHY),
    IMPLEMENTS(ComputeCallGraph.TYPE_HIERARCHY),
    /** A sealed type and a type it permits. */
    PERMITS(ComputeCallGraph.TYPE_HIERARCHY),
    /** The type of a type-use annotation on a supertype: {@code extends @A B}. */
    ANNOTATION_ON_SUPERTYPE(ComputeCallGraph.TYPE_HIERARCHY),

    // types in declarations

    /** The type of a field, parameter, return value, exception or type bound, and every type argument in one. */
    SIGNATURE_TYPE(ComputeCallGraph.TYPES_IN_DECLARATION),
    /** The type of an annotation on a declaration, or on a type in one. */
    ANNOTATED_WITH(ComputeCallGraph.TYPES_IN_DECLARATION),
    /** A type argument of a type named in a body: {@code Y} in {@code new X<Y>()}. */
    TYPE_ARGUMENT_IN_BODY(ComputeCallGraph.TYPES_IN_DECLARATION),

    // references

    /** A method call, {@link #SUPER_CALL} excepted. From a field: a call in its initializer. */
    CALL(ComputeCallGraph.REFERENCES),
    /** {@code super.m()} */
    SUPER_CALL(ComputeCallGraph.REFERENCES),
    /** {@code X::m}, {@code X::new} */
    METHOD_REFERENCE(ComputeCallGraph.REFERENCES),
    /** {@code this(..)} or {@code super(..)} as written: a call site. Each one is a {@link #CONSTRUCTOR_CHAIN} too. */
    CONSTRUCTOR_CALL(ComputeCallGraph.REFERENCES),
    /** {@code new X(..)}: the constructor. The type is a {@link #TYPE_IN_BODY}. */
    NEW(ComputeCallGraph.REFERENCES),
    /** {@code new X(..) { }}: the constructor of X. */
    ANONYMOUS_NEW(ComputeCallGraph.REFERENCES),
    /** The creation of an anonymous type, and each constructor and method of that type. */
    ANONYMOUS_MEMBER(ComputeCallGraph.REFERENCES),
    /** Also the scope of another field, {@code f} in {@code f.g = 1}, and the array in {@code f[i] = 1}. */
    FIELD_READ(ComputeCallGraph.REFERENCES),
    /** An assignment to a field; {@code f += 1} and {@code f++} are a {@link #FIELD_READ} too. */
    FIELD_WRITE(ComputeCallGraph.REFERENCES),
    /**
     * The field's name on the left of a plain assignment. The graph's weight counts {@code f = 1} twice, as an
     * assignment and as a name; this is the second. To count writes, use {@link #FIELD_WRITE}.
     */
    FIELD_WRITE_TARGET(ComputeCallGraph.REFERENCES),
    /** A type named in a body, an initializer or an annotation's argument. */
    TYPE_IN_BODY(ComputeCallGraph.REFERENCES),
    /** The type of an annotation on an element in a body, a local variable for example, or on a type named there. */
    ANNOTATION_IN_BODY(ComputeCallGraph.REFERENCES),
    /** A reference a front end recorded because its CST does not hold it. How the target is used is not known. */
    RECORDED(ComputeCallGraph.REFERENCES),
    /** {@code uses S} in a module declaration. */
    USES_SERVICE(ComputeCallGraph.REFERENCES),
    /** S in {@code provides S with I}. */
    PROVIDES_SERVICE(ComputeCallGraph.REFERENCES),
    /** I in {@code provides S with I}. */
    PROVIDES_WITH(ComputeCallGraph.REFERENCES),

    // soft: no compile-time dependency

    /** Named in a string literal that a declared by-name sink resolves. */
    BY_NAME(ComputeCallGraph.BY_NAME_REFERENCES),
    /** Named in a doc comment. */
    DOC(ComputeCallGraph.DOC_REFERENCES);

    private final long weight;

    EdgeKind(long weight) {
        this.weight = weight;
    }

    /** What one edge of this kind adds to the graph's weight: 1 in one lane. */
    public long weight() {
        return weight;
    }

    /**
     * Whether the graph stores this kind backwards when the field belongs to the method's own type, see edge type E
     * in {@link ComputeCallGraph}. {@link #RECORDED} is stored so as well, when its target is a field.
     */
    public boolean isFieldAccess() {
        return this == FIELD_READ || this == FIELD_WRITE || this == FIELD_WRITE_TARGET;
    }

    /** The kind of the type arguments of a type that is named with this kind. */
    EdgeKind ofTypeArgument() {
        return weight == ComputeCallGraph.REFERENCES || this == TYPE_ARGUMENT_IN_BODY
                ? TYPE_ARGUMENT_IN_BODY : SIGNATURE_TYPE;
    }

    /** The kind of the type-use annotations on a type that is named with this kind. */
    EdgeKind ofTypeUseAnnotation() {
        if (weight == ComputeCallGraph.TYPE_HIERARCHY) return ANNOTATION_ON_SUPERTYPE;
        return weight == ComputeCallGraph.REFERENCES ? ANNOTATION_IN_BODY : ANNOTATED_WITH;
    }
}
