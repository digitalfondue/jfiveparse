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

import java.util.List;
import java.util.stream.Stream;

sealed interface SelectableNode<T> permits Node, SelectableElement, W3CDom.SelectableNodeWrapper {
    int getNodeType();
    String getNodeName();
    T getParentNode();
    T getFirstChild();
    T getLastChild();
    T getFirstElementChild();
    T getLastElementChild();
    T getPreviousElementSibling();
    boolean hasChildNodes();
    List<T> getChildNodes();
    Stream<T> getAllNodesMatchingAsStream(NodeMatcher<T> matcher, boolean onlyFirst, T base);
    String getTextContent();
    boolean isSameNode(T node);
}
