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

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HtmlSerializationTest {

    private static Parser parser(Option... options) {
        return new Parser(new HashSet<>(Arrays.asList(options)));
    }

    @Test
    void tagNameCase() {
        Parser p = parser();
        Document d = p.parse("<DiV></dIV><sPaN></SPAN>");
        assertEquals("<html><head></head><body><div></div><span></span></body></html>", d.getFirstElementChild().getOuterHTML());
        assertEquals("<html><head></head><body><DiV></DiV><sPaN></sPaN></body></html>", d.getFirstElementChild().getOuterHTML(EnumSet.of(Option.PRINT_ORIGINAL_TAG_CASE)));
    }

    @Test
    void attributeCase() {
        Parser p = parser();
        Document d = p.parse("<div AttrIbutE=\"my-attribute\"></div>");
        assertEquals("<html><head></head><body><div attribute=\"my-attribute\"></div></body></html>", d.getFirstElementChild().getOuterHTML());
        assertEquals("<html><head></head><body><div AttrIbutE=\"my-attribute\"></div></body></html>", d.getFirstElementChild().getOuterHTML(EnumSet.of(Option.PRINT_ORIGINAL_ATTRIBUTES_CASE)));
    }

    @Test
    void attributeQuote() {
        Parser p = parser();
        Document d = p.parse("<div attr=val attr2='val2' attr3=\"val3\"></div>");
        assertEquals("<html><head></head><body><div attr=\"val\" attr2=\"val2\" attr3=\"val3\"></div></body></html>", d.getFirstElementChild().getOuterHTML());
        assertEquals("<html><head></head><body><div attr=val attr2='val2' attr3=\"val3\"></div></body></html>",
                d.getFirstElementChild().getOuterHTML(EnumSet.of(Option.PRINT_ORIGINAL_ATTRIBUTE_QUOTE)));
    }

    @Test
    void hideEmptyAttributeValue() {
        Parser p = parser();
        Document d = p.parse("<div attr attr2='' attr3=\"\"></div>");
        assertEquals("<html><head></head><body><div attr=\"\" attr2=\"\" attr3=\"\"></div></body></html>", d.getFirstElementChild().getOuterHTML());
        assertEquals("<html><head></head><body><div attr attr2='' attr3=\"\"></div></body></html>", d.getFirstElementChild().getOuterHTML(EnumSet.of(Option.PRINT_ORIGINAL_ATTRIBUTE_QUOTE)));
        assertEquals("<html><head></head><body><div attr attr2 attr3></div></body></html>", d.getFirstElementChild().getOuterHTML(EnumSet.of(Option.HIDE_EMPTY_ATTRIBUTE_VALUE)));
    }

    @Test
    void emptyUnquotedAttributeValue() {
        Parser p = parser();
        for (String html : List.of("<div attr=></div>", "<div attr = ></div>")) {
            Element div = p.parse(html).getElementsByTagName("div").get(0);
            assertEquals("<div attr=\"\"></div>", div.getOuterHTML());
            assertEquals("<div attr=></div>", div.getOuterHTML(EnumSet.of(Option.PRINT_ORIGINAL_ATTRIBUTE_QUOTE)));
        }
    }

    @Test
    void emptyUnquotedAttributeValueBeforeAnotherAttribute() {
        Element div = JFiveParse.parse("<div attr=></div>").getElementsByTagName("div").get(0);
        div.setAttribute("other", "value");
        assertEquals("<div attr=\"\" other=\"value\"></div>",
                div.getOuterHTML(EnumSet.of(Option.PRINT_ORIGINAL_ATTRIBUTE_QUOTE)));
    }

    @Test
    void transformEntitiesInTextData() {
        Element div = new Element("div");
        div.appendChild(new Text("a & b < c > d \" e \u00A0 f"));
        assertEquals("<div>a &amp; b &lt; c &gt; d \" e &nbsp; f</div>", HtmlSerializer.serialize(div));
        assertEquals("<div>a & b < c > d \" e \u00A0 f</div>",
                HtmlSerializer.serialize(div, EnumSet.of(Option.DONT_TRANSFORM_ENTITIES)));
    }

    @Test
    void transformEntitiesInAttributeValue() {
        Element div = new Element("div");
        div.setAttribute("title", "a & b < c > d \" e \u00A0 f");
        assertEquals("<div title=\"a &amp; b &lt; c &gt; d &quot; e &nbsp; f\"></div>", HtmlSerializer.serialize(div));
        assertEquals("<div title=\"a & b < c > d &quot; e \u00A0 f\"></div>",
                HtmlSerializer.serialize(div, EnumSet.of(Option.DONT_TRANSFORM_ENTITIES)));
    }

    @Test
    void transformEntitiesInMixedContent() {
        Element div = new Element("div");
        var toCheck = "& < > \" \u00A0";
        div.setAttribute("title", toCheck);
        div.appendChild(new Text(toCheck));
        var out = HtmlSerializer.serialize(div);
        assertEquals("<div title=\"&amp; &lt; &gt; &quot; &nbsp;\">&amp; &lt; &gt; \" &nbsp;</div>", out);
        var in = JFiveParse.parseFragment(out);
        Assertions.assertEquals(toCheck, ((Element) in.get(0)).getAttribute("title"));
        Assertions.assertEquals(toCheck, in.get(0).getTextContent());

        out = HtmlSerializer.serialize(div, EnumSet.of(Option.DONT_TRANSFORM_ENTITIES));
        assertEquals("<div title=\"& < > &quot; \u00A0\">& < > \" \u00A0</div>", out);
        Assertions.assertEquals(toCheck, ((Element) in.get(0)).getAttribute("title"));
        Assertions.assertEquals(toCheck, in.get(0).getTextContent());
    }

    @Test
    void serializeToByteArray() throws IOException {
        Parser p = parser();
        Document d = p.parse("<DiV></dIV><sPaN></SPAN>");
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        Writer osw = new OutputStreamWriter(baos, StandardCharsets.UTF_8);
        HtmlSerializer.serialize(d, osw);
        assertEquals("<html><head></head><body><div></div><span></span></body></html>", baos.toString(StandardCharsets.UTF_8));
    }

    @Test
    void simpleApi() {
        Document doc = JFiveParse.parse("<html><body>Hello world!</body></html>");
        assertEquals("<html><head></head><body>Hello world!</body></html>", JFiveParse.serialize(doc));


        // from reader
        Document doc2 = JFiveParse.parse(new StringReader("<html><body>Hello world!</body></html>"));
        assertEquals("<html><head></head><body>Hello world!</body></html>", JFiveParse.serialize(doc2));


        // parse fragment
        List<Node> fragment = JFiveParse.parseFragment("<p><span>Hello world</span></p>");
        assertEquals("<p><span>Hello world</span></p>", JFiveParse.serialize(fragment.get(0)));

        // parse fragment from reader
        List<Node> fragment2 = JFiveParse.parseFragment(new StringReader("<p><span>Hello world</span></p>"));
        assertEquals("<p><span>Hello world</span></p>", JFiveParse.serialize(fragment2.get(0)));
    }

    // this spec change was not tracked ^^'
    // we don't need to add the double \n back , wpt has aligned
    @Test
    void alignNoMoreExtraLF() {
        //A-11
        var pre = new Element("pre");
        pre.appendChild(new Text("\nfoo"));
        assertEquals("<pre>\nfoo</pre>", JFiveParse.serialize(pre));
        assertEquals("<pre>\nfoo</pre>", pre.getOuterHTML());
        assertEquals("\nfoo", pre.getInnerHTML());

        var doc = JFiveParse.parse("<pre>\n\nfoo</pre>");
        assertEquals("<html><head></head><body><pre>\nfoo</pre></body></html>", JFiveParse.serialize(doc));
    }
}
