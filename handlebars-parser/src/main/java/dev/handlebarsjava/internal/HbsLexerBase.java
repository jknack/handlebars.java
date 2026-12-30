/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.internal;

import java.util.Objects;
import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.IntStream;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.misc.Interval;

public abstract class HbsLexerBase extends Lexer {

    protected String startTag = "{{";
    protected String endTag = "}}";

    private String tempStartDelim = null;
    private String tempEndDelim = null;

    protected int currentTagType = 0;

    public HbsLexerBase(CharStream input) {
        super(input);
    }

    public void setDelimiters(String start, String end) {
        if (Objects.requireNonNull(start, "Start delimiter").isEmpty()
                || Objects.requireNonNull(end, "End delimiter").isEmpty()) {
            throw new IllegalArgumentException("Delimiters must not be empty");
        }
        this.startTag = start;
        this.endTag = end;
    }

    protected void captureDelimiter(String delim) {
        if (tempStartDelim == null) {
            tempStartDelim = delim;
        } else if (tempEndDelim == null) {
            tempEndDelim = delim;
        }
    }

    public void handleEscapeSequence() {
        var text = getText();
        int count = text.length();

        // Handlebars Spec: Halve the slashes. Odd = escape tag. Even = evaluate tag.
        int outSlashes = count / 2;
        boolean isEscaped = (count % 2) != 0;

        var sb = new StringBuilder();
        for (int i = 0; i < outSlashes; i++) {
            sb.append("\\");
        }

        if (isEscaped) {
            // WE MUST CONSUME THE TAG to hide it from the Parser.
            // By consuming it here, we degrade the Handlebars tag into pure literal text.
            int start = _input.index();

            // Only the start delimiter is escaped; whatever follows (!, !--, {, =, ...) is plain text.
            _input.seek(start + startTag.length());

            int end = _input.index();

            // Extract exactly what we just bypassed and append it to our TEXT token
            var consumedDelim = _input.getText(Interval.of(start, end - 1));
            sb.append(consumedDelim);
        }

        setText(sb.toString());
    }

    protected boolean rawClosing;
    private String rawName = "";

    protected boolean peekRawClose() {
        return peekAhead(startTag + "{{/" + rawName);
    }

    protected void startRawBlockTag() {
        rawClosing = peekAhead("/") || peekAhead("~/");
        if (rawClosing) {
            return;
        }
        int i = 1;
        while (Character.isWhitespace(_input.LA(i)) || _input.LA(i) == '~' || _input.LA(i) == '*') {
            i++;
        }
        var name = new StringBuilder();
        for (int c = _input.LA(i);
                c != IntStream.EOF && !Character.isWhitespace(c) && c != '~' && c != '}';
                c = _input.LA(++i)) {
            name.append((char) c);
        }
        rawName = name.toString();
    }

    protected void endRawBlockTag() {
        popMode();
        if (!rawClosing) {
            pushMode(HbsLexer.RAW_MODE);
        }
    }

    protected void applyDelimiters() {
        if (tempStartDelim != null && tempEndDelim != null) {
            // Overwrite the actual variables your peek/advance methods use!
            this.startTag = tempStartDelim;
            this.endTag = tempEndDelim;
        }

        // Reset for the next time delimiters are changed
        tempStartDelim = null;
        tempEndDelim = null;
    }

    /** Determines if the current rule being evaluated belongs to a comment boundary. */
    private boolean isCommentRule(String suffixOrPrefix, boolean isStart) {
        if (isStart) {
            // "!--" is START_BLOCK_COMMENT, "!" is START_COMMENT
            return "!--".equals(suffixOrPrefix) || "!".equals(suffixOrPrefix);
        } else {
            // "--" is END_BLOCK_COMMENT, or empty string when inside COMMENT_MODE
            return "--".equals(suffixOrPrefix)
                    || ("".equals(suffixOrPrefix) && "COMMENT_MODE".equals(getModeNames()[_mode]));
        }
    }

    private boolean isTripleVar(String suffixOrPrefix, boolean isStart) {
        if (isStart) {
            return "{".equals(suffixOrPrefix);
        } else {
            return "}".equals(suffixOrPrefix);
        }
    }

    // --- PEEK ACTIONS ---

    protected boolean peekStart(String suffix) {
        if (isCommentRule(suffix, true)) {
            // Comments are allowed to lazily match with an optional tilde
            return peekAhead(this.startTag + suffix) || peekAhead(this.startTag + "~" + suffix);
        }
        if (isTripleVar(suffix, true)) {
            return peekAhead(this.startTag + "~" + suffix) || peekAhead(this.startTag + suffix);
        }
        // Standard tags must use the strict untouched matching
        return peekAhead(this.startTag + suffix);
    }

