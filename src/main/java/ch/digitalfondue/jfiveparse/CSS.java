/**
 * Copyright © 2025 digitalfondue (info@digitalfondue.ch)
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * <p>
 * http://www.apache.org/licenses/LICENSE-2.0
 * <p>
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package ch.digitalfondue.jfiveparse;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// based on https://github.com/fb55/css-what/blob/master/src/parse.ts
// and https://github.com/fb55/nth-check
//
// under the license (BSD 2-Clause "Simplified" License): ( https://github.com/fb55/css-what/blob/master/LICENSE / https://github.com/fb55/nth-check/blob/master/LICENSE )
// Copyright (c) Felix Böhm
// All rights reserved.
//
// Redistribution and use in source and binary forms, with or without modification, are permitted provided that the following conditions are met:
//
// Redistributions of source code must retain the above copyright notice, this list of conditions and the following disclaimer.
//
// Redistributions in binary form must reproduce the above copyright notice, this list of conditions and the following disclaimer in the documentation and/or other materials provided with the distribution.
//
// THIS IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS,
// EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
final class CSS {

    private static final int MAX_DEPTH = 256;
    private static final String REPLACEMENT = "\uFFFD";
    private static final Pattern INPUT_REPLACEMENTS = Pattern.compile(
            "\\x00|[\\uD800-\\uDBFF](?![\\uDC00-\\uDFFF])|(?<![\\uD800-\\uDBFF])[\\uDC00-\\uDFFF]");
    private static final String ESCAPE = "\\\\(?:[\\da-fA-F]{1,6}[\\t\\n\\f\\r ]?|[^\\n]|\\z)";
    private static final String NAME_START = "[A-Za-z_\\u0080-\\uFFFF\\x{10000}-\\x{10FFFF}]";
    private static final String NAME_CHAR = "[A-Za-z0-9_\\-\\u0080-\\uFFFF\\x{10000}-\\x{10FFFF}]";
    private static final Pattern RE_NAME = Pattern.compile("(?:--|-?(?:" + NAME_START + "|" + ESCAPE + "))(?:"
            + NAME_CHAR + "|" + ESCAPE + ")*+");
    private static final Set<String> PSEUDO_ELEMENTS = Set.of("before", "after", "first-line", "first-letter");
    private static final Set<String> UNPACK_PSEUDOS = Set.of("has", "not", "matches", "is", "where", "host", "host-context");
    private static final Set<String> FORGIVING_PSEUDOS = Set.of("is", "where");
    private static final Set<String> NTH_PSEUDOS = Set.of("nth-child", "nth-last-child", "nth-of-type", "nth-last-of-type");

    static List<List<CssSelector>> parseSelector(String selector) {
        return parseSelector(selector, null);
    }

    static List<List<CssSelector>> parseSelector(String selector, Set<String> declaredPrefixes) {
        try {
            return ParseSelector.parseList(preprocess(selector), 0, false, false, declaredPrefixes);
        } catch (IndexOutOfBoundsException e) {
            throw new ParserException("Parse selector for selector " + selector, e);
        }
    }

    // https://drafts.csswg.org/css-syntax/#input-preprocessing
    private static String preprocess(String selector) {
        String input = selector.replace("\r\n", "\n").replace('\r', '\n').replace('\f', '\n');
        return INPUT_REPLACEMENTS.matcher(input).replaceAll(REPLACEMENT);
    }

    static final int IGNORE_CASE_UNKNOWN = -1;
    static final int IGNORE_CASE_TRUE = 0;
    static final int IGNORE_CASE_FALSE = 1;
    static final int IGNORE_CASE_QUIRKS = 2;

    static final class CssSelector {
        static final int COMBINATOR = 0;
        static final int TAG = 1;
        static final int ATTRIBUTE = 2;
        static final int PSEUDO_ELEMENT = 3;
        static final int PSEUDO = 4;
        static final int INTERNAL = 5;
        static final int UNIVERSAL = 6;

        final int selectorType;
        final String name;
        String namespace;
        final String value;
        final List<List<CssSelector>> subselectors;
        final int type;
        final int ignoreCase;
        long nth;

        private CssSelector(int selectorType, String name, String namespace, String value, List<List<CssSelector>> subselectors, int type, int ignoreCase) {
            this.selectorType = selectorType;
            this.name = name;
            this.namespace = namespace;
            this.value = value;
            this.subselectors = subselectors;
            this.type = type;
            this.ignoreCase = ignoreCase;
        }
    }

    static CssSelector combinator(int type) { return new CssSelector(CssSelector.COMBINATOR, null, null, null, null, type, 0); }
    static CssSelector tag(String name, String namespace) { return new CssSelector(CssSelector.TAG, name, namespace, null, null, 0, 0); }
    static CssSelector attribute(String name, int action, String value, int ignoreCase, String namespace) {
        return new CssSelector(CssSelector.ATTRIBUTE, name, namespace, value, null, action, ignoreCase);
    }
    static CssSelector pseudoElement(String name, String data) { return new CssSelector(CssSelector.PSEUDO_ELEMENT, name, null, data, null, 0, 0); }
    static CssSelector pseudo(String name, String data, List<List<CssSelector>> subselectors) {
        return new CssSelector(CssSelector.PSEUDO, name, null, data, subselectors, 0, 0);
    }
    static CssSelector internal(String name) { return new CssSelector(CssSelector.INTERNAL, name, null, null, null, 0, 0); }
    static CssSelector universal(String namespace) { return new CssSelector(CssSelector.UNIVERSAL, null, namespace, null, null, 0, 0); }

    static boolean isCombinator(CssSelector selector) { return selector != null && selector.selectorType == CssSelector.COMBINATOR; }
    static boolean isDescendant(CssSelector selector) { return isCombinator(selector) && selector.type == CT_DESCENDANT; }

    static final int CT_CHILD = 0;
    static final int CT_SIBLING = 1;
    static final int CT_ADJACENT = 2;
    static final int CT_DESCENDANT = 3;
    static final int CT_PARENT = 4;
    static final int CT_COLUMN_COMBINATOR = 5;

    static final int ATTR_ACTION_EQUALS = 0;
    static final int ATTR_ACTION_EXISTS = 1;
    static final int ATTR_ACTION_START = 2;
    static final int ATTR_ACTION_END = 3;
    static final int ATTR_ACTION_ANY = 4;
    static final int ATTR_ACTION_NOT = 5;
    static final int ATTR_ACTION_HYPHEN = 6;
    static final int ATTR_ACTION_ELEMENT = 7;

    // Pack the end index in the upper 32 bits, line continuation in bit 31, and the code point in
    // the lower 21 bits to avoid an allocation and an extra class in the jar.
    private static final long ESCAPE_LINE_CONTINUATION = 1L << 31;
    private static final long ESCAPE_CODE_POINT_MASK = 0x1FFFFF;

    private static int escapeCodePoint(long escape) {
        return (int) (escape & ESCAPE_CODE_POINT_MASK);
    }

    private static int escapeEnd(long escape) {
        return (int) (escape >>> 32);
    }

    private static boolean isLineContinuation(long escape) {
        return (escape & ESCAPE_LINE_CONTINUATION) != 0;
    }

    // https://drafts.csswg.org/css-syntax/#consume-escaped-code-point
    private static long decodeEscape(String input, int start) {
        int i = start + 1;
        if (i >= input.length()) {
            return ((long) i << 32) | 0xFFFD;
        }
        if (input.charAt(i) == '\n') {
            return ((long) (i + 1) << 32) | ESCAPE_LINE_CONTINUATION;
        }
        if (Common.isASCIIHexDigit(input.charAt(i))) {
            int value = 0;
            int digits = 0;
            while (i < input.length() && digits < 6 && Common.isASCIIHexDigit(input.charAt(i))) {
                value = value * 16 + Character.digit(input.charAt(i), 16);
                i++;
                digits++;
            }
            if (i < input.length() && Common.isTabLfFfCrOrSpace(input.charAt(i))) {
                i++;
            }
            if (value == 0 || value > 0x10FFFF || value >= 0xD800 && value <= 0xDFFF) {
                value = 0xFFFD;
            }
            return ((long) i << 32) | value;
        }
        int codePoint = input.codePointAt(i);
        return ((long) (i + Character.charCount(codePoint)) << 32) | codePoint;
    }

    private static String unescapeCSS(String value) {
        return unescape(value, false);
    }

    private static String unescapeNth(String expression) {
        return unescape(expression, true);
    }

    // In An+B escaped letters are safe. Escaped digits and trailing whitespace are accepted only in
    // an n-digits suffix, and minus after n or before an initial n; other escapes change token types.
    private static String unescape(String value, boolean nth) {
        if (value.indexOf('\\') < 0) {
            return value;
        }
        StringBuilder sb = new StringBuilder(value.length());
        int state = 0; // 0: outside n-digits, 1: after n-, 2: after a digit, 3: after escaped whitespace
        int i = 0;
        while (i < value.length()) {
            char c = value.charAt(i);
            if (c != '\\') {
                if (nth) {
                    state = nthState(sb, c, state);
                }
                sb.append(c);
                i++;
                continue;
            }
            long escape = decodeEscape(value, i);
            if (nth) {
                int codePoint = escapeCodePoint(escape);
                boolean letter = Common.isUpperOrLowerCaseASCIILetter(codePoint);
                boolean minus = codePoint == '-' && (endsWithN(sb) || onlyNthTrivia(sb) && isN(value, escapeEnd(escape)));
                boolean digit = Common.isASCIIDigit(codePoint) && state > 0 && state < 3;
                boolean whitespace = Common.isTabLfFfCrOrSpace(codePoint) && state >= 2;
                if (isLineContinuation(escape) || !letter && !minus && !digit && !whitespace) {
                    throw new ParserException("n-th rule couldn't be parsed (" + value + ")");
                }
                state = whitespace ? 3 : nthState(sb, codePoint, state);
                sb.appendCodePoint(codePoint);
            } else if (!isLineContinuation(escape)) {
                sb.appendCodePoint(escapeCodePoint(escape));
            }
            i = escapeEnd(escape);
        }
        return sb.toString();
    }

    private static boolean endsWithN(StringBuilder sb) {
        return sb.length() > 0 && (sb.charAt(sb.length() - 1) | 0x20) == 'n';
    }

    private static boolean isN(String value, int index) {
        if (index < value.length() && value.charAt(index) == '\\') {
            long escape = decodeEscape(value, index);
            return !isLineContinuation(escape) && (escapeCodePoint(escape) | 0x20) == 'n';
        }
        return index < value.length() && (value.charAt(index) | 0x20) == 'n';
    }

    private static boolean onlyNthTrivia(StringBuilder sb) {
        for (int i = 0; i < sb.length(); i++) {
            if (!Common.isTabLfFfCrOrSpace(sb.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static int nthState(StringBuilder sb, int c, int state) {
        if (c == '-' && endsWithN(sb)) {
            return 1;
        }
        return Common.isASCIIDigit(c) && state > 0 && state < 3 ? 2 : 0;
    }

    private static int getActionTypes(char c) {
        return switch (c) {
            case '~' -> ATTR_ACTION_ELEMENT;
            case '^' -> ATTR_ACTION_START;
            case '$' -> ATTR_ACTION_END;
            case '*' -> ATTR_ACTION_ANY;
            case '!' -> ATTR_ACTION_NOT;
            case '|' -> ATTR_ACTION_HYPHEN;
            default -> -1;
        };
    }

    private static boolean isQuote(char c) {
        return c == '\'' || c == '"';
    }

    private static String stripComments(String value) {
        if (!value.contains("/*")) {
            return value;
        }
        StringBuilder sb = new StringBuilder(value.length());
        char quote = 0;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' && i + 1 < value.length()) {
                sb.append(c).append(value.charAt(++i));
            } else if (isQuote(c)) {
                if (quote == 0) {
                    quote = c;
                } else if (quote == c) {
                    quote = 0;
                }
                sb.append(c);
            } else if (quote == 0 && c == '/' && i + 1 < value.length() && value.charAt(i + 1) == '*') {
                int end = value.indexOf("*/", i + 2);
                sb.append(' ');
                i = end < 0 ? value.length() : end + 1;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static final class ParseSelector {
        private final String input;
        private final int depth;
        private final boolean relative;
        private final Set<String> declaredPrefixes;
        private int index;

        private ParseSelector(String input, int depth, boolean relative, Set<String> declaredPrefixes) {
            if (depth > MAX_DEPTH) {
                throw new ParserException("Selector is nested too deeply, max " + MAX_DEPTH + ", current " + depth);
            }
            this.input = input;
            this.depth = depth;
            this.relative = relative;
            this.declaredPrefixes = declaredPrefixes;
        }

        private static List<List<CssSelector>> parseList(String input, int depth, boolean relative, boolean forgiving,
                Set<String> declaredPrefixes) {
            var result = new ArrayList<List<CssSelector>>();
            int start = 0;
            while (true) {
                int comma = scan(input, start, false);
                int end = comma < 0 ? input.length() : comma;
                try {
                    result.add(new ParseSelector(input.substring(start, end), depth, relative, declaredPrefixes).parse());
                } catch (ParserException e) {
                    if (!forgiving) {
                        throw e;
                    }
                }
                if (comma < 0) {
                    return result;
                }
                start = comma + 1;
            }
        }

        private static char closing(char open) {
            return open == '(' ? ')' : open == '[' ? ']' : '}';
        }

        private static int stringEnd(String input, int start) {
            char quote = input.charAt(start);
            for (int i = start + 1; i < input.length(); i++) {
                char c = input.charAt(i);
                if (c == '\\') {
                    i++;
                } else if (c == quote) {
                    return i;
                }
            }
            return input.length();
        }

        private static int commentEnd(String input, int start) {
            int end = input.indexOf("*/", start + 2);
            return end < 0 ? input.length() : end + 2;
        }

        // Find a top-level comma, or the end of a block. EOF closes open blocks and strings.
        private static int scan(String input, int start, boolean block) {
            var blocks = new StringBuilder();
            if (block) {
                blocks.append(closing(input.charAt(start)));
            }
            for (int i = block ? start + 1 : start; i < input.length(); i++) {
                char c = input.charAt(i);
                if (c == ',' && blocks.length() == 0) {
                    return i;
                } else if (c == '\\') {
                    i++;
                } else if (isQuote(c)) {
                    i = stringEnd(input, i);
                    if (i >= input.length()) {
                        return block ? input.length() : -1;
                    }
                } else if (c == '/' && i + 1 < input.length() && input.charAt(i + 1) == '*') {
                    i = commentEnd(input, i) - 1;
                } else if (c == '(' || c == '[' || c == '{') {
                    blocks.append(closing(c));
                } else if (blocks.length() > 0 && c == blocks.charAt(blocks.length() - 1)) {
                    blocks.setLength(blocks.length() - 1);
                    if (block && blocks.length() == 0) {
                        return i;
                    }
                }
            }
            return block ? input.length() : -1;
        }

        private char charAt(int i) {
            return i >= 0 && i < input.length() ? input.charAt(i) : 0;
        }

        private CssSelector last(List<CssSelector> tokens) {
            return tokens.isEmpty() ? null : tokens.get(tokens.size() - 1);
        }

        private ParserException invalid() {
            return new ParserException(input + " is not a valid selector");
        }

        private void skipComments() {
            while (charAt(index) == '/' && charAt(index + 1) == '*') {
                index = commentEnd(input, index);
            }
        }

        private void skipTrivia() {
            while (index < input.length()) {
                if (Common.isTabLfFfCrOrSpace(charAt(index))) {
                    index++;
                } else if (charAt(index) == '/' && charAt(index + 1) == '*') {
                    skipComments();
                } else {
                    return;
                }
            }
        }

        private boolean wouldStartIdent(int i) {
            return i < input.length() && RE_NAME.matcher(input).region(i, input.length()).lookingAt();
        }

        private String getName() {
            var matcher = RE_NAME.matcher(input).region(index, input.length());
            if (!matcher.lookingAt()) {
                throw new ParserException("Expected name, found " + input.substring(index));
            }
            index = matcher.end();
            return unescapeCSS(matcher.group());
        }

        private List<CssSelector> parse() {
            var tokens = new ArrayList<CssSelector>(3);
            while (index < input.length()) {
                char c = charAt(index);
                if (c == '/' && charAt(index + 1) == '*') {
                    skipComments();
                    continue;
                }
                if (Common.isTabLfFfCrOrSpace(c)) {
                    if (!tokens.isEmpty() && !isCombinator(last(tokens))) {
                        tokens.add(combinator(CT_DESCENDANT));
                    }
                    skipTrivia();
                    continue;
                }
                switch (c) {
                    case '>', '<', '~', '+' -> {
                        index++;
                        addCombinator(tokens, switch (c) {
                            case '>' -> CT_CHILD;
                            case '<' -> CT_PARENT;
                            case '~' -> CT_SIBLING;
                            default -> CT_ADJACENT;
                        });
                        skipTrivia();
                    }
                    case '.' -> {
                        index++;
                        tokens.add(attribute("class", ATTR_ACTION_ELEMENT, getName(), IGNORE_CASE_QUIRKS, null));
                    }
                    case '#' -> {
                        index++;
                        tokens.add(attribute("id", ATTR_ACTION_EQUALS, getName(), IGNORE_CASE_QUIRKS, null));
                    }
                    case '[' -> tokens.add(parseAttribute());
                    case ':' -> tokens.add(parsePseudo());
                    default -> parseTypeSelector(tokens);
                }
            }
            if (isDescendant(last(tokens))) {
                tokens.remove(tokens.size() - 1);
            }
            if (tokens.isEmpty()) {
                throw new ParserException("Empty selector: " + input);
            }
            if (isCombinator(tokens.get(0)) && !relative || isCombinator(last(tokens))) {
                throw invalid();
            }
            return tokens;
        }

        private void addCombinator(List<CssSelector> tokens, int type) {
            if (isDescendant(last(tokens))) {
                tokens.set(tokens.size() - 1, combinator(type));
            } else if (isCombinator(last(tokens))) {
                throw new ParserException("Did not expect successive combinators: " + input);
            } else {
                tokens.add(combinator(type));
            }
        }

        private void checkNamespace(String namespace) {
            if (declaredPrefixes != null && namespace != null && !namespace.isEmpty() && !"*".equals(namespace)
                    && !declaredPrefixes.contains(namespace)) {
                throw new ParserException("Undeclared namespace prefix: " + namespace);
            }
        }

        private void parseTypeSelector(List<CssSelector> tokens) {
            if (!tokens.isEmpty() && !isCombinator(last(tokens))) {
                throw invalid();
            }
            char first = charAt(index);
            if (first == '|' && charAt(index + 1) == '|') {
                index += 2;
                addCombinator(tokens, CT_COLUMN_COMBINATOR);
                return;
            }
            boolean universal = first == '*';
            String name;
            if (universal) {
                index++;
                name = "*";
            } else {
                name = first == '|' ? "" : getName();
            }
            String namespace = null;
            if (charAt(index) == '|' && charAt(index + 1) != '|') {
                namespace = name;
                if (charAt(index + 1) == '*') {
                    universal = true;
                    name = "*";
                    index += 2;
                } else {
                    universal = false;
                    index++;
                    name = getName();
                }
            }
            checkNamespace(namespace);
            tokens.add(universal ? universal(namespace) : tag(name, namespace));
        }

        private String readString() {
            char quote = charAt(index++);
            var value = new StringBuilder();
            while (index < input.length()) {
                char c = charAt(index);
                if (c == quote) {
                    index++;
                    break;
                }
                if (c == '\\') {
                    long escape = decodeEscape(input, index);
                    if (!isLineContinuation(escape)) {
                        value.appendCodePoint(escapeCodePoint(escape));
                    }
                    index = escapeEnd(escape);
                } else {
                    int codePoint = input.codePointAt(index);
                    value.appendCodePoint(codePoint);
                    index += Character.charCount(codePoint);
                }
            }
            return value.toString();
        }

        private CssSelector parseAttribute() {
            index++;
            skipTrivia();
            String namespace = null;
            String name;
            if (charAt(index) == '|') {
                index++;
                name = getName();
            } else if (charAt(index) == '*' && charAt(index + 1) == '|') {
                namespace = "*";
                index += 2;
                name = getName();
            } else {
                name = getName();
                if (charAt(index) == '|' && charAt(index + 1) != '=') {
                    namespace = name;
                    index++;
                    name = getName();
                }
            }
            checkNamespace(namespace);
            while (charAt(index) == ':') {
                index++;
                name = name + ":" + getName();
            }
            skipTrivia();

            int action = ATTR_ACTION_EXISTS;
            int possibleAction = getActionTypes(charAt(index));
            if (possibleAction != -1) {
                action = possibleAction;
                if (charAt(index + 1) != '=') {
                    throw new ParserException("Expected '='");
                }
                index += 2;
                skipTrivia();
            } else if (charAt(index) == '=') {
                action = ATTR_ACTION_EQUALS;
                index++;
                skipTrivia();
            }
            if (action != ATTR_ACTION_EXISTS && (index >= input.length() || charAt(index) == ']')) {
                throw invalid();
            }

            String value = "";
            int ignoreCase = IGNORE_CASE_UNKNOWN;
            if (action != ATTR_ACTION_EXISTS) {
                value = isQuote(charAt(index)) ? readString() : getName();
                skipTrivia();
                if (wouldStartIdent(index)) {
                    String flag = Common.convertToAsciiLowerCase(getName());
                    if ("i".equals(flag)) {
                        ignoreCase = IGNORE_CASE_TRUE;
                    } else if ("s".equals(flag)) {
                        ignoreCase = IGNORE_CASE_FALSE;
                    } else {
                        throw invalid();
                    }
                    skipTrivia();
                }
            }
            if (index < input.length()) {
                if (charAt(index) != ']') {
                    throw new ParserException("Attribute selector didn't terminate");
                }
                index++;
            }
            return attribute(name, action, value, ignoreCase, namespace);
        }

        private String readBlock() {
            int end = scan(input, index, true);
            String value = input.substring(index + 1, end);
            index = end < input.length() ? end + 1 : end;
            return value;
        }

        private CssSelector parsePseudo() {
            boolean pseudoElement = charAt(index + 1) == ':';
            index += pseudoElement ? 2 : 1;
            skipComments();
            String name = Common.convertToAsciiLowerCase(getName());
            if (pseudoElement || PSEUDO_ELEMENTS.contains(name)) {
                String data = pseudoElement && charAt(index) == '(' ? unescapeCSS(stripComments(readBlock())) : null;
                return pseudoElement(name, data);
            }
            if (charAt(index) != '(') {
                return pseudo(name, null, null);
            }

            String value = readBlock();
            if (UNPACK_PSEUDOS.contains(name)) {
                var subselectors = parseList(value, depth + 1, "has".equals(name), FORGIVING_PSEUDOS.contains(name), declaredPrefixes);
                return pseudo(name, null, subselectors);
            }
            value = stripComments(value);
            if ("contains".equals(name) || "icontains".equals(name)) {
                String candidate = trimCSSWhitespace(value);
                if (candidate.length() >= 2) {
                    char quote = candidate.charAt(0);
                    if (quote == candidate.charAt(candidate.length() - 1) && isQuote(quote)) {
                        value = candidate.substring(1, candidate.length() - 1);
                    }
                }
            }
            return pseudo(name, NTH_PSEUDOS.contains(name) ? value : unescapeCSS(value), null);
        }
    }

    private static final Pattern NTH_ANB = Pattern.compile("([+-]?\\d*+)n(?:[ \\t\\n\\f\\r]*+([+-])[ \\t\\n\\f\\r]*+(\\d++))?");
    private static final Pattern NTH_INTEGER = Pattern.compile("[+-]?\\d++");

    private static String trimCSSWhitespace(String value) {
        int start = 0;
        int end = value.length();
        while (start < end && Common.isTabLfFfCrOrSpace(value.charAt(start))) {
            start++;
        }
        while (end > start && Common.isTabLfFfCrOrSpace(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(start, end);
    }

    // Parses an+b (or "even"/"odd"), packing a in the upper 32 bits and b in the lower 32 bits.
    static long parseNthAB(String expression) {
        String expr = Common.convertToAsciiLowerCase(trimCSSWhitespace(unescapeNth(expression)));
        if ("even".equals(expr) || "odd".equals(expr)) {
            return (2L << 32) | ("odd".equals(expr) ? 1 : 0);
        }
        Matcher anb = NTH_ANB.matcher(expr);
        if (anb.matches()) {
            int a = signedNumber(anb.group(1));
            int b = anb.group(3) == null ? 0 : signedNumber(anb.group(2) + anb.group(3));
            return ((long) a << 32) | (b & 0xFFFFFFFFL);
        }
        if (!NTH_INTEGER.matcher(expr).matches()) {
            throw new ParserException("n-th rule couldn't be parsed (" + expression + ")");
        }
        return signedNumber(expr) & 0xFFFFFFFFL;
    }

    private static int signedNumber(String number) {
        boolean negative = number.startsWith("-");
        String digits = negative || number.startsWith("+") ? number.substring(1) : number;
        long value = 0;
        for (int i = 0; i < digits.length(); i++) {
            value = Math.min(value * 10 + digits.charAt(i) - '0', Integer.MAX_VALUE);
        }
        if (digits.isEmpty()) {
            return negative ? -1 : 1;
        }
        return negative ? -(int) value : (int) value;
    }

    static boolean testNth(long ab, int i) {
        int a = (int) (ab >> 32);
        int b = (int) ab;
        if (b < 0 && a <= 0) return false;
        if (a == 0) return i == b;
        int absA = Math.abs(a);
        int bMod = Math.floorMod(b, absA);
        return (a > 0 ? i >= b : i <= b) && i % absA == bMod;
    }
}
