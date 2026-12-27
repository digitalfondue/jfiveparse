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

import java.util.Arrays;
import java.util.Locale;

/**
 * Implement the tokenization algorithm described in
 * 
 * https://html.spec.whatwg.org/multipage/syntax.html#tokenization .
 * 
 * Quite ugly, but it works.
 */
final class Tokenizer {

    final TreeConstructor tokenHandler;

    private int state;

    //
    private int additionalAllowedCharacter;
    private int previousState;

    // tag related
    private Attributes attributes;
    private final ResizableCharBuilder currentAttributeName = new ResizableCharBuilder();
    private final ResizableCharBuilder currentAttributeValue = new ResizableCharBuilder();
    private int currentAttributeQuoteType;
    private boolean selfClosing;
    private final ResizableCharBuilder tagName = new ResizableCharBuilder();
    private boolean isEndTagToken;
    final ResizableCharBuilder lastEmittedStartTagName = new ResizableCharBuilder();
    private final Common.InternedRes attributeName = new Common.InternedRes();

    // doctype related
    private boolean doctypeForceQuirksFlag;
    private StringBuilder doctypeNameToken;
    private StringBuilder doctypePublicIdentifier;
    private StringBuilder doctypeSystemIdentifier;

    // comment related
    private final ResizableCharBuilder commentToken = new ResizableCharBuilder();

    private String processingInstructionTokenTarget;
    private final ResizableCharBuilder processingInstructionTokenData = new ResizableCharBuilder();

    //
    private final ResizableCharBuilder temporaryBuffer = new ResizableCharBuilder();

    private final ResizableCharBuilder characterReferenceTmpBuffer = new ResizableCharBuilder();

    private final boolean transformEntities;

    Tokenizer(TreeConstructor tokenHandler) {
        this(tokenHandler, true);
    }

    Tokenizer(TreeConstructor tokenHandler, boolean transformEntities) {
        this.tokenHandler = tokenHandler;
        state = DATA_STATE;
        this.transformEntities = transformEntities;
    }

    //
    private void appendCurrentAttributeName(int chr) {
        currentAttributeName.append((char) chr);
    }

    private void appendCurrentAttributeValue(int chr) {
        currentAttributeValue.append((char) chr);
    }

    //

    // reset the buffer
    private void createTemporaryBuffer() {
        temporaryBuffer.reset();
    }

    private void appendToTemporaryBuffer(int chr) {
        temporaryBuffer.append((char) chr);
    }

    private void emitTemporaryBufferAsCharacters() {
        int pos = temporaryBuffer.pos();
        for (int i = 0; i < pos; i++) {
            tokenHandler.emitCharacter(temporaryBuffer.at(i));
        }
    }

    /* ASCII case-insensitive match */
    private boolean isTemporaryBufferEquals(ResizableCharBuilder s) {
        return temporaryBuffer.equalsASCIICaseInsensitive(s);
    }

    //

    void setState(int state) {
        this.state = state;
    }

    private void emitParseError() {
        tokenHandler.emitParseError();
    }

    private void setStateAndEmitCharacter(int state, int chr) {
        this.state = state;
        tokenHandler.emitCharacter((char) chr);
    }

    private void emitCharacter(int chr) {
        tokenHandler.emitCharacter((char) chr);
    }

    void tokenize(ProcessedInputStream processedInputStream) {
        try {
            for (;;) {
                // most used states
                switch (state) {
                case DATA_STATE:
                    handleDataState(this, processedInputStream);
                    break;
                case ATTRIBUTE_VALUE_DOUBLE_QUOTED_STATE:
                    handleAttributeValueDoubleQuotedState(this, processedInputStream);
                    break;
                case ATTRIBUTE_NAME_STATE:
                    handleAttributeNameState(this, processedInputStream);
                    break;
                case TAG_NAME_STATE:
                    handleTagNameState(this, processedInputStream);
                    break;
                case RAWTEXT_STATE:
                    handleRawtextState(this, processedInputStream);
                    break;
                case SCRIPT_DATA_STATE:
                    handleScriptDataState(this, processedInputStream);
                    break;
                case TAG_OPEN_STATE:
                    handleTagOpenState(this, processedInputStream);
                    break;
                case BEFORE_ATTRIBUTE_NAME_STATE:
                    handleBeforeAttributeNameState(this, processedInputStream);
                    break;
                case BEFORE_ATTRIBUTE_VALUE_STATE:
                    handleBeforeAttributeValueState(this, processedInputStream);
                    break;
                case AFTER_ATTRIBUTE_VALUE_QUOTED_STATE:
                    handleAfterAttributeValueQuotedState(this, processedInputStream);
                    break;
                case END_TAG_OPEN_STATE:
                    handleEndTagOpenState(this, processedInputStream);
                    break;
                default:
                    allStates(processedInputStream);
                    break;
                }
                //
            }
        } catch (StopParse sp) {
        }
    }

    private void allStates(ProcessedInputStream processedInputStream) {
        switch (state) {
        case CHARACTER_REFERENCE_IN_DATA_STATE:
            handleCharacterReferenceInDataState(this, processedInputStream);
            break;
        case RCDATA_STATE:
            handleRCDataState(this, processedInputStream);
            break;
        case CHARACTER_REFERENCE_IN_RCDATA_STATE:
            handleCharacterReferenceInRCDataState(this, processedInputStream);
            break;
        case PLAINTEXT_STATE:
            handlePlainTextState(this, processedInputStream);
            break;
        case RCDATA_LESS_THAN_SIGN_STATE:
            handleRCDataLessThanSignState(this, processedInputStream);
            break;
        case RCDATA_END_TAG_OPEN_STATE:
            handleRCDataEndTagOpenState(this, processedInputStream);
            break;
        case RCDATA_END_TAG_NAME_STATE:
            handleRCDataEndTagNameState(this, processedInputStream);
            break;
        case RAWTEXT_LESS_THAN_SIGN_STATE:
            handleRawTextLessThanSignState(this, processedInputStream);
            break;
        case RAWTEXT_END_TAG_OPEN_STATE:
            handleRawTextEndTagOpenState(this, processedInputStream);
            break;
        case RAWTEXT_END_TAG_NAME_STATE:
            handleRawTextEndTagNameState(this, processedInputStream);
            break;
        case SCRIPT_DATA_LESS_THAN_SIGN_STATE:
            handleScriptDataLessThanSignState(this, processedInputStream);
            break;
        case SCRIPT_DATA_END_TAG_OPEN_STATE:
            handleScriptDataEndTagOpenState(this, processedInputStream);
            break;
        case SCRIPT_DATA_END_TAG_NAME_STATE:
            handleScriptDataEndTagNameState(this, processedInputStream);
            break;
        case SCRIPT_DATA_ESCAPE_START_STATE:
            handleScriptDataEscapeStartState(this, processedInputStream);
            break;
        case SCRIPT_DATA_ESCAPE_START_DASH_STATE:
            handleScriptDataEscapeStartDashState(this, processedInputStream);
            break;
        case SCRIPT_DATA_ESCAPED_STATE:
            handleScriptDataEscapedState(this, processedInputStream);
            break;
        case SCRIPT_DATA_ESCAPED_DASH_STATE:
            handleScriptDataEscapedDashState(this, processedInputStream);
            break;
        case SCRIPT_DATA_ESCAPED_DASH_DASH_STATE:
            handleScriptDataEscapedDashDashState(this, processedInputStream);
            break;
        case SCRIPT_DATA_ESCAPED_LESS_THAN_SIGN_STATE:
            handleScriptDataEscapedLessThanSignState(this, processedInputStream);
            break;
        case SCRIPT_DATA_ESCAPED_END_TAG_OPEN_STATE:
            handleScriptDataEscapedEndTagOpenState(this, processedInputStream);
            break;
        case SCRIPT_DATA_ESCAPED_END_TAG_NAME_STATE:
            handleScriptDataEscapedEndTagNameState(this, processedInputStream);
            break;
        case SCRIPT_DATA_DOUBLE_ESCAPE_START_STATE:
            handleScriptDataDoubleEscapeStartState(this, processedInputStream);
            break;
        case SCRIPT_DATA_DOUBLE_ESCAPED_STATE:
            handleScriptDataDoubleEscapedState(this, processedInputStream);
            break;
        case SCRIPT_DATA_DOUBLE_ESCAPED_DASH_STATE:
            handleScriptDataDoubleEscapedDashState(this, processedInputStream);
            break;
        case SCRIPT_DATA_DOUBLE_ESCAPED_DASH_DASH_STATE:
            handleScriptDataDoubleEscapedDashDashState(this, processedInputStream);
            break;
        case SCRIPT_DATA_DOUBLE_ESCAPED_LESS_THAN_SIGN_STATE:
            handleScriptDataDoubleEscapedLessThanSignState(this, processedInputStream);
            break;
        case SCRIPT_DATA_DOUBLE_ESCAPE_END_STATE:
            handleScriptDataDoubleEscapedEndState(this, processedInputStream);
            break;
        case AFTER_ATTRIBUTE_NAME_STATE:
            handleAfterAttributeNameState(this, processedInputStream);
            break;
        case ATTRIBUTE_VALUE_SINGLE_QUOTED_STATE:
            handleAttributeValueSingleQuotedState(this, processedInputStream);
            break;
        case ATTRIBUTE_VALUE_UNQUOTED_STATE:
            handleAttributeValueUnquotedState(this, processedInputStream);
            break;
        case CHARACTER_REFERENCE_IN_ATTRIBUTE_VALUE_STATE:
            handleCharacterReferenceInAttributeValueState(this, processedInputStream);
            break;
        case SELF_CLOSING_START_TAG_STATE:
            handleSelfClosingStartTagState(this, processedInputStream);
            break;
        case BOGUS_COMMENT_STATE:
            handleBogusCommentState(this, processedInputStream);
            break;
        case MARKUP_DECLARATION_OPEN_STATE:
            handleMarkupDeclarationOpenState(this, processedInputStream);
            break;
        case COMMENT_START_STATE:
            handleCommentStartState(this, processedInputStream);
            break;
        case COMMENT_START_DASH_STATE:
            handleCommentStartDashState(this, processedInputStream);
            break;
        case COMMENT_STATE:
            handleCommentState(this, processedInputStream);
            break;
        case COMMENT_END_DASH_STATE:
            handleCommentEndDashState(this, processedInputStream);
            break;
        case COMMENT_END_STATE:
            handleCommentEndState(this, processedInputStream);
            break;
        case COMMENT_END_BANG_STATE:
            handleCommentEndBangState(this, processedInputStream);
            break;
        case DOCTYPE_STATE:
            handleDoctypeState(this, processedInputStream);
            break;
        case BEFORE_DOCTYPE_NAME_STATE:
            handleBeforeDoctypeNameState(this, processedInputStream);
            break;
        case DOCTYPE_NAME_STATE:
            handleDoctypeNameState(this, processedInputStream);
            break;
        case AFTER_DOCTYPE_NAME_STATE:
            handleAfterDoctypeNameState(this, processedInputStream);
            break;
        case AFTER_DOCTYPE_PUBLIC_KEYWORD_STATE:
            handleAfterDoctypePublicKeywordState(this, processedInputStream);
            break;
        case BEFORE_DOCTYPE_PUBLIC_IDENTIFIER_STATE:
            handleBeforeDoctypePublicIdentifierState(this, processedInputStream);
            break;
        case DOCTYPE_PUBLIC_IDENTIFIER_DOUBLE_QUOTED_STATE:
            handleDoctypePublicIdentifierDoubleQuotedState(this, processedInputStream);
            break;
        case DOCTYPE_PUBLIC_IDENTIFIER_SINGLE_QUOTED_STATE:
            handleDoctypePublicIdentifierSingleQuotedState(this, processedInputStream);
            break;
        case AFTER_DOCTYPE_PUBLIC_IDENTIFIER_STATE:
            handleAfterDoctypePublicIdentifierState(this, processedInputStream);
            break;
        case BETWEEN_DOCTYPE_PUBLIC_AND_SYSTEM_IDENTIFIERS_STATE:
            handleBetweenDoctypePublicAndSystemIdentifiersState(this, processedInputStream);
            break;
        case AFTER_DOCTYPE_SYSTEM_KEYWORD_STATE:
            handleAfterDoctypeSystemKeywordState(this, processedInputStream);
            break;
        case BEFORE_DOCTYPE_SYSTEM_IDENTIFIER_STATE:
            handleBeforeDoctypeSystemIdentifierState(this, processedInputStream);
            break;
        case DOCTYPE_SYSTEM_IDENTIFIER_DOUBLE_QUOTED_STATE:
            handleDoctypeSystemIdentifierDoubleQuotedState(this, processedInputStream);
            break;
        case DOCTYPE_SYSTEM_IDENTIFIER_SINGLE_QUOTED_STATE:
            handleDoctypeSystemIdentifierSingleQuotedState(this, processedInputStream);
            break;
        case AFTER_DOCTYPE_SYSTEM_IDENTIFIER_STATE:
            handleAfterDoctypeSystemIdentifierState(this, processedInputStream);
            break;
        case BOGUS_DOCTYPE_STATE:
            handleBogusDoctypeState(this, processedInputStream);
            break;
        case CDATA_SECTION_STATE:
            handleCDataSectionState(this, processedInputStream);
            break;
        case PROCESSING_INSTRUCTION_OPEN_STATE:
            handleProcessingInstructionOpenState(this, processedInputStream);
            break;
        case PROCESSING_INSTRUCTION_TARGET_STATE:
            handleProcessingInstructionTargetState(this, processedInputStream);
            break;
        case AFTER_PROCESSING_INSTRUCTION_TARGET_STATE:
            handleAfterProcessingInstructionTargetState(this, processedInputStream);
            break;
        case PROCESSING_INSTRUCTION_DATA_STATE:
            handleProcessingInstructionDataState(this, processedInputStream);
            break;
        case PROCESSING_INSTRUCTION_QUESTIONABLE_STATE:
            handleProcessingInstructionQuestionableState(this, processedInputStream);
            break;
        }
    }

