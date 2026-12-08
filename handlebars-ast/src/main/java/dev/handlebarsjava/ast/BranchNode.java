/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.ast;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * An {@code {{else}}}, {@code {{^}}} or chained {@code {{else if x}}} branch of a block. The span covers
 * the branch tag and its body.
 *
 * @param span source span covering the branch tag and its body
 * @param tag the opening branch tag
 * @param caret {@code true} when written with {@code ^} instead of {@code else}
 * @param condition head of a chained branch, or {@code null} for plain else/inverse
 * @param blockParams block parameters declared on this branch, if any
 * @param body statements inside this branch
 */
public record BranchNode(
        SourceSpan span,
        Tag tag,
        boolean caret,
        Expression.@Nullable CallNode condition,
        List<BlockParamNode> blockParams,
        List<Node> body)
        implements SyntaxNode {
    @Override
    public String toString() {
        return AstRenderer.render(this);
    }

    /** Normalizes block parameters and body statements to unmodifiable copies. */
    public BranchNode {
        blockParams = List.copyOf(blockParams);
        body = List.copyOf(body);
    }

    @Override
    public List<SyntaxNode> children() {
        var all = new ArrayList<SyntaxNode>();
        if (condition != null) all.add(condition);
        all.addAll(blockParams);
        all.addAll(body);
        return List.copyOf(all);
    }
}
