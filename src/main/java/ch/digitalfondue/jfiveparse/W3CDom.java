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

import org.w3c.dom.DOMException;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentType;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.util.*;
import java.util.stream.Stream;

public final class W3CDom {


    private static final String ORIGIN = W3CDom.class.getCanonicalName() + "-origin";

    private W3CDom() {
    }

   public static final class W3CDomSelector extends BaseSelector<org.w3c.dom.Node, W3CDomSelector> {

        private W3CDomSelector(Map<String, String> namespaceAlias) {
            super(W3CDom::wrap, (toUnwrap) -> toUnwrap == null ? null : ((SelectableNodeWrapper) toUnwrap).node, namespaceAlias);
        }

       /**
        * Parse a CSS selector string.
        *
        * @param selector
        * @return
        */
       public static NodeMatcher<org.w3c.dom.Node> parseSelector(String selector) {
           return parseSelector(selector, Map.of());
       }

       public static NodeMatcher<org.w3c.dom.Node> parseSelector(String selector, Map<String, String> namespaceAlias) {
           Objects.requireNonNull(selector, "selector must not be null");
           Objects.requireNonNull(namespaceAlias, "namespaceAlias must not be null");
           return new NodeMatcher<>(new W3CDomSelector(namespaceAlias).parseSelectorInstance(selector));
       }

        @Override
        W3CDomSelector inst() {
            return this;
        }

        @Override
        W3CDomSelector newInst() {
            return select(this.nameSpaceAlias);
        }
    }

    public static W3CDomSelector select() {
        return new W3CDomSelector(Map.of());
    }

    public static W3CDomSelector select(Map<String, String> nameSpaceAlias) {
        return new W3CDomSelector(Objects.requireNonNull(nameSpaceAlias, "namespaceAlias must not be null"));
    }

    /**
     * Convert a jfiveparse {@link ch.digitalfondue.jfiveparse.Document} to a W3C {@link Document}.
     * <p>Known limitation: attribute order is not preserved.</p>
     */
    public static Document toW3CDocument(ch.digitalfondue.jfiveparse.Document document) {
        Objects.requireNonNull(document, "document must not be null");
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            //
            setFeature(factory, "http://apache.org/xml/features/disallow-doctype-decl", true);
            setFeature(factory,"http://xml.org/sax/features/external-general-entities", false);
            setFeature(factory,"http://xml.org/sax/features/external-parameter-entities", false);
            setFeature(factory,"http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            //
            var domImpl = factory.newDocumentBuilder().getDOMImplementation();
            DocumentType docType = null;
            if (document.getDoctype() != null) {
                docType = domImpl.createDocumentType(document.getDoctype().getName(), document.getDoctype().getPublicId(), document.getDoctype().getSystemId());
            }
            Element docElement = document.getDocumentElement();
            Document d = createDocument(domImpl, docElement, docType);

            // populate the root element + remove it from the document
            // so we can iterate on _all_ the document child nodes
            if (docElement != null) {
                docElement.traverse(new W3CDNodeVisitor(d, docElement));
            }
            var w3cDocElement = d.removeChild(d.getDocumentElement());
            //

            var w3cDocType = d.getDoctype();
            if (w3cDocType != null) {
                d.removeChild(w3cDocType);
            }

            for (var n : document.getRawChildNodes()) {
                if (n == docElement) {
                    d.appendChild(w3cDocElement);
                } else if (n instanceof ch.digitalfondue.jfiveparse.DocumentType) {
                    if (w3cDocType != null) {
                        d.appendChild(w3cDocType);
                    }
                } else {
                    W3CDNodeVisitor.appendNonElement(n, d, d);
                }
            }
            // mark the tree as from jfiveparse (html) so the selector matcher uses
            // the qualified name (see SelectableNodeWrapper.getNodeName())
            d.setUserData(ORIGIN, Boolean.TRUE, null);
            return d;
        } catch (ParserConfigurationException e) {
            throw new IllegalArgumentException(e);
        }
    }

