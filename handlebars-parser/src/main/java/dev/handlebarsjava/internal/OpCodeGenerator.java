/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.internal;

import dev.handlebarsjava.ast.BranchNode;
import dev.handlebarsjava.ast.Expression;
import dev.handlebarsjava.ast.HashPairNode;
import dev.handlebarsjava.ast.Node;
import dev.handlebarsjava.ast.SourceSpan;
import dev.handlebarsjava.ast.TemplateNode;
import dev.handlebarsjava.parser.HandlebarsErrorReporter;
import dev.handlebarsjava.parser.PathExpression;
import dev.handlebarsjava.parser.TemplateOpCode;
import dev.handlebarsjava.parser.TemplateOpCode.Symbol;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;

/** Lowers the parser-independent source model to the executable instruction representation. */
public final class OpCodeGenerator {
    private final HandlebarsErrorReporter errors;
    private final TemplateNode ast;
    private final String source;
    private final int[] lineStarts;
    private final int[] lowSurrogates;
    private final Map<String, TemplateOpCode.Arg.SubExpression> dynamicNames = new LinkedHashMap<>();
    private final List<TemplateOpCode.Tag> delimiterChanges = new ArrayList<>();
    private String currentStartDelim;
    private String currentEndDelim;
    private @Nullable String declaredModelType;

    public OpCodeGenerator(
            HandlebarsErrorReporter errors, TemplateNode ast, String startDelimiter, String endDelimiter) {
        this.errors = errors;
        this.ast = ast;
        this.source = ast.source();
        this.lineStarts = IntStream.rangeClosed(0, source.length())
                .filter(this::startsLine)
                .toArray();
        this.lowSurrogates = IntStream.range(1, source.length())
                .filter(this::endsSurrogatePair)
                .toArray();
        this.currentStartDelim = startDelimiter;
        this.currentEndDelim = endDelimiter;
    }

    private void locateModelType(Node.ModelDirectiveNode model) {
        var span = model.span();
        var offset = span.startOffset() + Math.max(0, span.text(source).indexOf(model.type()));
        int line = 1;
        int lineStart = 0;
        for (int i = 0; i < offset; i++) {
            var ch = source.charAt(i);
            if (ch == '\n' || (ch == '\r' && (i + 1 >= source.length() || source.charAt(i + 1) != '\n'))) {
                line++;
                lineStart = i + 1;
            }
        }
        errors.modelTypeAt(line, offset - lineStart);
    }

    public String getDeclaredModelType() {
        return declaredModelType;
    }

    /** Locations of {@code {{=<% %>=}}} tags, which are dropped from the generated instructions. */
    public List<TemplateOpCode.Tag> getDelimiterChanges() {
        return List.copyOf(delimiterChanges);
    }

    public Map<String, TemplateOpCode.Arg.SubExpression> getDynamicNames() {
        return Map.copyOf(dynamicNames);
    }

    public List<TemplateOpCode> generate() {
        int directive = -1;
        for (int i = 0; i < ast.nodes().size(); i++) {
            if (ast.nodes().get(i) instanceof Node.ModelDirectiveNode model) {
                directive = i;
                declaredModelType = model.type();
                locateModelType(model);
                break;
            }
        }

        var instructions = new ArrayList<TemplateOpCode>();
        int start = directive < 0 ? 0 : directive + 1;
        for (int i = start; i < ast.nodes().size(); i++) {
            instructions.addAll(lower(ast.nodes().get(i)));
        }
        if (directive >= 0
                && !instructions.isEmpty()
                && instructions.getFirst() instanceof TemplateOpCode.WriteText text) {
            var content = text.content();
            if (content.startsWith("\r\n")) content = content.substring(2);
            else if (content.startsWith("\n")) content = content.substring(1);
            if (content.isEmpty()) instructions.removeFirst();
            else instructions.set(0, new TemplateOpCode.WriteText(content));
        }
        return instructions;
    }

