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

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NodeTest {

    final Parser parser = new Parser();

    @Test
    void getElementById() {
        Document doc = parser.parse("<div>1</div><div id=myid>2</div><div>3</div>");
        assertNotNull(doc.getElementById("myid"));
        assertEquals("2", doc.getElementById("myid").getTextContent());
    }


    @Test
    void getElementByIdNotFound() {
        Document doc = parser.parse("<div>1</div><div id=myid>2</div><div>3</div>");
        assertNull(doc.getElementById("myid2"));
    }

    @Test
    void nodeSibling() {
        Document doc = parser.parse("<div>1</div><div id=myid>2</div><div>3</div>");
        Element e = doc.getElementById("myid");
        Element eAfter = (Element) e.parentNode.getChildNodes().get(2);
        assertNotNull(e);
        Node parent = e.getParentNode();

        assertSame(parent.getChildNodes().get(0), e.getPreviousSibling());
        assertSame(parent.getChildNodes().get(0), e.getPreviousElementSibling());
        assertSame(parent.getChildNodes().get(2), e.getNextSibling());
        assertSame(parent.getChildNodes().get(2), e.getNextElementSibling());

        assertSame(parent.getChildNodes().get(2), parent.getLastChild());
        assertSame(parent.getChildNodes().get(2), parent.getLastElementChild());

        assertSame(parent.getChildNodes().get(0), parent.getFirstChild());
        assertSame(parent.getChildNodes().get(0), parent.getFirstElementChild());

        assertSame(e, eAfter.getPreviousElementSibling());
        assertSame(e, eAfter.getPreviousSibling());

        assertNull(eAfter.getNextSibling());
        assertNull(eAfter.getNextElementSibling());
    }

    @Test
    void nodeSibling2() {
        Document doc = parser.parse("<div>1</div>text1<div id=myid>2</div>text2<div>3</div>");
        Element e = doc.getElementById("myid");
        var siblings = e.getParentNode().getChildNodes();
        assertSame(siblings.get(3), e.getNextSibling());
        assertSame(siblings.get(4), e.getNextElementSibling());

        assertSame(siblings.get(3), siblings.get(4).getPreviousSibling());
        assertSame(siblings.get(2), siblings.get(4).getPreviousElementSibling());

        assertNull(siblings.get(0).getPreviousSibling());
        assertNull(siblings.get(0).getPreviousElementSibling());
        assertNull(siblings.get(4).getNextSibling());
        assertNull(siblings.get(4).getNextElementSibling());
    }

    @Test
    void innerAndOuterHtml() {
        Document doc = parser.parse("<div>1</div><div id=myid>2</div><div>3</div>");
        Element e = doc.getElementById("myid");
        assertEquals("2", e.getInnerHTML());
        assertEquals("<div id=\"myid\">2</div>", e.getOuterHTML());
        assertEquals("<div id=myid>2</div>", e.getOuterHTML(EnumSet.of(Option.PRINT_ORIGINAL_ATTRIBUTE_QUOTE)));
    }

    @Test
    void getElementsByTagName() {
        Document doc = parser.parse("<div>1</div><span id=myid>2</span><div>3</div>");
        assertEquals(2, doc.getElementsByTagName("div").size());
        assertEquals(1, doc.getElementsByTagName("span").size());

        assertEquals(2, doc.getElementsByTagNameNS(Node.NAMESPACE_HTML, "div").size());
        assertEquals(1, doc.getElementsByTagNameNS(Node.NAMESPACE_HTML, "span").size());

        assertEquals(0, doc.getElementsByTagNameNS(Node.NAMESPACE_SVG, "div").size());
        assertEquals(0, doc.getElementsByTagNameNS(Node.NAMESPACE_SVG, "span").size());
    }

    @Test
    void replaceChild() {
        Document doc = parser.parse("<div id=myid>1<span>2</span><div>3</div></div>");
        Element e = doc.getElementById("myid");
        Node last = e.getChildNodes().get(2);
        Node newNode = new Element("span");
        e.replaceChild(newNode, last);

        assertNull(last.getParentNode());
        assertSame(newNode, e.getChildNodes().get(2));
    }

    @Test
    void insertBeforeChild() {
        Document doc = parser.parse("<div id=myid>1<span>2</span><div>3</div></div>");
        Element e = doc.getElementById("myid");
        Node last = e.getChildNodes().get(2);
        Node newNode = new Element("span");
        e.insertBefore(newNode, last);

        assertSame(newNode, e.getChildNodes().get(2));
        assertSame(last, e.getChildNodes().get(3));
        assertSame(e, newNode.getParentNode());
    }

    private static List<String> asList(DOMTokenList t) {
        var r = new ArrayList<String>();
        t.forEach(r::add);
        return r;
    }

    @Test
    void testClassAddAll() {
        Element div = new Element("div");
        div.setAttribute("class", "foo");

        boolean someAdded = div.getClassList().add("foo", "bar", "baz");

        assertTrue(someAdded);
        assertEquals(List.of("foo", "bar", "baz"), asList(div.getClassList()));
        assertEquals("foo bar baz", div.getAttribute("class"));
    }

    @Test
    void testClass() {
        Document doc = parser.parse("<div id=myid class=></div>");
        Element e = doc.getElementById("myid");
        assertEquals("", e.getClassName());
        assertTrue(e.getClassList().isEmpty());

        e.getClassList().add("plop");

        assertEquals("plop", e.getClassName());
        assertEquals(List.of("plop"), asList(e.getClassList()));

        e.getClassList().remove("plop");
        assertEquals("", e.getClassName());
        assertTrue(e.getClassList().isEmpty());

        e.getClassList().add("plop", "hurr");
        assertEquals("plop hurr", e.getClassName());
        assertEquals(Arrays.asList("plop", "hurr"), asList(e.getClassList()));

        assertFalse(e.getClassList().toggle("plop"));
        assertEquals(List.of("hurr"), asList(e.getClassList()));
        assertTrue(e.getClassList().toggle("plop"));
        assertEquals(Arrays.asList("hurr", "plop"), asList(e.getClassList()));

        assertFalse(e.getClassList().toggle("plop", false));
        assertEquals(Arrays.asList("hurr"), asList(e.getClassList()));
        assertFalse(e.getClassList().toggle("plop", false));
        assertEquals(Arrays.asList("hurr"), asList(e.getClassList()));

        assertTrue(e.getClassList().toggle("plop", true));
        assertEquals(List.of("hurr", "plop"), asList(e.getClassList()));
        assertTrue(e.getClassList().toggle("plop", true));
        assertEquals(List.of("hurr", "plop"), asList(e.getClassList()));

        Document doc2 = parser.parse("<div id=myid class=' my class    \n abc '></div>");
        Element e2 = doc2.getElementById("myid");
        assertEquals(" my class    \n abc ", e2.getClassName());
        assertFalse(e2.getClassList().isEmpty());
        assertEquals(Arrays.asList("my", "class", "abc"), asList(e2.getClassList()));
    }

    @Test
    void setInnerHTML() {
        Document doc = parser.parse("<div id=myid class=></div>");
        Element e = doc.getElementById("myid");
        assertEquals("", e.getInnerHTML());
        e.setInnerHTML("<h1>test</h1>plop <p>test");
        assertEquals("<h1>test</h1>plop <p>test</p>", e.getInnerHTML());
    }

    @Test
    void setTextContent() {
        Document doc = parser.parse("<div id=myid class=></div>");
        Element e = doc.getElementById("myid");
        assertEquals("", e.getInnerHTML());
        assertEquals("", e.getTextContent());
        e.setTextContent("hello world");
        assertEquals("hello world", e.getInnerHTML());
        assertEquals("hello world", e.getTextContent());
    }

    @Test
    void contains() {
        Document doc = parser.parse("<div id=cont> text<div> bla bla <div id=myid class=>blabla</div>plop</div></div>");
        Element e = doc.getElementById("myid");
        Element cont = doc.getElementById("cont");
        assertTrue(cont.contains(e));
        assertTrue(cont.contains(cont)); // should contain itself
        assertFalse(e.contains(cont));
    }

    @Test
    void match() {
        Document doc = parser.parse("<div id=cont> text<div> bla bla <div id=myid class=>blabla</div>plop</div></div>");
        assertEquals(1, doc.getAllNodesMatching(Selector.select().attr("id").toMatcher(), true).size());
        assertEquals(2, doc.getAllNodesMatching(Selector.select().attr("id").toMatcher(), false).size());
    }

    @Test
    void normalize() {

        //same case of https://developer.mozilla.org/en-US/docs/Web/API/Node/normalize

        Element wrapper = new Element("div");
        wrapper.appendChild(new Text("Part 1"));
        wrapper.appendChild(new Text("Part 2"));

        wrapper.normalize();

        assertEquals(1, wrapper.getChildNodes().size());
        assertEquals("Part 1Part 2", wrapper.getChildNodes().get(0).getTextContent());

    }

    @Test
    void normalizeEmpty1() {

        //same case of https://developer.mozilla.org/en-US/docs/Web/API/Node/normalize

        Element wrapper = new Element("div");
        wrapper.appendChild(new Text(""));

        wrapper.normalize();

        assertEquals(0, wrapper.getChildNodes().size());

    }

    @Test
    void normalizeEmpty2() {

        //same case of https://developer.mozilla.org/en-US/docs/Web/API/Node/normalize

        Element wrapper = new Element("div");
        wrapper.appendChild(new Text(""));
        wrapper.appendChild(new Text(""));

        wrapper.normalize();

        assertEquals(0, wrapper.getChildNodes().size());

    }

    @Test
    void normalizeNested() {

        //same case of https://developer.mozilla.org/en-US/docs/Web/API/Node/normalize

        Element wrapper = new Element("div");
        wrapper.appendChild(new Text("Part 1"));
        wrapper.appendChild(new Text("Part 2"));
        Element wrapper2 = new Element("div");
        wrapper.appendChild(wrapper2);
        Element wrapper3 = new Element("div");
        wrapper2.appendChild(wrapper3);
        wrapper3.appendChild(new Text("Part 3"));
        wrapper3.appendChild(new Text("Part 4"));

        wrapper.appendChild(new Text("Part 5"));
        wrapper.appendChild(new Text("Part 6"));


        wrapper.normalize();

        assertEquals(3,wrapper.getChildNodes().size());
        assertEquals("Part 1Part 2", wrapper.getChildNodes().get(0).getTextContent());
        assertEquals(1, wrapper3.getChildNodes().size());
        assertEquals("Part 3Part 4", wrapper3.getChildNodes().get(0).getTextContent());
        assertEquals("Part 5Part 6", wrapper.getChildNodes().get(2).getTextContent());

    }

    @Test
    void normalizeStartMiddleEnd() {

        // start
        Element wrapper = new Element("div");
        wrapper.appendChild(new Text("Part 1"));
        wrapper.appendChild(new Element("div"));
        wrapper.appendChild(new Element("div"));
        wrapper.normalize();
        assertEquals(3, wrapper.getChildNodes().size());
        assertEquals("Part 1", wrapper.getChildNodes().get(0).getTextContent());

        // middle
        wrapper = new Element("div");
        wrapper.appendChild(new Element("div"));
        wrapper.appendChild(new Text("Part 1"));
        wrapper.appendChild(new Element("div"));
        wrapper.normalize();
        assertEquals(3, wrapper.getChildNodes().size());
        assertEquals("Part 1", wrapper.getChildNodes().get(1).getTextContent());


        // end
        wrapper = new Element("div");
        wrapper.appendChild(new Element("div"));
        wrapper.appendChild(new Element("div"));
        wrapper.appendChild(new Text("Part 1"));
        wrapper.normalize();

        assertEquals(3, wrapper.getChildNodes().size());
        assertEquals("Part 1", wrapper.getChildNodes().get(2).getTextContent());
    }

    @Test
    void normalizeEmptyNested() {

        //same case of https://developer.mozilla.org/en-US/docs/Web/API/Node/normalize

        Element wrapper = new Element("div");
        wrapper.appendChild(new Text(""));
        wrapper.appendChild(new Text(""));
        Element wrapper2 = new Element("div");
        wrapper.appendChild(wrapper2);
        Element wrapper3 = new Element("div");
        wrapper2.appendChild(wrapper3);
        wrapper3.appendChild(new Text(""));
        wrapper3.appendChild(new Text(""));

        wrapper.appendChild(new Text(""));
        wrapper.appendChild(new Text(""));


        wrapper.normalize();

        assertEquals(1,wrapper.getChildNodes().size());
        assertEquals("<div><div></div></div>", wrapper.getInnerHTML());
        assertEquals(1, wrapper.getChildNodes().get(0).getChildCount());
        assertEquals(0, wrapper.getChildNodes().get(0).getChildNodes().get(0).getChildCount());

    }

    @Test
    void sameNode() {
        Node a = new Element("div");
        Node b = new Element("div");
        assertFalse(a.isSameNode(b));
        assertFalse(a.isSameNode(null));
        assertTrue(a.isSameNode(a));
        assertTrue(b.isSameNode(b));
    }


    private static boolean areFragmentEquals(String a, String b) {
        return JFiveParse.parseFragment(a).get(0).isEqualNode(JFiveParse.parseFragment(b).get(0));
    }

    @Test
    void isEqualNodeCheck() {
        assertTrue(areFragmentEquals("<p>a</p>", "<p>a</p>"));
        assertTrue(areFragmentEquals("<p id=test>a</p>", "<p id='test'>a</p>"));
        assertTrue(areFragmentEquals("<p id=test>a<!-- comment --></p>", "<p id='test'>a<!-- comment --></p>"));
        assertTrue(areFragmentEquals("<p><span><span><span>b</span></span></span></p>", "<p><span><span><span>b</span></span></span></p>"));

        assertFalse(areFragmentEquals("<p>a</p>", "<li>a</li>"));
        assertFalse(areFragmentEquals("<p>a</p>", "<p>b</p>"));
        assertFalse(areFragmentEquals("<p id=testa>a</p>", "<p id='testb'>a</p>"));
        assertFalse(areFragmentEquals("<p id=test>a<!-- comment --></p>", "<p id='test'>a<!-- commentb --></p>"));
        assertFalse(areFragmentEquals("<p><span><span><span>b</span></span></span></p>", "<p><span><span><span>c</span></span></span></p>"));


        assertTrue(JFiveParse.parse("<html><body>hello</body></html>").isEqualNode(JFiveParse.parse("<html><body>hello</body></html>")));
        assertFalse(JFiveParse.parse("<!DOCTYPE html><html><body>hello</body></html>").isEqualNode(JFiveParse.parse("<!DOCTYPE HTML PUBLIC \"-//W3C//DTD HTML 4.01 Transitional//EN\" \"http://www.w3.org/TR/html4/loose.dtd\">\n<html><body>hello</body></html>")));
    }

    @Test
    void insertChildrenMoveExistingChild() {
        Element e = (Element) parser.parseFragment(new Element("div"), "<div><a></a><b></b><c></c></div>").get(0);
        Node c = e.getChildNodes().get(2);
        e.insertChildren(0, c);
        assertEquals("<div><c></c><a></a><b></b></div>", e.getOuterHTML());
        assertEquals(3, e.getChildCount());
        assertSame(e, c.getParentNode());
    }

    @Test
    void replaceChildWithExistingSibling() {
        Element e = (Element) parser.parseFragment(new Element("div"), "<div><a></a><b></b><c></c></div>").get(0);
        Node a = e.getChildNodes().get(0);
        Node c = e.getChildNodes().get(2);
        e.replaceChild(c, a);
        assertEquals("<div><c></c><b></b></div>", e.getOuterHTML());
        assertSame(e, c.getParentNode());
        assertNull(a.getParentNode());
    }

    @Test
    void replaceChildWithItself() {
        Element e = (Element) parser.parseFragment(new Element("div"), "<div><a></a><b></b></div>").get(0);
        Node b = e.getChildNodes().get(1);
        e.replaceChild(b, b);
        assertEquals("<div><a></a><b></b></div>", e.getOuterHTML());
        assertSame(e, b.getParentNode());
    }

    @Test
    void namespaceId() {
        assertEquals(0, Node.toNamespaceId(null));
        assertEquals(1, Node.toNamespaceId("http://www.w3.org/1999/xhtml"));
        assertEquals(2, Node.toNamespaceId("http://www.w3.org/2000/svg"));
        assertEquals(3, Node.toNamespaceId("http://www.w3.org/1998/Math/MathML"));
        assertEquals(4, Node.toNamespaceId("http://www.w3.org/2000/xmlns/"));
        assertEquals(5, Node.toNamespaceId("http://www.w3.org/XML/1998/namespace"));
        assertEquals(6, Node.toNamespaceId("http://www.w3.org/1999/xlink"));
        assertEquals(0, Node.toNamespaceId("http://www.w3.org/blabla"));
    }

    @Test
    void normalizeFirstEmpty() {
        // C-25
        // we should keep the _first_ non empty node
        var div = new Element("div");
        var empty = new Text("");
        var a = new Text("a");
        var b = new Text("b");
        div.appendChild(empty);
        div.appendChild(a);
        div.appendChild(b);

        div.normalize();

        assertNull(empty.getParentNode());
        assertSame(a, div.getFirstChild());
        assertEquals(1, div.getChildCount());
        assertEquals("ab", a.getData());
        assertNull(b.getParentNode());
        assertEquals("ab", div.getTextContent());

        //

        var root = new Element("div");
        var nested = new Element("span");
        var emptyNested = new Text("");
        var x = new Text("x");
        nested.appendChild(emptyNested);
        nested.appendChild(x);
        root.appendChild(nested);

        root.normalize();

        assertNull(emptyNested.getParentNode());
        assertSame(x, nested.getFirstChild());
        assertEquals(1, nested.getChildCount());
        assertEquals("x", x.getData());
        assertEquals("x", root.getTextContent());
    }
}
