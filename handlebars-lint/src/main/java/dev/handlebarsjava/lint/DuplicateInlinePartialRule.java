/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.lint;

import dev.handlebarsjava.ast.Expression;
import dev.handlebarsjava.ast.Node;
import java.util.HashSet;
import java.util.List;

/** {@code {{#*inline "x"}}} declared twice in the same scope; the later one silently replaces the first. */
final class DuplicateInlinePartialRule implements LintRule {
    @Override
    public String id() {
        return "duplicate-inline-partial";
    }

    @Override
    public Severity defaultSeverity() {
        return Severity.ERROR;
    }

    @Override
    public void check(Context context, Reporter reporter) {
        scan(context.document().nodes(), reporter);
        context.document().walk().forEach(node -> {
            switch (node) {
                case Node.BlockNode block -> {
                    scan(block.body(), reporter);
                    block.branches().forEach(branch -> scan(branch.body(), reporter));
                }
                case Node.PartialNode partial -> scan(partial.body(), reporter);
                case Node.BlockDefinitionNode definition -> scan(definition.body(), reporter);
                default -> {}
            }
        });
    }

    private static void scan(List<Node> scope, Reporter reporter) {
        var seen = new HashSet<String>();
        for (var node : scope) {
            if (node instanceof Node.BlockNode block
                    && block.kind() == Node.BlockKind.DECORATOR
                    && block.head().target() instanceof Expression.PathNode path
                    && path.path().equals("inline")
                    && !block.head().arguments().isEmpty()
                    && block.head().arguments().getFirst() instanceof Expression.StringLiteralNode name
                    && !seen.add(name.value())) {
                reporter.report(name.span(), "Inline partial '" + name.value() + "' is already declared in this scope");
            }
        }
    }
}
