/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Base exception reported by Handlebars for template parsing, loading and rendering errors.
 *
 * <p>Location data ({@link #getLine()}, {@link #getColumn()}) is {@code 0} when unknown and {@link #getTag()} is
 * {@code null} unless the error happened while executing a template tag.
 */
public class TemplateException extends RuntimeException {

    /**
     * The template name where the error occurred, or {@code null}.
     *
     * @serial
     */
    private final @Nullable String templateName;

    /**
     * The template tag associated with the error, or {@code null}.
     *
     * @serial
     */
    private final @Nullable String tag;

    /**
     * The 1-based source line number, or {@code 0} when unknown.
     *
     * @serial
     */
    private final int line;

    /**
     * The 1-based source column number, or {@code 0} when unknown.
     *
     * @serial
     */
    private final int column;

    private TemplateException(
            String message,
            @Nullable String templateName,
            @Nullable String tag,
            int line,
            int column,
            @Nullable Throwable cause) {
        super(message, cause);
        this.templateName = templateName;
        this.tag = tag;
        this.line = line;
        this.column = column;
    }

    /**
     * Error found in template source, like a syntax or semantic error.
     *
     * @param templateName the template name
     * @param line the 1-based line number
     * @param column the 1-based column number
     * @param message the error description
     * @param evidence the formatted source snippet around the error
     * @return the constructed {@link TemplateException}
     */
    public static TemplateException build(String templateName, int line, int column, String message, String evidence) {
        return new TemplateException(
                String.format("%s:[%d,%d]: %s:\n%s", templateName, line, column, message, evidence),
                templateName,
                null,
                line,
                column,
                null);
    }

    /**
     * Error raised while executing a template tag.
     *
     * @param templateName the template name
     * @param tag the template tag text at the failure site
     * @param line the 1-based line number
     * @param column the 1-based column number
     * @param cause the underlying cause, or {@code null}
     * @return the constructed {@link TemplateException}
     */
    public static TemplateException runtime(
            String templateName, String tag, int line, int column, @Nullable Throwable cause) {
        return new TemplateException(
                templateName
                        + ":["
                        + line
                        + ","
                        + column
                        + "] "
                        + tag
                        + Optional.ofNullable(cause)
                                .map(Throwable::getMessage)
                                .map(message -> ": " + message)
                                .orElse(""),
                templateName,
                tag,
                line,
                column,
                cause);
    }

    /**
     * Requested fragment doesn't exist.
     *
     * @param templateName the template name, or {@code null} if unknown
     * @param fragment the requested fragment name
     * @return the constructed {@link FragmentNotFound} exception
     */
    public static FragmentNotFound fragmentNotFound(@Nullable String templateName, String fragment) {
        return new FragmentNotFound(templateName, fragment);
    }

    /**
     * Template source could not be read.
     *
     * @param templateName the template name
     * @param cause the underlying I/O or loading failure, or {@code null}
     * @return the constructed {@link Loading} exception
     */
    public static Loading loading(String templateName, @Nullable Throwable cause) {
        return new Loading(templateName, cause);
    }

    /**
     * No template is registered or loadable under the requested name.
     *
     * @param templateName the requested template name
     * @param hint extra guidance appended to the message, or {@code null}
     * @return the constructed {@link NotFound} exception
     */
    public static NotFound notFound(String templateName, @Nullable String hint) {
        return new NotFound(templateName, hint);
    }

    /** Requested template doesn't exist. */
    public static final class NotFound extends TemplateException {
        private NotFound(String templateName, @Nullable String hint) {
            super(
                    "Template not found: " + templateName + (hint == null ? "" : ". " + hint),
                    templateName,
                    null,
                    0,
                    0,
                    null);
        }
    }

    /** Requested fragment doesn't exist. */
    public static final class FragmentNotFound extends TemplateException {
        private FragmentNotFound(@Nullable String templateName, String fragment) {
            super(
                    (templateName == null ? "" : templateName + ": ") + "Fragment not found: '" + fragment + "'",
                    templateName,
                    null,
                    0,
                    0,
                    null);
        }
    }

    /** Template source could not be read. */
    public static final class Loading extends TemplateException {
        private Loading(String templateName, @Nullable Throwable cause) {
            super("Could not load template: " + templateName, templateName, null, 0, 0, cause);
        }
    }

    /**
     * Returns the template name associated with this error, or {@code null} if unknown.
     *
     * @return the template name, or {@code null}
     */
    public @Nullable String getTemplateName() {
        return templateName;
    }

    /**
     * Returns the template tag where the runtime error occurred, or {@code null} for non-tag errors.
     *
     * @return the template tag, or {@code null}
     */
    public @Nullable String getTag() {
        return tag;
    }

    /**
     * Returns the 1-based line number of the error, or {@code 0} when unknown.
     *
     * @return the line number, or {@code 0}
     */
    public int getLine() {
        return line;
    }

    /**
     * Returns the 1-based column number of the error, or {@code 0} when unknown.
     *
     * @return the column number, or {@code 0}
     */
    public int getColumn() {
        return column;
    }
}
