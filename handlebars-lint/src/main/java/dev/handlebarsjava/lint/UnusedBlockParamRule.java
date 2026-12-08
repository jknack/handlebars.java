/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.lint;

import dev.handlebarsjava.ast.BlockParamNode;
import dev.handlebarsjava.ast.Expression;
import dev.handlebarsjava.ast.Node;
import java.util.List;

/** A block parameter, as in {@code {{#each items as |item index|}}}, that the block never reads. */
final class UnusedBlockParamRule implements LintRule {
    @Override
    public String id() {
        return "unused-block-param";
    }

    @Override
    public Severity defaultSeverity() {
        return Severity.WARNING;
    }

    @Override
    public void check(Context context, Reporter reporter) {
        context.document().nodes(Node.BlockNode.class).forEach(block -> {
            check(block.blockParams(), block.body(), reporter);
            block.branches().forEach(branch -> check(branch.blockParams(), branch.body(), reporter));
        });
    }

    private static void check(List<BlockParamNode> params, List<Node> body, Reporter reporter) {
        for (var param : params) {
            if (!reads(body, param.name())) {
                reporter.report(param.span(), "Block parameter '" + param.name() + "' is never used");
            }
        }
    }

    private static boolean reads(List<Node> body, String name) {
        return body.stream().flatMap(Node::walk).anyMatch(node -> {
            if (!(node instanceof Expression.PathNode path)) return false;
            var segments = path.segments();
            return !segments.isEmpty() && stripBrackets(segments.getFirst()).equals(name);
        });
    }

    private static String stripBrackets(String segment) {
        return segment.startsWith("[") && segment.endsWith("]") ? segment.substring(1, segment.length() - 1) : segment;
    }
}
