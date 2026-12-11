/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.precompile;

import java.util.List;
import java.util.Map;

/**
 * Runs {@code Handlebars.precompile} of a user supplied handlebars.js on some JavaScript engine.
 *
 * <p>Implementations must be thread-safe. The library is never bundled: the application provides it.
 */
public interface JsPrecompiler {

    /**
     * Precompiles a template with default options; equivalent to {@code precompile(template, Map.of())}.
     *
     * @param template the template source
     * @return the template specification, a JavaScript object literal to be passed to {@code Handlebars.template}
     * @throws IllegalArgumentException if handlebars.js rejects the template
     */
    default String precompile(String template) {
        return precompile(template, Map.of());
    }

    /**
     * Precompiles a template.
     *
     * @param template the template source
     * @param options handlebars.js compile options, like {@code strict} or {@code knownHelpersOnly}; values are
     *     {@link Boolean}, {@link Number}, {@link CharSequence}
     * @return the template specification, a JavaScript object literal to be passed to {@code Handlebars.template}
     * @throws IllegalArgumentException if handlebars.js rejects the template
     */
    String precompile(String template, Map<String, Object> options);

    /**
     * Finds statically named partial references in a template.
     *
     * @param template the template source
     * @return partial names in encounter order, without duplicates
     * @throws UnsupportedOperationException if the implementation cannot inspect template syntax
     */
    default List<String> partialNames(String template) {
        throw new UnsupportedOperationException("Partial discovery is not supported by this precompiler");
    }
}
