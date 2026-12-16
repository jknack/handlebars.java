/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.ast;

import java.util.List;

/**
 * A block parameter name declared by {@code as |name|}.
 *
 * @param span source span of the parameter name
 * @param name the declared parameter identifier
 */
public record BlockParamNode(SourceSpan span, String name) implements SyntaxNode {
    @Override
    public String toString() {
        return AstRenderer.render(this);
    }

    @Override
    public List<SyntaxNode> children() {
        return List.of();
    }
}
