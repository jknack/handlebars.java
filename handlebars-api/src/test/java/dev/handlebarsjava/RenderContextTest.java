/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static org.assertj.core.api.Assertions.*;

import dev.handlebarsjava.buffer.StaticText;
import dev.handlebarsjava.buffer.StringBuilderOutputBuffer;
import dev.handlebarsjava.lookup.PropertyLookup;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

public class RenderContextTest {
    public record Person(String name, int age) {}

    private static final class Env {
        final StringBuilder out = new StringBuilder();
        final RenderContext ctx;
        final Handlebars handlebars;

        Env(Handlebars.Builder builder) {
            handlebars = builder.build();
            ctx = (RenderContext) handlebars.newSession(new StringBuilderOutputBuffer(out));
        }
    }

    private static Handlebars.Builder base() {
        return new Handlebars.Builder() {};
    }

    private static String primitives(Env env, boolean escaped) {
        var ctx = env.ctx;
        ctx.writeFormatted(true, escaped);
        ctx.writeFormatted('<', escaped);
        ctx.writeFormatted(1, escaped);
        ctx.writeFormatted(2L, escaped);
        ctx.writeFormatted(1.5f, escaped);
        ctx.writeFormatted(2.5d, escaped);
        ctx.writeFormatted((Object) "<b>", escaped);
        return env.out.toString();
    }

    @Test
    void writeFormattedPrimitives() {
        assertThat(primitives(new Env(base()), false)).isEqualTo("true<121.52.5<b>");
        assertThat(primitives(new Env(base()), true)).isEqualTo("true&lt;121.52.5&lt;b&gt;");
        assertThat(primitives(new Env(base().withFormatter(v -> "[" + v + "]")), false))
                .isEqualTo("[true][<][1][2][1.5][2.5][<b>]");
    }

    @Test
    void customEscaperWithPrimitives() {
        var env = new Env(base().withEscapingStrategy(v -> v == null ? null : "#" + v));
        env.ctx.writeFormatted(true, true);
        env.ctx.writeFormatted('c', true);
        env.ctx.writeFormatted(1, true);
        env.ctx.writeFormatted(2L, true);
        env.ctx.writeFormatted(1.5f, true);
        env.ctx.writeFormatted(2.5d, true);
        assertThat(env.out.toString()).isEqualTo("#true#c#1#2#1.5#2.5");
    }

    @Test
    void formatVariants() {
        var env = new Env(base());
        var ctx = env.ctx;
        assertThat(ctx.format(null)).isNull();
        assertThat(ctx.format("")).isNull();
        assertThat(ctx.format(new Handlebars.SafeString("<i>"))).hasToString("<i>");
        var sequence = RenderSequence.builder().append((CharSequence) "q").build();
        assertThat(ctx.format(sequence)).isSameAs(sequence);
        assertThat(ctx.formatRaw(sequence)).isSameAs(sequence);
        assertThat(ctx.formatRaw("")).isNull();
        assertThat(ctx.formatRaw("<")).hasToString("<");
        assertThat(ctx.format("<")).hasToString("&lt;");
        ctx.writeBlockResult(null);
        ctx.writeBlockResult("x");
        ctx.writeBlockResult(7);
        ctx.write("raw");
        ctx.write(sequence);
        ctx.write(new StaticText("st"));
        assertThat(env.out.toString()).isEqualTo("x7rawqst");
        assertThat(ctx.newBuffer()).isNotNull();
        var other = (RenderContext) env.handlebars.newSession();
        assertThat(other.newBuffer()).isNotNull();
        other.close();
    }

    @Test
    void localeClockTimeZoneDefaults() {
        var plain = new Env(base());
        assertThat(plain.ctx.locale()).isEqualTo(java.util.Locale.getDefault());
        assertThat(plain.ctx.clock()).isNotNull();
        assertThat(plain.ctx.timeZone()).isNotNull();
        assertThat(plain.ctx.messages()).isNull();
        var configured = new Env(base().withLocale(java.util.Locale.FRANCE)
                .withClock(java.time.Clock.systemUTC())
                .withTimeZone(java.time.ZoneOffset.UTC));
        assertThat(configured.ctx.locale()).isEqualTo(java.util.Locale.FRANCE);
        assertThat(configured.ctx.clock()).isEqualTo(java.time.Clock.systemUTC());
        assertThat(configured.ctx.timeZone()).isEqualTo(java.time.ZoneOffset.UTC);
    }

