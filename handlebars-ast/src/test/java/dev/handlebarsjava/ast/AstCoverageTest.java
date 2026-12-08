/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.ast;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigInteger;
import java.util.List;
import org.junit.jupiter.api.Test;

class AstCoverageTest {
    private static final SourceSpan S = SourceMap.of("x").span(0, 1);
    private static final Tag TAG = new Tag(S, WhitespaceControl.NONE);

    private static Expression.PathNode path(String value) {
        return new Expression.PathNode(S, value);
    }

    private static Expression.CallNode call(String name, Expression... args) {
        return new Expression.CallNode(S, path(name), List.of(args), List.of());
    }

    @Test
    void whitespaceLabels() {
        assertThat(new Node.CommentNode(S, "c", false, new WhitespaceControl(true, true)).toString())
                .contains("~both~");
        assertThat(new Node.CommentNode(S, "c", true, new WhitespaceControl(true, false)).toString())
                .contains("block \"c\" ~left");
        assertThat(new Node.CommentNode(S, "c", false, new WhitespaceControl(false, true)).toString())
                .contains("right~");
        assertThat(new Node.ModelDirectiveNode(S, "model", WhitespaceControl.NONE).toString())
                .startsWith("ModelDirectiveNode model [");
        assertThat(new Node.DelimitersNode(S, "<%", "%>").toString()).contains("<% %>");
        assertThat(new Node.InlineDecoratorNode(S, call("d"), new WhitespaceControl(true, false)).toString())
                .contains("~left")
                .contains("PathNode d");
    }

    @Test
    void quotesAndTruncatesText() {
        var text = new Node.TextNode(S, "a\r\n\t\"\\" + "x".repeat(60));
        assertThat(text.toString())
                .startsWith("TextNode \"a\\r\\n\\t\\\"\\\\xxx")
                .contains("…");
    }

    @Test
    void rendersBlocksBranchesPartialsAndDefinitions() {
        var sub = new Expression.SubExpressionNode(S, call("inner", new Expression.BooleanLiteralNode(S, true)));
        var branch = new BranchNode(
                S, TAG, true, call("cond"), List.of(new BlockParamNode(S, "x")), List.of(new Node.TextNode(S, "b")));
        var plainElse = new BranchNode(S, TAG, false, null, List.of(), List.of());
        var block = new Node.BlockNode(
                S,
                Node.BlockKind.SECTION,
                true,
                call("if", sub),
                List.of(new BlockParamNode(S, "p")),
                TAG,
                List.of(new Node.TextNode(S, "a")),
                List.of(branch, plainElse),
                TAG,
                call("if"));
        var rendered = block.toString();
        assertThat(rendered)
                .contains("BlockNode SECTION raw close=CallNode")
                .contains("BranchNode ^")
                .contains("BranchNode else")
                .contains("BlockParamNode x")
                .contains("SubExpressionNode")
                .contains("BooleanLiteralNode true");

        var named = new Node.BlockNode(
                S, Node.BlockKind.INVERTED, false, call("x"), List.of(), TAG, List.of(), List.of(), TAG, path("x"));
        assertThat(named.toString()).contains("INVERTED close=x");

        var partial = new Node.PartialNode(
                S,
                Node.PartialKind.BLOCK,
                sub,
                path("ctx"),
                List.of(new HashPairNode(S, "k", new Expression.StringLiteralNode(S, "v", false))),
                TAG,
                List.of(new Node.TextNode(S, "body")),
                TAG);
        assertThat(partial.dynamic()).isTrue();
        assertThat(partial.toString()).contains("BLOCK dynamic").contains("HashPairNode k=");
        assertThat(partial.children()).hasSize(4);
        var literal = new Node.PartialNode(
                S,
                Node.PartialKind.INLINE,
                new Expression.StringLiteralNode(S, "p", true),
                null,
                List.of(),
                TAG,
                List.of(),
                null);
        assertThat(literal.dynamic()).isFalse();
        assertThat(literal.children()).hasSize(1);

        var definition =
                new Node.BlockDefinitionNode(S, path("n"), TAG, List.of(new Node.TextNode(S, "t")), TAG, path("n"));
        assertThat(definition.toString()).startsWith("BlockDefinitionNode [");
        assertThat(definition.children()).hasSize(3);
    }

    @Test
    void walkAndDescendants() {
        var output = new Node.OutputNode(S, call("a", path("b")), Node.EscapeStyle.ESCAPED, WhitespaceControl.NONE);
        assertThat(output.escaped()).isTrue();
        assertThat(output.walk()).hasSize(4);
        assertThat(output.descendants(Expression.PathNode.class)).hasSize(2);
        assertThat(new Node.OutputNode(S, call("a"), Node.EscapeStyle.AMPERSAND, WhitespaceControl.NONE).escaped())
                .isFalse();
    }

    @Test
    void numbersPaths() {
        assertThat(new Expression.NumberLiteralNode(S, "1.5").value()).isEqualTo(1.5d);
        assertThat(new Expression.NumberLiteralNode(S, "7").value()).isEqualTo(7);
        assertThat(new Expression.NumberLiteralNode(S, "4294967296").value()).isEqualTo(4294967296L);
        assertThat(new Expression.NumberLiteralNode(S, "99999999999999999999").value())
                .isEqualTo(new BigInteger("99999999999999999999"));
        assertThat(new Expression.NumberLiteralNode(S, "9").toString()).contains("NumberLiteralNode 9");
        assertThat(new Expression.BooleanLiteralNode(S, false).toString()).contains("false");
        assertThat(path("..").segments()).containsExactly("..");
        assertThat(path("./a").segments()).containsExactly(".", "a");
        assertThat(path("a//b").segments()).containsExactly("a", "b");
        assertThat(path("a/[b/c]").segments()).containsExactly("a", "[b/c]");
        assertThat(call("a").bare()).isTrue();
        assertThat(call("a", path("b")).bare()).isFalse();
        assertThat(new Expression.CallNode(S, path("a"), List.of(), List.of(new HashPairNode(S, "k", path("v"))))
                        .bare())
                .isFalse();
    }

