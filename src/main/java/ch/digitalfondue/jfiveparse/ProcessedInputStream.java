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
// the scans of the readUntil* methods are scalar: searching the stop set several characters at a
// time (SWAR, or a String#indexOf style intrinsic) is the next step if they are hot again
class ProcessedInputStream {

    // The readUntil* scanners below stop at, or note, a handful of characters. Testing them with
    // a chain of comparisons costs several branches per character on the hottest path of the
    // parser; one lookup in CHAR_CLASS and a mask test replaces the chain.
    private static final int C_AMPERSAND = 1;
    private static final int C_LESSTHAN_SIGN = 1 << 1;
    private static final int C_NULL = 1 << 2;
    private static final int C_GREATERTHAN_SIGN = 1 << 3;
    private static final int C_SOLIDUS = 1 << 4;
    private static final int C_EQUALS_SIGN = 1 << 5;
    private static final int C_QUOTATION_MARK = 1 << 6;
    private static final int C_APOSTROPHE = 1 << 7;
    private static final int C_GRAVE_ACCENT = 1 << 8;
    private static final int C_HYPHEN_MINUS = 1 << 9;
    /**
     * TAB, LF, FF, CR or SPACE
     */
    private static final int C_TAB_LF_FF_CR_SPACE = 1 << 10;
    /**
     * set on every character {@link Common#isTabLfFfCrOrSpace} refuses, i.e. on every character
     * that would set framesetOk to false
     */
    private static final int C_NON_SPACE = 1 << 11;

    private static final int[] CHAR_CLASS = new int[128];

    static {
        for (int c = 0; c < 128; c++) {
            CHAR_CLASS[c] = Common.isTabLfFfCrOrSpace(c) ? C_TAB_LF_FF_CR_SPACE : C_NON_SPACE;
        }
        CHAR_CLASS[Characters.AMPERSAND] |= C_AMPERSAND;
        CHAR_CLASS[Characters.LESSTHAN_SIGN] |= C_LESSTHAN_SIGN;
        CHAR_CLASS[Characters.NULL] |= C_NULL;
        CHAR_CLASS[Characters.GREATERTHAN_SIGN] |= C_GREATERTHAN_SIGN;
        CHAR_CLASS[Characters.SOLIDUS] |= C_SOLIDUS;
        CHAR_CLASS[Characters.EQUALS_SIGN] |= C_EQUALS_SIGN;
        CHAR_CLASS[Characters.QUOTATION_MARK] |= C_QUOTATION_MARK;
        CHAR_CLASS[Characters.APOSTROPHE] |= C_APOSTROPHE;
        CHAR_CLASS[Characters.GRAVE_ACCENT] |= C_GRAVE_ACCENT;
        CHAR_CLASS[Characters.HYPHEN_MINUS] |= C_HYPHEN_MINUS;
    }

    private static final int MASK_ATTRIBUTE_NAME = C_NULL | C_SOLIDUS | C_EQUALS_SIGN | C_GREATERTHAN_SIGN
            | C_QUOTATION_MARK | C_APOSTROPHE | C_LESSTHAN_SIGN | C_TAB_LF_FF_CR_SPACE;
    private static final int MASK_ATTRIBUTE_VALUE_UNQUOTED = C_NULL | C_AMPERSAND | C_GREATERTHAN_SIGN
            | C_QUOTATION_MARK | C_APOSTROPHE | C_LESSTHAN_SIGN | C_EQUALS_SIGN | C_GRAVE_ACCENT
            | C_TAB_LF_FF_CR_SPACE;
    private static final int MASK_TAG_NAME = C_NULL | C_SOLIDUS | C_GREATERTHAN_SIGN | C_TAB_LF_FF_CR_SPACE;
    private static final int MASK_COMMENT = C_NULL | C_HYPHEN_MINUS;

    /**
     * @return true if the scanner of the given mask must stop on {@code chr}, which includes EOF
     */
    private static boolean isStop(int chr, int mask) {
        return chr < 0 || (chr < 128 && (CHAR_CLASS[chr] & mask) != 0);
    }

    /**
     * the tokenizer only ever quotes an attribute value with {@code "} or {@code '}
     */
    private static int quotationMarkMask(int quoteChar) {
        return quoteChar == Characters.QUOTATION_MARK ? C_QUOTATION_MARK : C_APOSTROPHE;
    }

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

    /**
     * set when the last run was at least 1K characters: the document is mostly text, and the next
     * run is worth handing to the JDK's vectorised search instead of scanning it character by
     * character.
     * <p>
     * A real SWAR loop would read four characters at a time out of {@code buff}, but Java has no
     * 64 bit view of a {@code char[]} ({@code MethodHandles.byteArrayViewVarHandle} and
     * {@code DataInputStream} only read longs out of bytes, and narrowing a block measured 23%
     * slower than the scalar scan it would replace). Materialising the block as a String is the
     * reachable equivalent: the characters are compressed to bytes on the way in, which is exactly
     * the form {@code String.indexOf} searches 16 or 32 at a time.
     */
    private boolean longTextRun = false;

