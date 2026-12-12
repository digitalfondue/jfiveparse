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

    public AttributeNode(String name, String value) {
        this.name = Common.nullToString(name);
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
        this(qualifiedName, value);
        namespace = normalizeNamespace(namespace);
        misc().namespace = namespace;
        misc().hasNamespace = true;
        misc().namespaceAware  = true;
        var separator = name.indexOf(':');
        if (separator > 0) {
            if (namespace == null) {
                throw new IllegalArgumentException("A prefix is not allowed when the namespace is null: " + qualifiedName);
            }
            misc().prefix = name.substring(0, separator);
            misc().localName = name.substring(separator + 1);
        }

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

    String getOriginalName() {
        if (misc != null && misc.originalName != null) {
            return misc.originalName;
        }
        return name;
    }

    int getAttributeQuoteType() {
        return misc == null ? Tokenizer.ATTRIBUTE_VALUE_DOUBLE_QUOTED_STATE : misc.attributeQuoteType;
    }

    void setNameAndLocalName(String name) {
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
