/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.lint;

import dev.handlebarsjava.TemplateException;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.parser.HandlebarsParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;

/** Parses templates and runs the configured rules. Thread-safe. */
public final class Linter {
    private final LintConfig config;

    /**
     * Creates a linter using the supplied configuration.
     *
     * @param config linter configuration
     */
    public Linter(LintConfig config) {
        this.config = Objects.requireNonNull(config, "Lint config");
    }

    /**
     * Lints one template in memory. Syntax errors, validation errors, and policy violations are reported as
     * {@link Severity#ERROR} diagnostics with the {@code syntax} or {@code policy} rule id and stop further checks.
     *
     * @param templateName logical template name shown in diagnostics
     * @param source template source text
     * @return immutable list of diagnostics sorted by line and column
     */
    public List<Diagnostic> lint(String templateName, String source) {
        var options = EnumSet.noneOf(CompilerOption.class);
        options.addAll(config.options());
        options.add(CompilerOption.GENERATE_AST);
        dev.handlebarsjava.parser.ParsedTemplate parsed;
        try {
            parsed = new HandlebarsParser()
                    .parse(
                            templateName,
                            source,
                            options,
                            config.policy(),
                            config.startDelimiter(),
                            config.endDelimiter());
        } catch (TemplateException e) {
            var rule = e.getMessage().contains("template policy") ? "policy" : "syntax";
            return List.of(new Diagnostic(
                    templateName,
                    rule,
                    Severity.ERROR,
                    firstLine(e.getMessage(), templateName),
                    e.getLine(),
                    e.getColumn()));
        }
        var document = Objects.requireNonNull(parsed.ast(), "GENERATE_AST requires a ast");
        var context = new LintRule.Context(document, config);
        var found = new ArrayList<Diagnostic>();
        for (var rule : config.rules()) {
            if (!config.enabled(rule)) continue;
            var severity = config.severity(rule);
            rule.check(
                    context,
                    (span, message) -> found.add(new Diagnostic(
                            templateName, rule.id(), severity, message, span.startLine(), span.startColumn() + 1)));
        }
        found.sort(Comparator.comparingInt(Diagnostic::line).thenComparingInt(Diagnostic::column));
        return List.copyOf(found);
    }

    /**
     * Lints a template file on disk; its reported name is the path of {@code file} relative to {@code root}.
     *
     * @param root base directory used to compute the relative template name
     * @param file template file to read and lint
     * @return immutable list of diagnostics for the file
     * @throws IOException if reading {@code file} fails
     */
    public List<Diagnostic> lintFile(Path root, Path file) throws IOException {
        var name = root.relativize(file).toString().replace("\\", "/");
        return lint(name, Files.readString(file));
    }

    /**
     * Walks {@code root} in sorted path order and lints every template file matching the configured extensions.
     *
     * @param root root directory to scan
     * @return immutable list of diagnostics across all matched templates
     * @throws IOException if walking {@code root} or reading a template file fails
     */
    public List<Diagnostic> lintDirectory(Path root) throws IOException {
        List<Path> files;
        try (var walk = Files.walk(root)) {
            files = walk.filter(Files::isRegularFile)
                    .filter(file ->
                            config.extensions().matches(file.getFileName().toString()))
                    .sorted()
                    .toList();
        }
        var all = new ArrayList<Diagnostic>();
        for (var file : files) {
            all.addAll(lintFile(root, file));
        }
        return List.copyOf(all);
    }

    /** The exception message is "name:[l,c]: message:\n evidence"; keep only the message. */
    private static String firstLine(String message, String templateName) {
        var line = message.lines().findFirst().orElse(message);
        var prefix = line.indexOf("]: ");
        var text = prefix >= 0 && line.startsWith(templateName) ? line.substring(prefix + 3) : line;
        return text.endsWith(":") ? text.substring(0, text.length() - 1) : text;
    }
}
