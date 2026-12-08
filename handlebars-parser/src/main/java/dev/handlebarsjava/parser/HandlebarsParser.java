/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.parser;

import dev.handlebarsjava.ast.TemplateNode;
import dev.handlebarsjava.internal.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;

/**
 * Parses Handlebars template sources into either raw {@link TemplateNode} ASTs or validated, optimized
 * {@link ParsedTemplate} instruction streams.
 */
public class HandlebarsParser {
    private static final boolean DEBUG = false;

    /** Creates a parser instance. */
    public HandlebarsParser() {}

    /**
     * Where errors are reported: the {@code path} to show, how many leading source lines are synthetic and must not
     * be shown ({@code hiddenLines}), the line number of the first visible line ({@code firstLine}) and how far
     * the template text is indented in that file ({@code columnOffset}).
     *
     * @param path file or template path shown in diagnostics
     * @param hiddenLines number of synthetic leading lines omitted from diagnostics
     * @param firstLine 1-based line number of the first visible template line
     * @param columnOffset column shift added to reported columns
     */
    public record ErrorOrigin(String path, int hiddenLines, int firstLine, int columnOffset) {
        /**
         * Creates an origin pointing directly to line 1, column 0 of {@code path}.
         *
         * @param path file or template path
         * @return an {@link ErrorOrigin} with no hidden lines or column offset
         */
        public static ErrorOrigin of(String path) {
            return new ErrorOrigin(path, 0, 1, 0);
        }
    }

    /**
     * Reads and parses {@code sourceFile} using default <code>&#123;&#123;</code> / <code>&#125;&#125;</code> delimiters and a trusted policy.
     *
     * @param sourceRoot root directory used to compute the relative template name
     * @param sourceFile path to the template file on disk
     * @param options compiler options controlling whitespace optimization and AST retention
     * @return the parsed and validated template
     * @throws IOException if reading {@code sourceFile} fails
     */
    public ParsedTemplate parse(Path sourceRoot, Path sourceFile, Set<CompilerOption> options) throws IOException {
        return parse(sourceRoot, sourceFile, options, "{{", "}}");
    }

    /**
     * Reads and parses {@code sourceFile} using custom initial delimiters and a trusted policy.
     *
     * @param sourceRoot root directory used to compute the relative template name
     * @param sourceFile path to the template file on disk
     * @param options compiler options controlling whitespace optimization and AST retention
     * @param startDelimiter initial opening delimiter
     * @param endDelimiter initial closing delimiter
     * @return the parsed and validated template
     * @throws IOException if reading {@code sourceFile} fails
     */
    public ParsedTemplate parse(
            Path sourceRoot, Path sourceFile, Set<CompilerOption> options, String startDelimiter, String endDelimiter)
            throws IOException {
        return parse(sourceRoot, sourceFile, options, TemplatePolicy.trusted(), startDelimiter, endDelimiter);
    }

    /**
     * Reads and parses {@code sourceFile}, enforcing {@code policy} and using the given initial delimiters.
     *
     * @param sourceRoot root directory used to compute the relative template name
     * @param sourceFile path to the template file on disk
     * @param options compiler options controlling whitespace optimization and AST retention
     * @param policy capability policy restricting allowed template constructs
     * @param startDelimiter initial opening delimiter
     * @param endDelimiter initial closing delimiter
     * @return the parsed and validated template
     * @throws IOException if reading {@code sourceFile} fails
     */
    public ParsedTemplate parse(
            Path sourceRoot,
            Path sourceFile,
            Set<CompilerOption> options,
            TemplatePolicy policy,
            String startDelimiter,
            String endDelimiter)
            throws IOException {
        var relativePath = sourceRoot.relativize(sourceFile).toString().replace("\\", "/");
        return parse(relativePath, Files.readString(sourceFile), options, policy, startDelimiter, endDelimiter);
    }

    /**
     * Parses {@code templateSource} using default <code>&#123;&#123;</code> / <code>&#125;&#125;</code> delimiters and a trusted policy.
     *
     * @param templatePath logical template name
     * @param templateSource template source text
     * @param options compiler options controlling whitespace optimization and AST retention
     * @return the parsed and validated template
     */
    public ParsedTemplate parse(String templatePath, String templateSource, Set<CompilerOption> options) {
        return parse(templatePath, templateSource, options, "{{", "}}");
    }

    /**
     * Builds the source model of a template using the default delimiters.
     *
     * @param templatePath logical template name
     * @param templateSource template source text
     * @return the unoptimized AST representation
     */
    public TemplateNode analyze(String templatePath, String templateSource) {
        return analyze(templatePath, templateSource, "{{", "}}");
    }

    /**
     * Builds the source model of a template, starting with the given delimiters.
     *
     * @param templatePath logical template name
     * @param templateSource template source text
     * @param startDelimiter initial opening delimiter
     * @param endDelimiter initial closing delimiter
     * @return the unoptimized AST representation
     */
    public TemplateNode analyze(
            String templatePath, String templateSource, String startDelimiter, String endDelimiter) {
        var syntax = syntax(templatePath, templateSource, startDelimiter, endDelimiter);
        return syntax.document();
    }

