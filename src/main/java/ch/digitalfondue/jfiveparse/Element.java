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

import java.util.*;

/**
 * Represent an Element (e.g. "&lt;div&gt;").
 */
public final class Element extends Node implements SelectableElement<Node> {

    final String nodeName;
    final String originalNodeName;
    final String namespaceURI;
    final int namespaceID;
    final int nodeNameID;
    Attributes attributes;

    private List<Node> childNodes = null;

    /**
     * Create an element in the {@link Node#NAMESPACE_HTML} namespace with no
     * attributes.
     * 
     * @param name
     */
    public Element(String name) {
        this(name, Node.NAMESPACE_HTML);
    }

    /**
     * Create an element in the given namespace with no attributes.
     * 
     * @param name
     * @param nameSpace
     */
    public Element(String name, String nameSpace) {
        this(name, nameSpace, null);
    }

    /**
     * Create an element in the given namespace with attributes.
     * 
     * @param name
     * @param nameSpace
     * @param attributes
     * @throws IllegalStateException if the attributes or any of their nodes already belong to another element
     */
    public Element(String name, String nameSpace, Attributes attributes) {
        name = Common.nullToString(name);
        if (!Common.isValidTagName(name)) {
            throw new IllegalArgumentException("Tag name ('" + name + "') is not valid");
        }
        nameSpace = Common.notEmpty(nameSpace) ? nameSpace : null;
        validateNamespace(name, nameSpace);
        var lowerCased = Common.convertToAsciiLowerCase(name);
        this.nodeName = Node.NAMESPACE_HTML.equals(nameSpace) ? lowerCased : name;
        this.originalNodeName = name;
        this.nodeNameID = Common.tagNameToID(lowerCased);
        this.namespaceURI = nameSpace;
        this.namespaceID = Node.toNamespaceId(nameSpace);
        if (attributes != null) {
            attributes.setOwnerElement(this);
            attributes.html = Node.NAMESPACE_HTML_ID == namespaceID;
            if (Node.NAMESPACE_HTML_ID == namespaceID) {
                for (var attribute : attributes) {
                    if (attribute.getNamespace() == null && !attribute.isNamespaceAware()) {
                        attribute.setNameAndLocalName(Common.convertToAsciiLowerCase(attribute.getName()));
                    }
                }
            }
        }
        this.attributes = attributes;
    }

    private static void validateNamespace(String qualifiedName, String namespace) {
        // https://dom.spec.whatwg.org/#validate-and-extract
        String prefix = null;
        var separator = qualifiedName.indexOf(':');
        if (separator >= 0) {
            prefix = qualifiedName.substring(0, separator);
            var localName = qualifiedName.substring(separator + 1);
            if (!Common.isValidNamespacePrefix(prefix)) {
                throw new IllegalArgumentException("The namespace prefix '" + prefix + "' of the qualified name '" + qualifiedName + "' is not valid");
            }
            if (!Common.isValidTagName(localName)) {
                throw new IllegalArgumentException("The local name '" + localName + "' of the qualified name '" + qualifiedName + "' is not valid");
            }
            if (namespace == null) {
                throw invalidNamespaceException(qualifiedName, namespace);
            }
            if ("xml".equals(prefix) && !Node.NAMESPACE_XML.equals(namespace)) {
                throw invalidNamespaceException(qualifiedName, namespace);
            }
        }
        if (Node.NAMESPACE_XMLNS.equals(namespace)) {
            if (!"xmlns".equals(qualifiedName) && !"xmlns".equals(prefix)) {
                throw invalidNamespaceException(qualifiedName, namespace);
            }
        } else if ("xmlns".equals(qualifiedName) || "xmlns".equals(prefix)) {
            throw invalidNamespaceException(qualifiedName, namespace);
        }
    }

    private static IllegalArgumentException invalidNamespaceException(String qualifiedName, String namespace) {
        return new IllegalArgumentException("The namespace URI provided ('" + (namespace == null ? "" : namespace)
                + "') is not valid for the qualified name provided ('" + qualifiedName + "').");
    }

