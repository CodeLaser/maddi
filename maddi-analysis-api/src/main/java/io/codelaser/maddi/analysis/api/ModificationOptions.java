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

package io.codelaser.maddi.analysis.api;

/**
 * The analyzer's configuration. A null field keeps the analyzer's own default, so each caller states exactly
 * what it stated before the split and nothing more.
 *
 * @param maxIterations    the number of passes; null keeps the analyzer's default, which is ONE pass: provisional
 *                         verdicts, no fixpoint (maddi-mod's {@code IteratingAnalyzerImpl.ConfigurationBuilder},
 *                         CodeLaser/maddi-mod#179). The CLI's {@code RunAnalyzer} passes 10.
 *
 * @param environmentGates honour the experimental environment gates of the CLI: {@code SHADOWDIFF},
 *                         {@code MODREACH}, {@code CHECKPOINT}, {@code CHECKPOINT_RESTORE}, {@code INCREMENTAL},
 *                         {@code INCREMENTAL_FILL}. When true they decide {@code trackObjectCreations} and
 *                         {@code modificationViaReachability}, whatever those fields say.
 * @param storeFingerprints after the analysis, store each source set's analysis fingerprint rollup
 *                          (incremental early cut-off, docs/design/analysis-rewiring.md), BEFORE the environment
 *                          gates' incremental state is captured -- the order the CLI always had.
 * @param staticSideEffects the static-side-effect analysis on or off for this run; null keeps the analyzer's
 *                          process-wide default (on)
 * @param eventualCluster   the eventual-immutability cluster on or off for this run; null keeps the analyzer's
 *                          process-wide default (on unless {@code EVENTUALCLUSTER=0})
 * @param nullability       the analyzer computes the facts the nullability pass reads (argument links at every call
 *                          site), so that {@link AnalysisEngine#nullabilityFacts} can run after it; null: off
 * @param culprits          store, beside a verdict, the first statement responsible for it (so far
 *                          {@code @StaticSideEffects}), for a developer asking "why?"; null: off. It costs a walk of
 *                          each such method's body, and the IDE daemon is the one to ask for it
 * @param ownership         the ownership pass after the analysis (maddi-mod docs/roadmap/ownership.md): {@code @Fresh},
 *                          {@code @Borrowed}, {@code @Owned}, and the feed back into the fixpoint; null: off (the CLI
 *                          switches it on with its environment gate {@code OWNERSHIP})
 * @param ownershipClosedWorld the analysed code is an application: no code outside it calls its public methods, so a
 *                          parameter every caller hands over may be owned; null: an open world, as a library is
 * @param testImplementationsCount an implementation in a test source set counts toward the union of implementations
 *                          of a main method, as any other implementation does; false leaves test implementations out
 *                          of it. An option of the same kind as {@code ownershipClosedWorld}; null keeps the
 *                          analyzer's default, which is true (maddi-mod {@code PrepAnalyzer.Options
 *                          .testImplementationsCount})
 * @param maxReachabilityRounds the number of MODREACH re-derivation rounds, each of which grants the fixpoint
 *                          another {@code maxIterations} passes; null (or 0) keeps the analyzer's default, maddi-mod's
 *                          {@code IteratingAnalyzerImpl.MODREACH_MAX_ROUNDS} (env {@code MODREACH_ROUNDS}, 10), as
 *                          before this option. A run cut short by this cap or by {@code maxIterations} is finished
 *                          pessimistically (maddi-mod docs/design/pessimistic-finish.md)
 */
