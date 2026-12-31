/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.internal;

import dev.handlebarsjava.parser.HandlebarsErrorReporter;
import dev.handlebarsjava.parser.PathExpression;
import dev.handlebarsjava.parser.TemplateOpCode;
import dev.handlebarsjava.parser.TemplatePolicy;
import dev.handlebarsjava.parser.TemplatePolicy.Feature;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Rejects template constructs that a {@link TemplatePolicy} does not allow. */
public final class PolicyValidator {
    private static final String PARTIAL_BLOCK = "@partial-block";
    /** {@code @root}, also when followed by separators and dots only, like {@code @root/.}. */
    private static final Pattern ROOT_CONTEXT = Pattern.compile("root[./]*");

    private final HandlebarsErrorReporter errors;
    private final TemplatePolicy policy;
    private final Map<String, TemplateOpCode.Arg.SubExpression> dynamicNames;
    private final Set<String> inlinePartials = new HashSet<>();

    public PolicyValidator(
            HandlebarsErrorReporter errors,
            TemplatePolicy policy,
            Map<String, TemplateOpCode.Arg.SubExpression> dynamicNames) {
        this.errors = errors;
        this.policy = policy;
        this.dynamicNames = dynamicNames;
    }

    public void validate(List<TemplateOpCode> program, List<TemplateOpCode.Tag> delimiterChanges) {
        if (!policy.allows(Feature.DELIMITER_CHANGES) && !delimiterChanges.isEmpty()) {
            var tag = delimiterChanges.getFirst();
            throw denied("Delimiter changes are not allowed", tag.source(), tag);
        }
        collectInlinePartials(program);
        check(program);
    }

    private void collectInlinePartials(List<TemplateOpCode> program) {
        for (var op : program) {
            switch (op) {
                case TemplateOpCode.DecoratorBlock b -> {
                    if (b.call().name().equals("inline")
                            && !b.call().positionalArgs().isEmpty()
                            && b.call().positionalArgs().getFirst() instanceof TemplateOpCode.Arg.Literal name) {
                        inlinePartials.add(name.textValue());
                    }
                    collectInlinePartials(b.body());
                }
                case TemplateOpCode.BranchBlock b -> {
                    collectInlinePartials(b.truthyBranch());
                    collectInlinePartials(b.falsyBranch());
                }
                case TemplateOpCode.InvokePartialBlock b -> collectInlinePartials(b.defaultBlock());
                case TemplateOpCode.InheritPartial b -> collectInlinePartials(b.body());
                case TemplateOpCode.DefineBlock b -> collectInlinePartials(b.defaultContent());
                default -> {}
            }
        }
    }

    private void check(List<TemplateOpCode> program) {
        for (var op : program) {
            switch (op) {
                case TemplateOpCode.ResolvePath p -> {
                    output(p.escaped(), p.path(), p.tag());
                    if (isContext(p.path()) && !policy.allows(Feature.CONTEXT_OUTPUT)) {
                        throw denied("Printing the context is not allowed", p.path(), p.tag());
                    }
                }
                case TemplateOpCode.InvokeHelper h -> {
                    output(h.escaped(), h.call().name(), h.tag());
                    helperCall(h.call(), h.tag());
                }
                case TemplateOpCode.BranchBlock b -> {
                    block(b);
                    check(b.truthyBranch());
                    check(b.falsyBranch());
                }
                case TemplateOpCode.DecoratorBlock b -> {
                    decorator(b.call(), b.tag());
                    check(b.body());
                }
                case TemplateOpCode.InvokeDecorator d -> decorator(d.call(), d.tag());
                case TemplateOpCode.InvokePartial p ->
                    partial(p.name(), p.isDynamic(), p.contextArg(), p.hashArgs(), p.tag());
                case TemplateOpCode.InvokePartialBlock b -> {
                    partial(b.name(), b.isDynamic(), b.contextArg(), b.hashArgs(), b.tag());
                    check(b.defaultBlock());
                }
                case TemplateOpCode.InheritPartial b -> {
                    partial(b.name(), b.isDynamic(), b.contextArg(), b.hashArgs(), b.tag());
                    check(b.body());
                }
                case TemplateOpCode.DefineBlock b -> check(b.defaultContent());
                default -> {}
            }
        }
    }

    /** {@code this}, {@code .}, {@code ..} and {@code @root} print a whole context, not a member. */
    private static boolean isContext(String path) {
        var expression = PathExpression.parse(path);
        return expression.data()
                ? ROOT_CONTEXT.matcher(expression.path()).matches()
                : expression.path().isEmpty();
    }

