/**
 * Copyright © 2015 digitalfondue (info@digitalfondue.ch)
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
package ch.digitalfondue.jfiveparse;

import java.util.AbstractList;
import java.util.HashMap;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.stream.Stream;

/**
 * Dumping ground for static functions and constants.
 */
final class Common {

    static boolean notEmpty(String s) {
        return s != null && !s.isEmpty();
    }

    static boolean isEmpty(String s) {
        return s == null || s.isEmpty();
    }

    static int toLowerCase(int chr) {
        if (isUpperCaseASCIILetter(chr)) {
            return chr + 0x20;
        } else {
            return chr;
        }
    }

    // convert only if necessary
    static String convertToAsciiLowerCase(String s) {
        int len = s.length();
        for (int i = 0; i < len; i++) {
            char c = s.charAt(i);
            if (isUpperCaseASCIILetter(c)) {
                char[] chars = s.toCharArray();
                chars[i] = (char) (c + 0x20);
                for (int j = i + 1; j < len; j++) {
                    if (isUpperCaseASCIILetter(chars[j])) {
                        chars[j] = (char) (chars[j] + 0x20);
                    }
                }
                return new String(chars);
            }
        }
        return s;
    }

    static String convertToAsciiUpperCase(String s) {
        int len = s.length();
        for (int i = 0; i < len; i++) {
            char c = s.charAt(i);
            if (isLowerCaseASCIILetter(c)) {
                char[] chars = s.toCharArray();
                chars[i] = (char) (c - 0x20);
                for (int j = i + 1; j < len; j++) {
                    if (isLowerCaseASCIILetter(chars[j])) {
                        chars[j] = (char) (chars[j] - 0x20);
                    }
                }
                return new String(chars);
            }
        }
        return s;
    }

    static boolean isUpperOrLowerCaseASCIILetter(int chr) {
        return isLowerCaseASCIILetter(chr) || isUpperCaseASCIILetter(chr);
    }

    private static boolean isLowerCaseASCIILetter(int chr) {
        return chr >= 'a' && chr <= 'z';
    }

    static boolean isUpperCaseASCIILetter(int chr) {
        return chr >= 'A' && chr <= 'Z';
    }

    static boolean isASCIIHexDigit(int chr) {
        return (chr >= 0x0030 && chr <= 0x0039) || //
                (chr >= 0x0041 && chr <= 0x0046) || //
                (chr >= 0x0061 && chr <= 0x0066);//
    }

    static boolean isASCIIDigit(int chr) {
        return chr >= 0x0030 && chr <= 0x0039;
    }

    static boolean isAlphaNumericASCII(int chr) {
        return isUpperOrLowerCaseASCIILetter(chr) || isASCIIDigit(chr);
    }

    static final char[] SYSTEM = "system".toCharArray(); //system
    static final char[] PUBLIC = "public".toCharArray(); //public
    static final char[] DOCTYPE = "doctype".toCharArray(); //doctype


    static final ResizableCharBuilder XML = new ResizableCharBuilder(new char[] {'x', 'm', 'l'});
    static final ResizableCharBuilder XML_STYLESHEET = new ResizableCharBuilder(new char[] {'x', 'm', 'l', '-', 's', 't', 'y', 'l', 'e', 's', 'h', 'e', 'e', 't'});

    static boolean matchCharsCaseInsensitive(char[] str, int[] chars) {
        for (int i = 0; i < chars.length; i++) {
            if (str[i] != toLowerCase(chars[i])) {
                return false;
            }
        }
        return true;
    }

    static final class InternedRes {
        String lowerCaseValue;
        boolean containsUpperCase;
        int id;
    }

    static final class Interned {
        final char firstChar;
        final String interned;
        /** the chars of {@link #interned}: comparing against an array skips the String's checks */
        final char[] chars;
        final int id;

        Interned(String interned) {
            this(interned, 0);
        }

