/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.runtime;

import dev.handlebarsjava.ExecutableTemplate;
import dev.handlebarsjava.ast.TemplateNode;
import java.util.Objects;

/**
 * An executable template and the source AST structure obtained from the same parse.
 *
 * @param <T> expected model type of the template
 * @param template executable runtime template
 * @param document retained unoptimized template AST
 */
public record InspectedTemplate<T>(ExecutableTemplate<T> template, TemplateNode document) {
    /** Validates that both {@code template} and {@code document} are non-null. */
    public InspectedTemplate {
        Objects.requireNonNull(template, "Template");
        Objects.requireNonNull(document, "Document");
    }
}