    @Test
    void framesAndData() {
        var env = new Env(base().withData("g", "global"));
        var ctx = env.ctx;
        PropertyLookup.FallbackMode strict = PropertyLookup.STRICT;
        // no frame yet
        assertThat(ctx.peekFrame()).isNull();
        assertThat(ctx.data()).isEmpty();
        assertThat(ctx.data("x")).isNull();
        ctx.setData("ignored", 1);
        ctx.setBlockParam("ignored", 1);
        assertThat(ctx.data(0, "x", PropertyLookup.DEFAULT)).isNull();
        assertThat(ctx.parent(1)).isNull();
        assertThat(ctx.blockParam("x")).isNull();
        ctx.popFrame();

        ctx.pushFrame("root");
        assertThat(ctx.peekFrame()).isEqualTo("root");
        assertThat(ctx.data("g")).isEqualTo("global");
        assertThat(ctx.data(0, "root", strict)).isEqualTo("root");
        assertThat(ctx.data(5, "root", PropertyLookup.DEFAULT)).isNull();
        assertThat(ctx.data(0, "missing", PropertyLookup.DEFAULT)).isNull();
        assertThatThrownBy(() -> ctx.data(5, "x", strict)).isInstanceOf(IllegalArgumentException.class);

        for (int i = 0; i < 12; i++) {
            ctx.setData("k" + i, i);
        }
        ctx.setData("k1", "again");
        assertThat(ctx.data("k1")).isEqualTo("again");
        assertThat(ctx.data("k11")).isEqualTo(11);
        assertThat(ctx.data()).containsKeys("k0", "k11");

        for (int i = 0; i < 5; i++) {
            ctx.setBlockParam("b" + i, i);
        }
        ctx.setBlockParam("b0", "again");
        assertThat(ctx.blockParam("b0")).isEqualTo("again");
        assertThat(ctx.blockParam("b4")).isEqualTo(4);
        assertThat(ctx.blockParam("nope")).isNull();

        var items = Handlebars.Utils.eachIterator(List.of("a", "b"));
        items.next();
        ctx.pushEachFrame(items);
        assertThat(ctx.data("index")).isEqualTo(0);
        assertThat(ctx.data("index_1")).isEqualTo(1);
        assertThat(ctx.data("first")).isEqualTo(true);
        assertThat(ctx.data("last")).isEqualTo(false);
        assertThat(ctx.data("key")).isEqualTo(0);
        assertThat(ctx.data("other")).isNull();
        assertThat(ctx.data((String) null)).isNull();
        assertThat(ctx.data("g")).isEqualTo("global");
        assertThat(ctx.data()).containsKeys("index", "index_1", "first", "last", "key");
        ctx.setData("extra", 1);
        assertThat(ctx.data()).containsKeys("index", "extra");
        assertThat(ctx.data(0, "index", strict)).isEqualTo(0);
        assertThat(ctx.data(0, "nothing", PropertyLookup.DEFAULT)).isNull();
        assertThat(ctx.parent(1)).isEqualTo("root");
        ctx.popFrame();

        items.next();
        ctx.pushEachFrame(items, "v", "k");
        assertThat(ctx.blockParam("v")).isEqualTo("b");
        assertThat(ctx.blockParam("k")).isEqualTo(1);
        ctx.popFrame();
        ctx.pushEachFrame(items, "v", null);
        assertThat(ctx.blockParam("v")).isEqualTo("b");
        ctx.popFrame();

        ctx.pushEachFrame("c", 3, "kk", false, true, new String[] {});
        assertThat(ctx.data("last")).isEqualTo(true);
        ctx.popFrame();
        ctx.pushEachFrame("c", 3, "kk", false, true, new String[] {"x"});
        assertThat(ctx.blockParam("x")).isEqualTo("c");
        ctx.popFrame();
        ctx.pushEachFrame("c", 3, "kk", false, true, new String[] {"x", "y"});
        assertThat(ctx.blockParam("y")).isEqualTo("kk");
        ctx.popFrame();
        ctx.pushFrame("again");
        ctx.popFrame();
        ctx.popFrame();
        assertThat(ctx.peekFrame()).isNull();
    }