    Element(String name,
            int nameID,
            String originalName,
            String nameSpace,
            int namespaceID,
            Attributes attributes) {
        this.nodeName = name;
        this.nodeNameID = nameID;
        this.originalNodeName = originalName;
        this.namespaceURI = nameSpace;
        this.namespaceID = namespaceID;
        if (attributes != null) {
            attributes.setOwnerElement(this);
            attributes.html = Node.NAMESPACE_HTML_ID == namespaceID;
        }
        this.attributes = attributes;
    }

    /**
     * @see Node#getChildNodes().
     */
    @Override
    public List<Node> getChildNodes() {
        return Collections.unmodifiableList(getMutableChildNodes());
    }

    @Override
    List<Node> getRawChildNodes() {
        return childNodes == null ? EMPTY_LIST : childNodes;
    }

    @Override
    List<Node> getMutableChildNodes() {
        if (childNodes == null) {
            this.childNodes = new ArrayList<>(2);
        }
        return childNodes;
    }

    @Override
    public int getNodeType() {
        return ELEMENT_NODE;
    }

    /**
     * Return the node name. If the {@link Element} is a "div" element, the
     * {@link String} "div" will be returned.
     */
    @Override
    public String getNodeName() {
        return nodeName;
    }

    /**
     * Return the namespace.
     */
    @Override
    public String getNamespaceURI() {
        return namespaceURI;
    }

    // Case handling is delegated to Attributes: it lower-cases the name when the
    // owning element is in the HTML namespace and is exact otherwise.
    public boolean containsAttribute(String name) {
        return attributes != null && attributes.containsKey(name);
    }


    public String getAttributeValue(String name) {
        return attributes != null ? attributes.getNamedItem(name) : null;
    }

    void setInnerHtml(List<Node> nodes) {
        empty();
        for (Node n : nodes) {
            appendChild(n);
        }
    }

    private static Element checkParentNoteInsertAdjacent(Node parentNode) {
        if (parentNode == null) {
            return null;
        }
        if (!(parentNode instanceof Element parentNodeElement)) {
            throw new IllegalArgumentException("The element has no parent.");
        }
        return parentNodeElement;
    }

    private Node insertAdjacentNode(String position, Node node) {
        Objects.requireNonNull(position, "position must not be null");
        position = Common.convertToAsciiLowerCase(position);
        Node parentNode = getParentNode();
        switch (position) {
            case "beforebegin":
                if (checkParentNoteInsertAdjacent(parentNode) == null) {
                    return null;
                }
                parentNode.insertBefore(node, this);
                break;
            case "afterbegin":
                insertChildren(0, node);
                break;
            case "beforeend":
                appendChild(node);
                break;
            case "afterend":
                if(checkParentNoteInsertAdjacent(parentNode) == null) {
                    return null;
                }
                parentNode.insertChildren(idx + 1, node, true);
                break;
            default:
                throw new IllegalArgumentException("The position provided ('" + position + "') is not one of 'beforeBegin', 'afterBegin', 'beforeEnd', or 'afterEnd'.");
        }
        return node;
    }

    public Element insertAdjacentElement(String position, Element element) {
        Objects.requireNonNull(element, "element must not be null");
        return (Element) insertAdjacentNode(position, element);
    }

    public void insertAdjacentText(String position, String text) {
        insertAdjacentNode(position, new Text(text));
    }

    private static Element insertAdjacentHTMLFragmentContext(Element context) {
        if (Common.isHtmlNS(context, Common.ELEMENT_HTML_ID)) {
            return new Element("body", Node.NAMESPACE_HTML);
        }
        return context;
    }

    private Parser buildParser() {
        // take into account the scriptingFlag
        var doc = getOwnerDocument();
        return doc != null && !doc.scriptingFlag ? new Parser(Set.of(Option.SCRIPTING_DISABLED)) : new Parser();
    }

