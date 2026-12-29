/**
 * Copyright © 2025 digitalfondue (info@digitalfondue.ch)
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
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;

abstract class BaseSelector<T, R extends BaseSelector<T, R>> {

    private static final Set<String> NO_ARG_PSEUDOS = Set.of("first-child", "last-child", "only-child", "empty",
            "root", "first-of-type", "last-of-type", "only-of-type");

    private final List<CSS.CssSelector> matchers = new ArrayList<>();
    private final Function<T, SelectableNode<T>> wrapper;
    private final Function<SelectableNode<T>, T> unwrapper;
    protected final Map<String, String> nameSpaceAlias;

    BaseSelector(Function<T, SelectableNode<T>> wrapper, Function<SelectableNode<T>, T> unwrapper, Map<String, String> nameSpaceAlias) {
        this.wrapper = wrapper;
        this.unwrapper = unwrapper;
        this.nameSpaceAlias = nameSpaceAlias;
    }

    public R element(String name) {
        return element(name, "*");
    }

    public R element(String name, String namespace) {
        requireName(name, "element name");
        var selector = "*".equals(name) ? CSS.universal(namespace) : CSS.tag(name, namespace);
        selector.namespace = Common.isEmpty(namespace) ? null : nameSpaceAlias.getOrDefault(namespace, namespace);
        return add(selector);
    }

    public R universal() {
        return element("*");
    }

    public R hasClass(String value) {
        return addAttr("class", CSS.ATTR_ACTION_ELEMENT, requireName(value, "class token"), CSS.IGNORE_CASE_QUIRKS);
    }

    public R hasClass(String value, String... others) {
        hasClass(value);
        if (others != null) {
            for (String n : others) {
                hasClass(n);
            }
        }
        return inst();
    }

    public R id(String value) {
        return addAttr("id", CSS.ATTR_ACTION_EQUALS, requireValue(value), CSS.IGNORE_CASE_QUIRKS);
    }

    public R attr(String name) {
        return addAttr(requireName(name, "attribute name"), CSS.ATTR_ACTION_EXISTS, null, CSS.IGNORE_CASE_UNKNOWN);
    }

    public R attrValEq(String name, String value) {
        return addAttr(requireName(name, "attribute name"), CSS.ATTR_ACTION_EQUALS, requireValue(value), CSS.IGNORE_CASE_UNKNOWN);
    }

    public R attrValInList(String name, String value) {
        return addAttr(requireName(name, "attribute name"), CSS.ATTR_ACTION_ELEMENT, requireValue(value), CSS.IGNORE_CASE_UNKNOWN);
    }

    public R attrValStartWith(String name, String value) {
        return addAttr(requireName(name, "attribute name"), CSS.ATTR_ACTION_START, requireValue(value), CSS.IGNORE_CASE_UNKNOWN);
    }

    public R attrValEndWith(String name, String value) {
        return addAttr(requireName(name, "attribute name"), CSS.ATTR_ACTION_END, requireValue(value), CSS.IGNORE_CASE_UNKNOWN);
    }

    public R attrValContains(String name, String value) {
        return addAttr(requireName(name, "attribute name"), CSS.ATTR_ACTION_ANY, requireValue(value), CSS.IGNORE_CASE_UNKNOWN);
    }

    public R withDescendant() {
        return addCombinator(CSS.CT_DESCENDANT, "withDescendant");
    }

    public R withChild() {
        return addCombinator(CSS.CT_CHILD, "withChild");
    }

    public R nextSibling() {
        return addCombinator(CSS.CT_ADJACENT, "nextSibling");
    }

    public R subsequentSibling() {
        return addCombinator(CSS.CT_SIBLING, "subsequentSibling");
    }

    public R isFirstChild() {
        return add(CSS.internal("first-child"));
    }

    public R isFirstElementChild() {
        return add(CSS.internal("first-element-child"));
    }

    public R isLastElementChild() {
        return add(CSS.internal("last-element-child"));
    }

    public R isLastChild() {
        return add(CSS.internal("last-child"));
    }

    private R addCombinator(int type, String name) {
        if (matchers.isEmpty()) {
            throw new IllegalStateException(name + "() requires preceding conditions");
        }
        return add(CSS.combinator(type));
    }

    private R add(CSS.CssSelector selector) {
        matchers.add(selector);
        return inst();
    }

    private R addAttr(String name, int action, String value, int ignoreCase) {
        return add(CSS.attribute(name, action, value, ignoreCase, null));
    }

    /**
     * Build a NodeMatcher.
     *
     * @return the matcher. Can throw {@link IllegalStateException} if no conditions have been defined.
     */
    public NodeMatcher<T> toMatcher() {
        if (matchers.isEmpty()) {
            throw new IllegalStateException("Can't build a matcher with no conditions");
        }
        var seq = new ArrayList<>(matchers);
        return new NodeMatcher<>((node, base) -> evalSeq(seq, seq.size() - 1, node, base));
    }

    @SuppressWarnings("unchecked")
    R inst() {
        return (R) this;
    }

    BiPredicate<SelectableNode<T>, SelectableNode<T>> parseSelectorInstance(String selector) {
        var parsed = CSS.parseSelector(selector, nameSpaceAlias.keySet());
        validateList(parsed, false);
        return (node, base) -> isElement(node) && evalOr(parsed, node, base);
    }

    private void validateList(List<List<CSS.CssSelector>> list, boolean insideHas) {
        for (var seq : list) {
            validateSeq(seq, insideHas);
        }
    }

    private void validateSeq(List<CSS.CssSelector> seq, boolean insideHas) {
        for (var part : seq) {
            int st = part.selectorType;
            if (st == CSS.CssSelector.TAG || st == CSS.CssSelector.UNIVERSAL) {
                String namespace = part.namespace == null ? "*" : part.namespace;
                part.namespace = Common.isEmpty(namespace) ? null : nameSpaceAlias.getOrDefault(namespace, namespace);
            } else if (st == CSS.CssSelector.COMBINATOR) {
                if (part.type == CSS.CT_PARENT) {
                    throw new ParserException("Combinator " + part.type + " (parent '<') is not supported");
                }
                if (part.type == CSS.CT_COLUMN_COMBINATOR) {
                    throw new ParserException("Combinator " + part.type + " (column '||') is not supported");
                }
                if (part.type < CSS.CT_CHILD || part.type > CSS.CT_DESCENDANT) {
                    throw new ParserException("Combinator " + part.type + " is not supported");
                }
            } else if (st == CSS.CssSelector.ATTRIBUTE) {
                if (part.type < CSS.ATTR_ACTION_EQUALS || part.type > CSS.ATTR_ACTION_ELEMENT) {
                    throw new ParserException("AttributeSelector is not supported");
                }
                if (part.namespace != null) {
                    part.namespace = nameSpaceAlias.getOrDefault(part.namespace, part.namespace);
                }
            } else if (st == CSS.CssSelector.PSEUDO) {
                String name = part.name;
                if (part.value != null && NO_ARG_PSEUDOS.contains(name)) {
                    throw new ParserException(":" + name + " does not accept an argument");
                }
                if ((("contains".equals(name) || "icontains".equals(name)) && part.value != null)
                        || "first-child".equals(name) || "last-child".equals(name)
                        || "empty".equals(name) || "only-child".equals(name)
                        || "first-of-type".equals(name) || "last-of-type".equals(name)
                        || "only-of-type".equals(name) || "root".equals(name)) {
                    continue;
                }
                if (("is".equals(name) || "where".equals(name) || "not".equals(name)) && part.subselectors != null) {
                    if ("not".equals(name)) {
                        validateList(part.subselectors, insideHas);
                    } else {
                        // :is() and :where() forgive invalid selectors in their lists.
                        for (int i = part.subselectors.size() - 1; i >= 0; i--) {
                            try {
                                validateSeq(part.subselectors.get(i), insideHas);
                            } catch (ParserException e) {
                                part.subselectors.remove(i);
                            }
                        }
                    }
                } else if ("has".equals(name) && part.subselectors != null) {
                    if (insideHas) {
                        throw new ParserException(":has() is not valid within :has()");
                    }
                    // Prefix relative selectors with the base node and their combinator.
                    for (int i = 0; i < part.subselectors.size(); i++) {
                        var selector = part.subselectors.get(i);
                        boolean hasCombinator = !selector.isEmpty() && CSS.isCombinator(selector.get(0));
                        int combinator = hasCombinator ? selector.get(0).type : CSS.CT_DESCENDANT;
                        if (combinator != CSS.CT_CHILD && combinator != CSS.CT_DESCENDANT
                                && combinator != CSS.CT_SIBLING && combinator != CSS.CT_ADJACENT) {
                            throw new ParserException("Combinator " + combinator + " is not supported in :has");
                        }
                        var relative = new ArrayList<CSS.CssSelector>(selector.size() + 2);
                        relative.add(CSS.internal("base"));
                        if (!hasCombinator) {
                            relative.add(CSS.combinator(combinator));
                        }
                        relative.addAll(selector);
                        validateSeq(relative, true);
                        part.subselectors.set(i, relative);
                    }
                } else if (part.value != null && ("nth-child".equals(name) || "nth-last-child".equals(name)
                        || "nth-of-type".equals(name) || "nth-last-of-type".equals(name))) {
                    part.nth = CSS.parseNthAB(part.value);
                } else {
                    throw new ParserException("PseudoSelector '" + name + "' is not supported");
                }
            } else if (st == CSS.CssSelector.PSEUDO_ELEMENT) {
                throw new ParserException("Pseudo-element '::" + part.name + "' is not supported");
            } else if (st != CSS.CssSelector.TAG && st != CSS.CssSelector.UNIVERSAL
                    && !(st == CSS.CssSelector.INTERNAL && "base".equals(part.name))) {
                throw new ParserException("Selector " + st + " is not supported");
            }
        }
    }

    private boolean evalOr(List<List<CSS.CssSelector>> list, SelectableNode<T> node, SelectableNode<T> base) {
        for (var seq : list) {
            if (isElement(node) && evalSeq(seq, seq.size() - 1, node, base)) {
                return true;
            }
        }
        return false;
    }

    private boolean evalSeq(List<CSS.CssSelector> list, int end, SelectableNode<T> node, SelectableNode<T> base) {
        int i = end;
        while (i >= 0) {
            var part = list.get(i);
            if (part.selectorType == CSS.CssSelector.COMBINATOR) {
                break;
            }
            if (!evalSingleSelector(part, node, base)) {
                return false;
            }
            i--;
        }
        if (i < 0) {
            return true;
        }
        int combinator = list.get(i).type;
        int left = i - 1;
        if (combinator == CSS.CT_DESCENDANT) {
            T parent = node.getParentNode();
            while (parent != null) {
                var wrappedParent = wrapper.apply(parent);
                if (isElement(wrappedParent) && evalSeq(list, left, wrappedParent, base)) {
                    return true;
                }
                parent = wrappedParent.getParentNode();
            }
            return false;
        }
        if (combinator == CSS.CT_CHILD) {
            T parent = node.getParentNode();
            if (parent == null) {
                return false;
            }
            var wrappedParent = wrapper.apply(parent);
            return isElement(wrappedParent) && evalSeq(list, left, wrappedParent, base);
        }
        if (combinator == CSS.CT_ADJACENT) {
            T sibling = node.getPreviousElementSibling();
            return sibling != null && evalSeq(list, left, wrapper.apply(sibling), base);
        }
        T sibling = node.getPreviousElementSibling();
        while (sibling != null) {
            var wrappedSibling = wrapper.apply(sibling);
            if (evalSeq(list, left, wrappedSibling, base)) {
                return true;
            }
            sibling = wrappedSibling.getPreviousElementSibling();
        }
        return false;
    }

    private boolean evalSingleSelector(CSS.CssSelector part, SelectableNode<T> node, SelectableNode<T> base) {
        int st = part.selectorType;
        if (st == CSS.CssSelector.TAG || st == CSS.CssSelector.UNIVERSAL) {
            return node instanceof SelectableElement<?> element
                    && (st == CSS.CssSelector.UNIVERSAL || Common.asciiEqualsIgnoreCase(part.name, element.getNodeName()))
                    && ("*".equals(part.namespace) || Objects.equals(part.namespace, element.getNamespaceURI()));
        }
        if (st == CSS.CssSelector.ATTRIBUTE) {
            return matchAttr(node, part.name, part.value, part.namespace, part.ignoreCase == CSS.IGNORE_CASE_TRUE,
                    part.type, part.ignoreCase != CSS.IGNORE_CASE_QUIRKS);
        }
        String name = part.name;
        if (st == CSS.CssSelector.INTERNAL) {
            if ("base".equals(name)) {
                return base.isSameNode(unwrapper.apply(node));
            }
            return matchChildEdge(node, name);
        }
        if ("contains".equals(name) || "icontains".equals(name)) {
            if (!(node instanceof SelectableElement<?> element)) {
                return false;
            }
            String text = element.getTextContent();
            boolean ignoreCase = name.charAt(0) == 'i';
            return text != null && asciiLowerCase(text, ignoreCase).contains(asciiLowerCase(part.value, ignoreCase));
        }
        if ("first-child".equals(name)) {
            return matchChildEdge(node, "first-element-child");
        }
        if ("last-child".equals(name)) {
            return matchChildEdge(node, "last-element-child");
        }
        if ("only-child".equals(name)) {
            return matchChildEdge(node, "first-element-child") && matchChildEdge(node, "last-element-child");
        }
        if ("empty".equals(name)) {
            return isEmpty(node);
        }
        if ("root".equals(name)) {
            T parent = node.getParentNode();
            return parent != null && isElement(node) && wrapper.apply(parent).getNodeType() == Node.DOCUMENT_NODE;
        }
        if ("first-of-type".equals(name)) {
            return matchNth(node, 1L, false, true);
        }
        if ("last-of-type".equals(name)) {
            return matchNth(node, 1L, true, true);
        }
        if ("only-of-type".equals(name)) {
            return matchNth(node, 1L, false, true) && matchNth(node, 1L, true, true);
        }
        if ("is".equals(name) || "where".equals(name) || "not".equals(name)) {
            return isElement(node) && evalOr(part.subselectors, node, base) == !"not".equals(name);
        }
        if ("has".equals(name)) {
            for (var relative : part.subselectors) {
                int combinator = relative.get(1).type;
                SelectableNode<T> root = node;
                if (combinator == CSS.CT_SIBLING || combinator == CSS.CT_ADJACENT) {
                    T parent = node.getParentNode();
                    if (parent == null) {
                        continue;
                    }
                    root = wrapper.apply(parent);
                }
                var matcher = new NodeMatcher<T>((n, b) -> isElement(n)
                        && evalSeq(relative, relative.size() - 1, n, b));
                if (root.getAllNodesMatchingAsStream(matcher, true, unwrapper.apply(node)).count() == 1) {
                    return true;
                }
            }
            return false;
        }
        // nth-child / nth-last-child / nth-of-type / nth-last-of-type
        return matchNth(node, part.nth, name.contains("-last-"), name.endsWith("-of-type"));
    }

    private boolean matchChildEdge(SelectableNode<T> node, String which) {
        T parent = node.getParentNode();
        if (parent == null) {
            return true;
        }
        var wrappedParent = wrapper.apply(parent);
        T target = "first-child".equals(which) ? wrappedParent.getFirstChild()
                : "last-child".equals(which) ? wrappedParent.getLastChild()
                : "first-element-child".equals(which) ? wrappedParent.getFirstElementChild()
                : wrappedParent.getLastElementChild();
        return node.isSameNode(target);
    }

    private boolean matchNth(SelectableNode<T> node, long ab, boolean reversed, boolean ofType) {
        T parent = node.getParentNode();
        if (parent == null) {
            return CSS.testNth(ab, 1);
        }
        var parentNode = wrapper.apply(parent);
        if (!parentNode.hasChildNodes()) {
            return false;
        }
        var children = parentNode.getChildNodes();
        int size = children.size();
        int elementIndex = 0;
        for (int i = 0; i < size; i++) {
            var child = children.get(reversed ? size - i - 1 : i);
            var wrappedChild = wrapper.apply(child);
            if (ofType ? isSameType(node, wrappedChild) : isElement(wrappedChild)) {
                elementIndex++;
                if (node.isSameNode(child)) {
                    return CSS.testNth(ab, elementIndex);
                }
            }
        }
        return false;
    }

    private boolean isEmpty(SelectableNode<T> node) {
        if (!node.hasChildNodes()) {
            return true;
        }
        for (var child : node.getChildNodes()) {
            var wrappedChild = wrapper.apply(child);
            int type = wrappedChild.getNodeType();
            // CDATA = type 4, entity references = type 5
            if (isElement(wrappedChild) || ((type == Node.TEXT_NODE || type == 4 || type == 5)
                    && Common.notEmpty(wrappedChild.getTextContent()))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isElement(SelectableNode<?> node) {
        return node.getNodeType() == Node.ELEMENT_NODE;
    }

    private static boolean isSameType(SelectableNode<?> a, SelectableNode<?> b) {
        return a.getNodeName().equals(b.getNodeName())
                && a instanceof SelectableElement<?> ae && b instanceof SelectableElement<?> be
                && Objects.equals(ae.getNamespaceURI(), be.getNamespaceURI());
    }

    private static String asciiLowerCase(String value, boolean ignoreCase) {
        return ignoreCase && value != null ? Common.convertToAsciiLowerCase(value) : value;
    }

    private static boolean matchAttr(SelectableNode<?> node, String name, String rawValue, String namespace,
            boolean ignoreCase, int action, boolean allowFallback) {
        if (!(node instanceof SelectableElement<?> element)) {
            return false;
        }
        boolean isHtml = Node.NAMESPACE_HTML.equals(element.getNamespaceURI());
        String lowerName = Common.convertToAsciiLowerCase(name);
        String localName = isHtml ? lowerName : name;
        String valueToMatch = asciiLowerCase(rawValue, ignoreCase);
        boolean fallback = allowFallback && !isHtml;
        if ("*".equals(namespace)) {
            for (var attr : element.getAttributes()) {
                String attrName = attr.getLocalName();
                if (Objects.equals(localName, attrName)
                        || (fallback && Objects.equals(lowerName, Common.convertToAsciiLowerCase(attrName)))) {
                    String attrValue = attr.getValue();
                    if (attrValue != null && attrValueMatch(action, attrValue, valueToMatch, ignoreCase)) {
                        return true;
                    }
                }
            }
            return false;
        }
        String attrValue = element.getAttributeNS(namespace, localName);
        if (attrValue == null && fallback) {
            for (var attr : element.getAttributes()) {
                String attrName = attr.getLocalName();
                if (Objects.equals(lowerName, Common.convertToAsciiLowerCase(attrName))) {
                    attrValue = element.getAttributeNS(namespace, attrName);
                    if (attrValue != null) {
                        break;
                    }
                }
            }
        }
        return attrValue != null && attrValueMatch(action, attrValue, valueToMatch, ignoreCase);
    }

    private static String requireName(String name, String argument) {
        Objects.requireNonNull(name, argument + " must not be null");
        if (name.isEmpty()) {
            throw new IllegalArgumentException(argument + " must not be empty");
        }
        for (int i = 0; i < name.length(); i++) {
            if (Common.isTabLfFfCrOrSpace(name.charAt(i))) {
                throw new IllegalArgumentException(argument + " must not contain ASCII whitespace, got: '" + name + "'");
            }
        }
        return name;
    }

    private static String requireValue(String value) {
        return Objects.requireNonNull(value, "attribute value must not be null");
    }

    private static boolean attrValueMatch(int action, String attrValue, String valueToMatch, boolean ignoreCase) {
        if (action == CSS.ATTR_ACTION_EXISTS) {
            return true;
        }
        var value = asciiLowerCase(attrValue, ignoreCase);
        if (action == CSS.ATTR_ACTION_EQUALS) {
            return value.equals(valueToMatch);
        }
        if (action == CSS.ATTR_ACTION_NOT) {
            return !value.equals(valueToMatch);
        }
        if (action == CSS.ATTR_ACTION_HYPHEN) {
            return value.equals(valueToMatch) || value.startsWith(valueToMatch + "-");
        }
        // an empty value never match, by spec https://www.w3.org/TR/selectors-4/#attribute-representation
        // for start / end / contains(any)
        if (Common.isEmpty(value) || Common.isEmpty(valueToMatch)) {
            return false;
        }
        if (action == CSS.ATTR_ACTION_START) {
            return value.startsWith(valueToMatch);
        }
        if (action == CSS.ATTR_ACTION_END) {
            return value.endsWith(valueToMatch);
        }
        if (action == CSS.ATTR_ACTION_ANY) {
            return value.contains(valueToMatch);
        }
        if (action == CSS.ATTR_ACTION_ELEMENT) {
            var it = new DOMTokenList.ValuesIterator(value);
            while (it.hasNext()) {
                if (valueToMatch.equals(it.next())) {
                    return true;
                }
            }
        }
        return false;
    }
}
