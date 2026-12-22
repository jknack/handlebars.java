/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.lint;

import java.util.List;
import java.util.Locale;

/** Renders diagnostics for people and for tools. */
public final class Reports {
    private Reports() {}

    /**
     * Formats diagnostics as plain text, one line per finding: {@code template:line:column: severity [rule] message}.
     *
     * @param diagnostics diagnostics to format
     * @return newline-delimited report text, or an empty string if {@code diagnostics} is empty
     */
    public static String text(List<Diagnostic> diagnostics) {
        var out = new StringBuilder();
        diagnostics.forEach(d -> out.append(d).append('\n'));
        return out.toString();
    }

    /**
     * Formats diagnostics as a JSON array of diagnostic objects.
     *
     * @param diagnostics diagnostics to format
     * @return JSON array representation of the diagnostics
     */
    public static String json(List<Diagnostic> diagnostics) {
        var out = new StringBuilder("[");
        for (int i = 0; i < diagnostics.size(); i++) {
            var d = diagnostics.get(i);
            if (i > 0) out.append(',');
            out.append("\n  {\"template\":")
                    .append(quote(d.template()))
                    .append(",\"rule\":")
                    .append(quote(d.rule()))
                    .append(",\"severity\":")
                    .append(quote(d.severity().name().toLowerCase(Locale.ROOT)))
                    .append(",\"message\":")
                    .append(quote(d.message()))
                    .append(",\"line\":")
                    .append(d.line())
                    .append(",\"column\":")
                    .append(d.column())
                    .append('}');
        }
        return out.append(diagnostics.isEmpty() ? "]" : "\n]").toString();
    }

    private static String quote(String value) {
        var out = new StringBuilder("\"");
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) out.append(String.format("\\u%04x", (int) c));
                    else out.append(c);
                }
            }
        }
        return out.append('"').toString();
    }
}
