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
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.IntPredicate;

abstract class BaseSelector<T, R extends BaseSelector<T, R>> {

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
        return add("*".equals(name) ? CSS.universal(namespace) : CSS.tag(name, namespace));
    }

    public R universal() {
        return element("*");
    }

    public R hasClass(String value) {
        return addAttr("class", CSS.ATTR_ACTION_ELEMENT, value, CSS.IGNORE_CASE_QUIRKS);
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
        return addAttr("id", CSS.ATTR_ACTION_EQUALS, value, CSS.IGNORE_CASE_QUIRKS);
    }

    public R attr(String name) {
        return addAttr(name, CSS.ATTR_ACTION_EXISTS, null, CSS.IGNORE_CASE_UNKNOWN);
    }

    public R attrValEq(String name, String value) {
        return addAttr(name, CSS.ATTR_ACTION_EQUALS, value, CSS.IGNORE_CASE_UNKNOWN);
    }

    public R attrValInList(String name, String value) {
        return addAttr(name, CSS.ATTR_ACTION_ELEMENT, value, CSS.IGNORE_CASE_UNKNOWN);
    }

    public R attrValStartWith(String name, String value) {
        return addAttr(name, CSS.ATTR_ACTION_START, value, CSS.IGNORE_CASE_UNKNOWN);
    }

    public R attrValEndWith(String name, String value) {
        return addAttr(name, CSS.ATTR_ACTION_END, value, CSS.IGNORE_CASE_UNKNOWN);
    }

    public R attrValContains(String name, String value) {
        return addAttr(name, CSS.ATTR_ACTION_ANY, value, CSS.IGNORE_CASE_UNKNOWN);
    }

    public R withDescendant() {
        return add(CSS.combinator(CSS.CT_DESCENDANT));
    }

    public R withChild() {
        return add(CSS.combinator(CSS.CT_CHILD));
    }

    public R nextSibling() {
        return add(CSS.combinator(CSS.CT_ADJACENT));
    }

    public R subsequentSibling() {
        return add(CSS.combinator(CSS.CT_SIBLING));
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

    private R add(CSS.CssSelector s) {
        matchers.add(s);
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
        return new NodeMatcher<>((node, base) -> evalSeq(seq, seq.size() - 1, node, base, false));
    }

    abstract R inst();

    abstract R newInst();

    BiPredicate<SelectableNode<T>, SelectableNode<T>> parseSelectorInstance(String selector) {
        var parsed = CSS.parseSelector(selector);
        validateList(parsed);
        return (node, base) -> isElement(node) && evalOr(parsed, node, base, true);
    }

    private static void validateList(List<List<CSS.CssSelector>> list) {
        for (var seq : list) {
            validateSeq(seq);
        }
    }

    private static void validateSeq(List<CSS.CssSelector> seq) {
        for (var part : seq) {
            int st = part.selectorType;
            if (st == CSS.CssSelector.COMBINATOR) {
                if (part.type < CSS.CT_CHILD || part.type > CSS.CT_DESCENDANT) {
                    throw new ParserException("Combinator not supported");
                }
            } else if (st == CSS.CssSelector.ATTRIBUTE) {
                if (part.type < CSS.ATTR_ACTION_EQUALS || part.type > CSS.ATTR_ACTION_ELEMENT) {
                    throw new ParserException("AttributeSelector not supported");
                }
            } else if (st == CSS.CssSelector.PSEUDO) {
                String name = part.name;
                if ((("contains".equals(name) || "icontains".equals(name)) && part.value != null)
                        || "first-child".equals(name) || "last-child".equals(name)
                        || "empty".equals(name) || "only-child".equals(name)
                        || "first-of-type".equals(name) || "last-of-type".equals(name)
                        || "only-of-type".equals(name) || "root".equals(name)) {
                    continue;
                }
                if (("is".equals(name) || "where".equals(name)) && part.subselectors != null) {
                    for (int j = part.subselectors.size() - 1; j >= 0; j--) {
                        try {
                            validateSeq(part.subselectors.get(j));
                        } catch (ParserException e) {
                            part.subselectors.remove(j);
                        }
                    }
                } else if ("not".equals(name) && part.subselectors != null) {
                    validateList(part.subselectors);
                } else if ("has".equals(name) && part.subselectors != null) {
                    for (int j = 0; j < part.subselectors.size(); j++) {
                        var s = part.subselectors.get(j);
                        boolean hasComb = !s.isEmpty() && CSS.isCombinator(s.get(0));
                        int comb = hasComb ? s.get(0).type : CSS.CT_DESCENDANT;
                        if (comb < CSS.CT_CHILD || comb > CSS.CT_DESCENDANT) {
                            throw new ParserException("Combinator not supported in :has");
                        }
                        var r = new ArrayList<CSS.CssSelector>(s.size() + 2);
                        r.add(CSS.internal("base"));
                        if (!hasComb) {
                            r.add(CSS.combinator(comb));
                        }
                        r.addAll(s);
                        validateSeq(r);
                        part.subselectors.set(j, r);
                    }
                } else if (part.value != null && ("nth-child".equals(name) || "nth-last-child".equals(name)
                        || "nth-of-type".equals(name) || "nth-last-of-type".equals(name))) {
                    part.nth = CSS.parseNth(part.value);
                } else {
                    throw new ParserException("PseudoSelector not supported");
                }
            } else if (st != CSS.CssSelector.TAG && st != CSS.CssSelector.UNIVERSAL
                    && !(st == CSS.CssSelector.INTERNAL && "base".equals(part.name))) {
                throw new ParserException("Selector not supported");
            }
        }
    }

    private boolean evalOr(List<List<CSS.CssSelector>> list, SelectableNode<T> node, SelectableNode<T> base, boolean defaultToAnyNamespace) {
        for (var seq : list) {
            if (isElement(node) && evalSeq(seq, seq.size() - 1, node, base, defaultToAnyNamespace)) {
                return true;
            }
        }
        return false;
    }

    private boolean evalSeq(List<CSS.CssSelector> list, int end, SelectableNode<T> node, SelectableNode<T> base, boolean defaultToAnyNamespace) {
        int i = end;
        while (i >= 0) {
            var part = list.get(i);
            if (part.selectorType == CSS.CssSelector.COMBINATOR) {
                break;
            }
            if (!evalSingleSelector(part, node, base, defaultToAnyNamespace)) {
                return false;
            }
            i--;
        }
        if (i < 0) {
            return true;
        }
        int comb = list.get(i).type;
        int left = i - 1;
        if (comb == CSS.CT_DESCENDANT) {
            T parent = node.getParentNode();
            while (parent != null) {
                var wp = wrapper.apply(parent);
                if (isElement(wp) && evalSeq(list, left, wp, base, defaultToAnyNamespace)) {
                    return true;
                }
                parent = wp.getParentNode();
            }
            return false;
        }
        if (comb == CSS.CT_CHILD) {
            T parent = node.getParentNode();
            if (parent == null) {
                return false;
            }
            var wp = wrapper.apply(parent);
            return isElement(wp) && evalSeq(list, left, wp, base, defaultToAnyNamespace);
        }
        if (comb == CSS.CT_ADJACENT) {
            T sib = node.getPreviousElementSibling();
            return sib != null && evalSeq(list, left, wrapper.apply(sib), base, defaultToAnyNamespace);
        }
        T sib = node.getPreviousElementSibling();
        while (sib != null) {
            var ws = wrapper.apply(sib);
            if (evalSeq(list, left, ws, base, defaultToAnyNamespace)) {
                return true;
            }
            sib = ws.getPreviousElementSibling();
        }
        return false;
    }

    private boolean evalSingleSelector(CSS.CssSelector part, SelectableNode<T> node, SelectableNode<T> base, boolean defaultToAnyNamespace) {
        int st = part.selectorType;
        if (st == CSS.CssSelector.TAG || st == CSS.CssSelector.UNIVERSAL) {
            String rawNs = part.namespace;
            String ns = Common.isEmpty(rawNs)
                    ? (defaultToAnyNamespace && rawNs == null ? "*" : null)
                    : nameSpaceAlias.getOrDefault(rawNs, rawNs);
            return node instanceof SelectableElement<?> ce
                    && (st == CSS.CssSelector.UNIVERSAL || Common.asciiEqualsIgnoreCase(part.name, ce.getNodeName()))
                    && ("*".equals(ns) || Objects.equals(ns, ce.getNamespaceURI()));
        }
        if (st == CSS.CssSelector.ATTRIBUTE) {
            String ns = part.namespace == null ? null : nameSpaceAlias.getOrDefault(part.namespace, part.namespace);
            return matchAttr(node, part.name, part.value, ns, part.ignoreCase == CSS.IGNORE_CASE_TRUE,
                    part.type, part.ignoreCase != CSS.IGNORE_CASE_QUIRKS);
        }
        String name = part.name;
        if (st == CSS.CssSelector.INTERNAL) {
            if ("base".equals(name)) {
                return base.isSameNode(unwrapper.apply(node));
            }
            return matchChildEdge(node, name);
        }
        // PSEUDO
        if ("contains".equals(name) || "icontains".equals(name)) {
            if (!(node instanceof SelectableElement<?> e)) {
                return false;
            }
            String text = e.getTextContent();
            boolean ic = name.charAt(0) == 'i';
            return text != null && asciiLowerCase(text, ic).contains(asciiLowerCase(part.value, ic));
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
            T p = node.getParentNode();
            return p != null && isElement(node) && wrapper.apply(p).getNodeType() == Node.DOCUMENT_NODE;
        }
        if ("first-of-type".equals(name)) {
            return matchNth(node, null, false, true);
        }
        if ("last-of-type".equals(name)) {
            return matchNth(node, null, true, true);
        }
        if ("only-of-type".equals(name)) {
            return matchNth(node, null, false, true) && matchNth(node, null, true, true);
        }
        if ("is".equals(name) || "where".equals(name) || "not".equals(name)) {
            return isElement(node) && evalOr(part.subselectors, node, base, true) == !"not".equals(name);
        }
        if ("has".equals(name)) {
            for (var r : part.subselectors) {
                int comb = r.get(1).type;
                SelectableNode<T> root = node;
                if (comb == CSS.CT_SIBLING || comb == CSS.CT_ADJACENT) {
                    T p = node.getParentNode();
                    if (p == null) {
                        continue;
                    }
                    root = wrapper.apply(p);
                }
                var nm = new NodeMatcher<T>((n, b) -> isElement(n) && evalSeq(r, r.size() - 1, n, b, true));
                if (root.getAllNodesMatchingAsStream(nm, true, unwrapper.apply(node)).count() == 1) {
                    return true;
                }
            }
            return false;
        }
        // nth-child / nth-last-child / nth-of-type / nth-last-of-type
        return matchNth(node, part.nth, name.contains("-last-"), name.endsWith("-of-type"));
    }

    private boolean matchChildEdge(SelectableNode<T> node, String which) {
        T p = node.getParentNode();
        if (p == null) {
            return true;
        }
        var wp = wrapper.apply(p);
        T target = "first-child".equals(which) ? wp.getFirstChild()
                : "last-child".equals(which) ? wp.getLastChild()
                : "first-element-child".equals(which) ? wp.getFirstElementChild()
                : wp.getLastElementChild();
        return node.isSameNode(target);
    }

    private boolean matchNth(SelectableNode<T> node, IntPredicate pred, boolean reversed, boolean ofType) {
        T parent = node.getParentNode();
        if (parent == null) {
            return pred == null || pred.test(1);
        }
        var parentNode = wrapper.apply(parent);
        if (!parentNode.hasChildNodes()) {
            return false;
        }
        var children = parentNode.getChildNodes();
        int size = children.size();
        int elemIdx = 0;
        for (int i = 0; i < size; i++) {
            var child = children.get(reversed ? size - i - 1 : i);
            var wrapped = wrapper.apply(child);
            if (ofType ? isSameType(node, wrapped) : isElement(wrapped)) {
                elemIdx++;
                if (node.isSameNode(child)) {
                    return pred == null ? elemIdx == 1 : pred.test(elemIdx);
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
            var wrapped = wrapper.apply(child);
            int type = wrapped.getNodeType();
            // CDATA = 4, entity reference = 5
            if (type == Node.ELEMENT_NODE
                    || ((type == Node.TEXT_NODE || type == 4 || type == 5)
                    && Common.notEmpty(wrapped.getTextContent()))) {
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

    private static boolean matchAttr(SelectableNode<?> node, String name, String rawValue, String ns,
            boolean ignoreCase, int action, boolean allowFallback) {
        if (!(node instanceof SelectableElement<?> elem)) {
            return false;
        }
        boolean isHtml = Node.NAMESPACE_HTML.equals(elem.getNamespaceURI());
        String lowerName = Common.convertToAsciiLowerCase(name);
        String localName = isHtml ? lowerName : name;
        String valueToMatch = asciiLowerCase(rawValue, ignoreCase);
        boolean fallback = allowFallback && !isHtml;
        if ("*".equals(ns)) {
            for (var attr : elem.getAttributes()) {
                String an = attr.getLocalName();
                if (Objects.equals(localName, an) || (fallback && Objects.equals(lowerName, Common.convertToAsciiLowerCase(an)))) {
                    String av = attr.getValue();
                    if (av != null && attrValueMatch(action, av, valueToMatch, ignoreCase)) {
                        return true;
                    }
                }
            }
            return false;
        }
        String av = elem.getAttributeNS(ns, localName);
        if (av == null && fallback) {
            for (var attr : elem.getAttributes()) {
                String an = attr.getLocalName();
                if (Objects.equals(lowerName, Common.convertToAsciiLowerCase(an))) {
                    av = elem.getAttributeNS(ns, an);
                    if (av != null) {
                        break;
                    }
                }
            }
        }
        return av != null && attrValueMatch(action, av, valueToMatch, ignoreCase);
    }

    private static boolean attrValueMatch(int action, String attrValue, String valueToMatch, boolean ignoreCase) {
        if (action == CSS.ATTR_ACTION_EXISTS) {
            return true;
        }
        String value = asciiLowerCase(attrValue, ignoreCase);
        if (action == CSS.ATTR_ACTION_EQUALS) {
            return value.equals(valueToMatch);
        }
        if (action == CSS.ATTR_ACTION_NOT) {
            return !value.equals(valueToMatch);
        }
        if (action == CSS.ATTR_ACTION_HYPHEN) {
            return value.equals(valueToMatch)
                    || (value.startsWith(valueToMatch) && value.length() > valueToMatch.length() && value.charAt(valueToMatch.length()) == '-');
        }
        // an empty value never matches for start / end / contains(any) / element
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