        Interned(String interned, int id) {
            this.interned = interned;
            this.firstChar = interned.charAt(0);
            this.chars = interned.toCharArray();
            this.id = id;
        }
    }

    // most commonly used attributes, each line correspond to an attribute length,
    // first line length = 1, last line length = 15
    private static final InternedTable INTERNED_ATTRS = buildInterned("""
            d x y
            as id is
            alt dir for low max min rel src
            fill href lang name open role type
            async class color defer label media sizes style title value width xmlns
            accept action coords height hidden srcset stroke target
            content loading onclick version viewbox
            datetime decoding hreflang itemprop property tabindex
            accesskey fill-rule integrity
            aria-label
            aria-hidden crossorigin
            
            
            
            aria-labelledby
            """);

    /**
     * The interned names to match against, indexed by the length of the name and by its lowercase
     * ascii first character: {@code start} and {@code end} delimit, in {@code entries}, the
     * candidates of a slot, so that a name is compared against one or two of them instead of
     * against the whole length bucket (up to a dozen entries, whose first characters are fields of
     * objects spread over the heap).
     *
     * @param byLength the candidates by length alone, kept for {@code CommonTest}
     */
    record InternedTable(int[] start, int[] end, Interned[] entries, int maxLength, Interned[][] byLength) {
        /** number of candidate lists: one per lowercase ascii first character */
        private static final int FIRST_CHAR_COUNT = 128;

        private static int key(int length, int firstCharLower) {
            return (length << 7) | firstCharLower;
        }

        static InternedTable of(Interned[][] byLength) {
            int maxLength = byLength.length;
            int slots = (maxLength + 1) * FIRST_CHAR_COUNT;
            var start = new int[slots];
            var end = new int[slots];
            var cursor = new int[slots];
            int entriesCount = 0;
            for (int length = 1; length <= maxLength; length++) {
                for (var interned : byLength[length - 1]) {
                    start[key(length, interned.firstChar)]++;
                }
            }
            for (int slot = 0; slot < slots; slot++) {
                int count = start[slot];
                start[slot] = entriesCount;
                cursor[slot] = entriesCount;
                entriesCount += count;
                end[slot] = entriesCount;
            }
            var entries = new Interned[entriesCount];
            for (int length = 1; length <= maxLength; length++) {
                for (var interned : byLength[length - 1]) {
                    int slot = key(length, interned.firstChar);
                    entries[cursor[slot]++] = interned;
                }
            }
            return new InternedTable(start, end, entries, maxLength, byLength);
        }
    }

    private static InternedTable buildInterned(String all) {
        var splitted = all.split("\n");
        Interned[][] resAll = new Interned[splitted.length][];
        for (int i = 0; i < splitted.length; i++) {
            var s = splitted[i];
            var v = s.isEmpty() ? new String[0] : s.split(" ");
            var res = new Interned[v.length];
            for (int j = 0; j < res.length; j++) {
                res[j] = new Interned(v[j]);
            }
            resAll[i] = res;
        }
        return InternedTable.of(resAll);
    }

    private static boolean matchCaseASCIIInsensitive(Interned interned, ResizableCharBuilder builder, InternedRes res) {
        var expected = interned.chars;
        var length = expected.length;
        boolean match = true, containsUpperCase = false;
        for (int i = 0; i < length; i++) {
            var c = builder.at(i);
            containsUpperCase |= isUpperCaseASCIILetter(c);
            match &= toLowerCase(c) == expected[i];
        }
        res.containsUpperCase = containsUpperCase;
        builder.containsUpperCase = containsUpperCase;
        return match;
    }

    static void withAttributeNameAsLower(ResizableCharBuilder resizableCharBuilder, InternedRes res) {
        matchInterned(resizableCharBuilder, res, INTERNED_ATTRS);
    }

    static void withTagNameAsLower(ResizableCharBuilder resizableCharBuilder, InternedRes res) {
        matchInterned(resizableCharBuilder, res, INTERNED_TAG_NAME);
    }

