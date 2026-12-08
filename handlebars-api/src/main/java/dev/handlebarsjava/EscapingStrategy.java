/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import org.jspecify.annotations.Nullable;

/**
 * Strategy for escaping rendered expression values (for example HTML, JavaScript, or CSV)
 * before writing them to the template output.
 */
public interface EscapingStrategy {
    /**
     * Escape the {@link CharSequence}.
     *
     * @param value the character sequence to be escaped.
     * @return the escaped character sequence.
     */
    @Nullable
    CharSequence escape(@Nullable CharSequence value);
}
