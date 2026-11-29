/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package com.github.jknack.handlebars.internal;

import java.util.Objects;
import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.misc.Interval;

public abstract class HbsLexerBase extends Lexer {

  protected String start = "{{";
  protected String end = "}}";
  protected boolean whiteSpaceControl;

  private String tempStartDelim;
  private String tempEndDelim;
  protected int currentTagType;
  protected int rawDepth;

  protected HbsLexerBase(final CharStream input) {
    super(input);
  }

  public void setDelimiters(final String start, final String end) {
    if (Objects.requireNonNull(start, "Start delimiter").isEmpty()
        || Objects.requireNonNull(end, "End delimiter").isEmpty()) {
      throw new IllegalArgumentException("Delimiters must not be empty");
    }
    this.start = start;
    this.end = end;
  }

  protected void captureDelimiter(final String delimiter) {
    if (tempStartDelim == null) {
      tempStartDelim = delimiter;
    } else if (tempEndDelim == null) {
      tempEndDelim = delimiter;
    }
  }

  protected void applyDelimiters() {
    if (tempStartDelim != null && tempEndDelim != null) {
      setDelimiters(tempStartDelim, tempEndDelim);
    }
    tempStartDelim = null;
    tempEndDelim = null;
  }

  public void handleEscapeSequence() {
    String slashes = getText();
    int count = slashes.length();
    StringBuilder text = new StringBuilder(count + start.length());
    text.append(slashes);
    if ((count & 1) != 0) {
      int startIndex = _input.index();
      if (start.length() == 1) {
        advanceEscapedSingleCharStart();
      } else if (peekStart(start)) {
        advanceStart(start);
      } else if (peekStart("{")) {
        advanceStart("{");
      } else if (peekStart("!--")) {
        advanceStart("!--");
      } else if (peekStart("!")) {
        advanceStart("!");
      } else if (peekStart("=")) {
        advanceStart("=");
      } else if (peekStart("<")) {
        advanceStart("<");
      } else if (peekStart("$")) {
        advanceStart("$");
      } else {
        advanceStart("");
      }
      text.append(_input.getText(Interval.of(startIndex, _input.index() - 1)));
    }
    setText(text.toString());
  }

  /** Consumes an escaped single char start delimiter, including repeats, {@code ~} and comments. */
  private void advanceEscapedSingleCharStart() {
    char delimiter = start.charAt(0);
    advance(1);
    while (_input.LA(1) == delimiter) {
      advance(1);
    }
    if (_input.LA(1) == '~') {
      advance(1);
    } else if (peekAhead("!--")) {
      advance(3);
    } else if (_input.LA(1) == '!') {
      advance(1);
    }
  }

  protected boolean peekStart(final String suffix) {
    if ("!--".equals(suffix) || "!".equals(suffix)) {
      return peekAhead(start + suffix) || peekAhead(start + "~" + suffix);
    }
    if ("{".equals(suffix)) {
      return peekAhead(start + "~" + suffix) || peekAhead(start + suffix);
    }
    return peekAhead(start + suffix);
  }

  /** Consumes raw block content up to the next raw block tag. */
  protected void consumeRawBody() {
    int count = 0;
    while (_input.LA(count + 1) != EOF && !peekAheadAt(count, start + "{{")) {
      count++;
    }
    advance(count);
  }

  private boolean peekAheadAt(final int offset, final String text) {
    for (int i = 0; i < text.length(); i++) {
      if (_input.LA(offset + i + 1) != text.charAt(i)) {
        return false;
      }
    }
    return true;
  }

  /** True if the {{$name}} at the current position has a matching {{/name}} later on. */
  protected boolean hasClosingTag() {
    int i = start.length() + 2;
    StringBuilder name = new StringBuilder();
    for (int c = _input.LA(i); c != EOF; c = _input.LA(++i)) {
      if (Character.isWhitespace(c) || c == '~' || peekAheadAt(i - 1, end)) {
        break;
      }
      name.append((char) c);
    }
    String close = start + "/" + name;
    String closeControl = start + "~/" + name;
    for (int offset = i; _input.LA(offset + 1) != EOF; offset++) {
      if (peekAheadAt(offset, close) || peekAheadAt(offset, closeControl)) {
        return true;
      }
    }
    return false;
  }

  protected boolean peekEnd(final String prefix) {
    if ("--".equals(prefix)
        || ("".equals(prefix) && "COMMENT_MODE".equals(getModeNames()[_mode]))) {
      return peekAhead(prefix + end) || peekAhead(prefix + "~" + end);
    }
    if ("}".equals(prefix)) {
      return peekAhead(prefix + "~" + end) || peekAhead(prefix + end);
    }
    return peekAhead(prefix + end);
  }

  protected void advanceStart(final String suffix) {
    currentTagType = "{{".equals(suffix) ? 2 : "{".equals(suffix) ? 1 : 0;
    if (currentTagType == 2) {
      if (_input.LA(start.length() + 2) == '/') {
        rawDepth = Math.max(0, rawDepth - 1);
      } else {
        rawDepth++;
      }
    }
    if ("!--".equals(suffix) || "!".equals(suffix) || "{".equals(suffix)) {
      advanceWithOptionalControl(start, suffix);
    } else {
      advance(start.length() + suffix.length() - 1);
    }
  }

  protected void advanceEnd(final String prefix) {
    boolean commentBoundary =
        "--".equals(prefix)
            || ("".equals(prefix) && "COMMENT_MODE".equals(getModeNames()[_mode]));
    if (commentBoundary || "}".equals(prefix)) {
      advanceWithOptionalControl(prefix, end);
    } else {
      advance(prefix.length() + end.length() - 1);
    }
  }

  private void advanceWithOptionalControl(final String prefix, final String suffix) {
    String withoutControl = prefix + suffix;
    String withControl = prefix + "~" + suffix;
    String remainingWithoutControl = withoutControl.substring(1);
    String remainingWithControl = withControl.substring(1);
    if (peekAhead(remainingWithControl)) {
      advance(remainingWithControl.length());
      whiteSpaceControl = true;
    } else if (peekAhead(remainingWithoutControl)) {
      advance(remainingWithoutControl.length());
    }
  }

  private void advance(final int count) {
    if (count > 0) {
      String skipped =
          _input.getText(Interval.of(_input.index(), _input.index() + count - 1));
      int line = getInterpreter().getLine();
      int column = getInterpreter().getCharPositionInLine();
      for (int i = 0; i < skipped.length(); i++) {
        if (skipped.charAt(i) == '\n') {
          line++;
          column = 0;
        } else {
          column++;
        }
      }
      _input.seek(_input.index() + count);
      getInterpreter().setLine(line);
      getInterpreter().setCharPositionInLine(column);
    }
  }

  private boolean peekAhead(final String text) {
    for (int i = 0; i < text.length(); i++) {
      if (_input.LA(i + 1) != text.charAt(i)) {
        return false;
      }
    }
    return true;
  }
}
