/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.parser;

import static org.assertj.core.api.Assertions.*;

import dev.handlebarsjava.parser.TemplateOpCode.Symbol;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TemplateOpCodeTest {
    private static final TemplateOpCode.Tag TAG = new TemplateOpCode.Tag("{{tag}}", 3, 5);
    private static final List<TemplateOpCode> BODY = List.of(new TemplateOpCode.WriteText("body"));
    private static final List<TemplateOpCode> REPLACEMENT = List.of(new TemplateOpCode.WriteText("replacement"));

    @Test
    void trackedInstructionsExposeTagDirectly() {
        var path = new TemplateOpCode.ResolvePath("name", true, false, false, TAG);
        assertThat(path.tag()).isSameAs(TAG);
        assertThat(path.tag().source()).isEqualTo("{{tag}}");
        assertThat(path.tag().line()).isEqualTo(3);
        assertThat(path.tag().column()).isEqualTo(5);
    }

    @Test
    void invocationsExposeSharedCallDirectly() {
        var symbol = new Symbol("value", 3, 10);
        var arguments = List.<TemplateOpCode.Arg>of(new TemplateOpCode.Arg.Path("value", symbol));
        var hash = Map.<String, TemplateOpCode.Arg>of("key", arguments.getFirst());
        var call = new TemplateOpCode.Call("helper", arguments, hash);
        var helper = new TemplateOpCode.InvokeHelper(call, true, false, false, TAG);
        var decorator = new TemplateOpCode.InvokeDecorator(call, false, false, TAG);
        var expression = new TemplateOpCode.Arg.SubExpression(call, symbol);
        for (TemplateOpCode.Called invocation : List.of(helper, decorator, expression)) {
            assertThat(invocation.call()).isSameAs(call);
            assertThat(invocation.call().name()).isEqualTo("helper");
            assertThat(invocation.call().positionalArgs()).isSameAs(arguments);
            assertThat(invocation.call().hashArgs()).isSameAs(hash);
        }
        assertThat(expression.toString()).isEqualTo("helper");
    }

    @Test
    void replacingBranchesPreservesFlagsSourceDelimitersAndInversion() {
        var block = new TemplateOpCode.BranchBlock(
                new TemplateOpCode.Call("unless", List.of(), Map.of()),
                List.of("value"),
                true,
                false,
                true,
                false,
                true,
                false,
                BODY,
                List.of(),
                "raw body",
                "raw inverse",
                "<%",
                "%>",
                TAG,
                "<%/unless%>",
                true);
        var updated = block.withBranches(REPLACEMENT, BODY);
        assertThat(updated)
                .usingRecursiveComparison()
                .ignoringFields("truthyBranch", "falsyBranch")
                .isEqualTo(block);
        assertThat(updated.truthyBranch()).isSameAs(REPLACEMENT);
        assertThat(updated.falsyBranch()).isSameAs(BODY);
        assertThat(updated.tag()).isSameAs(TAG);
        assertThat(updated.call()).isSameAs(block.call());
        assertThat(updated.tag().source()).isEqualTo(TAG.source());
        assertThat(block.truthyBranch()).isSameAs(BODY);
        assertThat(block.falsyBranch()).isEmpty();
    }

    @Test
    void replacingDecoratorBodyPreservesMetadata() {
        var block = new TemplateOpCode.DecoratorBlock(
                new TemplateOpCode.Call("inline", List.of(), Map.of()),
                List.of("value"),
                true,
                false,
                false,
                true,
                BODY,
                "raw body",
                TAG,
                "{{/inline}}");
        var updated = block.withBody(REPLACEMENT);
        assertThat(updated).usingRecursiveComparison().ignoringFields("body").isEqualTo(block);
        assertThat(updated.body()).isSameAs(REPLACEMENT);
        assertThat(updated.tag()).isSameAs(TAG);
        assertThat(updated.call()).isSameAs(block.call());
        assertThat(block.body()).isSameAs(BODY);
    }

    @Test
    void replacingPartialDefaultBodyPreservesMetadata() {
        var block = new TemplateOpCode.InvokePartialBlock(
                "layout", true, null, Map.of(), true, false, false, true, BODY, TAG, "{{/layout}}");
        var updated = block.withDefaultBlock(REPLACEMENT);
        assertThat(updated)
                .usingRecursiveComparison()
                .ignoringFields("defaultBlock")
                .isEqualTo(block);
        assertThat(updated.defaultBlock()).isSameAs(REPLACEMENT);
        assertThat(updated.tag()).isSameAs(TAG);
        assertThat(block.defaultBlock()).isSameAs(BODY);
    }

    @Test
    void replacingDefinitionContentPreservesMetadataAndOptionallyChangesIndent() {
        var block = new TemplateOpCode.DefineBlock("title", BODY, "  ", TAG, "{{/title}}");
        var updated = block.withDefaultContent(REPLACEMENT);
        assertThat(updated)
                .usingRecursiveComparison()
                .ignoringFields("defaultContent")
                .isEqualTo(block);
        assertThat(updated.defaultContent()).isSameAs(REPLACEMENT);
        assertThat(updated.tag()).isSameAs(TAG);
        assertThat(block.withDefaultContent(REPLACEMENT, "\t").indent()).isEqualTo("\t");
        assertThat(block.defaultContent()).isSameAs(BODY);
        assertThat(block.indent()).isEqualTo("  ");
    }

    @Test
    void replacingInheritanceBodyPreservesMetadataAndOptionallyChangesIndent() {
        var block = new TemplateOpCode.InheritPartial("layout", true, null, Map.of(), BODY, "  ", TAG, "{{/layout}}");
        var updated = block.withBody(REPLACEMENT);
        assertThat(updated).usingRecursiveComparison().ignoringFields("body").isEqualTo(block);
        assertThat(updated.body()).isSameAs(REPLACEMENT);
        assertThat(updated.tag()).isSameAs(TAG);
        assertThat(block.withBody(REPLACEMENT, "\t").indent()).isEqualTo("\t");
        assertThat(block.body()).isSameAs(BODY);
        assertThat(block.indent()).isEqualTo("  ");
    }

    @Test
    void replacingPartialIndentPreservesMetadata() {
        var partial = new TemplateOpCode.InvokePartial("cell", true, null, Map.of(), true, false, "", TAG);
        var updated = partial.withIndent("  ");
        assertThat(updated).usingRecursiveComparison().ignoringFields("indent").isEqualTo(partial);
        assertThat(updated.indent()).isEqualTo("  ");
        assertThat(updated.tag()).isSameAs(TAG);
        assertThat(partial.indent()).isEmpty();
    }

    @Test
    void staticTextDelegatesPreparedArraysWithoutCopying() {
        var text = TemplateOpCode.WriteStatic.fromText("hello\nworld");
        assertThat(text.bytes()).isSameAs(text.outputText().bytes());
        assertThat(text.lineEnds()).isSameAs(text.outputText().lineEnds());
        assertThat(text).isEqualTo(TemplateOpCode.WriteStatic.fromText("hello\nworld"));
        assertThat(text.hashCode())
                .isEqualTo(TemplateOpCode.WriteStatic.fromText("hello\nworld").hashCode());
        assertThat(text.isEmpty()).isFalse();
        assertThat(TemplateOpCode.WriteStatic.fromText("").isEmpty()).isTrue();
    }
}
