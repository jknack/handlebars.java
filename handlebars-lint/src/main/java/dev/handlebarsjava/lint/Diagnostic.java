/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.lint;

import java.util.Locale;

/**
 * A lint finding in a template.
 *
 * @param template template name, usually its path relative to the input root
 * @param rule id of the rule that produced the finding
 * @param severity severity level of the finding
 * @param message human-readable description of the finding
 * @param line one-based line number
 * @param column one-based column number
 */
public record Diagnostic(String template, String rule, Severity severity, String message, int line, int column) {
    @Override
    public String toString() {
        return template + ":" + line + ":" + column + ": " + severity.name().toLowerCase(Locale.ROOT) + " [" + rule
                + "] " + message;
    }
}
