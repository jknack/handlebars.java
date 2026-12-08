/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.buffer;

import dev.handlebarsjava.RenderContext;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** Shared template text, prepared once for character and UTF-8 output. */
public final class StaticText {
    private final String text;
    private final byte[] bytes;
    private final int[] lineEnds;
    private final int[] characterLineEnds;

    /**
     * Prepares {@code text} for both character and UTF-8 byte output, indexing newline offsets.
     *
     * @param text the literal template text
     */
    public StaticText(String text) {
        this.text = Objects.requireNonNull(text, "text");
        bytes = text.getBytes(StandardCharsets.UTF_8);
        lineEnds = RenderContext.lineEnds(bytes);
        characterLineEnds = new int[lineEnds.length];
        for (int i = 0, n = 0; n < characterLineEnds.length; i++) {
            if (text.charAt(i) == '\n') characterLineEnds[n++] = i + 1;
        }
    }

    /**
     * Pre-encoded UTF-8 bytes; read-only by convention.
     *
     * @return the UTF-8 byte array
     */
    public byte[] bytes() {
        return bytes;
    }

    /**
     * Byte offsets immediately past each {@code '\n'}; read-only by convention.
     *
     * @return byte line-end offsets
     */
    public int[] lineEnds() {
        return lineEnds;
    }

    /**
     * UTF-16 offsets just past each newline; read-only by convention.
     *
     * @return character line-end offsets
     */
    public int[] characterLineEnds() {
        return characterLineEnds;
    }

    /**
     * Returns a new {@link StaticText} combining this text followed by {@code other}.
     *
     * @param other the text to append
     * @return the concatenated {@link StaticText}
     */
    public StaticText concat(StaticText other) {
        return new StaticText(text + other.text);
    }

    @Override
    public String toString() {
        return text;
    }
}
