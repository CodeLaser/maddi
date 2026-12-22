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

package io.codelaser.maddi.cst.impl.analysis;

import static io.codelaser.maddi.cst.impl.analysis.PropertyImpl.*;

import java.util.*;

import io.codelaser.maddi.cst.api.analysis.Property;

public class PropertyProviderImpl {

    private PropertyProviderImpl() {}

    private static final List<Property> properties = new ArrayList<>();
    private static final Map<String, Property> propertyMap = new HashMap<>();

    static {
        Collections.addAll(properties,
                ALWAYS_ESCAPES,
                ANALYZER_ERROR,
                ANNOTATED_API,
                BORROWED_PARAMETER,
                HANDED_OVER_PARAMETER,
                ASSUMED_DEFAULTS,
                COMMUTABLE_METHODS,
                CONTAINER_FIELD,
                CONTAINER_METHOD,
                CONTAINER_PARAMETER,
                CONTAINER_TYPE,
                DEFAULTS_ANALYZER,
                //DOWNCAST_FIELD,
                DOWNCAST_PARAMETER,
                EVENTUAL_METHOD,
                EVENTUAL_PARAMETER,
                EVENTUALLY_FINAL_FIELD,
                EVENTUALLY_IMMUTABLE_TYPE,
                EVENTUALLY_NON_MODIFYING_METHOD,
                EVENTUALLY_UNMODIFIED_PARAMETER,
                MODIFIED_THROUGH_PASSED_FUNCTION,
                FINAL_FIELD,
                FINAL_TYPE,
                FINALIZER_METHOD,
                FLUENT_METHOD,
                FRESH_METHOD,
                GET_SET_EQUIVALENT,
                GET_SET_FIELD,
                IDENTITY_METHOD,
                IGNORE_MODIFICATIONS_FIELD,
                IGNORE_MODIFICATION_METHOD,
                IGNORE_MODIFICATIONS_PARAMETER,
                IMMUTABLE_FIELD,
                IMMUTABLE_METHOD,
                IMMUTABLE_PARAMETER,
                IMMUTABLE_TYPE,
                IMMUTABLE_TYPE_INDEPENDENT_OF_TYPE_PARAMETERS,
                IMPLEMENTATIONS,
                EXTERNAL_IMPLEMENTATIONS,
                METHOD_REFERENCE_IMPLEMENTATIONS,
                INDEPENDENT_FIELD,
                INDEPENDENT_METHOD,
                INDEPENDENT_PARAMETER,
                INDEPENDENT_TYPE,
                INDICES_OF_ESCAPE_METHOD);
        Collections.addAll(properties,
                METHOD_ALLOWS_INTERRUPTS,
                NON_MODIFYING_METHOD,
                STATIC_SIDE_EFFECTS_METHOD,
                STATIC_STATE_MODIFIED_METHOD,
                STATIC_SIDE_EFFECTS_CULPRIT_METHOD,
                EXTERNAL_EFFECTS_METHOD,
                EXTERNAL_EFFECTS_CULPRIT_METHOD,
                MODIFIED_CULPRIT,
                DEPENDENT_CULPRIT,
                NULLABLE_CULPRIT,
                IMMUTABLE_CULPRIT,
                CONTAINER_CULPRIT,
                OWNERSHIP_CULPRIT,
                NULLABILITY_FIELD,
                NULLABILITY_METHOD,
                NULLABLE_ONLY_IF_NULL,
                NULLABILITY_PARAMETER,
                OWNED_FIELD,
                OWNED_ELEMENTS_FIELD,
                SHARED_IMMUTABLE_FIELD,
                OWN_FIELDS_READ_MODIFIED_IN_METHOD,
                PARALLEL_PARAMETER_GROUPS,
                PARAMETER_ASSIGNED_TO_FIELD,
                POST_CONDITIONS_METHOD,
                PRECONDITION_METHOD,
                STRUCTURALLY_NON_MODIFYING_METHOD,
                STRUCTURALLY_UNMODIFIED_FIELD,
                STRUCTURALLY_UNMODIFIED_PARAMETER,
                UNMODIFIABLE_TYPE,
                UNMODIFIABLE_VIEW_METHOD,
                UNMODIFIED_FIELD,
                UNMODIFIED_PARAMETER,
                UTILITY_CLASS,
                SINGLETON,
                EXTENSION_CLASS
        );
        // ⛔ Added 2026-09-22. A property the ENCODER can write but this provider does not know makes the
        // decoder assert ("Have no property object for key ..."), so the whole results file is unreadable.
        // Both of these are written by live analyzers — DEGRADED_ANALYSIS_METHOD by LinkComputerImpl and
        // SingleIterationAnalyzerImpl, INDEPENDENT_TYPE_PARAMETER by ShallowTypeAnalyzer — and neither was
        // registered, so any run whose results contained one could not be read back at all.
        // TestEveryWritablePropertyDecodes pins the class of defect, unconditionally: AnalysisTier is about
        // RELOAD COST, not persistence (FINAL_FIELD is INTRINSIC and has always been registered), so no tier
        // earns an exemption. INSTANCEOF_SCOPE is registered for the same reason — if it is never written,
        // knowing how to read it costs nothing; if it ever is, the alternative is an unreadable file.
        Collections.addAll(properties,
                DEGRADED_ANALYSIS_METHOD,
                INDEPENDENT_TYPE_PARAMETER,
                INSTANCEOF_SCOPE,
                // written by ComputeCallGraph; decoded until 2026-09-30 by LinkCodec's own map, which it no
                // longer needs now that the constant is declared in PropertyImpl
                RECURSIVE_METHOD);
        properties.forEach(p -> propertyMap.put(p.key(), p));
    }

    public static Property get(String propertyName) {
        return propertyMap.get(propertyName);
    }
}
