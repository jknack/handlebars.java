/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.internal;

import dev.handlebarsjava.ast.BlockParamNode;
import dev.handlebarsjava.ast.BranchNode;
import dev.handlebarsjava.ast.Expression;
import dev.handlebarsjava.ast.HashPairNode;
import dev.handlebarsjava.ast.Node;
import dev.handlebarsjava.ast.SourceMap;
import dev.handlebarsjava.ast.SourceSpan;
import dev.handlebarsjava.ast.Tag;
import dev.handlebarsjava.ast.TemplateNode;
import dev.handlebarsjava.ast.WhitespaceControl;
import dev.handlebarsjava.parser.HandlebarsErrorReporter;
import dev.handlebarsjava.parser.TemplateOpCode.Symbol;
import java.util.ArrayList;
import java.util.List;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.tree.TerminalNode;
import org.jspecify.annotations.Nullable;

/** Builds the parser-independent source model from the parse tree, before any optimization. */
public final class DocumentBuilder {
    private final HandlebarsErrorReporter errors;
    private final String name;
    private final String source;
    private final CommonTokenStream tokens;
    private final SourceMap map;
    private final int @Nullable [] offsets;

    public DocumentBuilder(HandlebarsErrorReporter errors, String name, String source, CommonTokenStream tokens) {
        this.errors = errors;
        this.name = name;
        this.source = source;
        this.tokens = tokens;
        this.map = SourceMap.of(source);
        // ANTLR indexes code points; the model uses UTF-16 offsets
        if (source.codePointCount(0, source.length()) == source.length()) {
            this.offsets = null;
        } else {
            var table = new int[source.codePointCount(0, source.length()) + 1];
            int cp = 0;
            for (int i = 0; i < source.length(); cp++) {
                table[cp] = i;
                i += Character.charCount(source.codePointAt(i));
            }
            table[cp] = source.length();
            this.offsets = table;
        }
    }

    public TemplateNode build(HbsParser.TemplateContext ctx) {
        var nodes = new ArrayList<Node>();
        var directive = ctx.modelDirective();
        if (directive != null) {
            if (directive.ignored != null) {
                add(nodes, text(directive.ignored));
            }
            var start = directive.getStart();
            if (directive.ignored != null) {
                start = directive.START().getSymbol();
            }
            var end = directive.getStop();
            nodes.add(new Node.ModelDirectiveNode(
                    span(start, end), directive.type.getText().strip(), whitespace(start, end)));
        }
        body(ctx.body(), nodes);
        return new TemplateNode(name, source, nodes);
    }

    // --- offsets and spans ---

    private int offset(int codePointIndex) {
        return offsets == null ? codePointIndex : offsets[codePointIndex];
    }

    private SourceSpan span(Token start, Token stop) {
        return map.span(offset(start.getStartIndex()), offset(stop.getStopIndex() + 1));
    }

    private SourceSpan span(ParserRuleContext ctx) {
        var start = ctx.getStart();
        var stop = ctx.getStop();
        if (stop == null || stop.getStopIndex() < start.getStartIndex()) {
            int at = offset(start.getStartIndex());
            return map.span(at, at);
        }
        return span(start, stop);
    }

    private WhitespaceControl whitespace(Token start, Token end) {
        boolean left = start.getText().contains("~") || isControl(start.getTokenIndex() + 1);
        boolean right = end.getText().contains("~") || isControl(end.getTokenIndex() - 1);
        return new WhitespaceControl(left, right);
    }

    private boolean isControl(int index) {
        return index >= 0 && index < tokens.size() && tokens.get(index).getType() == HbsLexer.WS_CONTROL;
    }

    private Tag tag(Token start, Token end) {
        return new Tag(span(start, end), whitespace(start, end));
    }

    private static List<Token> direct(ParserRuleContext ctx, int type) {
        var found = new ArrayList<Token>();
        for (var child : ctx.children) {
            if (child instanceof TerminalNode terminal && terminal.getSymbol().getType() == type) {
                found.add(terminal.getSymbol());
            }
        }
        return found;
    }

    private static boolean has(ParserRuleContext ctx, int type) {
        return !direct(ctx, type).isEmpty();
    }

    // --- statements ---

