/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.parser;

import dev.handlebarsjava.TemplateException;
import dev.handlebarsjava.parser.TemplateOpCode.Symbol;
import org.jspecify.annotations.Nullable;

/**
 * Formats and constructs source-located {@link TemplateException} instances for a template.
 */
public class HandlebarsErrorReporter {

    /*package*/ final String templateName;
    private final String templateSource;
    private final int hiddenLines;
    private final int firstLine;
    private final int columnOffset;
    private int modelLine;
    private int modelColumn;

    /**
     * Creates an error reporter for {@code templateName} and its full {@code templateSource}.
     *
     * @param templateName logical template name shown in error messages
     * @param templateSource complete template source text
     */
    public HandlebarsErrorReporter(String templateName, String templateSource) {
        this(templateName, templateSource, 0, 1, 0);
    }

    /**
     * Reports errors for a source whose first {@code hiddenLines} lines are synthetic: they are left out of the
     * evidence and the first remaining line is reported as {@code firstLine}. Reported columns are shifted by
     * {@code columnOffset}; the evidence is not.
     *
     * @param templateName logical template name shown in error messages
     * @param templateSource template source text including any synthetic prefix lines
     * @param hiddenLines number of leading synthetic lines omitted from snippets and line counts
     * @param firstLine 1-based line number of the first visible line in the enclosing file
     * @param columnOffset horizontal column offset added to reported diagnostic columns
     */
    public HandlebarsErrorReporter(
            String templateName, String templateSource, int hiddenLines, int firstLine, int columnOffset) {
        this.templateName = templateName;
        this.templateSource = templateSource;
        this.hiddenLines = hiddenLines;
        this.firstLine = firstLine;
        this.columnOffset = columnOffset;
    }

    /**
     * Records where the {@code @model} type was written: one-based line, zero-based column.
     *
     * @param line 1-based source line number
     * @param column 0-based source column number
     */
    public void modelTypeAt(int line, int column) {
        this.modelLine = line;
        this.modelColumn = column;
    }

    /**
     * Returns the one-based line of the {@code @model} type, or {@code 0} when the template has no model directive.
     *
     * @return the 1-based line number, or {@code 0}
     */
    public int modelLine() {
        return modelLine;
    }

    /**
     * Returns the zero-based column of the {@code @model} type.
     *
     * @return the 0-based column number
     */
    public int modelColumn() {
        return modelColumn;
    }

    /**
     * Returns executable template source without the model directive for {@link CompilerOption#KEEP_SOURCE}.
     *
     * @return template source excluding any leading {@code {{@model ...}}} directive
     */
    public String getTemplateSource() {
        var indexOf = templateSource.indexOf("{{@model");
        if (indexOf == -1) return templateSource;
        int endIndex = templateSource.indexOf("}}", indexOf);
        if (endIndex == -1) return templateSource;
        var i = endIndex + 2;
        while (i < templateSource.length()) {
            var ch = templateSource.charAt(i);
            if (ch == '\n') {
                i++;
                break;
            } else if (Character.isWhitespace(ch)) {
                i++;
            } else {
                break;
            }
        }
        return templateSource.substring(i);
    }

    /**
     * Builds a {@link TemplateException} positioned at {@code offendingSymbol}.
     *
     * @param message error description
     * @param offendingSymbol token symbol identifying text, line, and zero-based column
     * @return the constructed exception
     */
    public TemplateException createSourceException(String message, Symbol offendingSymbol) {
        return createSourceException(message, offendingSymbol.text(), offendingSymbol.line(), offendingSymbol.column());
    }

    /**
     * Builds a {@link TemplateException} positioned at a hash key, found on the source line right before its value.
     * Falls back to the value position when the key is not on the value's line.
     *
     * @param message error description
     * @param key hash key name
     * @param value symbol of the hash value
     * @return the constructed exception
     */
    public TemplateException createHashKeyException(String message, String key, Symbol value) {
        var lines = templateSource.split("\r?\n", -1);
        if (value.line() >= 1 && value.line() <= lines.length) {
            var text = lines[value.line() - 1];
            var index = text.lastIndexOf(key, Math.max(0, value.column() - 1));
            if (index >= 0) {
                // Symbol columns are one less than the source column, see createSourceException
                return createSourceException(message, key, value.line(), Math.max(0, index - 1));
            }
        }
        return createSourceException(message, value);
    }

