/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.internal;

import static org.assertj.core.api.Assertions.*;

import dev.handlebarsjava.parser.TemplateOpCode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class OpCodeOptimizerTest {
    private static final TemplateOpCode.Tag TAG = new TemplateOpCode.Tag("{{tag}}", 2, 3);
    private static final TemplateOpCode.Call CALL = new TemplateOpCode.Call("helper", List.of(), Map.of());
    private static final TemplateOpCode.ResolvePath PATH =
            new TemplateOpCode.ResolvePath("name", true, false, false, TAG);
    private static final TemplateOpCode.Comment COMMENT = new TemplateOpCode.Comment("comment", false, false);

    @Test
    void retainsNullEmptyAndUnchangedPrograms() {
        assertThat(OpCodeOptimizer.optimize(null)).isNull();
        var empty = List.<TemplateOpCode>of();
        assertThat(OpCodeOptimizer.optimize(empty)).isSameAs(empty);
        var text = new TemplateOpCode.WriteText("Hello ");
        var program = List.<TemplateOpCode>of(text, PATH, new TemplateOpCode.WriteText("!"));
        assertThat(OpCodeOptimizer.optimize(program)).isSameAs(program);
        var dynamic = List.<TemplateOpCode>of(PATH, PATH);
        assertThat(OpCodeOptimizer.optimize(dynamic)).isSameAs(dynamic);
    }

    @Test
    void mergesTextAcrossCommentsDelimitersAndEmptyTextWithoutMutatingInput() {
        var program = new ArrayList<TemplateOpCode>(List.of(
                PATH,
                new TemplateOpCode.WriteText("Hello "),
                COMMENT,
                new TemplateOpCode.SetDelimiter(),
                new TemplateOpCode.WriteText(""),
                new TemplateOpCode.WriteText("world"),
                PATH));
        var original = List.copyOf(program);
        var optimized = OpCodeOptimizer.optimize(program);
        assertThat(optimized).containsExactly(PATH, new TemplateOpCode.WriteText("Hello world"), PATH);
        assertThat(optimized.getFirst()).isSameAs(PATH);
        assertThat(optimized.getLast()).isSameAs(PATH);
        assertThat(program).containsExactlyElementsOf(original);
        assertThat(OpCodeOptimizer.optimize(optimized)).isSameAs(optimized);
    }

    @Test
    void reusesTextWhenOnlySurroundingRemovableInstructionsChange() {
        var text = new TemplateOpCode.WriteText("kept");
        var optimized = OpCodeOptimizer.optimize(
                List.of(COMMENT, new TemplateOpCode.WriteText(""), text, COMMENT, new TemplateOpCode.WriteText("")));
        assertThat(optimized).containsExactly(text);
        assertThat(optimized.getFirst()).isSameAs(text);
        assertThat(OpCodeOptimizer.optimize(
                        List.of(COMMENT, new TemplateOpCode.SetDelimiter(), new TemplateOpCode.WriteText(""))))
                .isEmpty();
    }

    @Test
    void preservesEveryUnchangedBlockAndItsChildren() {
        var body = List.<TemplateOpCode>of(new TemplateOpCode.WriteText("body"), PATH);
        var blocks = blocks(body);
        assertThat(OpCodeOptimizer.optimize(blocks)).isSameAs(blocks);
        for (var block : blocks) {
            assertThat(bodyOf(block)).isSameAs(body);
        }
    }

    @Test
    void optimizesEveryBlockBodyPreservingAllOtherMetadata() {
        var left = new TemplateOpCode.WriteText("left");
        var right = new TemplateOpCode.WriteText("right");
        var body = List.<TemplateOpCode>of(left, COMMENT, right);
        var originals = blocks(body);
        var optimized = OpCodeOptimizer.optimize(originals);
        assertThat(optimized).hasSameSizeAs(originals);
        for (int i = 0; i < originals.size(); i++) {
            var before = originals.get(i);
            var after = optimized.get(i);
            assertThat(after).isNotSameAs(before);
            assertThat(after)
                    .usingRecursiveComparison()
                    .ignoringFields("body", "defaultBlock", "defaultContent", "truthyBranch")
                    .isEqualTo(before);
            assertThat(bodyOf(after)).containsExactly(new TemplateOpCode.WriteText("leftright"));
            assertThat(bodyOf(before)).isSameAs(body);
            assertThat(((TemplateOpCode.Tracked) after).tag()).isSameAs(TAG);
        }
        assertThat(OpCodeOptimizer.optimize(optimized)).isSameAs(optimized);
    }

    @Test
    void rebuildsOnlyAncestorsOfChangedNestedDecorator() {
        var unchanged = new TemplateOpCode.WriteText("unchanged");
        var nested = new TemplateOpCode.DecoratorBlock(
                CALL, List.of(), false, false, false, false, List.of(COMMENT), "raw", TAG, "{{/helper}}");
        var outer = new TemplateOpCode.DefineBlock("outer", List.of(unchanged, nested), "  ", TAG, "{{/outer}}");
        var program = List.<TemplateOpCode>of(PATH, outer, PATH);
        var optimized = OpCodeOptimizer.optimize(program);
        var updated = (TemplateOpCode.DefineBlock) optimized.get(1);
        assertThat(optimized.getFirst()).isSameAs(PATH);
        assertThat(optimized.getLast()).isSameAs(PATH);
        assertThat(updated.defaultContent().getFirst()).isSameAs(unchanged);
        assertThat(((TemplateOpCode.DecoratorBlock) updated.defaultContent().get(1)).body())
                .isEmpty();
        assertThat(nested.body()).containsExactly(COMMENT);
    }

    private static List<TemplateOpCode> blocks(List<TemplateOpCode> body) {
        return List.of(
                new TemplateOpCode.BranchBlock(
                        CALL,
                        List.of("item"),
                        true,
                        false,
                        true,
                        false,
                        true,
                        false,
                        body,
                        List.of(PATH),
                        "raw",
                        "inverse",
                        "<%",
                        "%>",
                        TAG,
                        "<%/helper%>",
                        true),
                new TemplateOpCode.InvokePartialBlock(
                        "layout", true, null, Map.of(), true, false, false, true, body, TAG, "close"),
                new TemplateOpCode.DefineBlock("title", body, "  ", TAG, "close"),
                new TemplateOpCode.InheritPartial("layout", true, null, Map.of(), body, "  ", TAG, "close"),
                new TemplateOpCode.DecoratorBlock(
                        CALL, List.of("item"), true, false, false, true, body, "raw", TAG, "close"));
    }

    private static List<TemplateOpCode> bodyOf(TemplateOpCode op) {
        return switch (op) {
            case TemplateOpCode.BranchBlock block -> block.truthyBranch();
            case TemplateOpCode.InvokePartialBlock block -> block.defaultBlock();
            case TemplateOpCode.DefineBlock block -> block.defaultContent();
            case TemplateOpCode.InheritPartial block -> block.body();
            case TemplateOpCode.DecoratorBlock block -> block.body();
            default -> throw new AssertionError("Not a block: " + op);
        };
    }
}
