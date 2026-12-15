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

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

import static ch.digitalfondue.jfiveparse.Common.*;

/**
 * Implement (mostly) <a href=
 * "https://html.spec.whatwg.org/multipage/syntax.html#serialising-html-fragments"
 * >https://html.spec.whatwg.org/multipage/syntax.html#serialising-html-
 * fragments</a>
 */
public class HtmlSerializer implements NodesVisitor {

    protected final Appendable appendable;
    protected final boolean transformEntities;
    protected final boolean hideEmptyAttributeValue;
    protected final boolean scriptingDisabled;
    private final boolean printOriginalAttributeQuote;
    private final boolean printOriginalAttributeCase;
    private final boolean printOriginalTagName;
    private int skipDepth = 0;

    public HtmlSerializer(Appendable appendable, Set<Option> options) {
        this.appendable = Objects.requireNonNull(appendable, "appendable must not be null");
        Objects.requireNonNull(options, "options must not be null");
        this.transformEntities = !options.contains(Option.DONT_TRANSFORM_ENTITIES);
        this.hideEmptyAttributeValue = options.contains(Option.HIDE_EMPTY_ATTRIBUTE_VALUE);
        this.scriptingDisabled = options.contains(Option.SCRIPTING_DISABLED);
        this.printOriginalAttributeQuote = options.contains(Option.PRINT_ORIGINAL_ATTRIBUTE_QUOTE);
        this.printOriginalAttributeCase = options.contains(Option.PRINT_ORIGINAL_ATTRIBUTES_CASE);
        this.printOriginalTagName = options.contains(Option.PRINT_ORIGINAL_TAG_CASE);
    }

    private void serializeAttributeName(Appendable appendable, AttributeNode attribute) throws IOException {
        String name = printOriginalAttributeCase ? attribute.getOriginalName() : serializeAttributeName(attribute);
        appendable.append(name);
    }

    // for known namespace -> always use the same prefix
    private static String serializeAttributeName(AttributeNode attribute) {
        String namespace = attribute.getNamespace();
        String localName = attribute.getLocalName();
        if (Node.NAMESPACE_XML.equals(namespace)) {
            return "xml:" + localName;
        } else if (Node.NAMESPACE_XMLNS.equals(namespace)) {
            return "xmlns".equals(localName) ? "xmlns" : "xmlns:" + localName;
        } else if (Node.NAMESPACE_XLINK.equals(namespace)) {
            return "xlink:" + localName;
        } else if (namespace == null) {
            return localName;
        }
        return attribute.getName();
    }

    private String quoteCharacters(AttributeNode attribute) {
        if (printOriginalAttributeQuote) {
            if (attribute.getAttributeQuoteType() == Tokenizer.ATTRIBUTE_VALUE_UNQUOTED_STATE) {
                return "";
            } else if (attribute.getAttributeQuoteType() == Tokenizer.ATTRIBUTE_VALUE_SINGLE_QUOTED_STATE) {
                return "'";
            }
        }
        return "\"";
    }

    // escape handling for both text data and attribute value
    private void escapeTextDataAttributeValue(Appendable appendable,
                                              String data,
                                              boolean isAttr,
                                              String attrQuoteValue) throws IOException {
        if (data == null) {
            if (isAttr) {
                appendable.append("null");
            }
            return;
        }
        int len = data.length();
        int start = 0;
        for (int i = 0; i < len; i++) {
            char c = data.charAt(i);
            String replacement = switch (c) {
                case Characters.AMPERSAND -> transformEntities ? "&amp;" : null;
                case Characters.LESSTHAN_SIGN -> transformEntities ? "&lt;" : null;
                case Characters.GREATERTHAN_SIGN -> transformEntities ? "&gt;" : null;
                case '"' -> isAttr && "\"".equals(attrQuoteValue) ? "&quot;" : (isAttr && transformEntities ? "&quot;" : null);
                case '\'' -> isAttr && "'".equals(attrQuoteValue) ? "&#39;" : null;
                case Characters.NO_BREAK_SPACE -> transformEntities ? "&nbsp;" : null;
                default -> null;
            };
            if (replacement != null) {
                if (i > start) {
                    appendable.append(data, start, i);
                }
                appendable.append(replacement);
                start = i + 1;
            }
        }
        if (start < len) {
            appendable.append(data, start, len);
        }
    }

    private static boolean skipEndTag(Element e) {
        return Node.NAMESPACE_HTML_ID == e.namespaceID && isVoidTag(e.nodeNameID);
    }

