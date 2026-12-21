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

/**
 * Represent a document type.
 */
public final class DocumentType extends Node {

    private final String name;
    private final String publicId;
    private final String systemId;

    public DocumentType(String name, String publicId, String systemId) {
        this.name = name == null ? "" : name;
        if (!Common.isValidDoctypeName(this.name)) {
            throw new IllegalArgumentException("Doctype name ('" + this.name + "') is not valid");
        }
        this.publicId = publicId == null ? "" : publicId;
        this.systemId = systemId == null ? "" : systemId;
    }

    @Override
    public int getNodeType() {
        return DOCUMENT_TYPE_NODE;
    }

    public String getName() {
        return name;
    }

    public String getPublicId() {
        return publicId;
    }

    public String getSystemId() {
        return systemId;
    }

    @Override
    public String getTextContent() {
        return null;
    }

    @Override
    public void setTextContent(String text) {
    }

    @Override
    public String getNodeName() {
        return name;
    }

	@Override
	public Node cloneNode(boolean deep) {
		return new DocumentType(getName(), getPublicId(), getSystemId());
	}

    @Override
    public boolean isEqualNode(Node other) {
        return this == other || (other instanceof DocumentType dt &&
                Objects.equals(name, dt.name) &&
                Objects.equals(publicId, dt.publicId) &&
                Objects.equals(systemId, dt.systemId)
        );
    }

    @Override
    public String toString() {
        return "#document-type";
    }
}
