/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.ast;

import java.util.List;
import java.util.stream.Stream;

/** Any element of the source model; immutable and positioned. */
public sealed interface SyntaxNode permits Node, Expression, BranchNode, HashPairNode, BlockParamNode {
    /**
     * Returns the source span covering this syntax element.
     *
     * @return the source span
     */
    SourceSpan span();

    /**
     * Returns direct child syntax elements in source order.
     *
     * @return unmodifiable list of direct children
     */
    List<SyntaxNode> children();

    /**
     * Returns this node followed by all descendants in pre-order source traversal.
     *
     * @return pre-order stream of syntax nodes
     */
    default Stream<SyntaxNode> walk() {
        return Stream.concat(Stream.of(this), children().stream().flatMap(SyntaxNode::walk));
    }

    /**
     * Returns descendants (excluding this node) of the given type in source order.
     *
     * @param <T> the target syntax node subtype
     * @param type the syntax node class to match
     * @return pre-order stream of matching descendant nodes
     */
    default <T extends SyntaxNode> Stream<T> descendants(Class<T> type) {
        return children().stream()
                .flatMap(SyntaxNode::walk)
                .filter(type::isInstance)
                .map(type::cast);
    }
}
