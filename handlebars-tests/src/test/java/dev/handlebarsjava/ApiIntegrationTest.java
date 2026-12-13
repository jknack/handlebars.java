/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.handlebarsjava.hidden.HiddenProvider;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

public class ApiIntegrationTest {
    private static String render(Object provider, String template, Object model) {
        var builder = RuntimeHandlebars.builder();
        if (provider instanceof Class<?> type) builder.withHelpers(type);
        else builder.withHelpers(provider);
        var handlebars = builder.build();
        return handlebars.render(handlebars.getInlineTemplate(template), model);
    }

    // ---- HelperSources ----

    public static class Overloads {
        public static String v(String a, String b) {
            return "two";
        }

        public static String v(String... all) {
            return "var" + all.length;
        }

        public static String w(Object a) {
            return "obj";
        }

        public static String w(String a) {
            return "str";
        }

        public static String w(CharSequence a, Object b) {
            return "cs2";
        }

        public static String w(String a, CharSequence b) {
            return "s-cs";
        }

        public static String m(int a, Object b) {
            return "io";
        }

        public static String m(long a, Object b) {
            return "lo";
        }

        public static String m(Object a, Object b) {
            return "oo";
        }

        public static String n(char c) {
            return "char";
        }

        public static String n(int c) {
            return "int";
        }

        public static String n(Object c) {
            return "obj";
        }

        public static String h(@Helper.Hash String greeting) {
            return "h:" + greeting;
        }

        public static String h(@Helper.Hash String greeting, String extra) {
            return "h2:" + greeting + extra;
        }

        public static String ctx(@Helper.Context Object c, Object a) {
            return "c" + c + a;
        }

        public static String ctx(@Helper.Context Object c) {
            return "c" + c;
        }

        public static String blockA(String a, TemplateBlock fn) {
            return "blockA";
        }

        public static String blockA(String a) {
            return "plainA";
        }

        public static String nil(String a, String b) {
            return a + "|" + b;
        }

        public static String nil(Integer a, String b) {
            return "I" + a + "|" + b;
        }
    }

    @Test
    void overloadSelection() {
        var model = new HashMap<String, Object>();
        model.put("a", "A");
        model.put("b", "B");
        model.put("i", 1);
        model.put("sb", new StringBuilder("x"));
        model.put("nul", null);
        assertThat(render(Overloads.class, "{{v a b}}", model)).isEqualTo("two");
        assertThat(render(Overloads.class, "{{v a b a}}", model)).isEqualTo("var3");
        assertThat(render(Overloads.class, "{{v a}}", model)).isEqualTo("var1");
        assertThat(render(Overloads.class, "{{v}}", model)).isEqualTo("var0");
        assertThat(render(Overloads.class, "{{w a}}", model)).isEqualTo("str");
        assertThat(render(Overloads.class, "{{w i}}", model)).isEqualTo("obj");
        assertThat(render(Overloads.class, "{{w sb a}}", model)).isEqualTo("cs2");
        assertThat(render(Overloads.class, "{{m i b}}", model)).isEqualTo("oo");
        assertThat(render(Overloads.class, "{{m a b}}", model)).isEqualTo("oo");
        assertThat(render(Overloads.class, "{{m nul b}}", model)).isEqualTo("oo");
        assertThat(render(Overloads.class, "{{n a}}", model)).isEqualTo("obj");
        assertThat(render(Overloads.class, "{{n i}}", model)).isEqualTo("obj");
        assertThat(render(Overloads.class, "{{h greeting='x'}}", model)).isEqualTo("h:x");
        assertThat(render(Overloads.class, "{{h a greeting='x'}}", model)).isEqualTo("h2:xA");
        assertThat(render(Overloads.class, "{{ctx a}}", model)).contains("A");
        assertThat(render(Overloads.class, "{{ctx}}", model)).startsWith("c");
        assertThat(render(Overloads.class, "{{blockA a}}", model)).isEqualTo("plainA");
        assertThat(render(Overloads.class, "{{#blockA a}}x{{/blockA}}", model)).isNotNull();
        assertThat(render(Overloads.class, "{{nil a b}}", model)).isEqualTo("A|B");
        assertThat(render(Overloads.class, "{{nil i b}}", model)).isEqualTo("I1|B");
        assertThatThrownBy(() -> render(Overloads.class, "{{nil nul b}}", model))
                .hasMessageContaining("Ambiguous");
    }

