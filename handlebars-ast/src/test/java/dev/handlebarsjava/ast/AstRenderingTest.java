/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.ast;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class AstRenderingTest {
    @Test
    void rendersTree() {
        var span = SourceMap.of("x").span(0, 1);
        var call = new Expression.CallNode(
                span,
                new Expression.PathNode(span, "greet"),
                List.of(new Expression.StringLiteralNode(span, "hi\n", true)),
                List.of(new HashPairNode(span, "n", new Expression.NumberLiteralNode(span, "1"))));
        var output = new Node.OutputNode(span, call, Node.EscapeStyle.TRIPLE, WhitespaceControl.NONE);
        var document = new TemplateNode("t", "x", List.of(new Node.TextNode(span, "a"), output));

        assertThat(document.toString())
                .isEqualTo(String.join(
                        "\n",
                        "TemplateNode \"t\"",
                        "├─ TextNode \"a\" [1:0-1:1]",
                        "└─ OutputNode TRIPLE [1:0-1:1]",
                        "   └─ CallNode [1:0-1:1]",
                        "      ├─ PathNode greet [1:0-1:1]",
                        "      ├─ StringLiteralNode \"hi\\n\" [1:0-1:1]",
                        "      └─ HashPairNode n= [1:0-1:1]",
                        "         └─ NumberLiteralNode 1 [1:0-1:1]"));
        assertThat(output.toString()).startsWith("OutputNode TRIPLE").contains("\n└─ CallNode");
    }
}