    // ------------

    // ------------

    private boolean isAppropriateEndTagToken() {
        return tagName.pos() != 0 && tagName.equalsASCIICaseInsensitive(lastEmittedStartTagName);
    }

    // When the user agent leaves the attribute name state (and before emitting
    // the tag token, if appropriate), the complete attribute's name must be
    // compared to the other attributes on the same token; if there is already
    // an attribute on the token with the exact same name, then this is a parse
    // error and the new attribute must be removed from the token.
    //
    // TODO: maybe handle it better?
    private void addCurrentAttributeInAttributes() {
        try {
            if (currentAttributeName.pos() != 0) { // not empty
                Common.withAttributeNameAsLower(currentAttributeName, attributeName);
                String curAttrName = attributeName.lowerCaseValue;
                if (attributes.containsKey(curAttrName)) {
                    tokenHandler.emitParseError();
                } else {
                    // we know the attribute with name 'curAttrName' is not present
                    attributes.add(new AttributeNode(
                            curAttrName,
                            attributeName.containsUpperCase ? currentAttributeName.toString() : curAttrName,
                            currentAttributeValue.toString(),
                            currentAttributeQuoteType
                    ));
                }
            }
        } finally {
            currentAttributeName.reset();
            currentAttributeValue.reset();
        }
    }

    private void startNewAttributeAndAppendToName(int chr) {
        if (attributes == null) {
            attributes = new Attributes();
        }
        addCurrentAttributeInAttributes();
        currentAttributeName.reset();
        currentAttributeValue.reset();
        currentAttributeQuoteType = ATTRIBUTE_VALUE_NONE;
        appendCurrentAttributeName(chr);
    }

    private void setAttributeQuoteType(int currentAttributeQuoteType) {
        this.currentAttributeQuoteType = currentAttributeQuoteType;
    }

    private void newEndTokenTag() {
        tagName.reset();
        isEndTagToken = true;
        attributes = null;
        currentAttributeName.reset();
        currentAttributeValue.reset();
    }


    private void appendCurrentTagToken(int chr) {
        tagName.append((char) chr);
    }

    private void createNewStartTagToken(int chr) {
        tagName.reset();
        appendCurrentTagToken(chr);
        isEndTagToken = false;
        attributes = null;
        currentAttributeName.reset();
        currentAttributeValue.reset();
        selfClosing = false;
    }

    private void addCurrentAttributeAndEmitToken() {

        addCurrentAttributeInAttributes();

        /*
         * FIXME check if we need to add selfClosing to the condition: edit:
         * seems nope
         */
        if (!isEndTagToken) {
            tagName.copyTo(lastEmittedStartTagName);
        }

        emitTagToken();
    }

    // ------------

    private void createNewDoctypeToken() {
        doctypeForceQuirksFlag = false;
        doctypeNameToken = new StringBuilder();
    }

    private void createDoctypeSystemIdentifier() {
        doctypeSystemIdentifier = new StringBuilder();
    }

    private void createDoctypePublicIdentifier() {
        doctypePublicIdentifier = new StringBuilder();
    }

    private void appendDoctypeNameCharacter(int chr) {
        doctypeNameToken.append((char) chr);
    }

    private void appendDoctypePublicIdentifier(int chr) {
        doctypePublicIdentifier.append((char) chr);
    }

    private void appendDoctypeSystemIdentifierCharacter(int chr) {
        doctypeSystemIdentifier.append((char) chr);
    }

    // -------

    private void createNewCommentToken() {
        commentToken.reset();
    }


    private void createProcessingInstructionToken() {
        processingInstructionTokenTarget = temporaryBuffer.toString();
        processingInstructionTokenData.reset();
    }

    private void appendCommentCharacter(int chr) {
        commentToken.append((char) chr);
    }

    private void appendCommentCharacter(int chr, int chr2) {
        commentToken.append((char) chr);
        commentToken.append((char) chr2);
    }

    private void appendTemporaryBufferToComment() {
        commentToken.append(temporaryBuffer);
    }

    private void convertTemporaryBufferToComment() {
        createNewCommentToken();
        appendCommentCharacter('?');
        appendTemporaryBufferToComment();
    }

    //

    void emitEOF() {
        tokenHandler.emitEOF();
    }

    //

    void emitDoctypeToken(StringBuilder doctypeName, StringBuilder doctypePublicId, StringBuilder doctypeSystemId) {
        if (doctypeName != null) {
            doctypeName = new StringBuilder(Common.convertToAsciiLowerCase(doctypeName.toString()));
        }
        tokenHandler.emitDoctypeToken(doctypeName, doctypePublicId, doctypeSystemId, !doctypeForceQuirksFlag);
    }

    void emitComment() {
        emitComment(commentToken);
    }

    void emitComment(ResizableCharBuilder cb) {
        var s = cb.toString();
        cb.reset();
        tokenHandler.emitComment(s);
    }

    private void emitTagToken() {

        // Permitted slash but in close tag
        // When an end tag token is emitted with attributes, that is a parse
        // error. FIXME: maybe handle here the issue? instead of catching NPE
        // ERRYWHERE?
        // When an end tag token is emitted with its self-closing flag set, that
        // is a parse error.
        //
        if (selfClosing && isEndTagToken) {
            tokenHandler.emitParseError();
        }
        if (!isEndTagToken) {
            tokenHandler.emitStartTagToken(tagName, attributes, selfClosing);
        } else {
            tokenHandler.emitEndTagToken(tagName);
        }
    }

    void emitProcessingInstructionToken() {
        tokenHandler.emitProcessingInstructionToken(processingInstructionTokenTarget, processingInstructionTokenData.toString());
    }

    private int getPreviousState() {
        return previousState;
    }

    private void setPreviousState(int previousState) {
        this.previousState = previousState;
    }

    private Element getAdjustedCurrentNode() {
        return tokenHandler.getAdjustedCurrentNode();
    }

    // optimizations related getters and methods
    private int getTokenHandlerInsertionMode() {
        return tokenHandler.getInsertionMode();
    }

    private boolean isTokenHandlerInHtmlContent() {
        return tokenHandler.isInHtmlContent();
    }

    private ResizableCharBuilder getTokenHandlerInsertCharacterPreviousTextNode() {
        return tokenHandler.getInsertCharacterPreviousTextNode();
    }

    private void resetTokenHandlerInsertCharacterPreviousTextNode() {
        tokenHandler.resetInsertCharacterPreviousTextNode();
    }

    private void emitParseErrorAndSetState(int state) {
        tokenHandler.emitParseError();
        this.state = state;
    }

    //

    //
    private void setDoctypeForceQuirksFlag(boolean doctypeForceQuirksFlag) {
        this.doctypeForceQuirksFlag = doctypeForceQuirksFlag;
    }

    private StringBuilder getDoctypeNameToken() {
        return doctypeNameToken;
    }

    private StringBuilder getDoctypePublicIdentifier() {
        return doctypePublicIdentifier;
    }

    private StringBuilder getDoctypeSystemIdentifier() {
        return doctypeSystemIdentifier;
    }

    private void setSelfClosing(boolean selfClosing) {
        this.selfClosing = selfClosing;
    }

    void setStartToken(String tagName, Attributes attributes) {
        this.tagName.set(tagName);
        this.attributes = attributes;
        this.isEndTagToken = false;
    }

    // serialization metadata only: this is for handling attributes without a '=', if the
    // user want to serialize as it is, see Option.PRINT_ORIGINAL_ATTRIBUTE_QUOTE and related tests
    // as the serialization can be ambiguous in some cases
    static final int ATTRIBUTE_VALUE_NONE = -1;
    //
    static final int DATA_STATE = 0;
    static final int ATTRIBUTE_VALUE_DOUBLE_QUOTED_STATE = 1;
    static final int ATTRIBUTE_NAME_STATE = 2;
    static final int TAG_NAME_STATE = 3;
    static final int RAWTEXT_STATE = 4;
    static final int SCRIPT_DATA_STATE = 5;
    static final int TAG_OPEN_STATE = 6;
    static final int BEFORE_ATTRIBUTE_NAME_STATE = 7;
    static final int BEFORE_ATTRIBUTE_VALUE_STATE = 8;
    static final int AFTER_ATTRIBUTE_VALUE_QUOTED_STATE = 9;
    static final int END_TAG_OPEN_STATE = 10;
    //

    //
    static final int CHARACTER_REFERENCE_IN_DATA_STATE = 11;
    static final int RCDATA_STATE = 12;
    static final int CHARACTER_REFERENCE_IN_RCDATA_STATE = 13;

    static final int PLAINTEXT_STATE = 14;
    static final int RCDATA_LESS_THAN_SIGN_STATE = 15;
    static final int RCDATA_END_TAG_OPEN_STATE = 16;
    static final int RCDATA_END_TAG_NAME_STATE = 17;
    static final int RAWTEXT_LESS_THAN_SIGN_STATE = 18;
    static final int RAWTEXT_END_TAG_OPEN_STATE = 19;
    static final int RAWTEXT_END_TAG_NAME_STATE = 20;
    static final int SCRIPT_DATA_LESS_THAN_SIGN_STATE = 21;
    static final int SCRIPT_DATA_END_TAG_OPEN_STATE = 22;
    static final int SCRIPT_DATA_END_TAG_NAME_STATE = 23;
    static final int SCRIPT_DATA_ESCAPE_START_STATE = 24;
    static final int SCRIPT_DATA_ESCAPE_START_DASH_STATE = 25;
    static final int SCRIPT_DATA_ESCAPED_STATE = 26;
    static final int SCRIPT_DATA_ESCAPED_DASH_STATE = 27;
    static final int SCRIPT_DATA_ESCAPED_DASH_DASH_STATE = 28;
    static final int SCRIPT_DATA_ESCAPED_LESS_THAN_SIGN_STATE = 29;
    static final int SCRIPT_DATA_ESCAPED_END_TAG_OPEN_STATE = 30;
    static final int SCRIPT_DATA_ESCAPED_END_TAG_NAME_STATE = 31;
    static final int SCRIPT_DATA_DOUBLE_ESCAPE_START_STATE = 32;
    static final int SCRIPT_DATA_DOUBLE_ESCAPED_STATE = 33;
    static final int SCRIPT_DATA_DOUBLE_ESCAPED_DASH_STATE = 34;
    static final int SCRIPT_DATA_DOUBLE_ESCAPED_DASH_DASH_STATE = 35;
    static final int SCRIPT_DATA_DOUBLE_ESCAPED_LESS_THAN_SIGN_STATE = 36;
    static final int SCRIPT_DATA_DOUBLE_ESCAPE_END_STATE = 37;
    static final int AFTER_ATTRIBUTE_NAME_STATE = 38;
    static final int ATTRIBUTE_VALUE_SINGLE_QUOTED_STATE = 39;
    static final int ATTRIBUTE_VALUE_UNQUOTED_STATE = 40;
    static final int CHARACTER_REFERENCE_IN_ATTRIBUTE_VALUE_STATE = 41;
    static final int SELF_CLOSING_START_TAG_STATE = 42;
    static final int BOGUS_COMMENT_STATE = 43;
    static final int MARKUP_DECLARATION_OPEN_STATE = 44;
    static final int COMMENT_START_STATE = 45;
    static final int COMMENT_START_DASH_STATE = 46;
    static final int COMMENT_STATE = 47;
    static final int COMMENT_END_DASH_STATE = 48;
    static final int COMMENT_END_STATE = 49;
    static final int COMMENT_END_BANG_STATE = 50;
    static final int DOCTYPE_STATE = 51;
    static final int BEFORE_DOCTYPE_NAME_STATE = 52;
    static final int DOCTYPE_NAME_STATE = 53;
    static final int AFTER_DOCTYPE_NAME_STATE = 54;
    static final int AFTER_DOCTYPE_PUBLIC_KEYWORD_STATE = 55;
    static final int BEFORE_DOCTYPE_PUBLIC_IDENTIFIER_STATE = 56;
    static final int DOCTYPE_PUBLIC_IDENTIFIER_DOUBLE_QUOTED_STATE = 57;
    static final int DOCTYPE_PUBLIC_IDENTIFIER_SINGLE_QUOTED_STATE = 58;
    static final int AFTER_DOCTYPE_PUBLIC_IDENTIFIER_STATE = 59;
    static final int BETWEEN_DOCTYPE_PUBLIC_AND_SYSTEM_IDENTIFIERS_STATE = 60;
    static final int AFTER_DOCTYPE_SYSTEM_KEYWORD_STATE = 61;
    static final int BEFORE_DOCTYPE_SYSTEM_IDENTIFIER_STATE = 62;
    static final int DOCTYPE_SYSTEM_IDENTIFIER_DOUBLE_QUOTED_STATE = 63;
    static final int DOCTYPE_SYSTEM_IDENTIFIER_SINGLE_QUOTED_STATE = 64;
    static final int AFTER_DOCTYPE_SYSTEM_IDENTIFIER_STATE = 65;
    static final int BOGUS_DOCTYPE_STATE = 66;
    static final int CDATA_SECTION_STATE = 67;
    static final int PROCESSING_INSTRUCTION_OPEN_STATE = 68;
    static final int PROCESSING_INSTRUCTION_TARGET_STATE = 69;
    static final int AFTER_PROCESSING_INSTRUCTION_TARGET_STATE = 70;
    static final int PROCESSING_INSTRUCTION_DATA_STATE = 71;
    static final int PROCESSING_INSTRUCTION_QUESTIONABLE_STATE = 72;

