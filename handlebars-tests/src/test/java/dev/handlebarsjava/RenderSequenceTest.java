/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.assertj.core.api.Assertions.*;

import dev.handlebarsjava.test.HandlebarsTest;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class RenderSequenceTest {
    @Test
    void builderSnapshotsTextAndBuildsIndependentImmutableResults() {
        var mutable = new StringBuilder("first");
        var builder = RenderSequence.builder().append(mutable);
        var first = builder.build();
        mutable.append(" changed");
        builder.append('|').append(12).append((Object) null).append((CharSequence) null);
        assertThat(first.toString()).isEqualTo("first");
        assertThat(builder.build().toString()).isEqualTo("first|12nullnull");
        assertThat(RenderSequence.builder().build()).isSameAs(RenderSequence.empty());
        assertThat(RenderSequence.empty().toString()).isEmpty();
    }

    @Test
    void nestedSequencesStreamLazilyAndMaterializationCachesCharacterAccess() {
        try (var session = Handlebars.builder().build().newSession()) {
            var calls = new AtomicInteger();
            var block = TemplateBlock.create(
                    session,
                    "",
                    (engine, context) -> {
                        engine.write(Integer.toString(calls.incrementAndGet()));
                    },
                    null);
            var nested = RenderSequence.builder()
                    .append("[")
                    .append(RenderSequence.block(session, block, null, BlockScope.EMPTY))
                    .append("]")
                    .build();
            var result = RenderSequence.builder()
                    .append("<")
                    .append(nested)
                    .append(">")
                    .build();
            assertThat(calls).hasValue(0);
            session.write(result);
            session.write(result);
            assertThat(session.buffer().toString()).isEqualTo("<[1]><[2]>");
            assertThat(calls).hasValue(2);
            assertThat(result.length()).isEqualTo(5);
            assertThat(result.charAt(2)).isEqualTo('3');
            assertThat(result.subSequence(1, 4).toString()).isEqualTo("[3]");
            assertThat(result.toString()).isEqualTo("<[3]>");
            assertThat(calls).hasValue(3);
            session.write(result);
            assertThat(session.buffer().toString()).isEqualTo("<[1]><[2]><[3]>");
            assertThat(calls).hasValue(3);
        }
    }

    @Test
    void failedMaterializationRestoresOutputAndFramesAndCanBeRetried() {
        try (var session = Handlebars.builder().build().newSession()) {
            var engine = (RenderContext) session;
            var original = engine.buffer();
            engine.pushFrame("root");
            try {
                var calls = new AtomicInteger();
                var failure = new IllegalStateException("failed");
                var block = TemplateBlock.create(
                        session,
                        "",
                        (output, context) -> {
                            if (calls.incrementAndGet() == 1) {
                                output.write("discarded");
                                throw failure;
                            }
                            output.write("success");
                        },
                        null);
                var result = RenderSequence.builder()
                        .append("[")
                        .append(RenderSequence.block(session, block, "child", BlockScope.EMPTY))
                        .append("]")
                        .build();
                assertThatThrownBy(result::toString).isSameAs(failure);
                assertThat(engine.buffer()).isSameAs(original);
                assertThat(engine.buffer().toString()).isEmpty();
                assertThat(engine.peekFrame()).isEqualTo("root");
                assertThat(result.toString()).isEqualTo("[success]");
                session.write("after");
                assertThat(engine.buffer().toString()).isEqualTo("after");
            } finally {
                engine.popFrame();
            }
        }
    }

    @HandlebarsTest
    void composedBlocksDoNotExecuteUntilTheHelperResultIsWritten() {
        var calls = new AtomicInteger();
        expectTemplate("{{#wrap}}{{tick}}{{else}}inverse{{/wrap}}")
                .withHelper("tick", options -> calls.incrementAndGet())
                .withHelper("wrap", options -> {
                    var result = RenderSequence.builder()
                            .append("<b>")
                            .append(options.fn())
                            .append(RenderSequence.builder()
                                    .append("|")
                                    .append(options.inverse())
                                    .build())
                            .append("</b>")
                            .build();
                    assertThat(calls).hasValue(0);
                    return result;
                })
                .rendersTo("<b>1|inverse</b>");
        assertThat(calls).hasValue(1);
    }

    @HandlebarsTest
    void formattingStreamsRepeatedBlockNodesInsteadOfMaterializingThem() {
        var calls = new AtomicInteger();
        expectTemplate("{{#twice}}{{tick}}{{/twice}}")
                .withHelper("tick", options -> calls.incrementAndGet())
                .withHelper("twice", options -> {
                    var block = options.fn();
                    return RenderSequence.builder()
                            .append(block)
                            .append("|")
                            .append(block)
                            .build();
                })
                .withFormatter(value -> value == null ? "" : value.toString())
                .rendersTo("1|2");
        assertThat(calls).hasValue(2);
    }

    @Test
    void missingPartialResultsStreamSequencesWithoutMaterializingThem() {
        var result = new AtomicReference<RenderSequence>();
        var handlebars = Handlebars.builder()
                .withHelper("partialMissing", options -> result.get())
                .build();
        try (var session = handlebars.newSession()) {
            var engine = (RenderContext) session;
            var calls = new AtomicInteger();
            var block = TemplateBlock.create(
                    session, "", (output, context) -> output.write(Integer.toString(calls.incrementAndGet())), null);
            result.set(RenderSequence.block(session, block, null, BlockScope.EMPTY));
            engine.invokePartial("missing", null, null, null);
            engine.invokePartial("missing", null, null, null);
            assertThat(engine.buffer().toString()).isEqualTo("12");
        }
    }

    @HandlebarsTest
    void composedIterationPreservesExplicitContextsDataAndBlockParameters() {
        expectTemplate("{{#list items as |item|}}{{@index}}:{{item}}/{{../title}};{{/list}}")
                .withInput(Map.of("title", "outer", "items", List.of("a", "b")))
                .withHelper("list", options -> {
                    var output = RenderSequence.builder();
                    List<?> items = options.argument(0);
                    for (int i = 0; i < items.size(); i++) {
                        var item = items.get(i);
                        output.append(options.fn(item, new BlockScope(Map.of("index", i), item)));
                    }
                    return output.build();
                })
                .rendersTo("0:a/outer;1:b/outer;");
    }

    @HandlebarsTest
    void composedBlocksPreserveIndentationAndUtf8WhenStreamedOrMaterialized() {
        for (boolean materialize : List.of(false, true)) {
            expectTemplate("  {{> partial}}")
                    .withPartial("partial", "{{#wrap}}{{value}}\nsecond\n{{/wrap}}")
                    .withInput(Map.of("value", "\u00e9\ud83c\udf0d"))
                    .withHelper("wrap", options -> {
                        var result = RenderSequence.builder()
                                .append("[")
                                .append(options.fn())
                                .append("]")
                                .build();
                        if (materialize) {
                            assertThat(result.toString()).isEqualTo("[\u00e9\ud83c\udf0d\n  second\n]");
                        }
                        return result;
                    })
                    .rendersTo("  [\u00e9\ud83c\udf0d\n  second\n]");
        }
    }

    @HandlebarsTest
    void preservesBlockEscapingAndExplicitlyEscapedAppendsWithoutDoubleEscaping() {
        expectTemplate("{{#wrap}}{{value}}{{/wrap}}|{{inline}}|{{safe}}|{{plain}}")
                .withInput(Map.of("value", "<&>"))
                .withHelper(
                        "wrap",
                        options -> RenderSequence.builder()
                                .append("<b>")
                                .append(options.fn())
                                .append("</b>")
                                .build())
                .withHelper(
                        "inline",
                        options -> RenderSequence.builder()
                                .append(StandardEscapingStrategy.HTML.escape("<&>"))
                                .build())
                .withHelper(
                        "safe",
                        options -> new Handlebars.SafeString(
                                RenderSequence.builder().append("<i>safe</i>").build()))
                .withHelper("plain", options -> "<&>")
                .rendersTo("<b>&lt;&amp;&gt;</b>|&lt;&amp;&gt;|<i>safe</i>|&lt;&amp;&gt;");
    }

    @HandlebarsTest
    void materializedBlocksRemainCompatibleWithStringConcatenation() {
        expectTemplate("{{#wrap}}{{value}}{{/wrap}}")
                .withInput(Map.of("value", "<&>"))
                .withHelper("wrap", options -> "<b>" + options.fn() + "</b>")
                .rendersTo("<b>&lt;&amp;&gt;</b>");
    }
}
