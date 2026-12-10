/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.buffer;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Unpooled character output adapter. Template text and formatted values append directly to the
 * supplied builder; UTF-8 encoding is performed only when byte output is explicitly requested.
 * Raw byte writes are unsupported, so accidental byte-to-text conversions cannot enter this path.
 */
public final class StringBuilderOutputBuffer implements OutputBuffer {
    private static final int SMALL_SEQUENCE = 64;
    private final StringBuilder builder;
    private boolean released;

    /**
     * Creates an unpooled character output buffer appending directly to {@code builder}.
     *
     * @param builder the target {@link StringBuilder}
     */
    public StringBuilderOutputBuffer(StringBuilder builder) {
        this.builder = Objects.requireNonNull(builder, "builder");
    }

    private void checkOpen() {
        if (released) {
            throw new IllegalStateException("Output buffer is closed");
        }
    }

    @Override
    public void write(byte[] bytes) {
        write(bytes, 0, bytes.length);
    }

    @Override
    public void write(byte[] bytes, int offset, int length) {
        checkOpen();
        throw new UnsupportedOperationException("Character output requires text, not pre-encoded bytes");
    }

    @Override
    public void write(@Nullable CharSequence value) {
        checkOpen();
        if (value instanceof String text) {
            builder.append(text);
        } else if (value != null) {
            int length = value.length();
            if (length <= SMALL_SEQUENCE) {
                // Copies chars so a reused scratch builder (e.g. primitive formatting) cannot mark the output
                // "maybe Latin-1", which makes toString() attempt a wasted compression of UTF-16 output.
                builder.append(value, 0, length);
            } else {
                builder.append(value);
            }
        }
    }

    @Override
    public boolean isCharacterOutput() {
        return true;
    }

    @Override
    public String toUtf8String() {
        checkOpen();
        return builder.toString();
    }

    @Override
    public void write(StaticText text) {
        write(text.toString());
    }

    @Override
    public void writeStatic(StaticText text, @Nullable StaticText indent, boolean last) {
        checkOpen();
        var value = text.toString();
        if (indent == null || text.characterLineEnds().length == 0) {
            builder.append(value);
            return;
        }
        var indentation = indent.toString();
        int start = 0;
        for (int end : text.characterLineEnds()) {
            if (last && end == value.length()) break;
            builder.append(value, start, end).append(indentation);
            start = end;
        }
        builder.append(value, start, value.length());
    }

    @Override
    public void writeTo(OutputBuffer parent) {
        checkOpen();
        parent.write(builder);
    }

    @Override
    public void writeTo(OutputStream out) throws IOException {
        out.write(toByteArray());
    }

    @Override
    public List<ByteBuffer> toByteBuffer() {
        return List.of(ByteBuffer.wrap(toByteArray()).asReadOnlyBuffer());
    }

    @Override
    public byte[] toByteArray() {
        checkOpen();
        var bytes = new byte[Utf8.encodedLength(builder)];
        Utf8.encode(builder, bytes, 0);
        return bytes;
    }

    @Override
    public void close() {
        released = true;
    }

    @Override
    public String toString() {
        checkOpen();
        return builder.toString();
    }
}