    private static final char[] REPLACEMENT_CHARACTERS_CHARS = Character.toChars(Characters.REPLACEMENT_CHARACTER);



    //region TokenizerTagStates
    private static void handleTagOpenState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.EXCLAMATION_MARK:
                tokenizer.setState(MARKUP_DECLARATION_OPEN_STATE);
                break;
            case Characters.SOLIDUS:
                tokenizer.setState(END_TAG_OPEN_STATE);
                break;
            case Characters.QUESTION_MARK:
                // set temporary buffer to empty string
                tokenizer.createTemporaryBuffer();
                tokenizer.setState(PROCESSING_INSTRUCTION_OPEN_STATE);
                break;
            default:
                if (Common.isUpperOrLowerCaseASCIILetter(chr)) { // ASCII alpha
                    tokenizer.createNewStartTagToken(chr);
                    tokenizer.setState(TAG_NAME_STATE);
                } else { // default
                    //handleTagOpenStateAnythingElse
                    tokenizer.emitParseErrorAndSetState(DATA_STATE);
                    tokenizer.emitCharacter(Characters.LESSTHAN_SIGN);
                    processedInputStream.reconsume(chr);
                }
                break;
        }
    }


    private static void handleEndTagOpenState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.GREATERTHAN_SIGN:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                break;
            case Characters.EOF:
                // handleEndTagOpenStateEOF(tokenizer, processedInputStream, chr);
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.emitCharacter(Characters.LESSTHAN_SIGN);
                tokenizer.emitCharacter(Characters.SOLIDUS);
                processedInputStream.reconsume(chr);
                break;
            default:
                if (Common.isUpperOrLowerCaseASCIILetter(chr)) {
                    tokenizer.newEndTokenTag();
                    tokenizer.appendCurrentTagToken(chr);
                    tokenizer.setState(TAG_NAME_STATE);
                } else {
                    tokenizer.emitParseError();
                    // FIXME CHECK only in some case the bogus comment state
                    // will use the character that caused the transition.
                    // This seems the (only) one
                    tokenizer.createNewCommentToken();
                    processedInputStream.reconsume(chr);
                    //
                    tokenizer.setState(BOGUS_COMMENT_STATE);
                }
                break;
        }
    }

    private static void handleTagNameState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.readUntilTagName(tokenizer.tagName);
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE:
                tokenizer.setState(BEFORE_ATTRIBUTE_NAME_STATE);
                return;
            case Characters.SOLIDUS:
                tokenizer.setState(SELF_CLOSING_START_TAG_STATE);
                return;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.setState(DATA_STATE);
                tokenizer.addCurrentAttributeAndEmitToken();
                return;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.appendCurrentTagToken(Characters.REPLACEMENT_CHARACTER);
                return;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                processedInputStream.reconsume(chr);
                return;
            default:
                break;
        }
    }

    private static void handleSelfClosingStartTagState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.GREATERTHAN_SIGN:
                tokenizer.setSelfClosing(true);
                tokenizer.setState(DATA_STATE);
                tokenizer.addCurrentAttributeAndEmitToken();
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.emitParseErrorAndSetState(BEFORE_ATTRIBUTE_NAME_STATE);
                processedInputStream.reconsume(chr);
                break;
        }
    }
    //endregion

    //region TokenizerRCDataAndScriptStates
    private static void handleRCDataState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.AMPERSAND:
                tokenizer.setState(CHARACTER_REFERENCE_IN_RCDATA_STATE);
                break;
            case Characters.LESSTHAN_SIGN:
                tokenizer.setState(RCDATA_LESS_THAN_SIGN_STATE);
                break;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.emitCharacter(Characters.REPLACEMENT_CHARACTER);
                break;
            case Characters.EOF:
                tokenizer.emitEOF(); // does nothing
                break;
            default:
                int previousInsertionMode = tokenizer.getTokenHandlerInsertionMode();
                tokenizer.emitCharacter(chr);
                int currentInsertionMode = tokenizer.getTokenHandlerInsertionMode();
                ResizableCharBuilder textNode = tokenizer.getTokenHandlerInsertCharacterPreviousTextNode();
                if (tokenizer.state == RCDATA_STATE && previousInsertionMode == currentInsertionMode && textNode != null) {
                    int internalChr = processedInputStream.readUntil(textNode, true, true, null);
                    switch (internalChr) {
                        case Characters.AMPERSAND:
                            tokenizer.setState(CHARACTER_REFERENCE_IN_RCDATA_STATE);
                            return;
                        case Characters.LESSTHAN_SIGN:
                            tokenizer.setState(RCDATA_LESS_THAN_SIGN_STATE);
                            return;
                        case Characters.NULL:
                            tokenizer.emitParseError();
                            tokenizer.emitCharacter(Characters.REPLACEMENT_CHARACTER);
                            return;
                        case Characters.EOF:
                            tokenizer.emitEOF();
                            return;
                        default:
                            break;
                    }
                }
                break;
        }
    }

    private static void handleCharacterReferenceInRCDataState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        tokenizer.setState(RCDATA_STATE);
        char[] chars = consumeCharacterReference(-1, false, processedInputStream, tokenizer);
        if (chars == null) {
            tokenizer.emitCharacter(Characters.AMPERSAND);
        } else {
            for (int c : chars) {
                tokenizer.emitCharacter(c);
            }
        }
    }

    private static void handleRCDataLessThanSignState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        if (chr == Characters.SOLIDUS) {
            tokenizer.createTemporaryBuffer();
            tokenizer.setState(RCDATA_END_TAG_OPEN_STATE);
        } else {
            tokenizer.setStateAndEmitCharacter(RCDATA_STATE, Characters.LESSTHAN_SIGN);
            processedInputStream.reconsume(chr);
        }
    }

    private static void handleRCDataEndTagOpenState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        if (Common.isUpperOrLowerCaseASCIILetter(chr)) {
            tokenizer.newEndTokenTag();
            tokenizer.appendCurrentTagToken(chr);
            tokenizer.appendToTemporaryBuffer(chr);
            tokenizer.setState(RCDATA_END_TAG_NAME_STATE);
        } else {
            tokenizer.setStateAndEmitCharacter(RCDATA_STATE, Characters.LESSTHAN_SIGN);
            tokenizer.emitCharacter(Characters.SOLIDUS);
            processedInputStream.reconsume(chr);
        }
    }

    private static void handleRCDataEndTagNameState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE:
                if (tokenizer.isAppropriateEndTagToken()) {
                    tokenizer.setState(BEFORE_ATTRIBUTE_NAME_STATE);
                } else {
                    anythingElseRCDataEndTagNameState(tokenizer, processedInputStream, chr);
                }
                break;
            case Characters.SOLIDUS:
                if (tokenizer.isAppropriateEndTagToken()) {
                    tokenizer.setState(SELF_CLOSING_START_TAG_STATE);
                } else {
                    anythingElseRCDataEndTagNameState(tokenizer, processedInputStream, chr);
                }
                break;
            case Characters.GREATERTHAN_SIGN:
                if (tokenizer.isAppropriateEndTagToken()) {
                    tokenizer.setState(DATA_STATE);
                    // TODO: check attributes???
                    tokenizer.emitTagToken();
                } else {
                    anythingElseRCDataEndTagNameState(tokenizer, processedInputStream, chr);
                }
                break;
            default:
                if (Common.isUpperOrLowerCaseASCIILetter(chr)) {
                    tokenizer.appendCurrentTagToken(chr);
                    tokenizer.appendToTemporaryBuffer(chr);
                } else {
                    anythingElseRCDataEndTagNameState(tokenizer, processedInputStream, chr);
                }
                break;
        }
    }

    private static void anythingElseRCDataEndTagNameState(Tokenizer tokenizer, ProcessedInputStream processedInputStream, int chr) {
        tokenizer.setStateAndEmitCharacter(RCDATA_STATE, Characters.LESSTHAN_SIGN);
        tokenizer.emitCharacter(Characters.SOLIDUS);

        tokenizer.emitTemporaryBufferAsCharacters();

        processedInputStream.reconsume(chr);
    }

    // --------- script states

    private static void handleScriptDataState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.EOF:
                tokenizer.emitEOF();
                break;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.emitCharacter(Characters.REPLACEMENT_CHARACTER);
                break;
            case Characters.LESSTHAN_SIGN:
                tokenizer.setState(SCRIPT_DATA_LESS_THAN_SIGN_STATE);
                break;
            default:
                // tokenizer.emitCharacter(chr);
                int previousInsertionMode = tokenizer.getTokenHandlerInsertionMode();
                tokenizer.emitCharacter(chr);
                int currentInsertionMode = tokenizer.getTokenHandlerInsertionMode();
                ResizableCharBuilder textNode = tokenizer.getTokenHandlerInsertCharacterPreviousTextNode();

                // optimization: bypass if possible
                if (tokenizer.state == SCRIPT_DATA_STATE && previousInsertionMode == currentInsertionMode && textNode != null) {
                    int internalChr = processedInputStream.readUntil(textNode, false, true, null);
                    switch (internalChr) {
                        case Characters.EOF:
                            tokenizer.resetTokenHandlerInsertCharacterPreviousTextNode();
                            tokenizer.emitEOF();
                            return;
                        case Characters.NULL:
                            tokenizer.emitParseError();
                            tokenizer.emitCharacter(Characters.REPLACEMENT_CHARACTER);
                            return;
                        case Characters.LESSTHAN_SIGN:
                            tokenizer.setState(SCRIPT_DATA_LESS_THAN_SIGN_STATE);
                            return;
                        default:
                            break;
                    }
                }
                break;
        }
    }

    private static void handleScriptDataLessThanSignState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.SOLIDUS:
                tokenizer.createTemporaryBuffer();
                tokenizer.setState(SCRIPT_DATA_END_TAG_OPEN_STATE);
                break;
            case Characters.EXCLAMATION_MARK:
                tokenizer.setState(SCRIPT_DATA_ESCAPE_START_STATE);
                tokenizer.emitCharacter(Characters.LESSTHAN_SIGN);
                tokenizer.emitCharacter(Characters.EXCLAMATION_MARK);
                break;
            default:
                tokenizer.setState(SCRIPT_DATA_STATE);
                tokenizer.emitCharacter(Characters.LESSTHAN_SIGN);
                processedInputStream.reconsume(chr);
                break;
        }
    }

    private static void handleScriptDataEndTagOpenState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();

        if (Common.isUpperOrLowerCaseASCIILetter(chr)) {
            tokenizer.newEndTokenTag();
            tokenizer.appendCurrentTagToken(chr);
            tokenizer.appendToTemporaryBuffer(chr);
            tokenizer.setState(SCRIPT_DATA_END_TAG_NAME_STATE);
        } else {
            tokenizer.setState(SCRIPT_DATA_STATE);
            tokenizer.emitCharacter(Characters.LESSTHAN_SIGN);
            tokenizer.emitCharacter(Characters.SOLIDUS);
            processedInputStream.reconsume(chr);
        }

    }

    private static void handleScriptDataEndTagNameState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE:
                if (tokenizer.isAppropriateEndTagToken()) {
                    tokenizer.setState(BEFORE_ATTRIBUTE_NAME_STATE);
                } else {
                    anythingElseScriptDataEndTagNameState(tokenizer, processedInputStream, chr);
                }
                break;
            case Characters.SOLIDUS:
                if (tokenizer.isAppropriateEndTagToken()) {
                    tokenizer.setState(SELF_CLOSING_START_TAG_STATE);
                } else {
                    anythingElseScriptDataEndTagNameState(tokenizer, processedInputStream, chr);
                }
                break;
            case Characters.GREATERTHAN_SIGN:
                if (tokenizer.isAppropriateEndTagToken()) {
                    tokenizer.setState(DATA_STATE);
                    tokenizer.emitTagToken();
                } else {
                    anythingElseScriptDataEndTagNameState(tokenizer, processedInputStream, chr);
                }
                break;
            default:
                if (Common.isUpperOrLowerCaseASCIILetter(chr)) {
                    tokenizer.appendCurrentTagToken(chr);
                    tokenizer.appendToTemporaryBuffer(chr);
                } else {
                    anythingElseScriptDataEndTagNameState(tokenizer, processedInputStream, chr);
                }
                break;
        }
    }

    private static void anythingElseScriptDataEndTagNameState(Tokenizer tokenizer, ProcessedInputStream processedInputStream, int chr) {
        tokenizer.setState(SCRIPT_DATA_STATE);
        tokenizer.emitCharacter(Characters.LESSTHAN_SIGN);
        tokenizer.emitCharacter(Characters.SOLIDUS);

        tokenizer.emitTemporaryBufferAsCharacters();

        processedInputStream.reconsume(chr);
    }

    private static void handleScriptDataEscapeStartState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        if (chr == Characters.HYPHEN_MINUS) {
            tokenizer.setState(SCRIPT_DATA_ESCAPE_START_DASH_STATE);
            tokenizer.emitCharacter(Characters.HYPHEN_MINUS);
        } else {
            tokenizer.setState(SCRIPT_DATA_STATE);
            processedInputStream.reconsume(chr);
        }
    }

    private static void handleScriptDataEscapeStartDashState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        if (chr == Characters.HYPHEN_MINUS) {
            tokenizer.setState(SCRIPT_DATA_ESCAPED_DASH_DASH_STATE);
            tokenizer.emitCharacter(Characters.HYPHEN_MINUS);
        } else {
            tokenizer.setState(SCRIPT_DATA_STATE);
            processedInputStream.reconsume(chr);
        }
    }

    private static void handleScriptDataEscapedDashDashState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.HYPHEN_MINUS:
                tokenizer.emitCharacter(Characters.HYPHEN_MINUS);
                break;
            case Characters.LESSTHAN_SIGN:
                tokenizer.setState(SCRIPT_DATA_ESCAPED_LESS_THAN_SIGN_STATE);
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.setState(SCRIPT_DATA_STATE);
                tokenizer.emitCharacter(Characters.GREATERTHAN_SIGN);
                break;
            case Characters.NULL:
                tokenizer.emitParseErrorAndSetState(SCRIPT_DATA_ESCAPED_STATE);
                tokenizer.emitCharacter(Characters.REPLACEMENT_CHARACTER);
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.setState(SCRIPT_DATA_ESCAPED_STATE);
                tokenizer.emitCharacter(chr);
                break;
        }
    }

    private static void handleScriptDataEscapedState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.HYPHEN_MINUS:
                tokenizer.setState(SCRIPT_DATA_ESCAPED_DASH_STATE);
                tokenizer.emitCharacter(Characters.HYPHEN_MINUS);
                break;
            case Characters.LESSTHAN_SIGN:
                tokenizer.setState(SCRIPT_DATA_ESCAPED_LESS_THAN_SIGN_STATE);
                break;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.emitCharacter(Characters.REPLACEMENT_CHARACTER);
                break;
            case Characters.EOF:
                tokenizer.setState(DATA_STATE);
                tokenizer.emitParseError();
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.emitCharacter(chr);
                break;
        }
    }

    private static void handleScriptDataEscapedDashState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.HYPHEN_MINUS:
                tokenizer.setState(SCRIPT_DATA_ESCAPED_DASH_DASH_STATE);
                tokenizer.emitCharacter(Characters.HYPHEN_MINUS);
                break;
            case Characters.LESSTHAN_SIGN:
                tokenizer.setState(SCRIPT_DATA_ESCAPED_LESS_THAN_SIGN_STATE);
                break;
            case Characters.NULL:
                tokenizer.emitParseErrorAndSetState(SCRIPT_DATA_ESCAPED_STATE);
                tokenizer.emitCharacter(Characters.REPLACEMENT_CHARACTER);
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.setState(SCRIPT_DATA_ESCAPED_STATE);
                tokenizer.emitCharacter(chr);
                break;
        }
    }

    private static void handleScriptDataEscapedLessThanSignState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();

        if (chr == Characters.SOLIDUS) {
            tokenizer.createTemporaryBuffer();
            tokenizer.setState(SCRIPT_DATA_ESCAPED_END_TAG_OPEN_STATE);
        } else if (Common.isUpperOrLowerCaseASCIILetter(chr)) {
            tokenizer.createTemporaryBuffer();
            tokenizer.appendToTemporaryBuffer(chr);
            tokenizer.setState(SCRIPT_DATA_DOUBLE_ESCAPE_START_STATE);
            tokenizer.emitCharacter(Characters.LESSTHAN_SIGN);
            tokenizer.emitCharacter(chr);
        } else {
            tokenizer.setState(SCRIPT_DATA_ESCAPED_STATE);
            tokenizer.emitCharacter(Characters.LESSTHAN_SIGN);
            processedInputStream.reconsume(chr);
        }
    }

    private static void handleScriptDataEscapedEndTagOpenState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();

        if (Common.isUpperOrLowerCaseASCIILetter(chr)) {
            tokenizer.newEndTokenTag();
            tokenizer.appendCurrentTagToken(chr);
            tokenizer.appendToTemporaryBuffer(chr);
            tokenizer.setState(SCRIPT_DATA_ESCAPED_END_TAG_NAME_STATE);
        } else {
            tokenizer.setState(SCRIPT_DATA_ESCAPED_STATE);
            tokenizer.emitCharacter(Characters.LESSTHAN_SIGN);
            tokenizer.emitCharacter(Characters.SOLIDUS);
            processedInputStream.reconsume(chr);
        }
    }

    private static void handleScriptDataEscapedEndTagNameState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE:
                if (tokenizer.isAppropriateEndTagToken()) {
                    tokenizer.setState(BEFORE_ATTRIBUTE_NAME_STATE);
                } else {
                    anythingElseScriptDataEscapedEndTagNameState(tokenizer, processedInputStream, chr);
                }
                break;
            case Characters.SOLIDUS:
                if (tokenizer.isAppropriateEndTagToken()) {
                    tokenizer.setState(SELF_CLOSING_START_TAG_STATE);
                } else {
                    anythingElseScriptDataEscapedEndTagNameState(tokenizer, processedInputStream, chr);
                }
                break;
            case Characters.GREATERTHAN_SIGN:
                if (tokenizer.isAppropriateEndTagToken()) {
                    tokenizer.setState(DATA_STATE);
                    tokenizer.emitTagToken();
                } else {
                    anythingElseScriptDataEscapedEndTagNameState(tokenizer, processedInputStream, chr);
                }
                break;
            default:
                if (Common.isUpperOrLowerCaseASCIILetter(chr)) {
                    tokenizer.appendCurrentTagToken(chr);
                    tokenizer.appendToTemporaryBuffer(chr);
                } else {
                    anythingElseScriptDataEscapedEndTagNameState(tokenizer, processedInputStream, chr);
                }
                break;
        }
    }

    private static void anythingElseScriptDataEscapedEndTagNameState(Tokenizer tokenizer, ProcessedInputStream processedInputStream, int chr) {
        tokenizer.setState(SCRIPT_DATA_ESCAPED_STATE);
        tokenizer.emitCharacter(Characters.LESSTHAN_SIGN);
        tokenizer.emitCharacter(Characters.SOLIDUS);

        tokenizer.emitTemporaryBufferAsCharacters();

        processedInputStream.reconsume(chr);
    }

    private static final ResizableCharBuilder SCRIPT = new ResizableCharBuilder(new char[] {'s', 'c', 'r', 'i', 'p', 't'});

    private static void handleScriptDataDoubleEscapeStartState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE, Characters.SOLIDUS, Characters.GREATERTHAN_SIGN:
                if (tokenizer.isTemporaryBufferEquals(SCRIPT)) {
                    tokenizer.setState(SCRIPT_DATA_DOUBLE_ESCAPED_STATE);
                } else {
                    tokenizer.setState(SCRIPT_DATA_ESCAPED_STATE);
                }
                tokenizer.emitCharacter(chr);
                break;
            default:
                if (Common.isUpperOrLowerCaseASCIILetter(chr)) {
                    tokenizer.appendToTemporaryBuffer(chr);
                    tokenizer.emitCharacter(chr);
                } else {
                    tokenizer.setState(SCRIPT_DATA_ESCAPED_STATE);
                    processedInputStream.reconsume(chr);
                }
                break;
        }
    }

    private static void handleScriptDataDoubleEscapedState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.HYPHEN_MINUS:
                tokenizer.setState(SCRIPT_DATA_DOUBLE_ESCAPED_DASH_STATE);
                tokenizer.emitCharacter(Characters.HYPHEN_MINUS);
                break;
            case Characters.LESSTHAN_SIGN:
                tokenizer.setState(SCRIPT_DATA_DOUBLE_ESCAPED_LESS_THAN_SIGN_STATE);
                tokenizer.emitCharacter(Characters.LESSTHAN_SIGN);
                break;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.emitCharacter(Characters.REPLACEMENT_CHARACTER);
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.emitCharacter(chr);
                break;
        }
    }

    private static void handleScriptDataDoubleEscapedDashState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.HYPHEN_MINUS:
                tokenizer.setState(SCRIPT_DATA_DOUBLE_ESCAPED_DASH_DASH_STATE);
                tokenizer.emitCharacter(Characters.HYPHEN_MINUS);
                break;
            case Characters.LESSTHAN_SIGN:
                tokenizer.setState(SCRIPT_DATA_DOUBLE_ESCAPED_LESS_THAN_SIGN_STATE);
                tokenizer.emitCharacter(Characters.LESSTHAN_SIGN);
                break;
            case Characters.NULL:
                tokenizer.emitParseErrorAndSetState(SCRIPT_DATA_DOUBLE_ESCAPED_STATE);
                tokenizer.emitCharacter(Characters.REPLACEMENT_CHARACTER);
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.setState(SCRIPT_DATA_DOUBLE_ESCAPED_STATE);
                tokenizer.emitCharacter(chr);
                break;
        }
    }

    private static void handleScriptDataDoubleEscapedDashDashState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.HYPHEN_MINUS:
                tokenizer.emitCharacter(Characters.HYPHEN_MINUS);
                break;
            case Characters.LESSTHAN_SIGN:
                tokenizer.setState(SCRIPT_DATA_DOUBLE_ESCAPED_LESS_THAN_SIGN_STATE);
                tokenizer.emitCharacter(Characters.LESSTHAN_SIGN);
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.setState(SCRIPT_DATA_STATE);
                tokenizer.emitCharacter(Characters.GREATERTHAN_SIGN);
                break;
            case Characters.NULL:
                tokenizer.emitParseErrorAndSetState(SCRIPT_DATA_DOUBLE_ESCAPED_STATE);
                tokenizer.emitCharacter(Characters.REPLACEMENT_CHARACTER);
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.setState(SCRIPT_DATA_DOUBLE_ESCAPED_STATE);
                tokenizer.emitCharacter(chr);
                break;
        }
    }

    private static void handleScriptDataDoubleEscapedLessThanSignState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        if (chr == Characters.SOLIDUS) {
            tokenizer.createTemporaryBuffer();
            tokenizer.setState(SCRIPT_DATA_DOUBLE_ESCAPE_END_STATE);
            tokenizer.emitCharacter(Characters.SOLIDUS);
        } else {
            tokenizer.setState(SCRIPT_DATA_DOUBLE_ESCAPED_STATE);
            processedInputStream.reconsume(chr);
        }
    }

    private static void handleScriptDataDoubleEscapedEndState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF,
                 Characters.SPACE, Characters.SOLIDUS, Characters.GREATERTHAN_SIGN:
                var state = tokenizer.isTemporaryBufferEquals(SCRIPT) ? SCRIPT_DATA_ESCAPED_STATE : SCRIPT_DATA_DOUBLE_ESCAPED_STATE;
                tokenizer.setStateAndEmitCharacter(state, chr);
                break;
            default:
                if (Common.isUpperOrLowerCaseASCIILetter(chr)) {
                    tokenizer.appendToTemporaryBuffer(chr);
                    tokenizer.emitCharacter(chr);
                } else {
                    tokenizer.setState(SCRIPT_DATA_DOUBLE_ESCAPED_STATE);
                    processedInputStream.reconsume(chr);
                }
                break;
        }
    }
    //endregion

    //region TokenizerPlainAndRawTextStates

    // ----

    private static void handlePlainTextState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.emitCharacter(Characters.REPLACEMENT_CHARACTER);
                break;
            case Characters.EOF:
                tokenizer.emitEOF();
                break;
            default:
                int previousInsertionMode = tokenizer.getTokenHandlerInsertionMode();
                tokenizer.emitCharacter(chr);
                int currentInsertionMode = tokenizer.getTokenHandlerInsertionMode();
                ResizableCharBuilder textNode = tokenizer.getTokenHandlerInsertCharacterPreviousTextNode();
                if (tokenizer.state == PLAINTEXT_STATE && previousInsertionMode == currentInsertionMode && textNode != null) {
                    int internalChr = processedInputStream.readUntil(textNode, false, false, null);
                    switch (internalChr) {
                        case Characters.NULL:
                            tokenizer.emitParseError();
                            tokenizer.emitCharacter(Characters.REPLACEMENT_CHARACTER);
                            return;
                        case Characters.EOF:
                            tokenizer.emitEOF();
                            return;
                        default:
                            break;
                    }
                }
                break;
        }
    }

    // ----

    private static void handleRawtextState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.LESSTHAN_SIGN:
                tokenizer.setState(RAWTEXT_LESS_THAN_SIGN_STATE);
                break;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.emitCharacter(Characters.REPLACEMENT_CHARACTER);
                break;
            case Characters.EOF:
                tokenizer.emitEOF();
                break;
            default:
                int previousInsertionMode = tokenizer.getTokenHandlerInsertionMode(); // optim
                tokenizer.emitCharacter(chr);
                // vvv optimization vvv
                int currentInsertionMode = tokenizer.getTokenHandlerInsertionMode();
                ResizableCharBuilder textNode = tokenizer.getTokenHandlerInsertCharacterPreviousTextNode();
                if (tokenizer.state == RAWTEXT_STATE && previousInsertionMode == currentInsertionMode && textNode != null) {
                    int internalChr = processedInputStream.readUntil(textNode, false, true, null);
                    switch (internalChr) {
                        case Characters.LESSTHAN_SIGN:
                            tokenizer.setState(RAWTEXT_LESS_THAN_SIGN_STATE);
                            return;
                        case Characters.NULL:
                            tokenizer.emitParseError();
                            tokenizer.emitCharacter(Characters.REPLACEMENT_CHARACTER);
                            return;
                        case Characters.EOF:
                            tokenizer.emitEOF();
                            return;
                        default:
                            break;
                    }
                }
                break;
        }
    }

    private static void handleRawTextLessThanSignState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        if (chr == Characters.SOLIDUS) {
            tokenizer.createTemporaryBuffer();
            tokenizer.setState(RAWTEXT_END_TAG_OPEN_STATE);
        } else {
            tokenizer.setStateAndEmitCharacter(RAWTEXT_STATE, Characters.LESSTHAN_SIGN);
            processedInputStream.reconsume(chr);
        }
    }

    private static void handleRawTextEndTagOpenState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        if (Common.isUpperOrLowerCaseASCIILetter(chr)) {
            tokenizer.newEndTokenTag();
            tokenizer.appendCurrentTagToken(chr);
            tokenizer.appendToTemporaryBuffer(chr);
            tokenizer.setState(RAWTEXT_END_TAG_NAME_STATE);
        } else {
            tokenizer.setStateAndEmitCharacter(RAWTEXT_STATE, Characters.LESSTHAN_SIGN);
            tokenizer.emitCharacter(Characters.SOLIDUS);
            processedInputStream.reconsume(chr);
        }
    }

    private static void handleRawTextEndTagNameState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE:
                if (tokenizer.isAppropriateEndTagToken()) {
                    tokenizer.setState(BEFORE_ATTRIBUTE_NAME_STATE);
                } else {
                    anythingElseRawTextEndTagNameState(tokenizer, processedInputStream, chr);
                }
                break;
            case Characters.SOLIDUS:
                if (tokenizer.isAppropriateEndTagToken()) {
                    tokenizer.setState(SELF_CLOSING_START_TAG_STATE);
                } else {
                    anythingElseRawTextEndTagNameState(tokenizer, processedInputStream, chr);
                }
                break;
            case Characters.GREATERTHAN_SIGN:
                if (tokenizer.isAppropriateEndTagToken()) {
                    tokenizer.setState(DATA_STATE);
                    // TODO: check attributes???
                    tokenizer.emitTagToken();
                } else {
                    anythingElseRawTextEndTagNameState(tokenizer, processedInputStream, chr);
                }
                break;
            default:
                if (Common.isUpperOrLowerCaseASCIILetter(chr)) {
                    tokenizer.appendCurrentTagToken(chr);
                    tokenizer.appendToTemporaryBuffer(chr);
                } else {
                    anythingElseRawTextEndTagNameState(tokenizer, processedInputStream, chr);
                }
                break;
        }
    }

    private static void anythingElseRawTextEndTagNameState(Tokenizer tokenizer, ProcessedInputStream processedInputStream, int chr) {
        tokenizer.setStateAndEmitCharacter(RAWTEXT_STATE, Characters.LESSTHAN_SIGN);
        tokenizer.emitCharacter(Characters.SOLIDUS);

        tokenizer.emitTemporaryBufferAsCharacters();

        processedInputStream.reconsume(chr);
    }

    //endregion

    //region TokenizerMarkupDeclarationState
    private static void handleMarkupDeclarationOpenState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int[] chars = new int[7];

        chars[0] = processedInputStream.peekNextInputCharacter(1);
        chars[1] = processedInputStream.peekNextInputCharacter(2);

        if (chars[0] == Characters.HYPHEN_MINUS && chars[1] == Characters.HYPHEN_MINUS) {
            processedInputStream.consume(2);
            tokenizer.createNewCommentToken();
            tokenizer.setState(COMMENT_START_STATE);
        } else {
            chars[2] = processedInputStream.peekNextInputCharacter(3);
            chars[3] = processedInputStream.peekNextInputCharacter(4);
            chars[4] = processedInputStream.peekNextInputCharacter(5);
            chars[5] = processedInputStream.peekNextInputCharacter(6);
            chars[6] = processedInputStream.peekNextInputCharacter(7);

            if (Common.matchCharsCaseInsensitive(Common.DOCTYPE, chars)) {
                processedInputStream.consume(7);
                tokenizer.setState(DOCTYPE_STATE);

            } else if (tokenizer.getAdjustedCurrentNode() != null && //
                    Node.NAMESPACE_HTML_ID != tokenizer.getAdjustedCurrentNode().namespaceID && //
                    Arrays.equals(CDATA, chars)) {

                processedInputStream.consume(7);
                tokenizer.setState(CDATA_SECTION_STATE);

            } else {
                tokenizer.createNewCommentToken();
                tokenizer.emitParseErrorAndSetState(BOGUS_COMMENT_STATE);
            }
        }
    }

    private static final int[] CDATA = new int[] {'[', 'C', 'D', 'A', 'T', 'A', '['}; //"[CDATA[".toCharArray();

    //endregion

    //region TokenizerDoctypeStates
    private static void handleDoctypeState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE:
                tokenizer.setState(BEFORE_DOCTYPE_NAME_STATE);
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.createNewDoctypeToken();
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.emitDoctypeToken(null, null, null);
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.emitParseErrorAndSetState(BEFORE_DOCTYPE_NAME_STATE);
                processedInputStream.reconsume(chr);
                break;
        }
    }

    private static void handleBeforeDoctypeNameState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE:
                // ignore
                break;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.createNewDoctypeToken();
                tokenizer.appendDoctypeNameCharacter(Characters.REPLACEMENT_CHARACTER);
                tokenizer.setState(DOCTYPE_NAME_STATE);
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.emitParseError();
                tokenizer.createNewDoctypeToken();
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.setState(DATA_STATE);
                tokenizer.emitDoctypeToken(null, null, null);
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.createNewDoctypeToken();
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.emitDoctypeToken(null, null, null);
                processedInputStream.reconsume(chr);
                break;
            default:
                if (Common.isUpperCaseASCIILetter(chr)) {
                    tokenizer.createNewDoctypeToken();
                    tokenizer.appendDoctypeNameCharacter(chr + 0x0020);
                    tokenizer.setState(DOCTYPE_NAME_STATE);
                } else {
                    tokenizer.createNewDoctypeToken();
                    tokenizer.appendDoctypeNameCharacter(chr);
                    tokenizer.setState(DOCTYPE_NAME_STATE);
                }
                break;
        }
    }

    private static void handleDoctypeNameState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE:
                tokenizer.setState(AFTER_DOCTYPE_NAME_STATE);
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.setState(DATA_STATE);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), null, null);
                break;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.appendDoctypeNameCharacter(Characters.REPLACEMENT_CHARACTER);
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), null, null);
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.appendDoctypeNameCharacter(chr);
                break;
        }
    }

    private static void handleAfterDoctypeNameState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE:
                // ignore
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.setState(DATA_STATE);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), null, null);
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), null, null);
                processedInputStream.reconsume(chr);
                break;
            default:
                int[] sixChars = new int[]{
                        chr,
                        processedInputStream.peekNextInputCharacter(1),
                        processedInputStream.peekNextInputCharacter(2),
                        processedInputStream.peekNextInputCharacter(3),
                        processedInputStream.peekNextInputCharacter(4),
                        processedInputStream.peekNextInputCharacter(5)
                };
                if (Common.matchCharsCaseInsensitive(Common.PUBLIC, sixChars)) {
                    processedInputStream.consume(5);
                    tokenizer.setState(AFTER_DOCTYPE_PUBLIC_KEYWORD_STATE);
                } else if (Common.matchCharsCaseInsensitive(Common.SYSTEM, sixChars)) {
                    processedInputStream.consume(5);
                    tokenizer.setState(AFTER_DOCTYPE_SYSTEM_KEYWORD_STATE);
                } else {
                    tokenizer.emitParseError();
                    tokenizer.setDoctypeForceQuirksFlag(true);
                    tokenizer.setState(BOGUS_DOCTYPE_STATE);
                }
                break;
        }
    }

    private static void handleAfterDoctypePublicKeywordState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE:
                tokenizer.setState(BEFORE_DOCTYPE_PUBLIC_IDENTIFIER_STATE);
                break;
            case Characters.QUOTATION_MARK:
                tokenizer.emitParseError();
                tokenizer.createDoctypePublicIdentifier();
                tokenizer.setState(DOCTYPE_PUBLIC_IDENTIFIER_DOUBLE_QUOTED_STATE);
                break;
            case Characters.APOSTROPHE:
                tokenizer.emitParseError();
                tokenizer.createDoctypePublicIdentifier();
                tokenizer.setState(DOCTYPE_PUBLIC_IDENTIFIER_SINGLE_QUOTED_STATE);
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.emitParseError();
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.setState(DATA_STATE);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), null, null);
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), null, null);
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.emitParseError();
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.setState(BOGUS_DOCTYPE_STATE);
                break;
        }
    }

    private static void handleBeforeDoctypePublicIdentifierState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE:
                // ignore
                break;
            case Characters.QUOTATION_MARK:
                tokenizer.createDoctypePublicIdentifier();
                tokenizer.setState(DOCTYPE_PUBLIC_IDENTIFIER_DOUBLE_QUOTED_STATE);
                break;
            case Characters.APOSTROPHE:
                tokenizer.createDoctypePublicIdentifier();
                tokenizer.setState(DOCTYPE_PUBLIC_IDENTIFIER_SINGLE_QUOTED_STATE);
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.emitParseError();
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.setState(DATA_STATE);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), null, null);
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), null, null);
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.emitParseError();
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.setState(BOGUS_DOCTYPE_STATE);
                break;
        }
    }

    private static void handleDoctypePublicIdentifierDoubleQuotedState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.QUOTATION_MARK:
                tokenizer.setState(AFTER_DOCTYPE_PUBLIC_IDENTIFIER_STATE);
                break;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.appendDoctypePublicIdentifier(Characters.REPLACEMENT_CHARACTER);
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.emitParseError();
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.setState(DATA_STATE);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), tokenizer.getDoctypePublicIdentifier(), null);
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), tokenizer.getDoctypePublicIdentifier(), null);
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.appendDoctypePublicIdentifier(chr);
                break;
        }
    }

    private static void handleDoctypePublicIdentifierSingleQuotedState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.APOSTROPHE:
                tokenizer.setState(AFTER_DOCTYPE_PUBLIC_IDENTIFIER_STATE);
                break;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.appendDoctypePublicIdentifier(Characters.REPLACEMENT_CHARACTER);
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.emitParseError();
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.setState(DATA_STATE);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), tokenizer.getDoctypePublicIdentifier(), null);
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), tokenizer.getDoctypePublicIdentifier(), null);
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.appendDoctypePublicIdentifier(chr);
                break;
        }
    }

    private static void handleAfterDoctypePublicIdentifierState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE:
                tokenizer.setState(BETWEEN_DOCTYPE_PUBLIC_AND_SYSTEM_IDENTIFIERS_STATE);
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.setState(DATA_STATE);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), tokenizer.getDoctypePublicIdentifier(), null);
                break;
            case Characters.QUOTATION_MARK:
                tokenizer.emitParseError();
                tokenizer.createDoctypeSystemIdentifier();
                tokenizer.setState(DOCTYPE_SYSTEM_IDENTIFIER_DOUBLE_QUOTED_STATE);
                break;
            case Characters.APOSTROPHE:
                tokenizer.emitParseError();
                tokenizer.createDoctypeSystemIdentifier();
                tokenizer.setState(DOCTYPE_SYSTEM_IDENTIFIER_SINGLE_QUOTED_STATE);
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), tokenizer.getDoctypePublicIdentifier(), null);
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.emitParseError();
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.setState(BOGUS_DOCTYPE_STATE);
                break;
        }
    }

    private static void handleBetweenDoctypePublicAndSystemIdentifiersState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE:
                // ignore
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.setState(DATA_STATE);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), tokenizer.getDoctypePublicIdentifier(), null);
                break;
            case Characters.QUOTATION_MARK:
                tokenizer.createDoctypeSystemIdentifier();
                tokenizer.setState(DOCTYPE_SYSTEM_IDENTIFIER_DOUBLE_QUOTED_STATE);
                break;
            case Characters.APOSTROPHE:
                tokenizer.createDoctypeSystemIdentifier();
                tokenizer.setState(DOCTYPE_SYSTEM_IDENTIFIER_SINGLE_QUOTED_STATE);
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), tokenizer.getDoctypePublicIdentifier(), null);
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.emitParseError();
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.setState(BOGUS_DOCTYPE_STATE);
                break;
        }
    }

    private static void handleAfterDoctypeSystemKeywordState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE:
                tokenizer.setState(BEFORE_DOCTYPE_SYSTEM_IDENTIFIER_STATE);
                break;
            case Characters.QUOTATION_MARK:
                tokenizer.emitParseError();
                tokenizer.createDoctypeSystemIdentifier();
                tokenizer.setState(DOCTYPE_SYSTEM_IDENTIFIER_DOUBLE_QUOTED_STATE);
                break;
            case Characters.APOSTROPHE:
                tokenizer.emitParseError();
                tokenizer.createDoctypeSystemIdentifier();
                tokenizer.setState(DOCTYPE_SYSTEM_IDENTIFIER_SINGLE_QUOTED_STATE);
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.emitParseError();
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.setState(DATA_STATE);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), tokenizer.getDoctypePublicIdentifier(), null);
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), tokenizer.getDoctypePublicIdentifier(), null);
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.emitParseError();
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.setState(BOGUS_DOCTYPE_STATE);
                break;
        }
    }

    private static void handleBeforeDoctypeSystemIdentifierState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE:
                // ignore
                break;

            case Characters.QUOTATION_MARK:
                tokenizer.createDoctypeSystemIdentifier();
                tokenizer.setState(DOCTYPE_SYSTEM_IDENTIFIER_DOUBLE_QUOTED_STATE);
                break;
            case Characters.APOSTROPHE:
                tokenizer.createDoctypeSystemIdentifier();
                tokenizer.setState(DOCTYPE_SYSTEM_IDENTIFIER_SINGLE_QUOTED_STATE);
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.emitParseError();
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.setState(DATA_STATE);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), tokenizer.getDoctypePublicIdentifier(), null);
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), tokenizer.getDoctypePublicIdentifier(), null);
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.emitParseError();
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.setState(BOGUS_DOCTYPE_STATE);
                break;
        }
    }

    private static void handleDoctypeSystemIdentifierDoubleQuotedState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.QUOTATION_MARK:
                tokenizer.setState(AFTER_DOCTYPE_SYSTEM_IDENTIFIER_STATE);
                break;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.appendDoctypeSystemIdentifierCharacter(Characters.REPLACEMENT_CHARACTER);
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.emitParseError();
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.setState(DATA_STATE);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), tokenizer.getDoctypePublicIdentifier(), tokenizer.getDoctypeSystemIdentifier());
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), tokenizer.getDoctypePublicIdentifier(), tokenizer.getDoctypeSystemIdentifier());
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.appendDoctypeSystemIdentifierCharacter(chr);
                break;
        }
    }

    private static void handleDoctypeSystemIdentifierSingleQuotedState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.APOSTROPHE:
                tokenizer.setState(AFTER_DOCTYPE_SYSTEM_IDENTIFIER_STATE);
                break;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.appendDoctypeSystemIdentifierCharacter(Characters.REPLACEMENT_CHARACTER);
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.emitParseError();
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.setState(DATA_STATE);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), tokenizer.getDoctypePublicIdentifier(), tokenizer.getDoctypeSystemIdentifier());
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), tokenizer.getDoctypePublicIdentifier(), tokenizer.getDoctypeSystemIdentifier());
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.appendDoctypeSystemIdentifierCharacter(chr);
                break;
        }
    }

    private static void handleAfterDoctypeSystemIdentifierState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE:
                // ignore
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.setState(DATA_STATE);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), tokenizer.getDoctypePublicIdentifier(), tokenizer.getDoctypeSystemIdentifier());
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.setDoctypeForceQuirksFlag(true);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), tokenizer.getDoctypePublicIdentifier(), tokenizer.getDoctypeSystemIdentifier());
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.emitParseErrorAndSetState(BOGUS_DOCTYPE_STATE);
                break;
        }
    }

    private static void handleBogusDoctypeState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.GREATERTHAN_SIGN:
                tokenizer.setState(DATA_STATE);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), tokenizer.getDoctypePublicIdentifier(), tokenizer.getDoctypeSystemIdentifier());
                break;
            case Characters.EOF:
                tokenizer.setState(DATA_STATE);
                tokenizer.emitDoctypeToken(tokenizer.getDoctypeNameToken(), tokenizer.getDoctypePublicIdentifier(), tokenizer.getDoctypeSystemIdentifier());
                processedInputStream.reconsume(chr);
                break;
            default:
                // ignore
                break;
        }
    }
    //endregion

    //region TokenizerCommentStates
    private static void handleCommentStartState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.HYPHEN_MINUS:
                tokenizer.setState(COMMENT_START_DASH_STATE);
                break;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.appendCommentCharacter(Characters.REPLACEMENT_CHARACTER);
                tokenizer.setState(COMMENT_STATE);
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.emitComment();
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.emitComment();
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.appendCommentCharacter(chr);
                tokenizer.setState(COMMENT_STATE);
                break;
        }
    }

    private static void handleCommentStartDashState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.HYPHEN_MINUS:
                tokenizer.setState(COMMENT_END_STATE);
                break;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.appendCommentCharacter(Characters.HYPHEN_MINUS, Characters.REPLACEMENT_CHARACTER);
                tokenizer.setState(COMMENT_STATE);
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.emitComment();
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.emitComment();
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.appendCommentCharacter(Characters.HYPHEN_MINUS, chr);
                tokenizer.setState(COMMENT_STATE);
                break;
        }
    }

    private static void handleCommentState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.readUntilComment(tokenizer.commentToken);
        switch (chr) {
            case Characters.HYPHEN_MINUS:
                tokenizer.setState(COMMENT_END_DASH_STATE);
                return;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.appendCommentCharacter(Characters.REPLACEMENT_CHARACTER);
                return;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.emitComment();
                processedInputStream.reconsume(chr);
                return;
            default:
                break;
        }
    }

    private static void handleCommentEndDashState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.HYPHEN_MINUS:
                tokenizer.setState(COMMENT_END_STATE);
                break;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.appendCommentCharacter(Characters.HYPHEN_MINUS, Characters.REPLACEMENT_CHARACTER);
                tokenizer.setState(COMMENT_STATE);
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.emitComment();
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.appendCommentCharacter(Characters.HYPHEN_MINUS, chr);
                tokenizer.setState(COMMENT_STATE);
                break;
        }
    }

    private static void handleCommentEndState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.GREATERTHAN_SIGN:
                tokenizer.setState(DATA_STATE);
                tokenizer.emitComment();
                break;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.appendCommentCharacter(Characters.HYPHEN_MINUS, Characters.HYPHEN_MINUS);
                tokenizer.appendCommentCharacter(Characters.REPLACEMENT_CHARACTER);
                tokenizer.setState(COMMENT_STATE);
                break;
            case Characters.EXCLAMATION_MARK:
                tokenizer.emitParseErrorAndSetState(COMMENT_END_BANG_STATE);
                break;
            case Characters.HYPHEN_MINUS:
                tokenizer.emitParseError();
                tokenizer.appendCommentCharacter(Characters.HYPHEN_MINUS);
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.emitComment();
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.emitParseError();
                tokenizer.appendCommentCharacter(Characters.HYPHEN_MINUS, Characters.HYPHEN_MINUS);
                tokenizer.appendCommentCharacter(chr);
                tokenizer.setState(COMMENT_STATE);
                break;
        }

    }

    private static void handleCommentEndBangState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.HYPHEN_MINUS:
                tokenizer.appendCommentCharacter(Characters.HYPHEN_MINUS, Characters.HYPHEN_MINUS);
                tokenizer.appendCommentCharacter(Characters.EXCLAMATION_MARK);
                tokenizer.setState(COMMENT_END_DASH_STATE);
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.setState(DATA_STATE);
                tokenizer.emitComment();
                break;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.appendCommentCharacter(Characters.HYPHEN_MINUS, Characters.HYPHEN_MINUS);
                tokenizer.appendCommentCharacter(Characters.EXCLAMATION_MARK, Characters.REPLACEMENT_CHARACTER);
                tokenizer.setState(COMMENT_STATE);
                break;
            case Characters.EOF:
                tokenizer.emitParseError();
                tokenizer.emitComment();
                tokenizer.setState(DATA_STATE);
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.appendCommentCharacter(Characters.HYPHEN_MINUS, Characters.HYPHEN_MINUS);
                tokenizer.appendCommentCharacter(Characters.EXCLAMATION_MARK, chr);
                tokenizer.setState(COMMENT_STATE);
                break;
        }
    }

    private static void handleBogusCommentState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        ResizableCharBuilder sb = tokenizer.commentToken;
        boolean continueProcess = true;
        while (continueProcess) {
            int chr = processedInputStream.getNextInputCharacterAndConsume();
            switch (chr) {
                case Characters.GREATERTHAN_SIGN:
                    continueProcess = false;
                    break;
                case Characters.EOF:
                    continueProcess = false;
                    processedInputStream.reconsume(chr);
                    break;
                case Characters.NULL:
                    sb.append(Characters.REPLACEMENT_CHARACTER);
                    break;
                default:
                    sb.append((char) chr);
                    break;
            }
        }
        tokenizer.emitComment(sb);

        tokenizer.setState(DATA_STATE);
    }
    //endregion

    //region TokenizerCharacterReference
    private static char[] consumeCharacterReference(int additionalCharacter, boolean inAttribute, ProcessedInputStream processedInputStream, Tokenizer tokenHandler) {
        //
        if(!tokenHandler.transformEntities) {
            return null;
        }
        //

        int chr = processedInputStream.peekNextInputCharacter(1);

        if (additionalCharacter != -1 && additionalCharacter == chr) {
            return null;
        }

        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.SPACE,
                 Characters.LESSTHAN_SIGN, Characters.AMPERSAND, Characters.EOF:
                return null;
            case Characters.NUMBER_SIGN: {
                // parseNumberSign
                processedInputStream.consume();
                int nextChar = processedInputStream.peekNextInputCharacter(1);
                if (nextChar == 'x' || nextChar == 'X') {
                    return parseHexSection(processedInputStream, tokenHandler, nextChar);
                } else {
                    return parseDecSection(processedInputStream, tokenHandler);
                }
            }
            default:
                return parseEntity(inAttribute, processedInputStream, tokenHandler/*, chr*/);
        }
    }

    private static char[] parseEntity(boolean inAttribute, ProcessedInputStream processedInputStream, Tokenizer tokenHandler/*, int chr*/) {
        int matchedCount = 0;
        int currentPrefix = EntitiesPrefix.ROOT;
        // longest complete entity seen while consuming the characters, the walk may continue
        // further than the longest match (ex: &notin without ';' matches &not)
        int completePrefix = EntitiesPrefix.NO_NODE;
        int completePrefixLength = 0;
        tokenHandler.characterReferenceTmpBuffer.reset();
        ResizableCharBuilder tentativelyMatched = tokenHandler.characterReferenceTmpBuffer;

        for (;;) {
            int next = processedInputStream.peekNextInputCharacter(matchedCount + 1);
            if (next != Characters.EOF) {
                tentativelyMatched.append((char) next);
            }
            int tmpPrefix = EntitiesPrefix.getNode(currentPrefix, (char) next);
            if (tmpPrefix == EntitiesPrefix.NO_NODE) {
                break;
            }
            currentPrefix = tmpPrefix;
            matchedCount++;
            if (EntitiesPrefix.isComplete(currentPrefix)) {
                completePrefix = currentPrefix;
                completePrefixLength = matchedCount;
            }
        }

        if (completePrefix != EntitiesPrefix.NO_NODE) {
            // completePrefixLength is the number of chars of the entity name: none of them has
            // been consumed yet
            if (inAttribute) {
                return handleCompleteEntityInAttribute(processedInputStream, tokenHandler, completePrefix, completePrefixLength);
            } else {
                return handleCompleteEntityNotInAttribute(processedInputStream, tokenHandler, completePrefix, completePrefixLength);
            }
        } else {
            // handleUncompleteEntity
            // If no match can be made, then no characters are consumed, and
            // nothing is returned.
            // In this case, if the characters after the U+0026 AMPERSAND
            // character (&) consist of a sequence of one or more
            // alphanumeric ASCII characters
            // followed by a U+003B SEMICOLON character (;), then this is a
            // parse error.

            int tentativelyMatchedLength = tentativelyMatched.pos();
            boolean emitParseError = tentativelyMatchedLength > 1 && tentativelyMatched.at(tentativelyMatchedLength - 1) == Characters.SEMICOLON;
            if (emitParseError) {
                for (int i = 0; emitParseError && i < tentativelyMatchedLength - 1; i++) {
                    emitParseError = Common.isAlphaNumericASCII(tentativelyMatched.at(i));
                }
            }

            if (emitParseError) {
                tokenHandler.emitParseError();
            }
            return null;
        }
    }



    private static char[] handleCompleteEntityNotInAttribute(ProcessedInputStream processedInputStream,
                                                             Tokenizer tokenHandler,
                                                             int currentPrefix,
                                                             int entityMatchedLength) {
        if (EntitiesPrefix.lastChar(currentPrefix) != Characters.SEMICOLON) {
            tokenHandler.emitParseError();
        }

        processedInputStream.consume(entityMatchedLength);
        return EntitiesPrefix.chars(currentPrefix);
    }

    private static char[] handleCompleteEntityInAttribute(ProcessedInputStream processedInputStream,
                                                          Tokenizer tokenHandler,
                                                          int currentPrefix,
                                                          int entityMatchedLength) {
        if (EntitiesPrefix.lastChar(currentPrefix) != Characters.SEMICOLON) {
            int nextCharacterAfterMatchedEntity = processedInputStream.peekNextInputCharacter(entityMatchedLength + 1);
            if (Common.isAlphaNumericASCII(nextCharacterAfterMatchedEntity)) {
                return null;
            } else if (Characters.EQUALS_SIGN == nextCharacterAfterMatchedEntity) {
                tokenHandler.emitParseError();
                return null;
            } else {
                return handleCompleteEntityNotInAttribute(processedInputStream, tokenHandler, currentPrefix, entityMatchedLength);
            }

        } else {
            processedInputStream.consume(entityMatchedLength);
            return EntitiesPrefix.chars(currentPrefix);
        }
    }

    private static char[] parseDecSection(ProcessedInputStream processedInputStream, Tokenizer tokenHandler) {

        int matchedCount = 0;
        tokenHandler.characterReferenceTmpBuffer.reset();
        //ResizableCharBuilder sb = new ResizableCharBuilder();
        ResizableCharBuilder sb = tokenHandler.characterReferenceTmpBuffer;

        for (;;) {
            int nextPossibleHexDigit = processedInputStream.peekNextInputCharacter(matchedCount + 1);
            if (Common.isASCIIDigit(nextPossibleHexDigit)) {
                sb.append((char) nextPossibleHexDigit);
                matchedCount++;
            } else {
                break;
            }
        }

        if (matchedCount == 0) {
            // this handle the EOF too it seems
            processedInputStream.reconsume('#'); // #
            tokenHandler.emitParseError();
            return null;
        } else {
            processedInputStream.consume(matchedCount);
            if (Characters.SEMICOLON == processedInputStream.peekNextInputCharacter(1)) {
                processedInputStream.consume();
            } else {
                tokenHandler.emitParseError();
            }
            try {
                return numberToChars(tokenHandler, sb, 10);
            } catch (NumberFormatException nfe) {
                // greater than Int
                tokenHandler.emitParseError();
                return REPLACEMENT_CHARACTERS_CHARS;
            }
        }
    }

    private static char[] parseHexSection(ProcessedInputStream processedInputStream, Tokenizer tokenHandler, int prevChar) {

        processedInputStream.consume();

        int matchedCount = 0;
        tokenHandler.characterReferenceTmpBuffer.reset();

        ResizableCharBuilder sb = tokenHandler.characterReferenceTmpBuffer;

        for (;;) {
            int nextPossibleHexDigit = processedInputStream.peekNextInputCharacter(matchedCount + 1);
            if (Common.isASCIIHexDigit(nextPossibleHexDigit)) {
                sb.append((char) nextPossibleHexDigit);
                matchedCount++;
            } else {
                break;
            }
        }

        if (matchedCount == 0) {
            processedInputStream.reconsume(prevChar);
            processedInputStream.reconsume('#');// # and x|X
            tokenHandler.emitParseError();
            return null;
        } else {
            processedInputStream.consume(matchedCount);
            if (Characters.SEMICOLON == processedInputStream.peekNextInputCharacter(1)) {
                processedInputStream.consume();
            } else {
                tokenHandler.emitParseError();
            }
            try {
                return numberToChars(tokenHandler, sb, 16);
            } catch (NumberFormatException nfe) {
                // greater than Int
                tokenHandler.emitParseError();
                return REPLACEMENT_CHARACTERS_CHARS;
            }
        }
    }

    private static char[] numberToChars(Tokenizer tokenHandler, ResizableCharBuilder sb, int radix) {
        int parsedInt = Integer.parseInt(sb.toString(), radix);

        final int characterReferenceInSubstitutionTable = isCharacterReferenceSubstitutionTable(parsedInt);

        if (characterReferenceInSubstitutionTable != -1) {
            tokenHandler.emitParseError();
            return Character.toChars(characterReferenceInSubstitutionTable);
        } else if ((parsedInt >= 0xD800 && parsedInt <= 0xDFFF) || parsedInt > 0x10FFFF) {
            tokenHandler.emitParseError();
            return REPLACEMENT_CHARACTERS_CHARS;
        } else {
            if (isCharacterReferenceInvalid(parsedInt)) {
                tokenHandler.emitParseError();
            }
            return Character.toChars(parsedInt);
        }
    }

    // already sorted, can use binarySearch on it
    static final int[] invalidCharacterReference = new int[] { 0x000B, 0xFFFE, 0xFFFF, 0x1FFFE, 0x1FFFF, 0x2FFFE, 0x2FFFF, 0x3FFFE, 0x3FFFF, 0x4FFFE, 0x4FFFF, 0x5FFFE,
            0x5FFFF, 0x6FFFE, 0x6FFFF, 0x7FFFE, 0x7FFFF, 0x8FFFE, 0x8FFFF, 0x9FFFE, 0x9FFFF, 0xAFFFE, 0xAFFFF, 0xBFFFE, 0xBFFFF, 0xCFFFE, 0xCFFFF, 0xDFFFE, 0xDFFFF, 0xEFFFE,
            0xEFFFF, 0xFFFFE, 0xFFFFF, 0x10FFFE, 0x10FFFF };

    private static boolean isCharacterReferenceInvalid(int chr) {
        return (chr >= 0x0001 && chr <= 0x0008) || (chr >= 0x000D && chr <= 0x001F) || (chr >= 0x007F && chr <= 0x009F) || (chr >= 0xFDD0 && chr <= 0xFDEF)
                || Arrays.binarySearch(invalidCharacterReference, chr) > -1;
    }

    /*
     * Return -1 if it's not in the table, else the new value
     */
    private static int isCharacterReferenceSubstitutionTable(int chr) {
        if (chr == 0x00) {
            return Characters.REPLACEMENT_CHARACTER;
        }
        return chr >= 0x80 && chr <= 0x9F ? charRefSubTable[chr - 0x80] : -1;
    }

    /*
     * Substitution values for the 0x80-0x9F range, the only one with substitutions
     * (0x00 is handled separately). -1 means no substitution.
     */
    private static final int[] charRefSubTable = { //
            /* 0x80 */ Characters.EURO_SIGN, //
            /* 0x81 */ -1, //
            /* 0x82 */ Characters.SINGLE_LOW_9_QUOTATION_MARK, //
            /* 0x83 */ Characters.LATIN_SMALL_LETTER_F_WITH_HOOK, //
            /* 0x84 */ Characters.DOUBLE_LOW_9_QUOTATION_MARK, //
            /* 0x85 */ Characters.HORIZONTAL_ELLIPSIS, //
            /* 0x86 */ Characters.DAGGER, //
            /* 0x87 */ Characters.DOUBLE_DAGGER, //
            /* 0x88 */ Characters.MODIFIER_LETTER_CIRCUMFLEX_ACCENT, //
            /* 0x89 */ Characters.PER_MILLE_SIGN, //
            /* 0x8A */ Characters.LATIN_CAPITAL_LETTER_S_WITH_CARON, //
            /* 0x8B */ Characters.SINGLE_LEFT_POINTING_ANGLE_QUOTATION_MARK, //
            /* 0x8C */ Characters.LATIN_CAPITAL_LIGATURE_OE, //
            /* 0x8D */ -1, //
            /* 0x8E */ Characters.LATIN_CAPITAL_LETTER_Z_WITH_CARON, //
            /* 0x8F */ -1, //
            /* 0x90 */ -1, //
            /* 0x91 */ Characters.LEFT_SINGLE_QUOTATION_MARK, //
            /* 0x92 */ Characters.RIGHT_SINGLE_QUOTATION_MARK, //
            /* 0x93 */ Characters.LEFT_DOUBLE_QUOTATION_MARK, //
            /* 0x94 */ Characters.RIGHT_DOUBLE_QUOTATION_MARK, //
            /* 0x95 */ Characters.BULLET, //
            /* 0x96 */ Characters.EN_DASH, //
            /* 0x97 */ Characters.EM_DASH, //
            /* 0x98 */ Characters.SMALL_TILDE, //
            /* 0x99 */ Characters.TRADE_MARK_SIGN, //
            /* 0x9A */ Characters.LATIN_SMALL_LETTER_S_WITH_CARON, //
            /* 0x9B */ Characters.SINGLE_RIGHT_POINTING_ANGLE_QUOTATION_MARK, //
            /* 0x9C */ Characters.LATIN_SMALL_LIGATURE_OE, //
            /* 0x9D */ -1, //
            /* 0x9E */ Characters.LATIN_SMALL_LETTER_Z_WITH_CARON, //
            /* 0x9F */ Characters.LATIN_CAPITAL_LETTER_Y_WITH_DIAERESIS };
    //endregion

    //region TokenizerCDataSectionAndDataState
    private static void handleDataState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.EOF:
                tokenizer.emitEOF();
                break;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.emitCharacter(chr);
                break;
            case Characters.AMPERSAND:
                tokenizer.setState(CHARACTER_REFERENCE_IN_DATA_STATE);
                break;
            case Characters.LESSTHAN_SIGN:
                tokenizer.setState(TAG_OPEN_STATE);
                break;
            default:
                int previousInsertionMode = tokenizer.getTokenHandlerInsertionMode(); // optim
                tokenizer.emitCharacter(chr);
                // vvv optimization vvv
                int currentInsertionMode = tokenizer.getTokenHandlerInsertionMode();
                ResizableCharBuilder textNode = tokenizer.getTokenHandlerInsertCharacterPreviousTextNode();
                if (tokenizer.state == DATA_STATE && previousInsertionMode == currentInsertionMode
                        && (currentInsertionMode == TreeConstructor.IM_IN_BODY || currentInsertionMode == TreeConstructor.IM_IN_CELL)
                        && tokenizer.isTokenHandlerInHtmlContent() && textNode != null) {

                    int internalChr = processedInputStream.readUntil(textNode, true, true, tokenizer);
                    switch (internalChr) {
                        case Characters.EOF:
                            tokenizer.resetTokenHandlerInsertCharacterPreviousTextNode();
                            tokenizer.emitEOF();
                            return;
                        case Characters.NULL:
                            tokenizer.emitParseError();
                            tokenizer.emitCharacter(internalChr);
                            return;
                        case Characters.AMPERSAND:
                            tokenizer.resetTokenHandlerInsertCharacterPreviousTextNode();
                            tokenizer.setState(CHARACTER_REFERENCE_IN_DATA_STATE);
                            return;
                        case Characters.LESSTHAN_SIGN:
                            tokenizer.resetTokenHandlerInsertCharacterPreviousTextNode();
                            tokenizer.setState(TAG_OPEN_STATE);
                            return;
                        default:
                            break;
                    }

                }
                break;
        }
    }

    private static void handleCharacterReferenceInDataState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        tokenizer.setState(DATA_STATE);
        char[] chars = consumeCharacterReference(-1, false, processedInputStream, tokenizer);
        if (chars == null) {
            tokenizer.emitCharacter(Characters.AMPERSAND);
        } else {
            for (int c : chars) {
                tokenizer.emitCharacter(c);
            }
        }
    }

    // cdata

    private static void handleCDataSectionState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        tokenizer.setState(DATA_STATE);

        while (true) {

            if (processedInputStream.peekNextInputCharacter(1) == Characters.RIGHT_SQUARE_BRACKET
                    && processedInputStream.peekNextInputCharacter(2) == Characters.RIGHT_SQUARE_BRACKET
                    && processedInputStream.peekNextInputCharacter(3) == Characters.GREATERTHAN_SIGN) {
                processedInputStream.consume(3);
                return;
            } else {
                int curr = processedInputStream.peekNextInputCharacter(1);

                if (curr == Characters.EOF) {
                    return;
                } else {
                    processedInputStream.consume();
                    tokenizer.emitCharacter(curr);
                }
            }
        }
    }
    //endregion

    //region TokenizerAttributesState
    private static void handleBeforeAttributeNameState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE:
                // ignore
                break;
            case Characters.SOLIDUS:
                tokenizer.setState(SELF_CLOSING_START_TAG_STATE);
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.setState(DATA_STATE);
                tokenizer.addCurrentAttributeAndEmitToken();
                break;
            case Characters.NULL:
                tokenizer.emitParseErrorAndSetState(ATTRIBUTE_NAME_STATE);
                tokenizer.startNewAttributeAndAppendToName(Characters.REPLACEMENT_CHARACTER);
                break;
            case Characters.QUOTATION_MARK, Characters.APOSTROPHE, Characters.LESSTHAN_SIGN, Characters.EQUALS_SIGN:
                tokenizer.emitParseErrorAndSetState(ATTRIBUTE_NAME_STATE);
                tokenizer.startNewAttributeAndAppendToName(chr);
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.startNewAttributeAndAppendToName(chr);
                tokenizer.setState(ATTRIBUTE_NAME_STATE);
                break;
        }
    }

    private static void handleAttributeNameState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.readUntilAttributeName(tokenizer.currentAttributeName);
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE:
                tokenizer.setState(AFTER_ATTRIBUTE_NAME_STATE);
                return;
            case Characters.SOLIDUS:
                tokenizer.setState(SELF_CLOSING_START_TAG_STATE);
                return;
            case Characters.EQUALS_SIGN:
                tokenizer.setAttributeQuoteType(ATTRIBUTE_VALUE_UNQUOTED_STATE);
                tokenizer.setState(BEFORE_ATTRIBUTE_VALUE_STATE);
                return;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.setState(DATA_STATE);
                tokenizer.addCurrentAttributeAndEmitToken();
                return;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.appendCurrentAttributeName(Characters.REPLACEMENT_CHARACTER);
                return;
            case Characters.QUOTATION_MARK, Characters.APOSTROPHE, Characters.LESSTHAN_SIGN:
                tokenizer.emitParseError();
                tokenizer.appendCurrentAttributeName(chr);
                return;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                processedInputStream.reconsume(chr);
                return;
            default:
                break;
        }
    }

    private static void handleAfterAttributeNameState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE:
                // ignore
                break;
            case Characters.SOLIDUS:
                tokenizer.setState(SELF_CLOSING_START_TAG_STATE);
                break;
            case Characters.EQUALS_SIGN:
                tokenizer.setAttributeQuoteType(ATTRIBUTE_VALUE_UNQUOTED_STATE);
                tokenizer.setState(BEFORE_ATTRIBUTE_VALUE_STATE);
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.setState(DATA_STATE);
                //
                tokenizer.addCurrentAttributeAndEmitToken();
                //
                break;
            case Characters.NULL:
                tokenizer.emitParseErrorAndSetState(ATTRIBUTE_NAME_STATE);
                tokenizer.addCurrentAttributeInAttributes();
                tokenizer.startNewAttributeAndAppendToName(Characters.REPLACEMENT_CHARACTER);
                break;
            case Characters.QUOTATION_MARK, Characters.APOSTROPHE, Characters.LESSTHAN_SIGN:
                tokenizer.emitParseErrorAndSetState(ATTRIBUTE_NAME_STATE);
                tokenizer.addCurrentAttributeInAttributes();
                tokenizer.startNewAttributeAndAppendToName(chr);
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                processedInputStream.reconsume(chr);
                break;
            default:
                try {
                    tokenizer.addCurrentAttributeInAttributes();
                } catch (NullPointerException npe) {
                    // Duplicate close tag attributes
                    tokenizer.emitParseError();
                }
                tokenizer.startNewAttributeAndAppendToName(chr);
                tokenizer.setState(ATTRIBUTE_NAME_STATE);
                break;
        }
    }

    private static void handleBeforeAttributeValueState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE:
                // ignore
                break;
            case Characters.QUOTATION_MARK:
                tokenizer.setState(ATTRIBUTE_VALUE_DOUBLE_QUOTED_STATE);
                tokenizer.setAttributeQuoteType(ATTRIBUTE_VALUE_DOUBLE_QUOTED_STATE);
                break;
            case Characters.AMPERSAND:
                tokenizer.setState(ATTRIBUTE_VALUE_UNQUOTED_STATE);
                processedInputStream.reconsume(chr);
                break;
            case Characters.APOSTROPHE:
                tokenizer.setState(ATTRIBUTE_VALUE_SINGLE_QUOTED_STATE);
                tokenizer.setAttributeQuoteType(ATTRIBUTE_VALUE_SINGLE_QUOTED_STATE);
                break;
            case Characters.NULL:
                tokenizer.emitParseErrorAndSetState(ATTRIBUTE_VALUE_UNQUOTED_STATE);
                tokenizer.appendCurrentAttributeValue(Characters.REPLACEMENT_CHARACTER);
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                tokenizer.addCurrentAttributeAndEmitToken();
                break;
            case Characters.LESSTHAN_SIGN, Characters.EQUALS_SIGN, Characters.GRAVE_ACCENT:
                tokenizer.emitParseErrorAndSetState(ATTRIBUTE_VALUE_UNQUOTED_STATE);
                tokenizer.appendCurrentAttributeValue(chr);
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.setState(ATTRIBUTE_VALUE_UNQUOTED_STATE);
                tokenizer.appendCurrentAttributeValue(chr);
        }
    }

    private static void handleAttributeValueDoubleQuotedState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        // vvv optimization vvv, we try to append as much as possible

        int chr = processedInputStream.readUntilAttributeValue(tokenizer.currentAttributeValue, Characters.QUOTATION_MARK, true);
        switch (chr) {
            case Characters.QUOTATION_MARK:
                tokenizer.setState(AFTER_ATTRIBUTE_VALUE_QUOTED_STATE);
                return;
            case Characters.AMPERSAND:
                // save current state
                tokenizer.setPreviousState(ATTRIBUTE_VALUE_DOUBLE_QUOTED_STATE);
                //
                tokenizer.setState(CHARACTER_REFERENCE_IN_ATTRIBUTE_VALUE_STATE);
                tokenizer.additionalAllowedCharacter = Characters.QUOTATION_MARK;
                return;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.appendCurrentAttributeValue(Characters.REPLACEMENT_CHARACTER);
                return;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                processedInputStream.reconsume(chr);
                return;
        }
    }

    private static void handleAttributeValueSingleQuotedState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.readUntilAttributeValue(tokenizer.currentAttributeValue, Characters.APOSTROPHE, true);
        switch (chr) {
            case Characters.APOSTROPHE:
                tokenizer.setState(AFTER_ATTRIBUTE_VALUE_QUOTED_STATE);
                return;
            case Characters.AMPERSAND:
                // save current state
                tokenizer.setPreviousState(ATTRIBUTE_VALUE_SINGLE_QUOTED_STATE);
                //
                tokenizer.setState(CHARACTER_REFERENCE_IN_ATTRIBUTE_VALUE_STATE);
                tokenizer.additionalAllowedCharacter = Characters.APOSTROPHE;
                return;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.appendCurrentAttributeValue(Characters.REPLACEMENT_CHARACTER);
                return;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                processedInputStream.reconsume(chr);
                return;
            default:
                break;
        }
    }

    private static void handleAttributeValueUnquotedState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.readUntilAttributeValueUnquoted(tokenizer.currentAttributeValue);
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE:
                tokenizer.setState(BEFORE_ATTRIBUTE_NAME_STATE);
                return;
            case Characters.AMPERSAND:
                tokenizer.setPreviousState(ATTRIBUTE_VALUE_UNQUOTED_STATE);
                tokenizer.setState(CHARACTER_REFERENCE_IN_ATTRIBUTE_VALUE_STATE);
                tokenizer.additionalAllowedCharacter = Characters.GREATERTHAN_SIGN;
                return;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.setState(DATA_STATE);
                tokenizer.addCurrentAttributeAndEmitToken();
                return;
            case Characters.NULL:
                tokenizer.emitParseError();
                tokenizer.appendCurrentAttributeValue(Characters.REPLACEMENT_CHARACTER);
                return;
            case Characters.QUOTATION_MARK, Characters.APOSTROPHE, Characters.LESSTHAN_SIGN,
                 Characters.EQUALS_SIGN, Characters.GRAVE_ACCENT:
                tokenizer.emitParseError();
                tokenizer.appendCurrentAttributeValue(chr);
                return;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                processedInputStream.reconsume(chr);
                return;
            default:
                break;
        }
    }

    private static void handleCharacterReferenceInAttributeValueState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        char[] res = consumeCharacterReference(tokenizer.additionalAllowedCharacter, true, processedInputStream, tokenizer);
        if (res == null) {
            tokenizer.appendCurrentAttributeValue(Characters.AMPERSAND);
        } else {
            for (int c : res) {
                tokenizer.appendCurrentAttributeValue(c);
            }
        }
        tokenizer.setState(tokenizer.getPreviousState());

        // cleanup, maybe useless
        tokenizer.setPreviousState(-1);
        tokenizer.additionalAllowedCharacter = -1;
        //
    }

    private static void handleAfterAttributeValueQuotedState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        switch (chr) {
            case Characters.TAB, Characters.LF, Characters.FF, Characters.SPACE:
                tokenizer.setState(BEFORE_ATTRIBUTE_NAME_STATE);
                break;
            case Characters.SOLIDUS:
                tokenizer.setState(SELF_CLOSING_START_TAG_STATE);
                break;
            case Characters.GREATERTHAN_SIGN:
                tokenizer.setState(DATA_STATE);
                tokenizer.addCurrentAttributeAndEmitToken();
                break;
            case Characters.EOF:
                tokenizer.emitParseErrorAndSetState(DATA_STATE);
                processedInputStream.reconsume(chr);
                break;
            default:
                tokenizer.emitParseErrorAndSetState(BEFORE_ATTRIBUTE_NAME_STATE);
                processedInputStream.reconsume(chr);
        }
    }

    // see https://html.spec.whatwg.org/multipage/parsing.html#processing-instruction-open-state
    private static void handleProcessingInstructionOpenState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        if (Common.isUpperOrLowerCaseASCIILetter(chr) || chr == Characters.LOW_LINE) {
            processedInputStream.reconsume(chr);
            tokenizer.setState(PROCESSING_INSTRUCTION_TARGET_STATE);
        } else if (chr == Characters.EOF) {
            tokenizer.emitParseError();
            tokenizer.emitEOF();
        } else {
            tokenizer.emitParseError();
            tokenizer.convertTemporaryBufferToComment();
            processedInputStream.reconsume(chr);
            tokenizer.setState(BOGUS_COMMENT_STATE);
        }
    }

    // see https://html.spec.whatwg.org/multipage/parsing.html#processing-instruction-target-state
    private static void handleProcessingInstructionTargetState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        if (Common.isTabLfFfCrOrSpace(chr) || chr == Characters.QUESTION_MARK || chr == Characters.GREATERTHAN_SIGN) {
            if (tokenizer.isTemporaryBufferEquals(Common.XML) || tokenizer.isTemporaryBufferEquals(Common.XML_STYLESHEET)) {
                tokenizer.emitParseError();
                tokenizer.convertTemporaryBufferToComment();
                processedInputStream.reconsume(chr);
                tokenizer.setState(BOGUS_COMMENT_STATE);
            } else {
                tokenizer.createProcessingInstructionToken();
                processedInputStream.reconsume(chr);
                tokenizer.setState(AFTER_PROCESSING_INSTRUCTION_TARGET_STATE);
            }
        } else if (Common.isAlphaNumericASCII(chr) || chr == Characters.HYPHEN_MINUS || chr == Characters.LOW_LINE) {
            tokenizer.appendToTemporaryBuffer(chr);
        } else if (chr == Characters.EOF) {
            tokenizer.emitParseError();
            tokenizer.emitEOF();
        } else {
            tokenizer.emitParseError();
            tokenizer.convertTemporaryBufferToComment();
            processedInputStream.reconsume(chr);
            tokenizer.setState(BOGUS_COMMENT_STATE);
        }
    }

    private static void handleAfterProcessingInstructionTargetState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        if (!Common.isTabLfFfCrOrSpace(chr)) {
            // ignore
            processedInputStream.reconsume(chr);
            tokenizer.setState(PROCESSING_INSTRUCTION_DATA_STATE);
        }
    }

    private static void handleProcessingInstructionDataState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        if (chr == Characters.QUESTION_MARK) {
            tokenizer.setState(PROCESSING_INSTRUCTION_QUESTIONABLE_STATE);
        } else if (chr == Characters.GREATERTHAN_SIGN) {
            tokenizer.setState(DATA_STATE);
            tokenizer.emitProcessingInstructionToken();
        } else if (chr == Characters.EOF) {
            tokenizer.emitParseError();
            tokenizer.emitEOF();
        } else if (chr == Characters.NULL) {
            tokenizer.emitParseError();
            tokenizer.processingInstructionTokenData.append(Characters.REPLACEMENT_CHARACTER);
        } else {
            tokenizer.processingInstructionTokenData.append((char) chr);
        }
    }

    private static void handleProcessingInstructionQuestionableState(Tokenizer tokenizer, ProcessedInputStream processedInputStream) {
        int chr = processedInputStream.getNextInputCharacterAndConsume();
        if (chr == Characters.GREATERTHAN_SIGN) {
            tokenizer.setState(DATA_STATE);
            tokenizer.emitProcessingInstructionToken();
        } else if (chr == Characters.EOF) {
            tokenizer.emitParseError();
            tokenizer.emitEOF();
        } else {
            tokenizer.processingInstructionTokenData.append(Characters.QUESTION_MARK);
            processedInputStream.reconsume(chr);
            tokenizer.setState(PROCESSING_INSTRUCTION_DATA_STATE);
        }
    }
    //endregion
}
