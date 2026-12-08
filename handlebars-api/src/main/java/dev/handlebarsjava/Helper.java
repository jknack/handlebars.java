/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.jspecify.annotations.Nullable;

/**
 * Functional interface for Handlebars helpers, along with metadata annotations for discovering and
 * binding helper provider classes and methods at runtime or build time.
 */
@FunctionalInterface
public interface Helper {

    /**
     * Evaluates this helper with the given invocation options.
     *
     * @param options the helper invocation arguments, hash parameters, blocks, and render context
     * @return the rendered helper value, or {@code null} when the helper writes directly to a block
     *     or produces no output
     * @throws Exception if helper execution fails
     */
    @Nullable
    Object apply(Options options) throws Exception;

    /** Marks a helper provider class for build-time discovery. */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.TYPE)
    @interface Provider {
        /**
         * Prefix prepended to each discovered helper name.
         *
         * @return the helper name prefix, or an empty string for no prefix
         */
        String prefix() default "";
    }

    /** Selects and names a helper method or enum constant, discovering its provider at build time. */
    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.METHOD, ElementType.FIELD})
    @interface Method {
        /**
         * Explicit helper name; defaults to the method name or lower-case enum constant name when
         * empty.
         *
         * @return the helper name, or an empty string to use the default name
         */
        String value() default "";
    }

    /** Binds the current template context object to a helper method parameter. */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.PARAMETER)
    @interface Context {}

    /** Binds a named hash argument from the template invocation to a helper method parameter. */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.PARAMETER)
    @interface Hash {
        /**
         * Explicit hash argument name; defaults to the parameter name when empty.
         *
         * @return the hash argument name, or an empty string to use the parameter name
         */
        String value() default "";
    }
}