    /**
     * Builds a {@link TemplateException} from a 1-based line and 0-based column, reporting a 1-based column.
     *
     * @param message error description
     * @param offendingText token or snippet highlighted by the caret, or {@code null}
     * @param line 1-based line number
     * @param column 0-based column index within {@code line}
     * @return the constructed exception
     */
    public TemplateException createSourceException(
            String message, @Nullable String offendingText, int line, int column) {
        return build(message, offendingText, line, column, column + 1);
    }

    /**
     * Reports a syntax error using the parser's zero-based diagnostic column.
     *
     * @param message syntax error description
     * @param offendingText offending token text, or {@code null}
     * @param line 1-based line number
     * @param column 0-based diagnostic column
     * @return the constructed exception
     */
    public TemplateException createSyntaxException(
            String message, @Nullable String offendingText, int line, int column) {
        return build(message, offendingText, line, column, column);
    }

    private TemplateException build(
            String message, @Nullable String offendingText, int line, int column, int reportedColumn) {
        var visibleLine = line - hiddenLines;
        var evidence = buildVisualSnippet(visibleLine, column, offendingText, visibleSource(), firstLine - 1);
        return TemplateException.build(
                templateName, visibleLine + firstLine - 1, reportedColumn + columnOffset, message, evidence);
    }

    private String visibleSource() {
        var start = 0;
        for (int hidden = 0; hidden < hiddenLines && start >= 0; hidden++) {
            var newline = templateSource.indexOf('\n', start);
            start = newline < 0 ? -1 : newline + 1;
        }
        return start < 0 ? "" : templateSource.substring(start);
    }

    /**
     * Builds the visual snippet incorporating your prevLine/nextLine context alongside the precise
     * ^^^ pointer.
     */
    /*package*/ static String buildVisualSnippet(
            int errorLine, int errorCol, @Nullable String offendingText, @Nullable String sourceCode) {
        return buildVisualSnippet(errorLine, errorCol, offendingText, sourceCode, 0);
    }

    /*package*/ static String buildVisualSnippet(
            int errorLine,
            int errorCol,
            @Nullable String offendingText,
            @Nullable String sourceCode,
            int numberOffset) {
        if (sourceCode == null || sourceCode.isEmpty()) {
            return "     | <Source unavailable>";
        }

        // Split source code into lines on the fly only when an error is being reported
        String[] lines = sourceCode.split("\r?\n");

        if (errorLine < 1 || errorLine > lines.length) {
            return "     | <Source unavailable>";
        }

        int prevLineIdx = errorLine - 2;
        int targetLineIdx = errorLine - 1;

        var snippet = new StringBuilder();

        // Context: Previous Line
        if (prevLineIdx >= 0) {
            snippet.append(String.format("%4d | %s\n", errorLine - 1 + numberOffset, lines[prevLineIdx]));
        }

        // Context: Target Line
        snippet.append(String.format("%4d | %s\n", errorLine + numberOffset, lines[targetLineIdx]));

        // Pointer Calculation
        int errorLength = 1;
        if (offendingText != null && !offendingText.equals("<EOF>")) {
            errorLength = offendingText.length();
        }
        // Prevent pointer from bleeding past the line length
        errorLength = Math.clamp(lines[targetLineIdx].length() - errorCol, 1, errorLength);

        // Draw Pointer
        snippet.append("     |  ");
        snippet.repeat(" ", errorCol);
        snippet.repeat("^", errorLength);

        // Context: Next Line
        if (errorLine < lines.length) {
            snippet.append("\n").append(String.format("%4d | %s", errorLine + 1 + numberOffset, lines[errorLine]));
        }

        return snippet.toString();
    }
}
