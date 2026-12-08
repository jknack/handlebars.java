/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.lint;

import java.util.List;

/** The built-in rules. */
public final class LintRules {
    private LintRules() {}

    /**
     * Returns the default built-in rules: {@code unknown-helper}, {@code duplicate-inline-partial}, and
     * {@code unused-block-param}.
     *
     * @return immutable list of built-in lint rules
     */
    public static List<LintRule> defaults() {
        return List.of(new UnknownHelperRule(), new DuplicateInlinePartialRule(), new UnusedBlockParamRule());
    }
}
