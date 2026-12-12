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
import dev.handlebarsjava.internal.runtime.RuntimeTemplate;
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
    void inspectionSharesCachedExecutableAndDocument() {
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
        var inspected = runtime.inspect("invoice.hbs");
        assertThat(inspected.document().templateName()).isEqualTo("invoice.hbs");
        assertThat(inspected.document().source()).isEqualTo(source);
        assertThat(runtime.render(inspected.template(), Map.of("name", "Ada"))).isEqualTo("Hello Ada!");
        assertThat(runtime.getTemplate("invoice.hbs")).isSameAs(cached);
        assertThat(inspected.template()).isSameAs(cached);
        assertThat(runtime.inspect("invoice.hbs").document()).isSameAs(inspected.document());
        assertThat(loads).hasValue(1);
    }

    @Test
    void supportsCustomDelimitersAndInlineSource() {
        var runtime = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.GENERATE_AST))
                .withDelimiters("<%", "%>")
                .build();
        var inspected = runtime.inspectInline("inline", "<%name%>");
        assertThat(inspected.document().source()).isEqualTo("<%name%>");
        assertThat(runtime.render(inspected.template(), Map.of("name", "Ada"))).isEqualTo("Ada");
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
        var inspected = runtime.inspect("invoice");
        assertThat(inspected.document().templateName()).isEqualTo("invoice");
        assertThat(runtime.render(inspected.template(), Map.of("name", "Ada"))).isEqualTo("Ada");
        assertThat(runtime.getTemplate("invoice")).isSameAs(inspected.template());
        Files.writeString(file, "changed");
        assertThat(runtime.inspect("invoice").document()).isSameAs(inspected.document());
        cache.invalidate(TemplateCache.Key.named("invoice"));
        assertThat(runtime.inspect("invoice").document().source()).isEqualTo("changed");
    }

    @Test
    void reportsMissingSourcesAndLoadingAndParsingFailures() {
        assertThatThrownBy(() -> RuntimeHandlebars.builder().build().inspect("missing"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("GENERATE_AST");
        var missing = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.GENERATE_AST))
                .withLoader(name -> null)
                .build();
        assertThatThrownBy(() -> missing.inspect("missing"))
                .isInstanceOf(TemplateException.NotFound.class)
                .hasMessageContaining("Template not found");
        var broken = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.GENERATE_AST))
                .withLoader(name -> {
                    throw new IOException("failed");
                })
                .build();
        assertThatThrownBy(() -> broken.inspect("broken"))
                .isInstanceOf(TemplateException.class)
                .hasCauseInstanceOf(IOException.class);
        assertThatThrownBy(() -> missing.inspectInline("invalid", "{{#if ok}}")).isInstanceOf(TemplateException.class);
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
        var old = runtime.inspect("page");
        source.set("new");
        assertThat(runtime.getTemplate("page")).isSameAs(old.template());
        assertThat(runtime.inspect("page").document().source()).isEqualTo("old");
        cache.invalidate(TemplateCache.Key.named("page"));
        var fresh = runtime.inspect("page");
        assertThat(fresh.template()).isNotSameAs(old.template());
        assertThat(fresh.document()).isNotSameAs(old.document());
        assertThat(fresh.document().source()).isEqualTo("new");
        assertThat(runtime.render(fresh.template(), null)).isEqualTo("new");
        cache.clear();
        assertThat(runtime.inspect("page").document()).isNotSameAs(fresh.document());
    }

    @Test
    void concurrentInspectionAndLookupShareOneParse() throws Exception {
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
                boolean inspect = i % 2 == 0;
                tasks.add(() -> inspect ? runtime.inspect("page").template() : runtime.getTemplate("page"));
            }
            for (var result : executor.invokeAll(tasks)) {
                assertThat(result.get()).isSameAs(runtime.getTemplate("page"));
            }
        }
        assertThat(loads).hasValue(1);
    }

    @Test
    void disabledAstIsNotRetainedAndInspectionDoesNotLoadSource() {
        var loads = new AtomicInteger();
        var runtime = RuntimeHandlebars.builder()
                .withLoader(name -> {
                    loads.incrementAndGet();
                    return "{{name}}";
                })
                .build();
        var template = (RuntimeTemplate) runtime.<Object>getTemplate("page");
        assertThat(template.document()).isNull();
        assertThatThrownBy(() -> runtime.inspect("page")).hasMessageContaining("GENERATE_AST");
        assertThatThrownBy(() -> runtime.inspectInline("inline", "{{name}}")).hasMessageContaining("GENERATE_AST");
        assertThat(loads).hasValue(1);
    }

    @Test
    void precompiledTemplatesAreNotReplacedWithSourceInspection() {
        ExecutableTemplate<Object> compiled = (session, context) -> {};
        var runtime = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.GENERATE_AST))
                .withRegistry(name -> compiled)
                .withLoader(name -> {
                    throw new AssertionError("Must not inspect unrelated loader source");
                })
                .build();
        assertThat(runtime.getTemplate("page")).isSameAs(compiled);
        assertThatThrownBy(() -> runtime.inspect("page")).hasMessageContaining("generated ast accessor");
    }

    @Test
    void modelInspectionSharesModelCacheAndNoopRetainsNothing() {
        var runtime = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.GENERATE_AST))
                .build();
        var model = runtime.getModelTemplate(TemplateCacheTest.User.class);
        assertThat(runtime.inspectModel(TemplateCacheTest.User.class).template())
                .isSameAs(model);
        var noop = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.GENERATE_AST))
                .withCache(TemplateCache.NOOP)
                .withLoader(name -> "source")
                .build();
        var first = noop.inspect("page");
        assertThat(noop.inspect("page").template()).isNotSameAs(first.template());
        assertThat(noop.inspect("page").document()).isNotSameAs(first.document());
    }
}