    private List<TemplateOpCode> lower(Node node) {
        return switch (node) {
            case Node.TextNode text -> List.of(new TemplateOpCode.WriteText(text.text()));
            case Node.CommentNode comment ->
                List.of(new TemplateOpCode.Comment(
                        text(comment.span()),
                        comment.whitespace().left(),
                        comment.whitespace().right()));
            case Node.DelimitersNode delimiters -> {
                currentStartDelim = delimiters.start();
                currentEndDelim = delimiters.end();
                delimiterChanges.add(tag(delimiters.span(), delimiters.span()));
                yield List.of(new TemplateOpCode.SetDelimiter());
            }
            case Node.ModelDirectiveNode ignored -> List.of();
            case Node.OutputNode output -> output(output);
            case Node.InlineDecoratorNode decorator ->
                List.of(new TemplateOpCode.InvokeDecorator(
                        call(decorator.call()),
                        decorator.whitespace().left(),
                        decorator.whitespace().right(),
                        tag(decorator.span(), decorator.span())));
            case Node.BlockNode block -> block(block);
            case Node.PartialNode partial -> partial(partial);
            case Node.BlockDefinitionNode definition -> blockDefinition(definition);
        };
    }

    private List<TemplateOpCode> output(Node.OutputNode output) {
        String path = toPath(output.call().target());
        boolean escaped = output.style() == Node.EscapeStyle.ESCAPED;
        boolean stripLeft = output.whitespace().left();
        boolean stripRight = output.whitespace().right();
        var tag = tag(output.span(), output.span());
        if (!output.call().bare()) {
            return List.of(new TemplateOpCode.InvokeHelper(call(output.call()), escaped, stripLeft, stripRight, tag));
        }
        return List.of(new TemplateOpCode.ResolvePath(path, escaped, stripLeft, stripRight, tag));
    }

    private List<TemplateOpCode> block(Node.BlockNode block) {
        String startDelimiter = currentStartDelim;
        String endDelimiter = currentEndDelim;
        var head = call(block.head());
        if (block.raw()) return rawBlock(block, head, startDelimiter, endDelimiter);

        var blockParams = block.blockParams().stream().map(p -> p.name()).toList();
        boolean openLeft = block.openTag().whitespace().left();
        boolean openRight = block.openTag().whitespace().right();
        boolean closeLeft = block.closeTag().whitespace().left();
        boolean closeRight = block.closeTag().whitespace().right();

        if (block.kind() == Node.BlockKind.DECORATOR) {
            var body = lower(block.body());
            return List.of(new TemplateOpCode.DecoratorBlock(
                    head,
                    blockParams,
                    openLeft,
                    openRight,
                    closeLeft,
                    closeRight,
                    body,
                    rawBody(block.openTag().span().endOffset(), blockEnd(block)),
                    tag(block.span(), block.openTag().span()),
                    text(block.closeTag().span())));
        }

        List<TemplateOpCode> falsy = new ArrayList<>();
        String rawInverseBody = "";
        boolean elseLeft = false;
        boolean elseRight = false;
        if (!block.branches().isEmpty()) {
            var first = block.branches().getFirst();
            elseLeft = first.tag().whitespace().left();
            elseRight = first.tag().whitespace().right();

            var last = block.branches().getLast();
            if (last.condition() == null) {
                falsy = lower(last.body());
                rawInverseBody = branchBody(last, block.closeTag().span().startOffset());
            }

            for (int i = block.branches().size() - 1; i >= 0; i--) {
                var branch = block.branches().get(i);
                if (branch.condition() == null) continue;

                var truthy = lower(branch.body());
                int branchEnd = i + 1 < block.branches().size()
                        ? block.branches().get(i + 1).tag().span().startOffset()
                        : block.closeTag().span().startOffset();
                String rawTruthy = branchBody(branch, branchEnd);
                var next = i + 1 < block.branches().size()
                        ? block.branches().get(i + 1).tag().whitespace()
                        : null;
                var nested = new TemplateOpCode.BranchBlock(
                        call(branch.condition()),
                        branch.blockParams().stream().map(p -> p.name()).toList(),
                        branch.tag().whitespace().left(),
                        branch.tag().whitespace().right(),
                        next != null && next.left(),
                        next != null && next.right(),
                        closeLeft,
                        closeRight,
                        truthy,
                        falsy,
                        rawTruthy,
                        rawInverseBody,
                        currentStartDelim,
                        currentEndDelim,
                        tag(block.span(), branch.tag().span()),
                        "",
                        false);
                falsy = List.of(nested);
                rawInverseBody = text(branch.span());
            }
        }

        List<TemplateOpCode> truthy = lower(block.body());
        String rawTruthy = rawBody(block.openTag().span().endOffset(), firstBranchOrClose(block));
        boolean inverted = block.kind() == Node.BlockKind.INVERTED;
        if (inverted) {
            var previousTruthy = truthy;
            truthy = falsy;
            falsy = previousTruthy;
            var previousRaw = rawTruthy;
            rawTruthy = rawInverseBody;
            rawInverseBody = previousRaw;
        }

        return List.of(new TemplateOpCode.BranchBlock(
                head,
                blockParams,
                openLeft,
                openRight,
                elseLeft,
                elseRight,
                closeLeft,
                closeRight,
                truthy,
                falsy,
                rawTruthy,
                rawInverseBody,
                startDelimiter,
                endDelimiter,
                tag(block.span(), block.openTag().span()),
                text(block.closeTag().span()),
                inverted));
    }

