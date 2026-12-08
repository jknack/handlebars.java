/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.ast;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Immutable source model of one template, built before any optimization.
 *
 * @param templateName template name or path
 * @param source the complete original source; every span indexes into it
 * @param nodes root statements in source order
 */
public record TemplateNode(String templateName, String source, List<Node> nodes) {
    @Override
    public String toString() {
        return AstRenderer.render(this);
    }

    /** Normalizes root statements to an unmodifiable copy. */
    public TemplateNode {
        nodes = List.copyOf(nodes);
    }

    /**
     * Returns all nodes and expressions in source order (pre-order).
     *
     * @return pre-order stream of all syntax nodes in the template
     */
    public Stream<SyntaxNode> walk() {
        return nodes.stream().flatMap(SyntaxNode::walk);
    }

    /**
     * Returns a recursive stream of every node or expression of the given type in source order.
     *
     * @param <T> the target syntax node subtype
     * @param type the syntax node class to match
     * @return pre-order stream of matching nodes
     */
    public <T extends SyntaxNode> Stream<T> nodes(Class<T> type) {
        return walk().filter(type::isInstance).map(type::cast);
    }

    /**
     * Returns {@code {{#fragment}}} blocks in source order, including fragments nested inside other blocks.
     *
     * @return unmodifiable list of fragment block nodes
     */
    public List<Node.BlockNode> fragments() {
        return nodes(Node.BlockNode.class)
                .filter(document -> document.head().target() instanceof Expression.PathNode path
                        && path.path().equals("fragment"))
                .toList();
    }

    /**
     * Returns all syntactic path occurrences in source order; duplicates are retained.
     *
     * @return unmodifiable list of path references
     */
    public List<Reference> references() {
        var out = new ArrayList<Reference>();
        nodes.forEach(node -> collect(node, out));
        return List.copyOf(out);
    }

    private static void collect(Node node, List<Reference> out) {
        switch (node) {
            case Node.OutputNode output -> call(output.call(), Reference.Kind.OUTPUT, output, out);
            case Node.InlineDecoratorNode decorator ->
                call(decorator.call(), Reference.Kind.DECORATOR_HEAD, decorator, out);
            case Node.BlockNode block -> {
                var kind = block.kind() == Node.BlockKind.DECORATOR
                        ? Reference.Kind.DECORATOR_HEAD
                        : Reference.Kind.SECTION_HEAD;
                call(block.head(), kind, block, out);
                block.body().forEach(child -> collect(child, out));
                for (var branch : block.branches()) {
                    if (branch.condition() != null) call(branch.condition(), kind, branch, out);
                    branch.body().forEach(child -> collect(child, out));
                }
            }
            case Node.PartialNode partial -> {
                switch (partial.name()) {
                    case Expression.SubExpressionNode sub ->
                        call(sub.call(), Reference.Kind.PARTIAL_TARGET, partial, out);
                    case Expression.CallNode call -> call(call, Reference.Kind.PARTIAL_TARGET, partial, out);
                    default -> {}
                }
                if (partial.context() != null) {
                    argument(partial.context(), Reference.Kind.PARTIAL_CONTEXT, partial, out);
                }
                partial.hash().forEach(pair -> argument(pair.value(), Reference.Kind.HASH_VALUE, partial, out));
                partial.body().forEach(child -> collect(child, out));
            }
            case Node.BlockDefinitionNode definition -> definition.body().forEach(child -> collect(child, out));
            case Node.TextNode ignored -> {}
            case Node.CommentNode ignored -> {}
            case Node.DelimitersNode ignored -> {}
            case Node.ModelDirectiveNode ignored -> {}
        }
    }

    private static void call(Expression.CallNode call, Reference.Kind headKind, SyntaxNode owner, List<Reference> out) {
        if (call.target() instanceof Expression.PathNode path) out.add(new Reference(headKind, path, owner));
        call.arguments().forEach(arg -> argument(arg, Reference.Kind.ARGUMENT, owner, out));
        call.hash().forEach(pair -> argument(pair.value(), Reference.Kind.HASH_VALUE, owner, out));
    }

    private static void argument(Expression value, Reference.Kind kind, SyntaxNode owner, List<Reference> out) {
        switch (value) {
            case Expression.PathNode path -> out.add(new Reference(kind, path, owner));
            case Expression.SubExpressionNode sub -> call(sub.call(), Reference.Kind.SUBEXPRESSION_HEAD, owner, out);
            case Expression.CallNode call -> call(call, Reference.Kind.SUBEXPRESSION_HEAD, owner, out);
            default -> {}
        }
    }
}
