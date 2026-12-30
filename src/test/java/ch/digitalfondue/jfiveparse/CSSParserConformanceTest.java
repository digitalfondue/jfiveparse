package ch.digitalfondue.jfiveparse;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CSSParserConformanceTest {

    private static final String B = "\\";

    private static Document doc(String body) {
        return JFiveParse.parse(body);
    }

    private static int count(Document doc, String selector) {
        return doc.getAllNodesMatching(Selector.parseSelector(selector)).size();
    }

    private static List<String> ids(Document doc, String selector) {
        return doc.getAllNodesMatching(Selector.parseSelector(selector)).stream()
                .map(n -> ((Element) n).getAttribute("id")).toList();
    }

    private static void assertInvalid(String... selectors) {
        for (String selector : selectors) {
            assertThrows(ParserException.class, () -> Selector.parseSelector(selector), selector);
        }
    }

    private static void assertValid(String... selectors) {
        for (String selector : selectors) {
            assertDoesNotThrow(() -> Selector.parseSelector(selector), selector);
        }
    }

    @Test
    void b16_relativeSelectorsAreOnlyValidInHas() {
        var doc = doc("<div id=d><p id=p1>x</p><p id=p2>y</p><span id=sp1>z</span></div>");

        assertEquals(List.of(), ids(doc, ":is(> p)"));
        assertEquals(List.of(), ids(doc, ":is(+ p)"));
        assertEquals(List.of(), ids(doc, ":where(> p)"));
        assertEquals(List.of(), ids(doc, "div:is(> p)"));
        assertEquals(List.of("p1", "p2"), ids(doc, ":is(p, > p)"));
        assertEquals(List.of("p1", "p2"), ids(doc, ":where(p, + p)"));
        assertInvalid(":not(> p)", "p:not(+ p)", ":not(p, > p)");
        assertEquals(List.of("d"), ids(doc, "div:has(> p)"));
        assertEquals(List.of("p1"), ids(doc, "p:has(+ p)"));
    }

    @Test
    void b23_hexEscapeTerminatorDoesNotEndAnUnquotedValue() {
        var doc = doc("<div id='1i'>a</div><div id='1'>b</div><div id='123'>c</div>");

        assertEquals(List.of("1i"), ids(doc, "[id=" + B + "31 i]"));
        assertEquals(List.of("1i"), ids(doc, "[id=\"" + B + "31 i\"]"));
        assertEquals(List.of("123"), ids(doc, "[id=" + B + "31 23]"));
        assertEquals(List.of(), ids(doc, "[id=" + B + "31 2]"));
        assertEquals(List.of("1"), ids(doc, "[id=" + B + "31  i]"));
    }

    @Test
    void b28_backslashNewlineIsAStringContinuation() {
        var doc = doc("<p id=p1 nl=\"x&#10;y\" nl2=\"xy\">t</p>");

        assertEquals(List.of("p1"), ids(doc, "[nl2=\"x" + B + "\ny\"]"));
        assertEquals(List.of("p1"), ids(doc, "[nl2=\"x" + B + "\r\ny\"]"));
        assertEquals(List.of("p1"), ids(doc, "[nl2=\"x" + B + "\ry\"]"));
        assertEquals(List.of("p1"), ids(doc, "[nl2=\"x" + B + "\fy\"]"));
        assertEquals(List.of(), ids(doc, "[nl=\"x" + B + "\ny\"]"));
        assertEquals(List.of(), ids(doc, "[nl2=\"x" + B + " y\"]"));
        assertEquals(List.of(), ids(doc, "[nl2=\"x" + B + "\ty\"]"));
        assertEquals(List.of(), ids(doc, "[nl2=\"x" + B + "a y\"]"));
        assertEquals(List.of("p1"), ids(doc, "[nl=\"x" + B + "a y\"]"));
    }

    @Test
    void b29_crlfIsFoldedBeforeTokenizing() {
        var doc = doc("<div id=123>a</div><div id=1>b</div><div id=23>c</div>");

        for (String terminator : new String[]{"\n", "\r", "\f", "\t", " ", "\r\n"}) {
            assertEquals(List.of("123"), ids(doc, "#" + B + "31" + terminator + "23"), terminator);
        }
        assertEquals(List.of("123"), ids(doc, "#" + B + "31\r\n" + B + "32 3"));
    }

    @Test
    void b31_trailingBackslashIsAReplacementCharacter() {
        var doc = doc("<div id=\"a&#65533;\">a</div><p id=q class=\"&#65533;\">b</p>");

        assertEquals(List.of("a\uFFFD"), ids(doc, "#a" + B));
        assertEquals(List.of("q"), ids(doc, "." + B));
        assertEquals(List.of(), ids(doc, "#a"));
        assertValid(B, "#" + B, "div#" + B);
        assertEquals(0, count(doc, B));
        assertEquals(0, count(doc, "#" + B));
        assertEquals(0, count(doc, "div#" + B));
    }

    @Test
    void b33_undeclaredNamespacePrefixesAreRejected() {
        var doc = doc("<body><svg><rect id=r /></svg><div id=d></div></body>");

        assertInvalid("svg|rect", "div|a", "math|mi", "[xlink|href]", "[svg|id]", "svg|*", ":not(svg|rect)");
        assertEquals(1, doc.getAllNodesMatching(Selector.parseSelector("s|rect", Map.of("s", Node.NAMESPACE_SVG))).size());
        assertEquals(1, count(doc, "*|rect"));
        assertEquals(0, count(doc, "|div"));
        assertEquals(1, count(doc, ":is(rect, svg|rect)"));
        assertEquals(0, count(doc, ":is(svg|rect)"));
    }

    @Test
    void b36_isAndWhereAreForgivingSelectorLists() {
        var doc = doc("<body><div><p>1</p><p id=x>2</p></div></body>");

        assertEquals(1, count(doc, ":is(div, >)"));
        assertEquals(2, count(doc, ":is(p, ::before)"));
        assertEquals(3, count(doc, ":is(div,,p)"));
        assertEquals(1, count(doc, ":where(div, >)"));
        assertEquals(6, count(doc, ":is(*, >>>)"));
        assertEquals(1, count(doc, ":is(div, :is())"));
        assertEquals(1, count(doc, ":is(div, :nth-child(2n+))"));
        assertEquals(0, count(doc, ":is(:not(div, >))"));
        assertEquals(5, count(doc, ":not(:is(div, >))"));

        assertEquals(0, count(doc, ":is()"));
        assertEquals(0, count(doc, ":where()"));
        assertEquals(0, count(doc, ":is(,)"));
        assertEquals(0, count(doc, ":is(:is())"));
        assertInvalid(":not()", ":not(div, >)", ":has()", "div:has(> p, ::before)",
                ":not(::before)", ":not(:nth-child(2n+))");
    }

    @Test
    void b38_nestedHasIsRejectedExceptWhenForgiven() {
        assertInvalid(":has(:has(p))", "div:has(> p:has(span))", "div:has(+ p:has(span))", ":has(:not(:has(p)))");
        assertValid(":not(:has(p))", ":is(:has(p))", "div:has(> p):has(span)");

        var doc = doc("<div id=d><p><span></span></p><script></script></div>");
        var div = doc.getElementById("d");
        assertFalse(div.matches(":has(:is(:has(p)))"));
        assertTrue(div.matches(":has(:is(:has(p), script))"));
        assertTrue(div.matches(":has(:where(:has(p), script))"));
    }

    @Test
    void b39_commentsAreSkippedBetweenTokensOnly() {
        var doc = doc("<div id=d data-x=b data-y=c></div><p id=p data-x=b></p>");
        for (String selector : List.of("[data-x /*c*/]", "[/*c*/data-x]", "[data-x/*c*/]", "[data-x=/*c*/b]",
                "[data-x=\"b\"/*c*/]", "[data-x=b/*c*/i]", "[data-x=\"b\" i/*c*/]",
                "[data-x /*c*/ = /*c*/ \"b\" /*c*/]")) {
            assertEquals(2, count(doc, selector), selector);
        }
        assertEquals(1, count(doc, "[data-x][/*c*/data-y]"));
        assertEquals(1, count(doc("<div data-x=\"a/*b*/\"></div>"), "[data-x=\"a/*b*/\"]"));

        var text = doc("<div>a</div>");
        assertEquals(1, count(text, "div:contains(/*c*/\"a\")"));
        assertEquals(1, count(text, "div:contains(\"a\"/*c*/)"));
        assertEquals(0, count(text, "div:contains(\"a/*c*/\")"));
        assertEquals(1, count(doc("<div>a/*c*/</div>"), "div:contains(\"a/*c*/\")"));

        var list = doc("<ul><li id=l1>1</li><li id=l2>2</li><li id=l3>3</li><li id=l4>4</li></ul>");
        assertEquals(List.of("l2"), ids(list, "li:nth-child(/*c*/2)"));
        assertEquals(List.of("l2"), ids(list, "li:nth-child(2/*c*/)"));
        assertEquals(List.of("l1", "l3"), ids(list, "li:nth-child(2n/*c*/+1)"));
        assertEquals(List.of("l1"), ids(list, "li:/*c*/first-child"));
        assertEquals(List.of("l4"), ids(list, "li:/*c*/last-child"));
        assertEquals(4, count(list, "li:/*c*/nth-child(n)"));
        assertInvalid("div/*c*/p", "li:nth-child(2/*c*/n)");
        assertEquals(1, count(doc("<div><p id=p></p></div>"), "div/*c*/ p"));
    }

    @Test
    void b40_b44_unquotedAttributeValuesMustBeIdents() {
        assertInvalid("[a==b]", "[a===b]", "[a= =b]", "[a^==b]", "[a$==b]", "[a*==b]", "[a~==b]",
                "[a|==b]", "[a!==b]", "[a=b=c]", "[a=b!]", "[a=1b]", "[a=-1b]", "[a=b#c]", "[a=b+c]", "[a=b,c]");
        assertValid("[a=b]", "[a='b']", "[a=\"b\"]", "[a^=b]", "[a$=b]", "[a*=b]", "[a~=b]", "[a|=b]",
                "[a=\"b=c\"]", "[a=b" + B + "=c]", "[a=-b]", "[a=--1]", "[a=" + B + "-1]");
    }

    @Test
    void b41_identStartsAreValidated() {
        assertInvalid("^div", "!div", "(div", ")div", "]div", "{div", "}div", ";div",
                ".^foo", ".!foo", ".~foo", ".*foo", ".(foo", ".)foo", ".[foo", ".]foo", ".;foo", ".:foo",
                "#^foo", "#!foo", "#~foo", "#*foo", "#(foo", "#)foo", "#[foo", "#]foo", "#;foo", "#:foo",
                "[^foo]", "[!foo]", "[~foo]", "[*foo]", "[(foo]", "[)foo]",
                "[a|^b]", "[a|!b]", "[a|~b]", "[a|*b]", "[a|(b]", "[||a]");
        assertValid("-div", "_div", "div", ".-foo", "._foo", ".foo", "#-foo", "#_foo", "#foo",
                "[-foo]", "[_foo]", "[data-x]", "[|a]", "[*|a]", "--1", "[a=--1]");
        assertDoesNotThrow(() -> Selector.parseSelector("[a|b]", Map.of("a", "urn:a")));
    }

    @Test
    void b43_noArgumentPseudosRejectArguments() {
        for (String name : List.of("first-child", "last-child", "only-child", "empty", "root",
                "first-of-type", "last-of-type", "only-of-type")) {
            assertInvalid(":" + name + "(2)", ":" + name + "()");
            assertValid(":" + name);
        }
        var doc = doc("<p id=p1></p><p id=p2></p>");
        assertEquals(2, count(doc, ":is(p, :empty(x))"));
    }

    @Test
    void b45_eofClosesOpenConstructs() {
        var doc = doc("<div id=d data-x=value><p id=p1></p><p id=p2></p></div>"
                + "<ul><li id=l1></li><li id=l2></li><li id=l3></li><li id=l4></li></ul>");
        var div = doc.getElementById("d");

        assertTrue(div.matches("[data-x"));
        assertTrue(div.matches("[data-x=value"));
        assertTrue(div.matches("[data-x=\"value"));
        assertTrue(div.matches("[data-x=value i"));
        assertTrue(div.matches(":is(div"));
        assertTrue(doc.getElementById("p1").matches(":not(div"));
        assertEquals(0, count(doc, ":is("));
        assertTrue(div.matches(":has(> p"));
        assertEquals(List.of("l2", "l4"), ids(doc, "li:nth-child(2n"));
        assertEquals(List.of("l1", "l3"), ids(doc, "li:nth-child(2n+1"));

        assertInvalid("[data-x=", ":not(div >", "div:nth-child(", ":nth-child(", ":not(", ":has(", "");
    }

    @Test
    void b46_escapedCaseSensitivityFlagsAreRecognized() {
        var doc = doc("<span id=a data-x=VALUE></span><span id=b data-x=value></span>");

        for (String selector : List.of("[data-x=value " + B + "69]", "[data-x=value " + B + "49]",
                "[data-x=\"value\"" + B + "69]", "[data-x=value " + B + "000069]")) {
            assertEquals(List.of("a", "b"), ids(doc, selector), selector);
        }
        assertEquals(List.of("b"), ids(doc, "[data-x=value " + B + "73]"));
        assertInvalid("[data-x=value " + B + "78]");
    }

    @Test
    void b49_errorMessagesIdentifyTheConstruct() {
        var parent = assertThrows(ParserException.class, () -> Selector.parseSelector("div < p"));
        assertTrue(parent.getMessage().contains("parent") || parent.getMessage().contains("<"), parent.getMessage());
        var column = assertThrows(ParserException.class, () -> Selector.parseSelector("div||p"));
        assertTrue(column.getMessage().contains("column") || column.getMessage().contains("||"), column.getMessage());
        var pseudoElement = assertThrows(ParserException.class, () -> Selector.parseSelector("p::before"));
        assertTrue(pseudoElement.getMessage().contains("before") || pseudoElement.getMessage().contains("pseudo-element"),
                pseudoElement.getMessage());
    }

    @Test
    void b50_nthEscapesPreserveTokenTypes() {
        var doc = doc("<ul><li id=l1></li><li id=l2></li><li id=l3></li><li id=l4></li></ul>");

        assertInvalid(":nth-child(" + B + "32)", ":nth-child(2" + B + "32)", ":nth-child(" + B + "-2)",
                ":nth-child(2n+" + B + "31)", ":nth-child(n+" + B + "31)", ":nth-child(2n" + B + "2b 1)",
                ":nth-child(2n-" + B + "20 1)", ":nth-child(2n-1 " + B + "20)", ":nth-child(\u000B2\u000B)");
        assertEquals(List.of("l1", "l2", "l3", "l4"), ids(doc, "li:nth-child(" + B + "6e)"));
        assertEquals(List.of("l2", "l4"), ids(doc, "li:nth-child(" + B + "65 ven)"));
        assertEquals(List.of("l1", "l3"), ids(doc, "li:nth-child(" + B + "6f" + B + "64" + B + "64)"));
        assertEquals(List.of("l2", "l4"), ids(doc, "li:nth-child(2" + B + "6e)"));
        assertEquals(List.of("l1", "l3"), ids(doc, "li:nth-child(2n-" + B + "31)"));
        assertEquals(List.of("l1", "l3"), ids(doc, "li:nth-child(2n" + B + "2d 1)"));
        assertEquals(List.of("l1", "l3"), ids(doc, "li:nth-child(2n-1" + B + "20" + B + "9)"));
        assertEquals(List.of(), ids(doc, "li:nth-child(" + B + "-n)"));
        assertEquals(List.of(), ids(doc, "li:nth-child(" + B + "-" + B + "n)"));
    }

    @Test
    void longIdentsDoNotOverflowTheStack() {
        assertValid("a".repeat(100_000));
        assertValid(":nth-child(" + "9".repeat(100_000) + ")");
        assertInvalid(":nth-child(" + "9".repeat(100_000) + "x)");
    }

    @Test
    void b51_loneSurrogatesAreReplacedButValidPairsAreKept() {
        var element = new Element("x\uFFFD");
        element.setAttribute("id", "\uFFFD");
        element.setAttribute("class", "a\uFFFD");
        element.setAttribute("data-x", "a\uFFFD");
        element.setAttribute("\uFFFD", "v");

        assertTrue(element.matches("x\uD83D"));
        assertTrue(element.matches("#\uD83D"));
        assertTrue(element.matches(".a\uD83D"));
        assertTrue(element.matches(".a\uDE00"));
        assertTrue(element.matches("[data-x=a\uD83D]"));
        assertTrue(element.matches("[\uD83D]"));
        assertTrue(new Element("x😀").matches("x\uD83D\uDE00"));

        var raw = new Element("div");
        raw.setAttribute("class", "a\uD83D");
        assertFalse(raw.matches(".a\uFFFD"));
    }
}
