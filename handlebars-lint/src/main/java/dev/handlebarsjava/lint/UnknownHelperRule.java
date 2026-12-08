/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.lint;

import dev.handlebarsjava.ast.BlockParamNode;
import dev.handlebarsjava.ast.BranchNode;
import dev.handlebarsjava.ast.Expression;
import dev.handlebarsjava.ast.Node;
import dev.handlebarsjava.parser.TemplatePolicy;
import java.util.HashSet;
import java.util.Set;

/**
 * Calls to helpers that are not registered. Only calls that cannot be properties are checked:
 * helpers with arguments, blocks with arguments, and subexpressions. A bare {@code {{name}}} or
 * {@code {{#name}}} is a property or section and is never reported. Skipped when the configuration
 * has no helper list.
 */
final class UnknownHelperRule implements LintRule {
    private static final Set<String> ALWAYS_KNOWN = Set.of("fragment", "inline", "helperMissing", "blockHelperMissing");

    @Override
    public String id() {
        return "unknown-helper";
    }

    @Override
    public Severity defaultSeverity() {
        return Severity.ERROR;
    }

    @Override
    public void check(Context context, Reporter reporter) {
        var configured = context.config().knownHelpers();
        if (configured.isEmpty()) return;
        var known = new HashSet<>(configured.get());
        known.addAll(TemplatePolicy.BUILTIN_HELPERS);
        known.addAll(ALWAYS_KNOWN);
        var params = new HashSet<String>();
        context.document().nodes(BlockParamNode.class).forEach(param -> params.add(param.name()));

        context.document().nodes(Node.OutputNode.class).forEach(node -> {
            if (!node.call().bare()) check(node.call(), known, params, reporter);
        });
        context.document().nodes(Node.BlockNode.class).forEach(block -> {
            boolean section = block.kind() == Node.BlockKind.SECTION || block.kind() == Node.BlockKind.INVERTED;
            if (section && !block.raw() && !block.head().bare()) check(block.head(), known, params, reporter);
        });
        context.document().nodes(BranchNode.class).forEach(branch -> {
            if (branch.condition() != null && !branch.condition().bare()) {
                check(branch.condition(), known, params, reporter);
            }
        });
        context.document()
                .nodes(Expression.SubExpressionNode.class)
                .forEach(sub -> check(sub.call(), known, params, reporter));
    }

    private static void check(Expression.CallNode call, Set<String> known, Set<String> params, Reporter reporter) {
        if (!(call.target() instanceof Expression.PathNode path)) return;
        var name = path.path();
        boolean simple = path.segments().size() == 1 && !name.startsWith("@") && !name.startsWith("[");
        if (!simple || name.equals("this") || name.equals(".") || known.contains(name) || params.contains(name)) {
            return;
        }
        reporter.report(path.span(), "Unknown helper '" + name + "'");
    }
}
