package ch.digitalfondue.jfiveparse;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;

class AttributesTest {

    @Test
    void checkEquality() {
        var a = new Attributes(List.of(new AttributeNode("a", "b"), new AttributeNode("b", "c")));
        var b = new Attributes(List.of(new AttributeNode("b", "c"), new AttributeNode("a", "b")));

        Assertions.assertEquals(a, b);
        Assertions.assertEquals(a.hashCode(), b.hashCode());
    }


    @Test
    void htmlNameBasedOperationsAreCaseInsensitive() {
        // browser: element.attributes.getNamedItem("CLASS") finds "class" for HTML elements
        Element div = new Element("div");
        div.setAttribute("CLASS", "x");

        Attributes attributes = div.getAttributes();
        Assertions.assertEquals("x", attributes.getNamedItem("CLASS"));
        Assertions.assertEquals("x", attributes.getNamedItem("cLaSs"));
        Assertions.assertNotNull(attributes.get("CLASS"));
        Assertions.assertTrue(attributes.containsKey("CLASS"));

        attributes.remove("CLASS");
        Assertions.assertTrue(attributes.isEmpty());
    }

    @Test
    void nonHtmlNameBasedOperationsAreCaseSensitive() {
        // browser: SVG/MathML attributes are case sensitive
        Element svg = new Element("svg", Node.NAMESPACE_SVG);
        svg.setAttribute("viewBox", "0 0 1 1");

        Attributes attributes = svg.getAttributes();
        Assertions.assertEquals("0 0 1 1", attributes.getNamedItem("viewBox"));
        Assertions.assertNull(attributes.getNamedItem("viewbox"));
        Assertions.assertNull(attributes.get("viewbox"));
        Assertions.assertFalse(attributes.containsKey("viewbox"));
    }

    @Test
    void copyPreservesHtmlCaseInsensitivity() {
        Element div = new Element("div");
        div.setAttribute("CLASS", "x");
        Attributes copy = div.getAttributes().copy();
        Assertions.assertEquals("x", copy.getNamedItem("CLASS"));

        Element clone = (Element) div.cloneNode(false);
        Assertions.assertEquals("x", clone.getAttributes().getNamedItem("CLASS"));
    }

