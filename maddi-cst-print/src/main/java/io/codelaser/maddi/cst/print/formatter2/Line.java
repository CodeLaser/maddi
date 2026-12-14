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

package io.codelaser.maddi.cst.print.formatter2;

class Line {

    /*
    Empty means: no space has been set (e.g., after Text)

    A strong "no_space" eats up the space in consecutive symbols, such as ">,".
    We'd normally want a space after >, but not when this is followed by another symbol ('>', ',', ')' etc.)
     */
    enum SpaceLevel {
        EMPTY, NO_SPACE, SPACE_IS_NICE, SPACE, STRONG_NO_SPACE, NEWLINE,
        ;

        public boolean isNewLine() {
            return this == NEWLINE;
        }

        boolean isNoSpace() {
            return this == NO_SPACE || this == STRONG_NO_SPACE;
        }

        public SpaceLevel max(SpaceLevel other) {
            if (this == NEWLINE || other == NEWLINE) return NEWLINE;
            if (this == SPACE || other == SPACE) return SPACE;
            if (this == STRONG_NO_SPACE || other == STRONG_NO_SPACE) return STRONG_NO_SPACE;
            if (this == SPACE_IS_NICE || other == SPACE_IS_NICE) return SPACE_IS_NICE;
            if (this == NO_SPACE || other == NO_SPACE) return NO_SPACE;
            return EMPTY;
        }
    }

    // number of characters allowed on a line, excluding the indentation (shrinks with increasing tabs)
    final int maxAvailable;
    // space taken up by indent, on all lines except the first!!! (grows with increasing tabs)
    final int indent;
    final StringBuilder stringBuilder = new StringBuilder();

    private int available;
    // space level at the end of the string in the stringBuilder.
    // it is NOT counted in "available", and has not been added to the builder.
    private SpaceLevel spaceLevel = SpaceLevel.NO_SPACE;
    // true once this block-line begins with a '//' single-line comment. A forced split inside such
    // a line must not add the usual continuation indent (the wrapped remainder stays at comment
    // level). Set when the SINGLE_LINE_COMMENT symbol is written at the start of the line; the flag
    // is block-scoped because each block renders into a fresh Line.
    private boolean singleLineComment;

    Line(int maxAvailable, int indent) {
        this.maxAvailable = maxAvailable;
        available = maxAvailable;
        this.indent = indent;
    }

    public void appendBeforeSplit(String string) {
        stringBuilder.append(string);
        assert !string.endsWith("\n");
    }

    // the last thing written is the '>' that closes type arguments (see ElementPrinter.glueAfterTypeArguments)
    private boolean afterTypeArguments;

    public boolean afterTypeArguments() {
        return afterTypeArguments;
    }

    public void setAfterTypeArguments(boolean afterTypeArguments) {
        this.afterTypeArguments = afterTypeArguments;
    }

    public void setSpace(SpaceLevel spaceLevel) {
        this.spaceLevel = spaceLevel;
    }

    public void mergeSpace(SpaceLevel left) {
        this.spaceLevel = this.spaceLevel.max(left);
    }

    public boolean writeSpace(boolean compact, int indent) {
        SpaceLevel current = spaceLevel;
        spaceLevel = SpaceLevel.EMPTY;
        if (current.isNoSpace()) {
            return false;
        }
        if (compact && current == SpaceLevel.SPACE_IS_NICE) {
            return false;
        }
        if (current == SpaceLevel.NEWLINE) {
            appendNewLine(indent);
            return true;
        }
        // important: we never write a separator space on a new line
        if (!stringBuilder.isEmpty() && lastCharacter() != '\n') {
            appendNoNewLine(" ");
        }
        return false;
    }

    // the next newline is a blank line (FormattingOptions.blankLinesFromSource)
    private boolean blankLine;

    public void setBlankLine() {
        this.blankLine = true;
    }

    public void appendNewLine(int indent) {
        assert indent >= this.indent; // but could be more
        stringBuilder.append(blankLine ? "\n\n" : "\n").append(" ".repeat(indent));
        blankLine = false;
        available = maxAvailable - (indent - this.indent);
        spaceLevel = SpaceLevel.EMPTY;
    }

    public boolean computeAvailable() {
        int lastNewLine = stringBuilder.lastIndexOf("\n");
        if (lastNewLine < 0) {
            // there is no indentation on the first line
            available = maxAvailable - stringBuilder.length();
            return false;
        }
        int remainder = stringBuilder.length() - (lastNewLine + 1);
        available = this.indent + maxAvailable - remainder;
        return true;
    }

    public void appendNoNewLine(String string) {
        assert !string.contains("\n");
        stringBuilder.append(string);
        available -= string.length();
    }

    public int available() {
        return available;
    }

    public char lastCharacter() {
        return stringBuilder.charAt(stringBuilder.length() - 1);
    }

    public int length() {
        return stringBuilder.length();
    }

    @Override
    public String toString() {
        return stringBuilder.toString();
    }

    /*
    spaceLevel has to be written out for this one to be correct
     */
    boolean isNotEmptyDoesNotEndInNewLine() {
        return !stringBuilder.isEmpty() && '\n' != stringBuilder.charAt(stringBuilder.length() - 1);
    }

    /*
    return the number of characters added

    this operation leaves spaceLevel invariant.
    however, available will be incorrect, and a computeAvailable() call will have to be made afterward.
     */
    public int carryOutSplit(int pos, int indent, boolean doubleSplit) {
        if (pos < 0 || pos >= stringBuilder.length()) {
            throw new IllegalStateException("split at " + pos + " beyond the line's " + stringBuilder.length()
                                            + " characters: " + stringBuilder);
        }
        char atPos = stringBuilder.charAt(pos);
        if (atPos == '\n') {
            // we don't split at newlines
            return 0;
        }
        // FIXME see TestSwitchFor,1
        //  assert !stringBuilder.substring(0, pos).isBlank() : "head of split must not be blank";
        assert pos + 1 == stringBuilder.length() || !stringBuilder.substring(pos + 1).isBlank()
                : "tail of split must not be blank";
        String insert = (doubleSplit ? "\n\n" : "\n") + (" ".repeat(indent));
        if (atPos == ' ') {
            // replace the space, rather than inserting
            stringBuilder.replace(pos, pos + 1, insert);
            return insert.length() - 1;
        }
        stringBuilder.insert(pos, insert);
        return insert.length();
    }

    public boolean ensureSpace(int pos) {
        char atPos = stringBuilder.charAt(pos);
        if (atPos == '\n' || atPos == ' ') return false;
        if (pos == 0) return false;
        char oneEarlier = stringBuilder.charAt(pos - 1);
        if (oneEarlier == '\n' || oneEarlier == ' ') return false;
        stringBuilder.insert(pos, ' ');
        return true;
    }


    public SpaceLevel spaceLevel() {
        return spaceLevel;
    }

    public void markSingleLineComment() {
        this.singleLineComment = true;
    }

    public boolean isSingleLineComment() {
        return singleLineComment;
    }

}
