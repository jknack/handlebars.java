/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import dev.handlebarsjava.buffer.StaticText;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.test.HandlebarsTest;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class TemplateBlockTest {
    @Test
    void staticTextPreservesSourceMetadataAndAllExecutionEntryPoints() {
        try (var session = Handlebars.builder().build().newSession()) {
            var engine = (RenderContext) session;
            var root = new Object();
            engine.pushFrame(root);
            try {
                var text = "one\ntwo\n".getBytes(UTF_8);
                var names = new String[] {"item"};
                var block =
                        TemplateBlock.staticText(engine, "original source", text, RenderContext.lineEnds(text), names);
                assertThat(block.toString()).isEqualTo("original source");
                assertThat(block.blockParams).isSameAs(names);
                block.accept(new Object());
                block.accept(new Object(), new BlockScope(Map.of("index", 99), "value"));
                block.acceptEach(new Object(), 1, "key", false, true);
                block.toTemplate().render(engine, new Object());
                assertThat(engine.buffer().toString()).isEqualTo("one\ntwo\n".repeat(4));
                assertThat(engine.peekFrame()).isSameAs(root);
            } finally {
                engine.popFrame();
            }
        }
    }

    @Test
    void staticTextUsesCurrentIndentAndRedirectedOutput() {
        try (var session = Handlebars.builder().build().newSession()) {
            var engine = (RenderContext) session;
            var text = "one\ntwo\n".getBytes(UTF_8);
            var block = TemplateBlock.staticText(engine, "source", text, RenderContext.lineEnds(text), null);
            block.accept(null);
            engine.setIndent(new StaticText("  "));
            var deferred = RenderSequence.block(engine, block, null, BlockScope.EMPTY);
            assertThat(deferred.toString()).isEqualTo("one\n  two\n");
            assertThat(engine.buffer().toString()).isEqualTo("one\ntwo\n");
            engine.write(deferred);
            assertThat(engine.buffer().toString()).isEqualTo("one\ntwo\none\n  two\n");
        }
    }

    @Test
    void staticTextIndentsTheNextLineOnlyInTheSamePartial() {
        var text = "one\ntwo\n".getBytes(UTF_8);
        for (var create : List.<Function<RenderSession, TemplateBlock>>of(
                session -> TemplateBlock.staticText(session, "source", text, RenderContext.lineEnds(text), null),
                session -> TemplateBlock.staticText(session, "source", new StaticText("one\ntwo\n"), null))) {
            ExecutableTemplate<Object> partial = (session, context) -> {
                var block = create.apply(session);
                block.accept(context);
                block.accept(context);
            };
            try (var session =
                    Handlebars.builder().withRegistry(name -> partial).build().newSession()) {
                ((RenderContext) session).invokePartial("partial", null, Map.of(), new StaticText("  "));
                session.write("end\n");
                assertThat(session.buffer().toString()).isEqualTo("one\n  two\n  one\n  two\nend\n");
            }
        }
    }

    @HandlebarsTest
    void selectsStaticBranchesAndKeepsDynamicBranches() {
        expectTemplate("{{#each this}}{{#choose @index}}even{{! comment}}{{else}}odd{{/choose}}{{/each}}")
                .withInput(List.of("first", "second"))
                .withHelper("choose", options -> options.<Integer>argument(0) == 0 ? options.fn() : options.inverse())
                .rendersTo("evenodd");
        expectTemplate("{{#choose}}hello {{this}}{{else}}empty{{/choose}}")
                .withInput("world")
                .withHelper("choose", options -> options.fn())
                .rendersTo("hello world");
    }

    @HandlebarsTest
    void preservesSourceSeparatelyFromRenderedTextAndSupportsMaterialization() {
        expectTemplate("{{#inspect}}a{{! comment}}b{{/inspect}}")
                .withOption(CompilerOption.KEEP_SOURCE)
                .withHelper("inspect", options -> {
                    assertThat(options.fn.toString()).isEqualTo("a{{! comment}}b");
                    assertThat(options.fn().toString()).isEqualTo("ab");
                    return options.fn();
                })
                .rendersTo("ab");
        expectTemplate("{{#inspect}}<b>&</b>{{/inspect}}")
                .withHelper("inspect", options -> options.fn().toString() + options.fn())
                .rendersTo("<b>&</b><b>&</b>");
    }

    @HandlebarsTest
    void keepsBlockSourceOnly() {
        expectTemplate("{{#inspect}}a{{! comment}}b{{/inspect}}")
                .withOption(CompilerOption.KEEP_BLOCK_SOURCE)
                .withHelper("inspect", options -> {
                    assertThat(options.fn.toString()).isEqualTo("a{{! comment}}b");
                    return options.fn();
                })
                .rendersTo("ab");
    }

    @HandlebarsTest
    void indentsMultilineStaticBlocksInPartials() {
        expectTemplate("  {{> partial}}")
                .withPartial("partial", "{{#choose}}one\ntwo\n{{else}}empty{{/choose}}")
                .withHelper("choose", options -> options.fn(new Object(), new BlockScope(Map.of("key", "value"))))
                .rendersTo("  one\n  two\n");
    }

    @HandlebarsTest
    void doesNotSpecializeBlocksWithDecoratorSideEffects() {
        expectTemplate("{{#choose}}{{*mark}}text{{/choose}}{{@marked}}")
                .withHelper("choose", options -> options.fn())
                .withDecorator("mark", options -> {
                    options.setData("marked", true);
                })
                .rendersTo("texttrue");
    }
}
