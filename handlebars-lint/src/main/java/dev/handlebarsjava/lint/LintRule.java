/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.lint;

import dev.handlebarsjava.ast.SourceSpan;
import dev.handlebarsjava.ast.TemplateNode;

/** A check over a parsed template. Implementations must be stateless and thread-safe. */
public interface LintRule {
    /**
     * Returns the stable rule identifier used in reports and configuration overrides.
     *
     * @return stable rule id used in reports and in {@link LintConfig.Builder#severity(String, Severity)}
     */
    String id();

    /**
     * Returns the severity used unless the configuration overrides it.
     *
     * @return default severity for findings produced by this rule
     */
    Severity defaultSeverity();

    /**
     * Checks one parsed template and reports any findings.
     *
     * @param context parsed template and active linter configuration
     * @param reporter sink for reporting rule findings
     */
    void check(Context context, Reporter reporter);

    /**
     * Inputs visible to a {@link LintRule} during template inspection.
     *
     * @param document parsed template AST
     * @param config active linter configuration
     */
    record Context(TemplateNode document, LintConfig config) {
        /**
         * Returns the raw template source text.
         *
         * @return template source text
         */
        public String source() {
            return document.source();
        }
    }

    /** Receives findings; diagnostic location is derived from the supplied span. */
    interface Reporter {
        /**
         * Records a finding at the given template span.
         *
         * @param span source span associated with the finding
         * @param message human-readable diagnostic message
         */
        void report(SourceSpan span, String message);
    }
}
