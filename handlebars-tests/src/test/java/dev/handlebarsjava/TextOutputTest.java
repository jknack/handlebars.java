/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.*;

import dev.handlebarsjava.buffer.OutputBufferFactory;
import dev.handlebarsjava.buffer.StaticText;
import dev.handlebarsjava.buffer.StringBuilderOutputBuffer;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.test.HandlebarsTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TextOutputTest {
    @HandlebarsTest
    void compilesAndRendersStaticLiteralsBeyondTheConstantPoolLimit() {
        for (var text : List.of(
                "a".repeat(70000),
                "\u4e2d".repeat(24000),
                "\0".repeat(33000),
                "a".repeat(19999) + "\ud83c\udf0d".repeat(12000))) {
            expectTemplate(text)
                    .withOption(CompilerOption.KEEP_SOURCE)
                    .rendersTo(text)
                    .hasSource(text);
        }
    }

    @HandlebarsTest
    void compilesOversizedHelperStringArguments() {
        var text = "\u4e2d".repeat(24000);
        expectTemplate("{{echo \"" + text + "\"}}")
                .withHelper("echo", options -> options.argument(0))
                .rendersTo(text);
    }

    @HandlebarsTest
    void preservesOversizedStaticAndDynamicBlockSources() {
        var text = "\u4e2d".repeat(24000);
        for (var body : List.of(text, text + "{{this}}")) {
            expectTemplate("{{#inspect}}" + body + "{{/inspect}}")
                    .withOption(CompilerOption.KEEP_SOURCE)
                    .withHelper("inspect", options -> {
                        assertThat(options.fn.toString()).isEqualTo(body);
                        return options.fn();
                    })
                    .rendersTo(text);
        }
    }

    @Test
    void precomputesByteAndCharacterNewlineOffsets() {
        var text = new StaticText("\u4e2d\n\ud83c\udf0d\n");
        assertThat(text.lineEnds()).containsExactly(4, 9);
        assertThat(text.characterLineEnds()).containsExactly(2, 5);
        assertThat(text.concat(new StaticText("x\n")).characterLineEnds()).containsExactly(2, 5, 7);
        assertThat(new StaticText("").characterLineEnds()).isEmpty();
        assertThat(new StaticText("no newline").characterLineEnds()).isEmpty();
        assertThat(new StaticText("a\r\n\n").characterLineEnds()).containsExactly(3, 4);
    }

    @Test
    void appendsToCallerBuilderAndRejectsByteWrites() {
        var builder = new StringBuilder("prefix ");
        var output = new StringBuilderOutputBuffer(builder);
        output.write(new StaticText("caf\u00e9 "));
        output.write(new StringBuilder("\ud83c\udf0d"));
        output.write((CharSequence) null);
        assertThat(builder.toString()).isEqualTo("prefix caf\u00e9 \ud83c\udf0d");
        assertThat(output.toByteArray()).isEqualTo(builder.toString().getBytes(UTF_8));
        assertThatThrownBy(() -> output.write(new byte[] {65})).isInstanceOf(UnsupportedOperationException.class);
        output.close();
        output.close();
        assertThatThrownBy(() -> output.write("stale")).isInstanceOf(IllegalStateException.class);
        assertThat(builder.toString()).isEqualTo("prefix caf\u00e9 \ud83c\udf0d");
    }

    @Test
    void nativeTextAndByteIndentationAgree() {
        for (var value : List.of("", "x", "\n", "a\nb", "a\nb\n", "\u4e2d\n\ud83c\udf0d\n", "\u00e9\r\n\nx")) {
            for (var last : List.of(false, true)) {
                for (var indent : new StaticText[] {null, new StaticText("  "), new StaticText("\u00fc ")}) {
                    var text = new StaticText(value);
                    try (var bytes = OutputBufferFactory.byteArray()
                                    .maxPooled(0)
                                    .build()
                                    .acquire();
                            var chars = new StringBuilderOutputBuffer(new StringBuilder())) {
                        bytes.writeStatic(text, indent, last);
                        chars.writeStatic(text, indent, last);
                        assertThat(chars.toString()).isEqualTo(bytes.toString());
                    }
                }
            }
        }
    }

    @Test
    void renderingDoesNotAcquireConfiguredBuffers() {
        var factory = new OutputBufferFactory() {
            @Override
            public dev.handlebarsjava.buffer.OutputBuffer acquire() {
                throw new AssertionError("String rendering must not acquire pooled byte buffers");
            }

            @Override
            public dev.handlebarsjava.buffer.OutputBuffer acquireComposite() {
                throw new AssertionError("String rendering must not acquire pooled byte buffers");
            }
        };
        var handlebars = Handlebars.builder().withBufferFactory(factory).build();
        ExecutableTemplate<String> template = (session, model) -> {
            session.write(new StaticText("Hello "));
            session.write(model);
        };
        assertThat(handlebars.render(template, "world")).isEqualTo("Hello world");
        assertThat(handlebars.render(template, "again")).isEqualTo("Hello again");
    }

    @HandlebarsTest
    void rendersStaticTextEscapingPrimitivesAndDeferredBlocks() {
        expectTemplate(
                        "caf\u00e9 {{name}} {{#each items}}[{{@index}}:{{this}}]{{/each}} {{#choose}}yes{{else}}no{{/choose}}")
                .withInput(Map.of("name", "<\u4e2d>", "items", List.of("\ud83c\udf0d", "&")))
                .withHelper("choose", options -> options.fn())
                .rendersTo("caf\u00e9 &lt;\u4e2d&gt; [0:\ud83c\udf0d][1:&amp;] yes");
    }

    @HandlebarsTest
    void matchesByteRenderingForIndentedNestedPartialsAndStaticBlocks() {
        expectTemplate("  {{> outer}}")
                .withPartial("outer", "\u00e9\n  {{> inner}}")
                .withPartial("inner", "{{#choose}}\u4e2d\n\ud83c\udf0d\n{{/choose}}")
                .withHelper("choose", options -> options.fn())
                .rendersTo("  \u00e9\n    \u4e2d\n    \ud83c\udf0d\n");
    }

    @HandlebarsTest
    void rendersInlinePartialsAndHelperCompositions() {
        expectTemplate("{{#*inline \"row\"}}\u00fc{{this}}{{/inline}}{{#wrap}}{{> row}}{{/wrap}}")
                .withInput("<")
                .withHelper(
                        "wrap",
                        options -> RenderSequence.builder()
                                .append("[")
                                .append(options.fn())
                                .append("]")
                                .build())
                .rendersTo("[\u00fc&lt;]");
    }
}
