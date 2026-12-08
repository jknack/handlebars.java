/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.parser;

import static org.assertj.core.api.Assertions.assertThat;

import dev.handlebarsjava.ast.*;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DocumentAnalysisTest {
    private final HandlebarsParser parser = new HandlebarsParser();

    private TemplateNode doc(String source) {
        return parser.analyze("t.hbs", source);
    }

    @Test
    void documentIsNullByDefaultAndRetainedWhenEnabledIndependentOfOptimizations() {
        var source = "  {{#if a}}\n  x\n  {{/if}}\n{{! c }}\n";
        assertThat(parser.parse("t", source, Set.of()).ast()).isNull();
        var parsed = parser.parse("t", source, Set.of(CompilerOption.GENERATE_AST));
        var document = parsed.ast();
        assertThat(document).isNotNull();
        assertThat(document.source()).isEqualTo(source);
        assertThat(document.templateName()).isEqualTo("t");
        // stand-alone whitespace is kept in the source model even though the optimizer strips it
        assertThat(document.nodes().getFirst()).isInstanceOf(Node.TextNode.class);
        assertThat(document.nodes().getFirst().span().text(source)).isEqualTo("  ");
        assertThat(document)
                .isEqualTo(parser.parse(
                                "t", source, Set.of(CompilerOption.GENERATE_AST, CompilerOption.IGNORE_STAND_ALONE))
                        .ast());
        assertThat(parser.analyze("t", source)).isEqualTo(document);
    }

    @Test
    void textCommentsDelimitersAndModelDirective() {
        var source = "pre {{@model com.Foo}}\nhi \\{{raw}} {{~! a ~}} {{!-- b --}}{{=<% %>=}}<% x %>{{y}}";
        var document = doc(source);
        var nodes = document.nodes();
        assertThat(nodes.get(0)).isInstanceOf(Node.TextNode.class);
        var model = (Node.ModelDirectiveNode) nodes.get(1);
        assertThat(model.type()).isEqualTo("com.Foo");
        assertThat(model.span().text(source)).isEqualTo("{{@model com.Foo}}");
        var text = (Node.TextNode) nodes.get(2);
        assertThat(text.text()).isEqualTo("\nhi {{raw}} ");
        assertThat(text.span().text(source)).isEqualTo("\nhi \\{{raw}} ");
        var c1 = (Node.CommentNode) nodes.get(3);
        assertThat(c1.block()).isFalse();
        assertThat(c1.content()).isEqualTo(" a ");
        assertThat(c1.whitespace()).isEqualTo(new WhitespaceControl(true, true));
        var c2 = (Node.CommentNode) nodes.get(5);
        assertThat(c2.block()).isTrue();
        assertThat(c2.content()).isEqualTo(" b ");
        var delimiters = (Node.DelimitersNode) nodes.get(6);
        assertThat(delimiters.start()).isEqualTo("<%");
        assertThat(delimiters.end()).isEqualTo("%>");
        var out = (Node.OutputNode) nodes.get(7);
        assertThat(out.span().text(source)).isEqualTo("<% x %>");
        assertThat(((Node.TextNode) nodes.get(8)).text()).isEqualTo("{{y}}");
    }

    @Test
    void outputStylesAndWhitespaceControl() {
        var source = "{{~a~}}{{{b}}}{{~{c}~}}{{&d}}{{* deco 'x'}}";
        var nodes = doc(source).nodes();
        var a = (Node.OutputNode) nodes.get(0);
        assertThat(a.style()).isEqualTo(Node.EscapeStyle.ESCAPED);
        assertThat(a.whitespace()).isEqualTo(new WhitespaceControl(true, true));
        assertThat(((Node.OutputNode) nodes.get(1)).style()).isEqualTo(Node.EscapeStyle.TRIPLE);
        assertThat(((Node.OutputNode) nodes.get(1)).whitespace()).isEqualTo(WhitespaceControl.NONE);
        assertThat(((Node.OutputNode) nodes.get(2)).whitespace()).isEqualTo(new WhitespaceControl(true, true));
        assertThat(((Node.OutputNode) nodes.get(3)).style()).isEqualTo(Node.EscapeStyle.AMPERSAND);
        var decorator = (Node.InlineDecoratorNode) nodes.get(4);
        assertThat(decorator.call().target())
                .isEqualTo(new Expression.PathNode(decorator.call().target().span(), "deco"));
    }

    @Test
    void blocksBranchesAndElseChains() {
        var source = "{{#if a as |x y|}}A{{else if b}}B{{^}}C{{/if}}{{^n}}N{{else}}M{{/n}}";
        var document = doc(source);
        var block = (Node.BlockNode) document.nodes().get(0);
        assertThat(block.kind()).isEqualTo(Node.BlockKind.SECTION);
        assertThat(block.blockParams()).extracting(BlockParamNode::name).containsExactly("x", "y");
        assertThat(block.openTag().span().text(source)).isEqualTo("{{#if a as |x y|}}");
        assertThat(block.closeTag().span().text(source)).isEqualTo("{{/if}}");
        assertThat(block.branches()).hasSize(2);
        var chained = block.branches().get(0);
        assertThat(chained.condition()).isNotNull();
        assertThat(chained.span().text(source)).isEqualTo("{{else if b}}B");
        var inverse = block.branches().get(1);
        assertThat(inverse.caret()).isTrue();
        assertThat(inverse.condition()).isNull();
        assertThat(inverse.span().text(source)).isEqualTo("{{^}}C");
        var inverted = (Node.BlockNode) document.nodes().get(1);
        assertThat(inverted.kind()).isEqualTo(Node.BlockKind.INVERTED);
        assertThat(inverted.branches()).hasSize(1);
        assertThat(inverted.closeName().span().text(source)).isEqualTo("n");
    }

    @Test
    void rawBlocksAndDecoratorBlocks() {
        var source = "{{{{raw a=1}}}} {{x}} {{{{/raw}}}}{{#*inline \"p\"}}body{{/inline}}";
        var nodes = doc(source).nodes();
        var raw = (Node.BlockNode) nodes.get(0);
        assertThat(raw.raw()).isTrue();
        assertThat(raw.body()).hasSize(1);
        assertThat(((Node.TextNode) raw.body().getFirst()).text()).isEqualTo(" {{x}} ");
        assertThat(raw.head().hash()).extracting(HashPairNode::name).containsExactly("a");
        assertThat(raw.openTag().span().text(source)).isEqualTo("{{{{raw a=1}}}}");
        assertThat(raw.closeTag().span().text(source)).isEqualTo("{{{{/raw}}}}");
        var decorator = (Node.BlockNode) nodes.get(1);
        assertThat(decorator.kind()).isEqualTo(Node.BlockKind.DECORATOR);
        assertThat(decorator.raw()).isFalse();
    }

    @Test
    void partialsInheritanceAndDynamicTargets() {
        var source =
                "{{> p ctx a=b}}{{> (lookup . 'n') ctx}}{{#> blk}}d{{/blk}}{{< layout x}}{{$title}}T{{/title}} txt{{/layout}}{{> \"lit\"}}";
        var source2 = source;
        var nodes = doc(source2).nodes();
        var p = (Node.PartialNode) nodes.get(0);
        assertThat(p.kind()).isEqualTo(Node.PartialKind.INLINE);
        assertThat(p.name()).isInstanceOf(Expression.PathNode.class);
        assertThat(p.context()).isInstanceOf(Expression.PathNode.class);
        assertThat(p.hash()).hasSize(1);
        assertThat(p.closeTag()).isNull();
        var dynamic = (Node.PartialNode) nodes.get(1);
        assertThat(dynamic.dynamic()).isTrue();
        assertThat(dynamic.name().span().text(source)).isEqualTo("(lookup . 'n')");
        var block = (Node.PartialNode) nodes.get(2);
        assertThat(block.kind()).isEqualTo(Node.PartialKind.BLOCK);
        assertThat(block.body()).hasSize(1);
        var inherit = (Node.PartialNode) nodes.get(3);
        assertThat(inherit.kind()).isEqualTo(Node.PartialKind.INHERIT);
        assertThat(inherit.body().get(0)).isInstanceOf(Node.BlockDefinitionNode.class);
        assertThat(inherit.body().get(1)).isInstanceOf(Node.TextNode.class);
        assertThat(((Node.PartialNode) nodes.get(4)).name()).isInstanceOf(Expression.StringLiteralNode.class);
    }

    @Test
    void argumentsSubexpressionsLiteralsAndReferences() {
        var source = "{{helper a.b \"s\\\"q\" 'c' 12 -3.5 true (inner ../x k=y) key=@root.z}}";
        var document = doc(source);
        var call = ((Node.OutputNode) document.nodes().getFirst()).call();
        assertThat(call.arguments()).hasSize(7);
        assertThat(((Expression.StringLiteralNode) call.arguments().get(1)).value())
                .isEqualTo("s\"q");
        assertThat(((Expression.StringLiteralNode) call.arguments().get(2)).doubleQuoted())
                .isFalse();
        assertThat(((Expression.NumberLiteralNode) call.arguments().get(3)).value())
                .isEqualTo(12);
        assertThat(((Expression.NumberLiteralNode) call.arguments().get(4)).value())
                .isEqualTo(-3.5);
        assertThat(((Expression.BooleanLiteralNode) call.arguments().get(5)).value())
                .isTrue();
        assertThat(call.arguments().get(6)).isInstanceOf(Expression.SubExpressionNode.class);
        assertThat(document.references())
                .extracting(Reference::kind, Reference::path)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(Reference.Kind.OUTPUT, "helper"),
                        org.assertj.core.groups.Tuple.tuple(Reference.Kind.ARGUMENT, "a.b"),
                        org.assertj.core.groups.Tuple.tuple(Reference.Kind.SUBEXPRESSION_HEAD, "inner"),
                        org.assertj.core.groups.Tuple.tuple(Reference.Kind.ARGUMENT, "../x"),
                        org.assertj.core.groups.Tuple.tuple(Reference.Kind.HASH_VALUE, "y"),
                        org.assertj.core.groups.Tuple.tuple(Reference.Kind.HASH_VALUE, "@root.z"));
        assertThat(document.nodes(Expression.PathNode.class))
                .extracting(Expression.PathNode::path)
                .contains("helper", "a.b", "inner");
    }

    @Test
    void referencesCoverBlocksBranchesPartialsAndKeepDuplicates() {
        var document = doc("{{a}}{{a}}{{#each xs}}{{else if c}}{{d}}{{/each}}{{> (dyn t) ctx k=v}}");
        assertThat(document.references())
                .extracting(r -> r.kind() + ":" + r.path())
                .containsExactly(
                        "OUTPUT:a",
                        "OUTPUT:a",
                        "SECTION_HEAD:each",
                        "ARGUMENT:xs",
                        "SECTION_HEAD:if",
                        "ARGUMENT:c",
                        "OUTPUT:d",
                        "PARTIAL_TARGET:dyn",
                        "ARGUMENT:t",
                        "PARTIAL_CONTEXT:ctx",
                        "HASH_VALUE:v");
    }

    @Test
    void spansHandleCrlfAndUnicode() {
        var source = "é😀\r\n  {{ a }}\r\n{{b}}";
        var document = doc(source);
        var out = (Node.OutputNode) document.nodes().get(1);
        assertThat(out.span().startOffset()).isEqualTo(7);
        assertThat(out.span().startLine()).isEqualTo(2);
        assertThat(out.span().startColumn()).isEqualTo(2);
        assertThat(out.span().endColumn()).isEqualTo(9);
        assertThat(out.span().text(source)).isEqualTo("{{ a }}");
        var b = (Node.OutputNode) document.nodes().get(3);
        assertThat(b.span().startLine()).isEqualTo(3);
        assertThat(b.span().startColumn()).isZero();
        assertThat(((Expression.PathNode) b.call().target()).span().startColumn())
                .isEqualTo(2);
        assertThat(document.nodes(Node.class).map(n -> n.span().text(source)).toList())
                .containsExactly("é😀\r\n  ", "{{ a }}", "\r\n", "{{b}}");
    }

    @Test
    void analyzeUsesInitialDelimiters() {
        var document = parser.analyze("t", "<% a %>{{b}}", "<%", "%>");
        assertThat(document.nodes()).hasSize(2);
        assertThat(((Node.OutputNode) document.nodes().get(0)).span().text(document.source()))
                .isEqualTo("<% a %>");
        assertThat(document.nodes().get(1)).isInstanceOf(Node.TextNode.class);
    }

    @Test
    void mismatchedTagsFail() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> doc("{{#a}}{{/b}}"))
                .hasMessageContaining("Mismatched");
    }
}
