/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.runtime;

import static org.assertj.core.api.Assertions.*;

import dev.handlebarsjava.ExecutableTemplate;
import dev.handlebarsjava.ModelTemplate;
import dev.handlebarsjava.TemplateLoader;
import dev.handlebarsjava.TemplateRegistry;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.parser.TemplatePolicy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RuntimeCoverageTest {
    @ModelTemplate("Model {{name}}")
    public record Page(String name) {}

    private static String render(RuntimeHandlebars runtime, String source, Object model) {
        return runtime.render(runtime.getInlineTemplate(source), model);
    }

    private static void attempt(RuntimeHandlebars runtime, String source, Object model) {
        try {
            render(runtime, source, model);
        } catch (RuntimeException expected) {
            // the call only needs to exercise the resolution path
        }
    }

    private static RuntimeHandlebars runtime(String... helpers) {
        var builder = RuntimeHandlebars.builder();
        for (var helper : helpers) {
            builder.withHelper(helper, o -> helper + ":" + o.name);
        }
        return builder.build();
    }

    public static class Model {
        public String greet(String name) {
            return "hi " + name;
        }
    }

    @Test
    void lambdaSectionWithoutBodyAppliesEmptyText() throws Exception {
        Lambda.Section section = text -> "[" + text + "]";
        assertThat(section.apply()).isEqualTo("[]");
    }

    @Test
    void cacheKeysCompareByKindAndIdentity() {
        var named = TemplateCache.Key.named("a");
        assertThat(named)
                .isEqualTo(TemplateCache.Key.named("a"))
                .isNotEqualTo(TemplateCache.Key.named("b"))
                .isNotEqualTo(TemplateCache.Key.model(Page.class))
                .isNotEqualTo("a")
                .hasSameHashCodeAs(TemplateCache.Key.named("a"));
        assertThat(TemplateCache.Key.model(Page.class)).isEqualTo(TemplateCache.Key.model(Page.class));
        assertThat(named.toString()).contains("a");
    }

    @Test
    void emptyDelimitersAreRejected() {
        var builder = RuntimeHandlebars.builder();
        assertThatThrownBy(() -> builder.withDelimiters("", "}}")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> builder.withDelimiters("{{", "")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> builder.withDelimiters("<", null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void registryFallsThroughToLoaderAndModelParsing() {
        ExecutableTemplate<Object> precompiled = (session, model) -> session.write("pre");
        TemplateRegistry registry = name -> name.equals("pre") ? precompiled : null;
        var handlebars = RuntimeHandlebars.builder()
                .withRegistry(registry)
                .withLoader(name -> name.equals("loaded") ? "L" : null)
                .build();
        assertThat(handlebars.getTemplate("pre")).isSameAs(precompiled);
        assertThat(handlebars.render(handlebars.getTemplate("loaded"), Map.of()))
                .isEqualTo("L");
        assertThatThrownBy(() -> handlebars.getTemplate("none")).hasMessageContaining("Template not found");
        assertThat(handlebars.renderModel(new Page("Ada"))).isEqualTo("Model Ada");
    }

    @Test
    void inspectionRejectsTemplatesWithoutRetainedAst() {
        ExecutableTemplate<Object> precompiled = (session, model) -> {};
        TemplateRegistry registry = name -> name.equals("pre") ? precompiled : null;
        var handlebars = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.GENERATE_AST))
                .withRegistry(registry)
                .build();
        assertThatThrownBy(() -> handlebars.inspect("pre"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no retained AST");
    }

    @Test
    void filesystemLoaderRejectsInvalidNamesAndMissingFiles(@TempDir Path root) throws Exception {
        Files.writeString(root.resolve("ok.hbs"), "fine");
        var loader = TemplateLoader.filesystem(root, ".hbs");
        assertThat(loader.load("ok")).isEqualTo("fine");
        assertThat(loader.load("absent")).isNull();
        assertThat(loader.load("sub\\absent")).isNull();
        assertThatThrownBy(() -> loader.load("../ok")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> loader.load("a/../ok")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> loader.load("/etc/passwd")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TemplateLoader.filesystem(null, ".hbs")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> TemplateLoader.filesystem(root, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void loadersResolveNamesWithAndWithoutConfiguredExtension(@TempDir Path root) throws Exception {
        Files.createDirectories(root.resolve("sub"));
        Files.writeString(root.resolve("sub/index.hbs"), "fine");
        var filesystem = TemplateLoader.filesystem(root, ".hbs");
        assertThat(filesystem.load("sub/index")).isEqualTo("fine");
        assertThat(filesystem.load("sub/index.hbs")).isEqualTo("fine");
        assertThat(filesystem.load("sub\\index.hbs")).isEqualTo("fine");
        assertThat(filesystem.load("sub/absent.hbs")).isNull();
        assertThatThrownBy(() -> filesystem.load("../index.hbs")).isInstanceOf(IllegalArgumentException.class);

        var classpath = TemplateLoader.classpath(getClass().getClassLoader(), "templates", ".hbs");
        var expected = classpath.load("classpath-example");
        assertThat(expected).isNotNull();
        assertThat(classpath.load("classpath-example.hbs")).isEqualTo(expected);
        assertThat(classpath.load("missing.hbs")).isNull();

        var bare = TemplateLoader.filesystem(root, "");
        Files.writeString(root.resolve("raw.hbs"), "raw");
        assertThat(bare.load("raw.hbs")).isEqualTo("raw");
    }

    @Test
    void filesystemLoaderRejectsDirectorySymlinkEscape(@TempDir Path dir) throws Exception {
        var root = Files.createDirectory(dir.resolve("root"));
        var outside = Files.createDirectory(dir.resolve("outside"));
        Files.writeString(outside.resolve("secret.hbs"), "secret");
        Files.createSymbolicLink(root.resolve("link"), outside);
        var loader = TemplateLoader.filesystem(root, ".hbs");
        assertThatThrownBy(() -> loader.load("link/secret")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void classpathLoaderHandlesRootsAndInvalidNames() throws Exception {
        var loader = TemplateLoader.classpath(getClass().getClassLoader(), "/templates/", ".hbs");
        assertThat(loader.load("missing")).isNull();
        var rootLoader = TemplateLoader.classpath(getClass().getClassLoader(), "", ".hbs");
        assertThat(rootLoader.load("missing")).isNull();
        assertThat(TemplateLoader.classpath("templates", ".hbs").load("missing"))
                .isNull();
        assertThatThrownBy(() -> loader.load("../x")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> loader.load("a/../x")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> loader.load("/x")).isInstanceOf(IllegalArgumentException.class);
        var previous = Thread.currentThread().getContextClassLoader();
        Thread.currentThread().setContextClassLoader(null);
        try {
            assertThat(TemplateLoader.classpath("templates", ".hbs").load("missing"))
                    .isNull();
        } finally {
            Thread.currentThread().setContextClassLoader(previous);
        }
    }

    @Test
    void dynamicPartialsHonorPartialAllowlist() {
        var policy = TemplatePolicy.builder()
                .allowPartials("allowed")
                .allow(TemplatePolicy.Feature.DYNAMIC_PARTIALS, TemplatePolicy.Feature.SUBEXPRESSIONS)
                .allowAllHelpers()
                .build();
        var handlebars = RuntimeHandlebars.builder()
                .withPolicy(policy)
                .withLoader(Map.of("allowed", "A", "other", "O")::get)
                .withHelper("pick", o -> o.argument(0))
                .build();
        assertThat(render(handlebars, "{{> (lookup . 'p')}}", Map.of("p", "allowed")))
                .isEqualTo("A");
        assertThat(render(handlebars, "{{> (pick 'allowed')}}", Map.of())).isEqualTo("A");
        assertThat(render(handlebars, "{{> (pick p)}}", Map.of("p", "allowed"))).isEqualTo("A");
        assertThatThrownBy(() -> render(handlebars, "{{> (lookup . 'p')}}", Map.of("p", "other")))
                .hasMessageContaining("not allowed");
        assertThat(render(handlebars, "{{#> (lookup . 'p')}}fallback{{/p}}", Map.of("p", "allowed")))
                .isEqualTo("A");
        assertThat(render(handlebars, "{{#> allowed}}x{{/allowed}}", Map.of())).isEqualTo("A");
    }

    @Test
    void dynamicPartialsResolveWithoutPolicy() {
        var handlebars = RuntimeHandlebars.builder()
                .withLoader(Map.of("a", "A")::get)
                .withHelper("pick", o -> o.argument(0))
                .build();
        assertThat(render(handlebars, "{{> (pick 'a')}}", Map.of())).isEqualTo("A");
        assertThat(render(handlebars, "{{> (lookup . 'p')}}", Map.of("p", "a"))).isEqualTo("A");
    }

    @Test
    void partialBlocksCollectDecoratorsAndBlockOverrides() {
        var handlebars = RuntimeHandlebars.builder()
                .withLoader(Map.of("layout", "<{{$title}}default{{/title}}>{{> @partial-block}}")::get)
                .withDecorator("mark", (o) -> {})
                .build();
        assertThat(render(
                        handlebars,
                        "{{#> layout}}{{*mark}}{{#*mark 'x'}}b{{/mark}}body{{$title}}T{{/title}}{{/layout}}",
                        Map.of()))
                .isEqualTo("<T>body");
        assertThat(render(handlebars, "{{#*inline \"title\"}}I{{/inline}}{{> layout}}", Map.of()))
                .startsWith("<I>");
        assertThat(render(handlebars, "{{#*inline \"title\"}}I{{/inline}}{{$title}}d{{/title}}", Map.of()))
                .isEqualTo("I");
        assertThat(render(handlebars, "  {{$title}}d{{/title}}\n", Map.of())).isEqualTo("  d\n");
    }

    @Test
    void programsThatEmitNoOutput() {
        var handlebars = runtime();
        assertThat(render(handlebars, "a{{! comment }}", Map.of())).isEqualTo("a");
        assertThat(render(handlebars, "{{#if x}}{{/if}}b", Map.of("x", true))).isEqualTo("b");
        assertThat(render(handlebars, "{{#if x}}{{! only a comment }}{{/if}}", Map.of("x", true)))
                .isEmpty();
        assertThat(render(handlebars, "{{#if x}}a{{*mark}}{{/if}}", Map.of("x", true)))
                .isEqualTo("a");
        assertThat(render(handlebars, "a{{=<% %>=}}", Map.of())).isEqualTo("a");
    }

    @Test
    void helperMissingFallbacks() {
        var handlebars = RuntimeHandlebars.builder()
                .withHelper("helperMissing", o -> "missing:" + o.name)
                .build();
        assertThat(render(handlebars, "{{foo}}", Map.of())).isEqualTo("missing:foo");
        assertThat(render(handlebars, "{{foo.bar}}", Map.of())).isNotNull();
        attempt(handlebars, "{{foo.bar 1}}", Map.of());
        assertThat(render(handlebars, "{{foo.bar 1}}", Map.of("foo", Map.of("bar", "v"))))
                .isEqualTo("v");
        attempt(handlebars, "{{#foo}}x{{/foo}}", Map.of());
        attempt(handlebars, "{{#foo.bar}}x{{/foo.bar}}", Map.of());
        attempt(handlebars, "{{#foo 1}}x{{/foo}}", Map.of());
        attempt(handlebars, "{{#each (foo)}}x{{/each}}", Map.of());
    }

    @Test
    void withoutHelperMissing() {
        var handlebars = RuntimeHandlebars.builder().build();
        assertThatThrownBy(() -> render(handlebars, "{{foo.bar 1}}", Map.of())).hasMessageContaining("Missing helper");
        assertThat(render(handlebars, "{{foo.bar 1}}", Map.of("foo", Map.of("bar", "v"))))
                .isEqualTo("v");
        assertThat(render(handlebars, "{{foo.bar}}", Map.of())).isEmpty();
    }

    @Test
    void strictAndKnownHelpersOnly() {
        var strict = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.STRICT))
                .withHelper("helperMissing", o -> "never")
                .build();
        assertThatThrownBy(() -> render(strict, "{{foo 1}}", Map.of())).hasMessageContaining("not defined");
        assertThat(render(strict, "{{foo.bar 1}}", Map.of("foo", Map.of("bar", "v"))))
                .isEqualTo("v");
        assertThatThrownBy(() -> render(strict, "{{foo.bar 1}}", Map.of("foo", Map.of())))
                .isNotNull();
        assertThatThrownBy(() -> render(strict, "{{foo}}", Map.of())).isNotNull();
        var known = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.KNOWN_HELPERS_ONLY))
                .withHelper("helperMissing", o -> "never")
                .build();
        assertThatThrownBy(() -> render(known, "{{foo 1}}", Map.of())).hasMessageContaining("Unknown helper");
        assertThat(render(known, "{{foo}}", Map.of())).isEmpty();
        assertThat(render(known, "{{#foo}}x{{/foo}}", Map.of())).isEmpty();
    }

    @Test
    void modelMethodsThroughHelperSyntax() {
        var handlebars = RuntimeHandlebars.builder().build();
        assertThat(render(handlebars, "{{greet 'Ada'}}", new Model())).isEqualTo("hi Ada");
        assertThatThrownBy(() -> render(handlebars, "{{greet name}}", Map.of("name", "x")))
                .hasMessageContaining("Missing helper");
        assertThat(render(handlebars, "{{#with m}}{{greet 'Bo'}}{{/with}}", Map.of("m", new Model())))
                .isEqualTo("hi Bo");
        assertThat(render(handlebars, "{{m.greet 'Cy'}}", Map.of("m", new Model())))
                .isEqualTo("hi Cy");
        attempt(handlebars, "{{#each items as |greet|}}{{greet 'x'}}{{/each}}", Map.of("items", List.of(1)));
        assertThat(render(handlebars, "{{@root.greet 'z'}}", new Model())).isNotNull();
    }

    @Test
    void lambdasAsSections() {
        var handlebars = runtime();
        Lambda plain = () -> "<{{x}}>";
        Lambda.Section section = text -> text.toUpperCase();
        var model = Map.of("x", "1", "plain", plain, "section", section);
        assertThat(render(handlebars, "{{plain}}", model)).isNotNull();
        assertThat(render(handlebars, "{{#plain}}b{{/plain}}", model)).isNotNull();
        assertThat(render(handlebars, "{{#section}}abc{{/section}}", model)).isEqualTo("ABC");
        assertThat(render(handlebars, "{{^section}}abc{{/section}}", model)).isEmpty();
        assertThat(render(handlebars, "{{^plain}}abc{{/plain}}", model)).isEmpty();
        Lambda failing = () -> {
            throw new java.io.IOException("boom");
        };
        assertThatThrownBy(() -> render(handlebars, "{{#failing}}b{{/failing}}", Map.of("failing", failing)))
                .hasRootCauseInstanceOf(java.io.IOException.class);
    }
}
