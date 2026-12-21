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
import java.util.Objects;

final class TreeConstructorActiveFormattingElements {

    final ArrayList<Element> activeFormattingElements = new ArrayList<>();
    private final TreeConstructor treeConstructor;
    Element bookmark;

    private static final Element BOOKMARK = new Element(" /BOOKMARK/ ", 0, " /BOOKMARK/ ", Node.NAMESPACE_HTML, Node.NAMESPACE_HTML_ID, null);
    private static final Element MARKER_ELEMENT = new Element(" /BOOKMARK/ ", 0, " /MARKER/ ", Node.NAMESPACE_HTML, Node.NAMESPACE_HTML_ID, null);

    //
    TreeConstructorActiveFormattingElements(TreeConstructor treeConstructor) {
        this.treeConstructor = treeConstructor;
    }



    void insertMarker() {
        activeFormattingElements.add(MARKER_ELEMENT);
    }

    void insertBookmark(Element formattingElement) {
        activeFormattingElements.add(activeFormattingElements.lastIndexOf(formattingElement), BOOKMARK);
        this.bookmark = BOOKMARK;
    }

    void removeBookmark() {
        activeFormattingElements.remove(bookmark);
        this.bookmark = null;
    }

    void moveBookmarkAfter(Element newNode) {
        activeFormattingElements.remove(bookmark);
        activeFormattingElements.add(activeFormattingElements.lastIndexOf(newNode) + 1, bookmark);
    }

    void push(Element element) {

        int lastMarkerPositionOrStart = 0;
        for (int i = activeFormattingElements.size() - 1; i >= 0; i--) {
            if (MARKER_ELEMENT == activeFormattingElements.get(i)) {
                lastMarkerPositionOrStart = i;
                break;
            }
        }

        int sameElementCount = 0;
        final int size = activeFormattingElements.size();
        int sameElementPosition = -1;

        String elementName = element.nodeName;
        String elementNS = element.namespaceURI;
        Attributes elementAttrs = element.hasAttributes() ? element.getAttributes() : null;

        // TODO: not optimal at all :D

        for (int i = lastMarkerPositionOrStart; i < size; i++) {
            Element current = activeFormattingElements.get(i);
            if (!(MARKER_ELEMENT == current) && //
                    elementName.equals(current.nodeName) && //
                    elementNS.equals(current.namespaceURI) && //
                    Objects.equals(elementAttrs, current.hasAttributes() ? current.getAttributes() : null)) {
                sameElementCount++;
                if (sameElementPosition == -1) {
                    sameElementPosition = i;
                }
            }
        }

        if (sameElementCount >= 3) {
            activeFormattingElements.remove(sameElementPosition);
        }

        activeFormattingElements.add(element);
    }

    // TODO: not optimal at all :D
    void reconstruct() {

        // 1
        if (activeFormattingElements.isEmpty()) {
            return;
        }

        // 2
        final int lastIndex = activeFormattingElements.size() - 1;
        Element last = activeFormattingElements.get(lastIndex);
        final boolean lastIsMarker = MARKER_ELEMENT == last;
        if (lastIsMarker || (treeConstructor.openElementsIndexOf(last) != -1)) {
            return;
        }

        reconstructionPhase(lastIndex, last);
    }

    private void reconstructionPhase(final int lastIndex, Element last) {
        // 3
        Element entry = last;
        int entryIndex = lastIndex;

        while (true) {
            // 4 rewind
            // If there are no entries before entry in the list of active
            // formatting elements, then jump to the step labeled create.
            if (entryIndex <= 0) {
                break;
            }

            // 5
            // Let entry be the entry one earlier than entry in the list of
            // active formatting elements.
            entryIndex--;
            entry = activeFormattingElements.get(entryIndex);

            final boolean entryIsMarker = MARKER_ELEMENT == entry;

            // 6
            // If entry is neither a marker nor an element that is also in the
            // stack of open elements, go to the step labeled rewind.
            if (!entryIsMarker && treeConstructor.openElementsIndexOf(entry) == -1) {
                continue;
            }

            // 7
            // Advance: Let entry be the element one later than entry in the
            // list of active formatting elements.
            entryIndex++;
            entry = activeFormattingElements.get(entryIndex);
            break;

        }

        while (true) {

            // 8
            // Create: Insert an HTML element for the token for which the
            // element entry was created, to obtain new element.
            Element newElement = treeConstructor.insertElementToken(
                    entry.nodeName,
                    entry.nodeNameID,
                    entry.namespaceURI,
                    entry.namespaceID,
                    entry.hasAttributes() ? entry.getAttributes().copy() : null);

            // 9
            // Replace the entry for entry in the list with an entry for new
            // element.
            activeFormattingElements.set(entryIndex, newElement);

            // 10
            // If the entry for new element in the list of active formatting
            // elements is not the last entry in the list, return to the step
            // labeled advance.
            if (lastIndex != entryIndex) {
                // 7
                entryIndex++;
                entry = activeFormattingElements.get(entryIndex);
                continue;
            }
            break;
        }
    }

    void clearUpToLastMarker() {
        while (!activeFormattingElements.isEmpty()) {
            Element e = activeFormattingElements.remove(activeFormattingElements.size() - 1);
            if (MARKER_ELEMENT == e) {
                break;
            }
        }
    }

    Element getElementAtIndex(int idx) {
        return activeFormattingElements.get(idx);
    }

    // we know we pass non zero tagNameID
    int getBetweenLastElementAndMarkerIndex(int tagNameID) {
        for (int i = activeFormattingElements.size() - 1; i >= 0; i--) {
            Element e = activeFormattingElements.get(i);
            if (MARKER_ELEMENT == e) {
                return -1;
            } else if (tagNameID == e.nodeNameID) {
                return i;
            }
        }
        return -1;
    }

    int getBetweenLastElementAndMarkerIndexElementANamespaceHtml() {
        for (int i = activeFormattingElements.size() - 1; i >= 0; i--) {
            Element e = activeFormattingElements.get(i);
            if (MARKER_ELEMENT == e) {
                return -1;
            } else if (Common.isHtmlNS(e, Common.ELEMENT_A_ID)) {
                return i;
            }
        }
        return -1;
    }

    int indexOf(Element e) {
        return activeFormattingElements.lastIndexOf(e);
    }

    void remove(Element e) {
        int idx = activeFormattingElements.lastIndexOf(e);
        if (idx != -1) {
            activeFormattingElements.remove(idx);
        }
    }

    void replace(Element node, Element elem) {
        activeFormattingElements.set(activeFormattingElements.lastIndexOf(node), elem);
    }

}
