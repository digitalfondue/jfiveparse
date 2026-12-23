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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Base class for all the nodes.
 */
public sealed abstract class Node implements SelectableNode<Node> permits Comment, Document, DocumentType, Element, Text, ProcessingInstruction {

    static final List<Node> EMPTY_LIST = List.of();

    Node parentNode;
    int idx = -1; // position of element inside the child list

    public static final String NAMESPACE_HTML = "http://www.w3.org/1999/xhtml";
    static final int NAMESPACE_HTML_ID = 1;
    public static final String NAMESPACE_SVG = "http://www.w3.org/2000/svg";
    static final int NAMESPACE_SVG_ID = 2;
    public static final String NAMESPACE_MATHML = "http://www.w3.org/1998/Math/MathML";
    static final int NAMESPACE_MATHML_ID = 3;

    public static final String NAMESPACE_XMLNS = "http://www.w3.org/2000/xmlns/";
    public static final String NAMESPACE_XML = "http://www.w3.org/XML/1998/namespace";
    public static final String NAMESPACE_XLINK = "http://www.w3.org/1999/xlink";


    static int toNamespaceId(String s) {
        if (s == null) {
            return 0;
        }
        return switch (s) {
            case NAMESPACE_HTML -> NAMESPACE_HTML_ID;
            case NAMESPACE_SVG -> NAMESPACE_SVG_ID;
            case NAMESPACE_MATHML -> NAMESPACE_MATHML_ID;
            case NAMESPACE_XMLNS -> 4;
            case NAMESPACE_XML -> 5;
            case NAMESPACE_XLINK -> 6;
            default -> 0;
        };
    }

    /**
     * {@link Element} node type value:
     */
    public static final int ELEMENT_NODE = 1;

    /**
     * {@link Text} node type value:
     */
    public static final int TEXT_NODE = 3;

    /**
     * {@link ProcessingInstruction} node type value:
     */
    public static final int PROCESSING_INSTRUCTION_NODE = 7;

    /**
     * {@link Comment} node type value:
     */
    public static final int COMMENT_NODE = 8;

    /**
     * {@link Document} node type value:
     */
    public static final int DOCUMENT_NODE = 9;

    /**
     * {@link DocumentType} node type value:
     */
    public static final int DOCUMENT_TYPE_NODE = 10;

    /**
     * @return the node type. See {@link #ELEMENT_NODE}, {@link #TEXT_NODE},
     *         {@link #COMMENT_NODE}, {@link #DOCUMENT_NODE} and
     *         {@link #DOCUMENT_TYPE_NODE}.
     */
    @Override
    public abstract int getNodeType();

    /**
     * @return the node name. Each concrete class will return a specific value.
     */
    @Override
    public abstract String getNodeName();

    /**
     * Get the parent node if present or else return null.
     */
    @Override
    public Node getParentNode() {
        return parentNode;
    }

    List<Node> getMutableChildNodes() {
        return EMPTY_LIST;
    }

    /**
     * Get the child nodes without generating allocations (wrapping with unmodifiable _or_ creating a mutable array).
     *
     * @return
     */
    List<Node> getRawChildNodes() {
        return EMPTY_LIST;
    }

    /**
     * Remove all child nodes from this node.
     */
    public void empty() {
        List<Node> children = getMutableChildNodes();
        if (children == EMPTY_LIST) {
            return;
        }

        for (Node n : children) {
            n.parentNode = null;
            n.idx = -1;
        }

        children.clear();
    }

    /**
     * Get the number of child of the current node.
     */
    public int getChildCount() {
        return getRawChildNodes().size();
    }

    /**
     * Append the {@link Node} at the end of this node. If the node has a
     * parentNode defined, it will be removed from the original parent.
     */
    public void appendChild(Node node) {
        appendChild(node, true);
    }