    private void add(List<Node> nodes, Node node) {
        if (node instanceof Node.TextNode next
                && !nodes.isEmpty()
                && nodes.getLast() instanceof Node.TextNode last
                && last.span().endOffset() == next.span().startOffset()) {
            nodes.set(nodes.size() - 1, new Node.TextNode(last.span().cover(next.span()), last.text() + next.text()));
        } else {
            nodes.add(node);
        }
    }

    private Node.TextNode text(Token token) {
        return new Node.TextNode(span(token, token), token.getText());
    }

    private List<Node> body(HbsParser.@Nullable BodyContext ctx) {
        var nodes = new ArrayList<Node>();
        body(ctx, nodes);
        return nodes;
    }

    private void body(HbsParser.@Nullable BodyContext ctx, List<Node> nodes) {
        if (ctx == null) return;
        for (var statement : ctx.statement()) {
            add(nodes, statement(statement));
        }
    }

    private Node statement(HbsParser.StatementContext s) {
        if (s.text() != null) return text(s.text().TEXT().getSymbol());
        if (s.block() != null) return block(s.block());
        if (s.variable() != null) return variable(s.variable());
        if (s.partial() != null) return partial(s.partial());
        if (s.partialBlock() != null) return partialBlock(s.partialBlock());
        if (s.rawBlock() != null) return rawBlock(s.rawBlock());
        if (s.comment() != null) return comment(s.comment());
        if (s.setDelimiterTag() != null) return delimiters(s.setDelimiterTag());
        if (s.inheritBlock() != null) return inheritBlock(s.inheritBlock());
        return blockDefinition(s.blockDef());
    }

    private Node comment(HbsParser.CommentContext ctx) {
        var start = ctx.getStart();
        var stop = ctx.getStop();
        boolean block = start.getType() == HbsLexer.START_BLOCK_COMMENT;
        var content = ctx.COMMENT_CONTENT_BLOCK() != null
                ? ctx.COMMENT_CONTENT_BLOCK().getText()
                : ctx.COMMENT_CONTENT() != null ? ctx.COMMENT_CONTENT().getText() : "";
        return new Node.CommentNode(span(start, stop), content, block, whitespace(start, stop));
    }

    private Node delimiters(HbsParser.SetDelimiterTagContext ctx) {
        return new Node.DelimitersNode(
                span(ctx), ctx.DELIM_VAL(0).getText(), ctx.DELIM_VAL(1).getText());
    }

    private Node variable(HbsParser.VariableContext ctx) {
        var start = ctx.getStart();
        var stop = ctx.getStop();
        var call = sexpr(ctx.sexpr());
        var whitespace = whitespace(start, stop);
        if (ctx.STAR() != null) {
            return new Node.InlineDecoratorNode(span(ctx), call, whitespace);
        }
        var style = ctx.START_RAW() != null
                ? Node.EscapeStyle.TRIPLE
                : ctx.AMP() != null ? Node.EscapeStyle.AMPERSAND : Node.EscapeStyle.ESCAPED;
        return new Node.OutputNode(span(ctx), call, style, whitespace);
    }

    private Node block(HbsParser.BlockContext ctx) {
        checkMismatch(ctx.sexpr().pathId(), ctx.nameEnd);
        boolean decorator = ctx.STAR() != null;
        if (decorator && ctx.caret != null) {
            throw errors.createSourceException(
                    "Decorators cannot be used as inverted blocks",
                    symbol(ctx.STAR().getSymbol()));
        }
        var kind = decorator
                ? Node.BlockKind.DECORATOR
                : ctx.caret != null ? Node.BlockKind.INVERTED : Node.BlockKind.SECTION;
        var starts = direct(ctx, HbsLexer.START);
        var ends = direct(ctx, HbsLexer.END);

        var branches = new ArrayList<BranchNode>();
        var elseBlock = ctx.elseBlock();
        if (elseBlock != null) {
            for (var chain : elseBlock.elseStmtChain()) {
                var end = direct(chain, HbsLexer.END).getFirst();
                branches.add(new BranchNode(
                        span(chain),
                        tag(chain.getStart(), end),
                        has(chain, HbsLexer.CARET),
                        sexpr(chain.sexpr()),
                        blockParams(chain.blockParams()),
                        body(chain.unlessBody)));
            }
            var last = elseBlock.elseStmt();
            if (last != null) {
                var end = direct(last, HbsLexer.END).getFirst();
                branches.add(new BranchNode(
                        span(last),
                        tag(last.getStart(), end),
                        has(last, HbsLexer.CARET),
                        null,
                        List.of(),
                        body(last.unlessBody)));
            }
        }
        if (decorator && !branches.isEmpty()) {
            throw errors.createSourceException("Unexpected inverse block on decorator", symbol(elseBlock.getStart()));
        }
        return new Node.BlockNode(
                span(ctx),
                kind,
                false,
                sexpr(ctx.sexpr()),
                blockParams(ctx.blockParams()),
                tag(starts.get(0), ends.get(0)),
                body(ctx.thenBody),
                branches,
                tag(starts.get(1), ends.get(1)),
                pathId(ctx.nameEnd));
    }