    static int tagNameToID(String s) {
        if (s == null) {
            return 0;
        }
        var size = s.length();
        var c = s.charAt(0);
        if (size <= INTERNED_TAG_NAME.maxLength() && c < InternedTable.FIRST_CHAR_COUNT) {
            int key = InternedTable.key(size, c);
            for (int i = INTERNED_TAG_NAME.start()[key], end = INTERNED_TAG_NAME.end()[key]; i < end; i++) {
                var interned = INTERNED_TAG_NAME.entries()[i];
                if (interned.interned.equals(s)) {
                    return interned.id;
                }
            }
        }
        return 0;
    }

    private static void matchInterned(ResizableCharBuilder resizableCharBuilder, InternedRes res, InternedTable internedToMatch) {
        int size = resizableCharBuilder.pos();
        if (size < 1) {
            res.lowerCaseValue = "";
            res.containsUpperCase = false;
            res.id = 0;
            return;
        }
        if (size <= internedToMatch.maxLength()) {
            int firstCharLower = toLowerCase(resizableCharBuilder.at(0));
            // a first character outside of ascii cannot start any of the interned names
            if (firstCharLower < InternedTable.FIRST_CHAR_COUNT) {
                int key = InternedTable.key(size, firstCharLower);
                for (int i = internedToMatch.start()[key], end = internedToMatch.end()[key]; i < end; i++) {
                    var interned = internedToMatch.entries()[i];
                    if (matchCaseASCIIInsensitive(interned, resizableCharBuilder, res)) {
                        res.lowerCaseValue = interned.interned;
                        res.id = interned.id;
                        return;
                    }
                }
            }
        }
        res.lowerCaseValue = resizableCharBuilder.toLowerCase();
        res.containsUpperCase = resizableCharBuilder.containsUpperCase;
        res.id = 0;
    }

    // ------------

    static void adjustMathMLAttributes(Attributes attrs) {
        if (attrs == null) {
            return;
        }
        var attr = attrs.get("definitionurl");
        if (attr != null) {
            attr.setNameAndLocalName("definitionURL");
        }
    }
    
    // https://html.spec.whatwg.org/multipage/parsing.html#adjust-svg-attributes
    private static final HashMap<String, String> SVG_ATTRIBUTES = new HashMap<>();
    static {
        for (var attr : "attributeName;attributeType;baseFrequency;baseProfile;calcMode;clipPathUnits;diffuseConstant;edgeMode;filterUnits;glyphRef;gradientTransform;gradientUnits;kernelMatrix;kernelUnitLength;keyPoints;keySplines;keyTimes;lengthAdjust;limitingConeAngle;markerHeight;markerUnits;markerWidth;maskContentUnits;maskUnits;numOctaves;pathLength;patternContentUnits;patternTransform;patternUnits;pointsAtX;pointsAtY;pointsAtZ;preserveAlpha;preserveAspectRatio;primitiveUnits;refX;refY;repeatCount;repeatDur;requiredExtensions;requiredFeatures;specularConstant;specularExponent;spreadMethod;startOffset;stdDeviation;stitchTiles;surfaceScale;systemLanguage;tableValues;targetX;targetY;textLength;viewBox;viewTarget;xChannelSelector;yChannelSelector;zoomAndPan;".split(";")) {
            SVG_ATTRIBUTES.put(convertToAsciiLowerCase(attr), attr);
        }
    }

    static void adjustSVGAttributes(Attributes attrs) {
        if (attrs == null || attrs.count == 0) {
            return;
        }
        for (int i = 0; i < attrs.count; i++) {
            var attr = attrs.attributeAt(i);
            var toReplace = SVG_ATTRIBUTES.get(attr.name);
            if (toReplace != null) {
                attr.setNameAndLocalName(toReplace);
            }
        }
    }

