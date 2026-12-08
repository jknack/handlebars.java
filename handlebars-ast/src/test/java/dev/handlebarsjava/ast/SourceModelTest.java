/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.ast;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class SourceModelTest {
    @Test
    void spansUseUtf16OffsetsOneBasedLinesAndZeroBasedColumns() {
        var map = SourceMap.of("a\r\nb\nc\rdé😀x");
        var span = map.span(7, 12);
        assertThat(span.startLine()).isEqualTo(4);
        assertThat(span.startColumn()).isZero();
        assertThat(span.endColumn()).isEqualTo(5);
        assertThat(map.span(3, 4).startLine()).isEqualTo(2);
        assertThat(map.span(3, 3).startColumn()).isZero();
        assertThat(map.span(1, 1).startColumn()).isEqualTo(1);
    }

    @Test
    void pathSegmentsKeepSourceForm() {
        var span = SourceMap.of("x").span(0, 1);
        assertThat(new Expression.PathNode(span, "../a.[b c]/d").segments()).containsExactly("..", "a", "[b c]", "d");
        assertThat(new Expression.PathNode(span, "this.a").segments()).containsExactly("this", "a");
        assertThat(new Expression.PathNode(span, ".").segments()).containsExactly(".");
    }

    @Test
    void listsAreImmutable() {
        var span = SourceMap.of("x").span(0, 1);
        var nodes = new java.util.ArrayList<Node>(List.of(new Node.TextNode(span, "x")));
        var document = new TemplateNode("t", "x", nodes);
        nodes.clear();
        assertThat(document.nodes()).hasSize(1);
        assertThatThrownBy(() -> document.nodes().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void listsFragmentBlocksInSourceOrder() {
        var source = "{{#fragment \"outer\"}}{{#fragment \"inner\"}}{{/fragment}}{{/fragment}}";
        var span = SourceMap.of(source).span(0, source.length());
        var inner = new Node.BlockNode(
                span,
                Node.BlockKind.SECTION,
                false,
                new Expression.CallNode(
                        span,
                        new Expression.PathNode(span, "fragment"),
                        List.of(new Expression.StringLiteralNode(span, "inner", true)),
                        List.of()),
                List.of(),
                null,
                List.of(),
                List.of(),
                null,
                new Expression.PathNode(span, "inner"));
        var outer = new Node.BlockNode(
                span,
                Node.BlockKind.SECTION,
                false,
                new Expression.CallNode(
                        span,
                        new Expression.PathNode(span, "fragment"),
                        List.of(new Expression.StringLiteralNode(span, "outer", true)),
                        List.of()),
                List.of(),
                null,
                List.of(inner),
                List.of(),
                null,
                new Expression.PathNode(span, "outer"));

        var fragments = new TemplateNode("t", source, List.of(outer)).fragments();

        assertThat(fragments).containsExactly(outer, inner);
        assertThat(fragments).isUnmodifiable();
    }
}
