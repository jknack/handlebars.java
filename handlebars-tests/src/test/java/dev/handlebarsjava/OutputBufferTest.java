/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.*;

import dev.handlebarsjava.buffer.OutputBuffer;
import dev.handlebarsjava.buffer.OutputBufferFactory;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.test.HandlebarsTest;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.BufferOverflowException;
import java.nio.ByteBuffer;
import java.nio.ReadOnlyBufferException;
import java.nio.channels.Channels;
import java.nio.channels.WritableByteChannel;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class OutputBufferTest {
    static List<OutputBufferFactory> factories() {
        return List.of(
                OutputBufferFactory.byteArray().build(),
                OutputBufferFactory.nio().build(),
                OutputBufferFactory.nio().direct(true).build());
    }

    static List<OutputBufferFactory> tinyFactories() {
        return List.of(
                OutputBufferFactory.byteArray().initialCapacity(1).build(),
                OutputBufferFactory.nio().initialCapacity(1).build(),
                OutputBufferFactory.nio().initialCapacity(1).direct(true).build());
    }

    @ParameterizedTest
    @MethodSource("factories")
    void doubleCloseDoesNotPoolTheSameBufferTwice(OutputBufferFactory factory) {
        var buffer = factory.acquire();
        buffer.close();
        buffer.close();

        var first = factory.acquire();
        var second = factory.acquire();
        assertThat(first).isNotSameAs(second);
    }

    @ParameterizedTest
    @MethodSource("factories")
    void closedBufferRejectsWritesUntilReacquired(OutputBufferFactory factory) {
        var buffer = factory.acquire();
        buffer.write("stale");
        buffer.close();

        assertThatThrownBy(() -> buffer.write("x")).isInstanceOf(IllegalStateException.class);

        var reused = factory.acquire();
        assertThat(reused).isSameAs(buffer);
        assertThat(reused.toByteArray()).isEmpty();
        reused.write("fresh");
        assertThat(reused.toUtf8String()).isEqualTo("fresh");
        reused.close();
    }

    @ParameterizedTest
    @MethodSource("factories")
    void byteBufferViewsAreReadOnly(OutputBufferFactory factory) {
        try (var buffer = factory.acquire()) {
            buffer.write("abc");
            var view = buffer.toByteBuffer().getFirst();
            assertThat(view.remaining()).isEqualTo(3);
            assertThatThrownBy(() -> view.put(0, (byte) 'z')).isInstanceOf(ReadOnlyBufferException.class);
            assertThat(buffer.toUtf8String()).isEqualTo("abc");
        }
    }

    @ParameterizedTest
    @MethodSource("factories")
    void writesToOutputStream(OutputBufferFactory factory) throws Exception {
        try (var buffer = factory.acquire()) {
            buffer.write("héllo");
            var out = new ByteArrayOutputStream();
            buffer.writeTo(out);
            assertThat(out.toString(UTF_8)).isEqualTo("héllo");
        }
    }

    @ParameterizedTest
    @MethodSource("factories")
    void directNioBufferWritesToParentWithoutChangingEitherBuffer(OutputBufferFactory factory) {
        var source = OutputBufferFactory.nio().direct(true).build().acquire();
        var parent = factory.acquire();
        try (source;
                parent) {
            source.write("héllo");
            source.writeTo(parent);

            assertThat(source.toUtf8String()).isEqualTo("héllo");
            assertThat(parent.toUtf8String()).isEqualTo("héllo");
        }
    }

    @Test
    void directNioBufferWritesToCompositeAcrossUtf8ChunkBoundaries() {
        var source = OutputBufferFactory.nio().direct(true).build().acquire();
        var parent = OutputBufferFactory.nio()
                .initialCapacity(1)
                .direct(true)
                .build()
                .acquireComposite();
        try (source;
                parent) {
            source.write("é🌍");
            source.writeTo(parent);

            assertThat(parent.toUtf8String()).isEqualTo("é🌍");
        }
    }

    @Test
    void nioToStringIdentifiesTheBufferWithoutRenderingItsContent() {
        try (var buffer = OutputBufferFactory.nio().direct(true).build().acquire()) {
            buffer.write("content");
            assertThat(buffer.toString()).matches("NioOutputBuffer@[0-9a-f]+");
            assertThat(buffer.toUtf8String()).isEqualTo("content");
            buffer.writeTo(buffer);
            assertThat(buffer.toUtf8String()).isEqualTo("contentcontent");
        }
    }

    @ParameterizedTest
    @MethodSource("tinyFactories")
    void compositeSpansChunksAndIsReusableAfterRelease(OutputBufferFactory factory) {
        var composite = factory.acquireComposite();
        composite.write("hello ");
        composite.write("world".getBytes(UTF_8));
        assertThat(composite.toByteArray()).hasSize(11);
        assertThat(composite.toUtf8String()).isEqualTo("hello world");

        composite.close();
        composite.close();
        assertThat(composite.toUtf8String()).isEmpty();

        composite.write("again");
        assertThat(composite.toUtf8String()).isEqualTo("again");
        var target = factory.acquire();
        composite.writeTo(target);
        assertThat(target.toUtf8String()).isEqualTo("again");
        target.close();
        composite.close();
    }

    @Test
    void poolIsBoundedPerThread() {
        var factory = OutputBufferFactory.byteArray().maxPooled(1).build();
        var a = factory.acquire();
        var b = factory.acquire();
        a.close();
        b.close();

        assertThat(factory.acquire()).isSameAs(a);
        assertThat(factory.acquire()).isNotSameAs(b);
    }

    @Test
    void poolingCanBeDisabledAndCleared() {
        var disabled = OutputBufferFactory.byteArray().maxPooled(0).build();
        var buffer = disabled.acquire();
        buffer.close();
        assertThat(disabled.acquire()).isNotSameAs(buffer);

        var factory = OutputBufferFactory.byteArray().build();
        var pooled = factory.acquire();
        pooled.close();
        factory.clearPool();
        assertThat(factory.acquire()).isNotSameAs(pooled);
    }

    @Test
    void oversizedBuffersAreNotRetained() {
        var factory = OutputBufferFactory.byteArray()
                .initialCapacity(4)
                .maxRetainedCapacity(8)
                .build();
        var buffer = factory.acquire();
        buffer.write("0123456789");
        buffer.close();
        assertThat(factory.acquire()).isNotSameAs(buffer);
    }

    @Test
    void virtualThreadsBypassThePool() throws Exception {
        var factory = OutputBufferFactory.byteArray().build();
        var reused = new AtomicReference<Boolean>();
        Thread.ofVirtual()
                .start(() -> {
                    var buffer = factory.acquire();
                    buffer.close();
                    reused.set(factory.acquire() == buffer);
                })
                .join();
        assertThat(reused.get()).isFalse();
    }

    @Test
    void buildersRejectInvalidSettings() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> OutputBufferFactory.byteArray().initialCapacity(0));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> OutputBufferFactory.nio().maxRetainedCapacity(0));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> OutputBufferFactory.nio().maxPooled(-1));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> OutputBufferFactory.byteArray()
                        .initialCapacity(1024)
                        .maxRetainedCapacity(512)
                        .build());
    }

    @HandlebarsTest
    void materializedBlocksDecodeUtf8() {
        expectTemplate("{{#same}}é🌍 {{value}}\n  {{> partial}}\n{{/same}}")
                .withPartial("partial", "ñ\n𝄞\n")
                .withHelper("same", options -> options.fn().toString().equals("é🌍 ü\n  ñ\n  𝄞\n"))
                .withInput(Map.of("value", "ü"))
                .rendersTo("true");
    }

    @HandlebarsTest
    void staticTextAndIndentationAreUtf8() {
        expectTemplate("café {{value}}\n  {{> partial}}\n\t{{> partial}}")
                .withPartial("partial", "ñ\nü {{value}}\n")
                .withInput(Map.of("value", "é"))
                .rendersTo("café é\n  ñ\n  ü é\n\tñ\n\tü é\n");
    }

    @Test
    void engineWritesUtf8Bytes() throws Exception {
        var handlebars = RuntimeHandlebars.builder().build();
        var template = handlebars.getInlineTemplate("café {{value}}\n");
        for (var value : List.of("ü", "🌍")) {
            try (var engine = handlebars.newSession()) {
                template.render(engine, Map.of("value", value));
                var bytes = new ByteArrayOutputStream();
                engine.buffer().writeTo(bytes);
                assertThat(bytes.toByteArray()).isEqualTo(("café " + value + "\n").getBytes(UTF_8));
                assertThat(engine.buffer().toString()).isEqualTo("café " + value + "\n");
            }
        }
    }

    @Test
    void engineWritesStaticTextWithIndentAfterLineEnds() {
        var handlebars = RuntimeHandlebars.builder().build();
        var text = "a\nü\n".getBytes(UTF_8);
        var lineEnds = RenderContext.lineEnds(text);
        assertThat(lineEnds).containsExactly(2, 5);
        var indent = "> ".getBytes(UTF_8);
        try (var engine = handlebars.newSession()) {
            ((RenderContext) engine).writeStatic(text, lineEnds, null, false);
            ((RenderContext) engine).writeStatic(text, lineEnds, indent, false);
            ((RenderContext) engine).writeStatic(text, lineEnds, indent, true);
            assertThat(engine.buffer().toString()).isEqualTo("a\nü\na\n> ü\n> a\n> ü\n");
        }
    }

    @Test
    void renderRejectsRawByteWrites() {
        var handlebars = RuntimeHandlebars.builder().build();
        ExecutableTemplate<Object> template = (engine, ignored) -> engine.write(new byte[] {65});

        assertThatThrownBy(() -> handlebars.render(template, null))
                .isInstanceOf(UnsupportedOperationException.class)
                .hasMessage("Character output requires text, not pre-encoded bytes");
        assertThat(handlebars.renderBytes(template, null)).isEqualTo(new byte[] {65});
    }

    @Test
    void renderPreservesSurrogatePairsAcrossCharacterWrites() {
        var handlebars = RuntimeHandlebars.builder().build();
        ExecutableTemplate<Object> template = (engine, ignored) -> {
            engine.write("\ud800");
            engine.write("\udc00");
        };

        var rendered = handlebars.render(template, null);
        assertThat(rendered).isEqualTo("\ud800\udc00");

        ExecutableTemplate<Object> pair = (engine, ignored) -> engine.write("\ud800\udc00");
        assertThat(handlebars.renderBytes(pair, null)).isEqualTo(rendered.getBytes(UTF_8));
    }

    @Test
    void renderBytesUsesStandardUtf8ReplacementForUnpairedSurrogates() {
        var handlebars = RuntimeHandlebars.builder().build();
        ExecutableTemplate<Object> template = (engine, ignored) -> engine.write("x\ud800y\udc00");

        assertThat(handlebars.renderBytes(template, null)).isEqualTo("x\ud800y\udc00".getBytes(UTF_8));
    }

    @ParameterizedTest
    @MethodSource("tinyFactories")
    void charSequenceWritesMatchUtf8Encoding(OutputBufferFactory factory) {
        var text = new StringBuilder("ASCII \u00a3 \u0800 🌍 \ud800x\udc00");
        var expected = text.toString().getBytes(UTF_8);
        try (var buffer = factory.acquire()) {
            buffer.write(text);
            assertThat(buffer.toByteArray()).isEqualTo(expected);
        }

        try (var buffer = factory.acquireComposite()) {
            buffer.write(text);
            assertThat(buffer.toByteArray()).isEqualTo(expected);
        }
    }

    @Test
    void compositeCharSequenceWritesDoNotMaterializeSubsequences() {
        var text = new StringBuilder("aé🌍z");
        CharSequence noSubsequence = new CharSequence() {
            @Override
            public int length() {
                return text.length();
            }

            @Override
            public char charAt(int index) {
                return text.charAt(index);
            }

            @Override
            public CharSequence subSequence(int start, int end) {
                throw new AssertionError("Unexpected subsequence allocation");
            }
        };
        try (var buffer = OutputBufferFactory.nio()
                .initialCapacity(1)
                .direct(true)
                .build()
                .acquireComposite()) {
            buffer.write(noSubsequence);
            assertThat(buffer.toByteArray()).isEqualTo(text.toString().getBytes(UTF_8));
        }
    }

    @ParameterizedTest
    @MethodSource("factories")
    void copyingExactSizedBytesDoesNotTransferStorage(OutputBufferFactory factory) {
        try (var buffer = factory.acquire()) {
            buffer.write("x".repeat(OutputBufferFactory.DEFAULT_INITIAL_CAPACITY));
            var bytes = buffer.toByteArray();
            bytes[0] = 'y';
            assertThat(buffer.toByteBuffer().getFirst().get(0)).isEqualTo((byte) 'x');
        }
    }

    @Test
    void renderBytesReturnsCallerOwnedUtf8Bytes() {
        var handlebars = RuntimeHandlebars.builder().build();
        var template = handlebars.getInlineTemplate("café {{value}}");

        var bytes = handlebars.renderBytes(template, Map.of("value", "🌍"));
        handlebars.renderBytes(template, Map.of("value", "other"));

        assertThat(bytes).isEqualTo("café 🌍".getBytes(UTF_8));
    }

    @Test
    void renderBypassesAndRenderBytesUsesTheConfiguredBufferPool() {
        var factory = OutputBufferFactory.byteArray()
                .initialCapacity(8)
                .maxRetainedCapacity(8)
                .build();
        var handlebars = RuntimeHandlebars.builder().withBufferFactory(factory).build();
        var output = "x".repeat(64);
        var template = handlebars.getInlineTemplate(output);

        var rendered = handlebars.render(template, null);
        assertThat(rendered).isEqualTo(output);
        var pooledAfterString = factory.acquire();
        assertThat(pooledAfterString.toByteArray()).isEmpty();
        pooledAfterString.close();

        var bytes = handlebars.renderBytes(template, null);
        assertThat(bytes).isEqualTo(output.getBytes(UTF_8));
        var pooledAfterBytes = factory.acquire();
        assertThat(pooledAfterBytes.toByteArray()).isEmpty();
        assertThat(pooledAfterBytes).isNotSameAs(pooledAfterString);
        pooledAfterBytes.close();
        assertThat(rendered).isEqualTo(output);
    }

    @Test
    void renderToWritesBytesAndReleasesThePooledBuffer() throws Exception {
        var factory = OutputBufferFactory.byteArray().build();
        var handlebars = RuntimeHandlebars.builder()
                .withBufferFactory(factory)
                .withLoader(name -> name.equals("greeting") ? "café {{value}}" : null)
                .build();
        var out = new ByteArrayOutputStream();

        handlebars.renderer("greeting").to(Map.of("value", "ü"), out);

        assertThat(out.toByteArray()).isEqualTo("café ü".getBytes(UTF_8));
        var pooled = factory.acquire();
        assertThat(pooled.toByteArray()).isEmpty();
        pooled.close();
    }

    @Test
    void renderToWriterWritesDecodedText() throws Exception {
        var handlebars = RuntimeHandlebars.builder()
                .withLoader(name -> name.equals("t") ? "café {{#each items}}[{{this}}]{{/each}} {{{raw}}}" : null)
                .build();
        var out = new java.io.StringWriter();

        handlebars.renderer("t").to(Map.of("items", List.of(1, 2), "raw", "<b>"), out);

        assertThat(out.toString()).isEqualTo("café [1][2] <b>");
    }

    @Test
    void streamToWritesUtf8DirectlyWithoutClosingOrFlushingDestinations() throws Exception {
        var handlebars = RuntimeHandlebars.builder()
                .withLoader(name -> name.equals("t") ? "café {{#each items}}[{{this}}]{{/each}}" : null)
                .build();
        var streamClosed = new AtomicBoolean();
        var streamFlushed = new AtomicBoolean();
        var out = new ByteArrayOutputStream() {
            @Override
            public void close() {
                streamClosed.set(true);
            }

            @Override
            public void flush() {
                streamFlushed.set(true);
            }
        };
        var writerClosed = new AtomicBoolean();
        var writerFlushed = new AtomicBoolean();
        var writer = new java.io.StringWriter() {
            @Override
            public void close() {
                writerClosed.set(true);
            }

            @Override
            public void flush() {
                writerFlushed.set(true);
            }
        };

        handlebars.renderer("t").streamTo(Map.of("items", List.of("🌍", "ü")), out);
        handlebars.renderer("t").streamTo(Map.of("items", List.of("🌍", "ü")), writer);

        assertThat(out.toByteArray()).isEqualTo("café [🌍][ü]".getBytes(UTF_8));
        assertThat(writer.toString()).isEqualTo("café [🌍][ü]");
        assertThat(streamClosed.get()).isFalse();
        assertThat(streamFlushed.get()).isFalse();
        assertThat(writerClosed.get()).isFalse();
        assertThat(writerFlushed.get()).isFalse();
    }

    @Test
    void streamToWriterDecodesUtf8AcrossByteWrites() throws Exception {
        var handlebars = RuntimeHandlebars.builder().build();
        var writer = new java.io.StringWriter();
        var bytes = "🌍".getBytes(UTF_8);
        ExecutableTemplate<Object> template = (engine, ignored) -> {
            for (byte value : bytes) {
                engine.write(new byte[] {value});
            }
        };

        handlebars.renderer(template).streamTo(null, writer);

        assertThat(writer.toString()).isEqualTo("🌍");
    }

    @Test
    void streamToLeavesPartialOutputWhenRenderingFails() {
        var handlebars = RuntimeHandlebars.builder().build();
        ExecutableTemplate<Object> template = (engine, ignored) -> {
            engine.write("partial");
            throw new IllegalStateException("boom");
        };
        var out = new ByteArrayOutputStream();

        assertThatThrownBy(() -> handlebars.renderer(template).streamTo(null, out))
                .hasMessage("boom");
        assertThat(out.toString(UTF_8)).isEqualTo("partial");
    }

    @Test
    void streamToPropagatesDestinationIoFailures() {
        var handlebars = RuntimeHandlebars.builder().build();
        var failure = new IOException("destination failed");
        OutputStream out = new OutputStream() {
            @Override
            public void write(int value) throws IOException {
                throw failure;
            }
        };

        assertThatThrownBy(() -> handlebars
                        .renderer(handlebars.getInlineTemplate("hello"))
                        .streamTo(null, out))
                .isInstanceOf(TemplateException.class)
                .hasCause(failure);
    }

    @Test
    void renderToWritesNothingWhenRenderingFails() {
        var handlebars = RuntimeHandlebars.builder().build();
        ExecutableTemplate<Object> template = (engine, ignored) -> {
            engine.write("partial");
            throw new IllegalStateException("boom");
        };
        var out = new ByteArrayOutputStream();

        assertThatThrownBy(() -> handlebars.renderer(template).to(null, out)).hasMessage("boom");
        assertThat(out.size()).isZero();
    }

    @ParameterizedTest
    @MethodSource("factories")
    void renderToByteBufferRespectsPositionAndLimit(OutputBufferFactory factory) {
        var handlebars = RuntimeHandlebars.builder()
                .withBufferFactory(factory)
                .withLoader(name -> name.equals("greeting") ? "Hi {{name}}" : null)
                .build();
        var expected = "Hi café 🌍".getBytes(UTF_8);
        var out = ByteBuffer.allocateDirect(expected.length + 4);
        out.position(2).limit(expected.length + 2);

        int written = handlebars.renderer("greeting").to(Map.of("name", "café 🌍"), out);

        assertThat(written).isEqualTo(expected.length);
        assertThat(out.position()).isEqualTo(expected.length + 2);
        assertThat(out.limit()).isEqualTo(expected.length + 2);
        assertThat(out.get(0)).isZero();
        assertThat(out.get(1)).isZero();
        var actual = new byte[written];
        out.get(2, actual);
        assertThat(actual).isEqualTo(expected);
    }

    @Test
    void renderToByteBufferDoesNotPartiallyWriteOnOverflowAndReleasesOutput() {
        var factory = OutputBufferFactory.byteArray().build();
        var pooled = factory.acquire();
        pooled.close();
        var handlebars = RuntimeHandlebars.builder().withBufferFactory(factory).build();
        var out = ByteBuffer.wrap("sentinel".getBytes(UTF_8));
        out.position(2).limit(5).mark();

        assertThatThrownBy(() -> handlebars
                        .renderer(handlebars.getInlineTemplate("too large"))
                        .to(null, out))
                .isInstanceOf(BufferOverflowException.class);

        assertThat(out.position()).isEqualTo(2);
        assertThat(out.limit()).isEqualTo(5);
        assertThat(out.array()).isEqualTo("sentinel".getBytes(UTF_8));
        assertThat(out.reset().position()).isEqualTo(2);
        try (var reused = factory.acquire()) {
            assertThat(reused).isSameAs(pooled);
            assertThat(reused.toByteArray()).isEmpty();
        }
    }

    @Test
    void renderToByteBufferRejectsReadOnlyDestinations() {
        var handlebars = RuntimeHandlebars.builder().build();
        var out = ByteBuffer.allocate(16).asReadOnlyBuffer();

        assertThatThrownBy(() -> handlebars
                        .renderer(handlebars.getInlineTemplate("hello"))
                        .to(null, out))
                .isInstanceOf(ReadOnlyBufferException.class);
        assertThat(out.position()).isZero();
    }

    @Test
    void renderFailureDoesNotModifyByteBufferOrInvokeCallback() {
        var handlebars = Handlebars.builder().build();
        var failure = new IllegalStateException("render failed");
        ExecutableTemplate<Object> template = (engine, ignored) -> {
            engine.write("partial");
            throw failure;
        };
        var out = ByteBuffer.wrap("sentinel".getBytes(UTF_8));
        var invoked = new AtomicBoolean();

        assertThatThrownBy(() -> handlebars.renderer(template).to(null, out)).isSameAs(failure);
        assertThatThrownBy(() -> handlebars.renderer(template).to(null, views -> invoked.set(true)))
                .isSameAs(failure);

        assertThat(out.position()).isZero();
        assertThat(out.array()).isEqualTo("sentinel".getBytes(UTF_8));
        assertThat(invoked).isFalse();
    }

    @ParameterizedTest
    @MethodSource("factories")
    void renderToChannelHandlesShortWritesAndKeepsChannelOpen(OutputBufferFactory factory) throws Exception {
        var handlebars = RuntimeHandlebars.builder()
                .withBufferFactory(factory)
                .withLoader(name -> name.equals("greeting") ? "Hi {{name}}" : null)
                .build();
        var out = new ByteArrayOutputStream();
        var channel = new WritableByteChannel() {
            private boolean open = true;

            @Override
            public int write(ByteBuffer src) {
                int count = Math.min(2, src.remaining());
                var bytes = new byte[count];
                src.get(bytes);
                out.writeBytes(bytes);
                return count;
            }

            @Override
            public boolean isOpen() {
                return open;
            }

            @Override
            public void close() {
                open = false;
            }
        };

        handlebars.renderer("greeting").to(Map.of("name", "café 🌍"), channel);

        assertThat(out.toString(UTF_8)).isEqualTo("Hi café 🌍");
        assertThat(channel.isOpen()).isTrue();
    }

    @Test
    void renderToChannelPropagatesIoFailureAndReleasesOutput() {
        var factory = OutputBufferFactory.byteArray().build();
        var pooled = factory.acquire();
        pooled.close();
        var handlebars = RuntimeHandlebars.builder().withBufferFactory(factory).build();
        var failure = new IOException("write failed");
        var channel = Channels.newChannel(new OutputStream() {
            @Override
            public void write(int value) throws IOException {
                throw failure;
            }
        });

        assertThatThrownBy(() -> handlebars
                        .renderer(handlebars.getInlineTemplate("hello"))
                        .to(null, channel))
                .isSameAs(failure);
        assertThat(channel.isOpen()).isTrue();
        try (var reused = factory.acquire()) {
            assertThat(reused).isSameAs(pooled);
            assertThat(reused.toByteArray()).isEmpty();
        }
    }

    @Test
    void renderToChannelRejectsZeroProgress() {
        var handlebars = RuntimeHandlebars.builder().build();
        var channel = new WritableByteChannel() {
            @Override
            public int write(ByteBuffer src) {
                return 0;
            }

            @Override
            public boolean isOpen() {
                return true;
            }

            @Override
            public void close() {
                throw new AssertionError("Channel must not be closed");
            }
        };

        assertThatThrownBy(() -> handlebars
                        .renderer(handlebars.getInlineTemplate("hello"))
                        .to(null, channel))
                .isInstanceOf(IOException.class)
                .hasMessage("Output channel made no progress");
    }

    @ParameterizedTest
    @MethodSource("factories")
    void renderToCallbackBorrowsReadOnlyViews(OutputBufferFactory factory) {
        var handlebars = RuntimeHandlebars.builder()
                .withBufferFactory(factory)
                .withLoader(name -> name.equals("greeting") ? "Hi {{name}}" : null)
                .build();
        var out = new ByteArrayOutputStream();
        var invoked = new AtomicBoolean();

        handlebars.renderer("greeting").to(Map.of("name", "café 🌍"), views -> {
            invoked.set(true);
            for (var view : views) {
                assertThat(view.isReadOnly()).isTrue();
                var bytes = new byte[view.remaining()];
                view.get(bytes);
                out.writeBytes(bytes);
            }
        });

        assertThat(invoked).isTrue();
        assertThat(out.toString(UTF_8)).isEqualTo("Hi café 🌍");
    }

    @Test
    void renderToCallbackReleasesOutputWhenTheCallbackFails() {
        var factory = OutputBufferFactory.byteArray().build();
        var pooled = factory.acquire();
        pooled.close();
        var handlebars = RuntimeHandlebars.builder().withBufferFactory(factory).build();
        var failure = new IllegalStateException("callback failed");

        assertThatThrownBy(() -> handlebars
                        .renderer(handlebars.getInlineTemplate("hello"))
                        .to(null, views -> {
                            throw failure;
                        }))
                .isSameAs(failure);

        try (var reused = factory.acquire()) {
            assertThat(reused).isSameAs(pooled);
            assertThat(reused.toByteArray()).isEmpty();
        }
    }

    @ParameterizedTest
    @MethodSource("tinyFactories")
    void compositeWritesAllChunksToByteBufferAndChannel(OutputBufferFactory factory) throws Exception {
        var expected = "café 🌍".getBytes(UTF_8);
        try (var composite = factory.acquireComposite()) {
            composite.write(expected);
            var tooSmall = ByteBuffer.allocate(expected.length - 1);
            assertThatThrownBy(() -> composite.writeTo(tooSmall)).isInstanceOf(BufferOverflowException.class);
            assertThat(tooSmall.position()).isZero();
            assertThat(tooSmall.array()).containsOnly((byte) 0);

            var buffer = ByteBuffer.allocate(expected.length);
            assertThat(composite.writeTo(buffer)).isEqualTo(expected.length);
            assertThat(buffer.array()).isEqualTo(expected);

            var stream = new ByteArrayOutputStream();
            var channel = Channels.newChannel(stream);
            composite.writeTo(channel);
            assertThat(stream.toByteArray()).isEqualTo(expected);
            assertThat(channel.isOpen()).isTrue();
            assertThat(composite.toString()).isEqualTo("café 🌍");
        }
    }

    @Test
    void renderMethodsResolveTemplatesByName() {
        var handlebars = RuntimeHandlebars.builder()
                .withLoader(name -> name.equals("greeting") ? "Hi {{name}}" : null)
                .build();
        var model = Map.of("name", "Ana");

        assertThat(handlebars.render("greeting", model)).isEqualTo("Hi Ana");
        assertThat(handlebars.renderBytes("greeting", model)).isEqualTo("Hi Ana".getBytes(UTF_8));
        assertThatThrownBy(() -> handlebars.render("missing", model)).isInstanceOf(TemplateException.NotFound.class);
    }

    @Test
    void closingTheEngineReleasesItsBuffer() {
        var handlebars = RuntimeHandlebars.builder().build();
        OutputBuffer out;
        try (var engine = handlebars.newSession()) {
            out = engine.buffer();
            handlebars.getInlineTemplate("hi").render(engine, Map.of());
        }
        assertThatThrownBy(() -> out.write("x")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void renderSessionExposesOnlyOutputAndLifecycleOperations() {
        var publicMethods = java.util.Arrays.stream(RenderSession.class.getDeclaredMethods())
                .filter(method -> java.lang.reflect.Modifier.isPublic(method.getModifiers()))
                .map(java.lang.reflect.Method::getName)
                .toList();

        assertThat(publicMethods).containsExactlyInAnyOrder("close", "buffer", "write", "write", "write");
        assertThat(RenderSession.class.getConstructors()).isEmpty();
    }
}