    /**
     * Create the W3C Document with its root element. The root's namespace is resolved
     * from its own xmlns:prefix declarations.
     * If the qualified name cannot be bound to the resolved namespace
     * fall back to a namespace-less root that preserves the qualified name
     */
    private static Document createDocument(org.w3c.dom.DOMImplementation domImpl, Element docElement, DocumentType docType) {
        if (docElement == null) {
            // placeholder root, removed later so the document child nodes can be
            // iterated in order
            return domImpl.createDocument(null, "html", docType);
        }
        String rootNs = resolveElementNamespace(docElement, extractXmlnsDeclarations(docElement));
        try {
            return domImpl.createDocument(rootNs, docElement.nodeName, docType);
        } catch (DOMException e) {
            if (e.code == DOMException.NAMESPACE_ERR) {
                Document d = domImpl.createDocument(null, null, docType);
                d.appendChild(d.createElement(docElement.nodeName));
                return d;
            }
            throw e;
        }
    }


    private static void setFeature(DocumentBuilderFactory dbFactory, String feature, boolean value) {
        try {
            dbFactory.setFeature(feature, value);
        } catch (ParserConfigurationException e) {
        }
    }

    private static String extractXmlnsPrefix(String xmlns) {
        int idx = xmlns.indexOf(':');
        return idx == -1 ? "" : xmlns.substring(idx + 1);
    }

    private static String extractXmlnsPrefixFromAttrOrElem(String elemOrAttr) {
        int idx = elemOrAttr.indexOf(':');
        return idx == -1 ? "" : elemOrAttr.substring(0, idx);
    }

    private static String resolveElementNamespace(Element element, Map<String, String> xmlnsDeclarations) {
        String prefix = extractXmlnsPrefixFromAttrOrElem(element.nodeName);
        String ns = element.namespaceURI;
        if (!prefix.isEmpty()) {
            String declaredNs = xmlnsDeclarations.get(prefix);
            if (Common.notEmpty(declaredNs)) {
                ns = declaredNs;
            }
        }
        return ns;
    }

    private static Map<String, String> extractXmlnsDeclarations(Element element) {
        Map<String, String> result = new HashMap<>();
        if (element.hasAttributes()) {
            for (AttributeNode attr : element.getAttributes()) {
                String name = attr.getName();
                if ("xmlns".equals(name) || name.startsWith("xmlns:")) {
                    result.put(extractXmlnsPrefix(name), attr.getValue());
                }
            }
        }
        return result;
    }

    static final class W3CDNodeVisitor implements NodesVisitor {

        final Document document;
        org.w3c.dom.Node currentNode;
        final ArrayDeque<Map<String, String>> xmlNamespaces = new ArrayDeque<>();
        final Set<String> ids = new HashSet<>();

        W3CDNodeVisitor(Document document, Element documentElement) {
            this.document = document;
            this.currentNode = document.getDocumentElement();
            this.xmlNamespaces.push(new HashMap<>());
            extractAttributes(documentElement);
            copyAttributes(documentElement, document.getDocumentElement());
        }

        @Override
        public void start(Node node) {
            if (node instanceof Element elem) {
                this.xmlNamespaces.push(new HashMap<>(this.xmlNamespaces.peek()));
                org.w3c.dom.Element e = toElement(elem);
                currentNode.appendChild(e);
                currentNode = e;
            } else {
                appendNonElement(node, document, currentNode);
            }
        }

        static void appendNonElement(Node node, Document document, org.w3c.dom.Node currentNode) {
            if (node instanceof Text text) {
                currentNode.appendChild(document.createTextNode(text.getData()));
            } else if (node instanceof Comment comment) {
                currentNode.appendChild(document.createComment(comment.getData()));
            } else if (node instanceof ProcessingInstruction pi) {
                currentNode.appendChild(document.createProcessingInstruction(pi.getTarget(), pi.getData()));
            }
        }


        org.w3c.dom.Element buildNamespacedElement(Element element) {
            String ns = resolveElementNamespace(element, xmlNamespaces.peek());
            try {
                return document.createElementNS(ns, element.nodeName);
            } catch (DOMException e) {
                if (e.code == DOMException.NAMESPACE_ERR) {
                    // fallback
                    return document.createElement(element.nodeName);
                }
                throw e;
            }
        }

