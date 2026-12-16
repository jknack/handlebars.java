/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.ast;

import java.util.ArrayList;
import java.util.Arrays;

/** Converts UTF-16 offsets of one source text into {@link SourceSpan}s. */
public final class SourceMap {
    private final int length;
    private final int[] lineStarts;

    private SourceMap(int length, int[] lineStarts) {
        this.length = length;
        this.lineStarts = lineStarts;
    }

    /**
     * Builds a line-offset index for {@code source}.
     *
     * @param source the complete template source text
     * @return a source map for translating UTF-16 offsets in {@code source}
     */
    public static SourceMap of(String source) {
        var starts = new ArrayList<Integer>();
        starts.add(0);
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '\r' && i + 1 < source.length() && source.charAt(i + 1) == '\n') {
                i++;
                starts.add(i + 1);
            } else if (c == '\n' || c == '\r') {
                starts.add(i + 1);
            }
        }
        return new SourceMap(
                source.length(), starts.stream().mapToInt(Integer::intValue).toArray());
    }

    /**
     * Creates a span for {@code [start, end)}.
     *
     * @param start inclusive start UTF-16 offset
     * @param end exclusive end UTF-16 offset
     * @return the mapped source span
     * @throws IllegalArgumentException if {@code start < 0}, {@code end < start}, or {@code end > source.length()}
     */
    public SourceSpan span(int start, int end) {
        if (start < 0 || end < start || end > length) {
            throw new IllegalArgumentException("Offsets out of range: " + start + ".." + end);
        }
        int startLine = lineIndex(start);
        int endLine = lineIndex(end);
        return new SourceSpan(
                start, end, startLine + 1, start - lineStarts[startLine], endLine + 1, end - lineStarts[endLine]);
    }

    private int lineIndex(int offset) {
        int index = Arrays.binarySearch(lineStarts, offset);
        return index >= 0 ? index : -index - 2;
    }
}
