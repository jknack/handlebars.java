/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.helper;

import dev.handlebarsjava.Helper;
import dev.handlebarsjava.Options;
import java.math.BigDecimal;
import java.math.BigInteger;
import org.jspecify.annotations.Nullable;

/**
 * Optional number helpers. They are not registered by default:
 *
 * <pre>{@code
 * Handlebars.builder().withHelpers(NumberHelpers.class);
 * }</pre>
 *
 * <p>Each helper works as a subexpression (returns {@code true}/{@code false}) or as a block helper (renders the main
 * block when the condition holds, the inverse block otherwise).
 */
@Helper.Provider
public final class NumberHelpers {
    private NumberHelpers() {}

    /**
     * {@code {{even n}}} tests whether a number is even.
     *
     * @param value an integral number, or {@code null}
     * @param options the helper options
     * @return {@code true}/{@code false} as an expression, {@code null} as a block
     * @throws IllegalArgumentException if the number is not integral
     */
    @Helper.Method("even")
    public static @Nullable Object even(@Nullable Number value, Options options) {
        return result(value != null && !toBigInteger(value).testBit(0), options);
    }

    /**
     * {@code {{odd n}}} tests whether a number is odd.
     *
     * @param value an integral number, or {@code null}
     * @param options the helper options
     * @return {@code true}/{@code false} as an expression, {@code null} as a block
     * @throws IllegalArgumentException if the number is not integral
     */
    @Helper.Method("odd")
    public static @Nullable Object odd(@Nullable Number value, Options options) {
        return result(value != null && toBigInteger(value).testBit(0), options);
    }

    /**
     * {@code {{positive n}}} tests whether a number is greater than zero.
     *
     * @param value a number, or {@code null}
     * @param options the helper options
     * @return {@code true}/{@code false} as an expression, {@code null} as a block
     */
    @Helper.Method("positive")
    public static @Nullable Object positive(@Nullable Number value, Options options) {
        return result(hasSign(value) && signum(value) > 0, options);
    }

    /**
     * {@code {{negative n}}} tests whether a number is less than zero.
     *
     * @param value a number, or {@code null}
     * @param options the helper options
     * @return {@code true}/{@code false} as an expression, {@code null} as a block
     */
    @Helper.Method("negative")
    public static @Nullable Object negative(@Nullable Number value, Options options) {
        return result(hasSign(value) && signum(value) < 0, options);
    }

    /**
     * {@code {{zero n}}} tests whether a number is equal to zero.
     *
     * @param value a number, or {@code null}
     * @param options the helper options
     * @return {@code true}/{@code false} as an expression, {@code null} as a block
     */
    @Helper.Method("zero")
    public static @Nullable Object zero(@Nullable Number value, Options options) {
        return result(hasSign(value) && signum(value) == 0, options);
    }

    private static @Nullable Object result(boolean condition, Options options) {
        if (!options.isBlockHelper) return condition;
        if (condition) {
            options.fn.accept(options.context);
        } else {
            options.inverse.accept(options.context);
        }
        return null;
    }

    // null and NaN have no sign: they are neither positive, negative nor zero
    private static boolean hasSign(@Nullable Number value) {
        if (value == null) return false;
        return !(value instanceof Double || value instanceof Float) || !Double.isNaN(value.doubleValue());
    }

    private static int signum(Number value) {
        if (value instanceof Double || value instanceof Float) {
            var d = value.doubleValue();
            return d > 0 ? 1 : d < 0 ? -1 : 0;
        }
        if (value instanceof BigInteger integer) return integer.signum();
        if (value instanceof BigDecimal decimal) return decimal.signum();
        if (value instanceof Long || value instanceof Integer || value instanceof Short || value instanceof Byte) {
            return Long.signum(value.longValue());
        }
        return new BigDecimal(value.toString()).signum();
    }

    private static BigInteger toBigInteger(Number value) {
        if (value instanceof BigInteger integer) return integer;
        if (value instanceof Long || value instanceof Integer || value instanceof Short || value instanceof Byte) {
            return BigInteger.valueOf(value.longValue());
        }
        try {
            var decimal = value instanceof BigDecimal big ? big : new BigDecimal(value.toString());
            return decimal.toBigIntegerExact();
        } catch (ArithmeticException | NumberFormatException x) {
            throw new IllegalArgumentException("expected an integral number, found '" + value + "'");
        }
    }
}
