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
 * The name of a vertex of the call graph that does not depend on the parse that made it, so that rows can be stored,
 * and compared between runs (CodeLaser/maddi-mod#337). The {@code name} is, by example:
 * <ul>
 * <li>{@code a.b.C$D}, a type: its binary name</li>
 * <li>{@code a.b.C#f}, a field</li>
 * <li>{@code a.b.C#m(int,java.util.List[]):void}, a method: erased parameter types and return type, binary names;
 * {@code a.b.C#<init>()}, a constructor</li>
 * <li>{@code a.b.C[]#<init>(int)}, what {@code C[]::new} refers to; not among the vertices of any rows</li>
 * <li>{@code a.b.C#m():void$lambda0}, {@code $anonymous0}, {@code $Local}: a type in the body of a member, or in a
 * field's initializer</li>
 * <li>{@code a.b.C#m(int):void@0}, {@code a.b.C@T0}: a parameter and a type parameter, by their index. A parameter
 * has edges to its annotations; otherwise they are only the target of a {@link EdgeKind#DOC} edge, {@code @param x}</li>
 * <li>{@code my.module}, a module</li>
 * </ul>
 * <b>Between two versions of the source</b>, a lambda or anonymous type is only as stable as its number: one more lambda
 * renumbers those after it in the same member. Other members, and the anonymous types, keep theirs.
 * <p>
 * Members of one type that would have the same name, which Java does not allow but another language may, are told apart
 * by {@code ~1}, {@code ~2}, in the order of declaration; so are local classes of one name in one member.
 *
 * @param sourceSet the name of the source set, or of the library; empty when there is none
 */
public record VertexKey(String sourceSet, String name) implements Comparable<VertexKey> {

    @Override
    public int compareTo(VertexKey o) {
        int c = name.compareTo(o.name);
        return c != 0 ? c : sourceSet.compareTo(o.sourceSet);
    }

    @Override
    public String toString() {
        return sourceSet.isEmpty() ? name : sourceSet + "::" + name;
    }
}
