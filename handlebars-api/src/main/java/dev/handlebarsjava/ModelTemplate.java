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

/**
 * Declares a template for a model type.
 *
 * <p>The template is registered under {@link #name()}, which defaults to the kebab-case simple class
 * name plus {@code .hbs}: {@code Profile} is {@code profile.hbs}, {@code UserAccess} is {@code
 * user-access.hbs}.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface ModelTemplate {
    /**
     * Inline Handlebars template source associated with the annotated model type.
     *
     * @return the template source text
     */
    String value();

    /**
     * Logical template name; empty selects the name derived from the model's simple class name.
     *
     * @return the logical template name, or an empty string to derive it from the class name
     */
    String name() default "";

    /**
     * Opening delimiter; empty inherits the configured delimiters (default <code>&#123;&#123;</code>).
     *
     * @return the opening delimiter, or an empty string to inherit the default
     */
    String startDelimiter() default "";

    /**
     * Closing delimiter; empty inherits the configured delimiters (default <code>&#125;&#125;</code>).
     *
     * @return the closing delimiter, or an empty string to inherit the default
     */
    String endDelimiter() default "";

    /** Resolves the logical template name of a model. */
    final class Names {
        private Names() {}

        /**
         * Returns the declared name, or the one derived from the simple class name.
         *
         * @param annotation the {@link ModelTemplate} annotation
         * @param simpleName the simple class name of the annotated model type
         * @return the resolved logical template name
         */
        public static String resolve(ModelTemplate annotation, String simpleName) {
            if (!annotation.name().isEmpty()) return annotation.name();
            return simpleName
                            .replaceAll("([a-z0-9])([A-Z])", "$1-$2")
                            .replaceAll("([A-Z]+)([A-Z][a-z])", "$1-$2")
                            .toLowerCase(java.util.Locale.ROOT)
                    + ".hbs";
        }
    }
}
