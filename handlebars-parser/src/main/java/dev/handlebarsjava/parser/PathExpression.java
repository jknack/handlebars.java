/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.parser;

import java.util.ArrayList;
import java.util.List;

/**
 * Syntactic path analysis; lookup and helper dispatch remain backend policies.
 *
 * @param depth number of leading {@code ../} parent-scope hops
 * @param path remaining path after stripping {@code @}, leading {@code ../}, {@code ./}, or {@code this} prefixes
 * @param explicitlyContextBound {@code true} if the path began with {@code ..}, {@code this}, or {@code .}
 * @param data {@code true} if the path began with {@code @}
 */
public record PathExpression(int depth, String path, boolean explicitlyContextBound, boolean data) {
    private record Segment(String source, int start) {}

    /**
     * Parses raw path text into parent depth, relative path, context-binding flag, and data flag.
     *
     * @param path raw path expression text
     * @return analyzed path components
     */
    public static PathExpression parse(String path) {
        boolean data = path.startsWith("@");
        if (data) path = path.substring(1);
        int depth = 0;
        boolean explicit = false;
        while (path.startsWith("../") || path.equals("..")) {
            depth++;
            explicit = true;
            path = path.equals("..") ? "" : path.substring(3);
        }
        if (path.equals("this") || path.equals(".")) {
            path = "";
            explicit = true;
        } else if (path.startsWith("this.") || path.startsWith("this/")) {
            path = path.substring(5);
            explicit = true;
        } else if (path.startsWith("./")) {
            path = path.substring(2);
            explicit = true;
        } else if (path.startsWith(".")) {
            path = path.substring(1);
            explicit = true;
        }
        return new PathExpression(depth, path, explicit, data);
    }

    /**
     * Returns whether {@code path} is a simple single identifier (or numeric literal token) without separators,
     * {@code @} prefix, or bracket quoting.
     *
     * @param path raw path text
     * @return {@code true} if simple
     */
    public static boolean isSimpleId(String path) {
        if (!path.contains(".")
                && !path.contains("/")
                && !path.startsWith("@")
                && !(path.startsWith("[") && path.endsWith("]"))) {
            return true;
        }
        try {
            Double.parseDouble(path);
            return true;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    /**
     * Returns whether {@code path} is a dollar-prefixed dotted identifier representing a namespaced helper rather
     * than a context path.
     *
     * @param path raw path text
     * @return {@code true} if {@code path} starts with {@code $} and contains {@code .} (after index 1) without
     *     {@code /}
     */
    public static boolean isNamespacedHelperId(String path) {
        return path.startsWith("$") && path.indexOf('.') > 1 && !path.contains("/");
    }

    /**
     * Splits {@code path} into segments, retaining brackets so callers can distinguish explicit keys from helper
     * identifiers.
     *
     * @param path normalized path text
     * @return list of path segments
     */
    public static List<String> segments(String path) {
        return tokenize(path).stream().map(Segment::source).toList();
    }

    /**
     * Strips surrounding {@code [} and {@code ]} brackets from {@code segment} when present.
     *
     * @param segment a single path segment
     * @return the unbracketed property name, or {@code segment} unchanged
     */
    public static String stripBrackets(String segment) {
        return segment.startsWith("[") && segment.endsWith("]") ? segment.substring(1, segment.length() - 1) : segment;
    }

    /**
     * Returns the string index of the last {@code .} or {@code /} separator before the final segment in {@code path}.
     *
     * @param path normalized path text
     * @return separator index, or {@code -1} if there is no preceding separator
     */
    public static int lastSeparator(String path) {
        var segments = tokenize(path);
        return segments.isEmpty() ? -1 : segments.getLast().start() - 1;
    }

    private static boolean endsNumber(String path, int start, int end) {
        if (end == start || !Character.isDigit(path.charAt(end - 1))) return false;
        for (int i = path.charAt(start) == '-' ? start + 1 : start; i < end; i++) {
            char c = path.charAt(i);
            if (c != '.' && !Character.isDigit(c)) return false;
        }
        return true;
    }

    private static List<Segment> tokenize(String path) {
        var segments = new ArrayList<Segment>();
        int start = 0;
        boolean brackets = false;
        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            if (c == '[' && i == start) {
                brackets = true;
            } else if (c == ']' && brackets) {
                brackets = false;
            } else if ((c == '.' || c == '/') && !brackets) {
                // Decimal property keys are one segment, including within a longer path. A name that only ends in a
                // digit is not: line1.0 is the first item of line1.
                if (c == '.'
                        && i + 1 < path.length()
                        && endsNumber(path, start, i)
                        && Character.isDigit(path.charAt(i + 1))) {
                    continue;
                }
                if (i > start) {
                    segments.add(new Segment(path.substring(start, i), start));
                } else if (i == 0) {
                    segments.add(new Segment(path.substring(0, 1), 0));
                }
                start = i + 1;
            }
        }
        if (start < path.length()) {
            segments.add(new Segment(path.substring(start), start));
        }
        return segments;
    }
}
