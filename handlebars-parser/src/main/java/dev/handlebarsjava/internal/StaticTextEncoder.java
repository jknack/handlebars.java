/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.internal;

import dev.handlebarsjava.parser.TemplateOpCode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Converts parser-only text instructions to immutable UTF-8 output instructions. */
public final class StaticTextEncoder {
    public record Result(List<TemplateOpCode> instructions, Map<String, List<TemplateOpCode>> fragments) {
        public Result {
            instructions = List.copyOf(instructions);
            fragments = Map.copyOf(fragments);
        }
    }

    private final Map<String, List<TemplateOpCode>> fragments = new LinkedHashMap<>();

    private StaticTextEncoder() {}

    public static Result encode(List<TemplateOpCode> instructions) {
        var encoder = new StaticTextEncoder();
        return new Result(encoder.encodeProgram(instructions, true), encoder.fragments);
    }

    private List<TemplateOpCode> encodeProgram(List<TemplateOpCode> program, boolean collectFragments) {
        var encoded = new ArrayList<TemplateOpCode>(program.size());
        for (var op : program) {
            encoded.add(encode(op, collectFragments));
        }
        return List.copyOf(encoded);
    }

    private TemplateOpCode encode(TemplateOpCode op, boolean collectFragments) {
        return switch (op) {
            case TemplateOpCode.WriteText text -> TemplateOpCode.WriteStatic.fromText(text.content());
            case TemplateOpCode.BranchBlock b -> {
                var truthy = encodeProgram(b.truthyBranch(), collectFragments);
                var falsy = encodeProgram(b.falsyBranch(), collectFragments);
                if (collectFragments && b.call().name().equals("fragment")) {
                    var name = String.valueOf(((TemplateOpCode.Arg.Literal)
                                    b.call().positionalArgs().getFirst())
                            .value());
                    var cleaned = FragmentBody.clean(b.truthyBranch());
                    fragments.put(name, encodeProgram(cleaned, false));
                }
                yield b.withBranches(truthy, falsy);
            }
            case TemplateOpCode.DefineBlock b ->
                b.withDefaultContent(encodeProgram(b.defaultContent(), collectFragments));
            case TemplateOpCode.DecoratorBlock b -> b.withBody(encodeProgram(b.body(), collectFragments));
            case TemplateOpCode.InheritPartial b -> b.withBody(encodeProgram(b.body(), collectFragments));
            case TemplateOpCode.InvokePartialBlock b ->
                b.withDefaultBlock(encodeProgram(b.defaultBlock(), collectFragments));
            default -> op;
        };
    }
}
