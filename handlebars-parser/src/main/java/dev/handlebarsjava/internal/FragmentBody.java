/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.internal;

import dev.handlebarsjava.parser.TemplateOpCode;
import java.util.ArrayList;
import java.util.List;

/** Shared whitespace normalization for separately rendered fragments. */
final class FragmentBody {
    private FragmentBody() {}

    public static List<TemplateOpCode> clean(List<TemplateOpCode> program) {
        if (program.isEmpty()) return program;
        int indent = minIndent(program, Integer.MAX_VALUE, new boolean[] {true});
        var result = unindent(program, indent == Integer.MAX_VALUE ? 0 : indent, new boolean[] {true});
        if (result.getFirst() instanceof TemplateOpCode.WriteText text) {
            result.set(0, new TemplateOpCode.WriteText(text.content().stripLeading()));
        }
        if (result.getLast() instanceof TemplateOpCode.WriteText text) {
            result.set(
                    result.size() - 1,
                    new TemplateOpCode.WriteText(text.content().stripTrailing()));
        }
        return result;
    }

    private static int minIndent(List<TemplateOpCode> program, int min, boolean[] lineStart) {
        for (var op : program) {
            if (op instanceof TemplateOpCode.WriteText text) {
                var content = text.content();
                for (int i = 0; i < content.length(); ) {
                    if (lineStart[0]) {
                        int indent = 0;
                        while (i + indent < content.length() && isIndent(content.charAt(i + indent))) indent++;
                        int end = i + indent;
                        if (end < content.length() && content.charAt(end) != '\n' && content.charAt(end) != '\r') {
                            min = Math.min(min, indent);
                        }
                        i = end;
                        lineStart[0] = false;
                    }
                    if (i < content.length()) {
                        if (content.charAt(i) == '\n') lineStart[0] = true;
                        i++;
                    }
                }
            } else {
                switch (op) {
                    case TemplateOpCode.BranchBlock b -> {
                        var truthy = new boolean[] {lineStart[0]};
                        var falsy = new boolean[] {lineStart[0]};
                        min = minIndent(b.truthyBranch(), min, truthy);
                        min = minIndent(b.falsyBranch(), min, falsy);
                        lineStart[0] = truthy[0] && falsy[0];
                    }
                    case TemplateOpCode.DefineBlock b -> min = minIndent(b.defaultContent(), min, lineStart);
                    case TemplateOpCode.DecoratorBlock b -> min = minIndent(b.body(), min, lineStart);
                    case TemplateOpCode.InheritPartial b -> min = minIndent(b.body(), min, lineStart);
                    case TemplateOpCode.InvokePartialBlock b -> min = minIndent(b.defaultBlock(), min, lineStart);
                    default -> {
                        if (emitsText(op)) lineStart[0] = false;
                    }
                }
            }
        }
        return min;
    }

    private static List<TemplateOpCode> unindent(List<TemplateOpCode> program, int indent, boolean[] lineStart) {
        var result = new ArrayList<TemplateOpCode>(program.size());
        for (var op : program) {
            if (op instanceof TemplateOpCode.WriteText text) {
                var content = text.content();
                var cleaned = new StringBuilder();
                for (int i = 0; i < content.length(); ) {
                    if (lineStart[0]) {
                        int removed = 0;
                        while (removed < indent && i < content.length() && isIndent(content.charAt(i))) {
                            i++;
                            removed++;
                        }
                        lineStart[0] = false;
                    }
                    if (i < content.length()) {
                        char c = content.charAt(i++);
                        cleaned.append(c);
                        if (c == '\n') lineStart[0] = true;
                    }
                }
                result.add(new TemplateOpCode.WriteText(cleaned.toString()));
            } else {
                result.add(
                        switch (op) {
                            case TemplateOpCode.BranchBlock b -> {
                                var truthy = new boolean[] {lineStart[0]};
                                var falsy = new boolean[] {lineStart[0]};
                                var t = unindent(b.truthyBranch(), indent, truthy);
                                var f = unindent(b.falsyBranch(), indent, falsy);
                                lineStart[0] = truthy[0] && falsy[0];
                                yield b.withBranches(t, f);
                            }
                            case TemplateOpCode.DefineBlock b ->
                                b.withDefaultContent(unindent(b.defaultContent(), indent, lineStart));
                            case TemplateOpCode.DecoratorBlock b -> b.withBody(unindent(b.body(), indent, lineStart));
                            case TemplateOpCode.InheritPartial b -> b.withBody(unindent(b.body(), indent, lineStart));
                            case TemplateOpCode.InvokePartialBlock b ->
                                b.withDefaultBlock(unindent(b.defaultBlock(), indent, lineStart));
                            default -> {
                                if (emitsText(op)) lineStart[0] = false;
                                yield op;
                            }
                        });
            }
        }
        return result;
    }

    private static boolean isIndent(char c) {
        return c == ' ' || c == '\t';
    }

    private static boolean emitsText(TemplateOpCode op) {
        return op instanceof TemplateOpCode.ResolvePath
                || op instanceof TemplateOpCode.InvokeHelper
                || op instanceof TemplateOpCode.InvokePartial;
    }
}
