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

package io.codelaser.maddi.cst.api.output.element;

import java.util.Set;

import io.codelaser.maddi.annotation.Independent;

public interface TextBlockFormatting {
    // TRUSTED LEAF, as ParameterizedType.parameters(): Set.copyOf-backed in TextBlockFormattingImpl's constructor
    @Independent(hc = true)
    Set<Integer> lineBreaks();

    boolean optOutWhiteSpaceStripping();

    boolean trailingClosingQuotes();

    interface Builder {
        Builder setTrailingClosingQuotes(boolean trailingClosingQuotes);

        Builder setOptOutWhiteSpaceStripping(boolean optOutWhiteSpaceStripping);

        Builder addLineBreak(int pos);

        TextBlockFormatting build();
    }
}