    void appendChild(Node node, boolean checkConsistency) {
        Objects.requireNonNull(node);
        if (checkConsistency) {
            checkConsistency(node, null);
        }
        List<Node> children = getMutableChildNodes();
        insertChildren(children.size(), node, checkConsistency);
    }

    /**
     * Insert the {@link Node} at the given position. If the node has a
     * parentNode defined, it will be removed from the original parent.
     *
     * @param position
     *            the index
     * @param node
     *            the node to be inserted
     */
    public void insertChildren(int position, Node node) {
        Objects.requireNonNull(node);
        checkConsistency(node, null);
        List<Node> children = getMutableChildNodes();
        boolean moveWithinSameParent = node.parentNode == this && node.idx >= 0;
        int maxPosition = moveWithinSameParent ? children.size() - 1 : children.size();
        if (position < 0 || position > maxPosition) {
            throw new IndexOutOfBoundsException("Index " + position + " is out of bound");
        }
        if (moveWithinSameParent && node.idx < position) {
            // insertChildren(int, Node, boolean) decrements the position when an existing child is
            // moved forward: compensate so the node lands exactly at the requested index
            position++;
        }
        insertChildren(position, node, false);
    }

    void insertChildren(int position, Node node, boolean checkConsistency) {
        Objects.requireNonNull(node);
        if (checkConsistency) {
            checkConsistency(node, null);
        }
        List<Node> children = getMutableChildNodes();
        if (position < 0 || position > children.size()) {
            throw new IndexOutOfBoundsException("Index " + position + " is out of bound");
        }
        //
        // check doctype position in a document
        if (this instanceof Document && node instanceof DocumentType) {
            for (int i = 0; i < position; i++) {
                if (children.get(i) instanceof Element) {
                    throw new IllegalArgumentException("A doctype cannot be inserted after the document element");
                }
            }
        }
        // an element cannot be inserted before a doctype either
        if (this instanceof Document && node instanceof Element) {
            int currentIndex = node.parentNode == this ? node.idx : -1;
            int finalPos = currentIndex >= 0 && currentIndex < position ? position - 1 : position;
            for (Node c : children) {
                if (c instanceof DocumentType) {
                    int cIdx = currentIndex >= 0 && currentIndex < c.idx ? c.idx - 1 : c.idx;
                    if (cIdx >= finalPos) {
                        throw new IllegalArgumentException("An element cannot be inserted before a doctype");
                    }
                }
            }
        }
        //

        Node previousParent = node.parentNode;

        // case where we insert/move existing child
        if (previousParent == this) {
            int currentIndex = node.idx;
            if (currentIndex >= 0) {
                removeChild(children, currentIndex);
                if (currentIndex < position) {
                    // adjust position
                    // example children [a 0, b 1, c 2, d 3]
                    // b: currentIndex 1, position 3
                    // after removing, we got [a, c, d]
                    // the position cannot be 4, but it should 3
                    position--;
                }
            }
        } else if (previousParent != null) {
            removeChild(previousParent.getMutableChildNodes(), node.idx);
        }

        node.parentNode = this;
        insertChild(children, position, node);
    }

    /**
     * Insert the {@link Node} before another {@link Node}.
     *
     * @param toInsert
     *            the node to be inserted
     * @param referenceNode
     *            if the node is not a child of this node, the insertion will
     *            fail silently. If null, it will append at the end.
     */
    public void insertBefore(Node toInsert, Node referenceNode) {
        Objects.requireNonNull(toInsert);
        if (referenceNode == null) {
            appendChild(toInsert);
            return;
        }
        if (referenceNode.parentNode == this) {
            insertChildren(referenceNode.idx, toInsert, true);
        }
    }

