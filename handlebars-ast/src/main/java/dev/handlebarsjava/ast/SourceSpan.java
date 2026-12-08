/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.ast;

/**
 * Source range. Offsets are UTF-16 code unit indexes and the end is exclusive. Lines are one-based and
 * columns are zero-based UTF-16 units; {@code \n}, {@code \r\n} and {@code \r} end a line.
 *
 * @param startOffset inclusive UTF-16 start offset
 * @param endOffset exclusive UTF-16 end offset
 * @param startLine 1-based start line number
 * @param startColumn 0-based UTF-16 start column
 * @param endLine 1-based end line number
 * @param endColumn 0-based UTF-16 end column
 */
public record SourceSpan(int startOffset, int endOffset, int startLine, int startColumn, int endLine, int endColumn) {
    /**
     * Validates that span offsets are non-negative and ordered.
     *
     * @throws IllegalArgumentException if {@code startOffset < 0} or {@code endOffset < startOffset}
     */
    public SourceSpan {
        if (startOffset < 0 || endOffset < startOffset) {
            throw new IllegalArgumentException("Invalid span offsets: " + startOffset + ".." + endOffset);
        }
    }

    /**
     * Returns the span length in UTF-16 code units.
     *
     * @return {@code endOffset - startOffset}
     */
    public int length() {
        return endOffset - startOffset;
    }

    /**
     * Returns the source text covered by this span.
     *
     * @param source the complete template source matching this span's offsets
     * @return the substring covered by this span
     */
    public String text(String source) {
        return source.substring(startOffset, endOffset);
    }

    /**
     * Returns whether {@code offset} falls within {@code [startOffset, endOffset)}.
     *
     * @param offset the UTF-16 offset to test
     * @return {@code true} if {@code offset >= startOffset && offset < endOffset}
     */
    public boolean contains(int offset) {
        return offset >= startOffset && offset < endOffset;
    }

    /**
     * Returns the smallest span covering this span and {@code other}.
     *
     * @param other another span from the same source text
     * @return the combined covering span
     */
    public SourceSpan cover(SourceSpan other) {
        var first = startOffset <= other.startOffset ? this : other;
        var last = endOffset >= other.endOffset ? this : other;
        return new SourceSpan(
                first.startOffset, last.endOffset, first.startLine, first.startColumn, last.endLine, last.endColumn);
    }
}
