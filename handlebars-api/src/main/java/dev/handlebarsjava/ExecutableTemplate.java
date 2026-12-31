/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import dev.handlebarsjava.ast.TemplateNode;
import org.jspecify.annotations.Nullable;

/**
 * Represents an executable Handlebars template, either AOT-compiled or runtime-interpreted.
 *
 * @param <T> The expected root model type for this template.
 */
@FunctionalInterface
public interface ExecutableTemplate<T> {
    ExecutableTemplate<Object> NOOP = (engine, context) -> {};

    /**
     * Renders this template with the given context.
     * @param engine The render session.
     * @param context The context object.
     */
    void render(RenderSession engine, @Nullable T context);

    /**
     * Renders a fragment of this template with the given context.
     *
     * @param fragment The fragment name.
     * @param engine The render session.
     * @param context The context object.
     * @throws TemplateException.FragmentNotFound if the named fragment does not exist in this template.
     */
    default void renderFragment(String fragment, RenderSession engine, @Nullable Object context) {
        throw TemplateException.fragmentNotFound(null, fragment);
    }

    /**
     * The template name. This is also the value returned by {@code toString()}.
     *
     * @return The template name.
     */
    default String getName() {
        return toString();
    }

    /**
     * The original template source.
     *
     * @return The template source, or {@code null} when the source was not retained (see {@code KEEP_SOURCE}).
     */
    default @Nullable String getSource() {
        return null;
    }

    /**
     * The parsed template syntax tree. Available for both runtime and precompiled templates when {@code GENERATE_AST}
     * is enabled.
     *
     * @return The template AST, or {@code null} when it was not retained.
     */
    default @Nullable TemplateNode ast() {
        return null;
    }
}