        void extractAttributes(Element elem) {
            if (elem.hasAttributes()) {
                for (AttributeNode attr : elem.getAttributes()) {
                    String name = attr.getName();
                    if ("xmlns".equals(name) || name.startsWith("xmlns:")) {
                        xmlNamespaces.peek().put(extractXmlnsPrefix(name), attr.getValue());
                    }
                }
            }
        }

        void copyAttributes(Element elem, org.w3c.dom.Element e) {
            if (elem.hasAttributes()) {
                for (AttributeNode attr : elem.getAttributes()) {
                    String attrName = attr.getName();
                    String attrValue = attr.getValue();
                    String attrNamespace = attr.getNamespace();
                    if ("xmlns".equals(attrName) || attrName.startsWith("xmlns:")) {
                        if (attrNamespace != null) {
                            e.setAttributeNS(attrNamespace, attrName, attrValue);
                        } else {
                            e.setAttribute(attrName, attrValue);
                        }
                    } else {
                        if (attrNamespace == null) {
                            if (attrName.indexOf(':') == -1) {
                                e.setAttributeNS(null, attrName, attrValue);
                            } else {
                                e.setAttribute(attrName, attrValue);
                            }
                            if ("id".equals(attrName) && !attrValue.isEmpty() && ids.add(attrValue)) {
                                e.setIdAttribute("id", true);
                            }
                        } else {
                            int separator = attrName.indexOf(':');
                            String localName = separator == -1 ? attrName : attrName.substring(separator + 1);
                            if (e.hasAttributeNS(attrNamespace, localName)) {
                                e.setAttribute(attrName, attrValue); // fallback: without ns
                            } else {
                                e.setAttributeNS(attrNamespace, attrName, attrValue);
                            }
                        }
                    }
                }
            }
        }

        org.w3c.dom.Element toElement(Element elem) {
            extractAttributes(elem);
            org.w3c.dom.Element e = buildNamespacedElement(elem);
            copyAttributes(elem, e);
            return e;
        }

        @Override
        public void end(Node node) {
            if (node.getNodeType() == Node.ELEMENT_NODE) {
                this.xmlNamespaces.pop();
                currentNode = currentNode.getParentNode();
            }
        }
    }

    private static SelectableNode<org.w3c.dom.Node> wrap(org.w3c.dom.Node node) {
        if (node == null) {
            return null;
        }
        if (node.getNodeType() == org.w3c.dom.Node.ELEMENT_NODE) {
            return new SelectableElementWrapper((org.w3c.dom.Element) node);
        }
        return new SelectableNodeWrapper(node);
    }

    static sealed class SelectableNodeWrapper implements SelectableNode<org.w3c.dom.Node>, SelectableElement.SelectableAttribute {

        protected final org.w3c.dom.Node node;

        SelectableNodeWrapper(org.w3c.dom.Node node) {
            this.node = node;
        }

        @Override
        public int getNodeType() {
            return node.getNodeType();
        }

        @Override
        public String getNodeName() {
            // on HTML-sourced trees (created by toW3CDocument), elements with
            // prefixed names (e.g. <o:bla>) are created via createElementNS which
            // splits the prefix (localName="bla"). Use the qualified name for
            // selector matching on HTML-sourced trees to match, keep localName
            // matching for XML-sourced trees.
            var doc = node instanceof org.w3c.dom.Document d ? d : node.getOwnerDocument();
            if (doc != null && doc.getUserData(ORIGIN) != null) {
                return node.getNodeName();
            }
            var localName = node.getLocalName();
            return localName != null ? localName : node.getNodeName();
        }

        @Override
        public org.w3c.dom.Node getParentNode() {
            return node.getParentNode();
        }

        @Override
        public org.w3c.dom.Node getFirstChild() {
            return node.getFirstChild();
        }

        @Override
        public boolean hasChildNodes() {
            return node.hasChildNodes();
        }

        @Override
        public List<org.w3c.dom.Node> getChildNodes() {
            var c = node.getChildNodes();
            return new Common.NodeList<>(c.getLength(), c::item);
        }

        @Override
        public Stream<org.w3c.dom.Node> getAllNodesMatchingAsStream(NodeMatcher<org.w3c.dom.Node> matcher, boolean onlyFirst, org.w3c.dom.Node base) {
            return getAllNodesMatchingWrapped(node, matcher, onlyFirst, base);
        }