    // Keep this method a leaf. It is inlined into the readUntil scanners, and adding a branch or a
    // callee here (a String fast path, skipping the CR rewrite when a block has none) measured as
    // 19% slower parsing of a text heavy document: same source, but C2 compiled readUntilInternal
    // to 37 instructions per iteration instead of 32.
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

    // if tokenizer is not null, it will set framesetOkToFalse if the character is not a whitespace
    int readUntil(ResizableCharBuilder builder, boolean stopAtAmpersand, boolean stopAtLessThan, Tokenizer tokenizer) {
        int mask = C_NULL | (stopAtAmpersand ? C_AMPERSAND : 0) | (stopAtLessThan ? C_LESSTHAN_SIGN : 0);
        int chr;
        while (!buffer.isEmpty) {
            chr = buffer.removeFirst();
            if (isStop(chr, mask)) {
                return chr;
            }
            if (tokenizer != null && !Common.isTabLfFfCrOrSpace(chr)) {
                tokenizer.tokenHandler.framesetOkToFalse();
            }
            builder.append((char) chr);
        }
        return readUntilInternal(builder, stopAtAmpersand, stopAtLessThan, tokenizer);
    }

    int readUntilAttributeValue(ResizableCharBuilder builder, int quoteChar, boolean stopAtAmpersand) {
        int mask = C_NULL | (stopAtAmpersand ? C_AMPERSAND : 0) | quotationMarkMask(quoteChar);
        int chr;
        while (!buffer.isEmpty) {
            chr = buffer.removeFirst();
            if (isStop(chr, mask)) {
                return chr;
            }
            builder.append((char) chr);
        }
        return readUntilAttributeValueInternal(builder, quoteChar, stopAtAmpersand);
    }

    private static boolean mustStopReadUntilAttributeValueUnquoted(int chr) {
        return isStop(chr, MASK_ATTRIBUTE_VALUE_UNQUOTED);
    }

    int readUntilAttributeValueUnquoted(ResizableCharBuilder builder) {
        int chr;
        while (!buffer.isEmpty) {
            chr = buffer.removeFirst();
            if (mustStopReadUntilAttributeValueUnquoted(chr)) {
                return chr;
            }
            builder.append((char) chr);
        }
        return readUntilAttributeValueUnquotedInternal(builder);
    }

    int readUntilTagName(ResizableCharBuilder builder) {
        int chr;
        while (!buffer.isEmpty) {
            chr = buffer.removeFirst();
            if (isStop(chr, MASK_TAG_NAME)) {
                return chr;
            }
            builder.append((char) chr);
        }
        return readUntilTagNameInternal(builder);
    }

    private static boolean mustStopReadUntilAttributeName(int chr) {
        return isStop(chr, MASK_ATTRIBUTE_NAME);
    }

    int readUntilAttributeName(ResizableCharBuilder builder) {
        int chr;
        while (!buffer.isEmpty) {
            chr = buffer.removeFirst();
            if (mustStopReadUntilAttributeName(chr)) {
                return chr;
            }
            builder.append((char) chr);
        }
        return readUntilAttributeNameInternal(builder);
    }

    int readUntilComment(ResizableCharBuilder builder) {
        int chr;
        while (!buffer.isEmpty) {
            chr = buffer.removeFirst();
            if (isStop(chr, MASK_COMMENT)) {
                return chr;
            }
            builder.append((char) chr);
        }
        return readUntilCommentInternal(builder);
    }

    private int readUntilInternal(ResizableCharBuilder builder, boolean stopAtAmpersand, boolean stopAtLessThan, Tokenizer tokenizer) {
        int stopMask = C_NULL | (stopAtAmpersand ? C_AMPERSAND : 0) | (stopAtLessThan ? C_LESSTHAN_SIGN : 0);
        // framesetOk is only ever set to false: do it once per run instead of once per character
        boolean nonSpace = false;
        for (;;) {
            if (buffPos >= buffCount) {
                if (!fill()) {
                    if (nonSpace && tokenizer != null) {
                        tokenizer.tokenHandler.framesetOkToFalse();
                    }
                    return Characters.EOF;
                }
            }
            char[] buff = this.buff;
            // clamping to the array length lets the JIT drop the bounds check of buff[i] in the loop
            int n = Math.min(buffCount, buff.length);
            if (longTextRun && stopAtAmpersand && stopAtLessThan && n - buffPos >= 1024) {
                // the text of a text heavy document is one run per buffer: materialising it as a
                // String lets indexOf compare 16 or 32 bytes at a time instead of one char at a
                // time. It costs a compression of the block, so it only pays when the run really
                // does reach the end of the buffer, which is what longTextRun remembers.
                String block = new String(buff, buffPos, n - buffPos);
                int stop = n - buffPos;
                int amp = block.indexOf('&');
                if (amp >= 0 && amp < stop) {
                    stop = amp;
                }
                int lt = block.indexOf('<');
                if (lt >= 0 && lt < stop) {
                    stop = lt;
                }
                int nul = block.indexOf(0);
                if (nul >= 0 && nul < stop) {
                    stop = nul;
                }
                // a blank block still has to be checked character by character: isBlank accepts
                // more characters as whitespace than the tokenizer does
                if (stop == n - buffPos && !block.isBlank()) {
                    nonSpace = true;
                    builder.append(buff, buffPos, n - buffPos);
                    buffPos = n;
                    continue;
                }
                longTextRun = false;
            }
            int i = buffPos;
            while (i < n) {
                char c = buff[i];
                int flags = c < 128 ? CHAR_CLASS[c] : C_NON_SPACE;
                if ((flags & stopMask) != 0) {
                    if (nonSpace && tokenizer != null) {
                        tokenizer.tokenHandler.framesetOkToFalse();
                    }
                    builder.append(buff, buffPos, i - buffPos);
                    buffPos = i + 1;
                    return c;
                }
                nonSpace |= (flags & C_NON_SPACE) != 0;
                i++;
            }
            // remember a run long enough for the vectorised search to pay for itself
            longTextRun = n - buffPos >= 1024;
            builder.append(buff, buffPos, n - buffPos);
            buffPos = n;
        }
    }