    public void insertAdjacentHTML(String position, String html) {
        Objects.requireNonNull(position, "position must not be null");
        html = Common.nullToString(html);
        position = Common.convertToAsciiLowerCase(position);
        Parser parser = buildParser();
        Node parentNode = getParentNode();

        switch (position) {
            case "beforebegin":
                Element beforeBeginContext = checkParentNoteInsertAdjacent(parentNode);
                if (beforeBeginContext == null) {
                    return;
                }
                for (Node node : parser.parseFragment(insertAdjacentHTMLFragmentContext(beforeBeginContext), html)) {
                    parentNode.insertBefore(node, this);
                }
                break;
            case "afterbegin":
                int afterBeginIndex = 0;
                for (Node node : parser.parseFragment(insertAdjacentHTMLFragmentContext(this), html)) {
                    insertChildren(afterBeginIndex++, node);
                }
                break;
            case "beforeend":
                for (Node node : parser.parseFragment(insertAdjacentHTMLFragmentContext(this), html)) {
                	appendChild(node);
                }
                break;
            case "afterend":
                Element afterEndContext = checkParentNoteInsertAdjacent(parentNode);
                if (afterEndContext == null) {
                    return;
                }
                int afterEndIndex = idx + 1;
                for (Node node : parser.parseFragment(insertAdjacentHTMLFragmentContext(afterEndContext), html)) {
                    parentNode.insertChildren(afterEndIndex++, node);
                }
                break;
            default:
                throw new IllegalArgumentException("The position provided ('" + position + "') is not one of 'beforeBegin', 'afterBegin', 'beforeEnd', or 'afterEnd'.");
        }
    }

    public void setInnerHTML(String html) {
        setInnerHtml(buildParser().parseFragment(this, Objects.requireNonNull(html, "html must not be null")));
    }

    @Override
    public Attributes getAttributes() {
        if (attributes == null) {
            attributes = new Attributes();
            attributes.html = Node.NAMESPACE_HTML_ID == namespaceID;
            attributes.setOwnerElement(this);
        }
        return attributes;
    }

    /**
     * Get the attribute value. Return null if the attribute is not present.
     * 
     * Case-insensitive for HTML elements, case-sensitive otherwise.
     * 
     * @param name
     * @return
     */
    @Override
    public String getAttribute(String name) {
        return getAttributeValue(name);
    }

    /**
     * Get the attribute node.
     * 
     * @param name
     * @return
     */
    public AttributeNode getAttributeNode(String name) {
        return attributes != null ? attributes.get(name) : null;
    }

    /**
     * Set the attribute name to the given value.
     * 
     * The name is converted to lowercase for HTML elements.
     * 
     * @param name
     * @param value
     */
    public void setAttribute(String name, String value) {
        getAttributes().put(name, value);
    }

    /**
     * Remove the attributed with the given name.
     * 
     * @param name
     */
    public void removeAttribute(String name) {
        if (attributes != null) {
            attributes.remove(name);
        }
    }

    @Override
    public String getAttributeNS(String namespaceURI, String localName) {
        return attributes != null ? attributes.getNamedItemNS(namespaceURI, localName) : null;
    }

    public AttributeNode getAttributeNodeNS(String namespaceURI, String localName) {
        return attributes != null ? attributes.get(namespaceURI, localName) : null;
    }

    public boolean hasAttributeNS(String namespaceURI, String localName) {
        return attributes != null && attributes.containsKey(namespaceURI, localName);
    }

    public void setAttributeNS(String namespaceURI, String qualifiedName, String value) {
        getAttributes().put(namespaceURI, qualifiedName, value);
    }

    public void removeAttributeNS(String namespaceURI, String localName) {
        if (attributes != null) {
            attributes.remove(namespaceURI, localName);
        }
    }

    public AttributeNode setAttributeNode(AttributeNode attribute) {
        return getAttributes().set(attribute);
    }

    /**
     * See {@link #getNodeName()}.
     */
    @Override
    public String toString() {
        return nodeName;
    }

    /**
     * Get the value from the attribute class (or empty string if not present).
     */
    public String getClassName() {
        var res = getAttributeNS(null, "class");
        return res == null ? "" : res;
    }

