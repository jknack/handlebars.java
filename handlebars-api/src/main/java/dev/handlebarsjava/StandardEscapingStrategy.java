/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import org.jspecify.annotations.Nullable;

/**
 * Built-in {@link EscapingStrategy} implementations for HTML, Java, JSON, JavaScript, CSV, and
 * pass-through (no escaping).
 */
public enum StandardEscapingStrategy implements EscapingStrategy {
    /** Escapes HTML special characters ({@code &}, {@code <}, {@code >}, {@code "}, {@code '}, {@code `}, {@code =}). */
    HTML {
        @Override
        protected boolean needsEscaping(char c) {
            return c == '&' || c == '<' || c == '>' || c == '"' || c == '\'' || c == '`' || c == '=';
        }

        @Override
        protected @Nullable String escape(char c) {
            return switch (c) {
                case '&' -> "&amp;";
                case '<' -> "&lt;";
                case '>' -> "&gt;";
                case '"' -> "&quot;";
                case '\'' -> "&#x27;";
                case '`' -> "&#x60;";
                case '=' -> "&#x3D;";
                default -> null;
            };
        }
    },

    /** Escapes characters for Java string literals (quotes, backslashes, and control characters). */
    JAVA {
        @Override
        protected boolean needsEscaping(char c) {
            return c < 32 || c == '\\' || c == '"' || c == '\'';
        }

        @Override
        protected @Nullable String escape(char c) {
            return switch (c) {
                case '\b' -> "\\b";
                case '\n' -> "\\n";
                case '\t' -> "\\t";
                case '\f' -> "\\f";
                case '\r' -> "\\r";
                case '\\' -> "\\\\";
                case '"' -> "\\\"";
                case '\'' -> "\\'";
                default -> {
                    if (c < 32) yield unicodeEscape(c);
                    yield null;
                }
            };
        }
    },

    /** Escapes characters for JSON string values (quotes, backslashes, slashes, and control characters). */
    JSON {
        @Override
        protected boolean needsEscaping(char c) {
            return c < 32 || c == '"' || c == '\\' || c == '/';
        }

        @Override
        protected @Nullable String escape(char c) {
            return switch (c) {
                case '"' -> "\\\"";
                case '\\' -> "\\\\";
                case '/' -> "\\/";
                case '\b' -> "\\b";
                case '\n' -> "\\n";
                case '\t' -> "\\t";
                case '\f' -> "\\f";
                case '\r' -> "\\r";
                default -> {
                    if (c < 32) yield unicodeEscape(c);
                    yield null;
                }
            };
        }
    },

    /**
     * Escapes for a JavaScript string or template literal, including inside inline {@code <script>} blocks and quoted
     * HTML attributes: quotes, backticks, {@code $}, {@code < > &}, backslash, slash, control characters and the
     * U+2028/U+2029 line separators.
     */
    JS {
        @Override
        protected boolean needsEscaping(char c) {
            return escape(c) != null;
        }

        @Override
        protected @Nullable String escape(char c) {
            return switch (c) {
                case '\b' -> "\\b";
                case '\n' -> "\\n";
                case '\t' -> "\\t";
                case '\f' -> "\\f";
                case '\r' -> "\\r";
                case '\\' -> "\\\\";
                case '/' -> "\\/";
                case '"', '\'', '`', '$', '<', '>', '&', '\u2028', '\u2029' -> hex4(c);
                default -> c < 32 ? hex4(c) : null;
            };
        }
    },

    /**
     * Escapes a CSV field (RFC 4180): fields containing a comma, double quote, CR or LF are wrapped in double quotes
     * and inner quotes are doubled. Other values are unchanged.
     */
    CSV {
        @Override
        protected boolean needsEscaping(char c) {
            return c == ',' || c == '"' || c == '\n' || c == '\r';
        }

        @Override
        protected @Nullable String escape(char c) {
            return null;
        }

        @Override
        public @Nullable CharSequence escape(@Nullable CharSequence value) {
            if (value == null || value.isEmpty()) return value;
            var quote = false;
            for (var i = 0; i < value.length() && !quote; i++) {
                quote = needsEscaping(value.charAt(i));
            }
            if (!quote) return value;
            return "\"" + value.toString().replace("\"", "\"\"") + "\"";
        }
    },

    /** Pass-through strategy that performs no escaping. */
    NONE {
        @Override
        protected boolean needsEscaping(char c) {
            return false;
        }

        @Override
        protected @Nullable String escape(char c) {
            return null;
        }
    };

    private static final char[] HEX_CHARS = "0123456789abcdef".toCharArray();
    private static final char[] HTML_ESCAPE_CHARS = {'&', '<', '>', '"', '\'', '`', '='};

    private static String hex4(char c) {
        return "\\u" + HEX_CHARS[(c >> 12) & 0xF] + HEX_CHARS[(c >> 8) & 0xF] + HEX_CHARS[(c >> 4) & 0xF]
                + HEX_CHARS[c & 0xF];
    }

    // High-performance hex escaper for control chars < 32
    private static String unicodeEscape(char c) {
        // Since c < 32, the first two hex digits are always '0'
        return "\\u00" + HEX_CHARS[(c >> 4) & 0xF] + HEX_CHARS[c & 0xF];
    }

    /**
     * Returns whether the given character requires escaping under this strategy.
     *
     * @param c the character to test
     * @return {@code true} if {@code c} should be escaped
     */
    protected boolean needsEscaping(char c) {
        return escape(c) != null;
    }

    /**
     * Returns the escaped replacement for a single character, or {@code null} to keep it as-is.
     *
     * @param c the character to escape
     * @return the replacement string, or {@code null} if no escaping is needed
     */
    protected abstract @Nullable String escape(char c);

    @Override
    public @Nullable CharSequence escape(@Nullable CharSequence value) {
        if (value == null) return null;
        if (this == NONE || value.isEmpty()) return value;

        var len = value.length();
        var firstEscapeIndex = len;

        if (this == HTML && value instanceof String text) {
            firstEscapeIndex = firstHtmlEscape(text);
        } else {
            for (var i = 0; i < len; i++) {
                if (needsEscaping(value.charAt(i))) {
                    firstEscapeIndex = i;
                    break;
                }
            }
        }

        if (firstEscapeIndex == len) {
            return value;
        }

        var sb = new StringBuilder(len + 16);
        sb.append(value, 0, firstEscapeIndex);

        // PASS 2: Escape the remainder
        for (var i = firstEscapeIndex; i < len; i++) {
            var c = value.charAt(i);
            var escaped = escape(c);
            if (escaped != null) {
                sb.append(escaped);
            } else {
                sb.append(c);
            }
        }
        return sb;
    }

    private static int firstHtmlEscape(String value) {
        int first = value.length();
        for (char c : HTML_ESCAPE_CHARS) {
            int index = value.indexOf(c);
            if (index >= 0 && index < first) {
                first = index;
            }
        }
        return first;
    }
}
