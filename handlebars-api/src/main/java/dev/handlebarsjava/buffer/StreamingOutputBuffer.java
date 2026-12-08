/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.buffer;

import dev.handlebarsjava.Handlebars;
import java.io.IOException;
import java.io.OutputStream;
import java.io.Writer;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Writes rendered output directly to a caller-owned writer or stream. This buffer does not retain
 * rendered content; readback and buffer-to-buffer copying are unsupported.
 */
public final class StreamingOutputBuffer implements OutputBuffer {
    private final @Nullable Writer writer;
    private final @Nullable OutputStream stream;
    private final @Nullable CharsetDecoder decoder;
    private final byte[] pendingBytes = new byte[4];
    private int pendingLength;
    private boolean closed;

    /**
     * Creates a streaming buffer that writes characters (and decoded UTF-8 bytes) to {@code writer}.
     *
     * @param writer the destination writer, not closed by this buffer
     */
    public StreamingOutputBuffer(Writer writer) {
        this.writer = Objects.requireNonNull(writer, "Output writer");
        this.stream = null;
        this.decoder = StandardCharsets.UTF_8
                .newDecoder()
                .onMalformedInput(CodingErrorAction.REPLACE)
                .onUnmappableCharacter(CodingErrorAction.REPLACE);
    }

    /**
     * Creates a streaming buffer that writes UTF-8 bytes directly to {@code stream}.
     *
     * @param stream the destination stream, not closed by this buffer
     */
    public StreamingOutputBuffer(OutputStream stream) {
        this.writer = null;
        this.stream = Objects.requireNonNull(stream, "Output stream");
        this.decoder = null;
    }

    private void checkOpen() {
        if (closed) {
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
        Objects.checkFromIndexSize(offset, length, bytes.length);
        if (length == 0) return;
        try {
            if (stream != null) {
                stream.write(bytes, offset, length);
            } else {
                writeDecoded(bytes, offset, length);
            }
        } catch (IOException e) {
            throw Handlebars.Utils.sneakyThrow(e);
        }
    }

    @Override
    public void write(@Nullable CharSequence value) {
        checkOpen();
        if (value == null || value.isEmpty()) return;
        try {
            if (writer != null) {
                finishPendingBytes();
                writer.append(value);
            } else {
                var bytes = value.toString().getBytes(StandardCharsets.UTF_8);
                stream.write(bytes);
            }
        } catch (IOException e) {
            throw Handlebars.Utils.sneakyThrow(e);
        }
    }

    @Override
    public boolean isCharacterOutput() {
        return writer != null;
    }

    private void writeDecoded(byte[] bytes, int offset, int length) throws IOException {
        var combined = new byte[pendingLength + length];
        System.arraycopy(pendingBytes, 0, combined, 0, pendingLength);
        System.arraycopy(bytes, offset, combined, pendingLength, length);

        var input = ByteBuffer.wrap(combined);
        var output = CharBuffer.allocate(Math.max(32, combined.length + 1));
        while (true) {
            var result = decoder.decode(input, output, false);
            writeDecodedChars(output);
            if (result.isUnderflow()) break;
            if (result.isError()) {
                throw new CharacterCodingException();
            }
        }

        pendingLength = input.remaining();
        input.get(pendingBytes, 0, pendingLength);
    }

    private void finishPendingBytes() throws IOException {
        if (pendingLength == 0) return;
        var input = ByteBuffer.wrap(pendingBytes, 0, pendingLength);
        var output = CharBuffer.allocate(32);
        var result = decoder.decode(input, output, true);
        if (result.isError()) {
            throw new CharacterCodingException();
        }
        writeDecodedChars(output);
        result = decoder.flush(output);
        if (result.isError()) {
            throw new CharacterCodingException();
        }
        writeDecodedChars(output);
        decoder.reset();
        pendingLength = 0;
    }

    private void writeDecodedChars(CharBuffer output) throws IOException {
        output.flip();
        if (output.hasRemaining()) {
            writer.append(output);
        }
        output.clear();
    }

    @Override
    public void writeTo(OutputBuffer parent) {
        throw new UnsupportedOperationException("Streaming output cannot be copied to another buffer");
    }

    @Override
    public void writeTo(OutputStream out) {
        throw new UnsupportedOperationException("Streaming output cannot be read back");
    }

    @Override
    public List<ByteBuffer> toByteBuffer() {
        throw new UnsupportedOperationException("Streaming output cannot be read back");
    }

    @Override
    public String toUtf8String() {
        throw new UnsupportedOperationException("Streaming output cannot be read back");
    }

    @Override
    public byte[] toByteArray() {
        throw new UnsupportedOperationException("Streaming output cannot be read back");
    }

    @Override
    public void close() {
        if (closed) return;
        try {
            if (writer != null) {
                finishPendingBytes();
            }
        } catch (IOException e) {
            throw Handlebars.Utils.sneakyThrow(e);
        } finally {
            closed = true;
        }
    }
}
