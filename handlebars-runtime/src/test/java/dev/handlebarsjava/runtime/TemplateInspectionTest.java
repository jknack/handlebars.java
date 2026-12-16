/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.runtime;

import static org.assertj.core.api.Assertions.*;

import dev.handlebarsjava.ExecutableTemplate;
import dev.handlebarsjava.TemplateException;
import dev.handlebarsjava.TemplateLoader;
import dev.handlebarsjava.parser.CompilerOption;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TemplateInspectionTest {
    @Test
    void inspectionSharesCachedExecutableAndAst() {
        var loads = new AtomicInteger();
        var source = "{{! retained in ast}}Hello {{name}}!";
        var runtime = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.GENERATE_AST))
                .withLoader(name -> {
                    loads.incrementAndGet();
                    return source;
                })
                .build();
        var cached = runtime.getTemplate("invoice.hbs");
        assertThat(cached.ast().templateName()).isEqualTo("invoice.hbs");
        assertThat(cached.ast().source()).isEqualTo(source);
        assertThat(runtime.render(cached, Map.of("name", "Ada"))).isEqualTo("Hello Ada!");
        assertThat(runtime.getTemplate("invoice.hbs")).isSameAs(cached);
        assertThat(runtime.getTemplate("invoice.hbs").ast()).isSameAs(cached.ast());
        assertThat(loads).hasValue(1);
    }

    @Test
    void supportsCustomDelimitersAndInlineSource() {
        var runtime = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.GENERATE_AST))
                .withDelimiters("<%", "%>")
                .build();
        var inline = runtime.getInlineTemplate("inline", "<%name%>");
        assertThat(inline.ast().source()).isEqualTo("<%name%>");
        assertThat(runtime.render(inline, Map.of("name", "Ada"))).isEqualTo("Ada");
        assertThatThrownBy(() -> runtime.getTemplate("inline")).hasMessageContaining("Template not found");
    }

    @Test
    void inspectsFilesystemTemplatesThroughLoader(@TempDir Path directory) throws Exception {
        var file = directory.resolve("invoice.hbs");
        Files.writeString(file, "{{name}}");
        var cache = TemplateCache.concurrentMap();
        var runtime = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.GENERATE_AST))
                .withLoader(TemplateLoader.filesystem(directory, ".hbs"))
                .withCache(cache)
                .build();
        var template = runtime.getTemplate("invoice");
        assertThat(template.ast().templateName()).isEqualTo("invoice");
        assertThat(runtime.render(template, Map.of("name", "Ada"))).isEqualTo("Ada");
        assertThat(runtime.getTemplate("invoice")).isSameAs(template);
        Files.writeString(file, "changed");
        assertThat(runtime.getTemplate("invoice").ast()).isSameAs(template.ast());
        cache.invalidate(TemplateCache.Key.named("invoice"));
        assertThat(runtime.getTemplate("invoice").ast().source()).isEqualTo("changed");
    }

    @Test
    void reportsMissingSourcesAndLoadingAndParsingFailures() {
        var missing = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.GENERATE_AST))
                .withLoader(name -> null)
                .build();
        assertThatThrownBy(() -> missing.getTemplate("missing"))
                .isInstanceOf(TemplateException.NotFound.class)
                .hasMessageContaining("Template not found");
        var broken = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.GENERATE_AST))
                .withLoader(name -> {
                    throw new IOException("failed");
                })
                .build();
        assertThatThrownBy(() -> broken.getTemplate("broken"))
                .isInstanceOf(TemplateException.class)
                .hasCauseInstanceOf(IOException.class);
        assertThatThrownBy(() -> missing.getInlineTemplate("invalid", "{{#if ok}}"))
                .isInstanceOf(TemplateException.class);
    }

    @Test
    void invalidationAndClearReplaceExecutableAndAstTogether() {
        var source = new AtomicReference<>("old");
        var cache = TemplateCache.concurrentMap();
        var runtime = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.GENERATE_AST))
                .withCache(cache)
                .withLoader(name -> source.get())
                .build();
        var old = runtime.getTemplate("page");
        source.set("new");
        assertThat(runtime.getTemplate("page")).isSameAs(old);
        assertThat(runtime.getTemplate("page").ast().source()).isEqualTo("old");
        cache.invalidate(TemplateCache.Key.named("page"));
        var fresh = runtime.getTemplate("page");
        assertThat(fresh).isNotSameAs(old);
        assertThat(fresh.ast()).isNotSameAs(old.ast());
        assertThat(fresh.ast().source()).isEqualTo("new");
        assertThat(runtime.render(fresh, null)).isEqualTo("new");
        cache.clear();
        assertThat(runtime.getTemplate("page").ast()).isNotSameAs(fresh.ast());
    }

    @Test
    void concurrentLookupsShareOneParse() throws Exception {
        var loads = new AtomicInteger();
        var runtime = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.GENERATE_AST))
                .withLoader(name -> {
                    loads.incrementAndGet();
                    return "{{name}}";
                })
                .build();
        try (var executor = Executors.newFixedThreadPool(8)) {
            var tasks = new ArrayList<Callable<ExecutableTemplate<?>>>();
            for (int i = 0; i < 32; i++) {
                tasks.add(() -> runtime.getTemplate("page"));
            }
            for (var result : executor.invokeAll(tasks)) {
                assertThat(result.get()).isSameAs(runtime.getTemplate("page"));
            }
        }
        assertThat(loads).hasValue(1);
    }

    @Test
    void disabledAstIsNotRetained() {
        var runtime = RuntimeHandlebars.builder().withLoader(name -> "{{name}}").build();
        assertThat(runtime.getTemplate("page").ast()).isNull();
        assertThat(runtime.getInlineTemplate("inline", "{{name}}").ast()).isNull();
    }

    @Test
    void precompiledTemplatesAreNotReplacedWithSourceParsing() {
        ExecutableTemplate<Object> compiled = (session, context) -> {};
        var runtime = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.GENERATE_AST))
                .withRegistry(name -> compiled)
                .withLoader(name -> {
                    throw new AssertionError("Must not load unrelated loader source");
                })
                .build();
        assertThat(runtime.getTemplate("page")).isSameAs(compiled);
        assertThat(runtime.getTemplate("page").ast()).isNull();
    }

    @Test
    void modelTemplatesRetainAstAndNoopCacheReparses() {
        var runtime = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.GENERATE_AST))
                .build();
        var model = runtime.getModelTemplate(TemplateCacheTest.User.class);
        assertThat(model.ast()).isNotNull();
        assertThat(runtime.getModelTemplate(TemplateCacheTest.User.class)).isSameAs(model);
        var noop = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.GENERATE_AST))
                .withCache(TemplateCache.NOOP)
                .withLoader(name -> "source")
                .build();
        var first = noop.getTemplate("page");
        assertThat(noop.getTemplate("page")).isNotSameAs(first);
        assertThat(noop.getTemplate("page").ast()).isNotSameAs(first.ast());
    }
}