public record ModificationOptions(Integer maxIterations,
                                  Boolean stopWhenCycleDetectedAndNoImprovements,
                                  Boolean trackObjectCreations,
                                  Boolean modificationViaReachability,
                                  Boolean faultTolerant,
                                  Boolean warnNearMisses,
                                  boolean environmentGates,
                                  boolean storeFingerprints,
                                  Boolean staticSideEffects,
                                  Boolean eventualCluster,
                                  Boolean nullability,
                                  Boolean culprits,
                                  Boolean ownership,
                                  Boolean ownershipClosedWorld,
                                  Boolean testImplementationsCount,
                                  Integer maxReachabilityRounds) {

    /** The reachability round cap at the analyzer's default. */
    public ModificationOptions(Integer maxIterations, Boolean stopWhenCycleDetectedAndNoImprovements,
                               Boolean trackObjectCreations, Boolean modificationViaReachability,
                               Boolean faultTolerant, Boolean warnNearMisses, boolean environmentGates,
                               boolean storeFingerprints, Boolean staticSideEffects, Boolean eventualCluster,
                               Boolean nullability, Boolean culprits, Boolean ownership,
                               Boolean ownershipClosedWorld, Boolean testImplementationsCount) {
        this(maxIterations, stopWhenCycleDetectedAndNoImprovements, trackObjectCreations,
                modificationViaReachability, faultTolerant, warnNearMisses, environmentGates, storeFingerprints,
                staticSideEffects, eventualCluster, nullability, culprits, ownership, ownershipClosedWorld,
                testImplementationsCount, null);
    }

    /** Test implementations at the analyzer's default. */
    public ModificationOptions(Integer maxIterations, Boolean stopWhenCycleDetectedAndNoImprovements,
                               Boolean trackObjectCreations, Boolean modificationViaReachability,
                               Boolean faultTolerant, Boolean warnNearMisses, boolean environmentGates,
                               boolean storeFingerprints, Boolean staticSideEffects, Boolean eventualCluster,
                               Boolean nullability, Boolean culprits, Boolean ownership,
                               Boolean ownershipClosedWorld) {
        this(maxIterations, stopWhenCycleDetectedAndNoImprovements, trackObjectCreations,
                modificationViaReachability, faultTolerant, warnNearMisses, environmentGates, storeFingerprints,
                staticSideEffects, eventualCluster, nullability, culprits, ownership, ownershipClosedWorld, null);
    }

    /** Without the ownership pass. */
    public ModificationOptions(Integer maxIterations, Boolean stopWhenCycleDetectedAndNoImprovements,
                               Boolean trackObjectCreations, Boolean modificationViaReachability,
                               Boolean faultTolerant, Boolean warnNearMisses, boolean environmentGates,
                               boolean storeFingerprints, Boolean staticSideEffects, Boolean eventualCluster,
                               Boolean nullability, Boolean culprits) {
        this(maxIterations, stopWhenCycleDetectedAndNoImprovements, trackObjectCreations,
                modificationViaReachability, faultTolerant, warnNearMisses, environmentGates, storeFingerprints,
                staticSideEffects, eventualCluster, nullability, culprits, null, null);
    }

    /** Without culprits. */
    public ModificationOptions(Integer maxIterations, Boolean stopWhenCycleDetectedAndNoImprovements,
                               Boolean trackObjectCreations, Boolean modificationViaReachability,
                               Boolean faultTolerant, Boolean warnNearMisses, boolean environmentGates,
                               boolean storeFingerprints, Boolean staticSideEffects, Boolean eventualCluster,
                               Boolean nullability) {
        this(maxIterations, stopWhenCycleDetectedAndNoImprovements, trackObjectCreations,
                modificationViaReachability, faultTolerant, warnNearMisses, environmentGates, storeFingerprints,
                staticSideEffects, eventualCluster, nullability, null);
    }

    /** Both feature switches at the analyzer's process-wide default. */
    public ModificationOptions(Integer maxIterations, Boolean stopWhenCycleDetectedAndNoImprovements,
                               Boolean trackObjectCreations, Boolean modificationViaReachability,
                               Boolean faultTolerant, Boolean warnNearMisses, boolean environmentGates,
                               boolean storeFingerprints) {
        this(maxIterations, stopWhenCycleDetectedAndNoImprovements, trackObjectCreations,
                modificationViaReachability, faultTolerant, warnNearMisses, environmentGates, storeFingerprints,
                null, null, null);
    }

    /** Without the nullability pass's facts. */
    public ModificationOptions(Integer maxIterations, Boolean stopWhenCycleDetectedAndNoImprovements,
                               Boolean trackObjectCreations, Boolean modificationViaReachability,
                               Boolean faultTolerant, Boolean warnNearMisses, boolean environmentGates,
                               boolean storeFingerprints, Boolean staticSideEffects, Boolean eventualCluster) {
        this(maxIterations, stopWhenCycleDetectedAndNoImprovements, trackObjectCreations,
                modificationViaReachability, faultTolerant, warnNearMisses, environmentGates, storeFingerprints,
                staticSideEffects, eventualCluster, null);
    }

    public ModificationOptions withNullability(boolean nullability) {
        return new ModificationOptions(maxIterations, stopWhenCycleDetectedAndNoImprovements, trackObjectCreations,
                modificationViaReachability, faultTolerant, warnNearMisses, environmentGates, storeFingerprints,
                staticSideEffects, eventualCluster, nullability, culprits, ownership, ownershipClosedWorld,
                testImplementationsCount, maxReachabilityRounds);
    }

    public ModificationOptions withCulprits(boolean culprits) {
        return new ModificationOptions(maxIterations, stopWhenCycleDetectedAndNoImprovements, trackObjectCreations,
                modificationViaReachability, faultTolerant, warnNearMisses, environmentGates, storeFingerprints,
                staticSideEffects, eventualCluster, nullability, culprits, ownership, ownershipClosedWorld,
                testImplementationsCount, maxReachabilityRounds);
    }

    public ModificationOptions withOwnership(boolean ownership, boolean closedWorld) {
        return new ModificationOptions(maxIterations, stopWhenCycleDetectedAndNoImprovements, trackObjectCreations,
                modificationViaReachability, faultTolerant, warnNearMisses, environmentGates, storeFingerprints,
                staticSideEffects, eventualCluster, nullability, culprits, ownership, closedWorld,
                testImplementationsCount, maxReachabilityRounds);
    }

    public ModificationOptions withTestImplementationsCount(boolean testImplementationsCount) {
        return new ModificationOptions(maxIterations, stopWhenCycleDetectedAndNoImprovements, trackObjectCreations,
                modificationViaReachability, faultTolerant, warnNearMisses, environmentGates, storeFingerprints,
                staticSideEffects, eventualCluster, nullability, culprits, ownership, ownershipClosedWorld,
                testImplementationsCount, maxReachabilityRounds);
    }

    public ModificationOptions withMaxReachabilityRounds(Integer maxReachabilityRounds) {
        return new ModificationOptions(maxIterations, stopWhenCycleDetectedAndNoImprovements, trackObjectCreations,
                modificationViaReachability, faultTolerant, warnNearMisses, environmentGates, storeFingerprints,
                staticSideEffects, eventualCluster, nullability, culprits, ownership, ownershipClosedWorld,
                testImplementationsCount, maxReachabilityRounds);
    }
}
