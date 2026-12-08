/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Render-scoped data variables and block parameter values passed into a {@link TemplateBlock}.
 *
 * @param data additional {@code @variable} bindings for the block scope, or {@code null} for none
 * @param blockParams positional block parameter values bound to {@code as |...|}
 */
public record BlockScope(@Nullable Map<String, @Nullable Object> data, Object... blockParams) {

    private static final Object[] EMPTY_ARRAY = new Object[0];

    /** An empty block scope with no data variables or block parameters. */
    public static final BlockScope EMPTY = new BlockScope(null, EMPTY_ARRAY);

    /**
     * Creates a block scope with data variables and no block parameters.
     *
     * @param data the {@code @variable} bindings for the block scope
     */
    public BlockScope(Map<String, @Nullable Object> data) {
        this(data, EMPTY_ARRAY);
    }

    /**
     * Returns the {@code @variable} bindings for this block scope.
     *
     * @return an unmodifiable or caller-supplied map of data variables, never {@code null}
     */
    @Override
    public Map<String, @Nullable Object> data() {
        return data == null ? Map.of() : data;
    }

    /**
     * Returns the positional block parameter values for this block scope.
     *
     * @return the block parameter values
     */
    @Override
    public Object[] blockParams() {
        return blockParams;
    }
}
