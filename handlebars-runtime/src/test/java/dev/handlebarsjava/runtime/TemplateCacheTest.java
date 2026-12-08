/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.runtime;

import static org.assertj.core.api.Assertions.*;

import dev.handlebarsjava.ExecutableTemplate;
import dev.handlebarsjava.ModelTemplate;
import dev.handlebarsjava.TemplateException;
import dev.handlebarsjava.parser.CompilerOption;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class TemplateCacheTest {
    @ModelTemplate("Model {{name}}")
    public record User(String name) {}

    @Test
    void keysHaveStableDistinctIdentities() {
        assertThat(TemplateCache.Key.named("page")).isEqualTo(TemplateCache.Key.named("page"));
        assertThat(TemplateCache.Key.named("page").hashCode())
                .isEqualTo(TemplateCache.Key.named("page").hashCode());
        assertThat(TemplateCache.Key.named(User.class.getName())).isNotEqualTo(TemplateCache.Key.model(User.class));
        assertThat(TemplateCache.Key.model(User.class)).isEqualTo(TemplateCache.Key.model(User.class));
        assertThat(TemplateCache.Key.model(User.class)).isNotEqualTo(TemplateCache.Key.model(String.class));
    }

    @Test
    void defaultCacheComputesOnceAcrossThreads() throws Exception {
        var cache = TemplateCache.concurrentMap();
        var key = TemplateCache.Key.named("page");
        var calls = new AtomicInteger();
        ExecutableTemplate<Object> template = (session, context) -> {};
        try (var executor = Executors.newFixedThreadPool(8)) {
            var tasks = new ArrayList<Callable<ExecutableTemplate<?>>>();
            for (int i = 0; i < 32; i++) {
                tasks.add(() -> cache.get(key, k -> {
                    calls.incrementAndGet();
                    return template;
                }));
            }
            for (var result : executor.invokeAll(tasks)) {
                assertThat(result.get()).isSameAs(template);
            }
        }
        assertThat(calls).hasValue(1);
        cache.invalidate(key);
        cache.get(key, k -> {
            calls.incrementAndGet();
            return template;
        });
        assertThat(calls).hasValue(2);
        cache.clear();
        cache.get(key, k -> {
            calls.incrementAndGet();
            return template;
        });
        assertThat(calls).hasValue(3);
    }

    @Test
    void missingTemplatesAndFailuresAreNotCached() {
        for (var cache : new TemplateCache[] {TemplateCache.concurrentMap(), TemplateCache.NOOP}) {
            var key = TemplateCache.Key.named("page");
            var failure = new IllegalArgumentException("broken");
            assertThat(cache.get(key, k -> null)).isNull();
            assertThatThrownBy(() -> cache.get(key, k -> {
                        throw failure;
                    }))
                    .isSameAs(failure);
            ExecutableTemplate<Object> template = (session, context) -> {};
            assertThat(cache.get(key, k -> template)).isSameAs(template);
        }
    }

    @Test
    void customCacheReceivesEveryCacheableTemplateKind() {
        var keys = new HashSet<TemplateCache.Key>();
        var delegate = TemplateCache.concurrentMap();
        TemplateCache cache = (key, factory) -> {
            keys.add(key);
            return delegate.get(key, factory);
        };
        var loads = new AtomicInteger();
        var runtime = RuntimeHandlebars.builder()
                .withCache(cache)
                .withOptions(Set.of(CompilerOption.GENERATE_AST))
                .withLoader(name -> {
                    loads.incrementAndGet();
                    return "Loaded {{name}}";
                })
                .build();
        var named = runtime.getTemplate("page");
        var model = runtime.getModelTemplate(User.class);
        assertThat(runtime.getTemplate("page")).isSameAs(named);
        assertThat(runtime.getModelTemplate(User.class)).isSameAs(model);
        assertThat(runtime.inspect("page").template()).isSameAs(named);
        assertThat(runtime.inspectModel(User.class).template()).isSameAs(model);
        var document = runtime.inspect("page").document();
        assertThat(runtime.renderModel(new User("Ada"))).isEqualTo("Model Ada");
        assertThat(runtime.render(runtime.getInlineTemplate("{{> page}}"), Map.of("name", "Ada")))
                .isEqualTo("Loaded Ada");
        assertThat(loads).hasValue(1);
        assertThat(keys)
                .containsExactlyInAnyOrder(TemplateCache.Key.named("page"), TemplateCache.Key.model(User.class));
        assertThat(runtime.getInlineTemplate("same", "inline"))
                .isNotSameAs(runtime.getInlineTemplate("same", "inline"));
        delegate.invalidate(TemplateCache.Key.named("page"));
        assertThat(runtime.getTemplate("page")).isNotSameAs(named);
        assertThat(runtime.inspect("page").document()).isNotSameAs(document);
        assertThat(loads).hasValue(2);
        delegate.clear();
        assertThat(runtime.getTemplate("page")).isNotSameAs(named);
        assertThat(runtime.getModelTemplate(User.class)).isNotSameAs(model);
    }

    @Test
    void noopDisablesNamedAndModelCaching() {
        var runtime = RuntimeHandlebars.builder()
                .withCache(TemplateCache.NOOP)
                .withLoader(name -> "Loaded")
                .build();
        assertThat(runtime.getTemplate("page")).isNotSameAs(runtime.getTemplate("page"));
        assertThat(runtime.getModelTemplate(User.class)).isNotSameAs(runtime.getModelTemplate(User.class));
        assertThat(runtime.renderModel(new User("Ada"))).isEqualTo("Model Ada");
        assertThat(TemplateCache.NOOP).isNotInstanceOf(TemplateCache.Evictable.class);
        assertThat(runtime.cache()).isSameAs(TemplateCache.NOOP);
    }

    @Test
    void runtimeRetriesMissingFailedAndInvalidSources() {
        var calls = new AtomicInteger();
        var failure = new IOException("unavailable");
        var runtime = RuntimeHandlebars.builder()
                .withLoader(name -> {
                    return switch (calls.incrementAndGet()) {
                        case 1 -> null;
                        case 2 -> throw failure;
                        case 3 -> "{{#if}}";
                        default -> "Ready";
                    };
                })
                .build();
        assertThatThrownBy(() -> runtime.getTemplate("page")).isInstanceOf(TemplateException.NotFound.class);
        assertThatThrownBy(() -> runtime.getTemplate("page"))
                .isInstanceOf(TemplateException.class)
                .hasCause(failure);
        assertThatThrownBy(() -> runtime.getTemplate("page")).isInstanceOf(TemplateException.class);
        var template = runtime.getTemplate("page");
        assertThat(runtime.render(template, null)).isEqualTo("Ready");
        assertThat(runtime.getTemplate("page")).isSameAs(template);
        assertThat(calls).hasValue(4);
    }

    @Test
    void namedRegistryTemplatesBypassCache() {
        ExecutableTemplate<Object> compiled = (session, context) -> {};
        var runtime = RuntimeHandlebars.builder()
                .withRegistry(name -> compiled)
                .withCache((key, factory) -> {
                    throw new AssertionError("Registry lookup must bypass the cache");
                })
                .withLoader(name -> {
                    throw new AssertionError("Registry lookup must bypass the loader");
                })
                .build();
        assertThat(runtime.getTemplate("page")).isSameAs(compiled);
    }

    @Test
    void builderCreatesSeparateDefaultCaches() {
        var builder = RuntimeHandlebars.builder().withLoader(name -> "Template");
        var first = builder.build();
        var second = builder.build();
        assertThat(first.getTemplate("page")).isNotSameAs(second.getTemplate("page"));
        assertThatThrownBy(() -> builder.withCache(null)).isInstanceOf(NullPointerException.class);
    }
}
