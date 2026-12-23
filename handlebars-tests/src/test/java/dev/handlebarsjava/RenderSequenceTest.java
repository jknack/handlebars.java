/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.assertj.core.api.Assertions.*;

import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.test.HandlebarsTest;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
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
    void helperResultsKeepTheIndentationOfTheFollowingLines() {
        for (Helper wrap : List.<Helper>of(
                options -> options.fn(),
                options -> options.fn().toString(),
                options ->
                        RenderSequence.builder().append("").append(options.fn()).build(),
                options -> {
                    options.fn.accept(options.context);
                    return null;
                })) {
            expectTemplate("  {{> partial}}\nend\n")
                    .withPartial("partial", "first\n{{#wrap}}\nblock\n{{/wrap}}\nlast\n")
                    .withHelper("wrap", wrap)
                    .rendersTo("  first\n  block\n  last\nend\n");
            expectTemplate("  {{> partial}}\nend\n")
                    .withPartial("partial", "first\n{{#wrap}}\n{{#if missing}}\nblock\n{{/if}}\n{{/wrap}}\n")
                    .withHelper("wrap", wrap)
                    .rendersTo("  first\nend\n");
        }
    }

    @HandlebarsTest
    void lineBreaksOfAHelperKeepTheIndentationOfTheFollowingLine() {
        Function<Options, RenderSequence> sequence = options -> RenderSequence.builder()
                .append(options.fn())
                .append("\n")
                .append(options.inverse())
                .build();
        for (Helper line : List.<Helper>of(
                sequence::apply, options -> sequence.apply(options).toString(), options -> {
                    var result = sequence.apply(options);
                    result.length();
                    return result;
                })) {
            for (var inverse : List.of("", "{{else}}", "{{else}}{{#if missing}}inverse{{/if}}")) {
                expectTemplate("  {{> partial}}\nend\n")
                        .withPartial("partial", "first\n{{#line}}block" + inverse + "{{/line}}last\n")
                        .withHelper("line", line)
                        .rendersTo("  first\n  block\n  last\nend\n");
            }
        }
    }

    @HandlebarsTest
    void composedIterationIndentsEveryBlockWhenStreamedOrMaterialized() {
        for (boolean materialize : List.of(false, true)) {
            var calls = new AtomicInteger();
            expectTemplate("  {{> partial}}\nend\n")
                    .withPartial("partial", "first\n{{#list items}}\n- {{tick}}{{this}}\n{{/list}}\nlast\n")
                    .withInput(Map.of("items", List.of("a", "b")))
                    .withHelper("tick", options -> calls.incrementAndGet())
                    .withHelper("list", options -> {
                        var output = RenderSequence.builder();
                        for (var item : options.<List<?>>argument(0)) {
                            output.append(options.fn(item));
                        }
                        var result = output.build();
                        if (materialize) {
                            assertThat(result.toString()).isEqualTo("- 1a\n  - 2b\n");
                        }
                        return result;
                    })
                    .rendersTo("  first\n  - 1a\n  - 2b\n  last\nend\n");
            assertThat(calls).hasValue(2);
        }
    }

    @HandlebarsTest
    void textOfAHelperIsWrittenVerbatim() {
        for (boolean materialize : List.of(false, true)) {
            Helper wrap = options -> {
                var result = RenderSequence.builder()
                        .append(options.fn())
                        .append(RenderSequence.builder()
                                .append("]")
                                .append(options.inverse())
                                .build())
                        .build();
                if (materialize) result.toString();
                return result;
            };
            expectTemplate("  {{> partial}}\nend\n")
                    .withPartial("partial", "first\n{{#wrap}}\nblock\n{{else}}\ninverse{{/wrap}}|last\n")
                    .withHelper("wrap", wrap)
                    .rendersTo("  first\n  block\n]inverse|last\nend\n");
            expectTemplate("  {{> partial}}\nend\n")
                    .withPartial("partial", "first\n{{#wrap}}\n{{/wrap}}\nlast\n")
                    .withHelper("wrap", wrap)
                    .rendersTo("  first\n  ]last\nend\n");
        }
    }

    @HandlebarsTest
    void blocksWrittenByAnotherRenderStartAfterItsIndentation() {
        var pages = RuntimeHandlebars.builder()
                .withLoader(Map.of("body", "<body>\n{{{content}}}</body>\n")::get)
                .build();
        var page = pages.getInlineTemplate("  {{> body}}\n");
        expectTemplate("{{#page}}one\ntwo\n{{/page}}")
                .withHelper("page", options -> pages.render(page, Map.of("content", options.fn())))
                .rendersTo("  <body>\n  one\ntwo\n</body>\n");
    }

    @HandlebarsTest
    void blocksWrittenAsAValueDoNotIndentTheFollowingLine() {
        var pages = RuntimeHandlebars.builder().build();
        var page = pages.getInlineTemplate("open\n{{{content}}}close\n");
        for (Function<RenderSequence, Object> content :
                List.<Function<RenderSequence, Object>>of(sequence -> sequence, RenderSequence::toString)) {
            expectTemplate("  {{> partial}}\nend\n")
                    .withPartial("partial", "{{#page}}\none\ntwo\n{{/page}}\nlast\n")
                    .withHelper("page", options -> pages.render(page, Map.of("content", content.apply(options.fn()))))
                    .rendersTo("  open\none\n  two\nclose\n  last\nend\n");
            expectTemplate("  {{> partial}}\nend\n")
                    .withPartial("partial", """
                            {{#page}}
                            one
                            two
                            {{else}}
                            open
                            {{{content}}}close
                            {{/page}}
                            {{#page}}
                            {{#if missing}}
                            one
                            {{/if}}
                            {{else}}
                            open
                            {{{content}}}close
                            {{/page}}
                            """)
                    .withHelper("page", options -> options.inverse(Map.of("content", content.apply(options.fn()))))
                    .rendersTo("  open\n  one\n  two\nclose\n  open\n  close\nend\n");
        }
    }

    @HandlebarsTest
    void partialsWithoutOutputKeepTheIndentationOfTheCurrentLine() {
        var pages = RuntimeHandlebars.builder()
                .withLoader(Map.of("body", "<body>\n{{{content}}}</body>\n")::get)
                .build();
        var page = pages.getInlineTemplate("  {{> body}}\n");
        for (Function<RenderSequence, Object> content :
                List.<Function<RenderSequence, Object>>of(sequence -> sequence, RenderSequence::toString)) {
            expectTemplate("{{#page}}\n{{> message}}\ntitle\n{{/page}}\n")
                    .withPartial("message", "{{#if message}}\n{{message}}\n{{/if}}\n")
                    .withHelper("page", options -> pages.render(page, Map.of("content", content.apply(options.fn()))))
                    .rendersTo("  <body>\n  title\n</body>\n");
            expectTemplate("  {{> partial}}\nend\n")
                    .withPartial(
                            "partial",
                            "{{#page}}\n{{> message}}\n{{else}}\nopen\n{{{content}}}close\n{{/page}}\nlast\n")
                    .withPartial("message", "{{#wrap}}\n{{#if message}}\n{{message}}\n{{/if}}\n{{/wrap}}\n")
                    .withHelper("wrap", options -> options.fn())
                    .withHelper("page", options -> options.inverse(Map.of("content", content.apply(options.fn()))))
                    .rendersTo("  open\n  close\n  last\nend\n");
        }
    }

    @HandlebarsTest
    void rowsKeepTheirIndentationAfterTheyWereInspected() {
        for (boolean inspect : List.of(false, true)) {
            expectTemplate("  {{> partial}}\nend\n")
                    .withPartial(
                            "partial",
                            "first\n{{#rows items}}\n{{#if this}}\n- {{this}}\n  ok\n{{/if}}\n{{/rows}}\nlast\n")
                    .withInput(Map.of("items", List.of("a", "", "b")))
                    .withHelper("rows", options -> {
                        var output = RenderSequence.builder();
                        for (var item : options.<List<?>>argument(0)) {
                            var row = options.fn(item);
                            if (!inspect || !row.isEmpty()) output.append(row);
                        }
                        return output.build();
                    })
                    .rendersTo("  first\n  - a\n    ok\n  - b\n    ok\n  last\nend\n");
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