    protected boolean isBlockDefinitionStart() {
        // {{$name}} is also a dollar-prefixed helper call; reserve this token for paired block definitions.
        if (!peekStart("$")) return false;

        int offset = startTag.length() + 2;
        var name = new StringBuilder();
        while (_input.LA(offset) != IntStream.EOF
                && !Character.isWhitespace(_input.LA(offset))
                && !startsAt(offset, endTag)
                && _input.LA(offset) != '~') {
            name.append((char) _input.LA(offset++));
        }
        if (name.isEmpty()) return false;

        for (int i = 1; _input.LA(i) != IntStream.EOF; i++) {
            if (startsAt(i, startTag) && closesBlockNamed(i + startTag.length(), name.toString())) {
                return true;
            }
        }
        return false;
    }

    private boolean closesBlockNamed(int offset, String name) {
        while (Character.isWhitespace(_input.LA(offset))) offset++;
        if (_input.LA(offset) == '~') offset++;
        while (Character.isWhitespace(_input.LA(offset))) offset++;
        if (_input.LA(offset++) != '/') return false;
        while (Character.isWhitespace(_input.LA(offset))) offset++;
        if (!startsAt(offset, name)) return false;
        offset += name.length();
        while (Character.isWhitespace(_input.LA(offset))) offset++;
        if (_input.LA(offset) == '~') offset++;
        while (Character.isWhitespace(_input.LA(offset))) offset++;
        return startsAt(offset, endTag);
    }

    private boolean startsAt(int offset, String text) {
        for (int i = 0; i < text.length(); i++) {
            if (_input.LA(offset + i) != text.charAt(i)) return false;
        }
        return true;
    }

    protected boolean peekBlockParams() {
        int offset = 1;
        while (Character.isWhitespace(_input.LA(offset))) offset++;
        return _input.LA(offset) == '|';
    }

    protected boolean peekEnd(String prefix) {
        if (isCommentRule(prefix, false)) {
            // Comments are allowed to lazily match with an optional tilde
            return peekAhead(prefix + this.endTag) || peekAhead(prefix + "~" + this.endTag);
        }
        if (isTripleVar(prefix, false)) {
            return peekAhead(prefix + "~" + this.endTag) || peekAhead(prefix + this.endTag);
        }
        // Standard tags must use the strict untouched matching
        return peekAhead(prefix + this.endTag);
    }

    private boolean peekAhead(String text) {
        if (text.isEmpty()) return true;
        for (int i = 0; i < text.length(); i++) {
            if (_input.LA(i + 1) != text.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    // --- CONSUME ACTIONS ---

    protected void advanceStart(String suffix) {
        switch (suffix) {
            case "{{" -> currentTagType = 2;
            case "{" -> currentTagType = 1;
            default -> currentTagType = 0;
        }
        if (isCommentRule(suffix, true) || isTripleVar(suffix, true)) {
            advanceWithTile(this.startTag, suffix);
        } else {
            // Preserves the tilde so it can be emitted as a WS_CONTROL token
            int advanceBy = this.startTag.length() + suffix.length() - 1;
            if (advanceBy > 0) _input.seek(_input.index() + advanceBy);
        }
    }

    private void advanceWithTile(String startTag, String suffix) {
        // Special advanced logic to safely strip the tilde from comment text streams
        var fullWithout = startTag + suffix;
        var fullWith = startTag + "~" + suffix;

        var remainWithout = fullWithout.substring(1);
        var remainWith = fullWith.substring(1);

        int advanceBy = 0;
        // The rule already consumed one character. Without a prefix that is either the tilde or the end tag,
        // so "}}}" must not be read as "~}}".
        if (_input.LA(-1) == fullWith.charAt(0) && peekAhead(remainWith)) {
            advanceBy = remainWith.length();
        } else if (peekAhead(remainWithout)) {
            advanceBy = remainWithout.length();
        }

        if (advanceBy > 0) _input.seek(_input.index() + advanceBy);
    }

    protected void advanceEnd(String prefix) {
        if (isCommentRule(prefix, false) || isTripleVar(prefix, false)) {
            advanceWithTile(prefix, this.endTag);
        } else {
            // Preserves the tilde so it can be emitted as a WS_CONTROL token
            int advanceBy = prefix.length() + this.endTag.length() - 1;
            if (advanceBy > 0) _input.seek(_input.index() + advanceBy);
        }
    }
}