    /**
     * Replace a node with another one.
     *
     * @param node
     *            the new node
     * @param oldChild
     *            the node to be replaced
     */
    public void replaceChild(Node node, Node oldChild) {
        Objects.requireNonNull(node);
        Objects.requireNonNull(oldChild);
        if (oldChild.parentNode != this) {
            throw new IllegalArgumentException("The node to be replaced is not a child of this node");
        }
        checkConsistency(node, oldChild);
        if (node == oldChild) {
            return;
        }
        List<Node> children = getMutableChildNodes();
        int idx = oldChild.idx;

        // enforce document child order rules
        if (this instanceof Document && (node instanceof DocumentType || node instanceof Element)) {
            boolean isInternalMove = node.parentNode == this;
            int finalIdx = isInternalMove && node.idx < idx ? idx - 1 : idx;
            for (Node c : children) {
                if (c == node || c == oldChild) {
                    continue;
                }
                int cIdx = isInternalMove && node.idx < c.idx ? c.idx - 1 : c.idx;
                if (node instanceof DocumentType && c instanceof Element && cIdx < finalIdx) {
                    throw new IllegalArgumentException("A doctype cannot be inserted after the document element");
                }
                if (node instanceof Element && c instanceof DocumentType && cIdx > finalIdx) {
                    throw new IllegalArgumentException("An element cannot be inserted before a doctype");
                }
            }
        }

        Node previousParent = node.parentNode;
        if (previousParent == this) {
            // handle case node has the same parent as before
            int currentIndex = node.idx;
            if (currentIndex >= 0) {
                // we need to adjust the idx,
                // as we remove it and will shift all
                removeChild(children, currentIndex);
                if (currentIndex < idx) {
                    idx--;
                }
            }
        } else if (previousParent != null) {
            removeChild(previousParent.getMutableChildNodes(), node.idx);
        }
        node.parentNode = this;
        node.idx = idx;
        children.set(idx, node);
        oldChild.parentNode = null;
        oldChild.idx = -1;
    }

    /**
     * Remove a child node.
     *
     * @param node
     *            the node to be removed
     */
    public void removeChild(Node node) {
        Objects.requireNonNull(node);
        List<Node> children = getMutableChildNodes();
        if (children == EMPTY_LIST ||  node.parentNode != this) {
            throw new IllegalArgumentException("The node to be removed is not a child of this node");
        }
        removeChild(children, node.idx);
        node.parentNode = null;
        node.idx = -1;
    }

    /**
     * Get the child nodes. The list is <strong>not</strong> modifiable.
     */
    @Override
    public List<Node> getChildNodes() {
        return EMPTY_LIST;
    }

    /**
     * Get the first child, if present or else null.
     */
    public Node getFirstChild() {
        List<Node> children = getRawChildNodes();
        return children.isEmpty() ? null : children.get(0);
    }

    /**
     * Get the last child, if present or else null.
     */
    @Override
    public Node getLastChild() {
        List<Node> children = getRawChildNodes();
        return children.isEmpty() ? null : children.get(children.size() - 1);
    }

    /**
     * Get the first <strong>{@link Element}</strong> child, if present or else
     * null.
     */
    @Override
    public Element getFirstElementChild() {
        for (Node n : getRawChildNodes()) {
            if (n instanceof Element e) {
                return e;
            }
        }
        return null;
    }

    /**
     * Get the last <strong>{@link Element}</strong> child, if present or else
     * null.
     */
    @Override
    public Element getLastElementChild() {
        List<Node> children = getRawChildNodes();
        for (int i = children.size() - 1; i >= 0; i--) {
            Node n = children.get(i);
            if (n instanceof Element e) {
                return e;
            }
        }
        return null;
    }

    /**
     * Get the previous sibling {@link Node} if present, or else null.
     */
    public Node getPreviousSibling() {
        if (parentNode == null) {
            return null;
        }
        return idx <= 0 ? null : parentNode.getRawChildNodes().get(idx - 1);
    }

    /**
     * Get the previous <strong>{@link Element}</strong> sibling if present, or
     * else null.
     */
    public Element getPreviousElementSibling() {
        if (parentNode == null) {
            return null;
        }
        List<Node> siblings = parentNode.getRawChildNodes();
        for (int i = idx - 1; i >= 0; i--) {
            if (siblings.get(i) instanceof Element e) {
                return e;
            }
        }
        return null;
    }

