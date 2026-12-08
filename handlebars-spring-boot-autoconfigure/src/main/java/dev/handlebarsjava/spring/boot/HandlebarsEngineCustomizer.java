/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.spring.boot;

import dev.handlebarsjava.Handlebars;

/**
 * Callback to tweak the {@link Handlebars.Builder} of the autoconfigured engine, whether it is the runtime or the
 * build-time (compiled) engine. Beans of this type run last, in {@code @Order} order, after any {@link
 * HandlebarsBuilderCustomizer}.
 */
@FunctionalInterface
public interface HandlebarsEngineCustomizer {
    /**
     * Customizes the autoconfigured builder before the engine is built.
     *
     * @param builder engine builder to customize
     */
    void customize(Handlebars.Builder builder);
}
