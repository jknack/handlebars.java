/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.ast;

import java.util.List;

/** Renders syntax nodes as a tree with box-drawing characters; backs every {@code toString()} in the model. */
final class AstRenderer {
    private static final int MAX_TEXT = 40;

    private AstRenderer() {}

    static String render(SyntaxNode node) {
        var out = new StringBuilder();
        out.append(label(node));
        children(out, node.children(), "");
        return out.toString();
    }

    static String render(TemplateNode document) {
        var out = new StringBuilder("TemplateNode ").append(quote(document.templateName()));
        children(out, List.copyOf(document.nodes()), "");
        return out.toString();
    }

    private static void children(StringBuilder out, List<? extends SyntaxNode> children, String prefix) {
        for (int i = 0; i < children.size(); i++) {
            boolean last = i == children.size() - 1;
            var child = children.get(i);
            out.append('\n').append(prefix).append(last ? "└─ " : "├─ ").append(label(child));
            children(out, child.children(), prefix + (last ? "   " : "│  "));
        }
    }

    private static String label(SyntaxNode node) {
        var details = switch (node) {
            case Node.TextNode n -> quote(n.text());
            case Node.CommentNode n -> (n.block() ? "block " : "") + quote(n.content()) + ws(n.whitespace());
            case Node.DelimitersNode n -> n.start() + " " + n.end();
            case Node.ModelDirectiveNode n -> n.type() + ws(n.whitespace());
            case Node.OutputNode n -> n.style() + ws(n.whitespace());
            case Node.InlineDecoratorNode n -> ws(n.whitespace());
            case Node.BlockNode n ->
                n.kind()
                        + (n.raw() ? " raw" : "")
                        + " close="
                        + closeName(n.closeName())
                        + ws(n.openTag().whitespace());
            case Node.PartialNode n -> n.kind() + (n.dynamic() ? " dynamic" : "");
            case Node.BlockDefinitionNode n -> "";
            case BranchNode n -> (n.caret() ? "^" : "else") + ws(n.tag().whitespace());
            case HashPairNode n -> n.name() + "=";
            case BlockParamNode n -> n.name();
            case Expression.PathNode n -> n.path();
            case Expression.StringLiteralNode n -> quote(n.value());
            case Expression.NumberLiteralNode n -> n.text();
            case Expression.BooleanLiteralNode n -> String.valueOf(n.value());
            case Expression.CallNode n -> "";
            case Expression.SubExpressionNode n -> "";
        };
        var name = node instanceof BranchNode ? "BranchNode" : node.getClass().getSimpleName();
        return name + (details.isEmpty() ? "" : " " + details) + " " + span(node.span());
    }

    private static String closeName(Expression expression) {
        return expression instanceof Expression.PathNode path
                ? path.path()
                : expression.getClass().getSimpleName();
    }

    private static String ws(WhitespaceControl control) {
        if (control.left() && control.right()) return " ~both~";
        if (control.left()) return " ~left";
        if (control.right()) return " right~";
        return "";
    }

    private static String span(SourceSpan s) {
        return "[" + s.startLine() + ":" + s.startColumn() + "-" + s.endLine() + ":" + s.endColumn() + "]";
    }

    private static String quote(String text) {
        var out = new StringBuilder("\"");
        int count = 0;
        for (int i = 0; i < text.length() && count < MAX_TEXT; i++, count++) {
            char c = text.charAt(i);
            switch (c) {
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                default -> out.append(c);
            }
        }
        if (text.length() > MAX_TEXT) out.append('…');
        return out.append('"').toString();
    }
}