    private static final HashMap<String, String[]> FOREIGN_ATTRIBUTES_TO_ADJUST = new HashMap<>();
    static {
        for (String prefixAttr: "xlink:actuate xlink:arcrole xlink:href xlink:role xlink:show xlink:title xlink:type".split(" ")) {
            String[] splitted = prefixAttr.split(":");
            FOREIGN_ATTRIBUTES_TO_ADJUST.put(prefixAttr, new String[] { splitted[0], splitted[1], Node.NAMESPACE_XLINK});
        }
        FOREIGN_ATTRIBUTES_TO_ADJUST.put("xml:lang",        new String[] { "xml", "lang", Node.NAMESPACE_XML });//
        FOREIGN_ATTRIBUTES_TO_ADJUST.put("xml:space",       new String[] { "xml", "space", Node.NAMESPACE_XML });//
        FOREIGN_ATTRIBUTES_TO_ADJUST.put("xmlns",           new String[] { null, "xmlns", Node.NAMESPACE_XMLNS });//
        FOREIGN_ATTRIBUTES_TO_ADJUST.put("xmlns:xlink",     new String[] { "xmlns", "xlink", Node.NAMESPACE_XMLNS });
    }

    static void adjustForeignAttributes(Attributes attrs) {

        if (attrs == null || attrs.count == 0) {
            return;
        }
        for (int i = 0; i < attrs.count; i++) {
            var attr = attrs.attributeAt(i);
            var adjust = FOREIGN_ATTRIBUTES_TO_ADJUST.get(attr.name);
            if (adjust != null) {
                attr.setForeignAttributes(adjust[0], adjust[1], adjust[2]);
            }
        }
    }

    static String nullToString(String n) {
        return n == null ? "null" : n;
    }


    // ----------------

    static boolean isMathMLIntegrationPoint(Element e) {
        String nodeName = e.nodeName;
        return Node.NAMESPACE_MATHML_ID == e.namespaceID && ("mi".equals(nodeName) || //
                "mo".equals(nodeName) || //
                "mn".equals(nodeName) || //
                "ms".equals(nodeName) || //
                "mtext".equals(nodeName));
    }

    static boolean isHtmlIntegrationPoint(Element e) {
        String nodeName = e.nodeName;
        int namespaceID = e.namespaceID;

        return ((Node.NAMESPACE_MATHML_ID == namespaceID && "annotation-xml".equals(nodeName)) && //
                e.hasAttributes() &&
                matchEncoding(e.getAttributes().get("encoding")))
                || //
                (Node.NAMESPACE_SVG_ID == namespaceID && (//
                "foreignObject".equals(nodeName) || //
                        "desc".equals(nodeName) || //
                "title".equals(nodeName)));
    }

    //
    private static boolean matchEncoding(AttributeNode target) {
        if (target == null) {
            return false;
        }
        String lowerCasedValue = convertToAsciiLowerCase(target.getValue());
        return "text/html".equals(lowerCasedValue) || "application/xhtml+xml".equals(lowerCasedValue);
    }

    // isWhiteSpace
    // tab
    // newline
    // formfeed
    // carriage return
    // space
    static boolean isTabLfFfCrOrSpace(int chr) {
        return chr == Characters.TAB || chr == Characters.LF || chr == Characters.FF || chr == Characters.CR || chr == Characters.SPACE;
    }

    static boolean isStartTagNamed(int tokenType, int namedID, int tagNameID) {
        return tokenType == TreeConstructor.TT_START_TAG && namedID == tagNameID;
    }

    static boolean isEndTagNamed(int tokenType, int namedID, int tagNameID) {
        return tokenType == TreeConstructor.TT_END_TAG && namedID == tagNameID;
    }

