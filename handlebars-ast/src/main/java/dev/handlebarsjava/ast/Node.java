/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.ast;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Statements of a template, in exact source order. */
public sealed interface Node extends SyntaxNode {

    /** Output escaping style for mustache interpolations. */
    enum EscapeStyle {
        /** {@code {{x}}} */
        ESCAPED,
        /** {@code {{{x}}}} */
        TRIPLE,
        /** {@code {{&x}}} */
        AMPERSAND
    }

    /** Syntactic kind of a Handlebars block statement. */
    enum BlockKind {
        /** {@code {{#x}}} */
        SECTION,
        /** {@code {{^x}}} */
        INVERTED,
        /** {@code {{#*x}}} */
        DECORATOR
    }

    /** Syntactic kind of a partial invocation or inheritance statement. */
    enum PartialKind {
        /** {@code {{> p}}} */
        INLINE,
        /** {@code {{#> p}}...{{/p}}} */
        BLOCK,
        /** {@code {{< p}}...{{/p}}} */
        INHERIT
    }

    /**
     * Literal text. {@code text} is the decoded value (escapes applied); the span is the raw source.
     *
     * @param span source span of the raw literal text
     * @param text decoded literal text
     */
    record TextNode(SourceSpan span, String text) implements Node {
        @Override
        public String toString() {
            return AstRenderer.render(this);
        }

        @Override
        public List<SyntaxNode> children() {
            return List.of();
        }
    }

    /**
     * Comment tag ({@code {{! ...}}} or {@code {{!-- ... --}}}); {@code content} excludes delimiters and {@code ~}.
     *
     * @param span source span covering the comment tag
     * @param content comment text excluding delimiters and whitespace-control markers
     * @param block {@code true} for block comments ({@code {{!-- ... --}}}), {@code false} for short comments
     * @param whitespace whitespace control markers on the comment tag
     */
    record CommentNode(SourceSpan span, String content, boolean block, WhitespaceControl whitespace) implements Node {
        @Override
        public String toString() {
            return AstRenderer.render(this);
        }

        @Override
        public List<SyntaxNode> children() {
            return List.of();
        }
    }

    /**
     * Delimiter change directive ({@code {{=<% %>=}}}).
     *
     * @param span source span covering the delimiter tag
     * @param start new opening delimiter
     * @param end new closing delimiter
     */
    record DelimitersNode(SourceSpan span, String start, String end) implements Node {
        @Override
        public String toString() {
            return AstRenderer.render(this);
        }

        @Override
        public List<SyntaxNode> children() {
            return List.of();
        }
    }

    /**
     * Static type hint directive ({@code {{@model type}}}).
     *
     * @param span source span covering the directive tag
     * @param type declared Java model type name
     * @param whitespace whitespace control markers on the directive tag
     */
    record ModelDirectiveNode(SourceSpan span, String type, WhitespaceControl whitespace) implements Node {
        @Override
        public String toString() {
            return AstRenderer.render(this);
        }

        @Override
        public List<SyntaxNode> children() {
            return List.of();
        }
    }

    /**
     * Mustache output tag ({@code {{x}}}, {@code {{{x}}}}, {@code {{&x}}} or {@code {{helper a b=c}}}).
     *
     * @param span source span covering the output tag
     * @param call expression or helper call to evaluate
     * @param style escaping style
     * @param whitespace whitespace control markers on the tag
     */
    record OutputNode(SourceSpan span, Expression.CallNode call, EscapeStyle style, WhitespaceControl whitespace)
            implements Node {
        @Override
        public String toString() {
            return AstRenderer.render(this);
        }

        /**
         * Returns whether output from this tag is escaped according to the active escaping strategy.
         *
         * @return {@code true} when {@link #style()} is {@link EscapeStyle#ESCAPED}
         */
        public boolean escaped() {
            return style == EscapeStyle.ESCAPED;
        }

        @Override
        public List<SyntaxNode> children() {
            return List.of(call);
        }
    }

    /**
     * Inline decorator ({@code {{* name args}}}).
     *
     * @param span source span covering the decorator tag
     * @param call decorator invocation expression
     * @param whitespace whitespace control markers on the tag
     */
    record InlineDecoratorNode(SourceSpan span, Expression.CallNode call, WhitespaceControl whitespace)
            implements Node {
        @Override
        public String toString() {
            return AstRenderer.render(this);
        }

        @Override
        public List<SyntaxNode> children() {
            return List.of(call);
        }
    }

