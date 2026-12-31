/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.test;

import dev.handlebarsjava.TemplateException;
import dev.handlebarsjava.compiler.TemplateSourceGenerator;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.parser.HandlebarsParser;
import dev.handlebarsjava.parser.ParsedTemplate;
import dev.handlebarsjava.parser.TemplateExtensions;
import dev.handlebarsjava.parser.TemplatePolicy;
import dev.handlebarsjava.processor.HandlebarsProcessor;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.annotation.processing.SupportedOptions;
import org.jspecify.annotations.Nullable;

/** {@link HandlebarsProcessor} that compiles templates held in memory instead of reading an input directory. */
@SupportedAnnotationTypes("*")
@SupportedOptions({
    HandlebarsProcessor.INPUT_DIRECTORIES,
    HandlebarsProcessor.KNOWN_HELPERS,
    HandlebarsProcessor.COMPILER_OPTIONS,
    HandlebarsProcessor.DELIMITERS,
    HandlebarsProcessor.EXTENSIONS,
    HandlebarsProcessor.POLICY,
    HandlebarsProcessor.DEBUG
})
final class InMemoryHandlebarsProcessor extends HandlebarsProcessor {
    private final Path root;
    private final Map<String, String> sources;
    private final TemplatePolicy policy;

    InMemoryHandlebarsProcessor(Path root, Map<String, String> sources, TemplatePolicy policy) {
        this.root = root;
        this.sources = sources;
        this.policy = policy;
    }

    @Override
    protected Map<Path, List<ParsedTemplate>> readTemplates(
            @Nullable String configured,
            Set<CompilerOption> options,
            TemplatePolicy policy,
            String[] delimiters,
            TemplateExtensions extensions)
            throws IOException {
        var parser = new HandlebarsParser();
        var templates = new ArrayList<ParsedTemplate>();
        for (var source : sources.entrySet()) {
            try {
                templates.add(parser.parse(
                        source.getKey(), source.getValue(), options, this.policy, delimiters[0], delimiters[1]));
            } catch (TemplateException e) {
                throw new IOException(TemplateSourceGenerator.diagnostic(source.getKey(), e), e);
            }
        }
        return Map.of(root, templates);
    }
}
