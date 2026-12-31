/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.parser;

import static java.util.stream.Collectors.toUnmodifiableMap;

import dev.handlebarsjava.ast.TemplateNode;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Result of parsing and validating a Handlebars template.
 *
 * @param templateName logical template name
 * @param instructions optimized, static-encoded instruction sequence
 * @param errorReporter error reporter bound to this template's source and origin
 * @param declaredType model type declared via {@code {{@model ...}}}, or {@code "java.lang.Object"} when omitted
 * @param dynamicNames synthetic subexpression keys generated for dynamic helper/partial calls
 * @param fragments extracted {@code {{#fragment "name"}}} opcode programs keyed by fragment name
 * @param ast unoptimized AST retained when {@link CompilerOption#GENERATE_AST} is enabled, or {@code null}
 * @param policy capability policy used to validate the template
 */
public record ParsedTemplate(
        String templateName,
        List<TemplateOpCode> instructions,
        HandlebarsErrorReporter errorReporter,
        String declaredType,
        Map<String, TemplateOpCode.Arg.SubExpression> dynamicNames,
        Map<String, List<TemplateOpCode>> fragments,
        @Nullable TemplateNode ast,
        TemplatePolicy policy) {
    /** Normalizes instruction, dynamic-name, and fragment collections to unmodifiable copies. */
    public ParsedTemplate {
        instructions = List.copyOf(instructions);
        dynamicNames = Map.copyOf(dynamicNames);
        fragments = fragments.entrySet().stream()
                .collect(toUnmodifiableMap(Map.Entry::getKey, e -> List.copyOf(e.getValue())));
        Objects.requireNonNull(policy, "policy");
    }

    /**
     * Creates a parsed template with a retained AST and the trusted policy.
     *
     * @param templateName logical template name
     * @param instructions template instructions
     * @param errorReporter source error reporter
     * @param declaredType declared model type
     * @param dynamicNames dynamic name expressions
     * @param fragments fragment programs
     * @param ast retained AST, or {@code null}
     */
    public ParsedTemplate(
            String templateName,
            List<TemplateOpCode> instructions,
            HandlebarsErrorReporter errorReporter,
            String declaredType,
            Map<String, TemplateOpCode.Arg.SubExpression> dynamicNames,
            Map<String, List<TemplateOpCode>> fragments,
            @Nullable TemplateNode ast) {
        this(
                templateName,
                instructions,
                errorReporter,
                declaredType,
                dynamicNames,
                fragments,
                ast,
                TemplatePolicy.trusted());
    }

    /**
     * Creates a parsed template without a retained AST.
     *
     * @param templateName logical template name
     * @param instructions instruction sequence
     * @param errorReporter error reporter bound to this template's source
     * @param declaredType declared model type name
     * @param dynamicNames dynamic-name subexpressions keyed by synthetic id
     * @param fragments fragment opcode programs keyed by fragment name
     */
    public ParsedTemplate(
            String templateName,
            List<TemplateOpCode> instructions,
            HandlebarsErrorReporter errorReporter,
            String declaredType,
            Map<String, TemplateOpCode.Arg.SubExpression> dynamicNames,
            Map<String, List<TemplateOpCode>> fragments) {
        this(templateName, instructions, errorReporter, declaredType, dynamicNames, fragments, null);
    }

    /**
     * Creates a parsed template with no fragments and no retained AST.
     *
     * @param templateName logical template name
     * @param instructions instruction sequence
     * @param errorReporter error reporter bound to this template's source
     * @param declaredType declared model type name
     * @param dynamicNames dynamic-name subexpressions keyed by synthetic id
     */
    public ParsedTemplate(
            String templateName,
            List<TemplateOpCode> instructions,
            HandlebarsErrorReporter errorReporter,
            String declaredType,
            Map<String, TemplateOpCode.Arg.SubExpression> dynamicNames) {
        this(templateName, instructions, errorReporter, declaredType, dynamicNames, Map.of(), null);
    }
}
