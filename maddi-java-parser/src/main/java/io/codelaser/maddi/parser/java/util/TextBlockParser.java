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

package io.codelaser.maddi.parser.java.util;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.codelaser.maddi.cst.api.element.Comment;
import io.codelaser.maddi.cst.api.element.Source;
import io.codelaser.maddi.cst.api.expression.Expression;
import io.codelaser.maddi.cst.api.output.element.TextBlockFormatting;
import io.codelaser.maddi.cst.api.runtime.Runtime;

public record TextBlockParser(Runtime runtime) {
    private static final Pattern START = Pattern.compile("^\"\"\"[\t ]*\n", Pattern.MULTILINE);

    private static String stripQuotes(String s) {
        Matcher m = START.matcher(s);
        if (!m.find()) throw new UnsupportedOperationException();
        // we leave the initial \n, and trailing
        return s.substring(m.end() - 1, s.length() - 3);
    }

    private static final Pattern BLANK = Pattern.compile("\n[\t ]+(?=\n)", Pattern.MULTILINE);

    private static String replaceBlankLines(String s) {
        Matcher m = BLANK.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(sb, "\n");
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String removeIndentation(String s, int indent, TextBlockFormatting.Builder builder) {
        String indentString = " ".repeat(indent);
        Pattern slashNewline = Pattern.compile("(\\\\)?(\\\\)?\n" + indentString);
        Matcher m = slashNewline.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            if (m.group(2) == null && m.group(1) == null) {
                m.appendReplacement(sb, "\n");
            } else {
                m.appendReplacement(sb, "");
                // NOTE: the -1 is because we must remove the initial \n at the end
                builder.addLineBreak(sb.length() - 1);
            }
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static final Pattern INDENT_PATTERN = Pattern.compile("\n([\t ]*)([^\n]*)", Pattern.MULTILINE);

    public Expression parseTextBlock(List<Comment> comments, Source source, String inputString) {
        // JLS 3.10.6: \r\n and \r in the source are \n in the text block (a file checked out on Windows)
        String string1 = stripQuotes(inputString.replace("\r\n", "\n").replace('\r', '\n'));
        String string = replaceBlankLines(string1);

        TextBlockFormatting.Builder formatting = runtime.newTextBlockFormattingBuilder();
        int indent;

        boolean optOutStripping = string.endsWith("\n");
        if (optOutStripping) {
            formatting.setOptOutWhiteSpaceStripping(true);
            indent = 0;
        } else {
            indent = Integer.MAX_VALUE;
            Matcher matcherQuotes = INDENT_PATTERN.matcher(string);
            boolean empty = false;
            while (matcherQuotes.find()) {
                empty = matcherQuotes.group(2).isEmpty();
                boolean last = matcherQuotes.end() == string.length();
                if (last || !empty) {
                    indent = Math.min(matcherQuotes.group(1).length(), indent);
                }
            }
            if (!empty) formatting.setTrailingClosingQuotes(true);
        }
        String indentationRemoved = optOutStripping ? string : removeIndentation(string, indent, formatting);
        String beforeEscapeProcessing = indentationRemoved.substring(1);
        String content = EscapeSequence.translateEscapeInTextBlock(beforeEscapeProcessing);
        return runtime.newTextBlock(comments, source, content, formatting.build());
    }
}
