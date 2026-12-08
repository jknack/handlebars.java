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
import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;

class ByteArrayOutputBufferFactoryImpl extends AbstractPooledOutputBufferFactory {

    ByteArrayOutputBufferFactoryImpl(int initialCapacity, int maxCapacity, int maxPooled) {
        super(initialCapacity, maxCapacity, maxPooled);
    }

    @Override
    protected PooledOutputBuffer createNew() {
        return new ByteArrayOutputBufferImpl(this);
    }

    private static final class ByteArrayOutputBufferImpl extends PooledOutputBuffer implements OutputBufferAppender {
        private static final byte[] EMPTY = new byte[0];
        private byte[] buf;
        private int count;

        ByteArrayOutputBufferImpl(ByteArrayOutputBufferFactoryImpl factory) {
            super(factory);
            this.buf = new byte[factory.initialCapacity];
        }

        private void ensureCapacity(int minCapacity) {
            if (minCapacity > buf.length) {
                buf = Arrays.copyOf(buf, Math.max(buf.length << 1, minCapacity));
            }
        }

        @Override
        public void write(byte[] bytes) {
            write(bytes, 0, bytes.length);
        }

        @Override
        public void write(byte[] bytes, int offset, int length) {
            ensureOpen();
            if (length <= 0) return;
            ensureCapacity(count + length);
            System.arraycopy(bytes, offset, buf, count, length);
            count += length;
        }

        @Override
        public void write(@Nullable CharSequence text) {
            ensureOpen();
            if (text == null || text.isEmpty()) return;
            append(text, 0, text.length());
        }

        @Override
        public void append(CharSequence text, int start, int end) {
            ensureOpen();
            if (start == end) return;
            int byteLength = Utf8.encodedLength(text, start, end);
            ensureCapacity(Utf8.requiredCapacity(count, byteLength));
            count += Utf8.encode(text, start, end, buf, count);
        }

        @Override
        public void writeTo(OutputBuffer parent) {
            if (count > 0) parent.write(buf, 0, count);
        }

        @Override
        public void append(ByteBuffer source) {
            ensureOpen();
            var content = source.duplicate();
            int length = content.remaining();
            if (length == 0) return;
            ensureCapacity(count + length);
            content.get(buf, count, length);
            count += length;
        }

        @Override
        public void writeTo(OutputStream out) throws IOException {
            out.write(buf, 0, count);
        }

        @Override
        public List<ByteBuffer> toByteBuffer() {
            return List.of(ByteBuffer.wrap(buf, 0, count).asReadOnlyBuffer());
        }

        @Override
        public int byteLength() {
            return count;
        }

        @Override
        public int capacity() {
            return buf.length;
        }

        @Override
        public byte[] toByteArray() {
            return Arrays.copyOf(buf, count);
        }

        @Override
        public String toUtf8String() {
            return new String(buf, 0, count, StandardCharsets.UTF_8);
        }

        @Override
        protected void reset() {
            count = 0;
        }

        @Override
        public String toString() {
            return new String(buf, 0, count, StandardCharsets.UTF_8);
        }
    }
}
