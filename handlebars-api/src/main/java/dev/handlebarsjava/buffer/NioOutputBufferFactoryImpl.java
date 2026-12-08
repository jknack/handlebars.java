/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.buffer;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.jspecify.annotations.Nullable;

class NioOutputBufferFactoryImpl extends AbstractPooledOutputBufferFactory {

    private final boolean direct;

    NioOutputBufferFactoryImpl(int initialCapacity, int maxCapacity, int maxPooled, boolean direct) {
        super(initialCapacity, maxCapacity, maxPooled);
        this.direct = direct;
    }

    @Override
    protected PooledOutputBuffer createNew() {
        return new NioOutputBufferImpl(this);
    }

    private ByteBuffer allocate(int capacity) {
        return direct ? ByteBuffer.allocateDirect(capacity) : ByteBuffer.allocate(capacity);
    }

    private static final class NioOutputBufferImpl extends PooledOutputBuffer implements OutputBufferAppender {
        private final NioOutputBufferFactoryImpl factory;
        private ByteBuffer buf;

        NioOutputBufferImpl(NioOutputBufferFactoryImpl factory) {
            super(factory);
            this.factory = factory;
            this.buf = factory.allocate(factory.initialCapacity);
        }

        private void ensureCapacity(int minCapacity) {
            if (buf.capacity() < minCapacity) {
                // The previous direct buffer is reclaimed by its cleaner once unreachable.
                var newBuf = factory.allocate(Math.max(buf.capacity() << 1, minCapacity));
                newBuf.put(buf.flip());
                buf = newBuf;
            }
        }

        private ByteBuffer content() {
            return buf.duplicate().flip();
        }

        @Override
        public void write(byte[] bytes) {
            write(bytes, 0, bytes.length);
        }

        @Override
        public void write(byte[] bytes, int offset, int length) {
            ensureOpen();
            if (length <= 0) return;
            ensureCapacity(buf.position() + length);
            buf.put(bytes, offset, length);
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
            ensureCapacity(Utf8.requiredCapacity(buf.position(), byteLength));
            Utf8.encode(text, start, end, buf);
        }

        @Override
        public void writeTo(OutputBuffer parent) {
            if (buf.position() == 0) return;
            if (parent == this) {
                parent.write(toBytes());
                return;
            }
            if (buf.hasArray()) {
                parent.write(buf.array(), buf.arrayOffset(), buf.position());
            } else if (parent instanceof OutputBufferAppender writable) {
                writable.append(content());
            } else {
                parent.write(toBytes());
            }
        }

        @Override
        public void append(ByteBuffer source) {
            ensureOpen();
            var content = source.duplicate();
            int length = content.remaining();
            if (length == 0) return;
            ensureCapacity(buf.position() + length);
            buf.put(content);
        }

        @Override
        public void writeTo(OutputStream out) throws IOException {
            if (buf.hasArray()) {
                out.write(buf.array(), buf.arrayOffset(), buf.position());
            } else {
                var channel = Channels.newChannel(out);
                var content = content();
                while (content.hasRemaining()) {
                    channel.write(content);
                }
            }
        }

        private byte[] toBytes() {
            var content = content();
            var bytes = new byte[content.remaining()];
            content.get(bytes);
            return bytes;
        }

        @Override
        public String toUtf8String() {
            return StandardCharsets.UTF_8.decode(content()).toString();
        }

        @Override
        public List<ByteBuffer> toByteBuffer() {
            return List.of(content().asReadOnlyBuffer());
        }

        @Override
        public int byteLength() {
            return buf.position();
        }

        @Override
        public int capacity() {
            return buf.capacity();
        }

        @Override
        protected void reset() {
            buf.clear();
        }

        @Override
        public String toString() {
            return "NioOutputBuffer@" + Integer.toHexString(System.identityHashCode(this));
        }
    }
}