    // this order is the SPECIAL_ELEMENTS_HTML container from 1 to 81
    static final int ELEMENT_ADDRESS_ID = 1;
    static final int ELEMENT_APPLET_ID = 2;
    static final int ELEMENT_AREA_ID = 3;
    static final int ELEMENT_ARTICLE_ID = 4;
    static final int ELEMENT_ASIDE_ID = 5;
    static final int ELEMENT_BASE_ID = 6;
    static final int ELEMENT_BASEFONT_ID = 7;
    static final int ELEMENT_BGSOUND_ID = 8;
    static final int ELEMENT_BLOCKQUOTE_ID = 9;
    static final int ELEMENT_BODY_ID = 10;
    static final int ELEMENT_BR_ID = 11;
    static final int ELEMENT_BUTTON_ID = 12;
    static final int ELEMENT_CAPTION_ID = 13;
    static final int ELEMENT_CENTER_ID = 14;
    static final int ELEMENT_COL_ID = 15;
    static final int ELEMENT_COLGROUP_ID = 16;
    static final int ELEMENT_DD_ID = 17;
    static final int ELEMENT_DETAILS_ID = 18;
    static final int ELEMENT_DIR_ID = 19;
    static final int ELEMENT_DIV_ID = 20;
    static final int ELEMENT_DL_ID = 21;
    static final int ELEMENT_DT_ID = 22;
    static final int ELEMENT_EMBED_ID = 23;
    static final int ELEMENT_FIELDSET_ID = 24;
    static final int ELEMENT_FIGCAPTION_ID = 25;
    static final int ELEMENT_FIGURE_ID = 26;
    static final int ELEMENT_FOOTER_ID = 27;
    static final int ELEMENT_FORM_ID = 28;
    static final int ELEMENT_FRAME_ID = 29;
    static final int ELEMENT_FRAMESET_ID = 30;
    static final int ELEMENT_H1_ID = 31;
    static final int ELEMENT_H2_ID = 32;
    static final int ELEMENT_H3_ID = 33;
    static final int ELEMENT_H4_ID = 34;
    static final int ELEMENT_H5_ID = 35;
    static final int ELEMENT_H6_ID = 36;
    static final int ELEMENT_HEAD_ID = 37;
    static final int ELEMENT_HEADER_ID = 38;
    static final int ELEMENT_HGROUP_ID = 39;
    static final int ELEMENT_HR_ID = 40;
    static final int ELEMENT_HTML_ID = 41;
    static final int ELEMENT_IFRAME_ID = 42;
    static final int ELEMENT_IMG_ID = 43;
    static final int ELEMENT_INPUT_ID = 44;
    static final int ELEMENT_LI_ID = 45;
    static final int ELEMENT_LINK_ID = 46;
    static final int ELEMENT_LISTING_ID = 47;
    static final int ELEMENT_MAIN_ID = 48;
    static final int ELEMENT_MARQUEE_ID = 49;
    static final int ELEMENT_MENU_ID = 50;
    static final int ELEMENT_META_ID = 51;
    static final int ELEMENT_NAV_ID = 52;
    static final int ELEMENT_NOEMBED_ID = 53;
    static final int ELEMENT_NOFRAMES_ID = 54;
    static final int ELEMENT_NOSCRIPT_ID = 55;
    static final int ELEMENT_OBJECT_ID = 56;
    static final int ELEMENT_OL_ID = 57;
    static final int ELEMENT_P_ID = 58;
    static final int ELEMENT_PARAM_ID = 59;
    static final int ELEMENT_PLAINTEXT_ID = 60;
    static final int ELEMENT_PRE_ID = 61;
    static final int ELEMENT_SCRIPT_ID = 62;
    static final int ELEMENT_SEARCH_ID = 63;
    static final int ELEMENT_SECTION_ID = 64;
    static final int ELEMENT_SELECT_ID = 65;
    static final int ELEMENT_SOURCE_ID = 66;
    static final int ELEMENT_STYLE_ID = 67;
    static final int ELEMENT_SUMMARY_ID = 68;
    static final int ELEMENT_TABLE_ID = 69;
    static final int ELEMENT_TBODY_ID = 70;
    static final int ELEMENT_TD_ID = 71;
    static final int ELEMENT_TEMPLATE_ID = 72;
    static final int ELEMENT_TEXTAREA_ID = 73;
    static final int ELEMENT_TFOOT_ID = 74;
    static final int ELEMENT_TH_ID = 75;
    static final int ELEMENT_THEAD_ID = 76;
    static final int ELEMENT_TITLE_ID = 77;
    static final int ELEMENT_TR_ID = 78;
    static final int ELEMENT_TRACK_ID = 79;
    static final int ELEMENT_UL_ID = 80;
    static final int ELEMENT_WBR_ID = 81;
    static final int ELEMENT_XMP_ID = 82;
    // end this order is the SPECIAL_ELEMENTS_HTML container from 1 to 82
    static final int ELEMENT_OPTGROUP_ID = 83;
    static final int ELEMENT_OPTION_ID = 84;
    static final int ELEMENT_RB_ID = 85;
    static final int ELEMENT_RP_ID = 86;
    static final int ELEMENT_RT_ID = 87;
    static final int ELEMENT_RTC_ID = 88;
    //
    static final int ELEMENT_A_ID = 89;
    //
    static final int ELEMENT_DIALOG_ID = 90;
    static final int ELEMENT_B_ID = 91;
    static final int ELEMENT_BIG_ID = 92;
    static final int ELEMENT_CODE_ID = 93;
    static final int ELEMENT_EM_ID = 94;
    static final int ELEMENT_FONT_ID = 95;
    static final int ELEMENT_I_ID = 96;
    static final int ELEMENT_S_ID = 97;
    static final int ELEMENT_SMALL_ID = 98;
    static final int ELEMENT_STRIKE_ID = 99;
    static final int ELEMENT_STRONG_ID = 100;
    static final int ELEMENT_TT_ID = 101;
    static final int ELEMENT_U_ID = 102;
    static final int ELEMENT_NOBR_ID = 103;
    static final int ELEMENT_KEYGEN_ID = 104;
    static final int ELEMENT_IMAGE_ID = 105;
    static final int ELEMENT_MATH_ID = 106;
    static final int ELEMENT_SVG_ID = 107;
    static final int ELEMENT_RUBY_ID = 108;
    //
    static final int ELEMENT_SPAN_ID = 109;
    static final int ELEMENT_SUB_ID = 110;
    static final int ELEMENT_SUP_ID = 111;
    static final int ELEMENT_VAR_ID = 112;


