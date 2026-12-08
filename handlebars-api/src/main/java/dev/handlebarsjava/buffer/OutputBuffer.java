/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.buffer;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.BufferOverflowException;
import java.nio.ByteBuffer;
import java.nio.ReadOnlyBufferException;
import java.nio.channels.WritableByteChannel;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A single-threaded UTF-8 byte writer designed for raw byte streaming. Buffers obtained from an
 * {@link OutputBufferFactory} must be closed when no longer needed; close is idempotent and a
 * closed pooled buffer rejects further writes.
 */
public interface OutputBuffer extends AutoCloseable {

    /**
     * Appends UTF-8 encoded bytes.
     *
     * @param bytes the UTF-8 encoded bytes to append
     */
    void write(byte[] bytes);

    /**
     * Appends a slice of UTF-8 encoded bytes.
     *
     * @param bytes the source byte array
     * @param offset the start offset in {@code bytes}
     * @param length the number of bytes to write
     */
    void write(byte[] bytes, int offset, int length);

    /**
     * Appends {@code value} encoded as UTF-8.
     *
     * @param value the character sequence to write, or {@code null} for no output
     */
    void write(@Nullable CharSequence value);

    /**
     * Whether character sequences are written as characters rather than encoded as UTF-8 bytes.
     *
     * @return {@code true} for character-oriented buffers
     */
    default boolean isCharacterOutput() {
        return false;
    }

    /**
     * Writes shared template text without transcoding during rendering.
     *
     * @param text the pre-prepared static text
     */
    default void write(StaticText text) {
        write(text.bytes());
    }

    /**
     * Returns the current content decoded as UTF-8. Implementations may override this to decode
     * directly from their storage without first copying it to a byte array.
     *
     * @return the decoded UTF-8 string
     */
    default String toUtf8String() {
        return new String(toByteArray(), StandardCharsets.UTF_8);
    }

    /**
     * Writes shared template text, applying inherited partial indentation.
     *
     * @param text the pre-prepared static text
     * @param indent the active partial indentation, or {@code null}
     * @param last {@code true} when this text is the final segment so a trailing newline is not indented
     */
    default void writeStatic(StaticText text, @Nullable StaticText indent, boolean last) {
        var bytes = text.bytes();
        if (indent == null || text.lineEnds().length == 0) {
            write(bytes);
            return;
        }
        int start = 0;
        for (int end : text.lineEnds()) {
            if (last && end == bytes.length) break;
            write(bytes, start, end - start);
            write(indent);
            start = end;
        }
        if (start < bytes.length) {
            write(bytes, start, bytes.length - start);
        }
    }

    /**
     * Appends this buffer's content directly into the parent buffer.
     *
     * @param parent the destination buffer
     */
    void writeTo(OutputBuffer parent);

    /**
     * Writes this buffer's UTF-8 content directly to an {@link OutputStream}.
     *
     * @param out the destination output stream
     * @throws IOException if writing to the stream fails
     */
    void writeTo(OutputStream out) throws IOException;

    /**
     * Writes the full content to {@code out} without closing it.
     *
     * @param out the destination byte channel
     * @throws IOException if a write fails or the channel makes no progress
     */
    default void writeTo(WritableByteChannel out) throws IOException {
        Objects.requireNonNull(out, "Output channel");
        for (var view : toByteBuffer()) {
            var bytes = view.duplicate();
            while (bytes.hasRemaining()) {
                if (out.write(bytes) <= 0) {
                    throw new IOException("Output channel made no progress");
                }
            }
        }
    }

    /**
     * Copies the full content to {@code out}, advancing its position by the number of bytes written.
     * Insufficient remaining space leaves the destination unchanged.
     *
     * @param out the destination byte buffer
     * @return the number of bytes written
     * @throws BufferOverflowException if the remaining space is insufficient
     * @throws ReadOnlyBufferException if the destination is read-only
     */
    default int writeTo(ByteBuffer out) {
        Objects.requireNonNull(out, "Output buffer");
        if (out.isReadOnly()) {
            throw new ReadOnlyBufferException();
        }
        var views = toByteBuffer();
        int remaining = out.remaining();
        if (views.stream().mapToLong(ByteBuffer::remaining).sum() > remaining) {
            throw new BufferOverflowException();
        }
        for (var view : views) {
            out.put(view.duplicate());
        }
        return remaining - out.remaining();
    }

    /**
     * Read-only views over the current content. Views share memory with this buffer and are only
     * valid until it is written to again or closed.
     *
     * @return list of read-only {@link ByteBuffer} slices containing the buffer content
     */
    List<ByteBuffer> toByteBuffer();

    /**
     * Returns a copy of the current content. The returned array is independent of this buffer and
     * remains valid after the buffer is closed.
     *
     * @return a newly allocated byte array containing the buffer's UTF-8 bytes
     */
    default byte[] toByteArray() {
        var views = toByteBuffer();
        long length = 0;
        for (var view : views) {
            length += view.remaining();
            if (length > Integer.MAX_VALUE) {
                throw new IllegalStateException("Output buffer is too large to copy into a byte array");
            }
        }
        var result = new byte[(int) length];
        int offset = 0;
        for (var view : views) {
            var duplicate = view.duplicate();
            int remaining = duplicate.remaining();
            duplicate.get(result, offset, remaining);
            offset += remaining;
        }
        if (offset != result.length) {
            throw new IllegalStateException(
                    "Output buffer length (" + result.length + ") does not match byte view length (" + offset + ")");
        }
        return result;
    }

    /**
     * Closes the buffer and returns it to its factory pool if applicable. This allows try-with-
     * resources without a checked exception.
     */
    @Override
    void close();
}