    private void output(boolean escaped, String text, TemplateOpCode.Tag tag) {
        if (!escaped && !policy.allows(Feature.UNESCAPED_OUTPUT)) {
            throw denied("Unescaped output is not allowed", text, tag);
        }
    }

    private void block(TemplateOpCode.BranchBlock block) {
        var call = block.call();
        var name = call.name();
        var hasArguments = !call.positionalArgs().isEmpty() || !call.hashArgs().isEmpty();
        if (name.equals("fragment")) {
            fragment(block.tag());
            helperCall(call, block.tag());
        } else if (policy.allowsHelper(name)) {
            // The result of a block helper is not escaped, and lookup returns a value of the model.
            output(!name.equals("lookup"), name, block.tag());
            helperCall(call, block.tag());
        } else if (!hasArguments && policy.allows(Feature.SECTIONS)) {
            // A plain property section, rendered by blockHelperMissing.
            return;
        } else {
            throw denied(
                    hasArguments ? "Helper '" + name + "' is not allowed" : "Sections are not allowed",
                    name,
                    block.tag());
        }
    }

    private void helperCall(TemplateOpCode.Call call, TemplateOpCode.Tag tag) {
        var name = call.name();
        if (name.equals("fragment")) {
            fragment(tag);
        } else if (!policy.allowsHelper(name)) {
            throw denied("Helper '" + name + "' is not allowed", name, tag);
        }
        arguments(call.positionalArgs(), call.hashArgs(), tag);
    }

    private void fragment(TemplateOpCode.Tag tag) {
        if (!policy.allows(Feature.FRAGMENTS)) {
            throw denied("Fragments are not allowed", "fragment", tag);
        }
    }

    private void decorator(TemplateOpCode.Call call, TemplateOpCode.Tag tag) {
        var inline = call.name().equals("inline");
        if (!policy.allows(inline ? Feature.INLINE_PARTIALS : Feature.DECORATORS)) {
            throw denied(inline ? "Inline partials are not allowed" : "Decorators are not allowed", call.name(), tag);
        }
        arguments(call.positionalArgs(), call.hashArgs(), tag);
    }

    private void partial(
            String name,
            boolean dynamic,
            TemplateOpCode.Arg context,
            Map<String, TemplateOpCode.Arg> hash,
            TemplateOpCode.Tag tag) {
        if (!policy.allows(Feature.PARTIALS)) {
            throw denied("Partials are not allowed", name, tag);
        }
        if (dynamic) {
            if (!policy.allows(Feature.DYNAMIC_PARTIALS)) {
                throw denied("Dynamic partials are not allowed", name, tag);
            }
            var expression = dynamicNames.get(name);
            var call = expression.call();
            if (!call.positionalArgs().isEmpty() || !call.hashArgs().isEmpty()) {
                if (!policy.allowsHelper(call.name())) {
                    throw denied("Helper '" + call.name() + "' is not allowed", name, tag);
                }
                arguments(call.positionalArgs(), call.hashArgs(), tag);
            }
        } else if (!name.equals(PARTIAL_BLOCK) && !inlinePartials.contains(name) && !policy.allowsPartial(name)) {
            throw denied("Partial '" + name + "' is not allowed", name, tag);
        }
        if (context != null) argument(context, tag);
        hash.values().forEach(value -> argument(value, tag));
    }

    private void arguments(
            List<TemplateOpCode.Arg> positional, Map<String, TemplateOpCode.Arg> hash, TemplateOpCode.Tag tag) {
        positional.forEach(arg -> argument(arg, tag));
        hash.values().forEach(arg -> argument(arg, tag));
    }

    private void argument(TemplateOpCode.Arg arg, TemplateOpCode.Tag tag) {
        if (arg instanceof TemplateOpCode.Arg.SubExpression sub) {
            if (!policy.allows(Feature.SUBEXPRESSIONS)) {
                throw errors.createSourceException(
                        "Subexpressions are not allowed by the template policy", sub.symbol());
            }
            var name = sub.call().name();
            if (!policy.allowsHelper(name)) {
                throw errors.createSourceException(
                        "Helper '" + name + "' is not allowed by the template policy", sub.symbol());
            }
            arguments(sub.call().positionalArgs(), sub.call().hashArgs(), tag);
        }
    }

    private RuntimeException denied(String message, String text, TemplateOpCode.Tag tag) {
        return errors.createSourceException(message + " by the template policy", text, tag.line(), tag.column());
    }
}
