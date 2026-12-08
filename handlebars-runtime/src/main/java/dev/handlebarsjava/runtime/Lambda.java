/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.runtime;

import org.jspecify.annotations.Nullable;

/** A model value evaluated by the runtime interpreter, never by generated templates. */
@FunctionalInterface
public interface Lambda {
    /**
     * Evaluates the lambda and returns a value whose string form is parsed and expanded using default delimiters.
     *
     * @return value whose template source will be expanded, or {@code null}
     * @throws Exception if evaluation fails
     */
    @Nullable
    Object apply() throws Exception;

    /** A section lambda receives the unprocessed body and expands using the section's delimiters. */
    @FunctionalInterface
    interface Section extends Lambda {
        /**
         * Evaluates the section with its raw, unparsed template body text.
         *
         * @param text raw source text of the section body
         * @return replacement value whose template source will be expanded, or {@code null}
         * @throws Exception if evaluation fails
         */
        @Nullable
        Object apply(String text) throws Exception;

        @Override
        default @Nullable Object apply() throws Exception {
            return apply("");
        }
    }
}
