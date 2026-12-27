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

import java.util.Objects;

public final class AttributeNode implements SelectableElement.SelectableAttribute {

    // qualified name: "xlink:href"
    String name;
    private String value;
    Element ownerElement;

    // optional fields, only allocated for namespaced/foreign, case-preserved or
    // non-double-quoted attributes
    private Misc misc;

    private static final class Misc {
        // null means: same as name
        String localName;
        // null means: no original case to preserve
        String originalName;
        String prefix;
        boolean hasNamespace;
        boolean namespaceAware;
        String namespace;
        // when misc is null the attribute is implicitly double quoted
        int attributeQuoteType = Tokenizer.ATTRIBUTE_VALUE_DOUBLE_QUOTED_STATE;
    }

    /**
     * @param name of the attribute, will be lowercased
     * @param value of the attribute
     */
    public AttributeNode(String name, String value) {
        name = Common.nullToString(name);
        if (!Common.isValidAttributeLocalName(name)) {
            throw new IllegalArgumentException("The attribute name '" + name + "' is not valid");
        }
        this.name = Common.convertToAsciiLowerCase(name);
        this.value = Common.nullToString(value);
    }

    AttributeNode(String name, String originalName, String value, int attributeQuoteType) {
        this.name = name;
        this.value = value;
        boolean preserveOriginalName = !Objects.equals(name, originalName);
        if (preserveOriginalName || attributeQuoteType != Tokenizer.ATTRIBUTE_VALUE_DOUBLE_QUOTED_STATE) {
            var e = misc();
            if (preserveOriginalName) {
                e.originalName = originalName;
            }
            e.attributeQuoteType = attributeQuoteType;
        }
    }

    AttributeNode(AttributeNode a) {
        this.name = a.name;
        this.value = a.value;
        if (a.misc != null) {
            var e = new Misc();
            e.localName = a.misc.localName;
            e.originalName = a.misc.originalName;
            e.prefix = a.misc.prefix;
            e.namespaceAware = a.misc.namespaceAware;
            e.hasNamespace = a.misc.hasNamespace;
            e.namespace = a.misc.namespace;
            e.attributeQuoteType = a.misc.attributeQuoteType;
            this.misc = e;
        }
    }

    public AttributeNode(String qualifiedName, String value, String namespace) {
        // https://dom.spec.whatwg.org/#validate-and-extract
        qualifiedName = Common.nullToString(qualifiedName);
        namespace = normalizeNamespace(namespace);
        String prefix = null;
        String localName = qualifiedName;
        var separator = qualifiedName.indexOf(':');
        if (separator >= 0) {
            prefix = qualifiedName.substring(0, separator);
            localName = qualifiedName.substring(separator + 1);
            if (!Common.isValidNamespacePrefix(prefix)) {
                throw new IllegalArgumentException("The namespace prefix '" + prefix + "' of the qualified name '" + qualifiedName + "' is not valid");
            }
        }
        if (!Common.isValidAttributeLocalName(localName)) {
            throw new IllegalArgumentException("The attribute local name '" + localName + "' of the qualified name '" + qualifiedName + "' is not valid");
        }
        if (prefix != null) {
            if (namespace == null) {
                throw new IllegalArgumentException("A prefix is not allowed when the namespace is null: " + qualifiedName);
            }
            if ("xml".equals(prefix) && !Node.NAMESPACE_XML.equals(namespace)) {
                throw new IllegalArgumentException("The 'xml' prefix is only allowed with the XML namespace: " + qualifiedName);
            }
        }
        if (Node.NAMESPACE_XMLNS.equals(namespace)) {
            if (!"xmlns".equals(qualifiedName) && !"xmlns".equals(prefix)) {
                throw invalidNamespaceException(qualifiedName, namespace);
            }
        } else if ("xmlns".equals(qualifiedName) || "xmlns".equals(prefix)) {
            throw invalidNamespaceException(qualifiedName, namespace);
        }
        this.name = qualifiedName;
        this.value = Common.nullToString(value);
        var e = misc();
        e.namespace = namespace;
        e.hasNamespace = true;
        e.namespaceAware = true;
        if (prefix != null) {
            e.prefix = prefix;
            e.localName = localName;
        }
    }

    private static IllegalArgumentException invalidNamespaceException(String qualifiedName, String namespace) {
        return new IllegalArgumentException("The namespace URI provided ('" + (namespace == null ? "" : namespace)
                + "') is not valid for the qualified name provided ('" + qualifiedName + "').");
    }

    private Misc misc() {
        if (misc == null) {
            misc = new Misc();
        }
        return misc;
    }

    static String normalizeNamespace(String namespace) {
        return Common.notEmpty(namespace) ? namespace : null;
    }

    boolean matches(String namespace, String localName) {
        return Objects.equals(getNamespace(), namespace) && Objects.equals(getLocalName(), localName);
    }

    @Override
    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = Common.nullToString(value);
        if (misc != null) {
            misc.attributeQuoteType = Tokenizer.ATTRIBUTE_VALUE_DOUBLE_QUOTED_STATE;
        }
    }

    public String getNamespace() {
        return misc == null ? null : misc.namespace;
    }

    boolean isNamespaceAware() {
        return misc != null && misc.namespaceAware;
    }

    public String getPrefix() {
        return misc == null ? null : misc.prefix;
    }

    public String getName() {
        return name;
    }

    /**
     * Return the {@link Element} this attribute is attached to, or null.
     */
    public Element getOwnerElement() {
        return ownerElement;
    }

    @Override
    public String getLocalName() {
        if (misc != null && misc.localName != null) {
            return misc.localName;
        }
        return name;
    }


    // return null if no original name has been preserved
    String getOriginalName() {
        return misc != null ? misc.originalName : null;
    }

    int getAttributeQuoteType() {
        return misc == null ? Tokenizer.ATTRIBUTE_VALUE_DOUBLE_QUOTED_STATE : misc.attributeQuoteType;
    }

    // called only when adjusting, we preserve the original name by saving it in the misc object
    void setNameAndLocalName(String name) {
        if (misc == null || misc.originalName == null) {
            misc().originalName = this.name;
        }
        this.name = name;
        if (misc != null) {
            misc.localName = null;
        }
    }

    void setForeignAttributes(String prefix, String localName, String namespace) {
        var e = misc();
        e.prefix = prefix;
        e.localName = localName;
        e.namespace = namespace;
        e.hasNamespace = true;
        e.namespaceAware = true;
    }

    @Override
    public int hashCode() {
        return Objects.hash(getNamespace(), getLocalName(), value);
    }

    @Override
    public boolean equals(Object obj) {
        return this == obj || (obj instanceof AttributeNode other &&
                Objects.equals(getNamespace(), other.getNamespace()) && //
                Objects.equals(getLocalName(), other.getLocalName()) && //
                Objects.equals(value, other.value)
        );
    }
}
