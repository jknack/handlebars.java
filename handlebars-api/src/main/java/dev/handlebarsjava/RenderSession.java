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

    /**
     * Indentation of a line that was started inside an indented partial but has no output yet. It stays the same object
     * as long as nothing is written.
     */
    @Nullable
    StaticText pendingIndent;

    RenderSession(OutputBuffer buffer) {
        this.root = buffer;
        this.buffer = buffer;
    }

    /**
     * Returns the current output buffer for this render session. Inside an indented partial, the indentation of a new
     * line is written first, so that text can be written to the buffer directly.
     *
     * @return the active output buffer
     */
    public final OutputBuffer buffer() {
        flushIndent();
        return buffer;
    }

    /**
     * Writes text or streams a {@link RenderSequence} to the current output buffer.
     *
     * @param text the character sequence to write, or {@code null} for no output
     */
    public final void write(@Nullable CharSequence text) {
        if (text instanceof RenderSequence sequence) {
            writeSequence(sequence, null);
        } else {
            if (pendingIndent != null && text != null && !text.isEmpty()) flushIndent();
            buffer.write(text);
        }
    }

    /** Streams a sequence. If its output ends with a line break, {@code nextIndent} belongs to the line after it. */
    final void writeSequence(RenderSequence sequence, @Nullable StaticText nextIndent) {
        if (pendingIndent != null && sequence.hasText()) flushIndent();
        var waiting = pendingIndent;
        // Blocks of the sequence can leave the same indentation after a line break. A copy tells the two apart.
        if (waiting != null && waiting != nextIndent) pendingIndent = new StaticText(waiting.toString());
        var unused = pendingIndent;
        sequence.writeTo(this);
        if (pendingIndent == unused) {
            pendingIndent = waiting;
        } else if (pendingIndent != null) {
            pendingIndent = nextIndent;
        }
    }

    /**
     * Writes pre-encoded UTF-8 bytes verbatim.
     *
     * @param bytes the UTF-8 encoded bytes to write
     */
    public final void write(byte[] bytes) {
        if (pendingIndent != null && bytes.length > 0) flushIndent();
        buffer.write(bytes);
    }

    /**
     * Writes pre-prepared static template text to the current output buffer.
     *
     * @param text the static text to write
     */
    public final void write(StaticText text) {
        if (pendingIndent != null && text.bytes().length > 0) flushIndent();
        buffer.write(text);
    }

    final void flushIndent() {
        if (pendingIndent != null) {
            buffer.write(pendingIndent);
            pendingIndent = null;
        }
    }

    /** Closes the root output buffer and returns it to its pool, if applicable. */
    @Override
    public final void close() {
        root.close();
    }
}