    static final InternedTable INTERNED_TAG_NAME;
    static {
        // see CommonTest for the final form.
        var splitted = """
                a:89 b:91 i:96 p:58 s:97 u:102
                br:11 dd:17 dl:21 dt:22 em:94 h1:31 h2:32 h3:33 h4:34 h5:35 h6:36 hr:40 li:45 ol:57 rb:85 rp:86 rt:87 td:71 th:75 tr:78 tt:101 ul:80
                big:92 col:15 dir:19 div:20 img:43 nav:52 pre:61 rtc:88 sub:110 sup:111 svg:107 var:112 wbr:81 xmp:82
                area:3 base:6 body:10 code:93 font:95 form:28 head:37 html:41 link:46 main:48 math:106 menu:50 meta:51 nobr:103 ruby:108 span:109
                aside:5 embed:23 frame:29 image:105 input:44 param:59 small:98 style:67 table:69 tbody:70 tfoot:74 thead:76 title:77 track:79
                applet:2 button:12 center:14 dialog:90 figure:26 footer:27 header:38 hgroup:39 iframe:42 keygen:104 object:56 option:84 script:62 search:63 select:65 source:66 strike:99 strong:100
                address:1 article:4 bgsound:8 caption:13 details:18 listing:47 marquee:49 noembed:53 section:64 summary:68
                basefont:7 colgroup:16 fieldset:24 frameset:30 noframes:54 noscript:55 optgroup:83 template:72 textarea:73
                plaintext:60
                blockquote:9 figcaption:25
                """.split("\n");
        var byLength = new Interned[splitted.length][];
        for (int i = 0; i < splitted.length; i++) {
            var entries = splitted[i].split(" ");
            var bucket = new Interned[entries.length];
            for (int j = 0; j < entries.length; j++) {
                String entry = entries[j];
                int idxSeparator = entry.indexOf(':');
                bucket[j] = new Interned(entry.substring(0, idxSeparator),
                        Integer.parseInt(entry.substring(idxSeparator+1)));
            }
            byLength[i] = bucket;
        }
        INTERNED_TAG_NAME = InternedTable.of(byLength);
    }

