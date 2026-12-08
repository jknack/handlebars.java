/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import java.util.Arrays;
import org.jspecify.annotations.Nullable;

/**
 * Converts an evaluated template expression value into a {@link CharSequence} before escaping and
 * writing it to the output.
 *
 * <p>During rendering, expression results pass through the configured {@code ValueFormatter} first
 * and then through the {@link EscapingStrategy} (unless the expression is unescaped, such as
 * {@code {{{value}}}}, or the formatter returns a {@link Handlebars.SafeString}). Returning
 * {@code null} suppresses output for that expression.
 *
 * <p>Register a custom formatter on the engine builder, delegating unrecognized types to
 * {@link #DEFAULT}:
 *
 * <pre>{@code
 * Handlebars handlebars = Handlebars.builder()
 *         .withFormatter(value -> value instanceof LocalDate date
 *                 ? DateTimeFormatter.ISO_LOCAL_DATE.format(date)
 *                 : ValueFormatter.DEFAULT.format(value))
 *         .build();
 * }</pre>
 *
 * @see Handlebars.Builder#withFormatter(ValueFormatter)
 * @see EscapingStrategy
 */
@FunctionalInterface
public interface ValueFormatter {

    /**
     * Formats the given value into a character sequence to be written to the template output.
     *
     * @param value the evaluated expression value, or {@code null}
     * @return the formatted character sequence (which will still be escaped unless it is a
     *     {@link Handlebars.SafeString}), or {@code null} to render nothing
     */
    @Nullable
    CharSequence format(@Nullable Object value);

    /**
     * The standard Mustache/Handlebars value formatter:
     *
     * <ul>
     *   <li>Returns {@code null} when {@code value} is {@code null} (rendering empty output).
     *   <li>Returns {@link CharSequence} instances as-is without allocation.
     *   <li>Formats primitive and object arrays with {@link Arrays#toString}.
     *   <li>Calls {@link Object#toString()} for all other values.
     * </ul>
     */
    ValueFormatter DEFAULT = value -> {
        // Strict specification matching: render nothing on null
        if (value == null) return null;

        // Zero-allocation path for Strings/StringBuilders
        if (value instanceof CharSequence sequence) return sequence;

        if (value.getClass().isArray()) {
            return switch (value) {
                case int[] a -> Arrays.toString(a);
                case long[] a -> Arrays.toString(a);
                case double[] a -> Arrays.toString(a);
                case float[] a -> Arrays.toString(a);
                case char[] a -> Arrays.toString(a);
                case boolean[] a -> Arrays.toString(a);
                case byte[] a -> Arrays.toString(a);
                case short[] a -> Arrays.toString(a);
                case String[] a -> Arrays.toString(a);
                default -> Arrays.toString((Object[]) value);
            };
        }
        // Fallback for primitives, numbers, and custom objects
        return value.toString();
    };
}
