/**
 * Copyright © 2026 digitalfondue (info@digitalfondue.ch)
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

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.w3c.dom.Attr;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

class MiscBugsTest {

    // case 11
    @Test
    void preNullTextNodeSerialize() {
        Element pre = new Element("pre");
        pre.appendChild(new Text((String) null));

        // chrome generate like that
        assertEquals("<pre>null</pre>", HtmlSerializer.serialize(pre));


        Element pre2 = new Element("pre");
        pre2.appendChild(new Text(""));
        assertEquals("<pre></pre>", HtmlSerializer.serialize(pre2));
    }

    // case 1
    @Test
    void addMissingDocumentedSelectorMethods() {
        // div + p
        NodeMatcher<Node> matcher = Selector.select()
                .element("div")
                .nextSibling()
                .element("p")
                .toMatcher();

        // div ~ p
        NodeMatcher<Node> matcher2 = Selector.select()
                .element("div")
                .subsequentSibling()
                .element("p")
                .toMatcher();

        var doc = JFiveParse.parse("""
                <div id="d1"></div>
                <p id="p1"></p>
                <span id="s1"></span>
                <p id="p2"></p>
                <div id="d2"></div>
                <p id="p3"></p>
                """);

        var nextSiblingMatches = doc.getAllNodesMatching(matcher);
        assertEquals(2, nextSiblingMatches.size());
        assertEquals("p1", ((Element) nextSiblingMatches.get(0)).getAttribute("id"));
        assertEquals("p3", ((Element) nextSiblingMatches.get(1)).getAttribute("id"));

        var subsequentSiblingMatches = doc.getAllNodesMatching(matcher2);
        assertEquals(3, subsequentSiblingMatches.size());
        assertEquals("p1", ((Element) subsequentSiblingMatches.get(0)).getAttribute("id"));
        assertEquals("p2", ((Element) subsequentSiblingMatches.get(1)).getAttribute("id"));
        assertEquals("p3", ((Element) subsequentSiblingMatches.get(2)).getAttribute("id"));
    }

    // case 2
    @Test
    void testItemOutOfBoundsShouldReturnNull() {
        Element el = new Element("div");
        el.setAttribute("class", "plop coin");
        DOMTokenList list = el.getClassList();


        assertNull(list.item(-1));
        assertEquals("plop", list.item(0));
        assertEquals("coin", list.item(1));
        assertNull(list.item(2));
        assertNull(list.item(3));
    }


    // case 3
    // https://developer.mozilla.org/en-US/docs/Web/API/DOMTokenList#trimming_of_whitespace_and_removal_of_duplicates
    @Test
    void testRemoveDuplicateTokens() {
        Element el = new Element("div");
        el.setAttribute("class", "    d   d e f");
        DOMTokenList list = el.getClassList();

        // it's already deduplicated
        assertEquals(3, list.size());

        list.remove("d");

        Assertions.assertFalse(list.contains("d"));
        assertEquals("e f", el.getAttribute("class"));
    }


    // case 8
    @Test
    void testGetElementsByTagNameWildcard() {
        Document doc = JFiveParse.parse("<div><p><span></span></p></div>");

        var all = doc.getElementsByTagName("*");
        assertEquals(List.of("html", "head", "body", "div", "p", "span"), all.stream().map(Node::getNodeName).toList());
    }

    // case 14
    @Test
    void testToW3CDocumentPrefixedAttributeThrowsNamespaceErr() {
        Document doc = JFiveParse.parse("<div id=test xml:lang=\"en\" plop:coin=\"yoo\"><svg id=yolo xml:lang=\"en\" plop:coin=\"yoo\"></svg></div>");

        // behaviour checked against chrome...
        var w3cDoc = W3CDom.toW3CDocument(doc);
        var div = w3cDoc.getElementsByTagName("div").item(0);
        // like in a browser, no namespace in html context
        assertNull(div.getAttributes().getNamedItem("id").getNamespaceURI());
        assertNull(div.getAttributes().getNamedItem("xml:lang").getNamespaceURI());
        assertNull(div.getAttributes().getNamedItem("plop:coin").getNamespaceURI());
        //

        var svg = w3cDoc.getElementsByTagName("svg").item(0);
        assertNull(svg.getAttributes().getNamedItem("id").getNamespaceURI());
        assertEquals(Node.NAMESPACE_XML, svg.getAttributes().getNamedItem("xml:lang").getNamespaceURI()); // in svg & co, we assign the namespace
        assertNull(svg.getAttributes().getNamedItem("plop:coin").getNamespaceURI());
    }


    // case p-1
    @Test
    void checkProcessingInstructionsMatcher() {
        Document doc = JFiveParse.parse(
                "<!DOCTYPE html><html><head></head><body></body></html><?div hello?>");

        Assertions.assertTrue(doc.getAllNodesMatching(Selector.select().element("div").toMatcher()).isEmpty());

        Assertions.assertTrue(doc.getElementsByTagName("div").isEmpty());
    }

    // case 13 / p-11
    @Test
    void testHtmlSerializerDropsDoctypeIdentifiers() {
        String html = "<!DOCTYPE html PUBLIC \"-//W3C//DTD HTML 4.01//EN\" \"http://www.w3.org/TR/html4/strict.dtd\"><html><body></body></html>";
        Document doc = JFiveParse.parse(html);
        assertEquals("html", doc.getDoctype().getName());
        assertEquals("-//W3C//DTD HTML 4.01//EN", doc.getDoctype().getPublicId());
        assertEquals("http://www.w3.org/TR/html4/strict.dtd", doc.getDoctype().getSystemId());
        String serialized = HtmlSerializer.serialize(doc);
        assertEquals("<!DOCTYPE html PUBLIC \"-//W3C//DTD HTML 4.01//EN\" \"http://www.w3.org/TR/html4/strict.dtd\"><html><head></head><body></body></html>", serialized);
    }


    // case p-2
    @Test
    void w3cDomDocumentMissingDoctype() {
        var doc = JFiveParse.parse(
                "<!DOCTYPE html><html><head></head><body></body></html>");
        var w3c = W3CDom.toW3CDocument(doc);
        assertNotNull(w3c.getDoctype());
        assertEquals("html", w3c.getDoctype().getName());
        assertEquals("", w3c.getDoctype().getPublicId());
        assertEquals("", w3c.getDoctype().getSystemId());

        String html = "<!DOCTYPE html PUBLIC \"-//W3C//DTD HTML 4.01//EN\" \"http://www.w3.org/TR/html4/strict.dtd\"><html><body></body></html>";
        doc = JFiveParse.parse(html);
        w3c = W3CDom.toW3CDocument(doc);
        assertEquals("html", w3c.getDoctype().getName());
        assertEquals("-//W3C//DTD HTML 4.01//EN", w3c.getDoctype().getPublicId());
        assertEquals("http://www.w3.org/TR/html4/strict.dtd", w3c.getDoctype().getSystemId());
    }

    // case 5 + p 3 (part)
    @Test
    void testClonedDoctypeHandling() {
        Document doc = JFiveParse.parse("<!DOCTYPE html><html><body></body></html>");
        Document clonedShallow = (Document) doc.cloneNode(false);
        assertNull(clonedShallow.getDoctype());
        Assertions.assertTrue(clonedShallow.getChildNodes().isEmpty());

        Document cloned = (Document) doc.cloneNode(true);

        DocumentType dt = cloned.getDoctype();
        assertNotNull(dt);

        Assertions.assertSame(dt, cloned.getChildNodes().get(0));

        assertNull(dt.getPreviousSibling());
    }


    @Test
    void testHtmlSerializerSystemDoctype() {
        String html = "<!DOCTYPE html SYSTEM \"about:legacy-compat\"><html><head></head><body></body></html>";
        Document doc = JFiveParse.parse(html);
        assertEquals("about:legacy-compat", doc.getDoctype().getSystemId());
        String serialized = HtmlSerializer.serialize(doc);
        assertEquals("<!DOCTYPE html SYSTEM \"about:legacy-compat\"><html><head></head><body></body></html>", serialized);
    }

    @Test
    void testW3CDomToDocumentWithNullDocumentElement() {
        Document doc = new Document();
        var d = Assertions.assertDoesNotThrow(() -> W3CDom.toW3CDocument(doc));
        assertNull(d.getDocumentElement());
    }


    @Test
    void testMatchesHasSiblingOnDetachedElement() {
        Element div = new Element("div");
        Assertions.assertFalse(div.matches(":has(+ p)"));
        Assertions.assertFalse(div.matches(":has(~ p)"));
    }

    @Test
    @Timeout(value = 2, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void testCycle() {
        // self cycle
        var div = new Element("div");
        Assertions.assertThrows(IllegalArgumentException.class, () -> div.appendChild(div));
        assertEquals("<div></div>", JFiveParse.serialize(div));

        // root -> span -> root
        var root = new Element("div");
        var span = new Element("span");
        var b = new Element("b");
        root.appendChild(span);
        span.appendChild(b);
        Assertions.assertThrows(IllegalArgumentException.class, () -> span.replaceChild(root, b)); // cycle: root -> span -> root
        assertEquals("<div><span><b></b></span></div>", JFiveParse.serialize(root));
    }

    @Test
    void testInsertChildrenAtIndexFailure() {
        Element p1 = new Element("div");
        Element p2 = new Element("div");
        Element c  = new Element("span");
        p1.appendChild(c);
        Assertions.assertThrows(IndexOutOfBoundsException.class, () -> p2.insertChildren(5, c));

        // when failing the insert, c should not have a parent node set
        assertEquals(p1, c.getParentNode());
        assertEquals(1, p1.getChildCount());
        assertEquals(0, p2.getChildCount());
    }

    @Test
    void testInsertBeforeNull() {
        Element div = new Element("div");
        Element b = new Element("b");
        Element a = new Element("a");
        div.insertBefore(b, null);
        div.insertBefore(a, null);
        assertEquals("<div><b></b><a></a></div>", JFiveParse.serialize(div));
    }

    @Test
    void testW3CDocumentWithTopLevelComments() {
        var doc = JFiveParse.parse("<!--before--><html></html><!--after-->");

        var w3c = W3CDom.toW3CDocument(doc);
        assertEquals(3, w3c.getChildNodes().getLength());
        Assertions.assertInstanceOf(org.w3c.dom.Comment.class, w3c.getChildNodes().item(0));
        Assertions.assertInstanceOf(org.w3c.dom.Element.class, w3c.getChildNodes().item(1));
        Assertions.assertInstanceOf(org.w3c.dom.Comment.class, w3c.getChildNodes().item(2));
    }

    @Test
    void testNamespacedSelector() {
        var doc = JFiveParse.parse("<div><svg><rect id=rect></rect></svg></div>");
        var m = Selector.parseSelector(
                "svg|rect",
                Map.of("svg", Node.NAMESPACE_SVG));
        assertEquals(1, doc.getAllNodesMatching(m).size());

        org.w3c.dom.Document w3c = W3CDom.toW3CDocument(doc);
        var m2 = W3CDom.W3CDomSelector.parseSelector(
                "svg|rect",
                Map.of("svg", Node.NAMESPACE_SVG));
        assertEquals(1, W3CDom.getAllNodesMatching(w3c, m2).count());
    }

    @Test
    void testCompleteVisitor() {
        // we expect our visitor to end asap
        var root = new Element("div");
        root.appendChild(new Element("span"));
        List<String> events = new ArrayList<>();
        root.traverseWithCurrentNode(new NodesVisitor() {
            public void start(Node n) { events.add("start:" + n.getNodeName()); }
            public void end(Node n)   { events.add("end:" + n.getNodeName()); }
            public boolean complete() { return !events.isEmpty(); }
        });
        assertEquals(List.of("start:div"), events);
    }

    @Test
    void checkEmptySelector() {
        Element e = new Element("div");
        e.appendChild(new Text(""));
        Assertions.assertTrue(e.matches(":empty"));
    }


    @Test
    void checkSetBody() {
        Document d = new Document();
        d.appendChild(new Element("html"));

        var b = new Element("body");
        d.setBody(b);
        assertEquals(b, d.getBody());

        Assertions.assertThrows(IllegalArgumentException.class, () -> d.setBody(new Element("div")));
    }

    @Test
    void normalizeKeepFirstTextNodeInstance() {
        // current bug: we always replace the text node instance instead of updating the content of the first one...
        Element e = new Element("div");
        Text t = new Text("a");
        e.appendChild(t);
        e.normalize();
        Assertions.assertSame(t, e.getFirstChild());

        e.appendChild(new Text("b"));

        e.normalize();
        Assertions.assertSame(t, e.getFirstChild());
        assertEquals("ab", t.getData());
    }

    @Test
    void createIdAttributeW3CDom() {
        Document doc = JFiveParse.parse(
                "<div><svg><a id=a xlink:href=a></a><b id=b href=b></b></svg></div>");
        var w3doc = W3CDom.toW3CDocument(doc);
        assertNotNull(w3doc.getElementById("a"));
        assertNotNull(w3doc.getElementById("b"));
    }

    @Test
    void checkNamespaceSelector() {
        Document doc = JFiveParse.parse(
                "<div><svg><a id=a xlink:href=a></a><b id=b href=b></b></svg></div>");

        var a = doc.getElementById("a");
        var b = doc.getElementById("b");

        var m1 = Selector.parseSelector("[*|href]", Map.of("xlink", Node.NAMESPACE_XLINK));
        var m2 = Selector.parseSelector("[xlink|href]", Map.of("xlink", Node.NAMESPACE_XLINK));
        var m3 = Selector.parseSelector("[|href]", Map.of("xlink", Node.NAMESPACE_XLINK));

        assertEquals(List.of(a, b), doc.getAllNodesMatching(m1));
        assertEquals(List.of(a), doc.getAllNodesMatching(m2));
        assertEquals(List.of(b), doc.getAllNodesMatching(m3));

        var w3doc = W3CDom.toW3CDocument(doc);
        var w3a = w3doc.getElementById("a");
        var w3b = w3doc.getElementById("b");

        var w3m1 = W3CDom.W3CDomSelector.parseSelector("[*|href]", Map.of("xlink", Node.NAMESPACE_XLINK));
        var w3m2 = W3CDom.W3CDomSelector.parseSelector("[xlink|href]", Map.of("xlink", Node.NAMESPACE_XLINK));
        var w3m3 = W3CDom.W3CDomSelector.parseSelector("[|href]", Map.of("xlink", Node.NAMESPACE_XLINK));

        assertEquals(List.of(w3a, w3b), W3CDom.getAllNodesMatching(w3doc, w3m1).toList());
        assertEquals(List.of(w3a), W3CDom.getAllNodesMatching(w3doc, w3m2).toList());
        assertEquals(List.of(w3b), W3CDom.getAllNodesMatching(w3doc, w3m3).toList());
    }

    @Test
    void cssUniversalSelectorUnknownNamespace() {
        Document doc = JFiveParse.parse("<div></div>");
        assertEquals(0, doc.getAllNodesMatching(Selector.parseSelector("svg|*")).size());
        assertEquals(0, doc.getAllNodesMatching(Selector.parseSelector("|*")).size());
    }


    // https://www.w3.org/TR/selectors-4/#attribute-representation
    // If "val" contains whitespace, it will never represent anything (since the words are separated by spaces).
    // Also if "val" is the empty string, it will never represent anything.
    @Test
    void selectorEmptyStringInList() {
        Document doc = JFiveParse.parse(
                "<div><span id=a class='x'></span><span id=b class=''></span><span id=c></span></div>");
        Assertions.assertTrue(doc.getAllNodesMatching(Selector.parseSelector("[class~='']")).isEmpty());

        Element e = new Element("div");
        e.setAttribute("class", "x");
        Assertions.assertFalse(e.matches("[class~='']"));
    }

    @Test
    void checkCaseFlagSelector() {
        var doc = JFiveParse.parse(
                "<div><span id=a data-x='VALUE'></span><span id=b data-x='value'></span></div>");

        var defaultSelector = Selector.parseSelector("[data-x=value]");
        var insensitiveLower = Selector.parseSelector("[data-x=value i]");
        var insensitiveUpper = Selector.parseSelector("[data-x=VALUE i]");

        var a = doc.getElementById("a");
        var b = doc.getElementById("b");

        assertEquals(List.of(b), doc.getAllNodesMatching(defaultSelector));
        assertEquals(List.of(a, b), doc.getAllNodesMatching(insensitiveLower));
        assertEquals(List.of(a, b), doc.getAllNodesMatching(insensitiveUpper));
    }

    @Test
    void checkCaseFlagSelectorOtherOperators() {
        var doc = JFiveParse.parse(
                "<div>" +
                        "<span id=a data-x='VALUE' class='Foo Bar'></span>" +
                        "<span id=b data-x='value' class='foo baz'></span>" +
                        "<span id=c data-x='Value-Other' class='qux'></span>" +
                        "</div>");

        var a = doc.getElementById("a");
        var b = doc.getElementById("b");
        var c = doc.getElementById("c");

        // class selector (~= on class)
        assertEquals(List.of(b), doc.getAllNodesMatching(Selector.parseSelector("[class~=foo]")));
        assertEquals(List.of(a, b), doc.getAllNodesMatching(Selector.parseSelector("[class~=foo i]")));
        assertEquals(List.of(a, b), doc.getAllNodesMatching(Selector.parseSelector("[class~=FOO i]")));

        // ~=
        assertEquals(List.of(b), doc.getAllNodesMatching(Selector.parseSelector("[data-x~=value]")));
        assertEquals(List.of(a, b), doc.getAllNodesMatching(Selector.parseSelector("[data-x~=value i]")));

        // ^=
        assertEquals(List.of(b), doc.getAllNodesMatching(Selector.parseSelector("[data-x^=val]")));
        assertEquals(List.of(a, b, c), doc.getAllNodesMatching(Selector.parseSelector("[data-x^=val i]")));

        // $=
        assertEquals(List.of(b), doc.getAllNodesMatching(Selector.parseSelector("[data-x$=ue]")));
        assertEquals(List.of(a, b), doc.getAllNodesMatching(Selector.parseSelector("[data-x$=ue i]")));

        // *=
        assertEquals(List.of(b, c), doc.getAllNodesMatching(Selector.parseSelector("[data-x*=alu]")));
        assertEquals(List.of(a, b, c), doc.getAllNodesMatching(Selector.parseSelector("[data-x*=alu i]")));

        // W3CDom implementation
        var w3doc = W3CDom.toW3CDocument(doc);
        var w3a = w3doc.getElementById("a");
        var w3b = w3doc.getElementById("b");
        var w3c = w3doc.getElementById("c");

        assertEquals(List.of(w3a, w3b), W3CDom.getAllNodesMatching(w3doc,
                W3CDom.W3CDomSelector.parseSelector("[class~=foo i]")).toList());
        assertEquals(List.of(w3a, w3b), W3CDom.getAllNodesMatching(w3doc,
                W3CDom.W3CDomSelector.parseSelector("[data-x~=value i]")).toList());
        assertEquals(List.of(w3a, w3b, w3c), W3CDom.getAllNodesMatching(w3doc,
                W3CDom.W3CDomSelector.parseSelector("[data-x^=val i]")).toList());
        assertEquals(List.of(w3a, w3b), W3CDom.getAllNodesMatching(w3doc,
                W3CDom.W3CDomSelector.parseSelector("[data-x$=ue i]")).toList());
        assertEquals(List.of(w3a, w3b, w3c), W3CDom.getAllNodesMatching(w3doc,
                W3CDom.W3CDomSelector.parseSelector("[data-x*=alu i]")).toList());
    }

    @Test
    void cssElementSelectorIsCaseInsensitiveForHtmlDocument() {
        // in a html document, chrome also is case insensitive for non html namespace
        // svg part taken from https://developer.mozilla.org/en-US/docs/Web/SVG/Reference/Element/textPath
        var doc = JFiveParse.parse("""
        <div id=x></div>
                <svg viewBox="0 0 100 100" xmlns="http://www.w3.org/2000/svg">
                  <path
                    id="MyPath"
                    fill="none"
                    stroke="red"
                    d="M10,90 Q90,90 90,45 Q90,10 50,10 Q10,10 10,40 Q10,70 45,70 Q70,70 75,50" />
                  <text>
                    <textPath id="tp" href="#MyPath">Quick brown fox jumps over the lazy dog.</textPath>
                  </text>
                </svg>
        """);
        var targetDiv = doc.getElementById("x");
        var targetTextPath = doc.getElementById("tp");
        var found = doc.getAllNodesMatching(Selector.parseSelector("DIV"));
        var textPath = doc.getAllNodesMatching(Selector.parseSelector("TEXTPATH"));
        assertEquals(1, found.size());
        Assertions.assertSame(targetDiv, found.get(0));

        assertEquals(1, textPath.size());
        Assertions.assertSame(targetTextPath, textPath.get(0));

    }


    @Test
    void testNullTextContentCommentProcessingInstruction() {
        // follow browser behaviour.

        // document.createComment(null) -> <!--null--> -> null is converted in the string 'null'
        // instead a.textContent = null -> a.textContent is '' (empty string)

        var c = new ch.digitalfondue.jfiveparse.Comment(null);
        assertEquals("null", c.getTextContent());
        assertEquals("<!--null-->", JFiveParse.serialize(c));

        c.setTextContent(null);
        assertEquals("", c.getTextContent());
        assertEquals("<!---->", JFiveParse.serialize(c));
        //
        var pi = new ProcessingInstruction("target", null);
        assertEquals("<?target null?>", JFiveParse.serialize(pi));

        assertEquals("null", pi.getTextContent());
        pi.setTextContent(null);
        assertEquals("", pi.getTextContent());
        assertEquals("<?target ?>", JFiveParse.serialize(pi));
    }

    @Test
    void nthchildError() {
        Assertions.assertThrows(ParserException.class, () -> Selector.parseSelector(":nth-child()"));
        Assertions.assertThrows(ParserException.class, () -> Selector.parseSelector(":nth-child(2n+)"));
        Assertions.assertThrows(ParserException.class, () -> Selector.parseSelector(":nth-child(2n-)"));
    }

    @Test
    void attributesGetHasAttributeCaseInsesitiveForHtml() {
        Document d = JFiveParse.parse("<div id='x'></div>");
        Element div = d.getElementById("x");
        div.getAttributes().put(new AttributeNode("DATA-X", "1"));
        Assertions.assertTrue(div.hasAttribute("data-x"));
        assertEquals("1", div.getAttribute("data-x"));
        assertEquals("1", div.getAttribute("DATA-X"));
    }

    @Test
    void attributeCase() {
        var elem = new Element("div");
        elem.setAttributeNS(null, "class", "a");
        elem.setAttributeNS(null, "CLASS", "b");
        elem.setAttributeNS(null, "cLaSs", "c");

        // same behaviour as chrome
        assertEquals("<div class=\"a\" CLASS=\"b\" cLaSs=\"c\"></div>", JFiveParse.serialize(elem));
        assertEquals("a", elem.getAttribute("CLASS")); // <- lowercase
        assertEquals("a", elem.getAttribute("class")); //
        assertEquals("a", elem.getAttribute("cLaSs")); //

        assertEquals("a", elem.getAttributeNS(null, "class"));
        assertEquals("b", elem.getAttributeNS(null, "CLASS"));
        assertEquals("c", elem.getAttributeNS(null, "cLaSs"));

        //
        var div = new Element("div");
        div.setAttributeNS(null, "class", "a");
        assertEquals("<div class=\"a\"></div>", JFiveParse.serialize(div));
        div.setAttribute("CLASS", "b");
        assertEquals("<div class=\"b\"></div>", JFiveParse.serialize(div));

        // TODO: add more comprehensive test suite as our attribute handling may have some holes
        //       most likely we need to add some additional work when creating directly AttributeNode
    }

    @Test
    void cssAttrInListNamespace() {
        Document doc = JFiveParse.parse(
                "<div><svg><a id=a xlink:href='foo bar'></a><b id=b href='foo bar'></b></svg></div>");
        var matcher = Selector.parseSelector("[xlink|href~=foo]", Map.of("xlink", Node.NAMESPACE_XLINK));
        assertEquals(List.of(doc.getElementById("a")), doc.getAllNodesMatching(matcher));
    }

    @Test
    void elementByTagNameAndNS() {
        Document doc = JFiveParse.parse("<div id=div><svg><rect id=r></rect></svg></div>");

        assertEquals(List.of(doc.getElementById("r")), doc.getElementsByTagNameNS("*", "rect"));
        assertEquals(doc.getAllNodesMatching(Selector.parseSelector("*")) , doc.getElementsByTagNameNS("*", "*"));
        assertEquals(List.of(), doc.getElementsByTagNameNS(null, "div"));
    }

    @Test
    void cssTrailingCombinatorShouldFail() {
        Assertions.assertThrows(ParserException.class, () -> Selector.parseSelector("div >"));
        Assertions.assertThrows(ParserException.class, () -> Selector.parseSelector("div +"));
        Assertions.assertThrows(ParserException.class, () -> Selector.parseSelector("div ~"));
    }

    @Test
    void cssRelativeTopLevelShouldFail() {
        Assertions.assertThrows(ParserException.class, () -> Selector.parseSelector("> div"));
    }

    @Test
    void cssComment() {
        Document doc = JFiveParse.parse("<div><span id=s></span></div>");
        Assertions.assertTrue(doc.getElementById("s").matches("div /* comment */ span"));
        Assertions.assertTrue(doc.getElementById("s").matches("div/**/ span"));
        Assertions.assertTrue(doc.getElementById("s").matches("div /**/span"));
        Assertions.assertThrows(ParserException.class,
                () -> Assertions.assertTrue(doc.getElementById("s").matches("div/**/span")));
    }


    @Test
    void serializationPrintOriginalAttributeQuote() {
        Document doc = JFiveParse.parse("<div title='a&apos;b'></div>");
        Element div = doc.getElementsByTagName("div").get(0);
        String html = div.getOuterHTML(Set.of(Option.PRINT_ORIGINAL_ATTRIBUTE_QUOTE));
        assertEquals("<div title='a&#39;b'></div>", html);
    }

    @Test
    void w3cDomRootNamespace() {
        Document doc = new Document();
        Element svg = new Element("svg", Node.NAMESPACE_SVG);
        doc.appendChild(svg);
        var w3c = W3CDom.toW3CDocument(doc);
        assertEquals(Node.NAMESPACE_SVG, w3c.getDocumentElement().getNamespaceURI());
    }


    @Test
    void insertAdjacentToRootElementShouldFail() {
        var doc = JFiveParse.parse("<html><body></body></html>");
        var html = doc.getDocumentElement();
        Assertions.assertThrows(IllegalArgumentException.class, () -> html.insertAdjacentElement("beforebegin", new Element("div")));
        Assertions.assertThrows(IllegalArgumentException.class, () -> html.insertAdjacentText("beforebegin", "text"));
        Assertions.assertThrows(IllegalArgumentException.class, () -> html.insertAdjacentElement("afterend", new Element("div")));
        Assertions.assertThrows(IllegalArgumentException.class, () -> html.insertAdjacentText("afterend", "text"));
    }

    @Test
    void checkInsertOnNonInsertableNodes() {
        Assertions.assertThrows(IllegalArgumentException.class, () -> new Text("a").appendChild(new Element("div")));
        Assertions.assertThrows(IllegalArgumentException.class, () -> new Text("a").insertChildren(0, new Element("div")));
        Assertions.assertThrows(IllegalArgumentException.class, () -> new Text("a").replaceChild(new Element("div"), new Element("div")));
    }

    @Test
    void checkEmptyStringElement() {
        Assertions.assertThrows(IllegalArgumentException.class, () -> new Element(""));
    }

    @Test
    void cssContainsParenthesis() {
        var doc = JFiveParse.parse("<div id=d>)</div>");
        Assertions.assertTrue(doc.getElementById("d").matches(":contains(')')"));
        Assertions.assertTrue(doc.getElementById("d").matches(":contains(\")\")"));
    }

    @Test
    void cssSelectAttrHypen() {
        var doc = JFiveParse.parse("<html><body><p id=en lang='en'>a</p><p id=enus lang='en-US'>b</p><p lang='fr-en'>c</p></body></html>");
        var matches = doc.getAllNodesMatching(Selector.parseSelector("[lang|=en]"));
        assertEquals(List.of(doc.getElementById("en"), doc.getElementById("enus")), matches);
    }


    @Test
    void checkUpperCaseRemoveAttribute() {
        Element div = new Element("div");
        div.getAttributes().put(new AttributeNode("DATA-X", "1"));

        assertEquals("1", div.getAttribute("data-x"));
        div.removeAttribute("data-x");

        Assertions.assertFalse(div.hasAttribute("data-x"));
        Assertions.assertFalse(div.hasAttributes());
    }

    @Test
    void checkCssSelectorAttributeEmptyString() {
        var doc = JFiveParse.parse("<div bla=value></div>");

        Assertions.assertTrue(doc.getAllNodesMatching(Selector.parseSelector("[bla^='']")).isEmpty());
        Assertions.assertTrue(doc.getAllNodesMatching(Selector.parseSelector("[bla$='']")).isEmpty());
        Assertions.assertTrue(doc.getAllNodesMatching(Selector.parseSelector("[bla*='']")).isEmpty());
    }

    @Test
    void cssRootDetached() {
        var detached = new Element("div");
        Assertions.assertFalse(detached.matches(":root"));

        var doc = JFiveParse.parse("<html><body><div id=d></div></body></html>");
        Assertions.assertTrue(doc.getDocumentElement().matches(":root"));
        Assertions.assertFalse(doc.getElementById("d").matches(":root"));
    }

    @Test
    void setBodyRejectsNewEmptyDocument() {
        Document doc = new Document();
        Element body = new Element("body");
        Assertions.assertThrows(IllegalStateException.class, () -> doc.setBody(body));
        Assertions.assertNull(doc.getDocumentElement());
        Assertions.assertNull(body.getParentNode());
    }

    @Test
    void cssBuilderBehaviour() {
        Document doc = JFiveParse.parse("<div id=d class=a></div><span id=s class=a></span>");
        Selector builder = Selector.select().element("div").hasClass("a").attr("id");
        NodeMatcher<Node> matcher = builder.toMatcher();

        assertEquals(List.of(doc.getElementById("d")), doc.getAllNodesMatching(matcher));

        builder.hasClass("b"); // calling builder.toMatcher(); should "detach" the matcher
        assertEquals(List.of(doc.getElementById("d")), doc.getAllNodesMatching(matcher));
    }

    @Test
    void tagNameUpperCaseOnlyASCII() {
        assertEquals("AéA", new Element("aéa").getTagName());
        assertEquals("viewBox", new Element("viewBox", Node.NAMESPACE_SVG).getTagName());
    }

    @Test
    void foreignAttrMustHaveNamespace() {
        var doc = JFiveParse.parse("<div><svg xml:lang='en' xlink:href='x'></svg></div>");
        var svg = doc.getElementsByTagName("svg").get(0);
        var lang = svg.getAttributeNodeNS(Node.NAMESPACE_XML, "lang");
        assertEquals(Node.NAMESPACE_XML, lang.getNamespace());
    }

    @Test
    void checkByTagName() {
        Document doc = JFiveParse.parse(
                "<div id=h></div><svg><linearGradient id=g></linearGradient><textPath id=t></textPath></svg>");

        // getElementsByTagName case insensitive for html
        assertEquals(1, doc.getElementsByTagName("DIV").size());
        assertEquals(1, doc.getElementsByTagName("linearGradient").size());
        assertEquals(1, doc.getElementsByTagName("textPath").size());
        // case sensitive for non-html
        Assertions.assertTrue(doc.getElementsByTagName("lineargradient").isEmpty());
        Assertions.assertTrue(doc.getElementsByTagName("TEXTPATH").isEmpty());


        assertEquals(1, doc.getElementsByTagNameNS(Node.NAMESPACE_HTML, "div").size());
        Assertions.assertTrue(doc.getElementsByTagNameNS(Node.NAMESPACE_HTML, "DIV").isEmpty());

        assertEquals(1, doc.getElementsByTagNameNS(Node.NAMESPACE_SVG, "linearGradient").size());
        Assertions.assertTrue(doc.getElementsByTagNameNS(Node.NAMESPACE_SVG, "lineargradient").isEmpty());
        Assertions.assertTrue(doc.getElementsByTagNameNS(Node.NAMESPACE_SVG, "TEXTPATH").isEmpty());
    }

    @Test
    void checkAttributeApiCase() {
        var source = new Element("div");
        source.setAttributeNS(null, "CLASS", "x");
        var attribute = source.getAttributeNodeNS(null, "CLASS");
        assertEquals("CLASS", attribute.getName());

        source.removeAttributeNS(null, "CLASS");
        var target = new Element("div");
        target.setAttributeNode(attribute);

        assertEquals("CLASS", attribute.getName());
        assertEquals("CLASS", attribute.getLocalName());
        assertEquals("<div CLASS=\"x\"></div>", target.getOuterHTML());
        //
        var div = new Element("div");
        div.setAttribute("class", "a");
        div.getAttributes().put(new AttributeNode("CLASS", "b"));

        assertEquals(1, attributeCount(div.getAttributes()));
        assertEquals("b", div.getAttribute("class"));
        assertEquals("<div class=\"b\"></div>", div.getOuterHTML());

        var other = new Element("div");
        other.getAttributes().put(new AttributeNode("DATA-X", "1"));
        assertEquals("<div data-x=\"1\"></div>", other.getOuterHTML());
    }

    private static int attributeCount(Attributes attributes) {
        int count = 0;
        for (AttributeNode ignored : attributes) {
            count++;
        }
        return count;
    }

    @Test
    void emptyNameSpaceNormalization() {
        var el = new Element("div", "");
        assertNull(el.getNamespaceURI());
        assertEquals(new Element("div", null).getNamespaceURI(), el.getNamespaceURI());
    }

    @Test
    void nullNameLookupsMustNotDependOnAttributePresence() {
        var doc = JFiveParse.parse("<div id=x></div>");
        var div = doc.getElementById("x");

        Assertions.assertTrue(doc.getElementsByTagName(null).isEmpty());
        assertNull(div.getAttribute(null));
        Assertions.assertFalse(div.hasAttribute(null));
        assertNull(div.getAttributeNode(null));
        Assertions.assertDoesNotThrow(() -> div.removeAttribute(null));
    }

    @Test
    void checkNamespaceCoherence() {
        AttributeNode empty = new AttributeNode("foo", "v", "");
        assertNull(empty.getNamespace());

        AttributeNode plain = new AttributeNode("foo", "v");
        assertNull(plain.getNamespace());

        AttributeNode foreign = new AttributeNode("xlink:href", "v", Node.NAMESPACE_XLINK);
        assertEquals(Node.NAMESPACE_XLINK, foreign.getNamespace());
    }

    @Test
    void checkAttributeQuotingDontTransformEntities() {
        var el = new Element("div");
        el.setAttribute("title", "foo \"bar\"");
        String out = JFiveParse.serialize(el, Set.of(Option.DONT_TRANSFORM_ENTITIES));
        assertEquals("<div title=\"foo &quot;bar&quot;\"></div>", out);
        var back = JFiveParse.parse(out).getElementsByTagName("div").get(0);
        assertEquals("foo \"bar\"", back.getAttribute("title"));


        var d = JFiveParse.parse("<div test='\" &#39; &quot;' test2=\"' &#39; &quot;\"></div>");
        out = JFiveParse.serialize(d);
        assertEquals("<html><head></head><body><div test=\"&quot; ' &quot;\" test2=\"' ' &quot;\"></div></body></html>", out);

        out = JFiveParse.serialize(d, Set.of(Option.PRINT_ORIGINAL_ATTRIBUTE_QUOTE));
        assertEquals("<html><head></head><body><div test='&quot; &#39; &quot;' test2=\"' ' &quot;\"></div></body></html>", out);

        out = JFiveParse.serialize(d, Set.of(Option.DONT_TRANSFORM_ENTITIES));
        assertEquals("<html><head></head><body><div test=\"&quot; ' &quot;\" test2=\"' ' &quot;\"></div></body></html>", out);

        out = JFiveParse.serialize(d, Set.of(Option.DONT_TRANSFORM_ENTITIES, Option.PRINT_ORIGINAL_ATTRIBUTE_QUOTE));
        assertEquals("<html><head></head><body><div test='\" &#39; \"' test2=\"' ' &quot;\"></div></body></html>", out);
    }


    @Test
    void emptySelectorThrows() {
        Assertions.assertThrows(ParserException.class, () -> Selector.parseSelector(""));
        Assertions.assertThrows(ParserException.class, () -> Selector.parseSelector("   "));
        Assertions.assertThrows(ParserException.class, () -> JFiveParse.parse("<div></div>").getElementsByTagName("div").get(0).matches(""));
    }

    @Test
    void nullIdTagName() {
        var doc = JFiveParse.parse("<div id=null></div><null></null>");
        assertNotNull(doc.getElementById(null));
        assertEquals(1, doc.getElementsByTagNameNS("*", null).size());
    }

    @Test
    void attributeNameNull() {
        var div = new Element("div");
        Assertions.assertDoesNotThrow(() -> div.setAttributeNode(new AttributeNode(null, "v")));
        assertEquals("<div null=\"v\"></div>", div.getOuterHTML());

        var div2 = new Element("div");
        Assertions.assertDoesNotThrow(() -> div2.setAttributeNode(new AttributeNode(null, "v", "urn:ns")));
        assertEquals("<div null=\"v\"></div>", div2.getOuterHTML());
    }


    @Test
    void nameSpaceWildcardCheck() {
        var svg = (Element) JFiveParse
                .parseFragment("<svg><a xlink:href=v></a></svg>")
                .get(0);
        var a = svg.getFirstElementChild();

        assertNull(a.getAttributeNS("*", "href"));
        Assertions.assertFalse(a.hasAttributeNS("*", "href"));

        var copy = (Element) a.cloneNode(true);
        copy.removeAttributeNS("*", "href");
        assertEquals("<a xlink:href=\"v\"></a>", copy.getOuterHTML());
    }


    @Test
    void domStringSemantics() {
        var doc = JFiveParse.parse("<div id=null></div><span id=''></span>");
        assertNotNull(doc.getElementById(null));
        assertNull(doc.getElementById(""));
    }

    @Test
    void nullAsParamGetElemAttr() {
        Document doc = JFiveParse.parse("<null id=x></null><div id=y null='v'></div>");

        assertEquals(1, doc.getElementsByTagNameNS(Node.NAMESPACE_HTML, "null").size());
        assertEquals(1, doc.getElementsByTagNameNS(Node.NAMESPACE_HTML, null).size());

        Element y = doc.getElementById("y");
        assertEquals("v", y.getAttributeNS(null, null));
        assertTrue(y.hasAttributeNS(null, null));
    }

    @Test
    void nullValueIsNotAnEmptyString() {
        Element el = new Element("div");
        el.setAttribute("data-x", null);

        String html = el.getOuterHTML(Set.of(Option.HIDE_EMPTY_ATTRIBUTE_VALUE));
        assertEquals("<div data-x=\"null\"></div>", html);

        Element reparsed = JFiveParse.parse(html).getElementsByTagName("div").get(0);
        assertEquals("null", reparsed.getAttribute("data-x"));
    }

    @Test
    void ofType() {
        Element div = new Element("div");
        Element svgA = new Element("a", Node.NAMESPACE_SVG);
        Element htmlA = new Element("a");
        Element htmlA2 = new Element("a");

        div.appendChild(svgA);
        div.appendChild(htmlA);
        div.appendChild(htmlA2);

        assertTrue(htmlA.matches(":first-of-type"));
        assertTrue(htmlA.matches(":nth-of-type(1)"));
        assertFalse(htmlA.matches(":only-of-type"));
        assertTrue(htmlA2.matches(":nth-of-type(2)"));
        assertTrue(svgA.matches(":only-of-type"));
    }

    @Test
    void lastOfType() {
        Element div = new Element("div");
        Element htmlA = new Element("a");
        Element svgA = new Element("a", Node.NAMESPACE_SVG);
        Element htmlA2 = new Element("a");

        div.appendChild(htmlA);
        div.appendChild(svgA);
        div.appendChild(htmlA2);

        assertFalse(htmlA.matches(":last-of-type"));
        assertTrue(svgA.matches(":last-of-type"));
        assertTrue(htmlA2.matches(":last-of-type"));
    }

    @Test
    void voidElementsMustNotSerializeChildren() {
        Element img = new Element("img");
        img.appendChild(new Text("x"));

        assertEquals("", img.getInnerHTML());
        assertEquals("<img>", img.getOuterHTML());
        assertEquals("<img>", JFiveParse.serialize(img));

        Element br = new Element("br");
        br.appendChild(new Element("span"));

        assertEquals("", br.getInnerHTML());
        assertEquals("<br>", br.getOuterHTML());
    }

    @Test
    void selectorRejectEmptyAttr() {
        assertThrows(ParserException.class, () -> Selector.parseSelector("[a=]"));
        assertThrows(ParserException.class, () -> Selector.parseSelector("[a= ]"));
        assertThrows(ParserException.class, () -> Selector.parseSelector("[a^=]"));
        assertThrows(ParserException.class, () -> Selector.parseSelector("[a$=]"));
        assertThrows(ParserException.class, () -> Selector.parseSelector("[a*=]"));
        assertThrows(ParserException.class, () -> Selector.parseSelector("[a~=]"));
        assertThrows(ParserException.class, () -> Selector.parseSelector("[a|=]"));

        assertDoesNotThrow(() -> Selector.parseSelector("[a='']"));
        assertDoesNotThrow(() -> Selector.parseSelector("[a=\"\"]"));
    }

    @Test
    void attrNsWildcardValue() {
        Element a = new Element("a", Node.NAMESPACE_SVG);
        a.setAttribute("href", "first");
        a.setAttributeNS(Node.NAMESPACE_XLINK, "xlink:href", "second");

        assertTrue(a.matches("[*|href=\"second\"]"));
        assertTrue(a.matches("[*|href]"));
        assertFalse(a.matches("[*|href=\"missing\"]"));
    }

    @Test
    void removeAttrNsNull() {
        Element div = new Element("div");
        div.setAttributeNS(null, null, "v");

        assertTrue(div.hasAttributeNS(null, null));
        assertEquals("v", div.getAttributeNS(null, null));

        div.removeAttributeNS(null, null);

        assertFalse(div.hasAttributeNS(null, null));
        assertNull(div.getAttributeNS(null, null));
    }

    @Test
    void svgStartTagReconstructsActiveFormattingElements() {
        var d = JFiveParse.parse("<html><body><li><b>x</li><svg><circle/></svg></body></html>");
        assertEquals("<li><b>x</b></li><b><svg><circle></circle></svg></b>", d.getBody().getInnerHTML());
    }

    @Test
    void getClassNameAsItIs() {
        var p = JFiveParse.parse("<p id='p' class='  a   b  a '></p>").getElementById("p");
        assertEquals(p.getAttribute("class"), p.getClassName());
        assertEquals("  a   b  a ", p.getClassName());
    }

    @Test
    void checkVoidSerialization() {
        Element br = new Element("br");
        br.appendChild(new Text("x"));
        br.appendChild(new Element("i"));
        // same as chrome
        assertEquals("", br.getInnerHTML());
        assertEquals("x", br.getTextContent());
        assertEquals("<br>", br.getOuterHTML());
    }

    @Test
    void attributeCheckCoherenceNull() {
        var div = new Element("div");
        div.setAttribute("a", null);
        assertTrue(div.hasAttribute("a"));
        assertTrue(div.matches("[a]"));
    }

    @Test
    void checkDoctypeNameASCIILowerCase() {
        var doc = JFiveParse.parse("<!DOCTYPE ÀBc><div>");
        Assertions.assertEquals("Àbc", doc.getDoctype().getName());
    }

    @Test
    void checkNullDoctypeIsEmptyString() {
        var dt = new DocumentType(null, null, null);
        Assertions.assertEquals("", dt.getNodeName());
        Assertions.assertEquals("", dt.getName());
    }

    @Test
    void documentTypeNodeNameMustBeItsName() {
        var doc = JFiveParse.parse("<!DOCTYPE ÀBc><div>");
        Assertions.assertEquals("Àbc", doc.getDoctype().getNodeName());
    }

    // setting a doctype to null remove it from the document
    @Test
    void setDoctypeToNull() {
        var doc = JFiveParse.parse("<!DOCTYPE ÀBc><div>");
        var doctype = doc.getDoctype();
        Assertions.assertSame(doc, doctype.getParentNode());
        doc.setDoctype(null);
        Assertions.assertNull(doc.getDoctype());
        Assertions.assertNull(doctype.getParentNode());
    }

    @Test
    void checkNullInput() {
        var err = Assertions.assertThrows(NullPointerException.class, () -> Selector.parseSelector(null));
        Assertions.assertEquals("selector must not be null", err.getMessage());
        err = Assertions.assertThrows(NullPointerException.class, () -> Selector.parseSelector(null, null));
        Assertions.assertEquals("selector must not be null", err.getMessage());
        err = Assertions.assertThrows(NullPointerException.class, () -> Selector.parseSelector("a", null));
        Assertions.assertEquals("namespaceAlias must not be null", err.getMessage());
        err = Assertions.assertThrows(NullPointerException.class, () -> new Element("div").matches(null));
        Assertions.assertEquals("selector must not be null", err.getMessage());
        err = Assertions.assertThrows(NullPointerException.class, () -> new Element("div").setInnerHTML(null));
        Assertions.assertEquals("html must not be null", err.getMessage());
        err = Assertions.assertThrows(NullPointerException.class, () -> JFiveParse.parse((String) null));
        Assertions.assertEquals("input must not be null", err.getMessage());
        err = Assertions.assertThrows(NullPointerException.class, () -> JFiveParse.parse((Reader) null));
        Assertions.assertEquals("input must not be null", err.getMessage());
        err = Assertions.assertThrows(NullPointerException.class, () -> JFiveParse.parse("", null));
        Assertions.assertEquals("options must not be null", err.getMessage());


        err = Assertions.assertThrows(NullPointerException.class, () -> JFiveParse.parseFragment((String) null));
        Assertions.assertEquals("input must not be null", err.getMessage());
        err = Assertions.assertThrows(NullPointerException.class, () -> JFiveParse.parseFragment((Reader) null));
        Assertions.assertEquals("input must not be null", err.getMessage());
        err = Assertions.assertThrows(NullPointerException.class, () -> JFiveParse.parseFragment("", null));
        Assertions.assertEquals("options must not be null", err.getMessage());
    }


    @Test
    void cssSelectorShouldFailOnMissingSign() {
        assertThrows(ParserException.class, () -> Selector.parseSelector(":nth-child(2n 1)"));
        assertThrows(ParserException.class, () -> Selector.parseSelector(":nth-child(2n1)"));
        assertThrows(ParserException.class, () -> Selector.parseSelector(":nth-child(n 1)"));
    }

    @Test
    void cssNthOverflow() {
        var doc = JFiveParse.parse("<ul><li id=i1></li><li id=i2></li><li id=i3></li></ul>");

        assertEquals(List.of("i1"), ids(doc.getAllNodesMatching(Selector.parseSelector("li:nth-child(2147483647n+1)"))));
        assertEquals(List.of("i1"), ids(doc.getAllNodesMatching(Selector.parseSelector("li:nth-child(2147483648n+1)"))));

        var sb = new StringBuilder("<ul>");
        for (int i = 1; i <= 10; i++) {
            sb.append("<li id=i").append(i).append("></li>");
        }
        var list = sb.append("</ul>").toString();

        doc = JFiveParse.parse(list);

        assertEquals(List.of("i2"), ids(doc.getAllNodesMatching(Selector.parseSelector("li:nth-child(42949672965n+2)"))));
        assertEquals(List.of("i1", "i3", "i5", "i7", "i9"), ids(doc.getAllNodesMatching(Selector.parseSelector("li:nth-child(-2n+42949672965)"))));
    }

    private static List<String> ids(List<? extends Node> nodes) {
        return nodes.stream().map(n -> ((Element) n).getAttribute("id")).toList();
    }

    @Test
    void depthSelectorMax() {
        String deep = "div" + ":not(".repeat(10_000) + "div" + ")".repeat(10_000);
        var err = assertThrows(ParserException.class, () -> Selector.parseSelector(deep));
        assertEquals("Selector is nested too deeply, max 256, current 257", err.getMessage());
    }

    @Test
    void attributeNullValue() {
        var div = new Element("div");
        div.setAttributeNS(null, "x", null);

        assertTrue(div.hasAttribute("x"));
        assertEquals("null", div.getAttribute("x"));
        assertEquals("<div x=\"null\"></div>", div.getOuterHTML());

        var div2 = new Element("div");
        div2.setAttribute("x", null);
        assertEquals(div2.getAttribute("x"), div.getAttribute("x"));
    }

    @Test
    void cssEscapeErrors() {
        var doc = JFiveParse.parse("<div class=\"a$b\"></div><div class=\"a\\b\"></div>");
        assertEquals("a$b", query(doc, ".a\\$b").get(0).getAttribute("class"));
        assertEquals("a$b", query(doc, ".a\\24 b").get(0).getAttribute("class"));
        assertEquals("a\\b", query(doc, ".a\\5C b").get(0).getAttribute("class"));

        doc = JFiveParse.parse("<p id=false>not</p><p id=true>x\\42 y</p>");
        assertEquals(List.of("true"), ids(query(doc, "p:contains(x\\\\42 y)")));
    }

    static List<Element> query(Document doc, String query) {
        return doc.getAllNodesMatchingAsStream(Selector.parseSelector(query)).map(Element.class::cast).toList();
    }

    static List<Element> query(Document doc, String query, Map<String, String> alias) {
        return doc.getAllNodesMatchingAsStream(Selector.parseSelector(query, alias)).map(Element.class::cast).toList();
    }

    @Test
    void processingInstructionSerializationEmpty() {
        Element div = new Element("div");
        div.appendChild(new ProcessingInstruction("target", ""));
        // see https://github.com/web-platform-tests/wpt/blob/master/html/syntax/serializing-html-fragments/processing-instructions.html#L10
        assertEquals("<?target ?>", div.getInnerHTML());
    }

    @Test
    void cssCheckStartEndQuoteLogicInContains() {
        assertDoesNotThrow(() -> Selector.parseSelector("p:contains(\\\")"));
        assertDoesNotThrow(() -> Selector.parseSelector("p:contains()"));
        var doc = JFiveParse.parse("<p id=ab>a\"b</p><p id=c>c</p>");
        assertEquals(List.of("ab"), ids(query(doc, "p:contains(\\\")")));
    }

    @Test
    void cssAdditionalSelectorExtensions() {
        var doc = JFiveParse.parse("<div id=p>ABC</div><p id=aBc>aBc</p><div id=q></div>");
        assertEquals(List.of("aBc"), ids(doc.getAllNodesMatching(Selector.parseSelector("p:icontains(ABC)"))));
        assertEquals(List.of("p", "aBc"), ids(doc.getAllNodesMatching(Selector.parseSelector("[id!=q]"))));
    }

    @Test
    void checkEntities() {
        assertEquals("&\u0141acute;", JFiveParse.parse("<p>&\u0141acute;</p>").getBody().getFirstChild().getTextContent());
        assertEquals("a&\u013bb", JFiveParse.parse("<p>a&amp\u013bb</p>").getBody().getFirstChild().getTextContent());
        assertEquals("a&\u013bb", JFiveParse.parse("<a href=\"a&amp\u013bb\">x</a>").getBody().getFirstElementChild().getAttribute("href"));
    }

    @Test
    void adoptionAgencyAlgoChanges() {
        var doc = JFiveParse.parse("<b><span><p></b></p>x");
        Assertions.assertEquals("<b><span></span></b><p><b></b></p>x", doc.getBody().getInnerHTML());
        doc = JFiveParse.parse("<a><v><div></a></div><i>y");
        Assertions.assertEquals("<a><v></v></a><div><a></a></div><i>y</i>", doc.getBody().getInnerHTML());
    }

    @Test
    void checkAttrSelectNS() {
        var doc = JFiveParse.parse("<div id=d></div>");
        var d = doc.getElementById("d");
        d.setAttributeNS("urn:x", "x:class", "cls1 cls2");
        d.setAttributeNS("urn:x", "x:foo", "foo bar");
        d.setAttribute("class", "html");

        var alias = Map.of("x", "urn:x", "y", "urn:y");

        assertEquals(List.of("d"), ids(query(doc, "[x|class=\"cls1 cls2\"]", alias)));
        assertEquals(List.of("d"), ids(query(doc, "[x|class^=cls]", alias)));
        assertEquals(List.of("d"), ids(query(doc, "[x|foo~=foo]", alias)));
        assertEquals(List.of("d"), ids(query(doc, "[*|foo~=bar]", alias)));
        assertEquals(List.of("d"), ids(query(doc, "[class~=html]", alias)));

        assertEquals(List.of("d"), ids(query(doc, "[x|class~=cls1]", alias)));
        assertEquals(List.of("d"), ids(query(doc, "[*|class~=cls1]", alias)));
        assertEquals(List.of(), ids(query(doc, "[x|class~=html]", alias)));
        assertEquals(List.of(), ids(query(doc, "[y|class~=html]", alias)));
    }

    @Test
    void treeConstructorSvgScript() {
        // E-10
        var doc = JFiveParse.parse("<div><svg><script></desc><circle r=1></circle></svg></div>");
        assertEquals("<div><svg><script><circle r=\"1\"></circle></script></svg></div>", doc.getBody().getInnerHTML());
    }

    @Test
    void idW3CDom() {
        // F-10
        var doc = JFiveParse.parse("<body><i id=x>1</i><b id=x>2</b><u id=x>3</u></body>");
        assertEquals("i", doc.getElementById("x").getNodeName());
        assertNull(doc.getElementById(""));

        var w3doc = W3CDom.toW3CDocument(doc);
        assertEquals("i", w3doc.getElementById("x").getNodeName());
        assertNull(doc.getElementById(""));
    }

    @Test
    void doctypeNullCheck() {
        // F-08
        var built = new DocumentType("html", null, null);
        var parsed = JFiveParse.parse("<!DOCTYPE html>").getDoctype();

        assertEquals("", built.getPublicId());
        assertEquals("", built.getSystemId());
        assertEquals(JFiveParse.serialize(parsed), JFiveParse.serialize(built));
        assertTrue(built.isEqualNode(parsed));
        assertTrue(parsed.isEqualNode(built));
    }

    @Test
    void framesetFalseForNonEmptyTextRun() {
        // fix bug where, in an optimization, we forgot to set the framesetOkToFalse (we copied the data in bulk
        // without checking if there was some non isTabLfFfCrOrSpace chars...)
        // A-10

        // this trigger the bug (we have a 'x' inside the div)
        assertEquals("<html><head></head><body><div> x</div></body></html>",
                JFiveParse.serialize(JFiveParse.parse("<div> x</div><frameset></frameset>")));

        // this does not trigger the bug (we only have empty spaces inside the div)
        assertEquals("<html><head></head><frameset></frameset></html>",
                JFiveParse.serialize(JFiveParse.parse("<div> </div><frameset></frameset>")));
    }

    @Test
    void parseFragmentHead() {
        // A-07
        var res = assertDoesNotThrow(() -> JFiveParse.parseFragment(new Element("head"), "x", Option.EMPTY_OPTIONS));
        assertEquals("x", res.get(0).getTextContent());
        var document = JFiveParse.parse("<html><head></head><body></body></html>");
        assertDoesNotThrow(() -> document.getHead().setInnerHTML("x"));
        assertEquals("x", document.getHead().getInnerHTML());
    }

    @Test
    void parseFragmentHtml() {
        // A-08
        var doc = JFiveParse.parse("<div></div>");
        doc.getDocumentElement().setInnerHTML("<table></table>x");
        Assertions.assertEquals("<html><head></head><body><table></table>x</body></html>", doc.getDocumentElement().getOuterHTML());
    }

    @Test
    void processingInstructionNull() {
        // C-18
        ProcessingInstruction pi = new ProcessingInstruction(null, null);
        assertEquals("null", pi.getData());
        assertEquals("null", pi.getNodeName());
        assertEquals("<?null d?>", JFiveParse.serialize(new ProcessingInstruction(null, "d")));
    }

    @Test
    void acceptNullAsElementName() {
        // C-24
        var e = assertDoesNotThrow(() -> new Element(null));
        assertEquals("null", e.getNodeName());
    }

    // see https://developer.mozilla.org/en-US/docs/Web/API/Node/appendChild#exceptions
    @Test
    void checkAppendExceptions() {
        // C-14
        assertThrows(IllegalArgumentException.class, () -> new Text().appendChild(new Text()));
        assertThrows(IllegalArgumentException.class, () -> new Comment("test").appendChild(new Text()));
        assertThrows(IllegalArgumentException.class, () -> new DocumentType("test", "", "").appendChild(new Text()));
        assertThrows(IllegalArgumentException.class, () -> new Document().appendChild(new Text("x")));

        assertThrows(IllegalArgumentException.class, () -> new Element("div").appendChild(new Document()));
        assertThrows(IllegalArgumentException.class, () -> new Element("div").appendChild(new DocumentType("html", "", "")));
    }

    @Test
    void checkOriginalTagCaseEndTagIssue() {
        // D-07
        var doc = JFiveParse.parse("<div></br>x</div>");
        var br = doc.getElementsByTagName("br").get(0);
        assertEquals("br", br.getNodeName());
        String serialized = JFiveParse.serialize(doc.getBody(), Set.of(Option.PRINT_ORIGINAL_TAG_CASE));
        assertEquals("<body><div><br>x</div></body>", serialized);
        assertEquals(JFiveParse.serialize(doc.getBody()), JFiveParse.serialize(JFiveParse.parse(serialized).getBody()));
    }

    @Test
    void selectorMatchThroughDocument() {
        // B-14
        var doc = JFiveParse.parse(
                "<html class='a'><body class='a'><div class='a'><p id='p1'>x</p></div></body></html>");
        assertEquals(List.of(), ids(query(doc, ":not(.a) p")));
        assertEquals(List.of(), ids(query(doc, ":not(.a) > *")));
        assertEquals(List.of(), ids(query(doc, ":not(*) p")));
        assertEquals(List.of(), ids(query(doc, ":not(:has(p)) p")));
        assertEquals(List.of(), ids(query(doc, ":has(p) > html")));

        assertEquals(List.of("p1"), ids(query(doc, "p:not(.a)")));
        assertEquals(List.of(), ids(query(doc, "*:not(.a) p")));
    }

    @Test
    void selectorMatchDetached() {
        // B-24
        var detached = new Element("div");
        assertTrue(detached.matches(":first-child"));
        assertTrue(detached.matches(":last-child"));
        assertTrue(detached.matches(":only-child"));
        assertTrue(detached.matches(":first-of-type"));
        assertTrue(detached.matches(":last-of-type"));
        assertTrue(detached.matches(":only-of-type"));
        assertTrue(detached.matches(":nth-child(1)"));
        assertTrue(detached.matches(":nth-child(odd)"));
        assertTrue(detached.matches(":nth-child(n)"));
        assertTrue(detached.matches(":nth-child(-n+1)"));
        assertTrue(detached.matches(":nth-last-child(1)"));
        assertTrue(detached.matches(":nth-of-type(1)"));
        assertTrue(detached.matches(":nth-last-of-type(1)"));

        assertTrue(detached.matches(":is(:first-child)"));
        assertTrue(detached.matches(":where(:only-child)"));
        assertFalse(detached.matches(":not(:first-child)"));

        assertFalse(detached.matches(":nth-child(2)"));
        assertFalse(detached.matches(":nth-child(even)"));
        assertFalse(detached.matches(":nth-last-child(2)"));
        assertFalse(detached.matches(":nth-of-type(2)"));

        assertFalse(detached.matches(":root"));

        var document = JFiveParse.parse("<div></div><p>a</p>");
        var div = document.getBody().getFirstElementChild();
        var p = div.getNextElementSibling();
        assertTrue(div.matches(":first-child"));
        assertFalse(div.matches(":last-child"));
        assertFalse(div.matches(":only-child"));
        assertTrue(p.matches(":last-child"));
        assertFalse(p.matches(":first-child"));
    }

    @Test
    void originalTagCaseHTML() {
        // D-16
        var doc = JFiveParse.parse("<HTML><HEAD></HEAD><BODY>x</BODY></HTML>");
        assertEquals("<html><head></head><body>x</body></html>", HtmlSerializer.serialize(doc));
        assertEquals("<HTML><HEAD></HEAD><BODY>x</BODY></HTML>", HtmlSerializer.serialize(doc, Set.of(Option.PRINT_ORIGINAL_TAG_CASE)));
    }

    @Test
    void childNodesCollectionShouldBeAView() {
        // C-15
        var div = new Element("div");
        List<Node> view = div.getChildNodes();
        div.appendChild(new Text("t"));
        div.appendChild(new Comment("c"));
        assertEquals(2, div.getChildCount());
        assertEquals(2, view.size());
    }

    @Test
    void checkParseFragmentParams() {
        // E-05
        var e = assertThrows(NullPointerException.class, () -> JFiveParse.parseFragment(null, "test",  Option.EMPTY_OPTIONS));
        assertEquals("element must not be null", e.getMessage());
    }

    @Test
    void cssParserCommentValidation() {
        // B-25
        var doc = JFiveParse.parse("<div id=a><p id=b><span id=c>t</span></p></div><ul id=u><li id=l1>1</li><li id=l2>2</li></ul>");
        assertEquals(List.of("b"), ids(query(doc, "div > /* child */ p")));
        assertEquals(List.of("b"), ids(query(doc, "div >/**/ p")));
        assertEquals(List.of("b"), ids(query(doc, "div /* c */ > /* c */ p")));
        assertEquals(List.of("b"), ids(query(doc, "div >  /* c */  p")));
        assertEquals(List.of("l2"), ids(query(doc, "li /* c */ + /* c */ li")));
        assertEquals(List.of("l2"), ids(query(doc, "li ~ /* c */ li")));

        assertEquals(query(doc, ":is(div > p)"), query(doc, ":is(div > /* c */ p)"));
        assertEquals(query(doc, ":not(div > p)"), query(doc, ":not(div > /* c */ p)"));
        assertEquals(query(doc, ":has(> p)"), query(doc, ":has(> /* c */ p)"));

        var b = doc.getElementById("b");
        assertTrue(b.matches("div > /* c */ p"));
    }

    @Test
    void cssParserFinalUnclosedCommentIsAcceptable() {
        // B-30
        var doc = JFiveParse.parse("<div id=d1><p id=p1 a=1>t</p></div><span id=s1>u</span>");

        assertEquals(List.of("d1"), ids(query(doc, "div/*")));
        assertEquals(List.of("d1"), ids(query(doc, "div /*")));
        assertEquals(List.of("d1"), ids(query(doc, "div/* a long comment")));
        assertEquals(List.of("p1"), ids(query(doc, "p[a]/*")));
        assertEquals(List.of("p1"), ids(query(doc, "p[a]/* more")));
        assertEquals(List.of("d1"), ids(query(doc, "div/**/")));
        assertEquals(List.of("p1"), ids(query(doc, "div/**/ p[a]/*")));


        assertThrows(ParserException.class, () -> Selector.parseSelector("/*"));
        assertThrows(ParserException.class, () -> Selector.parseSelector(""));
    }

    @Test
    void dontLaunchExceptionOnNullParentForInsertAdjacentBeforeBeginAfterEnd() {
        // C-26
        var detached = new Element("div");

        assertNull(detached.insertAdjacentElement("beforebegin", new Element("span")));
        assertNull(detached.insertAdjacentElement("afterend", new Element("span")));
        detached.insertAdjacentText("beforebegin", "x");
        detached.insertAdjacentText("afterend", "x");
        detached.insertAdjacentHTML("beforebegin", "<b>x</b>");
        detached.insertAdjacentHTML("afterend", "<b>x</b>");

        assertEquals(0, detached.getChildCount());
        assertEquals("", detached.getInnerHTML());
    }

    @Test
    void escapedAsteriskVsUniversal() {
        // B-27
        var doc = JFiveParse.parse("<html><head><title>t</title></head><body><div id=d1>a</div><p id=p1 class=x>b</p><span id=s1>c</span></body></html>");
        int elementCount = query(doc, "*").size();
        assertEquals(7, elementCount);

        assertEquals(0, query(doc, "\\2a").size());
        assertEquals(0, query(doc, "\\00002a").size());
        assertEquals(0, query(doc, "\\2A").size());
        assertEquals(0, query(doc, "div \\2a").size());
        assertEquals(0, query(doc, "\\2a.x").size());
        assertEquals(0, query(doc, ":is(\\2a)").size());
        assertEquals(elementCount, query(doc, ":not(\\2a)").size());
        assertEquals(0, query(doc, "\\2a|\\2a").size());


        assertEquals(elementCount, query(doc, "*").size());
        assertEquals(0, query(doc, ":not(*)").size());
        assertEquals(elementCount - 1, query(doc, "*|* > *").size());
    }

    // https://www.w3.org/TR/css-syntax-3/#consume-escaped-code-point
    @Test
    void cssMustMatchWithReplacementForNumericEscapeOutsideUnicode() {
        // B-22
        String replacement = "\ufffd";
        var doc = JFiveParse.parse("<div id='" + replacement + "'>a</div><p id=x>b</p><table a='" + replacement + "' id=t></table>");
        var found = doc.getElementById(replacement);

        assertEquals(List.of(found), query(doc, "#\\0"));
        assertEquals(List.of(found), query(doc, "#\\D800"));
        assertEquals(List.of(found), query(doc, "#\\110000"));
        assertEquals(List.of(found), query(doc, "#\\FFFFFF"));

        assertEquals(List.of(doc.getElementById("t")), query(doc, "[a=\\110000]"));
        assertEquals(List.of(found, doc.getElementById("x")), query(doc, "#\\110000, #x"));
    }


    @Test
    void resetAttributeQuoteTypeOnSetValue() {
        // A-01
        var div = JFiveParse.parse("<body><div title=hello></div></body>").getElementsByTagName("div").get(0);
        div.setAttribute("title", "hello world");
        // even if original -> set reset to double quote, this avoid serialization bugs
        assertEquals("<div title=\"hello world\"></div>", JFiveParse.serialize(div, Set.of(Option.PRINT_ORIGINAL_ATTRIBUTE_QUOTE)));
    }

    @Test
    void cssIdentifierNonAsciiCodePoint() {
        // B-21
        var nbsp = "\u00a0";
        var copyright = "\u00a9";
        var emoji = new String(Character.toChars(0x1F600));
        var doc = JFiveParse.parse(
                "<div id=e1 class=\"c" + copyright + "d\">a</div>" +
                        "<div id=\"n" + nbsp + "x\">b</div>" +
                        "<div id=\"s" + emoji + "t\" class=\"u" + emoji + "v\">c</div>" +
                        "<div id=\"" + copyright + "\">d</div>" +
                        "<div id=e5 a" + copyright + "b=\"v\">e</div>"
        );
        assertEquals(List.of("n\u00a0x"), ids(query(doc, "#n\\A0 x")));
        assertEquals(List.of("n\u00a0x"), ids(query(doc, "#n" + nbsp + "x")));
        assertEquals(List.of("e1"), ids(query(doc, ".c" + copyright + "d")));
        assertEquals(List.of(copyright), ids(query(doc, "#" + copyright)));
        assertEquals(List.of("s" + emoji + "t"), ids(query(doc, "#s" + emoji + "t")));
        assertEquals(List.of("s" + emoji + "t"), ids(query(doc, ".u" + emoji + "v")));
        assertEquals(List.of("s" + emoji + "t"), ids(query(doc, "#s\\1F600t")));
        assertEquals(List.of("e5"), ids(query(doc, "[a" + copyright + "b]")));
    }

    @Test
    void checkToString() {
        // F-11 coherent to string for each node types...
        Document doc = JFiveParse.parse("<!DOCTYPE html><!--c--><html><head><?test a ?></head><body><p>x</p></body></html>");
        List<String> names = new ArrayList<>();
        doc.traverseWithCurrentNode(node -> names.add(node.toString()));
        assertEquals(List.of("#document", "#document-type", "#comment", "html", "head", "#processing-instruction", "body", "p", "#text"), names);
    }

    private static List<String> w3cIds(org.w3c.dom.Document doc, String query, Map<String, String> ns) {
        return W3CDom.getAllNodesMatching(doc, W3CDom.W3CDomSelector.parseSelector(query, ns))
                .map(n -> n.getAttributes().getNamedItem("id").getNodeValue())
                .toList();
    }

    @Test
    void checkW3CDomNamespaceCSSSelector() throws ParserConfigurationException, IOException, SAXException {
        // B-15
        var factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        var doc = factory.newDocumentBuilder().parse(new InputSource(new StringReader("""
            <root xmlns:s="http://www.w3.org/2000/svg" xmlns:h="http://www.w3.org/1999/xhtml" id="root">
              <s:svg id="svg1"><s:circle id="c1"/><s:textPath id="tp"/></s:svg>
              <h:div id="d1"><h:p id="p1">x</h:p><h:p id="p2">y</h:p></h:div>
              <plain id="pl1"/>
            </root>
            """)));
        var namespaceAlias = Map.of("svg", Node.NAMESPACE_SVG, "xhtml", Node.NAMESPACE_HTML);

        assertEquals(List.of("c1"), w3cIds(doc, "svg|circle", namespaceAlias));
        assertEquals(List.of("svg1"), w3cIds(doc, "svg|svg", namespaceAlias));
        assertEquals(List.of("d1"), w3cIds(doc, "xhtml|div", namespaceAlias));
        assertEquals(List.of("p1", "p2"), w3cIds(doc, "xhtml|div > xhtml|p", namespaceAlias));
        assertEquals(List.of("p2"), w3cIds(doc, "xhtml|p:nth-of-type(2)", namespaceAlias));
        assertEquals(List.of("c1"), w3cIds(doc, "*|circle", namespaceAlias));
        assertEquals(List.of("p1", "p2"), w3cIds(doc, "*|p", namespaceAlias));
        assertEquals(List.of("c1"), w3cIds(doc, "*|circle:first-child", namespaceAlias));
        assertEquals(List.of("root"), w3cIds(doc, "root", namespaceAlias));
        assertNull(doc.getDocumentElement().getNamespaceURI());
        assertEquals(List.of("p1"), w3cIds(doc, "[id=p1]", namespaceAlias));
    }

    @Test
    void checkAppendChildNoParent() {
        // C-05 ~> should launch exception
        var p = new Element("div");
        p.appendChild(new Element("span"));
        var o = new Element("b");
        assertThrows(IllegalArgumentException.class, () -> p.replaceChild(new Element("i"), o));
    }

    @Test
    void caseInsensitiveAttributeNameInHtml() {
        // B-17
        // checked against chrome :3

        var doc = JFiveParse.parse("""
                <svg id=s1 viewBox='0 0 1 1'>
                    <circle id=c1></circle>
                    <animate id=an1 attributeName='x' repeatCount='2'></animate>
                    <a id=a1 xlink:href='http://example.com'></a>
                </svg>
                <math id=m1>
                    <mi id=mi1>x</mi>
                    </math>
                <div id=h1 data-x='v'></div>
                """);
        assertEquals(List.of("s1"), ids(query(doc, "[viewbox]")));
        assertEquals(List.of("s1"), ids(query(doc, "[VIEWBOX]")));
        assertEquals(List.of("s1"), ids(query(doc, "[viewBox]")));
        assertEquals(List.of("an1"), ids(query(doc, "[attributename]")));
        assertEquals(List.of("s1"), ids(query(doc, "[*|viewbox]")));
        assertEquals(List.of("s1"), ids(query(doc, "[viewbox='0 0 1 1']")));
        assertEquals(List.of("s1"), ids(query(doc, "svg[viewbox]")));

        assertEquals(List.of("h1"), ids(query(doc, "[DATA-X]")));
        assertEquals(List.of("h1"), ids(query(doc, "[data-x]")));
        assertEquals(List.of(), ids(query(doc, "[viewbox='0 0 1 2']")));
        assertEquals(List.of(), ids(query(doc, "[missing]")));

        assertEquals(List.of(), ids(query(doc, "[href]")));
        assertEquals(List.of(), ids(query(doc, "[HREF]")));
        assertEquals(List.of("a1"), ids(query(doc, "[xlink|href]", Map.of("xlink", Node.NAMESPACE_XLINK))));
    }


    @Test
    void checkSerializationForGtLtInAttribute() {
        // D-09
        // now < > are always converted to the entity form by default in attribute

        assertEquals("<a b=\"&lt;&gt;\"></a>",
                JFiveParse.parse("<span id=\"test\"><a b=\"<>\"></a></span>").getElementById("test").getInnerHTML());
        assertEquals("<a b=\"&lt;\"></a>",
                JFiveParse.parse("<span><a b=\"<\"></a></span>")
                        .getElementsByTagName("span").get(0).getInnerHTML());
        assertEquals("<a b=\"&gt;\"></a>", JFiveParse.parse("<span><a b=\">\"></a></span>")
                .getElementsByTagName("span").get(0).getInnerHTML());
        var div = new Element("div");
        div.setAttribute("data-content", "<u>hello</u>");
        assertEquals("<div data-content=\"&lt;u&gt;hello&lt;/u&gt;\"></div>", JFiveParse.serialize(div));
    }

    @Test
    void checkSerializationOfKnownNamespace() {
        // D-10
        // known namespace must use xml: / xmlns / xlink:
        var xmlNoPrefix = new Element("svg", Node.NAMESPACE_SVG);
        xmlNoPrefix.setAttributeNS(Node.NAMESPACE_XML, "lang", "en");

        var xmlForeignPrefix = new Element("svg", Node.NAMESPACE_SVG);
        xmlForeignPrefix.setAttributeNS(Node.NAMESPACE_XML, "abc:foo", "test");

        var xlinkNoPrefix = new Element("svg", Node.NAMESPACE_SVG);
        xlinkNoPrefix.setAttributeNS(Node.NAMESPACE_XLINK, "href", "#a");

        var xmlnsWithPrefix = new Element("svg", Node.NAMESPACE_SVG);
        xmlnsWithPrefix.setAttributeNS(Node.NAMESPACE_XMLNS, "xmlns:p", "urn:x");

        var xlinkSerialized = JFiveParse.serialize(xlinkNoPrefix);
        var reparsed = JFiveParse.parse(xlinkSerialized).getElementsByTagName("svg").get(0);

        assertEquals("<svg xml:lang=\"en\"></svg>", JFiveParse.serialize(xmlNoPrefix));
        assertEquals("<svg xml:foo=\"test\"></svg>", JFiveParse.serialize(xmlForeignPrefix));
        assertEquals("<svg xlink:href=\"#a\"></svg>", xlinkSerialized);
        assertEquals("<svg xmlns:p=\"urn:x\"></svg>", JFiveParse.serialize(xmlnsWithPrefix));
        assertEquals("#a", reparsed.getAttributeNS(Node.NAMESPACE_XLINK, "href"));
    }

    @Test
    void checkSetBodyToNull() {
        // F-09
        var doc = JFiveParse.parse("<!DOCTYPE html><html><head></head><body><p>x</p></body></html>");
        doc.setBody(null);

        // so it's coherent with setDoctype, setting null -> remove it
        assertNull(doc.getBody());
        assertEquals("<!DOCTYPE html><html><head></head></html>", JFiveParse.serialize(doc));
    }

    @Test
    void checkXmlnsAttributeW3CDomConversion() {
        // F-07
        var source = JFiveParse.parse(
                "<html xmlns='http://www.w3.org/1999/xhtml'><body><p>x</p></body></html>");
        assertEquals(Node.NAMESPACE_HTML, source.getDocumentElement().getAttributeNS(null, "xmlns"));
        assertEquals(1, source.getAllNodesMatching(Selector.parseSelector("[xmlns]")).size());

        var converted = W3CDom.toW3CDocument(source);
        assertEquals(Node.NAMESPACE_HTML, converted.getDocumentElement().getAttributeNS(null, "xmlns"));
        assertEquals(1, W3CDom.getAllNodesMatching(converted, W3CDom.W3CDomSelector.parseSelector("[xmlns]")).count());
    }

    @Test
    void parseFragmentShouldNotReferenceParentNode() {
        // A-02
        var fragment = JFiveParse.parseFragment("<p>a</p><b>b</b>");
        assertEquals(2, fragment.size());
        for (var n : fragment) {
            assertNull(n.getParentNode());
        }

        fragment = JFiveParse.parseFragment(new Element("td"), "<b>x</b>", Option.EMPTY_OPTIONS);
        assertEquals(1, fragment.size());
        assertNull(fragment.get(0).getParentNode());
    }

    @Test
    void checkSetIdNSIssue() {
        // C-27
        var doc = JFiveParse.parse("<html><body><div></div></body></html>");
        var div = doc.getBody().getFirstElementChild();
        div.setAttributeNS("urn:x", "id", "ns");
        div.setId("real");

        assertEquals("ns", div.getAttributeNS("urn:x", "id"));
        assertEquals("real", div.getAttributeNS(null, "id"));
        assertSame(div, doc.getElementById("real"));

        assertEquals("<div id=\"ns\" id=\"real\"></div>", div.getOuterHTML());
    }

    @Test
    void checkGetIdNSIssue() {
        // C-28
        var doc = JFiveParse.parse("<html><body><div></div></body></html>");
        var div = doc.getBody().getFirstElementChild();
        div.setAttributeNS("urn:x", "id", "ns");

        assertNull(div.getId());
        assertEquals("ns", div.getAttribute("id"));
        assertNull(doc.getElementById("ns"));

        div.setAttributeNS(null, "id", "real");

        assertEquals("real", div.getId());
        assertSame(div, doc.getElementById("real"));
        assertEquals("ns", div.getAttributeNS("urn:x", "id"));
        assertEquals("ns", div.getAttribute("id"));
    }

    @Test
    void cssSelectorMalformedDotDot() {
        // B-34
        var doc = JFiveParse.parse("<body><div class='x'><p>x</p></div></body>");
        assertThrows(ParserException.class, () -> Selector.parseSelector("div..x"));
        assertThrows(ParserException.class, () -> doc.getAllNodesMatching(Selector.parseSelector("div..x")));
        assertThrows(ParserException.class, () -> doc.getElementsByTagName("*").get(0).matches("div..x"));
    }

    @Test
    void cssSelectorSpaceAndEqualInvalid() {
        // B-35
        // identifier cannot start with a space -> refine the regex.
        assertThrows(ParserException.class, () -> Selector.parseSelector("div| p"));
        assertThrows(ParserException.class, () -> Selector.parseSelector("| p"));
        assertThrows(ParserException.class, () -> Selector.parseSelector("div | p"));
        assertThrows(ParserException.class, () -> Selector.parseSelector("[a| b]"));
        assertThrows(ParserException.class, () -> Selector.parseSelector("[| a]"));
        assertEquals(1, JFiveParse.parse("<svg><rect id='r'/></svg>").getAllNodesMatching(
                Selector.parseSelector("s|rect", java.util.Map.of("s", Node.NAMESPACE_SVG))).size());
        var noNsP = new Element("p", null);
        var holder = new Element("div", null);
        holder.appendChild(noNsP);
        assertEquals(1, holder.getAllNodesMatching(Selector.parseSelector("|p")).size());
        assertEquals(1, holder.getAllNodesMatching(Selector.parseSelector("div |p")).size());
    }


    @Test
    void removeChildOnNonChild() {
        // C-30
        var doc = JFiveParse.parse("<p>a</p><div></div>");
        assertThrows(IllegalArgumentException.class, () -> doc.removeChild(new Element("p")));
        assertThrows(IllegalArgumentException.class, () -> doc.getElementsByTagName("p").get(0).removeChild(new Element("p")));
        assertThrows(IllegalArgumentException.class, () -> doc.getElementsByTagName("div").get(0).removeChild(new Element("p")));
    }

    @Test
    void cssParsingOrder() {
        // B-40
        // type / universal selector can only be the first rule
        assertThrows(ParserException.class, () -> Selector.parseSelector("[data-x]div"));
        assertThrows(ParserException.class, () -> Selector.parseSelector("[data-x]*"));
        assertThrows(ParserException.class, () -> Selector.parseSelector(".a*"));
        assertThrows(ParserException.class, () -> Selector.parseSelector("div.a*"));
        assertThrows(ParserException.class, () -> Selector.parseSelector(":first-child*"));
    }

    @Test
    void classListNS() {
        // C-21
        var div = new Element("div");
        div.setAttributeNS("urn:x", "class", "a b");

        var sizeBefore = div.getClassList().size();
        var classNameBefore = div.getClassName();
        var containsBefore = div.getClassList().contains("a");
        var selectorBefore = div.matches("[class~=a]");
        div.getClassList().add("c");

        assertEquals(0, sizeBefore);
        assertFalse(containsBefore);

        assertFalse(selectorBefore);
        assertEquals("", classNameBefore);
        assertEquals("a b", div.getAttributeNS("urn:x", "class"));
        assertEquals("c", div.getAttributeNS(null, "class"));
        assertEquals("a b", div.getAttribute("class"));
        assertEquals(1, div.getClassList().size());
        assertEquals("c", div.getClassName());
    }

    @Test
    void cssSelectorNamespace() {
        // B-37
        // to test with chrome, as it does not support namespaced css selector
        // we need to do a css file like:
        /*
        <html>
        <head>
        <style>
        @namespace xlink "http://www.w3.org/1999/xlink";
        [xlink|HREF] {
         stroke: red;
         stroke-width: 2;
        }
        </style>
        </head>
        <body>
            <svg id="s1" style="height:200px; width:200px;border:1px solid blue">
                <a id="a1" xlink:href="u" xml:lang="en"><circle cx="150" cy="100" r="10" fill="green"></circle></a>
            </svg>
        </body>
        </html>
        */
        // the a element is correctly targed even if href is uppercase

        var doc = JFiveParse.parse("""
            <svg id="s1">
              <a id="a1" xlink:href="u" xml:lang="en"></a>
              <animate id="an1" attributeName="x"></animate>
            </svg>
            """);
        var alias = Map.of("xlink", Node.NAMESPACE_XLINK, "xml", Node.NAMESPACE_XML);
        assertEquals(List.of("a1"), ids(query(doc, "[xlink|href]", alias)));
        assertEquals(List.of("a1"), ids(query(doc, "[*|HREF]", alias)));
        assertEquals(List.of("an1"), ids(query(doc, "[ATTRIBUTENAME]", alias)));

        assertEquals(List.of("a1"), ids(query(doc, "[xlink|HREF]", alias)));
        assertEquals(List.of("a1"), ids(query(doc, "[xml|LANG]", alias)));
    }

    @Test
    void w3cDomKnownNamespaceCheck() {
        // F-16 , for known namespace (xlink, xml, xmls) we don't allow to override with xmlns:*
        //        or else the conversion from jfiveparse to w3cdom is lossy
        var doc = JFiveParse.parse("<svg xmlns:xlink='urn:other'><a id='a1' xlink:href='u'></a></svg>");
        var source = doc.getElementById("a1");
        assertEquals(Node.NAMESPACE_XLINK, source.getAttributeNode("xlink:href").getNamespace());

        var w3c = W3CDom.toW3CDocument(doc);
        var converted = w3c.getElementById("a1");
        // vvv fail there without disabling override vvv
        assertEquals(Node.NAMESPACE_XLINK, converted.getAttributeNode("xlink:href").getNamespaceURI());
        assertEquals("u", converted.getAttributeNS(Node.NAMESPACE_XLINK, "href"));
        assertEquals("", converted.getAttributeNS("urn:other", "href"));
    }

    @Test
    void w3cDomLocalNameCheck() {
        // F-14
        var source = new Document();
        var html = new Element("html", Node.NAMESPACE_HTML);
        var body = new Element("body", Node.NAMESPACE_HTML);
        body.setAttribute("class", "a b");
        body.setAttribute("data-x", "1");
        html.appendChild(body);
        source.appendChild(html);

        var w3c = W3CDom.toW3CDocument(source);
        var convertedBody = (org.w3c.dom.Element) w3c.getDocumentElement().getFirstChild();

        var classAttribute = (Attr) convertedBody.getAttributes().getNamedItem("class");
        assertEquals("class", classAttribute.getLocalName());
        assertNull(classAttribute.getPrefix());
        assertNull(classAttribute.getNamespaceURI());
        assertEquals("a b", classAttribute.getValue());
        assertEquals("a b", convertedBody.getAttributeNS(null, "class"));

        var dataAttribute = (Attr) convertedBody.getAttributes().getNamedItem("data-x");
        assertEquals("data-x", dataAttribute.getLocalName());
        assertEquals("1", dataAttribute.getValue());

        var parsed = W3CDom.toW3CDocument(JFiveParse.parse("<body><p id=p1 class=c>t</p>"));
        var p = (org.w3c.dom.Element) parsed.getElementsByTagName("p").item(0);
        assertEquals("class", p.getAttributes().getNamedItem("class").getLocalName());
        assertEquals("id", p.getAttributes().getNamedItem("id").getLocalName());
        assertEquals("p1", p.getAttribute("id"));
    }

    //
    @Test
    void w3cDomPreserveKnownNamespace() {
        // F-15
        var source = "<svg xmlns='" + Node.NAMESPACE_SVG + "' xmlns:xlink='" + Node.NAMESPACE_XLINK + "'>" +
                "<use xlink:href='#a'/></svg>";

        var doc = JFiveParse.parse(source);

        var docSvg = doc.getElementsByTagName("svg").get(0);
        var xlinkAttr = docSvg.getAttributeNodeNS(Node.NAMESPACE_XMLNS, "xlink");
        assertEquals(Node.NAMESPACE_XMLNS, xlinkAttr.getNamespace());
        assertEquals("xmlns", xlinkAttr.getPrefix());
        assertEquals("xlink", xlinkAttr.getLocalName());

        var w3cDoc = W3CDom.toW3CDocument(doc);

        var svg = (org.w3c.dom.Element) w3cDoc
                .getElementsByTagName("svg").item(0);

        var w3XmlnsAttr = svg.getAttributeNodeNS(Node.NAMESPACE_XMLNS, "xmlns");
        assertNotNull(w3XmlnsAttr);
        assertEquals("xmlns", w3XmlnsAttr.getName());
        assertEquals(Node.NAMESPACE_SVG, w3XmlnsAttr.getValue());

        var w3XlinkAttr = svg.getAttributeNodeNS(Node.NAMESPACE_XMLNS, "xlink");
        assertNotNull(w3XlinkAttr);
        assertEquals("xmlns:xlink", w3XlinkAttr.getName());
        assertEquals("xmlns", w3XlinkAttr.getPrefix());
        assertEquals("xlink", w3XlinkAttr.getLocalName());
        assertEquals(Node.NAMESPACE_XLINK, w3XlinkAttr.getValue());
        assertEquals(Node.NAMESPACE_XMLNS, w3XlinkAttr.getNamespaceURI());

        //
        var use = (org.w3c.dom.Element) w3cDoc.getElementsByTagName("use").item(0);
        assertEquals(Node.NAMESPACE_XLINK, use.lookupNamespaceURI("xlink"));
        assertEquals("#a", use.getAttributeNS(Node.NAMESPACE_XLINK, "href"));
    }

    @Test
    void w3cDomConversionXmlns() {
        // F-06
        //
        var doc = JFiveParse.parse("<html xmlns:o><body><o:bla>x</o:bla></body></html>");
        assertEquals(Node.NAMESPACE_HTML, doc.getElementsByTagName("o:bla").get(0).getNamespaceURI());

        // when converting to w3c dom, should have the same namespace, currently xlmns:o being an empty attr, override it

        var converted = W3CDom.toW3CDocument(doc);
        var element = converted.getElementsByTagName("o:bla").item(0);
        assertEquals(Node.NAMESPACE_HTML, element.getNamespaceURI());
        assertEquals(1, converted.getElementsByTagNameNS(Node.NAMESPACE_HTML, "bla").getLength());
    }

    @Test
    void disallowEmptySelector() {
        // B-19
        Assertions.assertThrows(IllegalStateException.class, () -> Selector.select().toMatcher());
    }

    @Test
    void w3cDomConversionSameNamespaceMultipleName() {
        // F-05, updated for F-11: the HTML parser does not resolve attribute namespaces
        // from xmlns declarations, so a:foo, b:foo and c:foo all keep a null namespace
        // and coexist as plain attributes on the W3C tree (Chrome parity).
        var doc = JFiveParse.parse(
                "<html xmlns:a='urn:x' xmlns:b='urn:x' xmlns:c='urn:x'><body><div a:foo=1 b:foo=2 c:foo=3>t</div></body></html>");
        var div = doc.getElementsByTagName("div").get(0);
        assertEquals(3, attributeCount(div.getAttributes()));

        var converted = W3CDom.toW3CDocument(doc);
        var attributes = converted.getElementsByTagName("div").item(0).getAttributes();
        assertEquals(3, attributes.getLength());
        assertEquals("1", attributes.getNamedItem("a:foo").getNodeValue());
        assertNull(attributes.getNamedItem("a:foo").getLocalName());
        assertNull(attributes.getNamedItem("a:foo").getNamespaceURI());
        assertEquals("2", attributes.getNamedItem("b:foo").getNodeValue());
        assertNull(attributes.getNamedItem("b:foo").getLocalName());
        assertEquals("3", attributes.getNamedItem("c:foo").getNodeValue());
        assertNull(attributes.getNamedItem("c:foo").getLocalName());
    }

    @Test
    void checkSerializeQuirkFlag() {
        var html = "<p><table><tr><td>x";
        var expected = "<!DOCTYPE html><html><head></head><body><p><table><tbody><tr><td>x</td></tr></tbody></table></p></body></html>";

        // non quirks mode
        assertEquals("<!DOCTYPE html><html><head></head><body><p></p><table><tbody><tr><td>x</td></tr></tbody></table></body></html>",
                JFiveParse.serialize(JFiveParse.parse("<!DOCTYPE html>" + html)));

        // quirks mode docs
        assertEquals(expected, JFiveParse.serialize(JFiveParse.parse("<!DOCTYPE html PUBLIC>" + html)));
        assertEquals(expected, JFiveParse.serialize(JFiveParse.parse("<!DOCTYPE html SYSTEM>" + html)));
        assertEquals("<!DOCTYPE html PUBLIC \"x\">" + expected.substring("<!DOCTYPE html>".length()),
                JFiveParse.serialize(JFiveParse.parse("<!DOCTYPE html PUBLIC \"x>" + html)));
        assertEquals("<!DOCTYPE html PUBLIC \"-//W3C//DTD HTML 4.01 Transitional//EN\">"
                        + expected.substring("<!DOCTYPE html>".length()),
                JFiveParse.serialize(JFiveParse.parse(
                        "<!DOCTYPE html PUBLIC \"-//W3C//DTD HTML 4.01 Transitional//EN\">" + html)));

    }

    @Test
    void ensureDocumentOneRootElemAndDoctype() {
        // C-29

        // root elem
        var doc = JFiveParse.parse("<html><body><p>x</p></body></html>");
        var extra = new Element("div");
        assertThrows(IllegalArgumentException.class, () -> doc.appendChild(extra));
        assertNull(extra.getParentNode());
        assertEquals(1, doc.getAllNodesMatching(Selector.parseSelector(":root")).size());
        assertEquals(1, doc.getChildCount());

        // doctype
        var doc2 = new Document();
        var first = new DocumentType("html", "", "");
        assertDoesNotThrow(() -> doc2.appendChild(first));
        var second = new DocumentType("x", "", "");

        assertThrows(IllegalArgumentException.class, () -> doc2.appendChild(second));
        assertThrows(IllegalArgumentException.class, () -> doc2.insertChildren(0, second));
        assertSame(first, doc2.getDoctype());
        assertNull(second.getParentNode());

        // replace still work
        var html = doc.getDocumentElement();
        doc.appendChild(html);
        var replacement = new Element("html");
        doc.replaceChild(replacement, html);
        assertSame(replacement, doc.getDocumentElement());
        assertEquals(1, doc.getAllNodesMatching(Selector.parseSelector(":root")).size());
    }

    @Test
    void checkDoctypeInsertionPosition() {
        // C-33
        var doc = new Document();
        var html = new Element("html");
        assertDoesNotThrow(() -> doc.appendChild(html));

        var misplaced = new DocumentType("html", null, null);
        assertThrows(IllegalArgumentException.class, () -> doc.insertChildren(1, misplaced));
        assertThrows(IllegalArgumentException.class, () -> doc.appendChild(misplaced));
        assertNull(misplaced.getParentNode());
        assertEquals(1, doc.getChildCount());

        // this works, document without doctype -> at the first position
        var doc2 = new Document();
        doc2.appendChild(new Element("html"));
        var ok = new DocumentType("html", null, null);
        assertDoesNotThrow(() -> doc2.insertChildren(0, ok));
        assertEquals(2, doc2.getChildCount());

        // replace work as expected
        var parsed = JFiveParse.parse("<!DOCTYPE html><html></html>");
        assertDoesNotThrow(() -> parsed.setDoctype(new DocumentType("xhtml", null, null)));
        assertEquals("xhtml", parsed.getDoctype().getName());
    }

    @Test
    void checkLazyStream() {
        // B-18
        var doc = JFiveParse.parse("<body><p id=p1>1</p><div><p id=p2>2</p></div></body>");
        int[] visited = {0};
        NodeMatcher<Node> counting = new NodeMatcher<>((node, base) -> {
            visited[0]++;
            return node instanceof Element e && "p".equals(e.getNodeName());
        });
        var stream = doc.getAllNodesMatchingAsStream(counting);

        // we expect the stream to be lazy
        assertEquals(0, visited[0]);

        // only when invoking terminal operation we expect to get the data...
        assertEquals(List.of("p1", "p2"), ids(stream.toList()));
        assertEquals(8, visited[0]);


        // short circuit triggered by findFirst
        int[] shortCircuited = {0};
        NodeMatcher<Node> counting2 = new NodeMatcher<>((node, base) -> {
            shortCircuited[0]++;
            return node instanceof Element e && "p".equals(e.getNodeName());
        });
        var first = (Element) doc.getAllNodesMatchingAsStream(counting2).findFirst().orElseThrow();
        assertEquals("p1", first.getId());
        assertEquals(4, shortCircuited[0]);
        assertTrue(shortCircuited[0] < visited[0]);
    }

    @Test
    void checkOptionInterpretSelfClosingAnythingElse() {
        // E-13

        // known tag
        assertEquals(
                "<span>after</span>",
                JFiveParse.parse("<span/>after", Set.of()).getBody().getInnerHTML()
        );

        var option = Set.of(Option.INTERPRET_SELF_CLOSING_ANYTHING_ELSE);
        // known tag with option
        assertEquals(
                "<span>after</span>",
                JFiveParse.parse("<span/>after", option).getBody().getInnerHTML()
        );

        // known tag
        assertEquals("<em>after</em>", JFiveParse.parse("<em/>after", option).getBody().getInnerHTML());
        assertEquals("<span>after</span>", JFiveParse.parse("<span/>after", option).getBody().getInnerHTML());


        // custom tag:
        assertEquals("<custom-el></custom-el>after", JFiveParse.parse("<custom-el/>after", option).getBody().getInnerHTML());
        assertEquals("<sj-test></sj-test>after", JFiveParse.parse("<sj-test/>after", option).getBody().getInnerHTML());
    }


    @Test
    void checkOptionInterpretSelfClosingAnythingElseReconstruct() {
        // E-07
        var explicitEndTag = "<p><b>x</p><y></y>";
        var selfClosingTag = "<p><b>x</p><y/>";

        var expected = HtmlSerializer.serialize(JFiveParse.parse(explicitEndTag));
        var actual = HtmlSerializer.serialize(JFiveParse.parse(selfClosingTag, Set.of(Option.INTERPRET_SELF_CLOSING_ANYTHING_ELSE)));
        assertEquals("<html><head></head><body><p><b>x</b></p><b><y></y></b></body></html>", expected);
        assertEquals(expected, actual);
    }

    @Test
    void checkOptionDisableIgnoreTokenInBodyStartTagIssueWithVoidTag() {
        // E-06

        // with void tags + DISABLE_IGNORE_TOKEN_IN_BODY_START_TAG we generate some strange cases
        // as we enter in the else branch of inBodyStartTagAnythingElse
        // -> we must pop the current node or else col will have child nodes which is incorrect for void element

        var option = Set.of(Option.DISABLE_IGNORE_TOKEN_IN_BODY_START_TAG);

        var colDoc = JFiveParse.parse("<html><body><col><p>x</p></body>", option);
        var col = colDoc.getElementsByTagName("col").get(0);

        var frameDoc = JFiveParse.parse("<html><body><frame>x</body>", option);
        var frame = frameDoc.getElementsByTagName("frame").get(0);

        assertEquals(0, col.getChildCount());
        assertEquals("<html><head></head><body><col><p>x</p></body></html>",
                HtmlSerializer.serialize(colDoc, option));

        assertEquals(0, frame.getChildCount());
        assertEquals("<html><head></head><body><frame>x</body></html>",
                HtmlSerializer.serialize(frameDoc, option));
        assertEquals(HtmlSerializer.serialize(colDoc, option),
                HtmlSerializer.serialize(JFiveParse.parse(HtmlSerializer.serialize(colDoc, option), option), option));
    }


    @Test
    void checkNormalizeDeep() {
        // A-12 avoid recursion
        var document = JFiveParse.parse("<div>".repeat(10000) + "</div>".repeat(10000));
        var root = document.getDocumentElement();
        assertDoesNotThrow(root::normalize);
    }

    @Test
    void serializationAttributesOptionIssues() {
        // D-15
        Function<Document, List<String>> attrsName = (doc) -> {
            List<String> r = new ArrayList<>();
            for (var a : doc.getBody().getFirstElementChild().getAttributes()) {
                r.add(a.getName()+"="+a.getValue());
            }
            return r;
        };

        // when using some options, we can generate cases where the reparsed dom is different
        // we need also to take into account what - if present - is the previous attribute!
        var doc = JFiveParse.parse("<a a='' =b>");
        assertEquals(List.of("a=", "=b="), attrsName.apply(doc));

        var serialized = JFiveParse.serialize(doc, Set.of(Option.HIDE_EMPTY_ATTRIBUTE_VALUE));
        doc = JFiveParse.parse(serialized);
        assertEquals(List.of("a=", "=b="), attrsName.apply(doc));

        //
        doc = JFiveParse.parse("<a a=>");
        // C-45: the public 2-arg constructor now validates (Chrome throws InvalidCharacterError for
        // createAttribute('=b')), so build the parser-style '=b' attribute with the package-private
        // tokenizer constructor instead
        doc.getBody().getFirstElementChild().getAttributes()
                .add(new AttributeNode("=b", "=b", "", Tokenizer.ATTRIBUTE_VALUE_DOUBLE_QUOTED_STATE));
        assertEquals(List.of("a=", "=b="), attrsName.apply(doc));
        serialized = JFiveParse.serialize(doc, Set.of(Option.PRINT_ORIGINAL_ATTRIBUTE_QUOTE));
        doc = JFiveParse.parse(serialized);
        assertEquals(List.of("a=", "=b="), attrsName.apply(doc));
    }

    @Test
    void noscriptShouldTryToFollowConfigurationAtParsingTime() {
        // A-06
        var doc = JFiveParse.parse("<div><noscript>&lt;b&gt;x&lt;/b&gt;</noscript></div>", Set.of(Option.SCRIPTING_DISABLED));
        assertEquals("<b>x</b>", doc.getElementsByTagName("noscript").get(0).getTextContent());
        var serialized = JFiveParse.serialize(doc);
        assertEquals("<html><head></head><body><div><noscript>&lt;b&gt;x&lt;/b&gt;</noscript></div></body></html>", serialized);

        var reparsed = JFiveParse.parse(serialized, Set.of(Option.SCRIPTING_DISABLED));
        var noscript = reparsed.getElementsByTagName("noscript").get(0);
        assertEquals("<b>x</b>", noscript.getTextContent());
        assertEquals(0, noscript.getElementsByTagName("b").size());
    }

    @Test
    void serializationDocType() {
        // D-06, C-48
        // as specified, always use " -> this will not round trip
        var doc = JFiveParse.parse("<!DOCTYPE plop SYSTEM 'coin\"'>");
        assertEquals("coin\"", doc.getDoctype().getSystemId());
        var serialized = JFiveParse.serialize(doc);
        Assertions.assertEquals("<!DOCTYPE plop SYSTEM \"coin\"\"><html><head></head><body></body></html>", serialized);
        assertEquals("coin", JFiveParse.parse(serialized).getDoctype().getSystemId());
        doc = new Document();
        doc.appendChild(new DocumentType("html", "a\"b", null));
        assertEquals("<!DOCTYPE html PUBLIC \"a\"b\">", JFiveParse.serialize(doc));
        // values without " round-trip fine
        doc = new Document();
        doc.appendChild(new DocumentType("html", "a'b", null));
        assertEquals("a'b", JFiveParse.parse(JFiveParse.serialize(doc)).getDoctype().getPublicId());
    }



    @Test
    void attributeOwnership() {
        // C-04
        var a = new Element("div");
        var b = new Element("div");
        var attr = new AttributeNode("class", "x");

        a.setAttributeNode(attr);
        assertEquals(a, attr.getOwnerElement());
        assertThrows(IllegalStateException.class, () -> b.setAttributeNode(attr));

        a.removeAttribute("class");
        assertNull(attr.getOwnerElement());
        b.setAttributeNode(attr);
        assertEquals("x", b.getAttribute("class"));
        assertNull(a.getAttribute("class"));
        assertEquals(b, attr.getOwnerElement());
    }

    @Test
    @Disabled
    void checkForgivingSelector() {
        // B-36
        var doc = JFiveParse.parse("<body><div><p>1</p><p id='x'>2</p></div></body>");

        // must ignore invalid entries
        assertEquals(1, doc.getAllNodesMatching(Selector.parseSelector(":is(div, >)")).size());
        assertEquals(2, doc.getAllNodesMatching(Selector.parseSelector(":is(p, ::before)")).size());
        assertEquals(3, doc.getAllNodesMatching(Selector.parseSelector(":is(div,,p)")).size());
        assertEquals(1, doc.getAllNodesMatching(Selector.parseSelector(":where(div, >)")).size());
        assertEquals(6, doc.getAllNodesMatching(Selector.parseSelector(":is(*, >>>)")).size());

        doc = JFiveParse.parse("<body><div><p>1</p></div></body>");
        // must match nothing
        assertEquals(0, doc.getAllNodesMatching(Selector.parseSelector(":is()")).size());
        assertEquals(0, doc.getAllNodesMatching(Selector.parseSelector(":where()")).size());
        assertEquals(0, doc.getAllNodesMatching(Selector.parseSelector(":is(,)")).size());
        assertEquals(0, doc.getAllNodesMatching(Selector.parseSelector(":is(:is())")).size());


        // not / has has not forgiving list
        assertThrows(ParserException.class, () -> Selector.parseSelector(":not()"));
        assertThrows(ParserException.class, () -> Selector.parseSelector(":not(div, >)"));
        assertThrows(ParserException.class, () -> Selector.parseSelector(":has()"));
        assertThrows(ParserException.class, () -> Selector.parseSelector("div:has(> p, ::before)"));
    }


    @Test
    void checkProcessingInstructionDataValidation() {
        // D-13
        // we cannot accept "?>"
        // see https://developer.mozilla.org/en-US/docs/Web/API/Document/createProcessingInstruction#data
        assertThrows(IllegalArgumentException.class, () -> new ProcessingInstruction("target", "data?>"));
        assertThrows(IllegalArgumentException.class, () -> new ProcessingInstruction("target", "data?> middle"));
        // but we can accept ">" -> it does not roundtrip when doing parse -> serialize -> parse. But the specification
        // is clear, document.createProcessing
        assertDoesNotThrow(() -> new ProcessingInstruction("target", "data> > >"));
    }

    @Test
    void checkCRHandlingSerializingParsing() {
        // D-11
        // align behaviour with the browser
        var textDoc = JFiveParse.parse("<p>&#13;</p>");
        var textSerialized = JFiveParse.serialize(textDoc);

        var attrDoc = JFiveParse.parse("<div title=\"&#13;\"></div>");
        var attrSerialized = JFiveParse.serialize(attrDoc);

        var textareaDoc = JFiveParse.parse("<textarea>&#13;</textarea>");
        var textareaSerialized = JFiveParse.serialize(textareaDoc);

        assertEquals("\r", textDoc.getBody().getTextContent());
        assertEquals("\r", attrDoc.getBody().getFirstElementChild().getAttribute("title"));
        assertEquals("\r", textareaDoc.getBody().getFirstChild().getTextContent());

        assertEquals("<html><head></head><body><p>\r</p></body></html>", textSerialized);
        assertEquals("<html><head></head><body><div title=\"\r\"></div></body></html>", attrSerialized);
        assertEquals("<html><head></head><body><textarea>\r</textarea></body></html>", textareaSerialized);

        // when reparsing, the entity will be lost (as chrome do)

        assertEquals("<html><head></head><body><p>\n</p></body></html>", JFiveParse.serialize(JFiveParse.parse(textSerialized)));
        assertEquals("<html><head></head><body><div title=\"\n\"></div></body></html>", JFiveParse.serialize(JFiveParse.parse(attrSerialized)));
        assertEquals("<html><head></head><body><textarea></textarea></body></html>", JFiveParse.serialize(JFiveParse.parse(textareaSerialized)));
    }

    @Test
    void checkCommentSerializingParsing() {
        // D-08
        // there is no validation when creating comment (see chrome & co).
        // so the round trip parse -> serialize -> parse is lossy

        var doc = JFiveParse.parse("<div></div>");
        doc.getBody().appendChild(new Comment("> a"));
        doc.getBody().appendChild(new Comment("-> a"));
        doc.getBody().appendChild(new Comment("a <!-- a"));
        doc.getBody().appendChild(new Comment("aaaa --> a"));
        doc.getBody().appendChild(new Comment("aaaa --!> a"));
        doc.getBody().appendChild(new Comment("aaaa<!-"));
        assertEquals("<html><head></head><body><div></div><!--> a--><!---> a--><!--a <!-- a--><!--aaaa --> a--><!--aaaa --!> a--><!--aaaa<!---></body></html>", JFiveParse.serialize(doc));
    }

    @Test
    void checkProcessingInstructionNullCharacterReplacement() {
        // E-12
        // still not in the specification, but wip it seems? https://github.com/whatwg/html/issues/13036
        // the browsers already do the replacement
        var document = JFiveParse.parse("<?a \u0000?>");
        var children = document.getChildNodes();
        ProcessingInstruction pi = assertInstanceOf(ProcessingInstruction.class, children.get(0));
        assertEquals("a", pi.getTarget());
        assertEquals("\uFFFD", pi.getData());

        document = JFiveParse.parse("<p><?a b\u0000c?></p>");
        var p = document.getBody().getFirstElementChild();
        pi = assertInstanceOf(ProcessingInstruction.class, p.getFirstChild());
        assertEquals("b\uFFFDc", pi.getData());
    }

    @Test
    void checkTraversalComplexity() {
        // A-15 as we are using indexOf, it's quadratic
        // fix consist in using an index in node
        var document = JFiveParse.parse("<div></div>".repeat(1_000_000));
        AtomicInteger visited = new AtomicInteger();
        long start = System.nanoTime();
        document.traverse(node -> visited.incrementAndGet());
        long end = System.nanoTime() - start;
        Assertions.assertEquals(1000003, visited.get());
        Assertions.assertTrue(((double) end / 1_000_000_000.0) < 1.);
    }

    @Test
    void checkProcessingInstructionTarget() {
        // D-17
        assertThrows(IllegalArgumentException.class, () -> new ProcessingInstruction("a b", "x"));
        assertThrows(IllegalArgumentException.class, () -> new ProcessingInstruction("a?>b", "x"));
        assertThrows(IllegalArgumentException.class, () -> new ProcessingInstruction("?a", "x"));
        assertThrows(IllegalArgumentException.class, () -> new ProcessingInstruction("", "x"));
        assertThrows(IllegalArgumentException.class, () -> new ProcessingInstruction("1a", "x"));

        // C-37/C-39
        // setting data triggers the same validation as the constructor
        var pi = new ProcessingInstruction("a", "x");
        assertThrows(IllegalArgumentException.class, () -> pi.setData("y?>z"));
        assertThrows(IllegalArgumentException.class, () -> pi.setData("data?>"));
        assertDoesNotThrow(() -> pi.setData("y>z"));
        assertEquals("y>z", pi.getData());

        // clone preserves the data
        var pi2 = new ProcessingInstruction("a", "x");
        pi2.setData("some data");
        var clone = (ProcessingInstruction) pi2.cloneNode(false);
        assertEquals("some data", clone.getData());

        // C-36 accept unicode
        var validTargets = new String[]{":a", "a:b", "a.b", "a\u00b7b", "\u00e9", "\u00c0", "\u4e2d", "_a", "a-b", "a_b",
                "a\u0300b", ":", "a:", "::", "ns:a", "xml", "XML", "pi"};
        for (String target : validTargets) {
            assertDoesNotThrow(() -> new ProcessingInstruction(target, "x"));
        }

        // check it still fails for invalid one...
        var invalidTargets = new String[]{"-a", "1a", "a b", "?a", "", "a?>b", "\u00b7a"};
        for (String target : invalidTargets) {
            assertThrows(IllegalArgumentException.class, () -> new ProcessingInstruction(target, "x"));
        }

    }

    @Test
    void attributeNameValidation() {
        // C-02 / C-41
        // (dom.spec.whatwg.org/#valid-attribute-local-name)
        var div = new Element("div");

        assertThrows(IllegalArgumentException.class, () -> div.setAttribute("a b", "v"));
        assertThrows(IllegalArgumentException.class, () -> div.setAttribute("", "v"));
        assertThrows(IllegalArgumentException.class, () -> div.setAttribute("a>b", "v"));
        assertThrows(IllegalArgumentException.class, () -> div.setAttribute("a/b", "v"));
        assertThrows(IllegalArgumentException.class, () -> div.setAttribute("a=b", "v"));
        assertThrows(IllegalArgumentException.class, () -> div.setAttribute("a\tb", "v"));
        assertThrows(IllegalArgumentException.class, () -> div.setAttribute("a\u0000b", "v"));


        div.setAttribute("1a", "v");
        assertEquals("v", div.getAttribute("1a"));

        // valid names keep working
        div.setAttribute("data-x", "v");
        div.setAttributeNS("urn:x", "x:y", "v");
        assertEquals("<div 1a=\"v\" data-x=\"v\" x:y=\"v\"></div>", div.getOuterHTML());

        // C-02
        var attributes = new Attributes();
        assertThrows(IllegalArgumentException.class, () -> attributes.put("a b", "v"));
        assertThrows(IllegalArgumentException.class, () -> attributes.put(null, "a b", "v"));

        var div2 = new Element("div");
        assertThrows(IllegalArgumentException.class, () -> div2.setAttributeNode(new AttributeNode("a b", "v")));

        var validNames = new String[]{":a", "a:b", "a.b", "a\u00b7b", "\u00e9", "\u00c0", "\u4e2d", "_a", "a-b", "a_b",
                "a\u0300b", ":", "a:", "::", "ns:a", "xml", "XML", "data-x",
                "-a", "1a", "?a", "\u00b7a", "a<b", "\u00d7", "\u00f7", ".a", "0", "-", ".", "..", "a?b", "a!b",
                "a@b", "a#b", "a$b", "a%b", "a^b", "a&b", "a*b", "a+b", "a|b", "a\\b", "a~b", "a(b", "a)b", "a[b",
                "a]b", "a{b", "a}b", "a,b", "a;b", "\u00a0a", "a\u00a0b", "a\u000bb"};
        for (String name : validNames) {
            var d = new Element("div");
            assertDoesNotThrow(() -> d.setAttribute(name, "v"));
        }

        var invalidNames = new String[]{"a b", "", "a?>b", "a=b", "a/b", "a>b", "a\tb", "a\u0000b", "a\nb", "a\fb", "a\rb"};
        for (String name : invalidNames) {
            var d = new Element("div");
            assertThrows(IllegalArgumentException.class, () -> d.setAttribute(name, "v"));
        }
    }


    @Test
    void checkSetAttributeNSXmlPrefix() {
        // C-42
        var div = new Element("div");
        assertThrows(IllegalArgumentException.class, () -> div.setAttributeNS("urn:wrong", "xml:lang", "v"));
        // createAttributeNS equivalent
        assertThrows(IllegalArgumentException.class, () -> new AttributeNode("xml:lang", "v", "urn:wrong"));

        var div2 = new Element("div");
        assertThrows(IllegalArgumentException.class, () -> div2.setAttributeNS(Node.NAMESPACE_XMLNS, "xml:lang", "v"));

        var attributes = new Attributes();
        assertThrows(IllegalArgumentException.class, () -> attributes.put("urn:wrong", "xml:lang", "v"));


        var div3 = new Element("div");
        // xml:lang + the XML namespace -> accepted
        div3.setAttributeNS(Node.NAMESPACE_XML, "xml:lang", "v");
        var attr = div3.getAttributeNodeNS(Node.NAMESPACE_XML, "lang");
        assertNotNull(attr);
        assertEquals("xml", attr.getPrefix());
        assertEquals("lang", attr.getLocalName());
        assertEquals("xml:lang", attr.getName());
        // plain "xml" (no colon, so no prefix) + any namespace -> accepted
        assertDoesNotThrow(() -> div3.setAttributeNS("urn:x", "xml", "v"));
        // my:lang + the XML namespace -> accepted (the rule binds only the 'xml' prefix)
        assertDoesNotThrow(() -> div3.setAttributeNS(Node.NAMESPACE_XML, "my:lang", "v"));
    }

    @Test
    void checkAttributeNameValidation1() {
        // C-43
        var div = new Element("div");
        div.setAttributeNS("urn:x", "a=b:c", "v");
        var attr = div.getAttributeNodeNS("urn:x", "c");
        assertNotNull(attr);
        assertEquals("a=b:c", attr.getName());
        assertEquals("a=b", attr.getPrefix());
        assertEquals("c", attr.getLocalName());
    }

    @Test
    void checkAttributeNameValidation2() {
        // C-43
        var div = new Element("div");
        div.setAttributeNS("urn:x", "=:b", "v");
        var attr = div.getAttributeNodeNS("urn:x", "b");
        assertNotNull(attr);
        assertEquals("=", attr.getPrefix());
        assertEquals("b", attr.getLocalName());
    }

    @Test
    void checkAttributeNameValidation3() {
        // C-43
        var div = new Element("div");
        div.setAttributeNS("urn:x", "=a:b", "v");
        var attr = div.getAttributeNodeNS("urn:x", "b");
        assertNotNull(attr);
        assertEquals("=a", attr.getPrefix());
        assertEquals("b", attr.getLocalName());
        // createAttributeNS equivalent
        var node = new AttributeNode("a=b:c", "v", "urn:x");
        assertEquals("a=b", node.getPrefix());
        assertEquals("c", node.getLocalName());
    }

    @Test
    void checkSetAttributeNS() {
        // C-43
        var div = new Element("div");
        // '=' in the localName part -> rejected
        assertThrows(IllegalArgumentException.class, () -> div.setAttributeNS("urn:x", "ab:c=d", "v"));
        // no colon -> the whole name is the localName, '=' forbidden
        assertThrows(IllegalArgumentException.class, () -> div.setAttributeNS("urn:x", "a=b", "v"));
        // '>', '/', space in the prefix -> rejected
        assertThrows(IllegalArgumentException.class, () -> div.setAttributeNS("urn:x", "a>b:c", "v"));
        assertThrows(IllegalArgumentException.class, () -> div.setAttributeNS("urn:x", "a/b:c", "v"));
        assertThrows(IllegalArgumentException.class, () -> div.setAttributeNS("urn:x", "a b:c", "v"));
        // prefix + null namespace -> rejected
        assertThrows(IllegalArgumentException.class, () -> div.setAttributeNS(null, "a:b", "v"));
        assertThrows(IllegalArgumentException.class, () -> div.setAttributeNS("", "a:b", "v"));
    }

    @Test
    void checkSetAttributeNode() {
        // C-44: setAttributeNode / Attributes.set re-validate names and over-reject
        var div = new Element("div");
        var attr = new AttributeNode("a=b:c", "v", "urn:x");
        assertDoesNotThrow(() -> div.setAttributeNode(attr));
        assertEquals("v", div.getAttributeNS("urn:x", "c"));
        assertSame(div, attr.getOwnerElement());
    }

    @Test
    void setAttributeNodeEquals() {
        // C-44: setAttributeNode / Attributes.set re-validate names and over-reject
        // the HTML parser folds '=' into the attribute name (unexpected-equals-sign-before-attribute-name)
        var doc = JFiveParse.parse("<div =foo></div>");
        var div = doc.getElementsByTagName("div").get(0);
        var attr = div.getAttributeNode("=foo");
        assertNotNull(attr);
        div.removeAttribute("=foo");
        assertNull(attr.getOwnerElement());
        // re-attaching must not re-validate the name
        assertDoesNotThrow(() -> div.setAttributeNode(attr));
        assertEquals("", div.getAttribute("=foo"));
    }

    @Test
    void checkSetAttributeNodeNS() {
        // C-44: setAttributeNode / Attributes.set re-validate names and over-reject
        var attributes = new Attributes();
        var attr = new AttributeNode("a=b:c", "v", "urn:x");
        assertDoesNotThrow(() -> attributes.put(attr));
        assertNotNull(attributes.get("urn:x", "c"));
    }

    @Test
    void checkSetAttributeControls() {
        // C-44: setAttributeNode / Attributes.set re-validate names and over-reject
        var div = new Element("div");
        var other = new Element("div");
        // an attribute already attached to another element is still rejected
        var attr = new AttributeNode("class", "x");
        div.setAttributeNode(attr);
        assertThrows(IllegalStateException.class, () -> other.setAttributeNode(attr));
        // normal attach works and returns the replaced attribute
        var replacement = new AttributeNode("class", "y");
        var old = div.setAttributeNode(replacement);
        assertSame(attr, old);
        assertNull(old.getOwnerElement());
        assertEquals("y", div.getAttribute("class"));
        // setAttribute on the update path validates unconditionally, even when the attribute exists
        var doc = JFiveParse.parse("<div =foo></div>");
        var div2 = doc.getElementsByTagName("div").get(0);
        assertNotNull(div2.getAttributeNode("=foo"));
        assertThrows(IllegalArgumentException.class, () -> div2.setAttribute("=foo", "x"));
    }


    @Test
    void checkAttributeNodeValidationConstructor() {
        // C-45 the public AttributeNode constructors do not validate at construction time
        // createAttribute(localName) equivalent: invalid local names throw at creation
        for (String name : new String[] { "a b", "", "a>b", "a/b", "a=b", "a\tb", "a\nb", "a\u0000b" }) {
            assertThrows(IllegalArgumentException.class, () -> new AttributeNode(name, "v"), "name: '" + name + "'");
        }
    }

    @Test
    void checkAttributeNodeValidationConstructor2() {
        // C-45
        // createAttributeNS equivalent: validate and extract
        assertThrows(IllegalArgumentException.class, () -> new AttributeNode("a b", "v", "urn:x"));
        assertThrows(IllegalArgumentException.class, () -> new AttributeNode("a:b c", "v", "urn:x"));
        assertThrows(IllegalArgumentException.class, () -> new AttributeNode("a:b=c", "v", "urn:x"));
        // empty prefix / empty localName
        assertThrows(IllegalArgumentException.class, () -> new AttributeNode(":x", "v", "urn:x"));
        assertThrows(IllegalArgumentException.class, () -> new AttributeNode("a:", "v", "urn:x"));
        assertThrows(IllegalArgumentException.class, () -> new AttributeNode("::", "v", "urn:x"));
    }

    @Test
    void checkAttributeNodeValidationConstructor3() {
        // C-45
        // conversion: null -> "null"
        var attr = new AttributeNode(null, "v");
        assertEquals("null", attr.getName());
        assertDoesNotThrow(() -> new AttributeNode(null, "v", "urn:ns"));
        // '1a' is a valid attribute local name
        assertDoesNotThrow(() -> new AttributeNode("1a", "v"));
        // xml:lang with the XML namespace is valid
        var xmlLang = new AttributeNode("xml:lang", "v", Node.NAMESPACE_XML);
        assertEquals("xml", xmlLang.getPrefix());
        assertEquals("lang", xmlLang.getLocalName());
        // valid prefixed names keep working
        var xlink = new AttributeNode("xlink:href", "v", Node.NAMESPACE_XLINK);
        assertEquals("xlink", xlink.getPrefix());
        assertEquals("href", xlink.getLocalName());
    }




    @Test
    void checkLowerCaseAttrs() {
        // C-46
        // browser: document.createAttribute("DATA-X").name === "data-x"
        assertEquals("data-x", new AttributeNode("DATA-X", "v").getName());
        assertEquals("class", new AttributeNode("CLASS", "v").getName());
        assertEquals("a:b", new AttributeNode("A:B", "v").getName());

        // browser: createAttribute("CLASS") + svg.setAttributeNode(a) -> <svg class="v"></svg>
        var doc = JFiveParse.parse("<svg></svg>");
        var svg = doc.getElementsByTagName("svg").get(0);
        svg.setAttributeNode(new AttributeNode("CLASS", "v"));
        assertEquals("v", svg.getAttribute("class"));
        assertNull(svg.getAttribute("CLASS"));
        assertEquals(1, svg.getClassList().size());
        assertEquals("<svg class=\"v\"></svg>", JFiveParse.serialize(svg));


        doc = JFiveParse.parse("<math></math>");
        var math = doc.getElementsByTagName("math").get(0);
        math.setAttributeNode(new AttributeNode("CLASS", "v"));
        assertEquals("<math class=\"v\"></math>", JFiveParse.serialize(math));
    }

    @Test
    void setAttributeNodeDontLowerCase() {
        // C-46
        // setAttributeNode has no lowercasing step
        var doc = JFiveParse.parse("<svg viewBox=\"0 0 1 1\" preserveAspectRatio=\"x\"></svg>");
        var svg = doc.getElementsByTagName("svg").get(0);
        var viewBox = svg.getAttributeNode("viewBox");
        svg.removeAttribute("viewBox");
        var div = JFiveParse.parse("<div></div>").getElementsByTagName("div").get(0);
        div.setAttributeNode(viewBox);
        assertEquals("viewBox", viewBox.getName()); // not mutated to "viewbox"
        assertEquals("<div viewBox=\"0 0 1 1\"></div>", JFiveParse.serialize(div));

        var par = svg.getAttributeNode("preserveAspectRatio");
        svg.removeAttribute("preserveAspectRatio");
        var div2 = JFiveParse.parse("<div></div>").getElementsByTagName("div").get(0);
        div2.setAttributeNode(par);
        assertEquals("<div preserveAspectRatio=\"x\"></div>", JFiveParse.serialize(div2));
    }

    @Test
    void checkAttributeCaseForeign() {
        // C-47
        var doc = JFiveParse.parse("<svg viewBox=\"0 0 2 2\"></svg>");
        var svg = doc.getElementsByTagName("svg").get(0);
        var attr = svg.getAttributeNode("viewBox");
        svg.removeAttribute("viewBox");
        var div = JFiveParse.parse("<div></div>").getElementsByTagName("div").get(0);
        div.getAttributes().put(attr);
        assertEquals("<div viewBox=\"0 0 2 2\"></div>", JFiveParse.serialize(div));


        // setAttribute("CLASS") on SVG keeps the case (setAttribute only lowercases for
        // HTML-namespace elements)
        var svgDoc = JFiveParse.parse("<svg></svg>");
        svg = svgDoc.getElementsByTagName("svg").get(0);
        svg.setAttribute("CLASS", "v");
        assertEquals("<svg CLASS=\"v\"></svg>", JFiveParse.serialize(svg));

        // setAttributeNS(null, "CLASS") on an HTML div keeps the case
        var divDoc = JFiveParse.parse("<div></div>");
        div = divDoc.getElementsByTagName("div").get(0);
        div.setAttributeNS(null, "CLASS", "v");
        assertEquals("<div CLASS=\"v\"></div>", JFiveParse.serialize(div));

        //
        var svg2 = JFiveParse.parse("<svg></svg>").getElementsByTagName("svg").get(0);
        var namespaced = new AttributeNode("CLASS", "v", "urn:ns");
        svg2.setAttributeNode(namespaced);
        assertEquals("CLASS", namespaced.getName());
        assertEquals("v", svg2.getAttributeNS("urn:ns", "CLASS"));

        //
        var div2 = JFiveParse.parse("<div></div>").getElementsByTagName("div").get(0);
        div2.setAttributeNode(new AttributeNode("CLASS", "v"));
        assertEquals("<div class=\"v\"></div>", JFiveParse.serialize(div2));

        // HTML parser attribute re-attach keeps working
        var doc3 = JFiveParse.parse("<div data-x=\"1\"></div>");
        var div3 = doc3.getElementsByTagName("div").get(0);
        var dataX = div3.getAttributeNode("data-x");
        div3.removeAttribute("data-x");
        var div4 = JFiveParse.parse("<div></div>").getElementsByTagName("div").get(0);
        div4.setAttributeNode(dataX);
        assertEquals("<div data-x=\"1\"></div>", JFiveParse.serialize(div4));

        // new DOMTokenList(svg, "CLASS") keeps the case on a foreign element
        var svg3 = JFiveParse.parse("<svg></svg>").getElementsByTagName("svg").get(0);
        var tokenList = new DOMTokenList(svg3, "CLASS");
        tokenList.add("x");
        assertEquals("<svg CLASS=\"x\"></svg>", JFiveParse.serialize(svg3));

        // classList on an HTML div lowercases
        var div5 = JFiveParse.parse("<div></div>").getElementsByTagName("div").get(0);
        div5.getClassList().add("foo");
        assertEquals("<div class=\"foo\"></div>", JFiveParse.serialize(div5));

        // new AttributeNode(null, "v") -> "null"
        assertEquals("null", new AttributeNode(null, "v").getName());
    }


    @Test
    void toW3CDocumentNullException() {
        // C-49
        var e = assertThrows(NullPointerException.class, () -> W3CDom.toW3CDocument(null));
        assertEquals("document must not be null", e.getMessage());
    }

    @Test
    void cloneScriptingFlag() {
        // C-52
        var doc = new Parser(Set.of(Option.SCRIPTING_DISABLED))
                .parse("<html><body><noscript>&amp;</noscript></body></html>");
        var clone = (Document) doc.cloneNode(true);

        Assertions.assertEquals("<noscript>&amp;</noscript>", JFiveParse.serialize(doc.getBody().getFirstElementChild()));
        Assertions.assertEquals("<noscript>&amp;</noscript>", JFiveParse.serialize(clone.getBody().getFirstElementChild()));
    }

    @Test
    void inputTypeHiddenUnicodeFoldInTable() {
        // E-25 -> we were using unicode sensitive check, obviously wrong...
        var doc = JFiveParse.parse("<table id=\"t\"><input type=\"hİdden\" id=\"i\"><tr><td>x</td></tr></table>");
        var serialized = JFiveParse.serialize(doc.getBody() );
        assertEquals("<body><input type=\"hİdden\" id=\"i\"><table id=\"t\"><tbody><tr><td>x</td></tr></tbody></table></body>", serialized);
    }

    @Test
    void appendChildDoctypeMoveRejectedLeavesTreeUnchanged() {
        // A-16
        var doc = new Document();
        var dt = new DocumentType("html", "", "");
        doc.appendChild(dt);
        doc.appendChild(new Element("html"));
        assertEquals(2, doc.getChildCount());

        assertThrows(IllegalArgumentException.class, () -> doc.appendChild(dt));

        // tree must be unchanged: doctype still first and attached
        assertEquals(2, doc.getChildCount());
        assertSame(dt, doc.getChildNodes().get(0));
        assertSame(doc, dt.getParentNode());
        assertNotNull(doc.getDoctype());
    }

    @Test
    void insertAdjacentHTMLNullInsertsLiteralNull() {
        // C-64: null -> "null"
        var el = new Element("div");
        el.insertAdjacentHTML("afterbegin", null);
        assertEquals("null", el.getInnerHTML());

        var el2 = new Element("div");
        el2.insertAdjacentHTML("beforeend", null);
        assertEquals("null", el2.getInnerHTML());
    }

    @Test
    void traverseNullVisitorAlwaysThrows() {
        // C-63: validation must not depend on tree shape
        var empty = new Element("div");
        var e1 = assertThrows(NullPointerException.class, () -> empty.traverse(null));
        assertEquals("visitor must not be null", e1.getMessage());

        var parent = new Element("div");
        parent.appendChild(new Element("span"));
        var e2 = assertThrows(NullPointerException.class, () -> parent.traverse(null));
        assertEquals("visitor must not be null", e2.getMessage());
    }

    @Test
    void insertAdjacentElementNullElementThrows() {
        // C-66: upfront null check on the element argument, all four positions
        var orphan = new Element("div");
        var e1 = assertThrows(NullPointerException.class, () -> orphan.insertAdjacentElement("beforebegin", null));
        assertEquals("element must not be null", e1.getMessage());
        assertThrows(NullPointerException.class, () -> orphan.insertAdjacentElement("afterend", null));

        var parent = new Element("div");
        var child = new Element("p");
        parent.appendChild(child);
        assertThrows(NullPointerException.class, () -> child.insertAdjacentElement("beforeend", null));
        assertThrows(NullPointerException.class, () -> child.insertAdjacentElement("afterbegin", null));
    }

    @Test
    void parseFragmentBothNullReportsElement() {
        // E-19: when both args are null, the error must name the element (first arg),
        // not the input
        var e = assertThrows(NullPointerException.class,
                () -> JFiveParse.parseFragment(null, (String) null, Option.EMPTY_OPTIONS));
        assertEquals("element must not be null", e.getMessage());

        var e2 = assertThrows(NullPointerException.class,
                () -> JFiveParse.parseFragment(null, (java.io.Reader) null, Option.EMPTY_OPTIONS));
        assertEquals("element must not be null", e2.getMessage());
    }

    @Test
    void w3cDocNullCheck() {
        // F-09
        var matcher = W3CDom.W3CDomSelector.parseSelector("div");
        var e = assertThrows(NullPointerException.class,
                () -> W3CDom.getAllNodesMatching(null, matcher));
        assertEquals("node must not be null", e.getMessage());

        var doc2 = W3CDom.toW3CDocument(JFiveParse.parse("<div/>"));
        var e2 = assertThrows(NullPointerException.class,
                () -> W3CDom.getAllNodesMatching(doc2, null));
        assertEquals("matcher must not be null", e2.getMessage());
    }

    @Test
    void w3cDomAttributeNamespaceNotResolvedFromXmlns() {
        // F-11: W3CDNodeVisitor.copyAttributes must not resolve attribute namespaces
        // from xmlns declarations
        var doc = JFiveParse.parse("<div xmlns:o=\"urn:a\"><p o:foo=\"bar\"/></div>");
        var w3c = W3CDom.toW3CDocument(doc);

        // the attribute keeps a null namespace on the W3C tree (Chrome parity)
        var p = w3c.getElementsByTagName("p").item(0);
        var attr = p.getAttributes().getNamedItem("o:foo");
        assertNotNull(attr);
        assertNull(attr.getNamespaceURI());

        // [o:foo] matches the same on both paths
        long nativeCount = doc.getAllNodesMatching(Selector.parseSelector("[o:foo]")).size();
        long w3cCount = W3CDom.getAllNodesMatching(w3c,
                W3CDom.W3CDomSelector.parseSelector("[o:foo]")).count();
        assertEquals(nativeCount, w3cCount);

        // [*|foo] matches the same on both paths
        nativeCount = doc.getAllNodesMatching(Selector.parseSelector("[*|foo]")).size();
        w3cCount = W3CDom.getAllNodesMatching(w3c,
                W3CDom.W3CDomSelector.parseSelector("[*|foo]")).count();
        assertEquals(nativeCount, w3cCount);

        // [o|foo] with alias o->urn:a: native matches nothing (attr has no namespace)
        nativeCount = doc.getAllNodesMatching(Selector.parseSelector("[o|foo]", Map.of("o", "urn:a"))).size();
        w3cCount = W3CDom.getAllNodesMatching(w3c,
                W3CDom.W3CDomSelector.parseSelector("[o|foo]", Map.of("o", "urn:a"))).count();
        assertEquals(nativeCount, w3cCount, "[o|foo] with alias should match consistently");
        assertEquals(0, nativeCount);

        // SVG foreign content: xlink:href gets a genuine namespace from the parser,
        // which must be preserved on the W3C tree.
        var svgDoc = JFiveParse.parse("<svg><use xlink:href=\"#x\"/></svg>");
        var svgW3c = W3CDom.toW3CDocument(svgDoc);
        var use = svgW3c.getElementsByTagName("use").item(0);
        var xlinkAttr = use.getAttributes().getNamedItemNS(Node.NAMESPACE_XLINK, "href");
        assertNotNull(xlinkAttr);
        assertEquals("#x", xlinkAttr.getNodeValue());
    }

    @Test
    void w3cSelectorElementNameMatchingOnHtmlSourcedTree() throws ParserConfigurationException, IOException, SAXException {
        // F-10
        var doc = JFiveParse.parse("<div xmlns:o=\"urn:a\"><o:bla>1</o:bla><bla>2</bla></div>");
        var w3c = W3CDom.toW3CDocument(doc);

        long nativeCount = doc.getAllNodesMatching(Selector.parseSelector("bla")).size();
        long w3cCount = W3CDom.getAllNodesMatching(w3c,
            W3CDom.W3CDomSelector.parseSelector("bla")).count();

        assertEquals(nativeCount, w3cCount);
        assertEquals(1, w3cCount);

        doc = JFiveParse.parse(
            "<div xmlns:o=\"http://www.w3.org/1999/xhtml\"><o:foo>1</o:foo><foo>2</foo></div>");
        w3c = W3CDom.toW3CDocument(doc);

        nativeCount = doc.getAllNodesMatching(
            Selector.parseSelector("div > :first-of-type")).size();
        w3cCount = W3CDom.getAllNodesMatching(w3c,
            W3CDom.W3CDomSelector.parseSelector("div > :first-of-type")).count();

        assertEquals(nativeCount, w3cCount);
        assertEquals(2, w3cCount);

        // B-15 regression check: on XML-sourced trees (namespace-aware parsing),
        // localName matching must still work selector "circle" matches <s:circle>.
        var factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        var domDoc = factory.newDocumentBuilder().parse(new InputSource(new StringReader("""
            <root xmlns:s="http://www.w3.org/2000/svg">
              <s:circle id="c1"/>
              <circle id="c2"/>
            </root>
            """)));

        // XML-sourced: localName matching "circle" matches both <s:circle> and <circle>
        long count = W3CDom.getAllNodesMatching(domDoc,
            W3CDom.W3CDomSelector.parseSelector("circle")).count();
        assertEquals(2, count);
    }

    @Test
    void emptySelectorWithCdataOnW3CTree() throws ParserConfigurationException, IOException, SAXException {
        // B-48: ":empty" must not match elements containing non empty CDATA sections/ entity references
        // zero lenght CDATA is empty.
        var factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        var xmlDoc = factory.newDocumentBuilder().parse(new InputSource(new StringReader(
            "<root><a><![CDATA[text]]></a><b/><c><![CDATA[]]></c></root>")));

        var result = W3CDom.getAllNodesMatching(xmlDoc,
            W3CDom.W3CDomSelector.parseSelector(":empty"))
            .map(n -> n.getNodeName())
            .toList();

        // <a> has non-empty CDATA -> NOT empty
        // <b> has no children -> empty
        // <c> has empty CDATA -> empty
        assertEquals(List.of("b", "c"), result);
    }

    @Test
    void insertAdjacentOnRootElementExceptionMessage() {
        // C-50:
        var doc = JFiveParse.parse("<html><body></body></html>");
        var html = doc.getDocumentElement();

        var e1 = assertThrows(IllegalArgumentException.class,
            () -> html.insertAdjacentHTML("beforebegin", "<!-- c -->"));
        assertEquals("The element has no parent.", e1.getMessage());

        var e2 = assertThrows(IllegalArgumentException.class,
            () -> html.insertAdjacentHTML("afterend", "<!-- c -->"));
        assertEquals("The element has no parent.", e2.getMessage());

        var e3 = assertThrows(IllegalArgumentException.class,
            () -> html.insertAdjacentElement("beforebegin", new Element("p")));
        assertEquals("The element has no parent.", e3.getMessage());

        var e4 = assertThrows(IllegalArgumentException.class,
            () -> html.insertAdjacentText("afterend", "x"));
        assertEquals("The element has no parent.", e4.getMessage());

        // without any parent the insertAdjacent* methods still return silently (deliberate deviation)
        var detached = new Element("div");
        assertDoesNotThrow(() -> detached.insertAdjacentHTML("beforebegin", "<p>x</p>"));
        assertDoesNotThrow(() -> detached.insertAdjacentHTML("afterend", "<p>x</p>"));
        assertEquals(0, detached.getChildCount());
    }

    @Test
    void insertAdjacentHTMLWithHtmlContext() {
        // C-51: with the root <html> element as fragment context, the markup is parsed as if the
        // context was a <body> element (Chrome behavior), so only the markup nodes are inserted
        var doc = JFiveParse.parse("<html><head></head><body></body></html>");
        doc.getBody().insertAdjacentHTML("beforebegin", "<p>x</p>");
        assertEquals("<html><head></head><p>x</p><body></body></html>", JFiveParse.serialize(doc));

        doc = JFiveParse.parse("<html><head></head><body></body></html>");
        doc.getBody().insertAdjacentHTML("beforebegin", "<!-- c -->");
        assertEquals("<html><head></head><!-- c --><body></body></html>", JFiveParse.serialize(doc));

        doc = JFiveParse.parse("<html><head></head><body></body></html>");
        doc.getBody().insertAdjacentHTML("afterend", "<p>x</p>");
        assertEquals("<html><head></head><body></body><p>x</p></html>", JFiveParse.serialize(doc));

        doc = JFiveParse.parse("<html><head></head><body></body></html>");
        doc.getHead().insertAdjacentHTML("beforebegin", "<p>x</p>");
        assertEquals("<html><p>x</p><head></head><body></body></html>", JFiveParse.serialize(doc));

        doc = JFiveParse.parse("<html><head></head><body></body></html>");
        doc.getHead().insertAdjacentHTML("afterend", "<p>x</p>");
        assertEquals("<html><head></head><p>x</p><body></body></html>", JFiveParse.serialize(doc));

        // on the <html> element itself
        doc = JFiveParse.parse("<html><head></head><body></body></html>");
        doc.getDocumentElement().insertAdjacentHTML("beforeend", "<p>x</p>");
        assertEquals("<html><head></head><body></body><p>x</p></html>", JFiveParse.serialize(doc));

        doc = JFiveParse.parse("<html><head></head><body></body></html>");
        doc.getDocumentElement().insertAdjacentHTML("afterbegin", "<p>x</p>");
        assertEquals("<html><p>x</p><head></head><body></body></html>", JFiveParse.serialize(doc));

        // parsing edge cases
        doc = JFiveParse.parse("<html><head></head><body></body></html>");
        doc.getBody().insertAdjacentHTML("beforebegin", "<frameset><span>");
        assertEquals("<html><head></head><span></span><body></body></html>", JFiveParse.serialize(doc));

        doc = JFiveParse.parse("<html><head></head><body></body></html>");
        doc.getBody().insertAdjacentHTML("beforebegin", "<tr><td>x</td></tr>");
        assertEquals("<html><head></head>x<body></body></html>", JFiveParse.serialize(doc));

        doc = JFiveParse.parse("<html><head></head><body></body></html>");
        doc.getBody().insertAdjacentHTML("beforebegin", "<body class=y><p>x</p>");
        assertEquals("<html><head></head><p>x</p><body></body></html>", JFiveParse.serialize(doc));

        doc = JFiveParse.parse("<html><head></head><body></body></html>");
        doc.getBody().insertAdjacentHTML("beforebegin", "<title>t</title>");
        assertEquals("<html><head></head><title>t</title><body></body></html>", JFiveParse.serialize(doc));

        doc = JFiveParse.parse("<html><head></head><body></body></html>");
        doc.getBody().insertAdjacentHTML("beforebegin", "hello");
        assertEquals("<html><head></head>hello<body></body></html>", JFiveParse.serialize(doc));

        doc = JFiveParse.parse("<html><head></head><body></body></html>");
        doc.getBody().insertAdjacentHTML("afterend", "<p>a</p><p>b</p>");
        assertEquals("<html><head></head><body></body><p>a</p><p>b</p></html>", JFiveParse.serialize(doc));

        // a detached <html> element behaves the same
        var detachedHtml = new Element("html", Node.NAMESPACE_HTML);
        var detachedBody = new Element("body", Node.NAMESPACE_HTML);
        detachedHtml.appendChild(detachedBody);
        detachedBody.insertAdjacentHTML("beforebegin", "<p>x</p>");
        assertEquals("<html><p>x</p><body></body></html>", detachedHtml.getOuterHTML());

        // controls: innerHTML on <html> still manufactures head/body, non-html contexts and
        // insertAdjacentElement (no fragment parsing) are unaffected
        doc = JFiveParse.parse("<html><head></head><body></body></html>");
        doc.getDocumentElement().setInnerHTML("<p>x</p>");
        assertEquals("<html><head></head><body><p>x</p></body></html>", JFiveParse.serialize(doc));

        doc = JFiveParse.parse("<html><body><div></div></body></html>");
        doc.getBody().getFirstElementChild().insertAdjacentHTML("beforebegin", "<p>x</p>");
        assertEquals("<html><head></head><body><p>x</p><div></div></body></html>", JFiveParse.serialize(doc));

        doc = JFiveParse.parse("<html><head></head><body></body></html>");
        doc.getBody().insertAdjacentElement("beforebegin", new Element("p"));
        assertEquals("<html><head></head><p></p><body></body></html>", JFiveParse.serialize(doc));
    }

    @Test
    void insertChildrenAndMoveSemantics() {
        // C-53: insertChildren uses the exact index in the resulting child list, also when moving
        // an existing child; appendChild/insertBefore/insertAdjacentElement keep their semantics
        var parent = new Element("div");
        var a = new Element("a");
        var b = new Element("b");
        var c = new Element("c");
        var d = new Element("d");
        parent.appendChild(a);
        parent.appendChild(b);
        parent.appendChild(c);
        parent.appendChild(d);

        parent.insertChildren(3, b); // forward move: b lands exactly at index 3
        assertEquals("<div><a></a><c></c><d></d><b></b></div>", parent.getOuterHTML());

        parent = new Element("div");
        a = new Element("a");
        b = new Element("b");
        c = new Element("c");
        d = new Element("d");
        parent.appendChild(a);
        parent.appendChild(b);
        parent.appendChild(c);
        parent.appendChild(d);

        parent.insertChildren(1, d); // backward move
        assertEquals("<div><a></a><d></d><b></b><c></c></div>", parent.getOuterHTML());

        parent.insertChildren(0, d); // move to front
        assertEquals("<div><d></d><a></a><b></b><c></c></div>", parent.getOuterHTML());

        parent.insertChildren(2, new Element("x")); // new node lands exactly
        assertEquals("<div><d></d><a></a><x></x><b></b><c></c></div>", parent.getOuterHTML());

        // bounds: for a move the valid positions are 0..size-1, and a failed insert leaves the
        // tree unchanged
        var p2 = new Element("div");
        var a2 = new Element("a");
        var b2 = new Element("b");
        p2.appendChild(a2);
        p2.appendChild(b2);

        assertThrows(IndexOutOfBoundsException.class, () -> p2.insertChildren(2, a2));
        assertThrows(IndexOutOfBoundsException.class, () -> p2.insertChildren(-1, a2));
        assertEquals("<div><a></a><b></b></div>", p2.getOuterHTML());
        assertSame(p2, a2.getParentNode());

        p2.insertChildren(2, new Element("x")); // a new node can still be appended at position == size
        assertEquals("<div><a></a><b></b><x></x></div>", p2.getOuterHTML());

        // the doctype position check (C-35) is preserved on moves
        var doc = new Document();
        doc.appendChild(new DocumentType("html", null, null));
        doc.appendChild(new Element("html"));
        var doctype = doc.getDoctype();

        assertThrows(IllegalArgumentException.class, () -> doc.insertChildren(1, doctype));
        assertEquals("<!DOCTYPE html><html></html>", JFiveParse.serialize(doc));
        assertSame(doc, doctype.getParentNode());

        doc.insertChildren(0, doctype); // moving the doctype before the root element is fine
        assertEquals("<!DOCTYPE html><html></html>", JFiveParse.serialize(doc));

        // appendChild / insertBefore keep their move semantics
        parent = new Element("div");
        a = new Element("a");
        b = new Element("b");
        c = new Element("c");
        d = new Element("d");
        parent.appendChild(a);
        parent.appendChild(b);
        parent.appendChild(c);
        parent.appendChild(d);

        parent.appendChild(a); // move to end
        assertEquals("<div><b></b><c></c><d></d><a></a></div>", parent.getOuterHTML());

        parent.insertBefore(b, d); // move b before d
        assertEquals("<div><c></c><b></b><d></d><a></a></div>", parent.getOuterHTML());

        parent.insertBefore(a, c); // move a before c
        assertEquals("<div><a></a><c></c><b></b><d></d></div>", parent.getOuterHTML());

        parent.insertBefore(d, d); // no-op
        assertEquals("<div><a></a><c></c><b></b><d></d></div>", parent.getOuterHTML());

        // insertAdjacentElement("afterend", node) with a node already child of the same parent
        parent = new Element("div");
        a = new Element("a");
        b = new Element("b");
        c = new Element("c");
        parent.appendChild(a);
        parent.appendChild(b);
        parent.appendChild(c);

        c.insertAdjacentElement("afterend", a);
        assertEquals("<div><b></b><c></c><a></a></div>", parent.getOuterHTML());

        c.insertAdjacentElement("afterend", b);
        assertEquals("<div><c></c><b></b><a></a></div>", parent.getOuterHTML());

        a.insertAdjacentElement("afterend", a); // no-op
        assertEquals("<div><c></c><b></b><a></a></div>", parent.getOuterHTML());
    }

    @Test
    void replaceChildReportsNotAChildFirst() {
        // C-54
        var doc = new Document();
        doc.appendChild(new Element("html"));

        var e = assertThrows(IllegalArgumentException.class,
            () -> doc.replaceChild(new Element("div"), new Element("span")));
        assertEquals("The node to be replaced is not a child of this node", e.getMessage());

        // normal replace still works
        var div = new Element("div");
        var a = new Element("a");
        var b = new Element("b");
        div.appendChild(a);
        div.appendChild(b);
        div.replaceChild(new Element("x"), a);
        assertEquals("<div><x></x><b></b></div>", div.getOuterHTML());

        // replacing a node with itself is still a no-op
        div.replaceChild(b, b);
        assertEquals("<div><x></x><b></b></div>", div.getOuterHTML());
    }

    @Test
    void printOriginalTagCaseE20() {
        // E-20
        var d = JFiveParse.parse("<SVG><CIRCLE></CIRCLE></SVG>");
        var html = JFiveParse.serialize(d, Set.of(Option.PRINT_ORIGINAL_TAG_CASE));
        assertTrue(html.contains("<SVG>"));
        assertTrue(html.contains("<CIRCLE>"));

        var d2 = JFiveParse.parse("<MATH><MI>x</MI></MATH>");
        var html2 = JFiveParse.serialize(d2, Set.of(Option.PRINT_ORIGINAL_TAG_CASE));
        assertTrue(html2.contains("<MATH>"));
        assertTrue(html2.contains("<MI>"));

        var d3 = JFiveParse.parse("<DIV><SPAN></SPAN></DIV>");
        var html3 = JFiveParse.serialize(d3, Set.of(Option.PRINT_ORIGINAL_TAG_CASE));
        assertTrue(html3.contains("<DIV>"));
        assertTrue(html3.contains("<SPAN>"));

        var d4 = JFiveParse.parse("<svg><foreignobject></foreignobject></svg>");
        var html4 = JFiveParse.serialize(d4, Set.of(Option.PRINT_ORIGINAL_TAG_CASE));
        assertTrue(html4.contains("<foreignobject>"));
    }

    @Test
    void addInnerHTMLScriptingFlag() {
        // C-67: setInnerHTML/insertAdjacentHTML must parse the fragment with the
        // owning document's scripting flag
        var doc = JFiveParse.parse("<body><div id=t></div></body>", Set.of(Option.SCRIPTING_DISABLED));
        Element div = doc.getElementById("t");

        // scripting disabled: <noscript> content is parsed as markup
        div.setInnerHTML("<noscript><b>x</b></noscript>");
        Element noscript = (Element) div.getFirstChild();
        assertEquals("noscript", noscript.getNodeName());
        assertTrue(noscript.getFirstChild() instanceof Element);
        assertEquals("b", noscript.getFirstChild().getNodeName());

        // entity is decoded when scripting is disabled
        div.setInnerHTML("<noscript>a&lt;b</noscript>");
        Element noscript2 = (Element) div.getFirstChild();
        assertTrue(noscript2.getFirstChild() instanceof Text);
        assertEquals("a<b", ((Text) noscript2.getFirstChild()).getData());

        // insertAdjacentHTML inherits the flag too
        div.setInnerHTML("");
        div.insertAdjacentHTML("beforeend", "<noscript><b>x</b></noscript>");
        Element noscript3 = (Element) div.getFirstChild();
        assertTrue(noscript3.getFirstChild() instanceof Element);
        assertEquals("b", noscript3.getFirstChild().getNodeName());

        // scripting enabled (default): <noscript> content stays raw text
        var docEnabled = JFiveParse.parse("<body><div id=t></div></body>");
        Element divEnabled = docEnabled.getElementById("t");
        divEnabled.setInnerHTML("<noscript><b>x</b></noscript>");
        Element noscriptEnabled = (Element) divEnabled.getFirstChild();
        assertTrue(noscriptEnabled.getFirstChild() instanceof Text);
        assertEquals("<b>x</b>", ((Text) noscriptEnabled.getFirstChild()).getData());

        // detached element: keeps the default (scripting enabled)
        var detached = new Element("div");
        detached.setInnerHTML("<noscript><b>x</b></noscript>");
        Element noscriptDetached = (Element) detached.getFirstChild();
        assertTrue(noscriptDetached.getFirstChild() instanceof Text);
    }

    private static void assertElementConstructorMessage(String expectedMessage, Runnable constructor) {
        var exception = assertThrows(IllegalArgumentException.class, constructor::run);
        assertEquals(expectedMessage, exception.getMessage());
    }

    @Test
    void elementConstructorValidation() {
        // C-22
        assertElementConstructorMessage("Tag name ('div>x') is not valid",
                () -> new Element("div>x"));
        assertThrows(IllegalArgumentException.class, () -> new Element("a b"));
        assertThrows(IllegalArgumentException.class, () -> new Element("1a"));
        assertThrows(IllegalArgumentException.class, () -> new Element("div/"));
        assertThrows(IllegalArgumentException.class, () -> new Element("=x"));
        assertThrows(IllegalArgumentException.class, () -> new Element("div class=\"x\""));
        assertThrows(IllegalArgumentException.class, () -> new Element("img src=x onerror=alert(1)"));
        assertThrows(IllegalArgumentException.class, () -> new Element("a\u0000b"));
        assertThrows(IllegalArgumentException.class, () -> new Element(" "));
        assertThrows(IllegalArgumentException.class, () -> new Element("\t"));
        assertThrows(IllegalArgumentException.class, () -> new Element("a\nb"));
        assertThrows(IllegalArgumentException.class, () -> new Element("a\u000Cb"));
        assertThrows(IllegalArgumentException.class, () -> new Element("a/b"));
        assertThrows(IllegalArgumentException.class, () -> new Element(""));
        assertThrows(IllegalArgumentException.class, () -> new Element("x y", Node.NAMESPACE_SVG));
        assertThrows(IllegalArgumentException.class, () -> new Element("x>y", Node.NAMESPACE_MATHML, new Attributes()));

        assertEquals("DIV", new Element("div").getTagName());
        assertEquals("div", new Element("div").getNodeName());
        assertEquals("DIV", new Element("DiV").getTagName());
        assertEquals("my-widget", new Element("my-widget").getNodeName());
        assertEquals("linearGradient", new Element("linearGradient", Node.NAMESPACE_SVG).getTagName());
        assertEquals("<a@b></a@b>", new Element("a@b").getOuterHTML());
        assertEquals("<x-y></x-y>", new Element("x-y").getOuterHTML());
        assertEquals("x-y.z", new Element("x-y.z").getNodeName());
        assertEquals("a:b", new Element("a:b", "urn:x").getNodeName());
        assertEquals("foreignobject", new Element("foreignObject").getNodeName());

        var custom = new Element("my-widget");
        custom.appendChild(new Text("hi"));
        var reparsed = JFiveParse.parse(custom.getOuterHTML()).getBody().getFirstElementChild();
        assertTrue(reparsed.isEqualNode(custom));
    }

    @Test
    void documentTypeConstructorValidation() {
        // C-23
        assertThrows(IllegalArgumentException.class, () -> new DocumentType("a>b", null, null));
        assertThrows(IllegalArgumentException.class, () -> new DocumentType("a b", null, null));
        assertThrows(IllegalArgumentException.class, () -> new DocumentType("a\tb", null, "t"));
        assertThrows(IllegalArgumentException.class, () -> new DocumentType("a\nb", null, null));
        assertThrows(IllegalArgumentException.class, () -> new DocumentType("a\u000Cb", null, null));
        assertThrows(IllegalArgumentException.class, () -> new DocumentType("a\rb", null, null));
        assertThrows(IllegalArgumentException.class, () -> new DocumentType("a\u0000b", null, null));

        assertEquals("", new DocumentType(null, null, null).getName());
        assertEquals("", new DocumentType("", null, null).getName());
        assertEquals("html", new DocumentType("html", null, null).getName());
        assertEquals("a/b", new DocumentType("a/b", null, null).getName());
        assertEquals("a=b", new DocumentType("a=b", null, null).getName());


        var parsed = JFiveParse.parse(
                "<!DOCTYPE html PUBLIC \"-//W3C//DTD HTML 4.01//EN\" \"http://www.w3.org/TR/html4/strict.dtd\">"
                        + "<html><head></head><body>x</body></html>");
        assertEquals("html", parsed.getDoctype().getName());
        assertEquals("html", ((DocumentType) parsed.getDoctype().cloneNode(true)).getName());
        assertEquals("", JFiveParse.parse("<!doctype><html></html>").getDoctype().getName());

        var doc = JFiveParse.parse("<html><head></head><body>x</body></html>");
        doc.setDoctype(new DocumentType("html", null, null));
        var serialized = JFiveParse.serialize(doc);
        assertEquals("<!DOCTYPE html><html><head></head><body>x</body></html>", serialized);
        assertEquals("html", JFiveParse.parse(serialized).getDoctype().getName());

        var doc2 = JFiveParse.parse("<html><head></head><body>x</body></html>");
        doc2.setDoctype(new DocumentType("a/b=c", null, null));
        assertEquals("a/b=c", JFiveParse.parse(JFiveParse.serialize(doc2)).getDoctype().getName());
    }

    @Test
    void printOriginalAttributesCaseKeepsCanonicalNamespacePrefixes() {
        // E-16: PRINT_ORIGINAL_ATTRIBUTES_CASE must not drop the canonical namespace prefixes
        //       issue valid only for programmatically generated elements
        var svg = new Element("svg", Node.NAMESPACE_SVG);
        svg.setAttributeNS(Node.NAMESPACE_XLINK, "href", "#a");

        assertEquals("<svg xlink:href=\"#a\"></svg>", JFiveParse.serialize(svg));
        assertEquals("<svg xlink:href=\"#a\"></svg>",
                JFiveParse.serialize(svg, Set.of(Option.PRINT_ORIGINAL_ATTRIBUTES_CASE)));

        var reparsed = JFiveParse.parse(
                JFiveParse.serialize(svg, Set.of(Option.PRINT_ORIGINAL_ATTRIBUTES_CASE)));
        var reparsedSvg = reparsed.getElementsByTagName("svg").get(0);
        assertEquals("#a", reparsedSvg.getAttributeNS(Node.NAMESPACE_XLINK, "href"));

        // xml: prefix
        var div = new Element("div", Node.NAMESPACE_HTML);
        div.setAttributeNS(Node.NAMESPACE_XML, "lang", "en");
        assertEquals("<div xml:lang=\"en\"></div>",
                JFiveParse.serialize(div, Set.of(Option.PRINT_ORIGINAL_ATTRIBUTES_CASE)));

        // xmlns: prefix
        var div2 = new Element("div", Node.NAMESPACE_HTML);
        div2.setAttributeNS(Node.NAMESPACE_XMLNS, "xmlns:foo", "http://example.com");
        assertEquals("<div xmlns:foo=\"http://example.com\"></div>",
                JFiveParse.serialize(div2, Set.of(Option.PRINT_ORIGINAL_ATTRIBUTES_CASE)));
    }

    @Test
    void setAttributeNSQualifiedNameValidation() {
        // C-31
        // https://dom.spec.whatwg.org/#validate-and-extract
        var div = new Element("div");
        assertThrows(IllegalArgumentException.class, () -> div.setAttributeNS(null, ":x", "v"));
        assertThrows(IllegalArgumentException.class, () -> div.setAttributeNS(Node.NAMESPACE_XLINK, ":x", "v"));
        assertThrows(IllegalArgumentException.class, () -> div.setAttributeNS(Node.NAMESPACE_XLINK, "a:", "v"));
        assertThrows(IllegalArgumentException.class, () -> div.setAttributeNS(Node.NAMESPACE_XLINK, "", "v"));
        assertThrows(IllegalArgumentException.class, () -> div.setAttributeNS(null, "a:b", "v"));

        assertFalse(div.hasAttributes());
        assertEquals("<div></div>", div.getOuterHTML());

        // multiple colons are accepted: only the first ':' separates the prefix from the local name
        var ok = new Element("div");
        ok.setAttributeNS(Node.NAMESPACE_XLINK, "xlink:href", "urn:1");
        ok.setAttributeNS("urn:x", "a:b:c", "v1");
        ok.setAttributeNS("urn:x", "a::b", "v2");
        ok.setAttributeNS("urn:x", "plain", "v3");
        ok.setAttribute("p:q:r", "v4");
        ok.setAttributeNS("urn:x", "a:b:", "v5");

        var multiColon = ok.getAttributeNodeNS("urn:x", "b:c");
        assertNotNull(multiColon);
        assertEquals("a", multiColon.getPrefix());
        assertEquals("b:c", multiColon.getLocalName());
        assertEquals("a:b:c", multiColon.getName());

        var doubleColon = ok.getAttributeNodeNS("urn:x", ":b");
        assertNotNull(doubleColon);
        assertEquals("a", doubleColon.getPrefix());
        assertEquals(":b", doubleColon.getLocalName());
        assertEquals("a::b", doubleColon.getName());

        var trailingColon = ok.getAttributeNodeNS("urn:x", "b:");
        assertNotNull(trailingColon);
        assertEquals("a", trailingColon.getPrefix());
        assertEquals("b:", trailingColon.getLocalName());
        assertEquals("a:b:", trailingColon.getName());

        assertEquals("<div xlink:href=\"urn:1\" a:b:c=\"v1\" a::b=\"v2\" plain=\"v3\" p:q:r=\"v4\" a:b:=\"v5\"></div>", ok.getOuterHTML());


        var reparsed = JFiveParse.parse(ok.getOuterHTML()).getElementsByTagName("div").get(0);
        assertEquals("v1", reparsed.getAttribute("a:b:c"));
        assertEquals("v2", reparsed.getAttribute("a::b"));
        assertEquals("v4", reparsed.getAttribute("p:q:r"));
        assertEquals("v5", reparsed.getAttribute("a:b:"));

        // the HTML serializer normalizes the known namespaces to their conventional prefix:
        // an attribute in the XLink namespace is always serialized as "xlink:" + local name,
        // whatever prefix was used in the qualified name (same as browsers)
        var xlink = new Element("div");
        xlink.setAttributeNS(Node.NAMESPACE_XLINK, "a:b:c", "v");
        assertEquals("<div xlink:b:c=\"v\"></div>", xlink.getOuterHTML());
    }

    @Test
    void processingInstructionSetDataValidatesCloseTag() {
        // C-39
        // setData must reject "?>" like the constructor does: otherwise the serializer
        // would write it verbatim and the output would re-parse as extra sibling nodes.
        var pi = new ProcessingInstruction("target", "initial");
        assertThrows(IllegalArgumentException.class, () -> pi.setData("data?>injected"));
        assertThrows(IllegalArgumentException.class, () -> pi.setData("?>"));
        assertThrows(IllegalArgumentException.class, () -> pi.setData("a?>b?>c"));
        assertThrows(IllegalArgumentException.class, () -> pi.setTextContent("data?>injected"));

        // the data is unchanged after a rejected set
        assertEquals("initial", pi.getData());

        // data without "?>" is accepted and serializes
        pi.setData("some data");
        assertEquals("<?target some data?>", JFiveParse.serialize(pi));

        // cloneNode preserves the data
        var clone = (ProcessingInstruction) pi.cloneNode(false);
        assertEquals("some data", clone.getData());
        assertEquals(JFiveParse.serialize(pi), JFiveParse.serialize(clone));
    }

    @Test
    void classAndIdLookupsMustNotMatchCaseOnForeignElements() {
        // B-42
        var svgRectId = new Element("rect", Node.NAMESPACE_SVG);
        svgRectId.setAttribute("ID", "myid");
        assertFalse(svgRectId.matches("#myid"));
        // controls: attribute selectors keep their case-insensitive name matching on foreign elements
        assertTrue(svgRectId.matches("[id]"));
        assertTrue(svgRectId.matches("[ID]"));

        var mi = new Element("mi", Node.NAMESPACE_MATHML);
        mi.setAttribute("CLASS", "c");
        assertFalse(mi.matches(".c"));
        assertTrue(mi.matches("[class]"));
        assertTrue(mi.matches("[class~=c]"));

        var svgRectClass = new Element("rect", Node.NAMESPACE_SVG);
        svgRectClass.setAttribute("CLASS", "c");
        assertFalse(svgRectClass.matches(".c"));

        // controls: lowercase attribute names still match, HTML elements are unaffected
        var svgRectLowerCase = new Element("rect", Node.NAMESPACE_SVG);
        svgRectLowerCase.setAttribute("class", "c");
        assertTrue(svgRectLowerCase.matches(".c"));
        var div = new Element("div");
        div.setAttributeNS(null, "ID", "myid");
        assertFalse(div.matches("#myid"));

        // selector builder
        assertFalse(Selector.select().id("myid").toMatcher().matcher.test(svgRectId, svgRectId));
        assertFalse(Selector.select().hasClass("c").toMatcher().matcher.test(mi, mi));
        assertTrue(Selector.select().attr("class").toMatcher().matcher.test(mi, mi));

        // getElementById and the W3CDom path
        var doc = JFiveParse.parse("<svg><rect id=\"r1\"></rect></svg>");
        var svg = (Element) doc.getElementById("r1").getParentNode();
        var rect = new Element("rect", Node.NAMESPACE_SVG);
        rect.setAttribute("ID", "myid");
        svg.appendChild(rect);
        assertNull(doc.getElementById("myid"));

        var w3c = W3CDom.toW3CDocument(doc);
        assertEquals(0, W3CDom.getAllNodesMatching(w3c, W3CDom.W3CDomSelector.parseSelector("#myid")).count());
        assertEquals(2, W3CDom.getAllNodesMatching(w3c, W3CDom.W3CDomSelector.parseSelector("[id]")).count());

        var rect2 = new Element("rect", Node.NAMESPACE_SVG);
        rect2.setAttribute("id", "myid2");
        svg.appendChild(rect2);
        assertNotNull(doc.getElementById("myid2"));
    }


    @Test
    void printOriginalAttributesCasePreservedForLowercaseForeignAttrs() {
        // E-22
        var opts = Set.of(Option.PRINT_ORIGINAL_ATTRIBUTES_CASE);

        // lowercase SVG attributes: original case must be preserved
        var d1 = JFiveParse.parse("<svg viewbox='1' preserveaspectratio='x'></svg>", opts);
        var h1 = JFiveParse.serialize(d1, opts);
        assertTrue(h1.contains("viewbox="));
        assertTrue(h1.contains("preserveaspectratio="));

        // uppercase SVG attribute: original case must be preserved (was already working)
        var d2 = JFiveParse.parse("<svg VIEWBOX='1'></svg>", opts);
        var h2 = JFiveParse.serialize(d2, opts);
        assertTrue(h2.contains("VIEWBOX="));

        // lowercase MathML attribute
        var d3 = JFiveParse.parse("<math definitionurl='x'></math>", opts);
        var h3 = JFiveParse.serialize(d3, opts);
        assertTrue(h3.contains("definitionurl="));

        // default serialization must still use the corrected names
        var d4 = JFiveParse.parse("<svg viewbox='1'></svg>");
        assertTrue(JFiveParse.serialize(d4).contains("viewBox="));

        // mixed case input that already matches the corrected name
        var d5 = JFiveParse.parse("<svg viewBox='1'></svg>", opts);
        assertTrue(JFiveParse.serialize(d5, opts).contains("viewBox="));

        // regular HTML attributes are never adjusted and must be unaffected
        var d6 = JFiveParse.parse("<div id='a' class='b'></div>", opts);
        var h6 = JFiveParse.serialize(d6, opts);
        assertTrue(h6.contains("id=") && h6.contains("class="));
    }

    @Test
    void getElementsByTagNameNSMatchesLocalNameNotQualifiedName() {
        // C-58: getElementsByTagNameNS must match on the local name, not the qualified name.
        // issue appear only for programmatically created prefixed elements
        var parent = new Element("div");
        var child = new Element("a:foo", "http://x");
        parent.appendChild(child);

        assertEquals(List.of(child), parent.getElementsByTagNameNS("http://x", "foo"));
        assertEquals(List.of(), parent.getElementsByTagNameNS("http://x", "a:foo"));
        assertEquals(List.of(), parent.getElementsByTagNameNS("http://y", "foo"));
        assertEquals(List.of(child), parent.getElementsByTagNameNS("*", "foo"));
        assertEquals(List.of(child), parent.getElementsByTagNameNS("http://x", "*"));
        var plain = new Element("bar", "http://x");
        parent.appendChild(plain);
        assertEquals(List.of(plain), parent.getElementsByTagNameNS("http://x", "bar"));
    }

    @Test
    void disableInTableTextFosterParentingStillReconstructsFormattingElements() {
        // E-23
        var opt = Set.of(Option.DISABLE_IN_TABLE_TEXT_FOSTER_PARENTING);
        var doc = JFiveParse.parse("<body><b><i>x</b><table>y<tr><td>z</td></tr></table></body>", opt);
        var html = JFiveParse.serialize(doc.getBody());
        assertEquals("<body><b><i>x</i></b><table><i>y</i><tbody><tr><td>z</td></tr></tbody></table></body>", html);
    }

    @Test
    void doctypeOrderCheck() {
        // C-35: doctype must stay before every element

        // replaceChild: doctype after the root element
        Document doc1 = new Document();
        doc1.appendChild(new Element("html"));
        Comment comment1 = new Comment("c");
        doc1.appendChild(comment1); // [html, comment]
        assertThrows(IllegalArgumentException.class,
                () -> doc1.replaceChild(new DocumentType("html", null, null), comment1));
        assertEquals(2, doc1.getChildCount());
        assertInstanceOf(Comment.class, doc1.getChildNodes().get(1));

        // replaceChild: moving doctype after the root element
        Document doc2 = new Document();
        DocumentType dt2 = new DocumentType("html", null, null);
        doc2.appendChild(dt2);
        doc2.appendChild(new Element("html"));
        Comment comment2 = new Comment("c");
        doc2.appendChild(comment2); // [dt, html, comment]
        assertThrows(IllegalArgumentException.class, () -> doc2.replaceChild(dt2, comment2));
        assertEquals(3, doc2.getChildCount());
        assertSame(dt2, doc2.getChildNodes().get(0));

        // insertBefore: element before a doctype
        Document doc3 = new Document();
        DocumentType dt3 = new DocumentType("html", null, null);
        doc3.appendChild(dt3); // [dt]
        assertThrows(IllegalArgumentException.class, () -> doc3.insertBefore(new Element("html"), dt3));
        assertEquals(1, doc3.getChildCount());
        assertSame(dt3, doc3.getChildNodes().get(0));

        // insertChildren: element before a doctype
        Document doc4 = new Document();
        doc4.appendChild(new DocumentType("html", null, null));
        doc4.appendChild(new Comment("c")); // [dt, comment]
        assertThrows(IllegalArgumentException.class, () -> doc4.insertChildren(0, new Element("html")));
        assertEquals(2, doc4.getChildCount());

        // same parent move of an element before a doctype
        Document doc5 = new Document();
        DocumentType dt5 = new DocumentType("html", null, null);
        doc5.appendChild(dt5);
        Element html5 = new Element("html");
        doc5.appendChild(html5); // [dt, html]
        assertThrows(IllegalArgumentException.class, () -> doc5.insertBefore(html5, dt5));
        assertEquals(2, doc5.getChildCount());
        assertSame(dt5, doc5.getChildNodes().get(0));
        assertSame(html5, doc5.getChildNodes().get(1));

        // valid check
        // replaceChild with doctype before the root element
        Document doc6 = new Document();
        Comment comment6 = new Comment("c");
        doc6.appendChild(comment6);
        doc6.appendChild(new Element("html")); // [comment, html]
        DocumentType dt6 = new DocumentType("html", null, null);
        assertDoesNotThrow(() -> doc6.replaceChild(dt6, comment6));
        assertSame(dt6, doc6.getChildNodes().get(0));
        assertEquals(2, doc6.getChildCount());

        // element after doctype
        Document doc7 = new Document();
        doc7.appendChild(new DocumentType("html", null, null)); // [dt]
        assertDoesNotThrow(() -> doc7.appendChild(new Element("html")));

        // element after doctype
        Document doc8 = new Document();
        doc8.appendChild(new DocumentType("html", null, null));
        Comment comment8 = new Comment("c");
        doc8.appendChild(comment8); // [dt, comment]
        Element el8 = new Element("html");
        assertDoesNotThrow(() -> doc8.replaceChild(el8, comment8));
        assertSame(el8, doc8.getChildNodes().get(1));
    }


    @Test
    void setOwnerElementMustNotCorruptState() {
        // C-38
        // failed construction must not corrupt the owners
        Attributes shared = new Attributes();
        AttributeNode a = new AttributeNode("a", "1");
        shared.put(a);
        Element e1 = new Element("div", Node.NAMESPACE_HTML, shared);
        assertThrows(IllegalStateException.class, () -> new Element("span", Node.NAMESPACE_HTML, shared));
        assertSame(e1, a.getOwnerElement());
        assertSame(e1, shared.ownerElement);
        // attribute must not get a phantom owner
        e1.setAttribute("b", "2");
        assertSame(e1, shared.get("b").getOwnerElement());
        // attribute must not be shared between elements
        Attributes empty = new Attributes();
        Element e2 = new Element("div", Node.NAMESPACE_HTML, empty);
        assertThrows(IllegalStateException.class, () -> new Element("span", Node.NAMESPACE_HTML, empty));
        assertSame(e2, empty.ownerElement);
    }

    @Test
    void checkSetHeadAndBody() {
        // C-20
        for (Element root : List.of(new Element("div"), new Element("svg", Node.NAMESPACE_SVG),
                new Element("html", Node.NAMESPACE_SVG))) {
            Document doc = new Document();
            doc.appendChild(root);
            Element head = new Element("head");
            Element body = new Element("body");
            root.appendChild(head);
            root.appendChild(body);

            assertNull(doc.getHead());
            assertNull(doc.getBody());

            Element newBody = new Element("body");
            assertThrows(IllegalStateException.class, () -> doc.setBody(newBody));
            assertNull(newBody.getParentNode());
            assertEquals(2, root.getChildCount());
            assertSame(head, root.getChildNodes().get(0));
            assertSame(body, root.getChildNodes().get(1));
        }

        Document doc = new Document();
        Element html = new Element("html");
        doc.appendChild(html);
        html.appendChild(new Element("body", Node.NAMESPACE_SVG));
        html.appendChild(new Element("frameset", Node.NAMESPACE_SVG));
        Element container = new Element("div");
        container.appendChild(new Element("body"));
        html.appendChild(container);

        assertNull(doc.getBody());

        Element frameset = new Element("frameset");
        doc.setBody(frameset);
        assertSame(frameset, doc.getBody());
        assertSame(html, frameset.getParentNode());

        Element body = new Element("body");
        doc.setBody(body);
        assertSame(body, doc.getBody());
        assertSame(html, body.getParentNode());
        assertNull(frameset.getParentNode());

        int childCount = html.getChildCount();
        for (Element invalid : List.of(new Element("div"), new Element("body", Node.NAMESPACE_SVG),
                new Element("frameset", "urn:x"))) {
            assertThrows(IllegalArgumentException.class, () -> doc.setBody(invalid));
            assertNull(invalid.getParentNode());
            assertSame(body, doc.getBody());
            assertEquals(childCount, html.getChildCount());
        }
    }

    @Test
    void elementConstructorNamespaceValidation() {
        // C-59: public constructors must apply the DOM namespace validation rules
        assertElementConstructorMessage("The namespace URI provided ('') is not valid for the qualified name provided ('a:b').",
                () -> new Element("a:b", null));
        assertElementConstructorMessage("The namespace URI provided ('') is not valid for the qualified name provided ('a:b').",
                () -> new Element("a:b", ""));
        assertElementConstructorMessage("The namespace URI provided ('http://x') is not valid for the qualified name provided ('xml:foo').",
                () -> new Element("xml:foo", "http://x"));
        assertElementConstructorMessage("The namespace URI provided ('http://x') is not valid for the qualified name provided ('xmlns:foo').",
                () -> new Element("xmlns:foo", "http://x"));
        assertElementConstructorMessage("The namespace URI provided ('') is not valid for the qualified name provided ('xmlns').",
                () -> new Element("xmlns", null));
        assertElementConstructorMessage("The namespace URI provided ('http://www.w3.org/2000/xmlns/') is not valid for the qualified name provided ('foo').",
                () -> new Element("foo", Node.NAMESPACE_XMLNS));
        assertElementConstructorMessage("The namespace URI provided ('http://www.w3.org/2000/xmlns/') is not valid for the qualified name provided ('foo:bar').",
                () -> new Element("foo:bar", Node.NAMESPACE_XMLNS));
        assertElementConstructorMessage("The local name '' of the qualified name 'a:' is not valid",
                () -> new Element("a:", "urn:x"));
        assertElementConstructorMessage("The namespace URI provided ('') is not valid for the qualified name provided ('a:b').",
                () -> new Element("a:b", null, new Attributes()));

        assertEquals("a:b", new Element("a:b").getNodeName());
        assertEquals("a:b", new Element("a:b", "urn:x").getNodeName());
        assertEquals("xml:foo", new Element("xml:foo", Node.NAMESPACE_XML).getNodeName());
        assertEquals("my:foo", new Element("my:foo", Node.NAMESPACE_XML).getNodeName());
        assertEquals("xml", new Element("xml", "urn:x").getNodeName());
        assertEquals("xmlns", new Element("xmlns", Node.NAMESPACE_XMLNS).getNodeName());
        assertEquals("xmlns:foo", new Element("xmlns:foo", Node.NAMESPACE_XMLNS).getNodeName());
    }

    @Test
    void checkSetAttributeNSXmlnsNamespaceConsistency() {
        // C-34
        var div = new Element("div");
        var foreignPrefix = assertThrows(IllegalArgumentException.class,
                () -> div.setAttributeNS(Node.NAMESPACE_XMLNS, "foo:bar", "v"));
        assertEquals("The namespace URI provided ('http://www.w3.org/2000/xmlns/') is not valid for the qualified name provided ('foo:bar').",
                foreignPrefix.getMessage());
        assertThrows(IllegalArgumentException.class, () -> div.setAttributeNS(Node.NAMESPACE_XMLNS, "p", "v"));
        var reservedName = assertThrows(IllegalArgumentException.class,
                () -> div.setAttributeNS("urn:x", "xmlns", "v"));
        assertEquals("The namespace URI provided ('urn:x') is not valid for the qualified name provided ('xmlns').",
                reservedName.getMessage());
        assertThrows(IllegalArgumentException.class, () -> div.setAttributeNS("urn:x", "xmlns:foo", "v"));
        var nullNamespace = assertThrows(IllegalArgumentException.class,
                () -> div.setAttributeNS(null, "xmlns", "v"));
        assertEquals("The namespace URI provided ('') is not valid for the qualified name provided ('xmlns').",
                nullNamespace.getMessage());
        assertThrows(IllegalArgumentException.class, () -> new AttributeNode("foo:bar", "v", Node.NAMESPACE_XMLNS));
        assertFalse(div.hasAttributes());

        div.setAttributeNS(Node.NAMESPACE_XMLNS, "xmlns", "http://x");
        div.setAttributeNS(Node.NAMESPACE_XMLNS, "xmlns:foo", "http://x");
        div.setAttributeNS(Node.NAMESPACE_XML, "my:lang", "en");
        assertEquals("http://x", div.getAttributeNS(Node.NAMESPACE_XMLNS, "xmlns"));
        assertEquals("http://x", div.getAttributeNS(Node.NAMESPACE_XMLNS, "foo"));
        assertEquals("en", div.getAttributeNS(Node.NAMESPACE_XML, "lang"));

        var plain = new Element("div");
        assertDoesNotThrow(() -> plain.setAttribute("xmlns:foo", "http://x"));
        assertEquals("http://x", plain.getAttribute("xmlns:foo"));
    }

    @Test
    void builderMustValidateItsArguments() {
        // B-20
        Document doc = JFiveParse.parse("<p id=p1 class=a></p>");
        Element p = doc.getElementById("p1");

        assertAll(
                () -> assertEquals("element name must not be null",
                        assertThrows(NullPointerException.class, () -> Selector.select().element(null)).getMessage()),
                () -> assertEquals("attribute name must not be null",
                        assertThrows(NullPointerException.class, () -> Selector.select().attr(null)).getMessage()),
                () -> assertEquals("attribute name must not be null",
                        assertThrows(NullPointerException.class, () -> Selector.select().attrValEq(null, "v")).getMessage()),
                () -> assertEquals("attribute value must not be null",
                        assertThrows(NullPointerException.class, () -> Selector.select().attrValEq("id", null)).getMessage()),
                () -> assertThrows(NullPointerException.class, () -> Selector.select().attrValInList("class", null)),
                () -> assertThrows(NullPointerException.class, () -> Selector.select().attrValStartWith("id", null)),
                () -> assertThrows(NullPointerException.class, () -> Selector.select().attrValEndWith("id", null)),
                () -> assertThrows(NullPointerException.class, () -> Selector.select().attrValContains("id", null)),
                () -> assertThrows(NullPointerException.class, () -> Selector.select().id(null)),
                () -> assertEquals("class token must not be null",
                        assertThrows(NullPointerException.class, () -> Selector.select().hasClass(null)).getMessage()),
                () -> assertThrows(IllegalArgumentException.class, () -> Selector.select().element("div span")),
                () -> assertThrows(IllegalArgumentException.class, () -> Selector.select().attr("data x")),
                () -> assertThrows(IllegalArgumentException.class, () -> Selector.select().hasClass("a b")),
                () -> assertThrows(IllegalArgumentException.class, () -> Selector.select().element("")),
                () -> assertThrows(IllegalArgumentException.class, () -> Selector.select().attr("")),
                () -> assertThrows(IllegalArgumentException.class, () -> Selector.select().hasClass("")),
                () -> assertThrows(NullPointerException.class, () -> Selector.select(null)),
                () -> assertThrows(NullPointerException.class, () -> W3CDom.select(null)),
                () -> assertEquals(List.of(p), doc.getAllNodesMatching(Selector.select().element("p").toMatcher())),
                () -> assertEquals(List.of(p), doc.getAllNodesMatching(Selector.select().id("p1").toMatcher())),
                () -> assertEquals(List.of(p), doc.getAllNodesMatching(Selector.select().hasClass("a").toMatcher())),
                () -> assertEquals(List.of(p), doc.getAllNodesMatching(Selector.select().attrValEq("id", "p1").toMatcher())),
                () -> assertTrue(doc.getAllNodesMatching(Selector.select().id("p 1").toMatcher()).isEmpty()),
                () -> assertDoesNotThrow(() -> Selector.select().attrValEq("id", "").toMatcher()),
                () -> assertDoesNotThrow(() -> Selector.select().attrValInList("class", "").toMatcher()));
    }

    @Test
    void combinatorAsFirstCallThrows() {
        // B-47
        assertThrows(IllegalStateException.class, () -> Selector.select().withDescendant());
        assertThrows(IllegalStateException.class, () -> Selector.select().withChild());
        assertThrows(IllegalStateException.class, () -> Selector.select().nextSibling());
        assertThrows(IllegalStateException.class, () -> Selector.select().subsequentSibling());
    }
}
