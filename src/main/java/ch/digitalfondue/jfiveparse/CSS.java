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
import java.util.Locale;
import java.util.function.IntPredicate;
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

    private static final Pattern RE_NAME = Pattern.compile("^[^#.\\\\\\s=]?(?:\\\\(?:[\\da-fA-F]{1,6}\\s?|.)|[\\w\\u0080-\\uFFFF\\x{10000}-\\x{10FFFF}-])+");
    private static final Pattern RE_ESCAPE = Pattern.compile("\\\\([\\da-f]{1,6}\\s?|(\\s)|.)", Pattern.CASE_INSENSITIVE);


    // expose it on the JFiveParse class (?)
    static List<List<CssSelector>> parseSelector(String selector) {
        try {
            List<List<CssSelector>> subselects = new ArrayList<>();
            int endIndex = new ParseSelector(subselects, selector, 0, 0, false).parse();
            if (subselects.isEmpty()) {
                throw new ParserException("Empty selector: " + selector);
            }
            if (endIndex < selector.length()) {
                throw new ParserException("Unmatched selector: " + selector.substring(endIndex));
            }
            for (var sub : subselects) {
                if (!sub.isEmpty() && isCombinator(sub.get(0))) {
                    throw new ParserException(selector + " is not a valid selector");
                }
            }
            return subselects;
        } catch (IndexOutOfBoundsException e) {
            throw new ParserException("Parse selector for selector " + selector, e);
        }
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
        final String namespace;
        final String value;
        final List<List<CssSelector>> subselectors;
        final int type;
        final int ignoreCase;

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
        return isCombinator(selector) && selector.type == CT_DESCENDANT;
    }

    static final int CT_CHILD = 0;
    static final int CT_SIBLING = 1; // subsequent-sibling combinator: "~"
    static final int CT_ADJACENT = 2; // next-sibling combinator: "+"
    static final int CT_DESCENDANT = 3;
    static final int CT_PARENT = 4;
    static final int CT_COLUMN_COMBINATOR = 5;

    //
    static final int ATTR_ACTION_EQUALS = 0;
    static final int ATTR_ACTION_EXISTS = 1;
    static final int ATTR_ACTION_START = 2;
    static final int ATTR_ACTION_END = 3;
    static final int ATTR_ACTION_ANY = 4;
    static final int ATTR_ACTION_NOT = 5;
    static final int ATTR_ACTION_HYPHEN = 6;
    static final int ATTR_ACTION_ELEMENT = 7;

    private static final String QUOTED_REPLACEMENT = Matcher.quoteReplacement("\ufffd");

    private static String unescapeCSS(String cssString) {
        try {
            return RE_ESCAPE.matcher(cssString).replaceAll((r) -> {
                String escaped = r.group(1);
                boolean isHexNumber = true;
                int codePoint = 0;
                try {
                    codePoint = Integer.parseInt(r.group(1).trim(), 16);
                } catch (NumberFormatException nfe) {
                    isHexNumber = false;
                }
                boolean isWhiteSpace = r.group(2) != null;
                if (!isHexNumber || isWhiteSpace) {
                    return Matcher.quoteReplacement(escaped);
                }
                // https://www.w3.org/TR/css-syntax-3/#consume-escaped-code-point
                // 0 || surrogate || over max code point -> use  replacement
                if (codePoint == 0 || (codePoint >= 0xd8_00 && codePoint <= 0xdf_ff) || codePoint > 0x10_ff_ff) {
                    return QUOTED_REPLACEMENT;
                }
                return Matcher.quoteReplacement(new String(Character.toChars(codePoint)));
            });
        } catch (IllegalArgumentException e) {
            throw new ParserException("Error while unescaping a CSS string " + cssString);
        }
    }

    private static int getActionTypes(char c) {
        return switch (c) {
            case '~' /*Tilde*/ -> ATTR_ACTION_ELEMENT;
            case '^' /*Circumflex*/ -> ATTR_ACTION_START;
            case '$' /*Dollar*/ -> ATTR_ACTION_END;
            case '*' /*Asterisk*/ -> ATTR_ACTION_ANY;
            case '!' /*ExclamationMark*/ -> ATTR_ACTION_NOT;
            case '|' /* Pipe */ -> ATTR_ACTION_HYPHEN;
            default -> -1;
        };
    }

    private static boolean isQuote(char c) {
        return c == '\'' || c == '"';
    }


    private static boolean isPseudosToPseudoElements(String name) {
        return switch (name) {
            case "before", "after", "first-line", "first-letter" -> true;
            default -> false;
        };
    }

    private static boolean isUnpackPseudos(String name) {
        return switch (name) {
            case "has", "not", "matches", "is", "where", "host", "host-context" -> true;
            default -> false;
        };
    }



    private static final class ParseSelector {

        private final List<List<CssSelector>> subselects;
        private final String selector;
        private final int selectorLength;
        private final int depth;
        private final boolean forgiving;
        private List<CssSelector> tokens = new ArrayList<>();
        private int selectorIndex;

        ParseSelector(List<List<CssSelector>> subselects, String selector, int selectorIndex, int depth, boolean forgiving) {
            if (depth > 256) {
                throw new ParserException("Selector is nested too deeply, max 256, current " + depth);
            }
            this.subselects = subselects;
            this.selector = selector;
            this.selectorLength = selector.length();
            this.selectorIndex = selectorIndex;
            this.depth = depth;
            this.forgiving = forgiving;
        }

        CssSelector lastToken() {
            return tokens.isEmpty() ? null : tokens.get(tokens.size() - 1);
        }


        String getName(int offset) {
            Matcher matcher = RE_NAME.matcher(selector.substring(selectorIndex + offset));
            if (!matcher.find()) {
                throw new ParserException("Expected name, found " + selector.substring(selectorIndex));
            }
            String name = matcher.group();
            selectorIndex += offset + name.length();
            return unescapeCSS(name);
        }

        void stripWhitespace(int offset) {
            selectorIndex += offset;

            while (selectorIndex < selectorLength && Common.isTabLfFfCrOrSpace(charAt(selectorIndex))) {
                selectorIndex++;
            }
        }

        String readValueWithParenthesis() {
            selectorIndex += 1;
            int start = selectorIndex;
            boolean isInSingleQuote = false;
            boolean isInDoubleQuote = false;
            for (int counter = 1; selectorIndex < selectorLength; selectorIndex++) {
                char c = charAt(selectorIndex);
                if (c == '\\') {
                    selectorIndex++;
                    continue;
                }
                if (c == '\'' && !isInDoubleQuote) {
                    isInSingleQuote = !isInSingleQuote;
                    continue;
                }
                if (c == '"' && !isInSingleQuote) {
                    isInDoubleQuote = !isInDoubleQuote;
                    continue;
                }
                if (isInSingleQuote || isInDoubleQuote) {
                    continue;
                }
                if (c == '(') {
                    counter++;
                } else if (c == ')') {
                    counter--;
                    if (counter == 0) {
                        return selector.substring(start, selectorIndex++);
                    }
                }
            }
            throw new ParserException("Parenthesis not matched");
        }

        void ensureNotCombinator() {
            if (isCombinator(lastToken())) {
                throw new ParserException("Did not expect successive combinators.");
            }
        }

        void addTraversal(int type) {
            if (isDescendant(lastToken())) {
                tokens.set(tokens.size() - 1, combinator(type));
                return;
            }

            ensureNotCombinator();

            tokens.add(combinator(type));
        }

        void addSpecialAttribute(String name, int action) {
            tokens.add(attribute(
                    name,
                    action,
                    getName(1),
                    IGNORE_CASE_QUIRKS,
                    null)
            );
        }

        void finalizeSubselector() {
            if (isDescendant(lastToken())) {
                tokens.remove(tokens.size()-1);
            }

            if (isCombinator(lastToken())) {
                throw new ParserException(selector + " is not a valid selector");
            }

            if (tokens.isEmpty()) {
                throw new ParserException("Empty sub-selector");
            }

            subselects.add(tokens);
        }

        int parse() {
            stripWhitespace(0);

            if (selectorLength == selectorIndex) {
                return selectorIndex;
            }

            loop:
            while (selectorIndex < selectorLength) {
                var firstChar = charAt(selectorIndex);
                switch (firstChar) {
                    // whitespace
                    case 9: // tab
                    case 10: // newline
                    case 12: // formfeed
                    case 13: // carriage return
                    case 32: // space
                    {
                        if (tokens.isEmpty() || !isDescendant(lastToken())) {
                            ensureNotCombinator();
                            tokens.add(combinator(CT_DESCENDANT));
                        }
                        stripWhitespace(1);
                        break;
                    }
                    // Traversals
                    case '>': // GreaterThan
                    {
                        addTraversal(CT_CHILD);
                        stripWhitespace(1);
                        break;
                    }
                    case '<': // LessThan
                    {
                        addTraversal(CT_PARENT);
                        stripWhitespace(1);
                        break;
                    }
                    case '~': //Tilde
                    {
                        addTraversal(CT_SIBLING);
                        stripWhitespace(1);
                        break;
                    }
                    case '+': //Plus
                    {
                        addTraversal(CT_ADJACENT);
                        stripWhitespace(1);
                        break;
                    }
                    // Special attribute selectors: .class, #id
                    case '.': //Period
                    {
                        addSpecialAttribute("class", ATTR_ACTION_ELEMENT);
                        break;
                    }
                    case '#': //Hash
                    {
                        addSpecialAttribute("id", ATTR_ACTION_EQUALS);
                        break;
                    }
                    case '[': // LeftSquareBracket
                    {
                        stripWhitespace(1);
                        String name;
                        String namespace = null;

                        if (charAtIsEqual(selectorIndex, '|')) { // Pipe
                            // Equivalent to no namespace
                            name = getName(1);
                        } else if (selector.startsWith("*|", selectorIndex)) {
                            namespace = "*";
                            name = getName(2);
                        } else {
                            name = getName(0);

                            if (charAtIsEqual(selectorIndex, '|') /* Pipe */ && !charAtIsEqual(selectorIndex + 1, '=') /* Equal */) {
                                namespace = name;
                                name = getName(1);
                            }
                        }

                        // Support unescaped colons in attribute names (e.g., xml:lang)
                        while (selector.charAt(selectorIndex) == ':') {
                            name = name + ":" + getName(1);
                        }

                        stripWhitespace(0);
                        // Determine comparison operation
                        int action = ATTR_ACTION_EXISTS;
                        int possibleAction = getActionTypes(charAt(selectorIndex));
                        if (possibleAction != -1) {
                            action = possibleAction;
                            if (!charAtIsEqual(selectorIndex + 1, '=')) {
                                throw new ParserException("Expected '='");
                            }

                            stripWhitespace(2);
                        } else if (charAtIsEqual(selectorIndex, '=')) {
                            action = ATTR_ACTION_EQUALS;
                            stripWhitespace(1);
                        }

                        if (action != ATTR_ACTION_EXISTS && charAtIsEqual(selectorIndex, ']')) {
                            throw new ParserException(selector + " is not a valid selector");
                        }

                        String value = "";
                        int ignoreCase = IGNORE_CASE_UNKNOWN;

                        if (action != ATTR_ACTION_EXISTS) {
                            if (isQuote(charAt(selectorIndex))) {
                                char quote = charAt(selectorIndex);
                                selectorIndex += 1;
                                int sectionStart = selectorIndex;
                                while (selectorIndex < selectorLength && charAt(selectorIndex) != quote) {
                                    selectorIndex +=
                                            // Skip next character if it is escaped
                                            charAt(selectorIndex) == '\\' ? 2 : 1;
                                }
                                if (charAt(selectorIndex) != quote) {
                                    throw new ParserException("Attribute value didn't end");
                                }
                                value = unescapeCSS(selector.substring(sectionStart, selectorIndex));
                                selectorIndex += 1;
                            } else {
                                int valueStart = selectorIndex;
                                while (selectorIndex < selectorLength && !Common.isTabLfFfCrOrSpace(charAt(selectorIndex)) && charAt(selectorIndex) != ']') {
                                    selectorIndex +=
                                            // Skip next character if it is escaped
                                            charAt(selectorIndex) == '\\' ? 2 : 1;
                                }

                                value = unescapeCSS(selector.substring(valueStart, selectorIndex));
                            }

                            stripWhitespace(0);
                            switch (charAt(selectorIndex) | 0x20) {
                                // If the forceIgnore flag is set (either 'i' or 's'), use that value
                                case 'i': {
                                    ignoreCase = IGNORE_CASE_TRUE;
                                    stripWhitespace(1);
                                    break;
                                }
                                case 's': {
                                    ignoreCase = IGNORE_CASE_FALSE;
                                    stripWhitespace(1);
                                    break;
                                }
                            }
                        }

                        if (!charAtIsEqual(selectorIndex, ']')) {
                            throw new ParserException("Attribute selector didn't terminate");
                        }

                        selectorIndex += 1;
                        tokens.add(attribute(name, action, value, ignoreCase, namespace));
                        break;
                    }
                    case ':': {
                        if (charAtIsEqual(selectorIndex + 1, ':')) {
                            String name = getName(2).toLowerCase(Locale.ROOT);
                            String data = charAtIsEqual(selectorIndex, '(') ? unescapeCSS(readValueWithParenthesis()) : null;
                            tokens.add(pseudoElement(name, data));
                            break;
                        }

                        String name = getName(1).toLowerCase(Locale.ROOT);
                        if (isPseudosToPseudoElements(name)) {
                            tokens.add(pseudoElement(name, null));
                            break;
                        }

                        String data = null;
                        List<List<CssSelector>> subselectors = null;
                        if (charAtIsEqual(selectorIndex, '(')) {
                            if (isUnpackPseudos(name)) {
                                if (canCharAt(selectorIndex + 1) && isQuote(charAt(selectorIndex + 1))) {
                                    throw new ParserException("Pseudo-selector " + name + " cannot be quoted");
                                }

                                subselectors = new ArrayList<>();
                                boolean forgiving = "is".equals(name) || "where".equals(name);
                                selectorIndex = new ParseSelector(subselectors, selector, selectorIndex + 1, depth + 1, forgiving).parse();
                                if (!charAtIsEqual(selectorIndex, ')')) {
                                    throw new ParserException("Missing closing parenthesis in :" + name + " (" + selector + ")");
                                }
                                selectorIndex += 1;
                            } else {
                                String value = readValueWithParenthesis();
                                if (("contains".equals(name) || "icontains".equals(name)) && value.length() >= 2) {
                                    char quot = value.charAt(0);
                                    if (quot == value.charAt(value.length() - 1) && isQuote(quot)) {
                                        value = value.substring(1, value.length() - 1);
                                    }
                                }
                                data = unescapeCSS(value);
                            }
                        }
                        tokens.add(pseudo(name, data, subselectors));
                        break;
                    }
                    case ',': {
                        finalizeSubselector();
                        tokens = new ArrayList<>();
                        stripWhitespace(1);
                        break;
                    }
                    default: {
                        if (selector.startsWith("/*", selectorIndex)) {
                            int endIndex = selector.indexOf("*/", selectorIndex + 2);
                            selectorIndex = endIndex < 0 ? selectorLength : endIndex + 2;
                            // Remove whitespace (also after a combinator)
                            if (tokens.isEmpty() || isCombinator(lastToken())) {
                                stripWhitespace(0);
                            }

                            break;
                        }
                        String namespace = null;
                        String name;
                        boolean universal = false;
                        if (firstChar == '*') {
                            selectorIndex += 1;
                            universal = true;
                            name = "*";
                        } else if (firstChar == '|') {
                            name = "";
                            if (charAtIsEqual(selectorIndex + 1, '|')) {
                                addTraversal(CT_COLUMN_COMBINATOR);
                                stripWhitespace(2);
                                break;
                            }
                        } else if (RE_NAME.matcher(selector.substring(selectorIndex)).find()) {
                            name = getName(0);
                        } else {
                            break loop;
                        }
                        if (charAtIsEqual(selectorIndex, '|') && !charAtIsEqual(selectorIndex + 1, '|')) {
                            namespace = name;
                            if (charAt(selectorIndex + 1) == '*') {
                                name = "*";
                                universal = true;
                                selectorIndex += 2;
                            } else {
                                name = getName(1);
                                universal = false;
                            }
                        }
                        // type or universal selector can only come first
                        var ltoken = lastToken();
                        if (ltoken != null && !isCombinator(ltoken)) {
                            throw new ParserException(selector + " is not a valid selector");
                        }
                        tokens.add(universal ? universal(namespace) : tag(name, namespace));
                    }
                }
            }

            finalizeSubselector();
            return selectorIndex;
        }


        private boolean charAtIsEqual(int i, char toCompare) {
            return i < selectorLength && selector.charAt(i) == toCompare;
        }

        private char charAt(int idx) {
            if (idx < selectorLength) {
                return selector.charAt(idx);
            }
            throw new ParserException(selector + " is not a valid selector");
        }

        private boolean canCharAt(int i) {
            return i < selectorLength;
        }
    }

    //

    static final class NthParserState {
        int a;
        int b;
        private Integer number;
        private int idx, sign = 1;
        private final String expression;
        private final int exprLength;

        NthParserState(String expression) {
            this.expression = expression.trim().toLowerCase(Locale.ROOT);
            this.exprLength = this.expression.length();
            parse();
        }

        private void parse() {
            if ("even".equals(expression)) {
                a = 2;
                b = 0;
                return;
            } else if ("odd".equals(expression)) {
                a = 2;
                b = 1;
                return;
            }

            readSign(false);
            readNumber();

            if (idx < exprLength && expression.charAt(idx) == 'n') {
                idx++;
                a = sign * (number != null ? number : 1);

                skipWhitespace();

                if (idx < exprLength) {
                    number = null;
                    readSign(true);
                    skipWhitespace();
                    readNumber();
                    if (number == null) {
                        throw new ParserException("n-th rule couldn't be parsed (" + expression + ")");
                    }
                } else {
                    sign = number = 0;
                }
            }

            if (number == null || idx < exprLength) {
                throw new ParserException("n-th rule couldn't be parsed (" + expression + ")");
            }
            b = sign * number;
        }

        private void readNumber() {
            int start = idx;
            long value = 0; // <- read as long, then clamp to int to avoid overflow
            while (idx < exprLength && expression.charAt(idx) >= '0' && expression.charAt(idx) <= '9') {
                value = Math.min(value * 10 + (expression.charAt(idx) - '0'), Integer.MAX_VALUE);
                idx++;
            }
            if (idx != start) {
                number = (int) value;
            }
        }

        private void readSign(boolean required) {
            if (idx >= exprLength) {
                throw new ParserException("n-th rule couldn't be parsed (" + expression + ")");
            }
            switch (expression.charAt(idx)) {
                case '-': {
                    idx++;
                    sign = -1;
                    return;
                }
                case '+': {
                    idx++;
                    sign = 1;
                    return;
                }
                default:
            }
            if (required) {
                throw new ParserException("n-th rule couldn't be parsed (" + expression + ")");
            }
            sign = 1;
        }

        private void skipWhitespace() {
            while (idx < exprLength && Common.isTabLfFfCrOrSpace(expression.charAt(idx))) {
                idx++;
            }
        }
    }

    static IntPredicate parseNth(String expression) {
        var state = new NthParserState(expression);
        int a = state.a;
        int b = state.b;
        if (b < 0 && a <= 0) return (i) -> false;
        if (a == -1) return (i) -> i <= b;
        if (a == 0) return (i) -> i == b;
        if (a == 1) return b < 0 ? (n) -> true : (i) -> i >= b;
        int absA = Math.abs(a);
        int bMod = Math.floorMod(b, absA);
        return a > 1
                ? (i) -> i >= b && i % absA == bMod
                : (i) -> i <= b && i % absA == bMod;
    }
}
