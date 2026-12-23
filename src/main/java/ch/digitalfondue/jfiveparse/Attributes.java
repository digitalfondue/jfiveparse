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

public final class Attributes implements Iterable<AttributeNode> {

    // either an AttributeNode (single attribute, the common case) or an AttributeNode[]
    Object attributes;
    int count;
    // true when the owning element is in the HTML namespace: name based
    // operations are then ASCII case-insensitive, mirroring the NamedNodeMap
    // behaviour in browsers.
    boolean html;
    Element ownerElement;

    public Attributes() {
    }

    public Attributes(Collection<AttributeNode> attributes) {
        if (attributes == null) {
            return;
        }
        for (var a : attributes) {
            put(a);
        }
    }

    public boolean containsKey(String key) {
        return indexOfName(key) > -1;
    }

    public boolean containsKey(String namespace, String localName) {
        return indexOfNameNS(namespace, localName) > -1;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof Attributes a) || count != a.count) {
            return false;
        }

        // order of insertion is not important
        for (int i = 0; i < count; i++) {
            var attr = attributeAt(i);
            var aAttr = a.get(attr.getNamespace(), attr.getLocalName());
            if (aAttr == null || !Objects.equals(attr.getValue(), aAttr.getValue())) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int hashCode() {
        int result = 0;
        for (int i = 0; i < count; i++) {
            result = result + Objects.hashCode(attributeAt(i));
        }
        return result;
    }

    AttributeNode attributeAt(int index) {
        return attributes instanceof AttributeNode[] arr ? arr[index] : (AttributeNode) attributes;
    }

    void setOwnerElement(Element ownerElement) {
        // validate ownership
        checkOwner(this.ownerElement, ownerElement);
        for (int i = 0; i < count; i++) {
            var attr = attributeAt(i);
            checkOwner(attr.ownerElement, ownerElement);
        }
        this.ownerElement = ownerElement;
        for (int i = 0; i < count; i++) {
            attributeAt(i).ownerElement = ownerElement;
        }
    }

    private static void checkOwner(Element targetOwner, Element currentOwner) {
        if (targetOwner != null && targetOwner != currentOwner) {
            throw new IllegalStateException("The attribute is already an attribute of another element");
        }
    }

    private String nameKey(String key) {
        key = Common.nullToString(key);
        return html ? Common.convertToAsciiLowerCase(key) : key;
    }

    public Attributes copy() {
        Attributes a = new Attributes();
        a.html = html;
        if (attributes instanceof AttributeNode single) {
            a.attributes = new AttributeNode(single);
            a.count = 1;
        } else if (attributes instanceof AttributeNode[] arr) {
            var newArr = new AttributeNode[count];
            for (int i = 0; i < count; i++) {
                newArr[i] = new AttributeNode(arr[i]);
            }
            a.attributes = newArr;
            a.count = count;
        }
        return a;
    }

    // lowercase the attribute name only if we are in a html node and the namespace is not set
    // should cover all the cases (?)
    private String adjustedAttributeName(AttributeNode node) {
        return html && node.getNamespace() == null && !node.isNamespaceAware()
                ? Common.convertToAsciiLowerCase(node.getName())
                : node.getName();
    }

    private int indexOfName(String key) {
        key = nameKey(key);
        for (int i = 0; i < count; i++) {
            if (Objects.equals(adjustedAttributeName(attributeAt(i)), key)) {
                return i;
            }
        }
        return -1;
    }

    private int indexOfNameNS(String namespace, String localName) {
        namespace = AttributeNode.normalizeNamespace(namespace);
        localName = Common.nullToString(localName);
        for (int i = 0; i < count; i++) {
            if (attributeAt(i).matches(namespace, localName)) {
                return i;
            }
        }
        return -1;
    }

    public AttributeNode get(String key) {
        var idx = indexOfName(key);
        return idx < 0 ? null : attributeAt(idx);
    }

    public AttributeNode get(String namespace, String localName) {
        var idx = indexOfNameNS(namespace, localName);
        return idx < 0 ? null : attributeAt(idx);
    }

    AttributeNode set(AttributeNode attribute) {
        Objects.requireNonNull(attribute);
        return setParsed(attribute);
    }

    // internal entry point, without name validation
    AttributeNode setParsed(AttributeNode attribute) {
        checkOwner(attribute.ownerElement, ownerElement);
        int idx = indexOfNameNS(attribute.getNamespace(), attribute.getLocalName());
        if (idx < 0) {
            add(attribute);
            return null;
        }
        var old = attributeAt(idx);
        old.ownerElement = null;
        if (attributes instanceof AttributeNode[] arr) {
            arr[idx] = attribute;
        } else {
            attributes = attribute;
        }
        attribute.ownerElement = ownerElement;
        return old;
    }

    private static void validateName(String name) {
        if (name != null && !Common.isValidAttributeLocalName(name)) {
            throw new IllegalArgumentException("The attribute name '" + name + "' is not valid");
        }
    }

    public void put(AttributeNode attribute) {
        set(attribute);
    }

    // add without checking if the attribute name is already present
    void add(AttributeNode attributeNode) {
        checkOwner(attributeNode.ownerElement, ownerElement);
        attributeNode.ownerElement = ownerElement;
        if (attributes == null) {
            attributes = attributeNode;
            count = 1;
        } else if (attributes instanceof AttributeNode single) {
            attributes = new AttributeNode[] { single, attributeNode };
            count = 2;
        } else {
            var arr = (AttributeNode[]) attributes;
            if (count == arr.length) {
                arr = Arrays.copyOf(arr, arr.length + 3);
                attributes = arr;
            }
            arr[count] = attributeNode;
            count++;
        }
    }

    public void put(String key, String value) {
        validateName(Common.nullToString(key));
        key = nameKey(key);
        value = Common.nullToString(value);
        var existing = get(key);
        if (existing != null) {
            existing.setValue(value);
        } else {
            add(new AttributeNode(key, key, value, Tokenizer.ATTRIBUTE_VALUE_DOUBLE_QUOTED_STATE));
        }
    }

    public void put(String namespace, String name, String value) {
        var attribute = new AttributeNode(name, value, namespace);
        var existing = get(attribute.getNamespace(), attribute.getLocalName());
        if (existing != null) {
            existing.setValue(attribute.getValue());
        } else {
            add(attribute);
        }
    }

    public void remove(String key) {
        removeAtIndex(indexOfName(key));
    }

    /**
     * Remove the attribute with the given namespace and local name. An empty
     * namespace is treated as null.
     */
    public void remove(String namespace, String localName) {
        removeAtIndex(indexOfNameNS(namespace, localName));
    }

    private void removeAtIndex(int index) {
        if (index < 0) {
            return;
        }
        if (attributes instanceof AttributeNode[] arr) {
            arr[index].ownerElement = null;
            // identify how many we need to shift left:
            int amountToShiftLeft = count - index - 1;
            // shift left
            System.arraycopy(arr, index + 1, arr, index, amountToShiftLeft);
            // set to null last element
            arr[--count] = null;
            // collapse back to a single attribute when possible
            if (count == 1) {
                attributes = arr[0];
            }
        } else {
            ((AttributeNode) attributes).ownerElement = null;
            attributes = null;
            count = 0;
        }
    }

    public boolean isEmpty() {
        return attributes == null || count == 0;
    }

    @Override
    public Iterator<AttributeNode> iterator() {
        return new Iterator<>() {
            private int index;
            private boolean done;

            @Override
            public boolean hasNext() {
                return !done && index < count;
            }

            @Override
            public AttributeNode next() {
                if (done || index >= count) {
                    done = true;
                    throw new NoSuchElementException();
                }
                return attributeAt(index++);
            }
        };
    }

    public String getNamedItem(String name) {
        var attr = get(name);
        return attr != null ? attr.getValue() : null;
    }


    public String getNamedItemNS(String namespace, String localName) {
        var attr = get(namespace, localName);
        return attr != null ? attr.getValue() : null;
    }
}
