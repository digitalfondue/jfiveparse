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

import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

public final class NodeMatcher<T> {
    final BiPredicate<SelectableNode<T>, SelectableNode<T>> matcher;

    NodeMatcher(BiPredicate<SelectableNode<T>, SelectableNode<T>> matcher) {
        this.matcher = matcher;
    }

    static <T> Stream<T> stream(T root,
                                Function<T, T> firstChild,
                                Function<T, T> nextSibling,
                                Predicate<T> hasChildNodes,
                                Function<T, T> parentNode,
                                BiPredicate<T, T> matcher,
                                boolean onlyFirstMatch,
                                T base) {
        var iterator = new MatcherIterator<>(root, firstChild, nextSibling, hasChildNodes, parentNode, matcher, onlyFirstMatch, base);
        Iterable<T> iterable = () -> iterator;
        return StreamSupport.stream(iterable.spliterator(), false);
    }

    private static final class MatcherIterator<T> implements Iterator<T> {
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

        MatcherIterator(T root,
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
    }
}