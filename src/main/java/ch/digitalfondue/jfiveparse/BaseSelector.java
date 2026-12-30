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
import java.util.function.*;

abstract class BaseSelector<T, R extends BaseSelector<T, R>> {


    private List<BiPredicate<SelectableNode<T>, SelectableNode<T>>> matchers = new ArrayList<>();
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
        return element(requireName(name, "element name"), namespace, "*".equals(name));
    }

    private R element(String name, String namespace, boolean anyName) {
        String namespaceToMatch = Common.isEmpty(namespace)
                ? null
                : nameSpaceAlias.getOrDefault(namespace, namespace);
        boolean anyNamespace = "*".equals(namespaceToMatch);
        var toLowerCasedName = Common.convertToAsciiLowerCase(name);
        matchers.add((node, base) -> node instanceof SelectableElement<?> ce &&
                (anyName || toLowerCasedName.equals(Common.convertToAsciiLowerCase(ce.getNodeName())))
                && (anyNamespace || Objects.equals(namespaceToMatch, ce.getNamespaceURI())));
        return inst();
    }

    public R hasClass(String value) {
        return attrMatch("class", requireName(value, "class token"), null, false, CSS.ATTR_ACTION_ELEMENT, false);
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
        return attrMatch("id", requireValue(value), null, false, CSS.ATTR_ACTION_EQUALS, false);
    }

    public R attr(String name) {
        return attr(requireName(name, "attribute name"), null);
    }

    private R attr(String name, String namespace) {
        return attrMatch(name, null, namespace, false, CSS.ATTR_ACTION_EXISTS);
    }

    private R attrMatch(String name, String value, String namespace, boolean ignoreCase, int action) {
        return attrMatch(name, value, namespace, ignoreCase, action, true);
    }

    private R attrMatch(String name, String value, String namespace, boolean ignoreCase, int action,
            boolean allowForeignNameCaseFallback) {
        var valueToMatch = asciiLowerCase(value, ignoreCase);
        var lowerCasedName = Common.convertToAsciiLowerCase(name);
        var resolvedNamespace = namespace == null ? null : nameSpaceAlias.getOrDefault(namespace, namespace);
        matchers.add((node, base) -> {
            if (!(node instanceof SelectableElement<?> elem)) {
                return false;
            }
            // TODO: check if we can simplify the logic...
            var isHtml = Node.NAMESPACE_HTML.equals(elem.getNamespaceURI());
            var localName = isHtml ? lowerCasedName : name;
            if ("*".equals(resolvedNamespace)) {
                for (var attr : elem.getAttributes()) {
                    if (Objects.equals(localName, attr.getLocalName()) || (allowForeignNameCaseFallback && !isHtml && Objects.equals(lowerCasedName, Common.convertToAsciiLowerCase(attr.getLocalName())))) {
                        String attrValue = attr.getValue();
                        if (attrValue != null && attrValueMatch(action, attrValue, valueToMatch, ignoreCase)) {
                            return true;
                        }
                    }
                }
                return false;
            }
            var attrValue = elem.getAttributeNS(resolvedNamespace, localName);
            if (attrValue == null && !isHtml && allowForeignNameCaseFallback) {
                for (var attr : elem.getAttributes()) {
                    if (!Objects.equals(lowerCasedName, Common.convertToAsciiLowerCase(attr.getLocalName()))) {
                        continue;
                    }
                    attrValue = elem.getAttributeNS(resolvedNamespace, attr.getLocalName());
                    if (attrValue != null) {
                        break;
                    }
                }
            }
            return attrValue != null && attrValueMatch(action, attrValue, valueToMatch, ignoreCase);
        });
        return inst();
    }

    public R attrValEq(String name, String value) {
        return attrMatch(requireName(name, "attribute name"), requireValue(value), null, false, CSS.ATTR_ACTION_EQUALS);
    }

    public R attrValInList(String name, String value) {
        return attrMatch(requireName(name, "attribute name"), requireValue(value), null, false, CSS.ATTR_ACTION_ELEMENT);
    }

    public R attrValStartWith(String name, String value) {
        return attrMatch(requireName(name, "attribute name"), requireValue(value), null, false, CSS.ATTR_ACTION_START);
    }

    public R attrValEndWith(String name, String value) {
        return attrMatch(requireName(name, "attribute name"), requireValue(value), null, false, CSS.ATTR_ACTION_END);
    }

    public R attrValContains(String name, String value) {
        return attrMatch(requireName(name, "attribute name"), requireValue(value), null, false, CSS.ATTR_ACTION_ANY);
    }

    public R withDescendant() {
        if (matchers.isEmpty()) {
            throw new IllegalStateException("withDescendant() requires preceding conditions");
        }
        var ancestorMatcher = collectMatchers();
        matchers.add((node, base) -> {
            while (node.getParentNode() != null) {
                node = wrapper.apply(node.getParentNode());
                if (isElement(node) && ancestorMatcher.test(node, base)) {
                    return true;
                }
            }
            return false;
        });
        return inst();
    }

    public R withChild() {
        if (matchers.isEmpty()) {
            throw new IllegalStateException("withChild() requires preceding conditions");
        }
        var rules = collectMatchers();
        matchers.add((node, base) ->
                node.getParentNode() != null
                        && isElement(wrapper.apply(node.getParentNode()))
                        && rules.test(wrapper.apply(node.getParentNode()), base));
        return inst();
    }

    public R nextSibling() {
        if (matchers.isEmpty()) {
            throw new IllegalStateException("nextSibling() requires preceding conditions");
        }
        var rules = collectMatchers();
        matchers.add((node, base) -> {
            var previousElementSibling = wrapper.apply(node.getPreviousElementSibling());
            return previousElementSibling != null && rules.test(previousElementSibling, base);
        });
        return inst();
    }

    private BiPredicate<SelectableNode<T>, SelectableNode<T>> collectMatchers() {
        var matcherToHandle = matchers;
        matchers = new ArrayList<>();
        return andMatchers(matcherToHandle);
    }

    BiPredicate<SelectableNode<T>, SelectableNode<T>> parseSelectorInstance(String selector) {
        var res = CSS.parseSelector(selector).stream().map(l -> toBaseNodeMatcher(l, this::newInst)).toList();
        return andMatchers(List.of(BaseSelector::isElement, res.size() == 1 ? res.get(0) : orMatchers(res)));
    }

    private BiPredicate<SelectableNode<T>, SelectableNode<T>> internalToMatcher() {
        return matchers.size() == 1 ? matchers.get(0) : andMatchers(new ArrayList<>(matchers));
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
        return new NodeMatcher<>(internalToMatcher());
    }

    R inst() {
        return (R) this;
    }

    abstract R newInst();

    public R universal() {
        return element("*");
    }

    public R isFirstChild() {
        matchers.add(this::isFirstChild);
        return inst();
    }

    public R isFirstElementChild() {
        matchers.add(this::isFirstElementChild);
        return inst();
    }

    public R isLastElementChild() {
        matchers.add(this::isLastElementChild);
        return inst();
    }

    public R isLastChild() {
        matchers.add(this::isLastChild);
        return inst();
    }

    public R subsequentSibling() {
        if (matchers.isEmpty()) {
            throw new IllegalStateException("subsequentSibling() requires preceding conditions");
        }
        var rules = collectMatchers();
        matchers.add((node, base) -> {
            var previousElementSibling = wrapper.apply(node.getPreviousElementSibling());
            while(previousElementSibling != null) {
                if (rules.test(previousElementSibling, base)) {
                    return true;
                }
                previousElementSibling = wrapper.apply(previousElementSibling.getPreviousElementSibling());
            }
            return false;
        });
        return inst();
    }

    BiPredicate<SelectableNode<T>, SelectableNode<T>> toBaseNodeMatcher(List<CSS.CssSelector> selector, Supplier<BaseSelector<T, R>> stateSupplier) {
        var res = stateSupplier.get();
        for (var part : selector) {
            if (part.selectorType == CSS.CssSelector.COMBINATOR) {
                switch (part.type) {
                    case CSS.CT_CHILD -> res.withChild();
                    case CSS.CT_SIBLING -> res.subsequentSibling();
                    case CSS.CT_ADJACENT -> res.nextSibling();
                    case CSS.CT_DESCENDANT -> res.withDescendant();
                    default -> throw new ParserException("Combinator " + part.selectorType + " is not supported");
                }
            } else if (part.selectorType == CSS.CssSelector.TAG) {
                if (part.namespace == null || "*".equals(part.namespace)) {
                    res.element(part.name, "*", false);
                } else {
                    res.element(part.name, part.namespace, false);
                }
            } else if (part.selectorType == CSS.CssSelector.ATTRIBUTE) {
                if (part.type == CSS.ATTR_ACTION_EXISTS) {
                    res.attr(part.name, part.namespace);
                } else if (part.type >= CSS.ATTR_ACTION_EQUALS && part.type <= CSS.ATTR_ACTION_ELEMENT) {
                    // IGNORE_CASE_QUIRKS marks the special attribute selectors emitted for .class / #id:
                    res.attrMatch(part.name, part.value, part.namespace, part.ignoreCase == CSS.IGNORE_CASE_TRUE, part.type,
                            part.ignoreCase != CSS.IGNORE_CASE_QUIRKS);
                } else {
                    throw new ParserException("AttributeSelector is not supported");
                }
            } else if (part.selectorType == CSS.CssSelector.INTERNAL && "base".equals(part.name)) {
                res.matchers.add((node, base) -> base.isSameNode(unwrapper.apply(node)));
            } else if (part.selectorType == CSS.CssSelector.PSEUDO) {
                String name = part.name;
                boolean caseSensitive;
                if (((caseSensitive = "contains".equals(name)) || "icontains".equals(name)) && part.value != null) {
                    var valueToMatch = caseSensitive ? part.value : Common.convertToAsciiLowerCase(part.value);
                    res.matchers.add((node, base) -> {
                        if (!(node instanceof SelectableElement<?> e)) {
                            return false;
                        }
                        var textContent = e.getTextContent();
                        return textContent != null && (caseSensitive ? textContent : Common.convertToAsciiLowerCase(textContent)).contains(valueToMatch);
                    });
                } else if ("first-child".equals(name)) {
                    res.matchers.add(this::isFirstElementChild);
                } else if ("last-child".equals(name)) {
                    res.matchers.add(this::isLastElementChild);
                } else if ("empty".equals(name)) {
                    res.matchers.add(this::isEmpty);
                } else if ("only-child".equals(name)) {
                    res.matchers.add(andMatchers(List.of(this::isFirstElementChild, this::isLastElementChild)));
                } else if ("first-of-type".equals(name)) {
                    res.matchers.add(res.ofTypeMatcher(false));
                } else if ("last-of-type".equals(name)) {
                    res.matchers.add(res.ofTypeMatcher(true));
                } else if ("only-of-type".equals(name)) {
                    res.matchers.add(andMatchers(List.of(res.ofTypeMatcher(false), res.ofTypeMatcher(true))));
                } else if ("root".equals(name)) {
                    res.matchers.add(this::isRoot);
                } else if (("is".equals(name) || "where".equals(name) || "not".equals(name)) && part.subselectors != null) {
                    var isMatchers = orMatchers(part.subselectors.stream().map((l) -> toBaseNodeMatcher(l, stateSupplier)).toList());
                    var baseRule = res.collectMatchers();
                    var mustMatch = !"not".equals(name);
                    res.matchers.add((node, base) ->
                            isElement(node) && baseRule.test(node, base) && isMatchers.test(node, base) == mustMatch
                    );
                } else if ("has".equals(name) && part.subselectors != null) {
                    // see https://developer.mozilla.org/en-US/docs/Web/CSS/CSS_selectors/Selector_structure#relative_selector
                    var hasMatchers = orMatchers(part.subselectors.stream().map(s -> {
                        var r = new ArrayList<CSS.CssSelector>(s.size() + 2);
                        r.add(CSS.internal("base"));
                        int comb = !s.isEmpty() && CSS.isCombinator(s.get(0)) ? s.get(0).type : -1;
                        if (comb == -1) {
                            comb = CSS.CT_DESCENDANT;
                            r.add(CSS.combinator(comb));
                        }
                        r.addAll(s);
                        var nm = toBaseNodeMatcher(r, stateSupplier);
                        return switch (comb) {
                            case CSS.CT_CHILD, CSS.CT_DESCENDANT -> (BiPredicate<SelectableNode<T>, SelectableNode<T>>) (node, base) -> node.getAllNodesMatchingAsStream(new NodeMatcher<>(nm), true, unwrapper.apply(base)).count() == 1;
                            case CSS.CT_SIBLING, CSS.CT_ADJACENT -> (BiPredicate<SelectableNode<T>, SelectableNode<T>>) (node, base) -> {
                                var parent = node.getParentNode();
                                if (parent == null) {
                                    return false;
                                }
                                return wrapper.apply(parent).getAllNodesMatchingAsStream(new NodeMatcher<>(nm), true, unwrapper.apply(base)).count() == 1;
                            };
                            default -> throw new ParserException("Combinator " + comb + " is not supported in :has");
                        };
                    }).toList());
                    var baseRule = res.collectMatchers();
                    res.matchers.add((node, base) -> baseRule.test(node, base) && hasMatchers.test(node, node));
                } else if (("nth-child".equals(name) || "nth-last-child".equals(name)) && part.value != null) {
                    res.matchers.add(res.nthMatcher(CSS.parseNth(part.value), "nth-last-child".equals(name), false));
                } else if (("nth-of-type".equals(name) || "nth-last-of-type".equals(name)) && part.value != null) {
                    res.matchers.add(res.nthMatcher(CSS.parseNth(part.value), "nth-last-of-type".equals(name), true));
                } else {
                    throw new ParserException("PseudoSelector '" + name + "' is not supported");
                }
            } else if (part.selectorType == CSS.CssSelector.UNIVERSAL) {
                if (part.namespace == null || "*".equals(part.namespace)) {
                    res.element("*");
                } else {
                    res.element("*", part.namespace);
                }
            } else {
                throw new ParserException("Selector " + part.selectorType + " is not supported");
            }
        }
        return andMatchers(List.of(BaseSelector::isElement, res.internalToMatcher()));
    }

    //
    private boolean isFirstChild(SelectableNode<T> node, SelectableNode<T> base) {
        return node.getParentNode() == null || node.isSameNode(wrapper.apply(node.getParentNode()).getFirstChild());
    }

    private boolean isFirstElementChild(SelectableNode<T> node, SelectableNode<T> base) {
        return node.getParentNode() == null || node.isSameNode(wrapper.apply(node.getParentNode()).getFirstElementChild());
    }

    private boolean isLastChild(SelectableNode<T> node, SelectableNode<T> base) {
        return node.getParentNode() == null || node.isSameNode(wrapper.apply(node.getParentNode()).getLastChild());
    }

    private boolean isLastElementChild(SelectableNode<T> node, SelectableNode<T> base) {
        return node.getParentNode() == null || node.isSameNode(wrapper.apply(node.getParentNode()).getLastElementChild());
    }

    private static <T> boolean isElement(SelectableNode<T> node) {
        return node.getNodeType() == Node.ELEMENT_NODE;
    }

    private static <T> boolean isElement(SelectableNode<T> node, SelectableNode<T> base) {
        return isElement(node);
    }

    private boolean isRoot(SelectableNode<T> n, SelectableNode<T> base) {
        return n.getParentNode() != null && isElement(n) && wrapper.apply(n.getParentNode()).getNodeType() == Node.DOCUMENT_NODE;
    }

    private BiPredicate<SelectableNode<T>, SelectableNode<T>> nthMatcher(IntPredicate idxPredicate, boolean reversedOrder, boolean ofType) {
        return (node, base) -> {
            if (node.getParentNode() == null) {
                return idxPredicate.test(1);
            }
            var parentNode = wrapper.apply(node.getParentNode());
            if (!parentNode.hasChildNodes()) {
                return false;
            }
            var nodeList = parentNode.getChildNodes();
            List<T> children = nodeList;
            if (reversedOrder) {
                int size = nodeList.size();
                children = new Common.NodeList<>(size, (idx) -> nodeList.get(size - idx - 1));
            }
            int elemIdx = 0;
            for (var child : children) {
                var wrappedChild = wrapper.apply(child);
                if (ofType ? isSameType(node, wrappedChild) : isElement(wrappedChild)) {
                    elemIdx++;
                    if (node.isSameNode(child)) {
                        return idxPredicate.test(elemIdx);
                    }
                }
            }
            return false;
        };
    }

    private static <T> boolean isSameType(SelectableNode<T> a, SelectableNode<T> b) {
        return a.getNodeName().equals(b.getNodeName())
                && a instanceof SelectableElement<?> ae && b instanceof SelectableElement<?> be
                && Objects.equals(ae.getNamespaceURI(), be.getNamespaceURI());
    }

    private BiPredicate<SelectableNode<T>, SelectableNode<T>> ofTypeMatcher(boolean last) {
        return (node, base) -> {
            if (node.getParentNode() == null) {
                return true;
            }
            var parentNode = wrapper.apply(node.getParentNode());
            if (!parentNode.hasChildNodes()) {
                return false;
            }
            var childNodes = parentNode.getChildNodes();
            int size = childNodes.size();
            for (int i = 0; i < size; i++) {
                var child = childNodes.get(last ? size - i - 1 : i);
                if (isSameType(node, wrapper.apply(child))) {
                    return node.isSameNode(child);
                }
            }
            return false;
        };
    }

    private boolean isEmpty(SelectableNode<T> node, SelectableNode<T> base) {
        if (!node.hasChildNodes()) {
            return true;
        }
        for (var child : node.getChildNodes()) {
            var wrappedChild = wrapper.apply(child);
            var type = wrappedChild.getNodeType();
            // CDATA = type 4
            // entity references = type 5
            if (isElement(wrappedChild)
                || ((type == Node.TEXT_NODE || type == 4 || type == 5)
                    && Common.notEmpty(wrappedChild.getTextContent()))) {
                return false;
            }
        }
        return true;
    }

    private static <T> BiPredicate<SelectableNode<T>, SelectableNode<T>> orMatchers(List<BiPredicate<SelectableNode<T>, SelectableNode<T>>> BaseNodeMatchers) {
        if (BaseNodeMatchers.size() == 1) {
            return BaseNodeMatchers.get(0);
        }
        if (BaseNodeMatchers.size() == 2) {
            var v1 = BaseNodeMatchers.get(0);
            var v2 = BaseNodeMatchers.get(1);
            return (node, base) -> v1.test(node, base) || v2.test(node, base);
        }

        return (node, base) -> {
            for (var m : BaseNodeMatchers) {
                if (m.test(node, base)) {
                    return true;
                }
            }
            return false;
        };
    }

    private static <T> BiPredicate<SelectableNode<T>, SelectableNode<T>> andMatchers(List<BiPredicate<SelectableNode<T>, SelectableNode<T>>> BaseNodeMatchers) {
        if (BaseNodeMatchers.size() == 1) {
            return BaseNodeMatchers.get(0);
        }
        if (BaseNodeMatchers.size() == 2) {
            var v1 = BaseNodeMatchers.get(0);
            var v2 = BaseNodeMatchers.get(1);
            return (node, base) -> v1.test(node, base) && v2.test(node, base);
        }

        return (node, base) -> {
            for (var m : BaseNodeMatchers) {
                if (!m.test(node, base)) {
                    return false;
                }
            }
            return true;
        };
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

    private static String asciiLowerCase(String value, boolean ignoreCase) {
        return ignoreCase && value != null ? Common.convertToAsciiLowerCase(value) : value;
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
