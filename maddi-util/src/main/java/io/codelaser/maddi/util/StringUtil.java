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

package io.codelaser.maddi.util;

import io.codelaser.maddi.annotation.NotNull;

public class StringUtil {

    private StringUtil() {
        throw new UnsupportedOperationException();
    }

    public static void indent(StringBuilder sb, int num) {
        sb.append(" ".repeat(Math.max(0, num)));
    }

    public static final String AWFULLY_LONG_METHOD = "?? awfully long method";

    /*
        n <= 10  >> 0..9
        n <=100  >> 00..99
        n <=1000 >> 000..999
         */
    @NotNull
    public static String pad(int i, int n) {
        String s = Integer.toString(i);
        if (n <= 10) return s;
        if (n <= 100) {
            if (i < 10) return "0" + s;
            return s;
        }
        if (n <= 1_000) {
            if (i < 10) return "00" + s;
            if (i < 100) return "0" + s;
            return s;
        }
        if (n <= 10_000) {
            if (i < 10) return "000" + s;
            if (i < 100) return "00" + s;
            if (i < 1_000) return "0" + s;
            return s;
        }
        if (n <= 100_000) {
            if (i < 10) return "0000" + s;
            if (i < 100) return "000" + s;
            if (i < 1_000) return "00" + s;
            if (i < 10_000) return "0" + s;
            return s;
        }
        if (n <= 1_000_000) {
            if (i < 10) return "00000" + s;
            if (i < 100) return "0000" + s;
            if (i < 1_000) return "000" + s;
            if (i < 10_000) return "00" + s;
            if (i < 100_000) return "0" + s;
            return s;
        }
        throw new UnsupportedOperationException(AWFULLY_LONG_METHOD);
    }

    public static String quote(String s) {
        StringBuilder sb = new StringBuilder(s.length() * 2);
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ('\n' == c) {
                sb.append("\\n");
            } else if ('\r' == c) {
                sb.append("\\r");
            } else if ('\t' == c) {
                sb.append("\\t");
            } else if ('\b' == c) {
                sb.append("\\b");
            } else if ('"' == c || '\\' == c) {
                sb.append("\\").append(c);
            } else if ('\u00a0' == c) {
                // the formatter's hard space (Formatter.HARD_SPACE), which it writes as a space
                sb.append("\\u00a0");
            } else if (Character.isHighSurrogate(c) && i + 1 < s.length() && Character.isLowSurrogate(s.charAt(i + 1))) {
                sb.append(c).append(s.charAt(++i));
            } else if (Character.isSurrogate(c)) {
                // a lone surrogate (C# allows one in a literal), which no file encoding can hold: escaped
                sb.append(String.format("\\u%04x", (int) c));
            } else {
                sb.append(c);
            }
        }
        sb.append('"');
        return sb.toString();
    }

    public static String capitalize(String name) {
        assert name != null && !name.isEmpty();
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    public static String decapitalize(String name) {
        assert name != null && !name.isEmpty();
        return Character.toLowerCase(name.charAt(0)) + name.substring(1);
    }

    public static String replaceLastDigitsBy(String s, String by) {
        StringBuilder sb = new StringBuilder(s);
        while (!sb.isEmpty() && Character.isDigit(sb.charAt(sb.length() - 1))) {
            sb.deleteCharAt(sb.length() - 1);
        }
        return sb + by;
    }

    public static String replaceSlashDollar(String in) {
        StringBuilder sb = new StringBuilder(in.length());
        char[] charArray = in.toCharArray();
        for (char c : charArray) {
            if ((c == '$' || c == '/') && !sb.isEmpty() && sb.charAt(sb.length() - 1) != '.') {
                sb.append('.');
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

}