    private Node rawBlock(HbsParser.RawBlockContext ctx) {
        checkMismatch(ctx.sexpr().pathId(), ctx.nameEnd);
        var starts = direct(ctx, HbsLexer.START_RAW_BLOCK);
        var ends = direct(ctx, HbsLexer.END_RAW_BLOCK);
        return new Node.BlockNode(
                span(ctx),
                ctx.STAR() != null ? Node.BlockKind.DECORATOR : Node.BlockKind.SECTION,
                true,
                sexpr(ctx.sexpr()),
                List.of(),
                tag(starts.get(0), ends.get(0)),
                body(ctx.thenBody),
                List.of(),
                tag(starts.get(1), ends.get(1)),
                pathId(ctx.nameEnd));
    }

    private Node blockDefinition(HbsParser.BlockDefContext ctx) {
        checkMismatch(ctx.name, ctx.nameEnd);
        var closeStart = direct(ctx, HbsLexer.START).getFirst();
        var ends = direct(ctx, HbsLexer.END);
        return new Node.BlockDefinitionNode(
                span(ctx),
                pathId(ctx.name),
                tag(ctx.getStart(), ends.get(0)),
                body(ctx.body()),
                tag(closeStart, ends.get(1)),
                pathId(ctx.nameEnd));
    }

    private Node partial(HbsParser.PartialContext ctx) {
        var target = pexpr(ctx.pexpr());
        return new Node.PartialNode(
                span(ctx),
                Node.PartialKind.INLINE,
                target.name(),
                target.context(),
                target.hash(),
                tag(ctx.getStart(), ctx.getStop()),
                List.of(),
                null);
    }

    private Node partialBlock(HbsParser.PartialBlockContext ctx) {
        var target = pexpr(ctx.pexpr());
        var starts = direct(ctx, HbsLexer.START);
        var ends = direct(ctx, HbsLexer.END);
        return new Node.PartialNode(
                span(ctx),
                Node.PartialKind.BLOCK,
                target.name(),
                target.context(),
                target.hash(),
                tag(starts.get(0), ends.get(0)),
                body(ctx.thenBody),
                tag(starts.get(1), ends.get(1)));
    }

    private Node inheritBlock(HbsParser.InheritBlockContext ctx) {
        var target = pexpr(ctx.pexpr());
        var closeStart = direct(ctx, HbsLexer.START).getFirst();
        var ends = direct(ctx, HbsLexer.END);
        var body = new ArrayList<Node>();
        for (var part : ctx.inheritBody()) {
            add(
                    body,
                    part.blockDef() != null
                            ? blockDefinition(part.blockDef())
                            : text(part.TEXT().getSymbol()));
        }
        return new Node.PartialNode(
                span(ctx),
                Node.PartialKind.INHERIT,
                target.name(),
                target.context(),
                target.hash(),
                tag(ctx.getStart(), ends.get(0)),
                body,
                tag(closeStart, ends.get(1)));
    }

    private record PartialTarget(Expression name, @Nullable Expression context, List<HashPairNode> hash) {}

