/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.ast;

/**
 * A syntactic occurrence of a path. No resolution or inference is performed.
 *
 * @param kind syntactic role of the path occurrence
 * @param expression the path AST node
 * @param owner the statement or branch holding the occurrence
 */
public record Reference(Kind kind, Expression.PathNode expression, SyntaxNode owner) {
    /** Syntactic role of a path reference within a template. */
    public enum Kind {
        /** Head of an output tag, e.g. {@code foo} in {@code {{foo a}}}. */
        OUTPUT,
        /** Head of a block or branch, e.g. {@code each} in {@code {{#each items}}}. */
        SECTION_HEAD,
        /** Head of an inline or block decorator. */
        DECORATOR_HEAD,
        /** Head of a parenthesized call. */
        SUBEXPRESSION_HEAD,
        /** Positional argument. */
        ARGUMENT,
        /** Hash pair value. */
        HASH_VALUE,
        /** Context argument of a partial. */
        PARTIAL_CONTEXT,
        /** Head of a computed (dynamic) partial name. */
        PARTIAL_TARGET
    }

    /**
     * Returns the path text as written.
     *
     * @return the raw path string
     */
    public String path() {
        return expression.path();
    }

    /**
     * Returns the source span of the referenced path.
     *
     * @return the path source span
     */
    public SourceSpan span() {
        return expression.span();
    }
}
