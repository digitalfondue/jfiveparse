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

import java.io.IOException;
import java.io.Reader;

/**
 * Wrapped and abstracted input with on-demand buffering from a {@link Reader}.
 */
// can be improved, see SWAR..., also we could improve code sharing with the readUntil*Internal code
class ProcessedInputStream {

    protected final ResizableIntBuffer buffer = new ResizableIntBuffer();

    private final Reader reader;
    private final char[] buff = new char[8192];
    private int buffPos = 0;
    private int buffCount = 0;
    private boolean eof = false;
    private boolean crFound = false;

    ProcessedInputStream(Reader reader) {
        this.reader = reader;
    }

    protected int read() {
        if (buffPos < buffCount) {
            return buff[buffPos++];
        }
        if (fill()) {
            return buff[buffPos++];
        }
        return Characters.EOF;
    }

    private boolean fill() {
        if (eof) {
            return false;
        }
        try {
            int out = 0;
            while (out == 0) {
                int read = reader.read(buff);
                if (read == -1) {
                    eof = true;
                    buffCount = 0;
                    buffPos = 0;
                    return false;
                }
                for (int in = 0; in < read; in++) {
                    char c = buff[in];
                    if (crFound) {
                        crFound = false;
                        if (c == Characters.LF) {
                            continue;
                        }
                    }
                    if (c == Characters.CR) {
                        crFound = true;
                        c = Characters.LF;
                    }
                    buff[out++] = c;
                }
            }
            buffPos = 0;
            buffCount = out;
            return true;
        } catch (IOException ioe) {
            throw new ParserException(ioe);
        }
    }

    private static final int MODE_TEXT = 0;
    private static final int MODE_ATTRIBUTE_VALUE = 1;
    private static final int MODE_ATTRIBUTE_VALUE_UNQUOTED = 2;
    private static final int MODE_TAG_NAME = 3;
    private static final int MODE_ATTRIBUTE_NAME = 4;
    private static final int MODE_COMMENT = 5;

    // arg: for MODE_TEXT 1 -> stop at ampersand, 2 -> stop at less than; for MODE_ATTRIBUTE_VALUE the quote character
    private static boolean mustStop(int mode, int arg, int chr) {
        if (chr == Characters.NULL || chr == Characters.EOF) {
            return true;
        }
        switch (mode) {
            case MODE_TEXT:
                return ((arg & 1) != 0 && chr == Characters.AMPERSAND) || ((arg & 2) != 0 && chr == Characters.LESSTHAN_SIGN);
            case MODE_ATTRIBUTE_VALUE:
                return chr == arg || chr == Characters.AMPERSAND;
            case MODE_ATTRIBUTE_VALUE_UNQUOTED:
                return Common.isTabLfFfCrOrSpace(chr) || chr == Characters.AMPERSAND || chr == Characters.GREATERTHAN_SIGN
                        || chr == Characters.QUOTATION_MARK || chr == Characters.APOSTROPHE || chr == Characters.LESSTHAN_SIGN
                        || chr == Characters.EQUALS_SIGN || chr == Characters.GRAVE_ACCENT;
            case MODE_TAG_NAME:
                return Common.isTabLfFfCrOrSpace(chr) || chr == Characters.SOLIDUS || chr == Characters.GREATERTHAN_SIGN;
            case MODE_ATTRIBUTE_NAME:
                return Common.isTabLfFfCrOrSpace(chr) || chr == Characters.SOLIDUS || chr == Characters.EQUALS_SIGN || chr == Characters.GREATERTHAN_SIGN
                        || chr == Characters.QUOTATION_MARK || chr == Characters.APOSTROPHE || chr == Characters.LESSTHAN_SIGN;
            default:
                return chr == Characters.HYPHEN_MINUS;
        }
    }

    // if tokenizer is not null, it will set framesetOkToFalse if the character is not a whitespace
    int readUntil(ResizableCharBuilder builder, boolean stopAtAmpersand, boolean stopAtLessThan, Tokenizer tokenizer) {
        return readUntil(builder, MODE_TEXT, (stopAtAmpersand ? 1 : 0) | (stopAtLessThan ? 2 : 0), tokenizer);
    }

    int readUntilAttributeValue(ResizableCharBuilder builder, int quoteChar) {
        return readUntil(builder, MODE_ATTRIBUTE_VALUE, quoteChar, null);
    }

    int readUntilAttributeValueUnquoted(ResizableCharBuilder builder) {
        return readUntil(builder, MODE_ATTRIBUTE_VALUE_UNQUOTED, 0, null);
    }

    int readUntilTagName(ResizableCharBuilder builder) {
        return readUntil(builder, MODE_TAG_NAME, 0, null);
    }

    int readUntilAttributeName(ResizableCharBuilder builder) {
        return readUntil(builder, MODE_ATTRIBUTE_NAME, 0, null);
    }

    int readUntilComment(ResizableCharBuilder builder) {
        return readUntil(builder, MODE_COMMENT, 0, null);
    }

    private int readUntil(ResizableCharBuilder builder, int mode, int arg, Tokenizer tokenizer) {
        int chr;
        while (!buffer.isEmpty) {
            chr = buffer.removeFirst();
            if (mustStop(mode, arg, chr)) {
                return chr;
            }
            if (tokenizer != null && !Common.isTabLfFfCrOrSpace(chr)) {
                tokenizer.tokenHandler.framesetOkToFalse();
            }
            builder.append((char) chr);
        }
        for (;;) {
            if (buffPos >= buffCount) {
                if (!fill()) {
                    return Characters.EOF;
                }
            }
            int n = buffCount;
            int i = buffPos;
            while (i < n) {
                char c = buff[i];
                if (mustStop(mode, arg, c)) {
                    builder.append(buff, buffPos, i - buffPos);
                    buffPos = i + 1;
                    return c;
                }
                if (tokenizer != null && !Common.isTabLfFfCrOrSpace(c)) {
                    tokenizer.tokenHandler.framesetOkToFalse();
                }
                i++;
            }
            builder.append(buff, buffPos, n - buffPos);
            buffPos = n;
        }
    }

    int peekNextInputCharacter(int offset) {
        if (buffer.length() < offset) {
            // fill buffer
            for (int i = buffer.length(); i < offset; i++) {
                buffer.add(read());
            }
        }
        return buffer.getCharAt(offset);
    }

    /**
     * Ideally, it's a combination of getNextInputCharacter + consume in terms of
     * behavior.
     * 
     * @return
     */
    int getNextInputCharacterAndConsume() {
        return consume();
    }

    int consume() {
        return buffer.isEmpty ? read() : buffer.removeFirst();
    }

    void reconsume(int chr) {
        buffer.addFirst(chr);
    }

    void consume(int count) {
        for (int i = 0; i < count; i++) {
            consume();
        }
    }
}