    @Test
    void spans() {
        var span = SourceMap.of("hello world").span(2, 7);
        assertThat(span.length()).isEqualTo(5);
        assertThat(span.text("hello world")).isEqualTo("llo w");
        assertThat(span.contains(2)).isTrue();
        assertThat(span.contains(7)).isFalse();
        assertThat(span.contains(1)).isFalse();
        var a = SourceMap.of("hello world").span(0, 3);
        var b = SourceMap.of("hello world").span(5, 9);
        assertThat(a.cover(b).startOffset()).isZero();
        assertThat(a.cover(b).endOffset()).isEqualTo(9);
        assertThat(b.cover(a)).isEqualTo(a.cover(b));
        assertThat(a.cover(SourceMap.of("hello world").span(1, 2))).isEqualTo(a);
        assertThatThrownBy(() -> new SourceSpan(-1, 0, 1, 0, 1, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SourceSpan(3, 2, 1, 0, 1, 0)).isInstanceOf(IllegalArgumentException.class);
        var map = SourceMap.of("abc");
        assertThatThrownBy(() -> map.span(-1, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> map.span(2, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> map.span(0, 4)).isInstanceOf(IllegalArgumentException.class);
        assertThat(SourceMap.of("a\r").span(2, 2).startLine()).isEqualTo(2);
    }

    @Test
    void collectsReferencesFromEveryNodeKind() {
        var sub = new Expression.SubExpressionNode(S, call("h", path("deep")));
        var branch = new BranchNode(S, TAG, false, call("elseIf", path("e")), List.of(), List.of(output("inBranch")));
        var emptyBranch = new BranchNode(S, TAG, false, null, List.of(), List.of());
        var block = new Node.BlockNode(
                S,
                Node.BlockKind.DECORATOR,
                false,
                call("dec", sub),
                List.of(),
                TAG,
                List.of(output("inBody")),
                List.of(branch, emptyBranch),
                TAG,
                path("dec"));
        var section = new Node.BlockNode(
                S,
                Node.BlockKind.SECTION,
                false,
                call("sec", new Expression.CallNode(S, path("raw"), List.of(), List.of())),
                List.of(),
                TAG,
                List.of(),
                List.of(),
                TAG,
                path("sec"));
        var hash = new HashPairNode(S, "k", path("hv"));
        var partials = List.<Node>of(
                new Node.PartialNode(
                        S, Node.PartialKind.INLINE, sub, path("ctx"), List.of(hash), TAG, List.of(output("pb")), TAG),
                new Node.PartialNode(S, Node.PartialKind.INLINE, call("pc"), null, List.of(), TAG, List.of(), null),
                new Node.PartialNode(S, Node.PartialKind.INLINE, path("static"), null, List.of(), TAG, List.of(), null),
                new Node.PartialNode(
                        S,
                        Node.PartialKind.INLINE,
                        new Expression.StringLiteralNode(S, "lit", true),
                        new Expression.StringLiteralNode(S, "ignored", true),
                        List.of(),
                        TAG,
                        List.of(),
                        null));
        var all = new java.util.ArrayList<Node>();
        all.add(block);
        all.add(section);
        all.addAll(partials);
        all.add(new Node.InlineDecoratorNode(S, call("inline", path("arg")), WhitespaceControl.NONE));
        all.add(new Node.BlockDefinitionNode(S, path("def"), TAG, List.of(output("inDef")), TAG, path("def")));
        all.add(new Node.TextNode(S, "t"));
        all.add(new Node.CommentNode(S, "c", false, WhitespaceControl.NONE));
        all.add(new Node.DelimitersNode(S, "{", "}"));
        all.add(new Node.ModelDirectiveNode(S, "m", WhitespaceControl.NONE));
        var document = new TemplateNode("t", "x", all);

        var refs = document.references();
        assertThat(refs)
                .extracting(Reference::path)
                .contains(
                        "dec",
                        "h",
                        "deep",
                        "elseIf",
                        "e",
                        "inBranch",
                        "inBody",
                        "sec",
                        "raw",
                        "ctx",
                        "hv",
                        "pb",
                        "pc",
                        "inline",
                        "arg",
                        "inDef");
        assertThat(refs)
                .extracting(Reference::kind)
                .contains(
                        Reference.Kind.DECORATOR_HEAD,
                        Reference.Kind.SUBEXPRESSION_HEAD,
                        Reference.Kind.ARGUMENT,
                        Reference.Kind.PARTIAL_CONTEXT,
                        Reference.Kind.PARTIAL_TARGET,
                        Reference.Kind.HASH_VALUE,
                        Reference.Kind.SECTION_HEAD,
                        Reference.Kind.OUTPUT);
        assertThat(refs.getFirst().span()).isEqualTo(S);
        assertThat(document.nodes(Node.TextNode.class)).hasSize(1);
    }

    private static Node output(String name) {
        return new Node.OutputNode(S, call(name), Node.EscapeStyle.ESCAPED, WhitespaceControl.NONE);
    }
}