    private int readUntilAttributeValueInternal(ResizableCharBuilder builder, int quoteChar, boolean stopAtAmpersand) {
        // quoteChar is either QUOTATION_MARK or APOSTROPHE
        int stopMask = C_NULL | (stopAtAmpersand ? C_AMPERSAND : 0) | quotationMarkMask(quoteChar);
        for (;;) {
            if (buffPos >= buffCount) {
                if (!fill()) {
                    return Characters.EOF;
                }
            }
            char[] buff = this.buff;
            int n = Math.min(buffCount, buff.length);
            int i = buffPos;
            while (i < n) {
                char c = buff[i];
                int flags = c < 128 ? CHAR_CLASS[c] : C_NON_SPACE;
                if ((flags & stopMask) != 0) {
                    builder.append(buff, buffPos, i - buffPos);
                    buffPos = i + 1;
                    return c;
                }
                i++;
            }
            builder.append(buff, buffPos, n - buffPos);
            buffPos = n;
        }
    }

    private int readUntilAttributeValueUnquotedInternal(ResizableCharBuilder builder) {
        int stopMask = MASK_ATTRIBUTE_VALUE_UNQUOTED;
        for (;;) {
            if (buffPos >= buffCount) {
                if (!fill()) {
                    return Characters.EOF;
                }
            }
            char[] buff = this.buff;
            int n = Math.min(buffCount, buff.length);
            int i = buffPos;
            while (i < n) {
                char c = buff[i];
                int flags = c < 128 ? CHAR_CLASS[c] : C_NON_SPACE;
                if ((flags & stopMask) != 0) {
                    builder.append(buff, buffPos, i - buffPos);
                    buffPos = i + 1;
                    return c;
                }
                i++;
            }
            builder.append(buff, buffPos, n - buffPos);
            buffPos = n;
        }
    }

    private int readUntilTagNameInternal(ResizableCharBuilder builder) {
        int stopMask = MASK_TAG_NAME;
        for (;;) {
            if (buffPos >= buffCount) {
                if (!fill()) {
                    return Characters.EOF;
                }
            }
            char[] buff = this.buff;
            int n = Math.min(buffCount, buff.length);
            int i = buffPos;
            while (i < n) {
                char c = buff[i];
                int flags = c < 128 ? CHAR_CLASS[c] : C_NON_SPACE;
                if ((flags & stopMask) != 0) {
                    builder.append(buff, buffPos, i - buffPos);
                    buffPos = i + 1;
                    return c;
                }
                i++;
            }
            builder.append(buff, buffPos, n - buffPos);
            buffPos = n;
        }
    }

    private int readUntilAttributeNameInternal(ResizableCharBuilder builder) {
        int stopMask = MASK_ATTRIBUTE_NAME;
        for (;;) {
            if (buffPos >= buffCount) {
                if (!fill()) {
                    return Characters.EOF;
                }
            }
            char[] buff = this.buff;
            int n = Math.min(buffCount, buff.length);
            int i = buffPos;
            while (i < n) {
                char c = buff[i];
                int flags = c < 128 ? CHAR_CLASS[c] : C_NON_SPACE;
                if ((flags & stopMask) != 0) {
                    builder.append(buff, buffPos, i - buffPos);
                    buffPos = i + 1;
                    return c;
                }
                i++;
            }
            builder.append(buff, buffPos, n - buffPos);
            buffPos = n;
        }
    }

    private int readUntilCommentInternal(ResizableCharBuilder builder) {
        int stopMask = MASK_COMMENT;
        for (;;) {
            if (buffPos >= buffCount) {
                if (!fill()) {
                    return Characters.EOF;
                }
            }
            char[] buff = this.buff;
            int n = Math.min(buffCount, buff.length);
            int i = buffPos;
            while (i < n) {
                char c = buff[i];
                int flags = c < 128 ? CHAR_CLASS[c] : C_NON_SPACE;
                if ((flags & stopMask) != 0) {
                    builder.append(buff, buffPos, i - buffPos);
                    buffPos = i + 1;
                    return c;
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
