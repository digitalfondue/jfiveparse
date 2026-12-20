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

import java.io.Reader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The parser. Instantiate for using the parser. The instance is thread-safe.
 */
public class Parser {

    private final boolean scriptingFlag;
    private final boolean transformEntities;
    private final boolean disableIgnoreTokenInBodyStartTag;
    private final boolean interpretSelfClosingAnythingElse;
    private final boolean disableInTableTextForsterParenting;

    /**
     * Instantiate a parser with the default configuration.
     * <ul>
     * <li>The scripting flag is set to true</li>
     * <li>The entities are parsed and transformed</li>
     * </ul>
     */
    public Parser() {
        scriptingFlag = true;
        transformEntities = true;
        disableIgnoreTokenInBodyStartTag = false;
        interpretSelfClosingAnythingElse = false;
        disableInTableTextForsterParenting = false;
    }

    /**
     * Instantiate a parser. Currently, the following {@link Option} affect the
     * behaviour of the parser:
     * <ul>
     * <li>{@link Option#SCRIPTING_DISABLED}</li>
     * <li>{@link Option#DONT_TRANSFORM_ENTITIES}</li>
     * <li>{@link Option#DISABLE_IGNORE_TOKEN_IN_BODY_START_TAG}</li>
     * <li>{@link Option#INTERPRET_SELF_CLOSING_ANYTHING_ELSE}</li>
     * <li>{@link Option#DISABLE_IN_TABLE_TEXT_FOSTER_PARENTING}</li>
     * </ul>
     * 
     * @param options
     */
    public Parser(Set<Option> options) {
        Objects.requireNonNull(options, "options must not be null");
        this.scriptingFlag = !options.contains(Option.SCRIPTING_DISABLED);
        this.transformEntities = !options.contains(Option.DONT_TRANSFORM_ENTITIES);
        this.disableIgnoreTokenInBodyStartTag = options.contains(Option.DISABLE_IGNORE_TOKEN_IN_BODY_START_TAG);
        this.interpretSelfClosingAnythingElse = options.contains(Option.INTERPRET_SELF_CLOSING_ANYTHING_ELSE);
        this.disableInTableTextForsterParenting = options.contains(Option.DISABLE_IN_TABLE_TEXT_FOSTER_PARENTING);
    }

    /**
     * Parse. This method is thread-safe.
     * 
     * @param input
     *            the {@link String} to parse
     * @return the parsed {@link Document}
     */
    public Document parse(String input) {
        return parse(new ProcessedInputStream(new StringReader(Objects.requireNonNull(input, "input must not be null"))));
    }

    /**
     * Parse. Can launch a {@link ParserException} if the reader launch a
     * IOException.
     * 
     * @param input
     *            the {@link String} to parse
     * @return the parsed {@link Document}
     */
    public Document parse(Reader input) {
        return parse(new ProcessedInputStream(Objects.requireNonNull(input, "input must not be null")));
    }

    /***
     * Parse a fragment.
     * 
     * Implement the steps described at <a href="https://html.spec.whatwg.org/multipage/syntax.html#html-fragment-parsing-algorithm">https://html.spec.whatwg.org/multipage/syntax.html#html-fragment-parsing-algorithm</a>
     * 
     * @param node
     *            the context node
     * @param input
     * @return
     */
    public List<Node> parseFragment(Element node, String input) {
        Objects.requireNonNull(node, "element must not be null");
        return parseFragment(new ProcessedInputStream(new StringReader(Objects.requireNonNull(input, "input must not be null"))), node);
    }

    /**
     * @see #parseFragment(Element, String)
     * 
     * @param node
     * @param input
     * @return
     */
    public List<Node> parseFragment(Element node, Reader input) {
        Objects.requireNonNull(node, "element must not be null");
        return parseFragment(new ProcessedInputStream(Objects.requireNonNull(input, "input must not be null")), node);
    }