        @Override
        public org.w3c.dom.Node getLastChild() {
            return node.getLastChild();
        }

        @Override
        public org.w3c.dom.Element getFirstElementChild() {
            var childNodes = node.getChildNodes();
            var count = childNodes.getLength();
            for (int i = 0; i < count; i++) {
                var childNode = childNodes.item(i);
                if (childNode.getNodeType() == org.w3c.dom.Node.ELEMENT_NODE) {
                    return (org.w3c.dom.Element) childNode;
                }
            }
            return null;
        }

        @Override
        public org.w3c.dom.Element getLastElementChild() {
            var childNodes = node.getChildNodes();
            for (int i = childNodes.getLength() - 1; i >= 0; i--) {
                var childNode = childNodes.item(i);
                if (childNode.getNodeType() == org.w3c.dom.Node.ELEMENT_NODE) {
                    return (org.w3c.dom.Element) childNode;
                }
            }
            return null;
        }

        @Override
        public org.w3c.dom.Element getPreviousElementSibling() {
            var previous = node.getPreviousSibling();
            while (previous != null && previous.getNodeType() != org.w3c.dom.Node.ELEMENT_NODE) {
                previous = previous.getPreviousSibling();
            }
            return previous != null ? (org.w3c.dom.Element) previous : null;
        }

        @Override
        public boolean isSameNode(org.w3c.dom.Node otherNode) {
            return node.isSameNode(otherNode);
        }

        @Override
        public String getTextContent() {
            return node.getTextContent();
        }

        @Override
        public String getLocalName() {
            return node.getLocalName() != null ? node.getLocalName() : node.getNodeName();
        }

        @Override
        public String getValue() {
            return node.getNodeValue();
        }
    }

    static final class SelectableElementWrapper extends SelectableNodeWrapper implements SelectableElement<org.w3c.dom.Node> {

        SelectableElementWrapper(org.w3c.dom.Element node) {
            super(node);
        }

        @Override
        public String getNamespaceURI() {
            return node.getNamespaceURI();
        }

        @Override
        public String getAttribute(String name) {
            var namedItem = node.getAttributes().getNamedItem(name);
            return namedItem != null ? namedItem.getNodeValue() : null;
        }

        @Override
        public List<? extends SelectableAttribute> getAttributes() {
            var attrs = node.getAttributes();
            var length = attrs.getLength();
            var result = new ArrayList<SelectableAttribute>(length);
            for (var i = 0; i < length; i++) {
                var attr = attrs.item(i);
                result.add(new SelectableNodeWrapper(attr));
            }
            return result;
        }

        @Override
        public String getAttributeNS(String namespace, String localName) {
            var attrs = node.getAttributes();
            var namedItem = attrs.getNamedItemNS(namespace, localName);
            return namedItem != null ? namedItem.getNodeValue() : null;
        }
    }

    /**
     * Match {@link org.w3c.dom.Node} using a {@link NodeMatcher}.
     *
     * @param node
     * @param matcher
     * @return
     */
    public static Stream<org.w3c.dom.Node> getAllNodesMatching(org.w3c.dom.Node node, NodeMatcher<org.w3c.dom.Node> matcher) {
        return getAllNodesMatching(node, matcher, false);
    }

    public static Stream<org.w3c.dom.Node> getAllNodesMatching(org.w3c.dom.Node node, NodeMatcher<org.w3c.dom.Node> matcher, boolean onlyFirstMatch) {
        Objects.requireNonNull(node, "node must not be null");
        Objects.requireNonNull(matcher, "matcher must not be null");
        return getAllNodesMatchingWrapped(node, matcher, onlyFirstMatch, node);
    }

    private static Stream<org.w3c.dom.Node> getAllNodesMatchingWrapped(org.w3c.dom.Node node, NodeMatcher<org.w3c.dom.Node> matcher, boolean onlyFirstMatch, org.w3c.dom.Node base) {
        return Common.stream(
                node,
                org.w3c.dom.Node::getFirstChild,
                org.w3c.dom.Node::getNextSibling,
                org.w3c.dom.Node::getParentNode,
                (n, b) -> matcher.matcher.test(wrap(n), wrap(b)),
                onlyFirstMatch,
                base
        );
    }
}
