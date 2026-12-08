/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

/**
 * Represents a template decorator that modifies or wraps a compiled Handlebars block
 * prior to its execution, rather than directly producing rendered output.
 */
@FunctionalInterface
public interface Decorator {

    /**
     * Applies this decorator's behavior to the target template block using the provided
     * execution context and options.
     *
     * @param options the execution context containing the compiled block program,
     *                current context, data, and runtime helpers/partials
     * @throws Exception if an error occurs while applying the decorator
     */
    void accept(Options options) throws Exception;
}
