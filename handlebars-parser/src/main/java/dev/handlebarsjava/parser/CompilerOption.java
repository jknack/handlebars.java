/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.parser;

/**
 * Options that change how a template is parsed and compiled.
 *
 * <p>Options marked <em>Handlebars.js</em> mirror the compile option of the same meaning in Handlebars.js
 * ({@code compat}, {@code explicitPartialContext}, {@code ignoreStandalone}, {@code knownHelpersOnly},
 * {@code preventIndent} and {@code strict}). Options marked <em>Handlebars.java</em> are specific to this
 * library and have no Handlebars.js equivalent.
 */
public enum CompilerOption {
    /**
     * <em>Handlebars.js</em> ({@code compat}). Enables recursive field lookup: a single-segment path that
     * isn't found in the current context is looked up in the parent contexts, innermost first.
     */
    COMPAT,

    /**
     * <em>Handlebars.js</em> ({@code explicitPartialContext}). A partial called without a context argument
     * receives no context (a {@code null} context) instead of inheriting the current one. Pass the context
     * explicitly: {@code {{> partial this}}}.
     */
    EXPLICIT_PARTIAL_CONTEXT,

    /**
     * <em>Handlebars.js</em> ({@code knownHelpersOnly}). Rejects calls to helpers that are not registered or
     * declared, instead of falling back to {@code helperMissing}. A simple {@code {{foo}}} is always a
     * property lookup. Restricted template policies enable it implicitly.
     */
    KNOWN_HELPERS_ONLY,

    /**
     * <em>Handlebars.js</em> ({@code ignoreStandalone}). Disables stand-alone line handling: whitespace and
     * the line break around a block, comment or partial tag that is alone on its line are kept in the output
     * instead of being removed.
     */
    IGNORE_STAND_ALONE,

    /**
     * <em>Handlebars.js</em> ({@code preventIndent}). Does not apply the indentation of a stand-alone partial
     * call to each line of the partial's output.
     */
    PREVENT_INDENT,

    /**
     * <em>Handlebars.java</em>. Retains source for executable template and block {@code toString()}. Template
     * source excludes the model directive. By default {@code toString()} returns the template name.
     */
    KEEP_SOURCE,

    /**
     * <em>Handlebars.java</em>. Retains source for block {@code toString()} only; executable templates keep
     * returning the template name. Implied by {@link #KEEP_SOURCE}.
     */
    KEEP_BLOCK_SOURCE,

    /**
     * <em>Handlebars.js</em> ({@code strict}). Reports paths that don't resolve, with template name, tag,
     * line and column, instead of rendering them as empty. For generated templates with a declared model
     * type, a path that doesn't resolve on the model fails the build; {@code Object}, {@code Map},
     * {@code List} and array contexts, block params and {@code @data} are still resolved at render time.
     */
    STRICT,

    /**
     * <em>Handlebars.java</em>. Retains the source {@code TemplateNode}, built internally for opcode
     * lowering before any optimization, in {@link ParsedTemplate#ast()}. Retention is disabled by
     * default. Template inspection and linting require it.
     */
    GENERATE_AST
}
