/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.spring.webmvc;

import static java.util.Objects.requireNonNull;

import dev.handlebarsjava.MessageSource;

/** Adapts a Spring {@link org.springframework.context.MessageSource} to the {@code i18n} helper. */
public final class SpringMessages {
    private SpringMessages() {}

    /**
     * Adapts a Spring {@link org.springframework.context.MessageSource} to {@link MessageSource}, returning raw
     * patterns for the {@code i18n} helper to format. Unknown keys yield {@code null}.
     *
     * @param source Spring message source to wrap
     * @return adapted Handlebars {@link MessageSource}
     */
    public static MessageSource of(org.springframework.context.MessageSource source) {
        requireNonNull(source, "The Spring message source is required.");
        return (key, locale) -> source.getMessage(key, null, null, locale);
    }
}