    private record Syntax(
            HandlebarsErrorReporter errors,
            String name,
            String source,
            CommonTokenStream tokens,
            HbsParser.TemplateContext tree) {
        TemplateNode document() {
            return new DocumentBuilder(errors, name, source, tokens).build(tree);
        }
    }

    private Syntax syntax(String templatePath, String templateSource, String startDelimiter, String endDelimiter) {
        return syntax(templatePath, ErrorOrigin.of(templatePath), templateSource, startDelimiter, endDelimiter);
    }

    private Syntax syntax(
            String templatePath,
            ErrorOrigin origin,
            String templateSource,
            String startDelimiter,
            String endDelimiter) {
        var errorReporter = new HandlebarsErrorReporter(
                origin.path(), templateSource, origin.hiddenLines(), origin.firstLine(), origin.columnOffset());
        var errorListener = new AntlrErrorListener(errorReporter);
        var lexer = new HbsLexer(CharStreams.fromString(templateSource));
        lexer.setDelimiters(startDelimiter, endDelimiter);
        lexer.removeErrorListeners();
        lexer.addErrorListener(errorListener);

        var tokens = new CommonTokenStream(lexer);
        if (DEBUG) {
            tokens.fill();
            for (var token : tokens.getTokens()) {
                // Get the name of the rule defined in your .g4 file
                var ruleName = lexer.getVocabulary().getSymbolicName(token.getType());

                System.out.printf("Type: %-12s | Text: '%s'%n", ruleName, token.getText());
            }
        }

        var parser = new HbsParser(tokens);
        parser.removeErrorListeners();
        parser.addErrorListener(errorListener);
        return new Syntax(errorReporter, templatePath, templateSource, tokens, parser.template());
    }

    /**
     * Parses source using an existing delimiter context without adding synthetic source text.
     *
     * @param templatePath logical template name
     * @param templateSource template source text
     * @param options compiler options controlling whitespace optimization and AST retention
     * @param startDelimiter initial opening delimiter
     * @param endDelimiter initial closing delimiter
     * @return the parsed and validated template
     */
    public ParsedTemplate parse(
            String templatePath,
            String templateSource,
            Set<CompilerOption> options,
            String startDelimiter,
            String endDelimiter) {
        return parse(templatePath, templateSource, options, TemplatePolicy.trusted(), startDelimiter, endDelimiter);
    }

    /**
     * Parses source and rejects constructs that the policy does not allow.
     *
     * @param templatePath logical template name
     * @param templateSource template source text
     * @param options compiler options controlling whitespace optimization and AST retention
     * @param policy capability policy restricting allowed template constructs
     * @param startDelimiter initial opening delimiter
     * @param endDelimiter initial closing delimiter
     * @return the parsed and validated template
     */
    public ParsedTemplate parse(
            String templatePath,
            String templateSource,
            Set<CompilerOption> options,
            TemplatePolicy policy,
            String startDelimiter,
            String endDelimiter) {
        return parse(
                templatePath,
                ErrorOrigin.of(templatePath),
                templateSource,
                options,
                policy,
                startDelimiter,
                endDelimiter);
    }

    /**
     * Parses source like {@link #parse(String, String, Set, TemplatePolicy, String, String)}, reporting errors against
     * {@code origin} while the template keeps {@code templatePath} as its name.
     *
     * @param templatePath logical template name assigned to the returned {@link ParsedTemplate}
     * @param origin source location mapping used in error diagnostics
     * @param templateSource template source text
     * @param options compiler options controlling whitespace optimization and AST retention
     * @param policy capability policy restricting allowed template constructs
     * @param startDelimiter initial opening delimiter
     * @param endDelimiter initial closing delimiter
     * @return the parsed and validated template
     */
    public ParsedTemplate parse(
            String templatePath,
            ErrorOrigin origin,
            String templateSource,
            Set<CompilerOption> options,
            TemplatePolicy policy,
            String startDelimiter,
            String endDelimiter) {
        var syntax = syntax(templatePath, origin, templateSource, startDelimiter, endDelimiter);
        var errorReporter = syntax.errors();
        var document = syntax.document();

        var generator = new OpCodeGenerator(errorReporter, document, startDelimiter, endDelimiter);
        var instructions = generator.generate();
        var retainedDocument = options.contains(CompilerOption.GENERATE_AST) ? document : null;
        if (!options.contains(CompilerOption.IGNORE_STAND_ALONE)) {
            instructions = WhitespaceOptimizer.optimize(instructions);
        }
        instructions = OpCodeOptimizer.optimize(instructions);

        // Extract the optional type pragma
        var declaredType = generator.getDeclaredModelType();
        var dynamicNames = generator.getDynamicNames();
        new OpCodeValidator(errorReporter, dynamicNames).validate(instructions);
        if (!policy.isTrusted()) {
            new PolicyValidator(errorReporter, policy, dynamicNames)
                    .validate(instructions, generator.getDelimiterChanges());
        }
        var encoded = StaticTextEncoder.encode(instructions);

        return new ParsedTemplate(
                templatePath,
                encoded.instructions(),
                errorReporter,
                declaredType,
                dynamicNames,
                encoded.fragments(),
                retainedDocument);
    }
}