    static boolean isSpecialCategory(Element element) {
    	String nodeName = element.nodeName;
        int nodeNameID = element.nodeNameID;
    	int nodeNamespaceId = element.namespaceID;
        if (Node.NAMESPACE_HTML_ID == nodeNamespaceId) {
            return nodeNameID >= ELEMENT_ADDRESS_ID && nodeNameID <= ELEMENT_XMP_ID;
        } else if (Node.NAMESPACE_MATHML_ID == nodeNamespaceId) {
            return isInCommonInScopeMathMl(nodeName);
        } else if (Node.NAMESPACE_SVG_ID == nodeNamespaceId) {
            return isInCommonInScopeSVG(nodeName);
        } else {
            return false;
        }
    }

    // ---------------------------------------------------------------------

    // see https://html.spec.whatwg.org/multipage/parsing.html#has-an-element-in-the-specific-scope

    static boolean isInCommonInScope(Element element) {
    	String tagName = element.nodeName;
        int tagNameID = element.nodeNameID;
    	int namespaceID = element.namespaceID;
        if (Node.NAMESPACE_HTML_ID == namespaceID) {
            return switch (tagNameID) {
                case ELEMENT_APPLET_ID,
                     ELEMENT_CAPTION_ID,
                     ELEMENT_HTML_ID,
                     ELEMENT_TABLE_ID,
                     ELEMENT_TD_ID,
                     ELEMENT_TH_ID,
                     ELEMENT_MARQUEE_ID,
                     ELEMENT_OBJECT_ID,
                     ELEMENT_SELECT_ID,
                     ELEMENT_TEMPLATE_ID -> true;
                default -> false;
            };
        } else if (Node.NAMESPACE_MATHML_ID == namespaceID) {
            return isInCommonInScopeMathMl(tagName);
        } else if (Node.NAMESPACE_SVG_ID == namespaceID) {
            return isInCommonInScopeSVG(tagName);
        }
        return false;
    }

    //

    // "foreignObject", "desc", "title"
    // also valid for isSpecialElementsSVG
    private static boolean isInCommonInScopeSVG(String tagName) {
        return switch (tagName) {
            case "foreignObject", "desc", "title" -> true;
            default -> false;
        };
    }

    // "mi", "mo", "mn", "ms", "mtext", "annotation-xml"
    // also valid for isSpecialElementsMathML
    private static boolean isInCommonInScopeMathMl(String tagName) {
        return switch (tagName) {
            case "mi", "mo", "mn", "ms", "mtext", "annotation-xml" -> true;
            default -> false;
        };
    }

    // ---------------

    // https://html.spec.whatwg.org/multipage/parsing.html#closing-elements-that-have-implied-end-tags
    static boolean isImpliedTag(Element e) {
        if (Node.NAMESPACE_HTML_ID != e.namespaceID) {
            return false;
        }
        return switch (e.nodeNameID) {
            case ELEMENT_DD_ID, ELEMENT_DT_ID, ELEMENT_LI_ID, ELEMENT_OPTGROUP_ID, ELEMENT_OPTION_ID, ELEMENT_P_ID,
                 ELEMENT_RB_ID, ELEMENT_RP_ID, ELEMENT_RT_ID, ELEMENT_RTC_ID -> true;
            default -> false;
        };
    }