    private List<TemplateOpCode> rawBlock(
            Node.BlockNode block, TemplateOpCode.Call head, String startDelimiter, String endDelimiter) {
        var body = new StringBuilder();
        for (var node : block.body()) {
            if (node instanceof Node.TextNode text) body.append(text.text());
        }
        var instructions = List.<TemplateOpCode>of(new TemplateOpCode.WriteText(body.toString()));
        String rawBody = rawBody(block.openTag().span().endOffset(), blockEnd(block));
        if (block.kind() == Node.BlockKind.DECORATOR) {
            return List.of(new TemplateOpCode.DecoratorBlock(
                    head,
                    List.of(),
                    false,
                    false,
                    false,
                    false,
                    instructions,
                    rawBody,
                    tag(block.span(), block.openTag().span()),
                    text(block.closeTag().span())));
        }
        return List.of(new TemplateOpCode.BranchBlock(
                head,
                List.of(),
                false,
                false,
                false,
                false,
                false,
                false,
                instructions,
                List.of(),
                rawBody,
                "",
                startDelimiter,
                endDelimiter,
                tag(block.span(), block.openTag().span()),
                text(block.closeTag().span()),
                false));
    }

    private List<TemplateOpCode> partial(Node.PartialNode partial) {
        var target = partialTarget(partial.name());
        var context = partial.context() == null ? null : argument(partial.context());
        var hash = hashes(partial.hash());
        if (partial.kind() == Node.PartialKind.INLINE) {
            return List.of(new TemplateOpCode.InvokePartial(
                    target.name(),
                    target.dynamic(),
                    context,
                    hash,
                    partial.openTag().whitespace().left(),
                    partial.openTag().whitespace().right(),
                    null,
                    tag(partial.span(), partial.span())));
        }
        var body = lower(partial.body());
        if (partial.kind() == Node.PartialKind.BLOCK) {
            return List.of(new TemplateOpCode.InvokePartialBlock(
                    target.name(),
                    target.dynamic(),
                    context,
                    hash,
                    partial.openTag().whitespace().left(),
                    partial.openTag().whitespace().right(),
                    partial.closeTag().whitespace().left(),
                    partial.closeTag().whitespace().right(),
                    body,
                    tag(partial.span(), partial.openTag().span()),
                    text(partial.closeTag().span())));
        }
        return List.of(new TemplateOpCode.InheritPartial(
                target.name(),
                target.dynamic(),
                context,
                hash,
                body,
                null,
                tag(partial.span(), partial.openTag().span()),
                text(partial.closeTag().span())));
    }

    private List<TemplateOpCode> blockDefinition(Node.BlockDefinitionNode definition) {
        String name = text(definition.name().span());
        if (name.startsWith("$")) name = name.substring(1);
        var body = lower(definition.body());
        return List.of(new TemplateOpCode.DefineBlock(
                name,
                body,
                null,
                tag(definition.span(), definition.openTag().span()),
                text(definition.closeTag().span())));
    }

