/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.parser;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * File extensions that identify template files, such as {@code .hbs} or {@code .hbs.html}.
 *
 * <p>Extensions are written with or without the leading dot and are matched, case-sensitively, against the end
 * of a file name. When several extensions match, the longest wins, so {@code a.hbs.html} is the template
 * {@code a} for {@code .hbs.html} and not {@code a.hbs} for {@code .html}.
 */
public final class TemplateExtensions {
    /** The extensions used when none are configured: {@code .hbs} and {@code .hbs.html}. */
    public static final TemplateExtensions DEFAULT = of(".hbs", ".hbs.html");

    private final List<String> extensions;
    private final List<String> longestFirst;

    private TemplateExtensions(List<String> extensions) {
        this.extensions = List.copyOf(extensions);
        this.longestFirst = extensions.stream()
                .sorted(Comparator.comparingInt(String::length).reversed())
                .toList();
    }

    /**
     * Creates extensions from the given values, adding the leading dot when it is missing.
     *
     * @param extensions template file extensions
     * @return normalized {@link TemplateExtensions} instance
     * @throws IllegalArgumentException when there is no extension, or one is blank or contains a path separator
     */
    public static TemplateExtensions of(String... extensions) {
        return of(List.of(Objects.requireNonNull(extensions, "Extensions")));
    }

    /**
     * Creates extensions from the given values, adding the leading dot when it is missing.
     *
     * @param extensions template file extensions
     * @return normalized {@link TemplateExtensions} instance
     * @throws IllegalArgumentException when there is no extension, or one is blank or contains a path separator
     */
    public static TemplateExtensions of(Collection<String> extensions) {
        Objects.requireNonNull(extensions, "Extensions");
        var normalized = new LinkedHashSet<String>();
        for (var extension : extensions) {
            normalized.add(normalize(extension));
        }
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("At least one template extension is required");
        }
        return new TemplateExtensions(new ArrayList<>(normalized));
    }

    /**
     * Parses a comma-separated list such as {@code .hbs,.hbs.html,.mustache}.
     *
     * @param commaSeparated comma-separated extensions, or {@code null}
     * @return the parsed extensions, or {@link #DEFAULT} when the value is {@code null} or blank
     * @throws IllegalArgumentException if a non-blank entry is invalid
     */
    public static TemplateExtensions parse(@Nullable String commaSeparated) {
        if (commaSeparated == null || commaSeparated.isBlank()) {
            return DEFAULT;
        }
        var values = new ArrayList<String>();
        for (var value : commaSeparated.split(",")) {
            if (!value.isBlank()) {
                values.add(value);
            }
        }
        return of(values);
    }

    private static String normalize(@Nullable String extension) {
        var value = Objects.requireNonNull(extension, "Extension").trim();
        if (value.startsWith(".")) {
            value = value.substring(1);
        }
        if (value.isEmpty() || value.contains("/") || value.contains("\\")) {
            throw new IllegalArgumentException("Invalid template extension: '" + extension + "'");
        }
        return "." + value;
    }

    /**
     * Returns the extensions, with a leading dot, in the order they were given.
     *
     * @return unmodifiable list of normalized extensions
     */
    public List<String> values() {
        return extensions;
    }

    /**
     * Returns whether {@code fileName} ends with one of the configured extensions.
     *
     * @param fileName file name or path to test
     * @return {@code true} if {@code fileName} matches an extension
     */
    public boolean matches(String fileName) {
        return extensionOf(fileName) != null;
    }

    /**
     * Removes the matching extension (the longest one) from {@code fileName}; other names are returned as is.
     *
     * @param fileName file name or path
     * @return {@code fileName} without its matching extension, or unchanged if none matched
     */
    public String strip(String fileName) {
        var extension = extensionOf(fileName);
        return extension == null ? fileName : fileName.substring(0, fileName.length() - extension.length());
    }

    private @Nullable String extensionOf(String fileName) {
        Objects.requireNonNull(fileName, "File name");
        for (var extension : longestFirst) {
            if (fileName.endsWith(extension)) {
                return extension;
            }
        }
        return null;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof TemplateExtensions that && extensions.equals(that.extensions);
    }

    @Override
    public int hashCode() {
        return extensions.hashCode();
    }

    @Override
    public String toString() {
        return String.join(",", extensions);
    }
}
