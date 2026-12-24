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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Represent a document.
 */
public final class Document extends Node {


    boolean scriptingFlag = true;

    private final List<Node> childNodes = new ArrayList<>(2);

    @Override
    public int getNodeType() {
        return DOCUMENT_NODE;
    }

    @Override
    public List<Node> getChildNodes() {
        return Collections.unmodifiableList(childNodes);
    }

    @Override
    List<Node> getMutableChildNodes() {
        return childNodes;
    }

    @Override
    List<Node> getRawChildNodes() {
        return childNodes;
    }

    public void setDoctype(DocumentType doctype) {
        var currentDoctype = getDoctype();
        if (currentDoctype != null && doctype != null) {
            replaceChild(doctype, currentDoctype);
        } else if (currentDoctype != null) {
            removeChild(currentDoctype);
        } else if (doctype != null) {
            insertChildren(0, doctype);
        }
    }

    public DocumentType getDoctype() {
        for (var n : childNodes) {
            if (n instanceof DocumentType dt) {
                return dt;
            }
        }
        return null;
    }

    public Element getDocumentElement() {
        return getFirstElementChild();
    }

    private Element getChildOfDocumentElementMatching(int nameId1, int nameId2) {
        Element e = getFirstElementChild();
        if (e != null && Common.isHtmlNS(e, Common.ELEMENT_HTML_ID)) {
            for (Node c : e.getRawChildNodes()) {
                if (c instanceof Element ce && NAMESPACE_HTML_ID == ce.namespaceID && (ce.nodeNameID == nameId1 || ce.nodeNameID == nameId2)) {
                    return ce;
                }
            }
        }
        return null;
    }

    /**
     * @return the "head" element child of the HTML document element, or {@code null}
     */
    public Element getHead() {
        return getChildOfDocumentElementMatching(Common.ELEMENT_HEAD_ID, Common.ELEMENT_HEAD_ID);
    }

    /**
     * @return the "body" or "frameset" element child of the HTML document element, or {@code null}
     */
    public Element getBody() {
        return getChildOfDocumentElementMatching(Common.ELEMENT_BODY_ID, Common.ELEMENT_FRAMESET_ID);
    }

    /**
     * Set the body. Accept a body or frameset element in the HTML namespace.
     *
     * @param element the new body element
     * @throws IllegalStateException if the document element is missing or is not an "html" element
     *                               in the HTML namespace
     * @throws IllegalArgumentException if the element is not a "body" or "frameset" element in the
     *                                  HTML namespace
     */
    public void setBody(Element element) {
        if (element == null) {
            Element current = getBody();
            if (current != null && current.getParentNode() != null) {
                current.getParentNode().removeChild(current);
            }
            return;
        }

        Element html = getDocumentElement();
        if (html == null || !Common.isHtmlNS(html, Common.ELEMENT_HTML_ID)) {
            throw new IllegalStateException("The document element must be an 'html' element in the HTML namespace");
        }
        if (!Common.isHtmlNS(element, Common.ELEMENT_BODY_ID)
                && !Common.isHtmlNS(element, Common.ELEMENT_FRAMESET_ID)) {
            throw new IllegalArgumentException("Body must be a 'body' or 'frameset' element in the HTML namespace");
        }

        Element e = getBody();
        if (e != null && e.parentNode != null) {
            e.parentNode.replaceChild(element, e);
        } else {
            html.appendChild(element);
        }
    }

    @Override
    public String getTextContent() {
        return null;
    }

    @Override
    public void setTextContent(String text) {
    }

    /**
     * Return the {@link String} "#document".
     */
    @Override
    public String getNodeName() {
        return "#document";
    }

	@Override
	public Node cloneNode(boolean deep) {
        Document cloned = new Document();
        cloned.scriptingFlag = scriptingFlag;
        if (!deep) {
            return cloned;
        }
        for (Node child : childNodes) {
            Node clonedChild = child.cloneNode(true);
            clonedChild.parentNode = cloned;
            insertChild(cloned.childNodes, cloned.childNodes.size(), clonedChild);
        }
        return cloned;
	}

    @Override
    public boolean isEqualNode(Node other) {
        if (this == other) {
            return true;
        }
        if (other instanceof Document otherDocument) {
            int count = getChildCount();
            if (count != otherDocument.getChildCount()) {
                return false;
            }
            for (var i = 0; i < count; i++) {
                if (!Node.nodesEquals(childNodes.get(i), otherDocument.childNodes.get(i))) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }
}