    @Test
    void attributeNodeEqualsHashCodeContract() {
        // same namespace/localName/value but different prefix must have the same hashCode
        AttributeNode a = new AttributeNode("x:foo", "v",  "urn:ns");
        AttributeNode b = new AttributeNode("y:foo", "v",  "urn:ns");
        Assertions.assertEquals(a, b);
        Assertions.assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    void generalCheck() {
        var a = new Attributes();

        Assertions.assertTrue(a.isEmpty());

        a.put("key", "value");

        Assertions.assertEquals("value", a.getNamedItem("key"));
        Assertions.assertTrue(a.containsKey("key"));
        Assertions.assertFalse(a.containsKey("key1"));

        Assertions.assertFalse(a.isEmpty());

        a.put("key", "value1");
        Assertions.assertFalse(a.containsKey("value"));
        Assertions.assertEquals("value1", a.getNamedItem("key"));


        a.remove("key");
        Assertions.assertTrue(a.isEmpty());
        a.remove("key");
        Assertions.assertTrue(a.isEmpty());
    }

    @Test
    void checkRemovalDuringIteration() {
        // C-40
        // remove the middle attribute: the following one shifts into its index
        var attrs = new Attributes();
        attrs.put("a", "1");
        attrs.put("b", "2");
        attrs.put("c", "3");
        var it = attrs.iterator();
        Assertions.assertEquals("a", it.next().getName());
        attrs.remove("b");
        Assertions.assertEquals("c", it.next().getName());
        Assertions.assertFalse(it.hasNext());
        Assertions.assertThrows(NoSuchElementException.class, it::next);

        // remove the already-consumed first attribute
        var attrs2 = new Attributes();
        attrs2.put("a", "1");
        attrs2.put("b", "2");
        var it2 = attrs2.iterator();
        Assertions.assertEquals("a", it2.next().getName());
        attrs2.remove("a");
        Assertions.assertFalse(it2.hasNext());

        // for-each with removal during the loop
        var attrs3 = new Attributes();
        attrs3.put("a", "1");
        attrs3.put("b", "2");
        attrs3.put("c", "3");
        var seen = new ArrayList<String>();
        for (var attr : attrs3) {
            seen.add(attr.getName() + "=" + attr.getValue());
            if ("a".equals(attr.getName())) {
                attrs3.remove("b");
            }
        }
        Assertions.assertEquals(List.of("a=1", "c=3"), seen);

        // remove all remaining attributes during iteration
        var attrs4 = new Attributes();
        attrs4.put("a", "1");
        attrs4.put("b", "2");
        var it4 = attrs4.iterator();
        it4.next();
        attrs4.remove("a");
        attrs4.remove("b");
        Assertions.assertFalse(it4.hasNext());
        Assertions.assertThrows(NoSuchElementException.class, it4::next);
    }

    @Test
    void checkIterationAdd() {
        // C-40
        // add during for-each
        var attrs = new Attributes();
        attrs.put("a", "1");
        attrs.put("b", "2");
        attrs.put("c", "3");
        var seen = new ArrayList<String>();
        for (var attr : attrs) {
            seen.add(attr.getName());
            if ("a".equals(attr.getName())) {
                attrs.put("d", "4");
            }
        }
        Assertions.assertEquals(List.of("a", "b", "c", "d"), seen);

        // remove + add during iteration
        var attrs2 = new Attributes();
        attrs2.put("a", "1");
        attrs2.put("b", "2");
        attrs2.put("c", "3");
        var it2 = attrs2.iterator();
        Assertions.assertEquals("a", it2.next().getName());
        attrs2.remove("b");
        attrs2.put("d", "4");
        var rest = new ArrayList<String>();
        while (it2.hasNext()) {
            rest.add(it2.next().getName());
        }
        Assertions.assertEquals(List.of("c", "d"), rest);

        // growth from a single attribute
        var attrs3 = new Attributes();
        attrs3.put("a", "1");
        var it3 = attrs3.iterator();
        Assertions.assertEquals("a", it3.next().getName());
        attrs3.put("b", "2");
        Assertions.assertTrue(it3.hasNext());
        Assertions.assertEquals("b", it3.next().getName());
        Assertions.assertFalse(it3.hasNext());

        // iterator created on an empty Attributes sees attributes added before the
        // first next() call
        var attrs4 = new Attributes();
        var it4 = attrs4.iterator();
        attrs4.put("n", "1");
        Assertions.assertTrue(it4.hasNext());
        Assertions.assertEquals("n", it4.next().getName());
        Assertions.assertFalse(it4.hasNext());
    }

    @Test
    void checkIteratorDone() {
        // C-40
        // once next() has been called on an exhausted iterator, "done" is set
        var attrs = new Attributes();
        attrs.put("a", "1");
        var it = attrs.iterator();
        Assertions.assertEquals("a", it.next().getName());
        Assertions.assertFalse(it.hasNext());
        Assertions.assertThrows(NoSuchElementException.class, it::next);
        attrs.put("b", "2");
        Assertions.assertFalse(it.hasNext());
        Assertions.assertThrows(NoSuchElementException.class, it::next);

        // from empty attribute
        var attrs2 = new Attributes();
        var it2 = attrs2.iterator();
        Assertions.assertThrows(NoSuchElementException.class, it2::next);
        attrs2.put("n", "1");
        Assertions.assertFalse(it2.hasNext());
        Assertions.assertThrows(NoSuchElementException.class, it2::next);
    }

    @Test
    void checkFromEmpty() {
        // C-40
        Assertions.assertFalse(new Attributes().iterator().hasNext());

        var single = new Attributes();
        single.put("a", "1");
        var it = single.iterator();
        Assertions.assertTrue(it.hasNext());
        Assertions.assertEquals("a", it.next().getName());
        Assertions.assertFalse(it.hasNext());
        Assertions.assertThrows(NoSuchElementException.class, it::next);
    }
}
