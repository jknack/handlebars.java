/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import dev.handlebarsjava.buffer.OutputBuffer;
import dev.handlebarsjava.buffer.StaticText;
import org.jspecify.annotations.Nullable;

/**
 * User-facing handle to a single render. Close it after consuming the output to return its buffer.
 */
public class RenderSession implements AutoCloseable {
    final OutputBuffer root;
    OutputBuffer buffer;

    RenderSession(OutputBuffer buffer) {
        this.root = buffer;
        this.buffer = buffer;
    }

    /**
     * Returns the current output buffer for this render session.
     *
     * @return the active output buffer
     */
    public final OutputBuffer buffer() {
        return buffer;
    }

    /**
     * Writes text or streams a {@link RenderSequence} to the current output buffer.
     *
     * @param text the character sequence to write, or {@code null} for no output
     */
    public final void write(@Nullable CharSequence text) {
        if (text instanceof RenderSequence sequence) {
            sequence.writeTo(buffer);
        } else {
            buffer.write(text);
        }
    }

    /**
     * Writes pre-encoded UTF-8 bytes verbatim.
     *
     * @param bytes the UTF-8 encoded bytes to write
     */
    public final void write(byte[] bytes) {
        buffer.write(bytes);
    }

    /**
     * Writes pre-prepared static template text to the current output buffer.
     *
     * @param text the static text to write
     */
    public final void write(StaticText text) {
        buffer.write(text);
    }

    /** Closes the root output buffer and returns it to its pool, if applicable. */
    @Override
    public final void close() {
        root.close();
    }
}
