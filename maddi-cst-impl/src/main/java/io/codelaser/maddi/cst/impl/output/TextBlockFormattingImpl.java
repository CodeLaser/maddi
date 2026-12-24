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

package io.codelaser.maddi.cst.impl.output;

import java.util.HashSet;
import java.util.Set;

import io.codelaser.maddi.cst.api.output.element.TextBlockFormatting;

public record TextBlockFormattingImpl(Set<Integer> lineBreaks,
                                      boolean optOutWhiteSpaceStripping,
                                      boolean trailingClosingQuotes) implements TextBlockFormatting {

    public TextBlockFormattingImpl {
        lineBreaks = Set.copyOf(lineBreaks);
    }

    public static class Builder implements TextBlockFormatting.Builder {
        private final Set<Integer> lineBreaks = new HashSet<>();
        private boolean optOutWhiteSpaceStripping;
        private boolean trailingClosingQuotes;

        @Override
        public TextBlockFormatting.Builder setTrailingClosingQuotes(boolean trailingClosingQuotes) {
            this.trailingClosingQuotes = trailingClosingQuotes;
            return this;
        }

        @Override
        public TextBlockFormatting.Builder setOptOutWhiteSpaceStripping(boolean optOutWhiteSpaceStripping) {
            this.optOutWhiteSpaceStripping = optOutWhiteSpaceStripping;
            return this;
        }

        @Override
        public TextBlockFormatting.Builder addLineBreak(int pos) {
            lineBreaks.add(pos);
            return this;
        }

        @Override
        public TextBlockFormatting build() {
            return new TextBlockFormattingImpl(lineBreaks, optOutWhiteSpaceStripping, trailingClosingQuotes);
        }
    }
}