    @Test
    void lookups() {
        var env = new Env(base());
        var ctx = env.ctx;
        var model = Map.of("a", 1);
        assertThat(ctx.lookupProperty(model, "a", PropertyLookup.DEFAULT)).isEqualTo(1);
        assertThat(ctx.lookupCompat(model, "a", PropertyLookup.DEFAULT)).isEqualTo(1);
        assertThat(ctx.lookupCompat(model, "z", PropertyLookup.DEFAULT)).isNull();
        assertThatThrownBy(() -> ctx.lookupCompat(model, "z", PropertyLookup.STRICT))
                .isInstanceOf(IllegalArgumentException.class);
        ctx.pushFrame(Map.of("z", 9));
        ctx.pushFrame(model);
        assertThat(ctx.lookupCompat(Map.of(), "z", PropertyLookup.STRICT)).isEqualTo(9);
        assertThat(ctx.lookupCompat(Map.of(), "a", PropertyLookup.STRICT)).isEqualTo(1);
        assertThatThrownBy(() -> ctx.lookupCompat(Map.of(), "nope", PropertyLookup.STRICT))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(ctx.lookupCompat(Map.of(), "nope", PropertyLookup.DEFAULT)).isNull();
        assertThat(ctx.lookupCompat(null, "nope", (s, k, c) -> "fb")).isEqualTo("fb");
    }

    @Test
    void helpersAndDecorators() {
        var builder = base();
        builder.withHelper("boom", options -> {
            throw new java.io.IOException("boom");
        });
        builder.withDecorator("dec", options -> options.setData("decorated", true));
        var env = new Env(builder);
        var ctx = env.ctx;
        ctx.pushFrame("root");
        var options = new Options(ctx, "boom", "root", null, null, null, null, false);
        assertThat(ctx.getHelper("boom")).isNotNull();
        assertThat(ctx.getHelper("nope")).isNull();
        assertThatThrownBy(() -> ctx.invokeHelper("boom", options)).isInstanceOf(java.io.IOException.class);
        assertThatThrownBy(() -> ctx.invokeHelper(ctx.getHelper("boom"), options))
                .isInstanceOf(java.io.IOException.class);
        var missing = new Options(ctx, "nope", "root", null, null, null, null, false);
        assertThatThrownBy(() -> ctx.invokeHelper("nope", missing)).isInstanceOf(UnsupportedOperationException.class);
    }

    private static ExecutableTemplate<Object> capture(List<Object> sink) {
        return (engine, context) -> sink.add(context);
    }

    @Test
    void partials() {
        var seen = new ArrayList<Object>();
        var builder = base();
        builder.withRegistry(name -> switch (name) {
            case "p" -> capture(seen);
            case "w" -> (engine, context) -> engine.write("[w]");
            default -> null;
        });
        var env = new Env(builder);
        var ctx = env.ctx;
        ctx.pushFrame("root");
        var hash = new LinkedHashMap<String, Object>();
        hash.put("extra", "x");
        hash.put("nul", null);
        var person = new Person("Ann", 3);

        ctx.invokePartial("p", person, hash, null);
        ctx.invokePartial("p", null, hash, new StaticText("  "));
        ctx.invokePartial("p", person, Map.of(), null);
        ctx.invokePartial("w", null, Map.of(), null);
        assertThat(env.out.toString()).isEqualTo("[w]");
        @SuppressWarnings("unchecked")
        var merged = (Map<String, Object>) seen.getFirst();
        assertThat(merged).containsEntry("extra", "x").containsEntry("name", "Ann");
        assertThat(merged.get("extra")).isEqualTo("x");
        assertThat(merged.get("age")).isEqualTo(3);
        assertThat(merged.get("missing")).isNull();
        assertThat(merged.containsKey("extra")).isTrue();
        assertThat(merged.containsKey("name")).isTrue();
        assertThat(merged.containsKey("zzz")).isFalse();
        assertThat(merged.entrySet()).isNotEmpty();
        assertThat(seen.get(1)).isEqualTo(hash);
        assertThat(seen.get(2)).isSameAs(person);

        assertThatThrownBy(() -> ctx.invokePartial("nope", null, Map.of(), null))
                .isInstanceOf(TemplateException.NotFound.class)
                .hasMessageContaining("could not be found");

        // default block rendering
        var block = TemplateBlock.create(ctx, "body", (engine, context) -> engine.write("<body>"), new String[0]);
        ctx.invokePartialBlock("nope", null, Map.of(), null, block);
        ctx.invokePartialBlock("p", null, Map.of(), null, block);
        ctx.invokePartial("@partial-block", null, Map.of(), null);
        assertThat(env.out.toString()).isEqualTo("[w]<body>");
    }

