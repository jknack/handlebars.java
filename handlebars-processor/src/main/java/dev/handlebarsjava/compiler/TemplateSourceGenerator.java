/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.compiler;

import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.parser.HandlebarsParser;
import dev.handlebarsjava.parser.ParsedTemplate;
import dev.handlebarsjava.parser.TemplateExtensions;
import dev.handlebarsjava.parser.TemplatePolicy;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads template files and parses them for javac's annotation processor. */
public final class TemplateSourceGenerator {
    private TemplateSourceGenerator() {}

    /**
     * Reads each outermost input root once, retaining root-relative template names.
     *
     * @param sourceRoots template source directories
     * @param options compiler options controlling parsing and AST retention
     * @return parsed templates grouped by normalized source root
     * @throws IOException if a root is missing, unreadable, or a template fails to parse
     */
    public static Map<Path, List<ParsedTemplate>> readTemplates(
            Collection<Path> sourceRoots, Set<CompilerOption> options) throws IOException {
        return readTemplates(sourceRoots, options, "{{", "}}");
    }

    /**
     * Reads each outermost input root once, parsing templates with the given initial delimiters.
     *
     * @param sourceRoots template source directories
     * @param options compiler options controlling parsing and AST retention
     * @param startDelimiter initial opening delimiter
     * @param endDelimiter initial closing delimiter
     * @return parsed templates grouped by normalized source root
     * @throws IOException if a root is missing, unreadable, or a template fails to parse
     */
    public static Map<Path, List<ParsedTemplate>> readTemplates(
            Collection<Path> sourceRoots, Set<CompilerOption> options, String startDelimiter, String endDelimiter)
            throws IOException {
        return readTemplates(sourceRoots, options, TemplatePolicy.trusted(), startDelimiter, endDelimiter);
    }

    /**
     * Like {@link #readTemplates(Collection, Set, String, String)}, rejecting what the policy does not allow.
     *
     * @param sourceRoots template source directories
     * @param options compiler options controlling parsing and AST retention
     * @param policy capability policy enforced during parsing
     * @param startDelimiter initial opening delimiter
     * @param endDelimiter initial closing delimiter
     * @return parsed templates grouped by normalized source root
     * @throws IOException if a root is missing, unreadable, or a template fails to parse
     */
    public static Map<Path, List<ParsedTemplate>> readTemplates(
            Collection<Path> sourceRoots,
            Set<CompilerOption> options,
            TemplatePolicy policy,
            String startDelimiter,
            String endDelimiter)
            throws IOException {
        return readTemplates(sourceRoots, options, policy, startDelimiter, endDelimiter, TemplateExtensions.DEFAULT);
    }

    /**
     * Like the policy overload, reading only the files whose name ends with one of the given extensions.
     *
     * @param sourceRoots template source directories
     * @param options compiler options controlling parsing and AST retention
     * @param policy capability policy enforced during parsing
     * @param startDelimiter initial opening delimiter
     * @param endDelimiter initial closing delimiter
     * @param extensions template file extensions to include
     * @return parsed templates grouped by normalized source root
     * @throws IOException if a root is missing, unreadable, or a template fails to parse
     */
    public static Map<Path, List<ParsedTemplate>> readTemplates(
            Collection<Path> sourceRoots,
            Set<CompilerOption> options,
            TemplatePolicy policy,
            String startDelimiter,
            String endDelimiter,
            TemplateExtensions extensions)
            throws IOException {
        var roots = sourceRoots.stream()
                .map(Path::toAbsolutePath)
                .map(Path::normalize)
                .distinct()
                .sorted()
                .toList();
        for (var root : roots) {
            if (!Files.isDirectory(root)) {
                throw new IOException("Template input directory does not exist: " + root);
            }
        }
        var result = new LinkedHashMap<Path, List<ParsedTemplate>>();
        var parser = new HandlebarsParser();
        for (var root : roots) {
            if (roots.stream().anyMatch(other -> !other.equals(root) && root.startsWith(other))) {
                continue;
            }
            var templates = new ArrayList<ParsedTemplate>();
            try (var files = Files.walk(root)) {
                for (var file : files.filter(Files::isRegularFile)
                        .filter(file -> extensions.matches(file.getFileName().toString()))
                        .sorted()
                        .toList()) {
                    try {
                        templates.add(parser.parse(root, file, options, policy, startDelimiter, endDelimiter));
                    } catch (dev.handlebarsjava.TemplateException e) {
                        throw new IOException(diagnostic(file.toString(), e), e);
                    }
                }
            }
            result.put(root, List.copyOf(templates));
        }
        return result;
    }

    /**
     * Formats a template error like a javac diagnostic: {@code path:[line,column] message}.
     *
     * @param path source file or template path to display
     * @param error template exception to format
     * @return formatted single-line or snippet-prefixed diagnostic message
     */
    public static String diagnostic(String path, dev.handlebarsjava.TemplateException error) {
        var location = "[" + error.getLine() + "," + error.getColumn() + "]";
        var prefix = error.getTemplateName() + ":" + location + ": ";
        var message = error.getMessage();
        if (error.getLine() == 0 || !message.startsWith(prefix)) return path + ": " + message;
        return path + ":" + location + " " + message.substring(prefix.length());
    }
}
