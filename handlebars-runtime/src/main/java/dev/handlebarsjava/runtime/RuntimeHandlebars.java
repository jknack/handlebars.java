/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.runtime;

import dev.handlebarsjava.ExecutableTemplate;
import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.ModelTemplate;
import dev.handlebarsjava.TemplateException;
import dev.handlebarsjava.TemplateLoader;
import dev.handlebarsjava.TemplateRegistry;
import dev.handlebarsjava.internal.runtime.RuntimeTemplate;
import dev.handlebarsjava.lookup.PropertyLookup;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.parser.HandlebarsParser;
import dev.handlebarsjava.parser.TemplatePolicy;
import java.io.IOException;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * A Handlebars environment that loads and interprets template source at runtime.
 *
 * <p>Build-time templates exposed by the configured {@link TemplateRegistry} (see {@link
 * Builder#withRegistry(TemplateRegistry)}) are resolved first; the {@link TemplateLoader} fills the
 * gaps by loading and parsing template source on demand.
 */
public class RuntimeHandlebars extends Handlebars {
    private final Set<CompilerOption> options;
    private final TemplatePolicy policy;
    private final TemplateLoader loader;
    private final String startDelimiter;
    private final String endDelimiter;
    private final TemplateRegistry compiled;
    private final TemplateCache cache;

    /**
     * Creates a runtime Handlebars environment from the configured builder and compiled template registry.
     *
     * @param builder configured builder
     * @param compiled precompiled template registry used before falling back to {@link TemplateLoader}
     */
    protected RuntimeHandlebars(Builder builder, TemplateRegistry compiled) {
        super(builder);
        this.options = builder.options;
        this.policy = builder.policy;
        this.loader = builder.loader;
        this.startDelimiter = builder.delimiterStart;
        this.endDelimiter = builder.delimiterEnd;
        this.compiled = compiled;
        this.cache = builder.cache == null ? TemplateCache.concurrentMap() : builder.cache;
        this.templates = this::resolve;
    }

    /**
     * Creates a new builder for configuring a {@link RuntimeHandlebars} instance.
     *
     * @return a new {@link Builder}
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Returns the cache of named and model templates used by this environment.
     *
     * @return the configured or default {@link TemplateCache}
     */
    public TemplateCache cache() {
        return cache;
    }

    /**
     * Resolves a named template from the build-time registry, or loads, parses, and caches it from
     * the configured loader.
     *
     * @param <T> expected model type
     * @param name logical template name
     * @return the resolved executable template or throws TemplateException if no template exists for {@code name}
     */
    @Override
    @SuppressWarnings("unchecked")
    public <T> ExecutableTemplate<T> getTemplate(String name) {
        var template = resolve(Objects.requireNonNull(name, "Template name"));
        if (template == null) {
            throw TemplateException.notFound(name, null);
        }
        return (ExecutableTemplate<T>) template;
    }

    /**
     * Parses an inline template. Inline templates are not registered as partials.
     *
     * @param source template source text
     * @return compiled runtime template
     */
    public ExecutableTemplate<Object> getInlineTemplate(String source) {
        return getInlineTemplate("inline", source);
    }

    /**
     * Parses an inline template with a diagnostic name. Inline templates are not registered as partials.
     *
     * @param name logical name reported in error diagnostics
     * @param source template source text
     * @return compiled runtime template
     */
    public ExecutableTemplate<Object> getInlineTemplate(String name, String source) {
        Objects.requireNonNull(name, "Template name");
        Objects.requireNonNull(source, "Template source");
        return parse(name, source);
    }

    /**
     * Resolves the same executable as {@link #getTemplate(String)} and exposes its retained AST.
     * Requires {@link CompilerOption#GENERATE_AST}. A precompiled executable without runtime AST
     * metadata cannot be inspected here; use its generated {@code ast()} accessor instead.
     *
     * @param name logical template name
     * @return executable template paired with its retained AST
     * @throws IllegalStateException if {@link CompilerOption#GENERATE_AST} is not enabled or the resolved template is
     *     precompiled without a runtime AST
     */
    public InspectedTemplate<Object> inspect(String name) {
        Objects.requireNonNull(name, "Template name");
        requireAst();
        return inspected(this.<Object>getTemplate(name));
    }

    /**
     * Prepares inline source and its retained AST without caching. Requires {@link CompilerOption#GENERATE_AST}.
     *
     * @param name logical name reported in error diagnostics
     * @param source template source text
     * @return executable template paired with its retained AST
     * @throws IllegalStateException if {@link CompilerOption#GENERATE_AST} is not enabled
     */
    public InspectedTemplate<Object> inspectInline(String name, String source) {
        Objects.requireNonNull(name, "Template name");
        Objects.requireNonNull(source, "Template source");
        requireAst();
        return inspected(getInlineTemplate(name, source));
    }

    /**
     * Resolves the same model executable as {@link #getModelTemplate(Class)} and exposes its retained AST. Requires
     * {@link CompilerOption#GENERATE_AST}.
     *
     * @param <T> annotated model type
     * @param modelType class annotated with {@link ModelTemplate}
     * @return executable template paired with its retained AST
     * @throws IllegalStateException if {@link CompilerOption#GENERATE_AST} is not enabled or the resolved template is
     *     precompiled without a runtime AST
     */
    public <T> InspectedTemplate<T> inspectModel(Class<T> modelType) {
        Objects.requireNonNull(modelType, "Model type");
        requireAst();
        return inspected(getModelTemplate(modelType));
    }

    private void requireAst() {
        if (!options.contains(CompilerOption.GENERATE_AST)) {
            throw new IllegalStateException("Template inspection requires GENERATE_AST");
        }
    }

    private static <T> InspectedTemplate<T> inspected(ExecutableTemplate<T> template) {
        if (!(template instanceof RuntimeTemplate runtime) || runtime.document() == null) {
            throw new IllegalStateException(
                    "Resolved template has no retained AST; use the generated ast accessor for precompiled templates");
        }
        return new InspectedTemplate<>(template, runtime.document());
    }

    /**
     * Resolves the template declared on {@code modelType}. Parsed templates are cached by model
     * type and can be used with the other rendering methods.
     *
     * @param <T> annotated model type
     * @param modelType class annotated with {@link ModelTemplate}
     * @return the resolved executable template
     * @throws IllegalArgumentException if {@code modelType} is not annotated with {@link ModelTemplate}
     */
    @SuppressWarnings("unchecked")
    public <T> ExecutableTemplate<T> getModelTemplate(Class<T> modelType) {
        Objects.requireNonNull(modelType, "Model type");
        return (ExecutableTemplate<T>) resolveModelTemplate(modelType);
    }

    /**
     * Renders the template declared on the model's runtime type.
     *
     * @param <T> annotated model type
     * @param model non-null model instance whose class carries {@link ModelTemplate}
     * @return rendered template output
     */
    public <T> String renderModel(T model) {
        Objects.requireNonNull(model, "Model");
        return this.<Object>render(resolveModelTemplate(model.getClass()), model);
    }

    @SuppressWarnings("unchecked")
    private ExecutableTemplate<Object> resolveModelTemplate(Class<?> modelType) {
        return (ExecutableTemplate<Object>) cache.get(TemplateCache.Key.model(modelType), key -> {
            var annotation = modelType.getAnnotation(ModelTemplate.class);
            if (annotation == null) {
                throw new IllegalArgumentException("@ModelTemplate not found on model type: " + modelType.getName());
            }
            var name = ModelTemplate.Names.resolve(annotation, modelType.getSimpleName());
            var precompiled = compiled == null ? null : compiled.getTemplate(name);
            if (precompiled != null) {
                return precompiled;
            }
            return parse(
                    name,
                    annotation.value(),
                    annotation.startDelimiter().isEmpty() ? startDelimiter : annotation.startDelimiter(),
                    annotation.endDelimiter().isEmpty() ? endDelimiter : annotation.endDelimiter());
        });
    }

    private @Nullable ExecutableTemplate<?> resolve(String name) {
        var precompiled = compiled == null ? null : compiled.getTemplate(name);
        if (precompiled != null) return precompiled;
        return cache.get(TemplateCache.Key.named(name), key -> {
            if (loader == null) return null;
            try {
                var source = loader.load(name);
                return source == null ? null : parse(name, source);
            } catch (IOException e) {
                throw TemplateException.loading(name, e);
            }
        });
    }

    private ExecutableTemplate<Object> parse(String name, String source) {
        return parse(name, source, startDelimiter, endDelimiter);
    }

    private ExecutableTemplate<Object> parse(String name, String source, String start, String end) {
        var result = new HandlebarsParser().parse(name, source, options, policy, start, end);
        return new RuntimeTemplate(result, options, policy);
    }

    /** Fluent builder for configuring and constructing a {@link RuntimeHandlebars} instance. */
    public static final class Builder extends Handlebars.Builder {
        private Set<CompilerOption> options = Set.of();
        private TemplatePolicy policy = TemplatePolicy.trusted();
        private TemplateLoader loader;
        private TemplateCache cache;
        private String delimiterStart = "{{";
        private String delimiterEnd = "}}";

        private Builder() {}

        /**
         * Configures parser and runtime compiler options.
         *
         * @param options set of compiler options
         * @return this builder
         */
        public Builder withOptions(Set<CompilerOption> options) {
            this.options = Set.copyOf(options);
            return this;
        }

        /**
         * Configures parser and runtime compiler options.
         *
         * @param options compiler options to enable
         * @return this builder
         */
        public Builder withOptions(CompilerOption... options) {
            this.options = Set.of(options);
            return this;
        }

        /**
         * Restricts what templates can do. Violations fail when the template is parsed.
         *
         * @param policy capability policy to enforce
         * @return this builder
         */
        public Builder withPolicy(TemplatePolicy policy) {
            this.policy = Objects.requireNonNull(policy, "Template policy");
            return this;
        }

        /**
         * Sets the loader used to read uncompiled templates by name.
         *
         * @param loader template source loader
         * @return this builder
         */
        public Builder withLoader(TemplateLoader loader) {
            this.loader = Objects.requireNonNull(loader, "Template loader");
            return this;
        }

        /**
         * Uses several loaders in order; the first that returns a source for a name wins.
         *
         * @param loaders ordered template loaders
         * @return this builder
         */
        public Builder withLoader(TemplateLoader... loaders) {
            this.loader = TemplateLoader.composite(loaders);
            return this;
        }

        /**
         * Uses a custom cache for named and model templates. The cache must belong
         * exclusively to the built environment. Defaults to a fresh {@link TemplateCache.Evictable}
         * concurrent-map cache.
         *
         * @param cache template cache implementation
         * @return this builder
         */
        public Builder withCache(TemplateCache cache) {
            this.cache = Objects.requireNonNull(cache, "Template cache");
            return this;
        }

        /**
         * Sets the default opening and closing delimiters for parsed templates.
         *
         * @param start non-empty opening delimiter (defaults to <code>&#123;&#123;</code>)
         * @param end non-empty closing delimiter (defaults to <code>&#125;&#125;</code>)
         * @return this builder
         * @throws IllegalArgumentException if either delimiter is empty
         */
        public Builder withDelimiters(String start, String end) {
            if (Objects.requireNonNull(start, "Start delimiter").isEmpty()
                    || Objects.requireNonNull(end, "End delimiter").isEmpty()) {
                throw new IllegalArgumentException("Delimiters must not be empty");
            }
            this.delimiterStart = start;
            this.delimiterEnd = end;
            return this;
        }

        @Override
        public Builder withData(String name, Object value) {
            super.withData(name, value);
            return this;
        }

        @Override
        public Builder withBufferFactory(dev.handlebarsjava.buffer.OutputBufferFactory factory) {
            super.withBufferFactory(factory);
            return this;
        }

        @Override
        public Builder withData(java.util.Map<String, Object> globals) {
            super.withData(globals);
            return this;
        }

        @Override
        public Builder withPropertyLookup(PropertyLookup lookup) {
            super.withPropertyLookup(lookup);
            return this;
        }

        @Override
        public Builder withHelper(String name, dev.handlebarsjava.Helper helper) {
            super.withHelper(name, helper);
            return this;
        }

        @Override
        public Builder withHelpers(Class<?> source) {
            super.withHelpers(source);
            return this;
        }

        @Override
        public Builder withHelpers(String prefix, Class<?> source) {
            super.withHelpers(prefix, source);
            return this;
        }

        @Override
        public Builder withHelperFactory(dev.handlebarsjava.HelperFactory helperFactory) {
            super.withHelperFactory(helperFactory);
            return this;
        }

        @Override
        public Builder withHelpers(Object source) {
            super.withHelpers(source);
            return this;
        }

        @Override
        public Builder withHelpers(String prefix, Object source) {
            super.withHelpers(prefix, source);
            return this;
        }

        @Override
        public Builder withDecorator(String name, dev.handlebarsjava.Decorator decorator) {
            super.withDecorator(name, decorator);
            return this;
        }

        @Override
        public Builder withRegistry(dev.handlebarsjava.TemplateRegistry registry) {
            super.withRegistry(registry);
            return this;
        }

        @Override
        public Builder withRegistry(dev.handlebarsjava.TemplateRegistry... registries) {
            super.withRegistry(registries);
            return this;
        }

        @Override
        public Builder withFormatter(dev.handlebarsjava.ValueFormatter formatter) {
            super.withFormatter(formatter);
            return this;
        }

        @Override
        public Builder withEscapingStrategy(dev.handlebarsjava.EscapingStrategy escaper) {
            super.withEscapingStrategy(escaper);
            return this;
        }

        @Override
        public RuntimeHandlebars build() {
            prepare();
            return new RuntimeHandlebars(this, configuredRegistry());
        }
    }
}
