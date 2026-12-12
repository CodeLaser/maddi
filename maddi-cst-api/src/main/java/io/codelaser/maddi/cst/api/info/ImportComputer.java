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
import java.util.Objects;
import java.util.Set;

import io.codelaser.maddi.cst.api.element.Comment;
import io.codelaser.maddi.cst.api.element.CompilationUnit;
import io.codelaser.maddi.cst.api.output.Qualification;

public interface ImportComputer {
    record ImportDetails(String importString, List<Comment> comments) {
        @Override
        public boolean equals(Object object) {
            if (!(object instanceof ImportDetails that)) return false;
            return Objects.equals(importString(), that.importString());
        }

        @Override
        public int hashCode() {
            return Objects.hashCode(importString());
        }
    }

    record Result(List<ImportDetails> imports, Qualification qualification) {
    }

    void add(TypeInfo typeInfo);

    /**
     * The types handed to {@link #add(TypeInfo)}, less those marked {@link #doNotImport(TypeInfo)}. A printer of
     * another language, which derives its own imports from what it prints, brings these into scope too: the
     * caller names them in text it splices in (the C# printer's {@code using}s).
     */
    default Set<TypeInfo> added() {
        return Set.of();
    }

    /**
     * Emit {@code import static <importString>;} whether or not anything in the CST asks for it.
     * <p>
     * The computer derives imports from the TYPES a unit references, which is the whole answer for a printer:
     * it renders {@code String.format(...)} qualified, so a static import of {@code format} is dead and is
     * correctly dropped. A caller that pastes VERBATIM text has the opposite problem — the text says
     * {@code assertThat(...)} and nothing in the CST names anything that would bring the import back — and it
     * is the caller, not the computer, that knows which text it pasted. Same division of labour as
     * {@link #add(TypeInfo)}.
     *
     * @param importString the imported member, without the {@code static} keyword, e.g.
     *                     {@code java.util.Arrays.asList} or {@code java.util.Collections.*}
     */
    void addStaticImport(String importString);

    /**
     * Never import this type: print it fully qualified wherever it occurs.
     * <p>
     * Needed when the caller, not the computer, knows which of two types sharing a simple name must own it. The
     * computer resolves such a clash by first-come-first-served over a hash set, so without this the outcome is
     * arbitrary; and its own {@code conflict} check cannot see the contents of a JDK package, so it will happily
     * emit {@code import java.sql.*} next to {@code import java.util.Date} — where the single-type import wins,
     * and every bare {@code Date} silently changes meaning.
     */
    void doNotImport(TypeInfo typeInfo);

    Result go(CompilationUnit compilationUnit, Qualification qualification);
}
