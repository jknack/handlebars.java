/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.internal;

import dev.handlebarsjava.parser.TemplateOpCode;
import java.util.ArrayList;
import java.util.List;

public class OpCodeOptimizer {

    public static List<TemplateOpCode> optimize(List<TemplateOpCode> rawInstructions) {
        if (rawInstructions == null || rawInstructions.isEmpty()) {
            return rawInstructions;
        }

        List<TemplateOpCode> optimized = null;
        for (int i = 0; i < rawInstructions.size(); ) {
            var original = rawInstructions.get(i);
            var op = original;
            int next = i + 1;
            boolean removed = false;
            if (op instanceof TemplateOpCode.WriteText text) {
                TemplateOpCode.WriteText first = text.content().isEmpty() ? null : text;
                StringBuilder merged = null;
                while (next < rawInstructions.size()) {
                    var following = rawInstructions.get(next);
                    if (following instanceof TemplateOpCode.WriteText followingText) {
                        if (!followingText.content().isEmpty()) {
                            if (first == null) {
                                first = followingText;
                            } else {
                                if (merged == null) merged = new StringBuilder(first.content());
                                merged.append(followingText.content());
                            }
                        }
                    } else if (!(following instanceof TemplateOpCode.Comment
                            || following instanceof TemplateOpCode.SetDelimiter)) {
                        break;
                    }
                    next++;
                }
                removed = first == null;
                op = merged == null ? first : new TemplateOpCode.WriteText(merged.toString());
            } else if (op instanceof TemplateOpCode.Comment || op instanceof TemplateOpCode.SetDelimiter) {
                removed = true;
            } else {
                op = optimizeBlock(op);
            }
            if (optimized == null && (removed || op != original || next != i + 1)) {
                optimized = new ArrayList<>(rawInstructions.size());
                for (int prefix = 0; prefix < i; prefix++) {
                    optimized.add(rawInstructions.get(prefix));
                }
            }
            if (optimized != null && !removed) {
                optimized.add(op);
            }
            i = next;
        }
        return optimized == null ? rawInstructions : optimized;
    }

    private static TemplateOpCode optimizeBlock(TemplateOpCode op) {
        return switch (op) {
            case TemplateOpCode.BranchBlock block -> {
                var truthy = optimize(block.truthyBranch());
                var falsy = optimize(block.falsyBranch());
                yield truthy == block.truthyBranch() && falsy == block.falsyBranch()
                        ? block
                        : block.withBranches(truthy, falsy);
            }
            case TemplateOpCode.InvokePartialBlock block -> {
                var body = optimize(block.defaultBlock());
                yield body == block.defaultBlock() ? block : block.withDefaultBlock(body);
            }
            case TemplateOpCode.DefineBlock block -> {
                var body = optimize(block.defaultContent());
                yield body == block.defaultContent() ? block : block.withDefaultContent(body);
            }
            case TemplateOpCode.InheritPartial block -> {
                var body = optimize(block.body());
                yield body == block.body() ? block : block.withBody(body);
            }
            case TemplateOpCode.DecoratorBlock block -> {
                var body = optimize(block.body());
                yield body == block.body() ? block : block.withBody(body);
            }
            case null, default -> op;
        };
    }
}
