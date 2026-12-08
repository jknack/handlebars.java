/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.buffer;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Chains pooled chunks instead of growing a single contiguous buffer. The composite itself is not
 * pooled; closing it returns its chunks to the pool and leaves it empty and reusable.
 */
class CompositeOutputBufferImpl implements OutputBuffer, OutputBufferAppender {
    private final OutputBufferFactory factory;
    private final List<OutputBuffer> chunks = new ArrayList<>();
    private OutputBuffer currentChunk;
    private int totalLength;

    CompositeOutputBufferImpl(OutputBufferFactory factory) {
        this.factory = factory;
    }

    private void addChunk() {
        currentChunk = factory.acquire();
        chunks.add(currentChunk);
    }

    @Override
    public void write(byte[] bytes) {
        write(bytes, 0, bytes.length);
    }

    @Override
    public void write(byte[] bytes, int offset, int length) {
        if (length <= 0) return;
        int written = 0;
        while (written < length) {
            int remaining = remainingCapacity(currentChunk);
            if (remaining <= 0) {
                addChunk();
                // A chunk without spare room grows on write; never loop on a zero-sized slice.
                remaining = Math.max(remainingCapacity(currentChunk), 1);
            }
            int toWrite = Math.min(length - written, remaining);
            currentChunk.write(bytes, offset + written, toWrite);
            written += toWrite;
            totalLength += toWrite;
        }
    }

    @Override
    public void append(ByteBuffer source) {
        var content = source.duplicate();
        while (content.hasRemaining()) {
            int remaining = remainingCapacity(currentChunk);
            if (remaining <= 0) {
                addChunk();
                remaining = Math.max(remainingCapacity(currentChunk), 1);
            }
            int toWrite = Math.min(content.remaining(), remaining);
            var slice = content.slice();
            slice.limit(toWrite);
            if (currentChunk instanceof OutputBufferAppender writable) {
                writable.append(slice);
            } else {
                byte[] bytes = new byte[toWrite];
                slice.get(bytes);
                currentChunk.write(bytes);
            }
            content.position(content.position() + toWrite);
            totalLength += toWrite;
        }
    }

    @Override
    public void write(@Nullable CharSequence text) {
        if (text == null || text.isEmpty()) return;
        append(text, 0, text.length());
    }

    @Override
    public void append(CharSequence text, int start, int end) {
        int index = start;
        while (index < end) {
            int remaining = remainingCapacity(currentChunk);
            if (remaining <= 0) {
                addChunk();
                remaining = Math.max(remainingCapacity(currentChunk), 1);
            }

            int segmentStart = index;
            int byteLength = 0;
            while (index < end) {
                int charCount = Character.isHighSurrogate(text.charAt(index))
                                && index + 1 < end
                                && Character.isLowSurrogate(text.charAt(index + 1))
                        ? 2
                        : 1;
                int charByteLength = charCount == 2 ? 4 : Utf8.encodedLength(text.charAt(index));
                if (charByteLength > remaining - byteLength && index > segmentStart) break;
                byteLength += charByteLength;
                index += charCount;
            }

            if (currentChunk instanceof OutputBufferAppender writable) {
                writable.append(text, segmentStart, index);
            } else {
                currentChunk.write(text.subSequence(segmentStart, index));
            }
            totalLength += byteLength;
        }
    }

    @Override
    public void writeTo(OutputBuffer parent) {
        for (var chunk : chunks) {
            chunk.writeTo(parent);
        }
    }

    @Override
    public void writeTo(OutputStream out) throws IOException {
        for (var chunk : chunks) {
            chunk.writeTo(out);
        }
    }

    @Override
    public List<ByteBuffer> toByteBuffer() {
        return chunks.stream().flatMap(it -> it.toByteBuffer().stream()).toList();
    }

    @Override
    public void close() {
        for (var chunk : chunks) {
            chunk.close();
        }
        chunks.clear();
        totalLength = 0;
        currentChunk = null;
    }

    @Override
    public String toString() {
        if (totalLength == 0) {
            return "";
        }
        var full = new byte[totalLength];
        int offset = 0;
        for (var bb : toByteBuffer()) {
            int len = bb.remaining();
            bb.get(full, offset, len);
            offset += len;
        }
        return new String(full, StandardCharsets.UTF_8);
    }

    private static int remainingCapacity(@Nullable OutputBuffer buffer) {
        if (buffer == null) {
            return 0;
        }
        var metrics = (OutputBufferMetrics) buffer;
        return metrics.capacity() - metrics.byteLength();
    }
}