    private PartialTarget pexpr(HbsParser.PexprContext ctx) {
        Expression name;
        HbsParser.ParamListContext context;
        List<HbsParser.HashContext> hash;
        switch (ctx) {
            case HbsParser.StaticPathContext sp -> {
                name = new Expression.PathNode(span(sp.path, sp.path), sp.path.getText());
                context = sp.optionalContext;
                hash = sp.hash();
            }
            case HbsParser.LiteralPathContext lp -> {
                name = literal(lp.path);
                context = lp.optionalContext;
                hash = lp.hash();
            }
            case HbsParser.DynamicPathContext dp -> {
                var call = sexpr(dp.sexpr());
                if (dp.LP() != null) {
                    name = new Expression.SubExpressionNode(
                            span(dp.LP().getSymbol(), dp.RP().getSymbol()), call);
                } else {
                    name = call;
                }
                context = dp.optionalContext;
                hash = dp.hash();
            }
            default -> throw new IllegalStateException("Unknown partial expression type");
        }
        Expression contextArg = null;
        if (!context.param().isEmpty()) {
            if (context.param().size() > 1) {
                throw errors.createSourceException(
                        String.format(
                                "Unsupported number of partial arguments(%s)",
                                context.param().size()),
                        symbol(context.param(1).getStart()));
            }
            contextArg = param(context.param(0));
        }
        return new PartialTarget(name, contextArg, hashes(hash));
    }

    // --- expressions ---

    private Expression.CallNode sexpr(HbsParser.SexprContext ctx) {
        var arguments = new ArrayList<Expression>();
        for (var param : ctx.param()) arguments.add(param(param));
        return new Expression.CallNode(span(ctx), pathId(ctx.pathId()), arguments, hashes(ctx.hash()));
    }

    private List<HashPairNode> hashes(List<HbsParser.HashContext> contexts) {
        var pairs = new ArrayList<HashPairNode>();
        for (var hash : contexts) {
            pairs.add(new HashPairNode(span(hash), hash.QID().getText(), param(hash.param())));
        }
        return pairs;
    }

    private Expression pathId(HbsParser.PathIdContext ctx) {
        if (ctx.getChildCount() == 1 && ctx.getStart().getType() != HbsLexer.QID) {
            return literal(ctx.getStart());
        }
        var span = span(ctx);
        return new Expression.PathNode(span, span.text(source));
    }

    private Expression param(HbsParser.ParamContext ctx) {
        return switch (ctx) {
            case HbsParser.RefParamContext ref -> new Expression.PathNode(span(ref), ref.getText());
            case HbsParser.SubParamExprContext sub -> new Expression.SubExpressionNode(span(sub), sexpr(sub.sexpr()));
            default -> literal(ctx.getStart());
        };
    }

    private Expression.Literal literal(Token token) {
        var span = span(token, token);
        var text = token.getText();
        return switch (token.getType()) {
            case HbsLexer.DOUBLE_STRING -> new Expression.StringLiteralNode(span, unescape(text), true);
            case HbsLexer.SINGLE_STRING -> new Expression.StringLiteralNode(span, unescape(text), false);
            case HbsLexer.BOOLEAN -> new Expression.BooleanLiteralNode(span, Boolean.parseBoolean(text));
            case HbsLexer.NUMBER -> new Expression.NumberLiteralNode(span, text);
            default -> throw new IllegalArgumentException("Not a literal token: " + text);
        };
    }

    private static String unescape(String quoted) {
        var text = quoted.substring(1, quoted.length() - 1);
        var decoded = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\' && i + 1 < text.length()) {
                char next = text.charAt(++i);
                switch (next) {
                    case 'n' -> decoded.append('\n');
                    case 'r' -> decoded.append('\r');
                    case 't' -> decoded.append('\t');
                    case '\\', '\'', '"' -> decoded.append(next);
                    default -> decoded.append('\\').append(next);
                }
            } else {
                decoded.append(c);
            }
        }
        return decoded.toString();
    }

    private List<BlockParamNode> blockParams(HbsParser.@Nullable BlockParamsContext ctx) {
        var params = new ArrayList<BlockParamNode>();
        if (ctx != null) {
            for (var qid : ctx.QID()) {
                params.add(new BlockParamNode(span(qid.getSymbol(), qid.getSymbol()), qid.getText()));
            }
        }
        return params;
    }

    private void checkMismatch(ParserRuleContext start, ParserRuleContext end) {
        if (!start.getText().equals(end.getText())) {
            throw errors.createSourceException(
                    String.format(
                            "Mismatched block tags: opened with '%s' but closed with '%s'",
                            start.getText(), end.getText()),
                    symbol(end.getStart()));
        }
    }

    private static Symbol symbol(Token token) {
        return new Symbol(token.getText(), token.getLine(), token.getCharPositionInLine());
    }
}
