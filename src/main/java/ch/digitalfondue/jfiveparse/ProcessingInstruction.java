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
import java.util.function.Predicate;
import java.util.regex.Pattern;

public final class ProcessingInstruction extends Node {

    private final String target;
    private String data;

    public ProcessingInstruction(String target, String data) {
        this.target = checkTarget(Common.nullToString(target));
        this.data = checkData(Common.nullToString(data));
    }

    // for first char: Common.isUpperOrLowerCaseASCIILetter(c) || c == Characters.LOW_LINE
    // the other chars: Common.isAlphaNumericASCII(c) || c == Characters.HYPHEN_MINUS || c == Characters.LOW_LINE;
    private static final Predicate<String> PI_FORMAT = Pattern.compile("[A-Za-z_][A-Za-z0-9_-]*").asMatchPredicate();

    private static String checkTarget(String target) {
        if (!PI_FORMAT.test(target)) {
            throw new IllegalArgumentException("The target provided ('" + target + "') is not a valid name");
        }
        return target;
    }


    private static String checkData(String data) {
        if (data.contains("?>")) {
            throw new IllegalArgumentException("The data provided ('" + data + "') contains '?>'");
        }
        return data;
    }

    public String getTarget() {
        return target;
    }

    public String getData() {
        return data;
    }

    public void setData(String data) {
        this.data = data == null ? "" : checkData(data);
    }

    @Override
    public int getNodeType() {
        return PROCESSING_INSTRUCTION_NODE;
    }

    @Override
    public String getNodeName() {
        return target;
    }

    @Override
    public Node cloneNode(boolean deep) {
        return new ProcessingInstruction(target, data);
    }

    @Override
    public boolean isEqualNode(Node other) {
        return this == other || (other instanceof ProcessingInstruction pi && Objects.equals(target, pi.target) && Objects.equals(data, pi.data));
    }

    @Override
    public String getTextContent() {
        return data;
    }

    @Override
    public void setTextContent(String text) {
        setData(text);
    }

    @Override
    public String toString() {
        return "#processing-instruction";
    }
}