    @Test
    void partialMissingHelper() {
        for (var result : new Object[] {"pm", 5, null}) {
            var builder = base();
            builder.withHelper("partialMissing", options -> result);
            var env = new Env(builder);
            env.ctx.invokePartial("nope", null, Map.of(), null);
            assertThat(env.out.toString()).isEqualTo(result == null ? "" : result.toString());
        }
        var failing = base();
        failing.withHelper("partialMissing", options -> {
            throw new java.io.IOException("pm");
        });
        var env = new Env(failing);
        assertThatThrownBy(() -> env.ctx.invokePartial("nope", null, Map.of(), null))
                .isInstanceOf(java.io.IOException.class);
    }

    @Test
    void registerInlinePartial() {
        var builder = base();
        var env = new Env(builder);
        for (var i = 0; i < 6; i++) {
            env.ctx.registerInlinePartial(
                    "p" + i, TemplateBlock.staticText(env.ctx, "source", new StaticText("text-" + i), null));
        }
        for (var i = 0; i < 6; i++) {
            assertThat(env.ctx.findInlinePartial("p" + i).apply(null).toString())
                    .isEqualTo("text-" + i);
        }
    }

    @Test
    void blocksDecoratorsAndStatics() {
        var builder = base();
        builder.withDecorator("dec", options -> options.setData("decorated", true));
        var env = new Env(builder);
        var ctx = env.ctx;
        ctx.pushFrame("root");
        var options = new Options(ctx, "dec", "root", null, null, null, null, false);
        ctx.invokeDecorator("dec", options);
        ctx.invokeDecorator("unknown", options);
        assertThat(ctx.data("decorated")).isEqualTo(true);

        var override = TemplateBlock.create(ctx, "o", (engine, context) -> engine.write("O"), new String[0]);
        assertThat(ctx.getOverrideBlock("a")).isNull();
        ctx.pushBlocks(Map.of("a", override));
        assertThat(ctx.getOverrideBlock("a")).isSameAs(override);
        assertThat(ctx.getOverrideBlock("b")).isNull();
        ctx.popBlocks(Map.of());
        ctx.renderBlock(override, null);
        TemplateBlock.NOOP.accept(null, BlockScope.EMPTY);
        TemplateBlock.NOOP.accept(null);
        assertThat(TemplateBlock.NOOP).hasToString("");
        assertThat(TemplateBlock.NOOP.blockParams).isEmpty();

        ctx.setIndent(new StaticText("  "));
        assertThat(ctx.getIndent()).isNotNull();
        ctx.setIndent(null);
        var text = "a\nb\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        var ends = RenderContext.lineEnds(text);
        assertThat(ends).containsExactly(2, 4);
        var bytes = (RenderContext) env.handlebars.newSession();
        bytes.write("raw".getBytes());
        bytes.writeStatic(text, ends, null, false);
        bytes.writeStatic(text, new int[0], "..".getBytes(), false);
        bytes.writeStatic(text, ends, "..".getBytes(), false);
        bytes.writeStatic(text, ends, "..".getBytes(), true);
        bytes.writeStatic("noeol".getBytes(), new int[0], null, true);
        bytes.writeStatic("a\nb".getBytes(), RenderContext.lineEnds("a\nb".getBytes()), "..".getBytes(), true);
        assertThat(new String(bytes.buffer().toByteArray())).startsWith("raw").contains("..b");
        bytes.close();
        ctx.writeStatic(new StaticText("s\n"), new StaticText("  "), false);
        ctx.setTrace("tag", 3, 4);
        assertThat(ctx.getTag()).isEqualTo("tag");
        assertThat(ctx.getLine()).isEqualTo(3);
        assertThat(ctx.getColumn()).isEqualTo(4);
        ctx.setOut(new StringBuilderOutputBuffer(new StringBuilder()));
        assertThat(ctx.buffer()).isNotSameAs(env.ctx.root);
    }