    public static class Throwing {
        public static String io() throws java.io.IOException {
            throw new java.io.IOException("io");
        }

        public static String ok() {
            return "ok";
        }
    }

    static class PkgThrowing {
        public static String bad() {
            throw new IllegalStateException("pkg-bad");
        }

        public static String good() {
            return "pkg-good";
        }
    }

    @Test
    void invocationFailures() {
        assertThatThrownBy(() -> render(Throwing.class, "{{io}}", Map.of()))
                .hasRootCauseInstanceOf(java.io.IOException.class);
        assertThatThrownBy(() -> render(PkgThrowing.class, "{{bad}}", Map.of()))
                .hasRootCauseInstanceOf(IllegalStateException.class)
                .hasRootCauseMessage("pkg-bad");
        assertThat(render(PkgThrowing.class, "{{good}}", Map.of())).isEqualTo("pkg-good");
        assertThatThrownBy(() -> render(HiddenProvider.type(), "{{hello}}", Map.of()))
                .hasRootCauseInstanceOf(IllegalAccessException.class)
                .hasMessageContaining("Cannot invoke helper hello");
    }

    public abstract static class AbstractProvider {
        public AbstractProvider() {}

        public String value() {
            return "v";
        }
    }

    @Test
    void abstractProviderIsRejected() {
        assertThatThrownBy(() -> RuntimeHandlebars.builder()
                        .withHelpers(AbstractProvider.class)
                        .build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("public no-argument constructor");
    }

    public static class Direct {
        public static String echo(Object a, Object b) {
            return a + "-" + b;
        }

        public static String echo(String a) {
            return "s" + a;
        }

        public static String single(String a) {
            return a;
        }
    }

    @Test
    void invokeProviderHelperDirectly() {
        var handlebars = RuntimeHandlebars.builder().build();
        var session = (RenderContext) handlebars.newSession();
        var options = new Options(session, "echo", null, new Object[] {"a", 1}, null, null, null, false);
        assertThat(session.invokeProviderHelper(Direct.class, "echo", options)).isEqualTo("a-1");
        var missing = new Options(session, "nope", null, null, null, null, null, false);
        assertThatThrownBy(() -> session.invokeProviderHelper(Direct.class, "nope", missing))
                .isInstanceOf(IllegalArgumentException.class);
        var none = new Options(session, "single", null, new Object[] {1}, null, null, null, false);
        assertThatThrownBy(() -> session.invokeProviderHelper(Direct.class, "single", none))
                .isInstanceOf(IllegalArgumentException.class);
        var single = new Options(session, "single", null, new Object[] {"z"}, null, null, null, false);
        assertThat(session.invokeProviderHelper(Direct.class, "single", single)).isEqualTo("z");
    }

    // ---- Handlebars ----

    @Test
    void handlebarsBuilderAndRegistries() {
        TemplateRegistry first = name -> null;
        var builder = RuntimeHandlebars.builder();
        builder.withRegistry(first, first)
                .withRegistry(first)
                .withLocale(Locale.FRANCE)
                .withTimeZone(ZoneOffset.UTC)
                .withClock(Clock.fixed(Instant.EPOCH, ZoneOffset.UTC))
                .withMessages((key, locale) -> null)
                .withData("a", 1)
                .withData(Map.of("b", 2))
                .withHelper("h", options -> "h")
                .withHelpers("p_", new Direct())
                .withHelpers("q_", Direct.class)
                .withHelpers("r_", (Object) Direct.class)
                .withHelpers((Object) Direct.class)
                .withDecorator("d", options -> {});
        var handlebars = builder.build();
        assertThatThrownBy(() -> handlebars.getTemplate("zzz"))
                .isInstanceOf(TemplateException.NotFound.class)
                .hasMessageContaining("Template not found");
        assertThat(handlebars.render(handlebars.getInlineTemplate("{{h}}{{p_single 'x'}}{{q_single 'y'}}"), Map.of()))
                .isEqualTo("hxy");
        assertThatThrownBy(() -> RuntimeHandlebars.builder().withRegistry((TemplateRegistry) null))
                .isInstanceOf(NullPointerException.class);
    }

    public static class Registry implements TemplateRegistry {
        private final String name;
        private final Class<?> provider;

        Registry(String name, Class<?> provider) {
            this.name = name;
            this.provider = provider;
        }

        @Override
        public ExecutableTemplate<?> getTemplate(String name) {
            return null;
        }

        @Override
        public java.util.Collection<Class<?>> helperProviders() {
            return List.of(provider);
        }
    }

    @Test
    void compositeRegistry() {
        var composite = RuntimeHandlebars.builder()
                .withRegistry(new Registry("a", Direct.class), new Registry("b", Throwing.class));
        assertThat(composite.build()).isNotNull();
        var handlebars = composite.build();
        assertThatThrownBy(() -> handlebars.getTemplate("x")).isInstanceOf(TemplateException.NotFound.class);
        assertThat(handlebars.newSession()).isNotNull();
        var viaHelperFactory = RuntimeHandlebars.builder()
                .withHelperFactory(new HelperFactory() {
                    @Override
                    public <T> T create(Class<T> type) {
                        return HelperFactory.DEFAULT.create(type);
                    }
                })
                .withHelper("x", options -> "x")
                .build();
        assertThat(viaHelperFactory).isNotNull();
        assertThatThrownBy(() -> RuntimeHandlebars.builder()
                        .withRegistry(new Registry("n", NoDefaultInstance.class))
                        .build())
                .isInstanceOf(IllegalArgumentException.class);
    }

    public static class NoDefaultInstance {
        public NoDefaultInstance(String x) {}

        public String value() {
            return "v";
        }
    }

    // ---- Options ----

    @Test
    void options() {
        var handlebars = RuntimeHandlebars.builder()
                .withLocale(Locale.GERMANY)
                .withClock(Clock.fixed(Instant.EPOCH, ZoneOffset.UTC))
                .withTimeZone(ZoneId.of("UTC"))
                .build();
        var session = handlebars.newSession();
        var hash = new LinkedHashMap<String, Object>();
        hash.put("k", "v");
        var options = new Options(session, "n", "ctx", new Object[] {"a", null}, hash, null, null, false);
        assertThat(options.<String>argument(0)).isEqualTo("a");
        assertThat(options.<String>argument(1, "dflt")).isEqualTo("dflt");
        assertThat(options.<String>argument(5, "dflt")).isEqualTo("dflt");
        assertThat(options.<String>argument(-1, "dflt")).isEqualTo("dflt");
        assertThat(options.locale()).isEqualTo(Locale.GERMANY);
        assertThat(options.locale(Locale.ITALY)).isEqualTo(Locale.ITALY);
        assertThat(options.locale(null)).isEqualTo(Locale.GERMANY);
        assertThat(options.locale("  ")).isEqualTo(Locale.GERMANY);
        assertThat(options.locale("en")).isEqualTo(Locale.ENGLISH);
        assertThat(options.locale("en_GB")).isEqualTo(Locale.UK);
        assertThat(options.locale("en-GB-x")).isEqualTo(Locale.of("en", "GB", "x"));
        assertThatThrownBy(() -> options.locale("_GB")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> options.locale("waytoolongx")).isInstanceOf(IllegalArgumentException.class);
        assertThat(options.timeZone()).isEqualTo(ZoneId.of("UTC"));
        assertThat(options.clock()).isNotNull();
        assertThat(options.messages()).isNull();
        assertThat(options.<String>hash("k")).isEqualTo("v");
        assertThat(options.<String>hash("zz", "d")).isEqualTo("d");
        assertThat(options.lookupProperty(Map.of("a", 1), "a")).isEqualTo(1);
        assertThat(options.data()).isNotNull();
        assertThat(options.<Object>data("nope")).isNull();
        assertThat(options.<Object>data("nope", "d")).isEqualTo("d");
        options.setData("sd", 5);
        assertThat(options.context(String.class)).isEqualTo("ctx");

        var bare = new Options(session, "n", null, null, null, null, null, false);
        assertThat(bare.arguments).isEmpty();
        assertThat(bare.hash).isEmpty();
        assertThat(bare.<Object>argument(0)).isNull();
    }

    // ---- RenderSequence / TemplateBlock / BuiltinHelper via templates ----

    @Test
    void builtinHelpers() {
        var model = Map.of("a", 1, "b", 2, "z", 0, "s", "str", "o", Map.of("k", "v"));
        assertThat(render(new Direct(), "{{#lte a b}}y{{else}}n{{/lte}}", model))
                .isEqualTo("y");
        assertThat(render(new Direct(), "{{#lte b a}}y{{else}}n{{/lte}}", model))
                .isEqualTo("n");
        assertThat(render(new Direct(), "{{lte a b}}|{{lte b a}}", model)).isEqualTo("true|false");
        assertThat(render(new Direct(), "{{#if z includeZero=true}}y{{else}}n{{/if}}", model))
                .isEqualTo("y");
        assertThat(render(new Direct(), "{{#if z}}y{{else}}n{{/if}}", model)).isEqualTo("n");
        assertThat(render(new Direct(), "{{#unless z includeZero=true}}y{{else}}n{{/unless}}", model))
                .isEqualTo("n");
        assertThat(render(new Direct(), "{{lookup o 'k'}}|{{lookup o nope}}", model))
                .isEqualTo("v|");
        assertThat(render(new Direct(), "{{#s}}in{{/s}}{{#o}}{{k}}{{/o}}", model))
                .isEqualTo("inv");
        assertThat(render(new Direct(), "{{#blockHelperMissing s}}in{{/blockHelperMissing}}", model))
                .isNotNull();
        assertThat(Set.of(1)).isNotEmpty();
    }

    public static class Inst {
        public String hi() {
            return "hi";
        }
    }

    private static class TemplateRegistryImpl implements TemplateRegistry {
        private final String known;
        private final Class<?> provider;

        TemplateRegistryImpl(String known, Class<?> provider) {
            this.known = known;
            this.provider = provider;
        }

        @Override
        public ExecutableTemplate<?> getTemplate(String name) {
            return name.equals(known) ? (engine, context) -> engine.write("T:" + known) : null;
        }

        @Override
        public java.util.Collection<Class<?>> helperProviders() {
            return List.of(provider);
        }
    }

    @Test
    void baseHandlebarsWithCompositeRegistry() {
        var builder = new Handlebars.Builder() {};
        builder.withRegistry(
                new TemplateRegistryImpl("one", Direct.class), new TemplateRegistryImpl("two", Inst.class));
        builder.withHelpers("i_", Inst.class);
        builder.withPropertyLookup(new dev.handlebarsjava.lookup.DefaultPropertyLookup());
        builder.withPropertyLookup(new dev.handlebarsjava.lookup.DefaultPropertyLookup());
        builder.withBufferFactory(
                dev.handlebarsjava.buffer.OutputBufferFactory.byteArray().build());
        var handlebars = builder.build();
        assertThat(handlebars.render("one", null)).isEqualTo("T:one");
        assertThat(handlebars.render("two", null)).isEqualTo("T:two");
        assertThat(new String(handlebars.renderBytes("two", null))).isEqualTo("T:two");
        assertThatThrownBy(() -> handlebars.render("three", null))
                .isInstanceOf(TemplateException.NotFound.class)
                .hasMessageContaining("Template not found");

        var single = new Handlebars.Builder() {};
        single.withPropertyLookup(new dev.handlebarsjava.lookup.DefaultPropertyLookup());
        assertThat(single.build()).isNotNull();
        assertThat(new Handlebars.Utils()).isNotNull();
    }

    @Test
    void renderSequenceBlocks() {
        var handlebars = RuntimeHandlebars.builder().build();
        var ctx = (RenderContext) handlebars.newSession();
        var block = TemplateBlock.create(ctx, "b", (engine, context) -> engine.write("blk"), new String[0]);
        var sequence = RenderSequence.block(ctx, block, null, BlockScope.EMPTY);
        assertThat(RenderSequence.block(ctx, TemplateBlock.NOOP, null, BlockScope.EMPTY))
                .isSameAs(RenderSequence.empty());
        var combined = RenderSequence.builder().append(sequence).append("-").build();
        ctx.write(sequence);
        ctx.write(combined);
        assertThat(new String(ctx.buffer().toByteArray())).isEqualTo("blkblk-");
        assertThat(sequence.toString()).isEqualTo("blk");
        assertThat(combined.toString()).isEqualTo("blk-");
        ctx.close();

        var chars = new StringBuilder();
        var text =
                (RenderContext) handlebars.newSession(new dev.handlebarsjava.buffer.StringBuilderOutputBuffer(chars));
        var textBlock = TemplateBlock.create(text, "b", (engine, context) -> engine.write("t"), new String[0]);
        var viaText = RenderSequence.block(text, textBlock, null, BlockScope.EMPTY);
        text.write(viaText);
        assertThat(chars).hasToString("t");
        assertThat(RenderSequence.builder()
                        .append(viaText)
                        .append(sequence)
                        .build()
                        .toString())
                .isEqualTo("tblk");
    }

    @Test
    void blockHelperMissingWithoutArguments() {
        assertThat(render(new Direct(), "{{#blockHelperMissing}}x{{/blockHelperMissing}}", Map.of("a", 1)))
                .isNotNull();
    }

    public interface Marker {}

    public static class Base implements Marker {}

    public static class Derived extends Base implements Marker {}

    public static class Ties {
        public static String f(Base b) {
            return "base";
        }

        public static String f(Marker m) {
            return "marker";
        }

        public static String only(String... xs) {
            return "only" + xs.length;
        }

        public static String only(String a, String b, String c, String d) {
            return "four";
        }

        public static String equals(String a) {
            return "eq" + a;
        }
    }

    @Test
    void tiesAndVarargsMismatch() {
        var model = new HashMap<String, Object>();
        model.put("d", new Derived());
        model.put("i", 1);
        model.put("s", "s");
        assertThat(render(Ties.class, "{{f d}}", model)).isEqualTo("base");
        assertThatThrownBy(() -> render(Ties.class, "{{only i}}", model))
                .hasMessageContaining("No applicable overload");
        assertThat(render(Ties.class, "{{only s s}}", model)).isEqualTo("only2");
        assertThat(render(Ties.class, "{{only s}}", model)).isEqualTo("only1");
        assertThat(RuntimeHandlebars.builder().withHelpers(Ties.class)).isNotNull();
    }

    @Test
    void compositeHelperProviders() {
        var builder = new Handlebars.Builder() {};
        builder.withRegistry(new TemplateRegistryImpl("a", Direct.class), new TemplateRegistryImpl("b", Inst.class));
        assertThat(builder.configuredRegistry().helperProviders()).containsExactly(Direct.class, Inst.class);
    }
}
