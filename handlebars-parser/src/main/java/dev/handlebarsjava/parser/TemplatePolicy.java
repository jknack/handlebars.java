/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.parser;

import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Describes what a template is allowed to do. The same policy is enforced while parsing, by the runtime
 * and by the annotation processor, so both engines accept and reject the same templates.
 *
 * <p>Plain placeholders ({@code {{name}}}, {@code {{user.email}}}, {@code {{@index}}}) and comments are
 * always allowed. Everything else is opt-in:
 *
 * <ul>
 *   <li>{@link Feature features}: sections, subexpressions, partials, decorators, ...
 *   <li>helpers: built-in and custom helpers are allowed by name
 *   <li>partials: any name, or only the listed ones
 * </ul>
 *
 * <p>A restricted policy is a capability restriction, not a sandbox: helper implementations and the
 * model are still trusted Java code.
 */
public final class TemplatePolicy {

    /** A template capability that a policy can enable. */
    public enum Feature {
        /** Blocks over a plain property, like {@code {{#items}}...{{/items}}} and {@code {{^items}}}. */
        SECTIONS,
        /** Nested helper calls, like {@code {{#if (eq a b)}}}. */
        SUBEXPRESSIONS,
        /** Static partials: {@code {{> name}}}, {@code {{#> name}}} and {@code {{< name}}}. */
        PARTIALS,
        /** Partials selected by an expression, like {@code {{> (lookup . "layout")}}}. */
        DYNAMIC_PARTIALS,
        /** Partials declared in the template with {@code {{#*inline "name"}}}. */
        INLINE_PARTIALS,
        /** Decorators other than {@code inline}. */
        DECORATORS,
        /** Unescaped output: {@code {{{x}}}} and {@code {{&x}}}. */
        UNESCAPED_OUTPUT,
        /**
         * Public model methods called through helper syntax, like {@code {{#method}}} or {@code {{method arg}}}
         * on the current context.
         */
        MODEL_METHODS,
        /** Delimiter changes, like {@code {{=<% %>=}}}. */
        DELIMITER_CHANGES,
        /** The structural {@code {{#fragment "name"}}} block. */
        FRAGMENTS,
        /** Printing the whole context: {@code {{this}}} and {@code {{.}}}. Member paths are always allowed. */
        CONTEXT_OUTPUT
    }

    /** Helpers always registered by the engine; see {@link #builtinsOnly()}. */
    public static final Set<String> BUILTIN_HELPERS =
            Set.of("if", "unless", "with", "each", "lookup", "eq", "neq", "lt", "lte", "gt", "gte", "and", "or", "not");

    private static final TemplatePolicy TRUSTED = new TemplatePolicy(EnumSet.allOf(Feature.class), null, null);

    private final Set<Feature> features;
    private final @Nullable Set<String> helpers;
    private final @Nullable Set<String> partials;

    private TemplatePolicy(Set<Feature> features, @Nullable Set<String> helpers, @Nullable Set<String> partials) {
        this.features = Set.copyOf(features);
        this.helpers = helpers == null ? null : Set.copyOf(helpers);
        this.partials = partials == null ? null : Set.copyOf(partials);
    }

    /**
     * Returns the unrestricted default policy where all template features, helpers, and partials are allowed.
     *
     * @return the trusted {@link TemplatePolicy}
     */
    public static TemplatePolicy trusted() {
        return TRUSTED;
    }

    /**
     * Returns a policy permitting only member placeholders like {@code {{user.name}}} and comments.
     *
     * @return the placeholders-only {@link TemplatePolicy}
     */
    public static TemplatePolicy placeholders() {
        return builder().build();
    }

    /**
     * Returns a policy permitting Mustache sections, partials, unescaped output, delimiter changes, and context
     * output, without enabling helpers, subexpressions, inline partials, decorators, or fragments.
     *
     * @return the Mustache {@link TemplatePolicy}
     */
    public static TemplatePolicy mustache() {
        return builder()
                .allow(
                        Feature.SECTIONS,
                        Feature.PARTIALS,
                        Feature.DYNAMIC_PARTIALS,
                        Feature.UNESCAPED_OUTPUT,
                        Feature.DELIMITER_CHANGES,
                        Feature.CONTEXT_OUTPUT)
                .build();
    }

    /**
     * Returns a policy permitting placeholders plus built-in helpers, sections, and subexpressions, without
     * partials or custom helpers.
     *
     * @return the built-ins-only {@link TemplatePolicy}
     */
    public static TemplatePolicy builtinsOnly() {
        return builder()
                .allowBuiltinHelpers()
                .allow(
                        Feature.SECTIONS,
                        Feature.SUBEXPRESSIONS,
                        Feature.FRAGMENTS,
                        Feature.DELIMITER_CHANGES,
                        Feature.CONTEXT_OUTPUT)
                .build();
    }

    /**
     * Starts a policy builder initialized to {@link #placeholders()}.
     *
     * @return a new {@link Builder}
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Returns whether this policy places no restriction on templates.
     *
     * @return {@code true} if all features, helpers, and partials are permitted
     */
    public boolean isTrusted() {
        return this.equals(TRUSTED);
    }

