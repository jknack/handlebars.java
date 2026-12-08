/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.internal;

import dev.handlebarsjava.parser.HandlebarsErrorReporter;
import dev.handlebarsjava.parser.TemplateOpCode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Validates template structure before either backend prepares executable code. */
public final class OpCodeValidator {
    private final HandlebarsErrorReporter errors;
    private final Map<String, TemplateOpCode.Arg.SubExpression> dynamicNames;
    private final Map<String, TemplateOpCode.Tracked> fragments = new LinkedHashMap<>();

    public OpCodeValidator(HandlebarsErrorReporter errors, Map<String, TemplateOpCode.Arg.SubExpression> dynamicNames) {
        this.errors = errors;
        this.dynamicNames = dynamicNames;
    }

    public void validate(List<TemplateOpCode> program) {
        for (var op : program) {
            switch (op) {
                case TemplateOpCode.InvokeHelper h -> {
                    helper(h);
                    call(h.call().name(), h.call().positionalArgs(), h.call().hashArgs());
                }
                case TemplateOpCode.ResolvePath h -> call(new TemplateOpCode.Call(h.path(), List.of(), Map.of()), h);
                case TemplateOpCode.BranchBlock b -> {
                    call(b.call().name(), b.call().positionalArgs(), b.call().hashArgs());
                    block(b);
                    validate(b.truthyBranch());
                    validate(b.falsyBranch());
                }
                case TemplateOpCode.DecoratorBlock b -> {
                    call(null, b.call().positionalArgs(), b.call().hashArgs());
                    if (b.call().name().equals("inline")) {
                        exactlyOne(b.call().name(), b.call().positionalArgs(), b);
                        requireLiteral(
                                b.call().positionalArgs().getFirst(),
                                "'#inline' requires a string literal as a partial name");
                    }
                    validate(b.body());
                }
                case TemplateOpCode.InvokeDecorator d ->
                    call(null, d.call().positionalArgs(), d.call().hashArgs());
                case TemplateOpCode.InvokePartial p -> partial(p.name(), p.isDynamic(), p.contextArg(), p.hashArgs());
                case TemplateOpCode.InvokePartialBlock b -> {
                    partial(b.name(), b.isDynamic(), b.contextArg(), b.hashArgs());
                    validate(b.defaultBlock());
                }
                case TemplateOpCode.InheritPartial b -> {
                    partial(b.name(), b.isDynamic(), b.contextArg(), b.hashArgs());
                    validate(b.body());
                }
                case TemplateOpCode.DefineBlock b -> validate(b.defaultContent());
                default -> {}
            }
        }
    }

    private void helper(TemplateOpCode.InvokeHelper helper) {
        call(helper.call(), helper);
    }

    private void block(TemplateOpCode.BranchBlock block) {
        call(block.call(), block);
    }

    private void call(TemplateOpCode.Call call, TemplateOpCode.Tracked location) {
        var name = call.name();
        var args = call.positionalArgs();
        int count = args.size();
        switch (name) {
            case "if", "unless", "with", "each", "fragment" -> {
                if (name.equals("each") && count == 0) {
                    throw errors.createSourceException(
                            "Must pass iterator to '#each'",
                            name,
                            location.tag().line(),
                            location.tag().column());
                }
                exactlyOne(name, args, location);
                if (name.equals("fragment")) {
                    var first = args.getFirst();
                    requireLiteral(first, "'#fragment' requires a string literal argument");
                    var fragmentName = String.valueOf(((TemplateOpCode.Arg.Literal) first).value());
                    var previous = fragments.putIfAbsent(fragmentName, location);
                    if (previous != null) {
                        throw errors.createSourceException(
                                String.format(
                                        "Duplicate fragment '%s'. It was previously defined at [%d,%d]",
                                        fragmentName,
                                        previous.tag().line(),
                                        previous.tag().column()),
                                first.symbol());
                    }
                }
            }
            case "lookup" -> {
                if (count != 2) {
                    throw errors.createSourceException(
                            "'#lookup' requires exactly two arguments",
                            name,
                            location.tag().line(),
                            location.tag().column());
                }
            }
            case "eq", "neq", "lt", "lte", "gt", "gte", "and", "or" -> {
                if (count < 2) {
                    throw errors.createSourceException(
                            String.format("Operator '%s' requires at least two arguments.", name),
                            name,
                            location.tag().line(),
                            location.tag().column());
                }
            }
            case "not" -> {
                if (count == 0) {
                    throw errors.createSourceException(
                            "'#not' requires at least one argument",
                            name,
                            location.tag().line(),
                            location.tag().column());
                }
            }
            default -> {}
        }
    }

    private void exactlyOne(String name, List<TemplateOpCode.Arg> args, TemplateOpCode.Tracked tag) {
        if (args.size() != 1) {
            var message = String.format("'#%s' requires exactly one argument", name);
            throw args.isEmpty()
                    ? errors.createSourceException(
                            message, name, tag.tag().line(), tag.tag().column())
                    : errors.createSourceException(message, args.get(1).symbol());
        }
    }

    private void requireLiteral(TemplateOpCode.Arg arg, String message) {
        if (!(arg instanceof TemplateOpCode.Arg.Literal)) {
            throw errors.createSourceException(message, arg.symbol());
        }
    }

    private void call(String name, List<TemplateOpCode.Arg> args, Map<String, TemplateOpCode.Arg> hash) {
        if (("this".equals(name) || ".".equals(name)) && (!args.isEmpty() || !hash.isEmpty())) {
            var first = args.isEmpty() ? hash.values().iterator().next() : args.getFirst();
            throw errors.createSourceException(
                    String.format("Cannot pass arguments to context reference '%s'", name), first.symbol());
        }
        args.forEach(this::argument);
        hash.values().forEach(this::argument);
    }

    private void argument(TemplateOpCode.Arg arg) {
        if (arg instanceof TemplateOpCode.Arg.SubExpression s) {
            call(s.call().name(), s.call().positionalArgs(), s.call().hashArgs());
        }
    }

    private void partial(
            String name, boolean dynamic, TemplateOpCode.Arg context, Map<String, TemplateOpCode.Arg> hash) {
        if (dynamic) argument(dynamicNames.get(name));
        argument(context);
        hash.values().forEach(this::argument);
    }
}
