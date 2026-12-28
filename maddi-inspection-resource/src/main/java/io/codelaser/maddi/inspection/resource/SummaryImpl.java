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
import java.util.*;

import io.codelaser.maddi.cst.api.element.ModuleInfo;
import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.inspection.api.parser.ParseResult;
import io.codelaser.maddi.inspection.api.parser.Summary;

public class SummaryImpl implements Summary {
    private final Set<TypeInfo> types = new HashSet<>();
    // one list; errors vs warnings distinguished by ParseException.level() (single source of truth)
    private final List<ParseException> messages = new LinkedList<>();
    private final Set<TypeInfo> dependentsParsedAgain = new HashSet<>();
    private final Set<String> declarationsChanged = new HashSet<>();
    private final boolean failFast;
    private final Map<String, SourceSet> sourceSetsByName = new HashMap<>();
    private final Map<SourceSet, ModuleInfo> sourceSetToModuleInfo = new HashMap<>();

    public SummaryImpl(boolean failFast) {
        this.failFast = failFast;
    }

    @Override
    public synchronized void ensureSourceSet(SourceSet sourceSet) {
        sourceSetsByName.putIfAbsent(sourceSet.name(), sourceSet);
    }

    @Override
    public synchronized void addDependentsParsedAgain(Set<String> declarationsChanged, Set<TypeInfo> dependents) {
        this.declarationsChanged.addAll(declarationsChanged);
        this.dependentsParsedAgain.addAll(dependents);
    }

    @Override
    public synchronized void forget(SourceSet sourceSet, Set<URI> files) {
        types.removeIf(t -> files.contains(t.compilationUnit().uri())
                            && sourceSet.equals(t.compilationUnit().sourceSet()));
        // by path: a javac diagnostic and a compilation unit may spell the URI of one file differently
        Set<String> paths = new HashSet<>();
        files.forEach(uri -> paths.add(uri.getPath()));
        messages.removeIf(m -> m.uri() != null && m.uri().getPath() != null && paths.contains(m.uri().getPath()));
    }

    @Override
    public synchronized Set<TypeInfo> dependentsParsedAgain() {
        return Set.copyOf(dependentsParsedAgain);
    }

    @Override
    public synchronized Set<String> declarationsChanged() {
        return Set.copyOf(declarationsChanged);
    }

    @Override
    public Map<SourceSet, ModuleInfo> sourceSetToModuleInfoMap() {
        return sourceSetToModuleInfo;
    }

    @Override
    public synchronized void putSourceSetToModuleInfo(SourceSet sourceSet, ModuleInfo moduleInfo) {
        sourceSetToModuleInfo.put(sourceSet, moduleInfo);
    }

    @Override
    public Iterable<SourceSet> sourceSets() {
        return sourceSetsByName.values();
    }

    @Override
    public Set<TypeInfo> types() {
        return types;
    }

    @Override
    public ParseResult parseResult() {
        if (haveErrors()) {
            throw new UnsupportedOperationException(refusalMessage());
        }
        return newParseResult();
    }

    @Override
    public ParseResult parseResultIgnoringErrors() {
        return newParseResult();
    }

    /**
     * The refusal in {@link #parseResult()} is policy, not a missing-data guard: everything a ParseResult needs
     * is already collected by the time a parse error is recorded, and the failed compilation units are simply
     * not in {@code types}. Both accessors therefore build the same object.
     */
    private ParseResult newParseResult() {
        return new ParseResultImpl(types, sourceSetsByName, Map.copyOf(sourceSetToModuleInfo));
    }

    @Override
    public synchronized void addType(TypeInfo typeInfo) {
        // the latest object wins: TypeInfo equality is fqn + source set, so add() alone would keep an incumbent the
        // caller means to replace -- a re-parse adds the scanned object of a changed type, then its rewired copy
        types.remove(typeInfo);
        types.add(typeInfo);
    }

    @Override
    public synchronized void addParseException(ParseException parseException) {
        //LOGGER.error("Register parser error", parseException);
        if (failFast) {
            throw new Summary.FailFastException(parseException);
        }
        this.messages.add(parseException);
    }

    @Override
    public synchronized List<ParseException> parseExceptions() {
        return messages.stream().filter(m -> m.level().isError()).toList();
    }

    @Override
    public synchronized void addParseWarning(ParseException parseWarning) {
        // warnings never fail-fast and never contribute to haveErrors()
        this.messages.add(parseWarning);
    }

    @Override
    public synchronized List<ParseException> parseWarnings() {
        return messages.stream().filter(m -> m.level().isWarning()).toList();
    }

    @Override
    public synchronized boolean haveErrors() {
        return messages.stream().anyMatch(m -> m.level().isError());
    }

    /**
     * GAP #12's residual. This refusal used to read <i>"Can only switch to ParseResult when there are no parse
     * exceptions"</i> — the count, the units and the causes were all held right here in {@code messages}, and it
     * named none of them. That is how a stale jar on the classpath (a distribution build's leftover, "rung 6
     * poisons rung 1") presented as a SOURCE problem for a whole session: 18 units dropped, 10 of them never
     * touched by the edit, and nothing in the verdict pointed at the artifact.
     * <p>
     * ▶ <b>A REFUSAL THAT DOES NOT NAME ITS CAUSE SENDS THE READER TO THE WRONG PLACE.</b> The individual
     * {@link ParseException}s were logged as they happened, but by the time the run failed they were thousands
     * of lines up, and this is the line the caller actually sees.
     * <p>
     * ⚠ Capped, and it says so when it caps: an unbounded dump of a parse's every error is its own way of
     * hiding the first one.
     */
    private String refusalMessage() {
        List<ParseException> errors = parseExceptions();
        StringBuilder sb = new StringBuilder("Cannot switch to ParseResult: ").append(errors.size())
                .append(" parse error(s)");
        long units = errors.stream().map(ParseException::uri).filter(Objects::nonNull).distinct().count();
        if (units > 0) sb.append(" in ").append(units).append(" compilation unit(s)");
        sb.append(". ⚠ The units that fail need not be the ones you edited — if a type is defined BOTH in your"
                  + " sources and in a jar on the classpath, the jar may be stale (rebuild or delete it).");
        int max = 10;
        int shown = 0;
        for (ParseException pe : errors) {
            if (shown++ == max) {
                sb.append("\n  ... and ").append(errors.size() - max).append(" more; the full set is in")
                        .append(" parseExceptions().");
                break;
            }
            sb.append("\n  - ").append(pe.getMessage());
        }
        return sb.toString();
    }
}
