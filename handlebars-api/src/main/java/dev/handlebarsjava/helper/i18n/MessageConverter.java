/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.helper.i18n;

/** Converts a {@link java.text.MessageFormat} pattern into the syntax of a client side i18n library. */
@FunctionalInterface
public interface MessageConverter {

    /**
     * Converts a message pattern.
     *
     * @param pattern the {@link java.text.MessageFormat} pattern
     * @return the pattern in the target syntax
     */
    String convert(String pattern);

    /**
     * <a href="https://www.i18next.com/">i18next</a>: {@code {0}} becomes {@code {{arg0}}}, number/date/time formats
     * map to i18next formatters. In a message with placeholders {@code ''} becomes {@code '}, as
     * {@link java.text.MessageFormat} renders it.
     */
    MessageConverter I18NEXT = I18nextConverter::convert;
}