    /**
     * Get the next sibling {@link Node} if present, or else null.
     */
    public Node getNextSibling() {
        if (parentNode == null) {
            return null;
        }
        List<Node> siblings = parentNode.getRawChildNodes();
        return idx == siblings.size() - 1 ? null : siblings.get(idx + 1);
    }

    /**
     * Get the next <strong>{@link Element}</strong> sibling if present, or else
     * null.
     */
    public Element getNextElementSibling() {
        if (parentNode == null) {
            return null;
        }
        List<Node> siblings = parentNode.getRawChildNodes();
        int count = siblings.size();

        for (int i = idx + 1; i < count; i++) {
            if (siblings.get(i) instanceof Element e) {
                return e;
            }
        }
        return null;
    }

    /**
     * @return true if this node has at least one child.
     */
    @Override
    public boolean hasChildNodes() {
        return !getRawChildNodes().isEmpty();
    }

    /**
     * Traverse the children of this node in <a href=
     * "https://html.spec.whatwg.org/multipage/infrastructure.html#tree-order"
     * >"tree order"</a>.
     */
    // As described in
    // http://www.drdobbs.com/database/a-generic-iterator-for-tree-traversal/184404325
    public void traverse(NodesVisitor visitor) {
        Objects.requireNonNull(visitor, "visitor must not be null");
        traverse((BaseNodesVisitor<Node>) visitor);
    }

    private void traverse(BaseNodesVisitor<Node> visitor) {
        Node node = getFirstChild();
        while (node != null) {
            visitor.start(node);
            if (visitor.complete()) {
                return;
            }
            if (node.hasChildNodes()) {
                node = node.getFirstChild();
            } else {
                while (node != this && node.getNextSibling() == null) {
                    visitor.end(node);
                    if (visitor.complete()) {
                        return;
                    }
                    node = node.getParentNode();
                }

                if (node == this) {
                    break;
                }
                visitor.end(node);
                if (visitor.complete()) {
                    return;
                }

                node = node.getNextSibling();
            }
        }
    }

    /**
     * Traverse this node and his child.
     */
    public void traverseWithCurrentNode(NodesVisitor visitor) {
        visitor.start(this);
        if (visitor.complete()) {
            return;
        }
        traverse(visitor);
        if (!visitor.complete()) {
            visitor.end(this);
        }
    }

    /**
     * Get all the nodes matching the given matcher. The nodes will be returned
     * in "tree order". See {@link Selector}.
     */
    public List<Node> getAllNodesMatching(NodeMatcher<Node> matcher) {
        return getAllNodesMatching(matcher, false);
    }

    /**
     * Get all the nodes matching the given matcher. The nodes will be returned
     * in "tree order". If the second parameter is true, the traversal will stop
     * on the first match. See {@link Selector}.
     */
    public List<Node> getAllNodesMatching(NodeMatcher<Node> matcher, boolean onlyFirstMatch) {
        return getAllNodesMatchingAsStream(matcher, onlyFirstMatch, this).toList();
    }


    public Stream<Node> getAllNodesMatchingAsStream(NodeMatcher<Node> matcher) {
        return getAllNodesMatchingAsStream(matcher, false, this);
    }

    @Override
    public Stream<Node> getAllNodesMatchingAsStream(NodeMatcher<Node> matcher, boolean onlyFirstMatch, Node base) {
        return Common.stream(
                this,
                Node::getFirstChild,
                Node::getNextSibling,
                Node::getParentNode,
                matcher.matcher::test,
                onlyFirstMatch,
                base
        );
    }

