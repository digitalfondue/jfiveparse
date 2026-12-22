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
import java.util.function.IntPredicate;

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

    static final int IGNORE_CASE_UNKNOWN = -1;
    static final int IGNORE_CASE_TRUE = 0;
    static final int IGNORE_CASE_FALSE = 1;
    static final int IGNORE_CASE_QUIRKS = 2;

    static final int CT_CHILD = 0;
    static final int CT_SIBLING = 1; // subsequent-sibling combinator: "~"
    static final int CT_ADJACENT = 2; // next-sibling combinator: "+"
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
        final String namespace;
        final String value;
        final List<List<CssSelector>> subselectors;
        final int type;
        final int ignoreCase;
        IntPredicate nth;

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

    static CssSelector combinator(int type) {
        return new CssSelector(CssSelector.COMBINATOR, null, null, null, null, type, 0);
    }

    static CssSelector tag(String name, String namespace) {
        return new CssSelector(CssSelector.TAG, name, namespace, null, null, 0, 0);
    }

    static CssSelector attribute(String name, int action, String value, int ignoreCase, String namespace) {
        return new CssSelector(CssSelector.ATTRIBUTE, name, namespace, value, null, action, ignoreCase);
    }

    static CssSelector pseudoElement(String name, String data) {
        return new CssSelector(CssSelector.PSEUDO_ELEMENT, name, null, data, null, 0, 0);
    }

    static CssSelector pseudo(String name, String data, List<List<CssSelector>> subselectors) {
        return new CssSelector(CssSelector.PSEUDO, name, null, data, subselectors, 0, 0);
    }

    static CssSelector internal(String name) {
        return new CssSelector(CssSelector.INTERNAL, name, null, null, null, 0, 0);
    }

    static CssSelector universal(String namespace) {
        return new CssSelector(CssSelector.UNIVERSAL, null, namespace, null, null, 0, 0);
    }

    static boolean isCombinator(CssSelector selector) {
        return selector != null && selector.selectorType == CssSelector.COMBINATOR;
    }

    static boolean isDescendant(CssSelector selector) {
        return selector != null && selector.selectorType == CssSelector.COMBINATOR && selector.type == CT_DESCENDANT;
    }

    static List<List<CssSelector>> parseSelector(String selector) {
        List<List<CssSelector>> subselects = new ArrayList<>();
        CSS parser = new CSS(selector);
        parser.parse(subselects, 0);
        if (subselects.isEmpty()) {
            throw invalid("Empty selector");
        }
        if (parser.pos < parser.len) {
            throw invalid("Unmatched selector");
        }
        return subselects;
    }

    private final String selector;
    private final int len;
    private int pos;

    private CSS(String selector) {
        this.selector = selector;
        this.len = selector.length();
    }

    private static ParserException invalid(String msg) {
        return new ParserException(msg);
    }

    private static boolean isQuote(char c) {
        return c == '\'' || c == '"';
    }

    private static boolean isRegexSpace(char c) {
        return Common.isTabLfFfCrOrSpace(c) || c == '\u000B';
    }

    private static boolean isLineTerminator(char c) {
        return c == '\n' || c == '\r' || c == '\u0085' || c == '\u2028' || c == '\u2029';
    }

    private static int scanHexEnd(String s, int start, int end) {
        int max = Math.min(start + 6, end);
        int p = start;
        while (p < max && Common.isASCIIHexDigit(s.charAt(p))) {
            p++;
        }
        return p;
    }

    private static String unescapeCSS(String s, int start, int end) {
        int idx = s.indexOf('\\', start);
        if (idx < 0 || idx >= end) {
            return s.substring(start, end);
        }
        StringBuilder sb = new StringBuilder(end - start);
        int last = start;
        while (idx >= 0 && idx < end) {
            sb.append(s, last, idx);
            int next = idx + 1;
            if (next >= end) {
                sb.append('\\');
                last = end;
                break;
            }
            char c = s.charAt(next);
            if (Common.isASCIIHexDigit(c)) {
                int p = scanHexEnd(s, next, end);
                int cp = Integer.parseInt(s, next, p, 16);
                if (p < end && isRegexSpace(s.charAt(p))) {
                    p++;
                }
                if (cp == 0 || (cp >= 0xd800 && cp <= 0xdfff) || cp > 0x10ffff) {
                    sb.append('\ufffd');
                } else {
                    sb.appendCodePoint(cp);
                }
                last = p;
            } else if (isRegexSpace(c) || !isLineTerminator(c)) {
                sb.append(c);
                last = next + 1;
            } else {
                sb.append('\\');
                last = next;
            }
            idx = s.indexOf('\\', last);
        }
        sb.append(s, last, end);
        return sb.toString();
    }

    private static int skipWs(String s, int i, int len) {
        while (i < len && Common.isTabLfFfCrOrSpace(s.charAt(i))) {
            i++;
        }
        return i;
    }

    private void stripWs(int offset) {
        pos = skipWs(selector, pos + offset, len);
    }

    private char charAt(int idx) {
        if (idx < len) {
            return selector.charAt(idx);
        }
        throw invalid("Invalid selector");
    }

    private boolean matchChar(int idx, char c) {
        return idx < len && selector.charAt(idx) == c;
    }

    private int scanNameTail(int p) {
        while (p < len) {
            char c = selector.charAt(p);
            if (c == '\\') {
                int next = p + 1;
                if (next >= len) {
                    break;
                }
                char esc = selector.charAt(next);
                if (Common.isASCIIHexDigit(esc)) {
                    p = scanHexEnd(selector, next, len);
                    if (p < len && isRegexSpace(selector.charAt(p))) {
                        p++;
                    }
                } else if (!isLineTerminator(esc)) {
                    p += 2;
                } else {
                    break;
                }
            } else if (Common.isAlphaNumericASCII(c) || c == '_' || c == '-' || c >= 0x80) {
                p++;
            } else {
                break;
            }
        }
        return p;
    }

    private int scanNameEnd(int start) {
        if (start >= len) {
            return -1;
        }
        int end = scanNameTail(start);
        if (end > start) {
            return end;
        }
        char c = selector.charAt(start);
        if (c != '#' && c != '.' && c != '\\' && c != '=' && !isRegexSpace(c)) {
            end = scanNameTail(start + 1);
            if (end > start + 1) {
                return end;
            }
        }
        return -1;
    }

    private String getName(int offset) {
        int start = pos + offset;
        int end = scanNameEnd(start);
        if (end < 0) {
            throw invalid("Expected name");
        }
        pos = end;
        return unescapeCSS(selector, start, end);
    }

    private String readParenValue() {
        int start = ++pos;
        char quote = 0;
        for (int depth = 1; pos < len; pos++) {
            char c = selector.charAt(pos);
            if (c == '\\') {
                pos++;
            } else if (quote != 0) {
                if (c == quote) {
                    quote = 0;
                }
            } else if (isQuote(c)) {
                quote = c;
            } else if (c == '(') {
                depth++;
            } else if (c == ')' && --depth == 0) {
                return selector.substring(start, pos++);
            }
        }
        throw invalid("Parenthesis not matched");
    }

    private static CssSelector last(List<CssSelector> tokens) {
        return tokens.isEmpty() ? null : tokens.get(tokens.size() - 1);
    }

    private static void addTraversal(List<CssSelector> tokens, int type) {
        if (isDescendant(last(tokens))) {
            tokens.set(tokens.size() - 1, combinator(type));
            return;
        }
        if (isCombinator(last(tokens))) {
            throw invalid("Did not expect successive combinators");
        }
        tokens.add(combinator(type));
    }

    private void finalizeSubselector(List<List<CssSelector>> subselects, List<CssSelector> tokens, int depth) {
        if (isDescendant(last(tokens))) {
            tokens.remove(tokens.size() - 1);
        }
        if (tokens.isEmpty()) {
            throw invalid("Empty sub-selector");
        }
        if (isCombinator(last(tokens)) || (depth == 0 && isCombinator(tokens.get(0)))) {
            throw invalid("Invalid selector");
        }
        subselects.add(tokens);
    }

    private static void checkDepth(int depth) {
        if (depth > 256) {
            throw invalid(new StringBuilder("Selector is nested too deeply, max 256, current ").append(depth).toString());
        }
    }

    private static void parseForgiving(String content, List<List<CssSelector>> out, int depth) {
        int n = content.length();
        int start = 0;
        int parens = 0;
        int brackets = 0;
        char quote = 0;
        for (int i = 0; i <= n; i++) {
            boolean atEnd = i == n;
            char c = atEnd ? ',' : content.charAt(i);
            if (!atEnd) {
                if (c == '\\') {
                    i++;
                    continue;
                }
                if (quote != 0) {
                    if (c == quote) {
                        quote = 0;
                    }
                    continue;
                }
                if (c == '/' && i + 1 < n && content.charAt(i + 1) == '*') {
                    int end = content.indexOf("*/", i + 2);
                    if (end < 0) {
                        break;
                    }
                    i = end + 1;
                    continue;
                }
                if (isQuote(c)) {
                    quote = c;
                    continue;
                }
                if (c == '(') {
                    parens++;
                    continue;
                }
                if (c == ')' && parens > 0) {
                    parens--;
                    continue;
                }
                if (c == '[') {
                    brackets++;
                    continue;
                }
                if (c == ']' && brackets > 0) {
                    brackets--;
                    continue;
                }
            }
            if (c == ',' && parens == 0 && brackets == 0) {
                try {
                    CSS p = new CSS(content.substring(start, i));
                    List<List<CssSelector>> item = new ArrayList<>();
                    p.parse(item, depth);
                    if (p.pos == p.len && !item.isEmpty() && !isCombinator(item.get(0).get(0))) {
                        out.addAll(item);
                    }
                } catch (ParserException e) {
                    if (e.getMessage() != null && e.getMessage().startsWith("Selector is nested")) {
                        throw e;
                    }
                }
                start = i + 1;
            }
        }
    }

    private void parse(List<List<CssSelector>> subselects, int depth) {
        checkDepth(depth);
        stripWs(0);
        if (pos == len) {
            return;
        }

        List<CssSelector> tokens = new ArrayList<>();
        while (pos < len) {
            char c = selector.charAt(pos);
            if (Common.isTabLfFfCrOrSpace(c)) {
                if (tokens.isEmpty() || !isDescendant(last(tokens))) {
                    if (isCombinator(last(tokens))) {
                        throw invalid("Did not expect successive combinators");
                    }
                    tokens.add(combinator(CT_DESCENDANT));
                }
                stripWs(1);
                continue;
            }
            int ct = ">~+<".indexOf(c);
            if (ct >= 0) {
                addTraversal(tokens, ct == 3 ? CT_PARENT : ct);
                stripWs(1);
                continue;
            }
            if (c == '.') {
                tokens.add(attribute("class", ATTR_ACTION_ELEMENT, getName(1), IGNORE_CASE_QUIRKS, null));
            } else if (c == '#') {
                tokens.add(attribute("id", ATTR_ACTION_EQUALS, getName(1), IGNORE_CASE_QUIRKS, null));
            } else if (c == '[') {
                tokens.add(parseAttribute());
            } else if (c == ':') {
                tokens.add(parsePseudo(depth));
            } else if (c == ',') {
                finalizeSubselector(subselects, tokens, depth);
                tokens = new ArrayList<>();
                stripWs(1);
            } else if (c == '/' && matchChar(pos + 1, '*')) {
                int end = selector.indexOf("*/", pos + 2);
                pos = end < 0 ? len : end + 2;
                if (tokens.isEmpty() || isCombinator(last(tokens))) {
                    stripWs(0);
                }
            } else {
                String namespace = null;
                String name;
                boolean universal = false;
                if (c == '*') {
                    pos++;
                    universal = true;
                    name = "*";
                } else if (c == '|') {
                    if (matchChar(pos + 1, '|')) {
                        addTraversal(tokens, CT_COLUMN_COMBINATOR);
                        stripWs(2);
                        continue;
                    }
                    name = "";
                } else {
                    int nameEnd = scanNameEnd(pos);
                    if (nameEnd < 0) {
                        break;
                    }
                    name = unescapeCSS(selector, pos, nameEnd);
                    pos = nameEnd;
                }
                if (matchChar(pos, '|') && !matchChar(pos + 1, '|')) {
                    namespace = name;
                    if (charAt(pos + 1) == '*') {
                        universal = true;
                        pos += 2;
                    } else {
                        name = getName(1);
                        universal = false;
                    }
                }
                CssSelector prev = last(tokens);
                if (prev != null && !isCombinator(prev)) {
                    throw invalid("Invalid selector");
                }
                tokens.add(universal ? universal(namespace) : tag(name, namespace));
            }
        }
        finalizeSubselector(subselects, tokens, depth);
    }

    private CssSelector parseAttribute() {
        stripWs(1);
        String name;
        String namespace = null;
        if (matchChar(pos, '|')) {
            name = getName(1);
        } else if (matchChar(pos, '*') && matchChar(pos + 1, '|')) {
            namespace = "*";
            name = getName(2);
        } else {
            name = getName(0);
            if (matchChar(pos, '|') && !matchChar(pos + 1, '=')) {
                namespace = name;
                name = getName(1);
            }
        }
        while (matchChar(pos, ':')) {
            name = new StringBuilder(name).append(':').append(getName(1)).toString();
        }
        stripWs(0);

        int action = ATTR_ACTION_EXISTS;
        char c = charAt(pos);
        int idx = "^$*!|~".indexOf(c);
        if (idx >= 0) {
            action = idx + 2;
            if (!matchChar(pos + 1, '=')) {
                throw invalid("Expected '='");
            }
            stripWs(2);
        } else if (c == '=') {
            action = ATTR_ACTION_EQUALS;
            stripWs(1);
        }

        if (action != ATTR_ACTION_EXISTS && matchChar(pos, ']')) {
            throw invalid("Invalid selector");
        }

        String value = "";
        int ignoreCase = IGNORE_CASE_UNKNOWN;
        if (action != ATTR_ACTION_EXISTS) {
            char first = charAt(pos);
            if (isQuote(first)) {
                int start = ++pos;
                while (pos < len && selector.charAt(pos) != first) {
                    pos += selector.charAt(pos) == '\\' ? 2 : 1;
                }
                if (charAt(pos) != first) {
                    throw invalid("Attribute value didn't end");
                }
                value = unescapeCSS(selector, start, pos++);
            } else {
                int start = pos;
                while (pos < len && !Common.isTabLfFfCrOrSpace(selector.charAt(pos)) && selector.charAt(pos) != ']') {
                    pos += selector.charAt(pos) == '\\' ? 2 : 1;
                }
                value = unescapeCSS(selector, start, pos);
            }
            stripWs(0);
            int flag = charAt(pos) | 0x20;
            if (flag == 'i') {
                ignoreCase = IGNORE_CASE_TRUE;
                stripWs(1);
            } else if (flag == 's') {
                ignoreCase = IGNORE_CASE_FALSE;
                stripWs(1);
            }
        }
        if (!matchChar(pos, ']')) {
            throw invalid("Attribute selector didn't terminate");
        }
        pos++;
        return attribute(name, action, value, ignoreCase, namespace);
    }

    private CssSelector parsePseudo(int depth) {
        if (matchChar(pos + 1, ':')) {
            String name = Common.convertToAsciiLowerCase(getName(2));
            String data = null;
            if (matchChar(pos, '(')) {
                String raw = readParenValue();
                data = unescapeCSS(raw, 0, raw.length());
            }
            return pseudoElement(name, data);
        }
        String name = Common.convertToAsciiLowerCase(getName(1));
        if ("before".equals(name) || "after".equals(name) || "first-line".equals(name) || "first-letter".equals(name)) {
            return pseudoElement(name, null);
        }
        String data = null;
        List<List<CssSelector>> subselectors = null;
        if (matchChar(pos, '(')) {
            if ("has".equals(name) || "not".equals(name) || "matches".equals(name)
                    || "is".equals(name) || "where".equals(name) || "host".equals(name) || "host-context".equals(name)) {
                subselectors = new ArrayList<>();
                if ("is".equals(name) || "where".equals(name)) {
                    checkDepth(depth + 1);
                    parseForgiving(readParenValue(), subselectors, depth + 1);
                } else {
                    if (pos + 1 < len && isQuote(selector.charAt(pos + 1))) {
                        throw invalid("Pseudo-selector cannot be quoted");
                    }
                    pos++;
                    parse(subselectors, depth + 1);
                    if (!matchChar(pos, ')')) {
                        throw invalid("Missing closing parenthesis");
                    }
                    pos++;
                }
            } else {
                String raw = readParenValue();
                int start = 0;
                int end = raw.length();
                if (("contains".equals(name) || "icontains".equals(name)) && end >= 2) {
                    char q = raw.charAt(0);
                    if (q == raw.charAt(end - 1) && isQuote(q)) {
                        start = 1;
                        end--;
                    }
                }
                data = unescapeCSS(raw, start, end);
            }
        }
        return pseudo(name, data, subselectors);
    }

    private static int scanDigitsEnd(String s, int i, int len) {
        while (i < len && Common.isASCIIDigit(s.charAt(i))) {
            i++;
        }
        return i;
    }

    private static int parseClampedInt(String s, int start, int end) {
        long v = 0;
        for (int i = start; i < end; i++) {
            v = Math.min(v * 10 + (s.charAt(i) - '0'), Integer.MAX_VALUE);
        }
        return (int) v;
    }

    // Parses an an+b expression (or "even"/"odd") and returns { a, b } for the rule.
    static int[] parseNthAB(String expression) {
        String expr = Common.convertToAsciiLowerCase(expression.trim());
        if ("even".equals(expr)) {
            return new int[]{2, 0};
        }
        if ("odd".equals(expr)) {
            return new int[]{2, 1};
        }
        int len = expr.length();
        if (len == 0) {
            throw invalid("Invalid nth rule");
        }
        int idx = 0;
        int sign = 1;
        char c = expr.charAt(0);
        if (c == '-' || c == '+') {
            sign = c == '-' ? -1 : 1;
            idx++;
        }
        int end = scanDigitsEnd(expr, idx, len);
        int number = end == idx ? -1 : parseClampedInt(expr, idx, end);
        idx = end;

        int a = 0;
        if (idx < len && expr.charAt(idx) == 'n') {
            a = sign * (number != -1 ? number : 1);
            idx = skipWs(expr, idx + 1, len);
            if (idx < len) {
                c = expr.charAt(idx);
                if (c != '-' && c != '+') {
                    throw invalid("Invalid nth rule");
                }
                sign = c == '-' ? -1 : 1;
                idx = skipWs(expr, idx + 1, len);
                end = scanDigitsEnd(expr, idx, len);
                number = end == idx ? -1 : parseClampedInt(expr, idx, end);
                idx = end;
                if (number == -1) {
                    throw invalid("Invalid nth rule");
                }
            } else {
                sign = 0;
                number = 0;
            }
        }
        if (number == -1 || idx < len) {
            throw invalid("Invalid nth rule");
        }
        return new int[]{a, sign * number};
    }

    static IntPredicate parseNth(String expression) {
        int[] ab = parseNthAB(expression);
        int a = ab[0], b = ab[1];
        int absA = a == 0 ? 1 : Math.abs(a);
        int bMod = Math.floorMod(b, absA);
        return i -> i > 0 && (a == 0 ? i == b : (a > 0 ? i >= b : i <= b) && i % absA == bMod);
    }
}