    private List<TemplateOpCode> lower(List<Node> nodes) {
        var instructions = new ArrayList<TemplateOpCode>();
        for (var node : nodes) instructions.addAll(lower(node));
        return instructions;
    }

    private TemplateOpCode.Call call(Expression.CallNode call) {
        var args = new ArrayList<TemplateOpCode.Arg>();
        for (var argument : call.arguments()) args.add(argument(argument));
        return new TemplateOpCode.Call(toPath(call.target()), args, hashes(call.hash()));
    }

    private Map<String, TemplateOpCode.Arg> hashes(List<HashPairNode> pairs) {
        var hash = new LinkedHashMap<String, TemplateOpCode.Arg>();
        for (var pair : pairs) hash.put(pair.name(), argument(pair.value()));
        return hash;
    }

    private TemplateOpCode.Arg callArgument(Expression.CallNode call) {
        return new TemplateOpCode.Arg.SubExpression(call(call), symbol(call.target()));
    }

    private TemplateOpCode.Arg argument(Expression expression) {
        return switch (expression) {
            case Expression.PathNode path -> new TemplateOpCode.Arg.Path(toPath(path), symbol(path));
            case Expression.Literal literal -> literal(literal);
            case Expression.SubExpressionNode sub -> callArgument(sub.call());
            case Expression.CallNode call -> callArgument(call);
        };
    }

    private TemplateOpCode.Arg.Literal literal(Expression.Literal literal) {
        Object value = switch (literal) {
            case Expression.StringLiteralNode string -> string.value();
            case Expression.BooleanLiteralNode bool -> bool.value();
            case Expression.NumberLiteralNode number -> number.value();
        };
        return new TemplateOpCode.Arg.Literal(value, symbol(literal.span()));
    }

    private record PartialTarget(String name, boolean dynamic) {}

    private PartialTarget partialTarget(Expression expression) {
        return switch (expression) {
            case Expression.PathNode path -> new PartialTarget(PathExpression.stripBrackets(path.path()), false);
            case Expression.Literal literal ->
                new PartialTarget(literal(literal).textValue(), false);
            case Expression.SubExpressionNode sub -> dynamicTarget(sub.call());
            case Expression.CallNode call -> dynamicTarget(call);
        };
    }

    private PartialTarget dynamicTarget(Expression.CallNode call) {
        String name = text(call.span());
        dynamicNames.putIfAbsent(name, (TemplateOpCode.Arg.SubExpression) callArgument(call));
        return new PartialTarget(name, true);
    }

    private String toPath(Expression expression) {
        if (expression instanceof Expression.StringLiteralNode string) {
            String raw = text(string.span());
            return raw.substring(1, raw.length() - 1);
        }
        if (expression instanceof Expression.Literal literal)
            return literal(literal).textValue();
        var path = (Expression.PathNode) expression;
        String rawPath = path.path();
        boolean validate = PathExpression.segments(rawPath).stream()
                .noneMatch(segment -> segment.startsWith("[") && segment.endsWith("]") && !segment.equals("[this]"));
        if (validate) {
            var thisReference = offending(rawPath, ".this.", "/this/");
            if (thisReference != null) {
                throw invalidPath(
                        String.format(
                                "Invalid path '%s': The 'this' keyword is only allowed at the beginning/end of a path.",
                                rawPath),
                        path.span(),
                        thisReference);
            }
            var parentReference = offending(rawPath, "/../");
            if (!rawPath.startsWith("../") && !rawPath.startsWith("@../") && parentReference != null) {
                throw invalidPath(
                        String.format("Invalid path '%s': The '/../' expression is not allowed here.", rawPath),
                        path.span(),
                        parentReference);
            }
            for (int i = 0; i < rawPath.length(); i++) {
                if (rawPath.charAt(i) == '"') {
                    var quote = new OffendingPath("\"", i - 1, false);
                    throw invalidPath(
                            String.format("Invalid path '%s': '%s' is not a valid identifier.", rawPath, '"'),
                            path.span(),
                            quote);
                }
            }
        }
        return rawPath;
    }

    private record OffendingPath(String token, int offset, boolean segment) {
        OffendingPath(String token, int offset) {
            this(token, offset, true);
        }

        String symbolText() {
            return segment ? token.substring(1, token.length() - 1) : token;
        }
    }

