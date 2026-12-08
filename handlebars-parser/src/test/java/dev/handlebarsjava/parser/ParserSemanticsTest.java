/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.parser;

import static org.assertj.core.api.Assertions.*;

import dev.handlebarsjava.TemplateException;
import dev.handlebarsjava.ast.Node;
import java.math.BigInteger;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ParserSemanticsTest {
    @Test
    void preservesUnicodeAcrossReaderBufferBoundaries() {
        for (int length : new int[] {4094, 4095, 4096}) {
            var source = "x".repeat(length) + "🌍 café {{name}}";
            var parsed = parse(source);
            var text = (TemplateOpCode.WriteStatic) parsed.instructions().getFirst();
            assertThat(text.content()).isEqualTo("x".repeat(length) + "🌍 café ");
            assertThat(text.bytes()).isEqualTo(text.content().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    @Test
    void lowersTypedLiteralsFromTheSourceModel() {
        assertThat(literal("'a\\nb\\rc\\td\\\\e\\'f\\\"g\\q'").value()).isEqualTo("a\nb\rc\td\\e'f\"g\\q");
        assertThat(literal("\"double quoted\"").value()).isEqualTo("double quoted");
        assertThat(literal("true").value()).isEqualTo(true);
        assertThat(literal("false").value()).isEqualTo(false);
        assertThat(literal("-123").value()).isEqualTo(-123);
        assertThat(literal("2147483648").value()).isEqualTo(2147483648L);
        assertThat(literal("9223372036854775808").value()).isEqualTo(new BigInteger("9223372036854775808"));
        assertThat(literal("1.25").value()).isEqualTo(1.25);
        assertThat(literal(".5").value()).isEqualTo(0.5);
        assertThat(literal("-.5").value()).isEqualTo(-0.5);
        assertThat(literal("00404").textValue()).isEqualTo("00404");
        assertThat(literal("'a\\'b'").textValue()).isEqualTo("a'b");
        assertThat(literal("'a\\'b'").toString()).isEqualTo("'a\\'b'");
    }

    @Test
    void keepsNullAndUndefinedAsReferencesAccordingToTheGrammar() {
        var call = (TemplateOpCode.InvokeHelper)
                parse("{{echo null undefined}}").instructions().getFirst();
        assertThat(call.call().positionalArgs()).allMatch(arg -> arg instanceof TemplateOpCode.Arg.Path);
    }

    @Test
    void validatesStructureAtParseTimeWithPreciseArgumentLocations() {
        assertThatThrownBy(() -> parse("{{this foo}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("shared.hbs:[1,7]: Cannot pass arguments to context reference 'this'");
        assertThatThrownBy(() -> parse("{{#fragment name}}{{/fragment}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("shared.hbs:[1,12]: '#fragment' requires a string literal argument");
        assertThatThrownBy(() -> parse("{{#fragment 'name' 'extra'}}{{/fragment}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("shared.hbs:[1,19]: '#fragment' requires exactly one argument");
        assertThatThrownBy(() -> parse("{{#*inline 'name' 'extra'}}{{/inline}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("shared.hbs:[1,18]: '#inline' requires exactly one argument");
        assertThatThrownBy(() -> parse("{{#fragment 'x'}}{{/fragment}}\n{{#fragment \"x\"}}{{/fragment}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("shared.hbs:[2,12]: Duplicate fragment 'x'. It was previously defined at [1,1]");
    }

    @Test
    void retainsDynamicExpressionSymbolsInsteadOfReparsingSyntheticSource() {
        var parsed = parse("before\n  {{> (choose name suffix='!')}}");
        var expression = parsed.dynamicNames().get("choose name suffix='!'");
        assertThat(expression.call().name()).isEqualTo("choose");
        assertThat(expression.symbol().line()).isEqualTo(2);
        assertThat(expression.symbol().column()).isEqualTo(6);
        assertThat(expression.call().hashArgs().get("suffix")).isInstanceOf(TemplateOpCode.Arg.Literal.class);
        assertThatThrownBy(() -> parse("before\n  {{> (choose (this bad))}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("shared.hbs:[2,20]: Cannot pass arguments to context reference 'this'");
    }

    @Test
    void parsesInitialDelimitersWithoutChangingSourceLocations() {
        var parsed = new HandlebarsParser()
                .parse("lambda.hbs", "{{ordinary}}\n<%#lambda%><%name%><%/lambda%>", Set.of(), "<%", "%>");
        assertThat(parsed.instructions().getFirst()).isEqualTo(TemplateOpCode.WriteStatic.fromText("{{ordinary}}\n"));
        var block = (TemplateOpCode.BranchBlock) parsed.instructions().getLast();
        assertThat(block.currentStartDelim()).isEqualTo("<%");
        assertThat(block.currentEndDelim()).isEqualTo("%>");
        assertThat(block.tag().source()).isEqualTo("<%#lambda%>");
        assertThat(block.rawSectionBody()).isEqualTo("<%name%>");
        assertThat(block.tag().line()).isEqualTo(2);
        assertThat(block.tag().column()).isEqualTo(1);
        assertThatThrownBy(() -> new HandlebarsParser().parse("lambda.hbs", "line\n<%this bad%>", Set.of(), "<%", "%>"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("lambda.hbs:[2,7]: Cannot pass arguments to context reference 'this'");
    }

    @Test
    void storesUtf8StaticChunksAndParserPreparedFragments() {
        var parsed = parse("{{#fragment 'card'}}\n  café\n  🌍\n{{/fragment}}");
        var fragment = parsed.fragments().get("card");

        assertThat(fragment).hasSize(1);
        assertThat(fragment.getFirst()).isInstanceOf(TemplateOpCode.WriteStatic.class);
        var staticText = (TemplateOpCode.WriteStatic) fragment.getFirst();
        assertThat(staticText.content()).isEqualTo("café\n🌍");
        assertThat(staticText.bytes()).isEqualTo("café\n🌍".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertThat(staticText.lineEnds())
                .containsExactly("café\n".getBytes(java.nio.charset.StandardCharsets.UTF_8).length);
    }

    @Test
    void keepsOpeningDelimitersWhenTheSectionChangesThem() {
        var block = (TemplateOpCode.BranchBlock)
                parse("{{#lambda}}{{= | | =}}body|/lambda|").instructions().getFirst();
        assertThat(block.currentStartDelim()).isEqualTo("{{");
        assertThat(block.currentEndDelim()).isEqualTo("}}");
        assertThat(block.rawSectionBody()).isEqualTo("{{= | | =}}body");
    }

    @Test
    void buildsTheSourceModelForLoweringRegardlessOfRetentionOption() {
        var parser = new HandlebarsParser();
        var source = "ignored \n{{@model example.Model}}\r\nbefore{{!-- original comment --}}after";
        var withoutRetention = parser.parse("model.hbs", source, Set.of());
        var withRetention = parser.parse("model.hbs", source, Set.of(CompilerOption.GENERATE_AST));

        assertThat(withoutRetention.ast()).isNull();
        assertThat(withRetention.ast()).isEqualTo(parser.analyze("model.hbs", source));
        assertThat(withoutRetention.instructions()).isEqualTo(withRetention.instructions());
        assertThat(withoutRetention.declaredType()).isEqualTo("example.Model");
        assertThat(withRetention
                        .ast()
                        .nodes(Node.CommentNode.class)
                        .map(comment -> comment.span().text(source))
                        .toList())
                .containsExactly("{{!-- original comment --}}");
        assertThat(withoutRetention.instructions()).contains(TemplateOpCode.WriteStatic.fromText("beforeafter"));
    }

    @Test
    void lowersElseIfBranchesWithOriginalRawBodiesAndOpeningTags() {
        var block = (TemplateOpCode.BranchBlock) parse("{{#if first}}A{{else if second}}B{{else}}C{{/if}}")
                .instructions()
                .getFirst();
        var nested = (TemplateOpCode.BranchBlock) block.falsyBranch().getFirst();

        assertThat(block.truthyBranch()).containsExactly(TemplateOpCode.WriteStatic.fromText("A"));
        assertThat(block.rawSectionBody()).isEqualTo("A");
        assertThat(nested.call().name()).isEqualTo("if");
        assertThat(nested.tag().source()).isEqualTo("{{else if second}}");
        assertThat(nested.truthyBranch()).containsExactly(TemplateOpCode.WriteStatic.fromText("B"));
        assertThat(nested.falsyBranch()).containsExactly(TemplateOpCode.WriteStatic.fromText("C"));
        assertThat(nested.rawSectionBody()).isEqualTo("B");
        assertThat(nested.rawInverseBody()).isEqualTo("C");
    }

    @Test
    void preservesRawBlockContentWithoutApplyingWhitespaceControls() {
        var parsed = parse("{{{{raw}}}}{{name}}{{{{/raw}}}}");
        var block = (TemplateOpCode.BranchBlock) parsed.instructions().getFirst();

        assertThat(block.openLeft()).isFalse();
        assertThat(block.openRight()).isFalse();
        assertThat(block.closeLeft()).isFalse();
        assertThat(block.closeRight()).isFalse();
        assertThat(block.truthyBranch()).containsExactly(TemplateOpCode.WriteStatic.fromText("{{name}}"));
        assertThat(block.rawSectionBody()).isEqualTo("{{name}}");
    }

    @Test
    void retainsInversionThroughOptimization() {
        var block = (TemplateOpCode.BranchBlock)
                parse("{{^lambda}}no{{else}}yes{{/lambda}}").instructions().getFirst();
        assertThat(block.inverted()).isTrue();
        assertThat(block.truthyBranch()).containsExactly(TemplateOpCode.WriteStatic.fromText("yes"));
        assertThat(block.falsyBranch()).containsExactly(TemplateOpCode.WriteStatic.fromText("no"));
    }

    private static TemplateOpCode.Arg.Literal literal(String source) {
        var call = (TemplateOpCode.InvokeHelper)
                parse("{{echo " + source + "}}").instructions().getFirst();
        return (TemplateOpCode.Arg.Literal) call.call().positionalArgs().getFirst();
    }

    private static ParsedTemplate parse(String source) {
        return new HandlebarsParser().parse("shared.hbs", source, Set.of());
    }
}
