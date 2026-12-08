package ch.digitalfondue.jfiveparse;

import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

final class NodeMatcherIterator<T> implements Iterator<T> {
    private final T root;
    private final Function<T, T> firstChild;
    private final Function<T, T> nextSibling;
    private final Predicate<T> hasChildNodes;
    private final Function<T, T> parentNode;
    private final BiPredicate<T, T> matcher;
    private final boolean onlyFirstMatch;
    private final T base;

    private boolean started;
    private T currentNode;
    private T nextNode;

    private NodeMatcherIterator(T root,
                        Function<T, T> firstChild,
                        Function<T, T> nextSibling,
                        Predicate<T> hasChildNodes,
                        Function<T, T> parentNode,
                        BiPredicate<T, T> matcher,
                        boolean onlyFirstMatch,
                        T base) {
        this.root = root;
        this.firstChild = firstChild;
        this.nextSibling = nextSibling;
        this.hasChildNodes = hasChildNodes;
        this.parentNode = parentNode;
        this.matcher = matcher;
        this.onlyFirstMatch = onlyFirstMatch;
        this.base = base;
    }

    @Override
    public boolean hasNext() {
        if (nextNode == null) {
            findNext();
        }
        return nextNode != null;
    }

    @Override
    public T next() {
        if (!hasNext()) {
            throw new NoSuchElementException();
        }
        var res = nextNode;
        nextNode = null;
        return res;
    }

    private void findNext() {
        if (!started) {
            started = true;
            currentNode = firstChild.apply(root);
        }
        while (currentNode != null) {
            var current = currentNode;
            currentNode = nextNode(current);
            if (matcher.test(current, base)) {
                nextNode = current;
                if (onlyFirstMatch) {
                    currentNode = null;
                }
                return;
            }
        }
    }

    private T nextNode(T node) {
        if (hasChildNodes.test(node)) {
            return firstChild.apply(node);
        }
        var current = node;
        while (current != root) {
            var sibling = nextSibling.apply(current);
            if (sibling != null) {
                return sibling;
            }
            current = parentNode.apply(current);
            if (current == null) {
                return null;
            }
        }
        return null;
    }

    static <T> Stream<T> stream(T root,
                                Function<T, T> firstChild,
                                Function<T, T> nextSibling,
                                Predicate<T> hasChildNodes,
                                Function<T, T> parentNode,
                                BiPredicate<T, T> matcher,
                                boolean onlyFirstMatch,
                                T base) {
        var iterator = new NodeMatcherIterator<>(root, firstChild, nextSibling, hasChildNodes, parentNode, matcher, onlyFirstMatch, base);
        Iterable<T> iterable = () -> iterator;
        return StreamSupport.stream(iterable.spliterator(), false);
    }
}