    /**
     * Get all the {@link Element} that match the given name. The elements will
     * be returned in "tree order".
     */
    public List<Element> getElementsByTagName(String tagTame) {
        var name = Common.nullToString(tagTame);
        boolean all = "*".equals(name);
        String asciiLowerName = Common.convertToAsciiLowerCase(name);
        return getAllNodesMatchingAsStream(new NodeMatcher<>((n, base) -> {
            if (!(n instanceof Element e)) {
                return false;
            }
            if (all) {
                return true;
            }
            return e.namespaceID == NAMESPACE_HTML_ID
                    ? asciiLowerName.equals(e.nodeName)
                    : name.equals(e.nodeName);
        }), false, this).map(Element.class::cast).toList();
    }

    /**
     * Get all the {@link Element} that match the given namespace and name. The
     * elements will be returned in "tree order".
     */
    public List<Element> getElementsByTagNameNS(String namespace, String tagName) {
        String name = Common.nullToString(tagName);
        String normalizedNamespace = Common.isEmpty(namespace) ? null : namespace;
        boolean allName = "*".equals(name);
        boolean allNS = "*".equals(normalizedNamespace);
        return getAllNodesMatchingAsStream(new NodeMatcher<>((n, base) -> n instanceof Element e
                        && (allName || Objects.equals(name, localNameOf(e)))
                        && (allNS || Objects.equals(normalizedNamespace, e.namespaceURI))), false, this)
                .map(Element.class::cast)
                .toList();
    }

    // see C-58 test
    private static String localNameOf(Element e) {
        String nodeName = e.nodeName;
        int idx = nodeName.indexOf(':');
        return idx >= 0 ? nodeName.substring(idx + 1) : nodeName;
    }

    /**
     * Get the element with the given id. The id is case-sensitive. If in the
     * documents there are more than one element with the same id, the first
     * element found during the traversal will be returned.
     */
    public Element getElementById(String idValue) {
        idValue = Common.nullToString(idValue);
        if (idValue.isEmpty()) {
            return null;
        }
        return getAllNodesMatchingAsStream(Selector.select().id(idValue).toMatcher(), true, this)
                .findFirst().map(Element.class::cast).orElse(null);
    }

    /**
     * Return true if node is this node or a descendant of this node.
     *
     * @param node
     * @return
     */
    public boolean contains(Node node) {
        return isSameNode(node) || getAllNodesMatchingAsStream(new NodeMatcher<>((n, b) -> n.isSameNode(node)), true, this).anyMatch(s -> true);
    }

