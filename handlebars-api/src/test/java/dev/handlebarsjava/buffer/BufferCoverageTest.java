/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.buffer;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.BufferOverflowException;
import java.nio.ByteBuffer;
import java.nio.ReadOnlyBufferException;
import java.nio.channels.Channels;
import java.nio.channels.WritableByteChannel;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class BufferCoverageTest {
    private static final String MIXED = "aé€\uD83D\uDE00z";

    /** Fixed-capacity buffer that is not an appender, to exercise the composite fallback paths. */
    static final class PlainChunk implements OutputBuffer, OutputBufferMetrics {
        private byte[] data;
        private int count;
        private final int capacity;

        PlainChunk(int capacity) {
            this.capacity = capacity;
            data = new byte[capacity];
        }

        @Override
        public void write(byte[] bytes) {
            write(bytes, 0, bytes.length);
        }

        @Override
        public void write(byte[] bytes, int offset, int length) {
            if (count + length > data.length) data = java.util.Arrays.copyOf(data, count + length);
            System.arraycopy(bytes, offset, data, count, length);
            count += length;
        }

        @Override
        public void write(CharSequence value) {
            write(value.toString().getBytes(UTF_8));
        }

        @Override
        public void writeTo(OutputBuffer parent) {
            parent.write(data, 0, count);
        }

        @Override
        public void writeTo(OutputStream out) throws IOException {
            out.write(data, 0, count);
        }

        @Override
        public List<ByteBuffer> toByteBuffer() {
            return List.of(ByteBuffer.wrap(data, 0, count));
        }

        @Override
        public void close() {}

        @Override
        public int byteLength() {
            return count;
        }

        @Override
        public int capacity() {
            return capacity;
        }
    }

    static OutputBufferFactory plainFactory(int capacity) {
        return new OutputBufferFactory() {
            @Override
            public OutputBuffer acquire() {
                return new PlainChunk(capacity);
            }

            @Override
            public OutputBuffer acquireComposite() {
                return new CompositeOutputBufferImpl(this);
            }
        };
    }

    static CharSequence huge(char c) {
        return new CharSequence() {
            @Override
            public int length() {
                return Integer.MAX_VALUE;
            }

            @Override
            public char charAt(int index) {
                return c;
            }

            @Override
            public CharSequence subSequence(int start, int end) {
                throw new UnsupportedOperationException();
            }
        };
    }

    @Test
    void utf8() {
        assertThat(Utf8.encodedLength('a')).isEqualTo(1);
        assertThat(Utf8.encodedLength('\uD800')).isEqualTo(1);
        assertThat(Utf8.encodedLength('é')).isEqualTo(2);
        assertThat(Utf8.encodedLength('€')).isEqualTo(3);
        assertThat(Utf8.encodedLength(MIXED)).isEqualTo(MIXED.getBytes(UTF_8).length);
        assertThat(Utf8.encodedLength("a\uD800")).isEqualTo(2);
        assertThat(Utf8.encodedLength("\uDC00x")).isEqualTo(2);
        assertThat(Utf8.encodedLength("\uD83D")).isEqualTo(1);
        assertThat(Utf8.encodedLength("\uD83D\uDE00", 0, 1)).isEqualTo(1);
        assertThat(Utf8.encode(MIXED)).isEqualTo(MIXED.getBytes(UTF_8));
        assertThat(Utf8.encode("a\uD800\uDC00\uD83D")).isEqualTo("a\uD800\uDC00?".getBytes(UTF_8));
        assertThat(Utf8.encode("\uDC00")).containsExactly('?');
        assertThat(Utf8.encode("\uD83D\uDE00", 0, 1, new byte[4], 0)).isEqualTo(1);

        var bb = ByteBuffer.allocate(32);
        Utf8.encode(MIXED + "\uD83D\uDC00", bb);
        Utf8.encode("\uDC00\uD83D\uDE00", 0, 1, bb);
        Utf8.encode("\uD83D\uDE00", 0, 1, bb);
        bb.flip();
        assertThat(bb.remaining()).isEqualTo(MIXED.getBytes(UTF_8).length + 4 + 1 + 1);

        assertThat(Utf8.requiredCapacity(1, 2)).isEqualTo(3);
        assertThatThrownBy(() -> Utf8.requiredCapacity(Integer.MAX_VALUE, 1)).isInstanceOf(OutOfMemoryError.class);
        assertThatThrownBy(() -> Utf8.encodedLength(huge('€'))).isInstanceOf(OutOfMemoryError.class);
    }

    @Test
    void factoryBuilders() {
        assertThatThrownBy(() -> OutputBufferFactory.byteArray().initialCapacity(0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> OutputBufferFactory.byteArray().maxRetainedCapacity(0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> OutputBufferFactory.byteArray().maxPooled(-1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> OutputBufferFactory.byteArray()
                        .initialCapacity(10)
                        .maxRetainedCapacity(5)
                        .build())
                .isInstanceOf(IllegalArgumentException.class);
        var nio = OutputBufferFactory.nio().maxCapacity(100).maxPooled(0).initialCapacity(8);
        var factory = nio.build();
        try (var buffer = factory.acquire()) {
            buffer.write("x");
        }
        factory.clearPool();
        new OutputBufferFactory() {
            @Override
            public OutputBuffer acquire() {
                return null;
            }

            @Override
            public OutputBuffer acquireComposite() {
                return null;
            }
        }.clearPool();
    }

    static List<OutputBufferFactory> factories() {
        return List.of(
                OutputBufferFactory.byteArray().initialCapacity(2).build(),
                OutputBufferFactory.nio().initialCapacity(2).build(),
                OutputBufferFactory.nio().initialCapacity(2).direct(true).build());
    }

    @Test
    void pooledBuffers() throws IOException {
        for (var factory : factories()) {
            try (var buffer = factory.acquire()) {
                var appender = (OutputBufferAppender) buffer;
                buffer.write(new byte[0]);
                buffer.write(new byte[] {1, 2}, 0, 0);
                buffer.write((CharSequence) null);
                buffer.write("");
                appender.append("abc", 1, 1);
                appender.append(ByteBuffer.allocate(0));
                assertThat(buffer.toByteArray()).isEmpty();
                buffer.writeTo(new PlainChunk(1));
                buffer.write(MIXED);
                appender.append(ByteBuffer.wrap("!!".getBytes(UTF_8)));
                var out = new ByteArrayOutputStream();
                buffer.writeTo(out);
                assertThat(out.toString(UTF_8)).isEqualTo(MIXED + "!!");
                assertThat(buffer.toUtf8String()).isEqualTo(MIXED + "!!");
                assertThat(buffer.toString()).isNotNull();

                var target = factory.acquire();
                buffer.writeTo(target);
                assertThat(target.toUtf8String()).isEqualTo(MIXED + "!!");
                target.close();
                var plain = new PlainChunk(64);
                buffer.writeTo(plain);
                assertThat(plain.toByteArray()).hasSize((MIXED + "!!").getBytes(UTF_8).length);
                var self = (OutputBuffer) buffer;
                self.writeTo(self);
                assertThat(self.toUtf8String()).isEqualTo(MIXED + "!!" + MIXED + "!!");
            }
        }
    }

    @Test
    void emptyPooledWriteToAndClosed() throws IOException {
        for (var factory : factories()) {
            var buffer = factory.acquire();
            var plain = new PlainChunk(8);
            buffer.writeTo(plain);
            assertThat(plain.byteLength()).isZero();
            buffer.writeTo(new ByteArrayOutputStream());
            buffer.close();
            assertThatThrownBy(() -> buffer.write(new byte[] {1})).isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> buffer.write("x")).isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> ((OutputBufferAppender) buffer).append("x", 0, 1))
                    .isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> ((OutputBufferAppender) buffer).append(ByteBuffer.allocate(1)))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    void outputBufferDefaults() throws IOException {
        var buffer = OutputBufferFactory.byteArray().build().acquire();
        buffer.write("hello");
        var channelOut = new ByteArrayOutputStream();
        buffer.writeTo(Channels.newChannel(channelOut));
        assertThat(channelOut.toString(UTF_8)).isEqualTo("hello");
        WritableByteChannel stuck = new WritableByteChannel() {
            @Override
            public int write(ByteBuffer src) {
                return 0;
            }

            @Override
            public boolean isOpen() {
                return true;
            }

            @Override
            public void close() {}
        };
        assertThatThrownBy(() -> buffer.writeTo(stuck)).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> buffer.writeTo((WritableByteChannel) null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> buffer.writeTo((ByteBuffer) null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> buffer.writeTo(ByteBuffer.allocate(10).asReadOnlyBuffer()))
                .isInstanceOf(ReadOnlyBufferException.class);
        assertThatThrownBy(() -> buffer.writeTo(ByteBuffer.allocate(2))).isInstanceOf(BufferOverflowException.class);
        var target = ByteBuffer.allocate(10);
        assertThat(buffer.writeTo(target)).isEqualTo(5);
        buffer.close();
    }

    @Test
    void staticTextDefaults() {
        var text = new StaticText("a\nb\n");
        var indent = new StaticText("  ");
        var buffer = OutputBufferFactory.byteArray().build().acquire();
        buffer.write(text);
        buffer.writeStatic(text, null, false);
        buffer.writeStatic(new StaticText("no newline"), indent, false);
        buffer.writeStatic(text, indent, false);
        buffer.writeStatic(text, indent, true);
        buffer.writeStatic(new StaticText("a\nb"), indent, true);
        assertThat(buffer.toUtf8String())
                .isEqualTo("a\nb\n" + "a\nb\n" + "no newline" + "a\n  b\n  " + "a\n  b\n" + "a\n  b");
        buffer.close();

        var sb = new StringBuilder();
        var chars = new StringBuilderOutputBuffer(sb);
        chars.write(text);
        chars.writeStatic(text, null, false);
        chars.writeStatic(text, indent, false);
        chars.writeStatic(text, indent, true);
        assertThat(chars.toUtf8String()).isEqualTo("a\nb\n" + "a\nb\n" + "a\n  b\n  " + "a\n  b\n");
    }

    @Test
    void stringBuilderBuffer() throws IOException {
        var chars = new StringBuilderOutputBuffer(new StringBuilder());
        assertThat(chars.isCharacterOutput()).isTrue();
        chars.write((CharSequence) null);
        chars.write(MIXED);
        assertThatThrownBy(() -> chars.write(new byte[] {1})).isInstanceOf(UnsupportedOperationException.class);
        var out = new ByteArrayOutputStream();
        chars.writeTo(out);
        assertThat(out.toByteArray()).isEqualTo(MIXED.getBytes(UTF_8));
        assertThat(chars.toByteBuffer()).hasSize(1);
        assertThat(chars.toString()).isEqualTo(MIXED);
        var parent = new StringBuilderOutputBuffer(new StringBuilder());
        chars.writeTo(parent);
        assertThat(parent.toUtf8String()).isEqualTo(MIXED);
        chars.close();
        assertThatThrownBy(() -> chars.write("x")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> chars.write(new byte[] {1}, 0, 1)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(chars::toUtf8String).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(chars::toByteArray).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(chars::toString).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> chars.writeTo(parent)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> chars.writeStatic(new StaticText("a"), null, false))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void streamingToWriter() {
        var sink = new StringWriter();
        var buffer = new StreamingOutputBuffer(sink);
        assertThat(buffer.isCharacterOutput()).isTrue();
        var euro = "€".getBytes(UTF_8);
        buffer.write(new byte[0]);
        buffer.write(euro, 0, 2);
        buffer.write(euro, 2, 1);
        buffer.write("é".getBytes(UTF_8), 0, 1);
        buffer.write("x");
        buffer.write(MIXED.getBytes(UTF_8));
        buffer.write("");
        buffer.write((CharSequence) null);
        buffer.write(new byte[] {(byte) 0xff, 'a'});
        buffer.write("\uD83D\uDE00".getBytes(UTF_8), 0, 2);
        buffer.close();
        buffer.close();
        assertThat(sink.toString()).isEqualTo("€\uFFFDx" + MIXED + "\uFFFDa\uFFFD");
        assertThatThrownBy(() -> buffer.write("x")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> buffer.write(new byte[] {1})).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void streamingLargeBytesToWriter() {
        var sink = new StringWriter();
        try (var buffer = new StreamingOutputBuffer(sink)) {
            var big = "x".repeat(500) + "€";
            buffer.write(big.getBytes(UTF_8));
        }
        assertThat(sink.toString()).hasSize(501);
    }

    @Test
    void streamingToStream() {
        var sink = new ByteArrayOutputStream();
        var buffer = new StreamingOutputBuffer(sink);
        assertThat(buffer.isCharacterOutput()).isFalse();
        buffer.write(new byte[0]);
        buffer.write("ab");
        buffer.write(new byte[] {'c'});
        buffer.write((CharSequence) null);
        buffer.write("");
        buffer.close();
        assertThat(sink.toString(UTF_8)).isEqualTo("abc");
        assertThatThrownBy(() -> buffer.write(new byte[] {1}, 0, 5)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void streamingErrorsAndUnsupported() {
        assertThatThrownBy(() -> new StreamingOutputBuffer((Writer) null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new StreamingOutputBuffer((OutputStream) null))
                .isInstanceOf(NullPointerException.class);
        var open = new StreamingOutputBuffer(new StringWriter());
        assertThatThrownBy(() -> open.write(new byte[] {1}, 0, 5)).isInstanceOf(IndexOutOfBoundsException.class);
        assertThatThrownBy(() -> open.writeTo(open)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> open.writeTo(new ByteArrayOutputStream()))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(open::toByteBuffer).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(open::toUtf8String).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(open::toByteArray).isInstanceOf(UnsupportedOperationException.class);

        var failing = new Writer() {
            @Override
            public void write(char[] cbuf, int off, int len) throws IOException {
                throw new IOException("boom");
            }

            @Override
            public void flush() {}

            @Override
            public void close() {}
        };
        var bad = new StreamingOutputBuffer(failing);
        assertThatThrownBy(() -> bad.write("x")).hasMessage("boom");
        assertThatThrownBy(() -> bad.write("x".getBytes(UTF_8))).hasMessage("boom");
        bad.write(new byte[] {(byte) 0xe2});
        assertThatThrownBy(bad::close).hasMessage("boom");

        var failingStream = new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                throw new IOException("boom");
            }
        };
        var badStream = new StreamingOutputBuffer(failingStream);
        assertThatThrownBy(() -> badStream.write("x")).hasMessage("boom");
        assertThatThrownBy(() -> badStream.write(new byte[] {1})).hasMessage("boom");
    }

    @Test
    void compositeWithPooledChunks() throws IOException {
        for (var factory : factories()) {
            var composite = factory.acquireComposite();
            var appender = (OutputBufferAppender) composite;
            composite.write(new byte[0]);
            composite.write((CharSequence) null);
            composite.write("");
            assertThat(composite.toString()).isEmpty();
            composite.write("ab".getBytes(UTF_8));
            composite.write("cdef".getBytes(UTF_8), 1, 3);
            composite.write(MIXED);
            composite.write("\uD83D\uDE00\uD83D\uDE00");
            appender.append(ByteBuffer.wrap("123456".getBytes(UTF_8)));
            appender.append(ByteBuffer.allocate(0));
            var expected = "ab" + "def" + MIXED + "\uD83D\uDE00\uD83D\uDE00" + "123456";
            assertThat(composite.toString()).isEqualTo(expected);
            var out = new ByteArrayOutputStream();
            composite.writeTo(out);
            assertThat(out.toString(UTF_8)).isEqualTo(expected);
            assertThat(composite.toByteBuffer()).isNotEmpty();
            var parent = factory.acquire();
            composite.writeTo(parent);
            assertThat(parent.toUtf8String()).isEqualTo(expected);
            parent.close();
            composite.close();
            assertThat(composite.toString()).isEmpty();
            composite.write("again");
            assertThat(composite.toString()).isEqualTo("again");
            composite.close();
        }
    }

    @Test
    void compositeWithPlainChunks() {
        var composite = new CompositeOutputBufferImpl(plainFactory(4));
        composite.write("ab");
        composite.write("cdefgh".getBytes(UTF_8));
        composite.append(ByteBuffer.wrap("ijklm".getBytes(UTF_8)));
        composite.write("\uD83D\uDE00€n");
        assertThat(composite.toString()).isEqualTo("abcdefghijklm\uD83D\uDE00€n");
        composite.close();
    }

    @Test
    void compositeWithZeroCapacityChunks() {
        var composite = new CompositeOutputBufferImpl(new OutputBufferFactory() {
            @Override
            public OutputBuffer acquire() {
                return OutputBufferFactory.byteArray()
                        .initialCapacity(1)
                        .build()
                        .acquire();
            }

            @Override
            public OutputBuffer acquireComposite() {
                return null;
            }
        });
        composite.write("abcdef".getBytes(UTF_8));
        composite.write("€€");
        composite.append(ByteBuffer.wrap("xyz".getBytes(UTF_8)));
        assertThat(composite.toString()).isEqualTo("abcdef€€xyz");
        var list = new ArrayList<>(composite.toByteBuffer());
        assertThat(list).isNotEmpty();
    }
}