    private List<Node> parseFragment(ProcessedInputStream is, Element node) {
        Objects.requireNonNull(node, "element must not be null");

        // 1 when creating a tree constructor, a document is automatically
        // created (good idea? y/n?)
        TreeConstructor tokenHandler = new TreeConstructor(disableIgnoreTokenInBodyStartTag, interpretSelfClosingAnythingElse , disableInTableTextForsterParenting);
        //
        tokenHandler.isHtmlFragmentParsing = true;
        tokenHandler.scriptingFlag = scriptingFlag;
        // TODO: in parseFragment we need to propagate the value to the returned DocumentFragment
        tokenHandler.getDocument().scriptingFlag = scriptingFlag;
        Tokenizer tokenizer = new Tokenizer(tokenHandler, transformEntities);
        tokenHandler.setTokenizer(tokenizer);

        int namespaceID = node.namespaceID;
        int nameId = node.nodeNameID;

        // 4
        if (Node.NAMESPACE_HTML_ID == namespaceID) {

            if (Common.ELEMENT_TITLE_ID == nameId || Common.ELEMENT_TEXTAREA_ID == nameId) {
                tokenizer.setState(Tokenizer.RCDATA_STATE);
            } else if (Common.ELEMENT_STYLE_ID == nameId || Common.ELEMENT_XMP_ID == nameId || Common.ELEMENT_IFRAME_ID == nameId || Common.ELEMENT_NOEMBED_ID == nameId || Common.ELEMENT_NOFRAMES_ID == nameId) {
                tokenizer.setState(Tokenizer.RAWTEXT_STATE);
            } else if (Common.ELEMENT_SCRIPT_ID == nameId) {
                tokenizer.setState(Tokenizer.SCRIPT_DATA_STATE);
            } else if (Common.ELEMENT_NOSCRIPT_ID == nameId && scriptingFlag) {
                tokenizer.setState(Tokenizer.RAWTEXT_STATE);
            } else if (Common.ELEMENT_PLAINTEXT_ID == nameId) {
                tokenizer.setState(Tokenizer.PLAINTEXT_STATE);
            } else {
                tokenizer.setState(Tokenizer.DATA_STATE);
            }
        } else {
            tokenizer.setState(Tokenizer.DATA_STATE);
        }

        // 5
        Element root = TreeConstructor.buildElement("html", Common.ELEMENT_HTML_ID, "html", Node.NAMESPACE_HTML, Node.NAMESPACE_HTML_ID, null);

        tokenHandler.context = node;

        // 6
        tokenHandler.getDocument().appendChild(root, false);
        // 7
        tokenHandler.addToOpenElements(root);

        // 8
        if (Common.isHtmlNS(node, Common.ELEMENT_TEMPLATE_ID)) {
            tokenHandler.pushIntoStackTemplatesInsertionMode(TreeConstructor.IM_IN_TEMPLATE);
        }

        // 9
        tokenizer.setStartToken(node.nodeName, node.getAttributes().copy());

        // 10
        tokenHandler.resetInsertionModeAppropriately();

        // 11
        tokenHandler.setForm(getFirstFormElementFrom(node));
        //

        tokenizer.tokenize(is);

        // 14
        var result = root.getRawChildNodes();
        for (var child : result) {
            child.parentNode = null;
            child.idx = -1;
        }
        return result == Node.EMPTY_LIST ? new ArrayList<>(0) : result;
    }

    private static Element getFirstFormElementFrom(Node node) {
        while (node != null) {
            if (node instanceof Element element && Common.isHtmlNS(element, Common.ELEMENT_FORM_ID)) {
                return element;
            }
            node = node.parentNode;
        }
        return null;
    }

    private Document parse(ProcessedInputStream is) {
        TreeConstructor tokenHandler = new TreeConstructor(
                disableIgnoreTokenInBodyStartTag,
                interpretSelfClosingAnythingElse,
                disableInTableTextForsterParenting
        );
        tokenHandler.scriptingFlag = scriptingFlag;
        tokenHandler.getDocument().scriptingFlag = scriptingFlag;
        Tokenizer tokenizer = new Tokenizer(tokenHandler, transformEntities);
        tokenHandler.setTokenizer(tokenizer);
        tokenizer.tokenize(is);

        return tokenHandler.getDocument();
    }

}