    private static String renderIndentedPartial(StaticText indent, Consumer<RenderContext> partial) {
        ExecutableTemplate<Object> template = (session, context) -> partial.accept((RenderContext) session);
        try (var session = base().withRegistry(name -> template).build().newSession()) {
            var ctx = (RenderContext) session;
            ctx.invokePartial("partial", null, Map.of(), indent);
            assertThat(ctx.getPendingIndent()).isNull();
            return ctx.buffer().toString();
        }
    }

    @Test
    void writesPendingIndentBeforeTheNextOutput() {
        var indent = new StaticText("  ");
        var result = renderIndentedPartial(indent, ctx -> {
            for (Runnable output : List.<Runnable>of(
                    () -> ctx.write("a"),
                    () -> ctx.write("b".getBytes()),
                    () -> ctx.write(new StaticText("c")),
                    () -> ctx.write(RenderSequence.builder().append("d").build()),
                    () -> ctx.writeFormatted(true, true),
                    () -> ctx.writeFormatted(1, true),
                    () -> ctx.writeStatic(new StaticText("e\nf"), indent, false),
                    () -> ctx.writeStatic(
                            "g\nh".getBytes(), RenderContext.lineEnds("g\nh".getBytes()), indent.bytes(), true),
                    () -> ctx.buffer().write("i"))) {
                ctx.writeStatic(new StaticText("\n"), indent, false);
                assertThat(ctx.getPendingIndent()).isSameAs(indent);
                output.run();
                assertThat(ctx.getPendingIndent()).isNull();
            }
        });
        assertThat(result).isEqualTo("\n  a\n  b\n  c\n  d\n  true\n  1\n  e\n  f\n  g\n  h\n  i");
    }

    @Test
    void emptyOutputKeepsPendingIndent() {
        var indent = new StaticText("  ");
        var result = renderIndentedPartial(indent, ctx -> {
            ctx.writeStatic(new StaticText("a\n"), indent, false);
            ctx.write("");
            ctx.write((CharSequence) null);
            ctx.write(new byte[0]);
            ctx.write(new StaticText(""));
            ctx.write(RenderSequence.empty());
            ctx.writeStatic(new StaticText(""), indent, false);
            ctx.writeBlockResult("");
            assertThat(ctx.getPendingIndent()).hasToString("  ");
        });
        assertThat(result).isEqualTo("a\n");
    }

    @Test
    void blockHelperMissingOverrides() {
        var builder = base();
        builder.withHelper("blockHelperMissing", options -> "custom");
        var env = new Env(builder);
        var block = TemplateBlock.create(env.ctx, "b", (engine, context) -> {}, new String[0]);
        assertThat(env.ctx.blockHelperMissing("n", 1, null, Map.of(), block, block))
                .isEqualTo("custom");
        var plain = new Env(base());
        assertThat(plain.ctx.blockHelperMissing("n", false, null, Map.of(), block, block))
                .isNull();
        var broken = base();
        broken.withHelper("blockHelperMissing", options -> {
            throw new java.io.IOException("x");
        });
        var failing = new Env(broken);
        assertThatThrownBy(() -> failing.ctx.blockHelperMissing("n", 1, null, Map.of(), block, block))
                .isInstanceOf(java.io.IOException.class);
        assertThat(new HashMap<String, Object>()).isEmpty();
    }
}
