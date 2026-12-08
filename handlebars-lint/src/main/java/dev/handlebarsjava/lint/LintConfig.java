/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.lint;

import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.parser.TemplateExtensions;
import dev.handlebarsjava.parser.TemplatePolicy;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Immutable linter configuration. Use the same helper names, policy and delimiters as the annotation
 * processor so both tools agree on what a template may contain.
 */
public final class LintConfig {
    private final @Nullable Set<String> knownHelpers;
    private final TemplatePolicy policy;
    private final Set<CompilerOption> options;
    private final String startDelimiter;
    private final String endDelimiter;
    private final TemplateExtensions extensions;
    private final Set<String> disabled;
    private final Map<String, Severity> severities;
    private final List<LintRule> rules;

    private LintConfig(Builder builder) {
        this.knownHelpers = builder.knownHelpers == null ? null : Set.copyOf(builder.knownHelpers);
        this.policy = builder.policy;
        this.options = Set.copyOf(builder.options);
        this.startDelimiter = builder.startDelimiter;
        this.endDelimiter = builder.endDelimiter;
        this.extensions = builder.extensions;
        this.disabled = Set.copyOf(builder.disabled);
        this.severities = Map.copyOf(builder.severities);
        this.rules = List.copyOf(builder.rules);
    }

    /**
     * Returns the default configuration: built-in rules, trusted policy, <code>&#123;&#123;</code> /
     * <code>&#125;&#125;</code> delimiters, {@code .hbs} and {@code .hbs.html} templates, and no helper list.
     *
     * @return default linter configuration
     */
    public static LintConfig defaults() {
        return builder().build();
    }

    /**
     * Creates a new builder initialized with default linter settings.
     *
     * @return new configuration builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Returns the helper names registered by the application, or empty when unknown. When absent, the
     * {@code unknown-helper} rule is skipped because any call could be a runtime helper.
     *
     * @return known helper names, or empty if unconfigured
     */
    public Optional<Set<String>> knownHelpers() {
        return Optional.ofNullable(knownHelpers);
    }

    /**
     * Returns the template policy enforced during linting.
     *
     * @return active template policy
     */
    public TemplatePolicy policy() {
        return policy;
    }

    /**
     * Returns the compiler options passed to the parser.
     *
     * @return immutable set of compiler options
     */
    public Set<CompilerOption> options() {
        return options;
    }

    /**
     * Returns the initial opening delimiter.
     *
     * @return start delimiter
     */
    public String startDelimiter() {
        return startDelimiter;
    }

    /**
     * Returns the initial closing delimiter.
     *
     * @return end delimiter
     */
    public String endDelimiter() {
        return endDelimiter;
    }

    /**
     * Returns the file extensions matched when scanning a directory for templates.
     *
     * @return template file extensions
     */
    public TemplateExtensions extensions() {
        return extensions;
    }

    /**
     * Returns the configured lint rules.
     *
     * @return immutable list of lint rules
     */
    public List<LintRule> rules() {
        return rules;
    }

    boolean enabled(LintRule rule) {
        return !disabled.contains(rule.id());
    }

    Severity severity(LintRule rule) {
        return severities.getOrDefault(rule.id(), rule.defaultSeverity());
    }

    /** Mutable builder for {@link LintConfig}. */
    public static final class Builder {
        private @Nullable Set<String> knownHelpers;
        private TemplatePolicy policy = TemplatePolicy.trusted();
        private Set<CompilerOption> options = Set.of();
        private String startDelimiter = "{{";
        private String endDelimiter = "}}";
        private TemplateExtensions extensions = TemplateExtensions.DEFAULT;
        private final Set<String> disabled = new HashSet<>();
        private final Map<String, Severity> severities = new HashMap<>();
        private List<LintRule> rules = LintRules.defaults();

        private Builder() {}

        /**
         * Configures the helper names registered by the application. Built-in helpers are always known.
         *
         * @param names helper names registered by the application
         * @return this builder
         */
        public Builder knownHelpers(Collection<String> names) {
            this.knownHelpers = new HashSet<>(Objects.requireNonNull(names, "Helper names"));
            return this;
        }

        /**
         * Configures the template policy; constructs rejected by the policy are reported as diagnostics.
         *
         * @param policy template capability policy
         * @return this builder
         */
        public Builder policy(TemplatePolicy policy) {
            this.policy = Objects.requireNonNull(policy, "Template policy");
            return this;
        }

        /**
         * Configures compiler options used during parsing, such as {@link CompilerOption#STRICT}.
         *
         * @param options compiler options for parsing
         * @return this builder
         */
        public Builder options(Set<CompilerOption> options) {
            this.options = Set.copyOf(options);
            return this;
        }

        /**
         * Sets the initial template delimiters.
         *
         * @param start opening delimiter
         * @param end closing delimiter
         * @return this builder
         */
        public Builder delimiters(String start, String end) {
            this.startDelimiter = Objects.requireNonNull(start, "Start delimiter");
            this.endDelimiter = Objects.requireNonNull(end, "End delimiter");
            return this;
        }

        /**
         * Configures template file extensions to lint when scanning directories. Defaults to {@code .hbs} and
         * {@code .hbs.html}.
         *
         * @param extensions template file extensions to match
         * @return this builder
         */
        public Builder extensions(TemplateExtensions extensions) {
            this.extensions = Objects.requireNonNull(extensions, "Template extensions");
            return this;
        }

        /**
         * Replaces the active rule set. Defaults to {@link LintRules#defaults()}.
         *
         * @param rules rules to evaluate
         * @return this builder
         */
        public Builder rules(List<LintRule> rules) {
            this.rules = List.copyOf(rules);
            return this;
        }

        /**
         * Disables the rule with the given identifier.
         *
         * @param ruleId id of the rule to disable
         * @return this builder
         */
        public Builder disable(String ruleId) {
            disabled.add(Objects.requireNonNull(ruleId, "Rule id"));
            return this;
        }

        /**
         * Overrides the severity of a rule.
         *
         * @param ruleId rule identifier
         * @param severity severity level to assign
         * @return this builder
         */
        public Builder severity(String ruleId, Severity severity) {
            severities.put(Objects.requireNonNull(ruleId, "Rule id"), Objects.requireNonNull(severity, "Severity"));
            return this;
        }

        /**
         * Builds an immutable {@link LintConfig} from the current builder settings.
         *
         * @return immutable linter configuration
         */
        public LintConfig build() {
            return new LintConfig(this);
        }
    }
}