    // ---------------

    static boolean isImpliedTagsThoroughly(int nodeNameId) {
        return switch (nodeNameId) {
            case ELEMENT_CAPTION_ID, ELEMENT_COLGROUP_ID, ELEMENT_DD_ID, ELEMENT_DT_ID, ELEMENT_LI_ID,
                 ELEMENT_OPTGROUP_ID, ELEMENT_OPTION_ID, ELEMENT_P_ID, ELEMENT_RB_ID, ELEMENT_RP_ID, ELEMENT_RT_ID,
                 ELEMENT_RTC_ID, ELEMENT_TBODY_ID, ELEMENT_TD_ID, ELEMENT_TFOOT_ID, ELEMENT_TH_ID, ELEMENT_THEAD_ID,
                 ELEMENT_TR_ID -> true;
            default -> false;
        };
    }

    static boolean isScriptSVGNS(Element element) {
        return element.nodeNameID == Common.ELEMENT_SCRIPT_ID && element.namespaceID == Node.NAMESPACE_SVG_ID;
    }

    static boolean isHtmlNS(Element element, int nameID) {
        return element.nodeNameID == nameID && element.namespaceID == Node.NAMESPACE_HTML_ID;
    }

    /** /!\ beware when using this function!, the "from"-"to" must be carefully chosen! */
    static boolean isHtmlNSBetweenH1H6(Element element) {
        return element.nodeNameID >= Common.ELEMENT_H1_ID && element.nodeNameID <= Common.ELEMENT_H6_ID && element.namespaceID == Node.NAMESPACE_HTML_ID;
    }

    static final class NodeList<T> extends AbstractList<T> {

        private final IntFunction<T> nodeFetcher;
        private final int size;

        public NodeList(int size, IntFunction<T> nodeFetcher) {
            this.size = size;
            this.nodeFetcher = nodeFetcher;
        }

        @Override
        public T get(int index) {
            return nodeFetcher.apply(index);
        }

        @Override
        public int size() {
            return size;
        }
    }

    static boolean isVoidTag(int nodeName) {
        return switch (nodeName) {
            case ELEMENT_AREA_ID, ELEMENT_BASE_ID, ELEMENT_BASEFONT_ID, ELEMENT_BGSOUND_ID,
                 ELEMENT_BR_ID, ELEMENT_COL_ID, ELEMENT_EMBED_ID, ELEMENT_FRAME_ID, ELEMENT_HR_ID,
                 ELEMENT_IMG_ID, ELEMENT_INPUT_ID, ELEMENT_KEYGEN_ID,
                 ELEMENT_LINK_ID, ELEMENT_META_ID, ELEMENT_PARAM_ID, ELEMENT_SOURCE_ID, ELEMENT_TRACK_ID,
                 ELEMENT_WBR_ID -> true;
            default -> false;
        };
    }


    static <T> Stream<T> stream(T root,
                                Function<T, T> firstChild,
                                Function<T, T> nextSibling,
                                Function<T, T> parentNode,
                                BiPredicate<T, T> matcher,
                                boolean onlyFirstMatch,
                                T base) {
        var nodes = Stream.iterate(
                firstChild.apply(root),
                Objects::nonNull,
                node -> nextNode(root, node, firstChild, nextSibling, parentNode)
        ).filter(node -> matcher.test(node, base));
        return onlyFirstMatch ? nodes.limit(1) : nodes;
    }

    private static <T> T nextNode(T root,
                                  T node,
                                  Function<T, T> firstChild,
                                  Function<T, T> nextSibling,
                                  Function<T, T> parentNode) {
        var first = firstChild.apply(node);
        if (first != null) {
            return first;
        }
        var current = node;
        while (current != root) {
            var sibling = nextSibling.apply(current);
            if (sibling != null) {
                return sibling;
            }
            current = parentNode.apply(current);
            if (current == null) {
                return null;
            }
        }
        return null;
    }
}
