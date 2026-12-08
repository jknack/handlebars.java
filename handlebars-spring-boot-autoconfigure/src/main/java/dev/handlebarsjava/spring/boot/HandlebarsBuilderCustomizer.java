/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.spring.boot;

import dev.handlebarsjava.runtime.RuntimeHandlebars;

/**
 * Callback to tweak the {@link RuntimeHandlebars.Builder} used by the autoconfigured engine. Beans of this type
 * run last, in {@code @Order} order, so they can override anything the autoconfiguration set up.
 */
@FunctionalInterface
public interface HandlebarsBuilderCustomizer {
    /**
     * Customizes the autoconfigured {@link RuntimeHandlebars.Builder} before the engine is built.
     *
     * @param builder runtime engine builder to customize
     */
    void customize(RuntimeHandlebars.Builder builder);
}