    /**
     * Returns whether the given template capability is enabled by this policy.
     *
     * @param feature the capability to check
     * @return {@code true} if {@code feature} is allowed
     */
    public boolean allows(Feature feature) {
        return features.contains(Objects.requireNonNull(feature, "Feature"));
    }

    /**
     * Returns whether the helper can be called as a helper call, block, subexpression, or no-argument name.
     *
     * @param name the helper name
     * @return {@code true} if {@code name} is allowed
     */
    public boolean allowsHelper(String name) {
        return helpers == null || helpers.contains(Objects.requireNonNull(name, "Helper name"));
    }

    /**
     * Returns whether the partial name can be invoked. Requires {@link Feature#PARTIALS} or
     * {@link Feature#DYNAMIC_PARTIALS}.
     *
     * @param name the partial name
     * @return {@code true} if {@code name} is allowed
     */
    public boolean allowsPartial(String name) {
        return partials == null || partials.contains(Objects.requireNonNull(name, "Partial name"));
    }

    /**
     * Returns whether partial names are restricted to an allowlist.
     *
     * @return {@code true} if only listed partial names are permitted
     */
    public boolean restrictsPartials() {
        return partials != null;
    }

    /**
     * Returns the allowed partial names, or {@code null} when partial names are unrestricted.
     *
     * @return the immutable partial allowlist, or {@code null}
     */
    public @Nullable Set<String> allowedPartials() {
        return partials;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof TemplatePolicy that
                && features.equals(that.features)
                && Objects.equals(helpers, that.helpers)
                && Objects.equals(partials, that.partials);
    }

    @Override
    public int hashCode() {
        return Objects.hash(features, helpers, partials);
    }

    @Override
    public String toString() {
        return isTrusted()
                ? "TemplatePolicy[trusted]"
                : "TemplatePolicy[features=" + features + ", helpers=" + (helpers == null ? "*" : helpers)
                        + ", partials=" + (partials == null ? "*" : partials) + "]";
    }

    /** Fluent builder for {@link TemplatePolicy} instances. */
    public static final class Builder {
        private final Set<Feature> features = EnumSet.noneOf(Feature.class);
        private final Set<String> helpers = new HashSet<>();
        private boolean allHelpers;
        private final Set<String> partials = new HashSet<>();
        private boolean partialNames;

        private Builder() {}

        /**
         * Enables template language features.
         *
         * @param features capabilities to allow
         * @return this builder
         */
        public Builder allow(Feature... features) {
            this.features.addAll(Arrays.asList(features));
            return this;
        }

        /**
         * Allows every built-in helper ({@link #BUILTIN_HELPERS}).
         *
         * @return this builder
         */
        public Builder allowBuiltinHelpers() {
            helpers.addAll(BUILTIN_HELPERS);
            return this;
        }

        /**
         * Allows specific helpers by name, built-in or custom. Namespaced helpers use their full name.
         *
         * @param names helper names to allow
         * @return this builder
         */
        public Builder allowHelpers(String... names) {
            return allowHelpers(Arrays.asList(names));
        }

        /**
         * Allows specific helpers by name, built-in or custom. Namespaced helpers use their full name.
         *
         * @param names helper names to allow
         * @return this builder
         */
        public Builder allowHelpers(Collection<String> names) {
            names.forEach(name -> helpers.add(Objects.requireNonNull(name, "Helper name")));
            return this;
        }

        /**
         * Allows any helper, including custom ones.
         *
         * @return this builder
         */
        public Builder allowAllHelpers() {
            allHelpers = true;
            return this;
        }

        /**
         * Allows partials, restricted to the given names. Without this, enabling {@link Feature#PARTIALS}
         * allows any name. Partials declared with {@code inline} and {@code @partial-block} are not restricted.
         *
         * @param names partial names to allow
         * @return this builder
         */
        public Builder allowPartials(String... names) {
            return allowPartials(Arrays.asList(names));
        }

        /**
         * Allows partials, restricted to the given names. Without this, enabling {@link Feature#PARTIALS}
         * allows any name. Partials declared with {@code inline} and {@code @partial-block} are not restricted.
         *
         * @param names partial names to allow
         * @return this builder
         */
        public Builder allowPartials(Collection<String> names) {
            features.add(Feature.PARTIALS);
            partialNames = true;
            names.forEach(name -> partials.add(Objects.requireNonNull(name, "Partial name")));
            return this;
        }

        /**
         * Builds an immutable {@link TemplatePolicy} from the configured rules.
         *
         * @return the constructed {@link TemplatePolicy} (or {@link TemplatePolicy#trusted()} if unrestricted)
         */
        public TemplatePolicy build() {
            var policy = new TemplatePolicy(features, allHelpers ? null : helpers, partialNames ? partials : null);
            return policy.equals(TRUSTED) ? TRUSTED : policy;
        }
    }
}