    @Override
    public void start(Node node) {
        if (skipDepth > 0) {
            if (node instanceof Element) {
                skipDepth++;
            }
            return;
        }
        try {
            if (node instanceof Element e) {
                // TODO: for tag outside of html,mathml,svg namespace : use qualified name!
                appendable.append('<').append(getNodeName(e));
                if (e.hasAttributes()) {
                    Attributes attributes = e.getAttributes();
                    for (int i = 0; i < attributes.count; i++) {
                        AttributeNode attr = attributes.attributeAt(i);
                        appendable.append(' ');
                        serializeAttributeName(appendable, attr);//

                        boolean emptyString = attr.getValue() != null && attr.getValue().isEmpty();
                        if ((hideEmptyAttributeValue || (printOriginalAttributeQuote && attr.getAttributeQuoteType() == Tokenizer.ATTRIBUTE_VALUE_UNQUOTED_STATE))
                                && emptyString
                                && !nextAttributeNameStartsWithEquals(attributes, i)) {
                            continue;
                        }
                        String quoteChars = quoteCharacters(attr);
                        if (emptyString && quoteChars.isEmpty()) {
                            quoteChars = "\"";
                        }
                        appendable.append('=').append(quoteChars);
                        escapeTextDataAttributeValue(appendable, attr.getValue(), true, quoteChars);
                        appendable.append(quoteChars);
                    }
                }
                appendable.append('>');
                if (skipEndTag(e)) {
                    skipDepth = 1; // skip child of a void element
                }
            } else if (node instanceof Text t) {
                // TODO: handle the case when the nodes are created with scripting disabled
                // TODO: actually we are handling it correctly, CHECK
                Node parent = node.getParentNode();
                boolean literalAppend = false;
                if (parent instanceof Element p) {
                    literalAppend = Node.NAMESPACE_HTML_ID == p.namespaceID
                            && (isTextNodeParent(p.nodeNameID) || (Common.ELEMENT_NOSCRIPT_ID == p.nodeNameID && !scriptingDisabled));
                }
                if (literalAppend) {
                    appendable.append(t.getData());
                } else {
                    escapeTextDataAttributeValue(appendable, t.getData(), false, null);
                }
            } else if (node instanceof Comment comment) {
                appendable.append("<!--").append(comment.getData()).append("-->");
            } else if (node instanceof ProcessingInstruction pi) {
                appendable.append("<?").append(pi.getTarget()).append(' ').append(pi.getData()).append("?>");
            } else if (node instanceof DocumentType dt) {
                appendable.append("<!DOCTYPE ").append(dt.getName());
                String publicId = dt.getPublicId();
                String systemId = dt.getSystemId();
                boolean hasPublicId = Common.notEmpty(publicId);
                boolean hasSystemId = Common.notEmpty(systemId);
                if (hasPublicId) {
                    char quote = publicId.indexOf('"') >= 0 ? '\'' : '"';
                    appendable.append(" PUBLIC ").append(quote).append(publicId).append(quote);
                } else if (hasSystemId) {
                    appendable.append(" SYSTEM");
                }
                if (hasSystemId) {
                    char quote = systemId.indexOf('"') >= 0 ? '\'' : '"';
                    appendable.append(" ").append(quote).append(systemId).append(quote);
                }
                appendable.append('>');
            }
        } catch (IOException ioe) {
            throw new UncheckedIOException(ioe);
        }
    }

    private String getNodeName(Element e) {
        return printOriginalTagName && e.originalNodeName != null ? e.originalNodeName : e.nodeName;
    }

    @Override
    public void end(Node node) {
        if (skipDepth > 0) {
            if (node instanceof Element) {
                skipDepth--;
            }
            return;
        }
        try {
            if (node instanceof Element e) {
                if (!skipEndTag(e)) {
                    appendable.append("</").append(getNodeName(e)).append(">");
                }
            }
        } catch (IOException ioe) {
            throw new UncheckedIOException(ioe);
        }
    }

    public static void serialize(Node node, Writer writer) throws IOException {
        serialize(node, Option.EMPTY_OPTIONS, writer);
    }

    public static void serialize(Node node, Set<Option> options, Writer writer) throws IOException {
        Objects.requireNonNull(node, "node must not be null");
        Objects.requireNonNull(writer, "writer must not be null");
        try {
            node.traverseWithCurrentNode(new HtmlSerializer(writer, checkScriptingFlag(node, options)));
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
        writer.flush();
    }

    public static String serialize(Node node) {
        return serialize(node, Option.EMPTY_OPTIONS);
    }

    public static String serialize(Node node, Set<Option> options) {
        Objects.requireNonNull(node, "node must not be null");
        StringBuilder sb = new StringBuilder();
        node.traverseWithCurrentNode(new HtmlSerializer(sb, checkScriptingFlag(node, options)));
        return sb.toString();
    }

    static Set<Option> checkScriptingFlag(Node node, Set<Option> options) {
        var scriptingFlag =  true;
        for (Node n = node; n != null; n = n.getParentNode()) {
            if (n instanceof Document d) {
                scriptingFlag = d.scriptingFlag;
                break;
            }
        }

        if (!scriptingFlag && !options.contains(Option.SCRIPTING_DISABLED)) {
            var res = options.isEmpty() ? EnumSet.noneOf(Option.class) : EnumSet.copyOf(options);
            res.add(Option.SCRIPTING_DISABLED);
            return res;
        }
        return options;
    }

    private static boolean isTextNodeParent(int nodeNameId) {
        return switch (nodeNameId) {
            case ELEMENT_STYLE_ID, ELEMENT_SCRIPT_ID, ELEMENT_XMP_ID, ELEMENT_IFRAME_ID, ELEMENT_NOEMBED_ID,
                 ELEMENT_NOFRAMES_ID, ELEMENT_PLAINTEXT_ID -> true;
            default -> false;
        };
    }

    // when we serialize with HIDE_EMPTY_ATTRIBUTE_VALUE, if the next attribute name starts
    // with =, we serialize the data in an ambiguous way
    private static boolean nextAttributeNameStartsWithEquals(Attributes attributes, int index) {
        if (index + 1 >= attributes.count) {
            return false;
        }
        String nextName = attributes.attributeAt(index + 1).getName();
        return nextName != null && nextName.startsWith("=");
    }
}