    /**
     * Get a list of class names. Changes on this list is reflected on the class
     * attribute.
     */
    public DOMTokenList getClassList() {
        return new DOMTokenList(this, "class");
    }

    /**
     * Get the element id, or null if not defined.
     * 
     * @return
     */
    public String getId() {
        return getAttributeNS(null, "id");
    }

    /**
     * Set the element id
     * 
     * @param id
     */
    public void setId(String id) {
        getAttributes().put(null, "id", id);
    }

    /**
     * Return true if it has at least one attribute.
     * 
     * @return
     */
    public boolean hasAttributes() {
        return attributes != null && !attributes.isEmpty();
    }

    /**
     * Return true if the Element has an attribute with the name.
     * 
     * Case-insensitive for HTML elements, case-sensitive otherwise.
     * 
     * @param name
     * @return
     */
    public boolean hasAttribute(String name) {
        return containsAttribute(name);
    }

	@Override
	public Node cloneNode(boolean deep) {
        Element clone = new Element(nodeName, nodeNameID, originalNodeName, namespaceURI, namespaceID, attributes == null ? null : attributes.copy());
        if (!deep) {
            return clone;
        }
        if (childNodes != null) {
            clone.childNodes = new ArrayList<>(childNodes.size());
            for (Node node : childNodes) {
                Node clonedChild = node.cloneNode(true);
                clonedChild.parentNode = clone;
                insertChild(clone.childNodes, clone.childNodes.size(), clonedChild);
            }
        }
        return clone;
	}

    @Override
    public boolean isEqualNode(Node other) {
        if (this == other) {
            return true;
        }
        if (other instanceof Element otherElement) {
            var count = getChildCount();
            var equalityCheck = Objects.equals(getNodeName(), otherElement.getNodeName()) &&
                    Objects.equals(getNamespaceURI(), otherElement.getNamespaceURI()) &&
                    Objects.equals(count, otherElement.getChildCount()) &&
                    Objects.equals(
                            hasAttributes() ? getAttributes() : null,
                            otherElement.hasAttributes() ? otherElement.getAttributes() : null);

            if (!equalityCheck) {
                return false;
            }

            for (var i = 0; i < count; i++) {
                if (!Node.nodesEquals(childNodes.get(i), otherElement.childNodes.get(i))) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    /**
     * Get the html content of the child of this node.
     */
    public String getInnerHTML() {
        return getInnerHTML(Option.EMPTY_OPTIONS);
    }

    /**
     *
     * Get the html content of the child of this node.
     *
     * @param options
     *            serialization {@link Option}.
     * @return
     */
    public String getInnerHTML(Set<Option> options) {
        if (Common.isVoidTag(nodeNameID) && NAMESPACE_HTML_ID == namespaceID) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        traverse(new HtmlSerializer(sb, HtmlSerializer.checkScriptingFlag(this, options)));
        return sb.toString();
    }

    /**
     * Get the html content of this node and his child.
     */
    public String getOuterHTML() {
        return getOuterHTML(Option.EMPTY_OPTIONS);
    }

    /**
     * Get the html content of the child of this node.
     *
     * @param options
     *            serialization {@link Option}.
     * @return
     */
    public String getOuterHTML(Set<Option> options) {
        StringBuilder sb = new StringBuilder();
        traverseWithCurrentNode(new HtmlSerializer(sb, HtmlSerializer.checkScriptingFlag(this, options)));
        return sb.toString();
    }


    /**
     * Return the tag name. See https://developer.mozilla.org/en-US/docs/Web/API/Element/tagName.
     *
     * @return
     */
    public String getTagName() {
        if (Node.NAMESPACE_HTML_ID == namespaceID) {
            return Common.convertToAsciiUpperCase(nodeName);
        } else {
            return originalNodeName;
        }
    }

    /**
     * Return true if it matches the provided css selector. See https://developer.mozilla.org/en-US/docs/Web/API/Element/matches
     *
     * @param cssSelector
     * @return
     */
    public boolean matches(String cssSelector) {
        return Selector.parseSelector(cssSelector).matcher.test(this, this);
    }
}