    /**
     * Block statement with optional else/inverse branches.
     *
     * @param span source span from the opening tag through the closing tag
     * @param kind section, inverted, or decorator block kind
     * @param raw {@code true} for raw blocks {@code {{{{x}}}} ... {{{{/x}}}}}; the body is a single text node
     * @param head opening helper/path call expression
     * @param blockParams block parameters declared via {@code as |...|}
     * @param openTag opening block tag metadata
     * @param body statements inside the primary block body
     * @param branches {@code else} / inverse branches attached to this block
     * @param closeTag closing block tag metadata
     * @param closeName name written in the closing tag
     */
    record BlockNode(
            SourceSpan span,
            BlockKind kind,
            boolean raw,
            Expression.CallNode head,
            List<BlockParamNode> blockParams,
            Tag openTag,
            List<Node> body,
            List<BranchNode> branches,
            Tag closeTag,
            Expression closeName)
            implements Node {
        @Override
        public String toString() {
            return AstRenderer.render(this);
        }

        /** Normalizes block parameters, body statements, and branches to unmodifiable copies. */
        public BlockNode {
            blockParams = List.copyOf(blockParams);
            body = List.copyOf(body);
            branches = List.copyOf(branches);
        }

        @Override
        public List<SyntaxNode> children() {
            var all = new ArrayList<SyntaxNode>();
            all.add(head);
            all.addAll(blockParams);
            all.addAll(body);
            all.addAll(branches);
            all.add(closeName);
            return List.copyOf(all);
        }
    }

    /**
     * Partial invocation, partial block or inheritance block.
     *
     * @param span source span covering the partial call (and body/closing tag for block partials)
     * @param kind inline, block, or inheritance partial kind
     * @param name {@link Expression.PathNode} or literal for static names; {@link Expression.SubExpressionNode} or
     *     {@link Expression.CallNode} (when written with {@code *}) for dynamic names
     * @param context optional context argument
     * @param hash named hash parameter pairs
     * @param openTag opening partial tag metadata
     * @param body fallback or override body statements
     * @param closeTag closing tag metadata, or {@code null} for {@link PartialKind#INLINE}
     */
    record PartialNode(
            SourceSpan span,
            PartialKind kind,
            Expression name,
            @Nullable Expression context,
            List<HashPairNode> hash,
            Tag openTag,
            List<Node> body,
            @Nullable Tag closeTag)
            implements Node {
        @Override
        public String toString() {
            return AstRenderer.render(this);
        }

        /** Normalizes hash pairs and body statements to unmodifiable copies. */
        public PartialNode {
            hash = List.copyOf(hash);
            body = List.copyOf(body);
        }

        /**
         * Returns whether the partial target name is dynamically computed at render time.
         *
         * @return {@code true} if {@link #name()} is neither a {@link Expression.PathNode} nor a
         *     {@link Expression.Literal}
         */
        public boolean dynamic() {
            return !(name instanceof Expression.PathNode) && !(name instanceof Expression.Literal);
        }

        @Override
        public List<SyntaxNode> children() {
            var all = new ArrayList<SyntaxNode>();
            all.add(name);
            if (context != null) all.add(context);
            all.addAll(hash);
            all.addAll(body);
            return List.copyOf(all);
        }
    }

    /**
     * Named template inheritance block definition ({@code {{$name}} default {{/name}}}).
     *
     * @param span source span from the opening tag through the closing tag
     * @param name block identifier expression
     * @param openTag opening tag metadata
     * @param body default block body statements
     * @param closeTag closing tag metadata
     * @param closeName name written in the closing tag
     */
    record BlockDefinitionNode(
            SourceSpan span, Expression name, Tag openTag, List<Node> body, Tag closeTag, Expression closeName)
            implements Node {
        @Override
        public String toString() {
            return AstRenderer.render(this);
        }

        /** Normalizes body statements to an unmodifiable copy. */
        public BlockDefinitionNode {
            body = List.copyOf(body);
        }

        @Override
        public List<SyntaxNode> children() {
            var all = new ArrayList<SyntaxNode>();
            all.add(name);
            all.addAll(body);
            all.add(closeName);
            return List.copyOf(all);
        }
    }
}
