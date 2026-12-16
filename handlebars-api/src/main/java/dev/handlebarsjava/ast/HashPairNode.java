/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.ast;

import java.util.List;

/**
 * Named {@code name=value} hash argument pair.
 *
 * @param span source span covering the key, {@code =}, and value
 * @param name the hash parameter name
 * @param value the parameter value expression
 */
public record HashPairNode(SourceSpan span, String name, Expression value) implements SyntaxNode {
    @Override
    public String toString() {
        return AstRenderer.render(this);
    }

    @Override
    public List<SyntaxNode> children() {
        return List.of(value);
    }
}