    private static @Nullable OffendingPath offending(String value, String... tokens) {
        for (String token : tokens) {
            int index = value.indexOf(token);
            if (index >= 0) return new OffendingPath(token, index);
        }
        return null;
    }

    private RuntimeException invalidPath(String message, SourceSpan span, OffendingPath path) {
        int offset = Math.max(0, path.offset() + 1);
        var location = tokenLocation(span.startOffset() + offset);
        return errors.createSourceException(message, new Symbol(path.symbolText(), location.line(), location.column()));
    }

    private record Location(int line, int column) {}

    private Location sourceLocation(int offset) {
        int end = Math.min(offset, source.length());
        // an offset inside "\r\n" or a surrogate pair counts the whole of it
        if (end > 0
                && end < source.length()
                && (endsSurrogatePair(end) || (source.charAt(end - 1) == '\r' && source.charAt(end) == '\n'))) {
            end++;
        }
        int line = Arrays.binarySearch(lineStarts, end);
        if (line < 0) line = -line - 2;
        int start = lineStarts[line];
        // columns count code points, so a surrogate pair is one column
        int column = end - start - (countBelow(lowSurrogates, end) - countBelow(lowSurrogates, start));
        return new Location(line + 1, column);
    }

    private boolean startsLine(int offset) {
        if (offset == 0) return true;
        char previous = source.charAt(offset - 1);
        return previous == '\n' || (previous == '\r' && (offset == source.length() || source.charAt(offset) != '\n'));
    }

    private boolean endsSurrogatePair(int offset) {
        return Character.isSurrogatePair(source.charAt(offset - 1), source.charAt(offset));
    }

    private static int countBelow(int[] sorted, int value) {
        int index = Arrays.binarySearch(sorted, value);
        return index < 0 ? -index - 1 : index;
    }

    private Symbol symbol(SourceSpan span) {
        var location = tokenLocation(span.startOffset());
        return new Symbol(text(span), location.line(), location.column());
    }

    private Symbol symbol(Expression expression) {
        String spelling = text(expression.span());
        if (expression instanceof Expression.PathNode) {
            boolean bracket = false;
            for (int i = 0; i < spelling.length(); i++) {
                char character = spelling.charAt(i);
                if (character == '[') bracket = true;
                else if (character == ']') bracket = false;
                else if (character == '*' && !bracket) {
                    spelling = spelling.substring(0, i);
                    break;
                }
            }
        }
        var location = tokenLocation(expression.span().startOffset());
        return new Symbol(spelling, location.line(), location.column());
    }

    private Location tokenLocation(int offset) {
        var location = sourceLocation(offset);
        int previousEnd = source.lastIndexOf(currentEndDelim, offset);
        int start = source.indexOf(currentStartDelim, previousEnd < 0 ? 0 : previousEnd + currentEndDelim.length());
        if (start < 0 || start >= offset || sourceLocation(start).line() != location.line()) return location;
        int consumed = currentStartDelim.length() - 1;
        if (source.startsWith(currentStartDelim + currentStartDelim, start)) {
            consumed = currentStartDelim.length() * 2 - 1;
        } else if (source.startsWith(currentStartDelim + "{", start)) {
            consumed = currentStartDelim.length();
        }
        return new Location(location.line(), Math.max(0, location.column() - consumed));
    }

    private TemplateOpCode.Tag tag(SourceSpan owner, SourceSpan tag) {
        var location = sourceLocation(owner.startOffset());
        return new TemplateOpCode.Tag(text(tag), location.line(), location.column() + 1);
    }

    private String text(SourceSpan span) {
        return span.text(source);
    }

    private int firstBranchOrClose(Node.BlockNode block) {
        return block.branches().isEmpty()
                ? block.closeTag().span().startOffset()
                : block.branches().getFirst().tag().span().startOffset();
    }

    private int blockEnd(Node.BlockNode block) {
        return block.closeTag().span().startOffset();
    }

    private String rawBody(int start, int end) {
        return source.substring(start, end);
    }

    private String branchBody(BranchNode branch, int end) {
        return rawBody(branch.tag().span().endOffset(), end);
    }
}
