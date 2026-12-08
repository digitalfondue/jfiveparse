/**
 * Copyright © 2026 digitalfondue (info@digitalfondue.ch)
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

sealed interface SelectableElement<T> extends SelectableNode<T> permits Element, W3CDom.SelectableElementWrapper {
    String getNamespaceURI();
    String getAttribute(String name);
    String getAttributeNS(String namespace, String localName);

    Iterable<? extends SelectableAttribute> getAttributes();

    interface SelectableAttribute {
        String getLocalName();
        String getValue();
    }
}