    /**
     * Get the text content of the node.
     */
    @Override
    public String getTextContent() {
        if (!hasChildNodes()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        traverse((n) -> {
            if (n instanceof Text t) {
                sb.append(t.getData());
            }
        });
        return sb.toString();
    }

    public void setTextContent(String text) {
        empty();
        if (Common.notEmpty(text)) {
            appendChild(new Text(text));
        }
    }

    /**
     * The normalize() method removes empty Text nodes, and joins adjacent Text nodes.
     */
    public void normalize() {
        ArrayDeque<Node> pending = new ArrayDeque<>();
        pending.push(this);
        while (!pending.isEmpty()) {
            pending.pop().normalize(pending);
        }
    }


    private void normalize(ArrayDeque<Node> pending) {
		List<Node> children = new ArrayList<>(getRawChildNodes());

		// iterator helpers
		Text text = null;
		StringBuilder concatenatedText = null;
        // TODO: check if we can simplify
		for (Node n : children) {
			// start accumulating texts node
			if (text == null && n instanceof Text textNode) {
				text = textNode;
				concatenatedText = new StringBuilder();
				concatenatedText.append(textNode.getData());
			}
			// continue accumulating texts node
			else if (text != null && n instanceof Text textNode) {
                if (concatenatedText.isEmpty() && !textNode.getData().isEmpty()) {
                    removeChild(text);
                    text = textNode;
                    concatenatedText.append(textNode.getData());
                } else {
                    concatenatedText.append(textNode.getData());
                    removeChild(n);
                }
			}
			// stop accumulating node and add current
			else if (text != null) {
				updateOrRemoveTextNodeWith(text, concatenatedText);
				concatenatedText = null;
				text = null;
                pending.push(n);
			} else {
                pending.push(n);
			}
		}

		if (concatenatedText != null) {
			updateOrRemoveTextNodeWith(text, concatenatedText);
		}
    }

    /**
     * Clone only the node.
     *
     * @return
     */
    public Node cloneNode() {
    	return cloneNode(false);
    }

    /**
     * Tests whether two nodes are the same, that is if they reference the same object.
     *
     * See https://developer.mozilla.org/en-US/docs/Web/API/Node/isSameNode
     *
     * @param other
     * @return
     */
    @Override
    public boolean isSameNode(Node other) {
        return this == other;
    }

    /**
     * Clone the node. If the deep parameter is true, the copy will include the children.
     *
     * @param deep
     * @return
     */
    public abstract Node cloneNode(boolean deep);

    /**
     * Check if the node is equal to the parameter.
     *
     * See <a href="https://dom.spec.whatwg.org/#concept-node-equals">...</a>
     *
     * @param other
     * @return
     */
    public abstract boolean isEqualNode(Node other);

    /**
     * Null safe static isEqualNode helper
     *
     * @param a
     * @param b
     * @return
     */
    static boolean nodesEquals(Node a, Node b) {
        if (a != null && b != null) {
            return a.isEqualNode(b);
        } else {
            return a == null && b == null;
        }
    }

	private void updateOrRemoveTextNodeWith(Text text, StringBuilder concatenatedText) {
        if (concatenatedText.isEmpty()) {
            removeChild(text);
        } else {
            text.setData(concatenatedText.toString());
        }
	}

    private void checkConsistency(Node node, Node oldChild) {

        // Comment, Document, DocumentType, Element, Text, ProcessingInstruction
        // CharacterData -> Text, Comment, ProcessingInstruction
        // https://developer.mozilla.org/en-US/docs/Web/API/Node/appendChild#exceptions
        if (!(this instanceof Document || this instanceof Element)) {
            throw new IllegalArgumentException("This node type does not support this method");
        }
        if (!(node instanceof DocumentType || node instanceof Element ||
                node instanceof Text || node instanceof Comment || node instanceof ProcessingInstruction)) {
            throw new IllegalArgumentException("This node type does not support this method");
        }
        if (node instanceof Text && this instanceof Document) {
            throw new IllegalArgumentException("This node type does not support this method");
        }
        if (node instanceof DocumentType && !(this instanceof Document)) {
            throw new IllegalArgumentException("This node type does not support this method");
        }
        for (Node p = this; p != null; p = p.parentNode) {
            if (p == node) {
                throw new IllegalArgumentException("The new child element contains the parent");
            }
        }
        if (this instanceof Document) {
            if (node instanceof Element) {
                for (Node c : getRawChildNodes()) {
                    if (c instanceof Element && c != node && c != oldChild) {
                        throw new IllegalArgumentException("Only one element on document allowed");
                    }
                }
            } else if (node instanceof DocumentType) {
                for (Node c : getRawChildNodes()) {
                    if (c instanceof DocumentType && c != node && c != oldChild) {
                        throw new IllegalArgumentException("Only one documentType on document allowed");
                    }
                }
            }
        }

        // TODO: will also need to check the case of document with more than one element + document fragment
    }

    @Override
    public String toString() {
        return getNodeName();
    }


    static void insertChild(List<Node> children, int pos, Node node) {
        children.add(pos, node);
        node.idx = pos;
        for (int i = pos + 1; i < children.size(); i++) {
            children.get(i).idx = i;
        }
    }

    static void removeChild(List<Node> children, int pos) {
        children.remove(pos);
        for (int i = pos; i < children.size(); i++) {
            children.get(i).idx = i;
        }
    }

    public Document getOwnerDocument() {
        for (Node n = getParentNode(); n != null; n = n.getParentNode()) {
            if (n instanceof Document d) {
                return d;
            }
        }
        return null;
    }
}
