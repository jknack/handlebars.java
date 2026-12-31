/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.internal.runtime;

import static dev.handlebarsjava.parser.PathExpression.isSimpleId;
import static dev.handlebarsjava.parser.PathExpression.lastSeparator;

import dev.handlebarsjava.*;
import dev.handlebarsjava.ast.TemplateNode;
import dev.handlebarsjava.buffer.StaticText;
import dev.handlebarsjava.lookup.PropertyLookup;
import dev.handlebarsjava.lookup.ReflectionCache;
import dev.handlebarsjava.parser.*;
import dev.handlebarsjava.runtime.Lambda;
import java.util.*;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/** An interpreted instruction tree; all evaluation state belongs to an individual render. */
public final class RuntimeTemplate implements ExecutableTemplate<Object> {
    private static final Object[] NO_ARGUMENTS = new Object[0];
    private static final TemplateBlock[] NO_BLOCKS = new TemplateBlock[0];
    private static final Object NO_HELPER = new Object();

    private record ResolvedPath(PathExpression expression, String[] segments, int helperIndex) {}

    private record CallSite(
            String name, int helperIndex, String path, String targetPath, String methodName, boolean methodCandidate) {}

    /** Remembers the model-method overloads for the first target class seen at a call site. */
    private static final class MethodCache {
        private record Entry(Class<?> type, ReflectionCache.Invoker @Nullable [] candidates) {}

        // Benign race: entries are immutable and safely published through final fields.
        private @Nullable Entry entry;

        private ReflectionCache.Invoker @Nullable [] candidates(Class<?> type, String methodName) {
            var cached = entry;
            if (cached != null && cached.type() == type) {
                return cached.candidates();
            }
            var candidates = ReflectionCache.of(type).invokers().get(methodName);
            if (cached == null) {
                entry = new Entry(type, candidates);
            }
            return candidates;
        }
    }

    @FunctionalInterface
    private interface Operation {
        void execute(Evaluation evaluation, @Nullable Object context);
    }

    @FunctionalInterface
    private interface Expression {
        @Nullable
        Object evaluate(Evaluation evaluation, @Nullable Object context, Set<String> params, boolean relaxed);
    }

    @FunctionalInterface
    private interface PathResolver {
        @Nullable
        Object resolve(Evaluation evaluation, @Nullable Object context, boolean relaxed);
    }

    private record HashArgument(String name, Expression expression) {}

    private record PreparedCall(
            CallSite site,
            PathResolver path,
            PathResolver targetPath,
            Expression[] arguments,
            HashArgument[] hash,
            boolean hasArgs,
            boolean contextPath,
            boolean relaxedArguments,
            boolean blockParam,
            boolean modelMethod,
            MethodCache methods) {}

    private record Instruction(boolean tracked, String tag, int line, int column, Operation operation) {
        private static Instruction create(TemplateOpCode op, Operation operation) {
            return op instanceof TemplateOpCode.Tracked trace
                    ? new Instruction(
                            true,
                            trace.tag().source(),
                            trace.tag().line(),
                            trace.tag().column(),
                            operation)
                    : new Instruction(false, null, 0, 0, operation);
        }
    }

    private record Program(Instruction[] decorators, Instruction[] body) {}

    private record Block(
            int index, Program program, String source, String[] names, TemplateOpCode.WriteStatic staticText) {}

    private final String templateName;
    private final String source;
    private final @Nullable TemplateNode ast;
    private final Program program;
    private final Set<CompilerOption> options;
    private final boolean strict;
    private final boolean compat;
    private final boolean knownHelpersOnly;
    private final TemplatePolicy policy;
    private final boolean modelMethods;
    private final Map<String, Program> fragments;
    private final String[] helperNames;
    private final int missingHelperIndex;
    private final int blockCount;

    public RuntimeTemplate(ParsedTemplate result, Set<CompilerOption> options) {
        this(result, options, TemplatePolicy.trusted());
    }

    public RuntimeTemplate(ParsedTemplate result, Set<CompilerOption> options, TemplatePolicy policy) {
        this(result, options, policy, Set.of());
    }

    private RuntimeTemplate(
            ParsedTemplate result, Set<CompilerOption> options, TemplatePolicy policy, Set<String> params) {
        this.policy = policy;
        this.modelMethods = policy.allows(TemplatePolicy.Feature.MODEL_METHODS);
        this.options = Set.copyOf(options);
        this.strict = this.options.contains(CompilerOption.STRICT);
        this.compat = this.options.contains(CompilerOption.COMPAT);
        this.knownHelpersOnly = this.options.contains(CompilerOption.KNOWN_HELPERS_ONLY);
        this.templateName = result.templateName();
        this.ast = this.options.contains(CompilerOption.GENERATE_AST)
                ? Objects.requireNonNull(result.ast(), "GENERATE_AST requires a parsed ast")
                : null;
        this.source = this.options.contains(CompilerOption.KEEP_SOURCE)
                ? result.errorReporter().getTemplateSource()
                : null;
        var preparation = new Preparation(result.dynamicNames());
        this.program = preparation.program(result.instructions(), params);
        var fragments = new HashMap<String, Program>();
        result.fragments().forEach((name, body) -> fragments.put(name, preparation.program(body, Set.of())));
        this.fragments = fragments;
        preparation.helperIndex("helperMissing");
        this.helperNames = preparation.helpers.keySet().toArray(String[]::new);
        this.missingHelperIndex = preparation.helpers.get("helperMissing");
        this.blockCount = preparation.blockCount;
    }

    @Override
    public void render(@NonNull RenderSession session, @Nullable Object context) {
        var engine = (RenderContext) session;
        render(engine, context, program);
    }

    @Override
    public void renderFragment(@NonNull String fragment, @NonNull RenderSession session, @Nullable Object context) {
        var engine = (RenderContext) session;
        var block = fragments.get(fragment);
        if (block == null) {
            throw TemplateException.fragmentNotFound(templateName, fragment);
        }
        render(engine, context, block);
    }

    private void render(RenderContext engine, @Nullable Object context, Program program) {
        engine.pushFrame(context);
        try {
            new Evaluation(engine).execute(program, context);
        } finally {
            engine.popFrame();
        }
    }

    @Override
    public String toString() {
        return templateName;
    }

    @Override
    public String getName() {
        return templateName;
    }

    @Override
    public @Nullable String getSource() {
        return source;
    }

    @Override
    public @Nullable TemplateNode ast() {
        return ast;
    }

    private final class Preparation {
        private final Map<String, TemplateOpCode.Arg.SubExpression> dynamicNames;
        private final Map<String, ResolvedPath> paths = new HashMap<>();
        private final Map<ResolverKey, PathResolver> resolvers = new HashMap<>();
        private final Map<String, CallSite> calls = new HashMap<>();
        private final Map<String, Integer> helpers = new LinkedHashMap<>();
        private int blockCount;

        private record ResolverKey(String name, Set<String> params, boolean helpers) {}

        private Preparation(Map<String, TemplateOpCode.Arg.SubExpression> dynamicNames) {
            this.dynamicNames = dynamicNames;
        }

        private Program program(List<TemplateOpCode> program, Set<String> params) {
            var decorators = new ArrayList<Instruction>();
            var body = new ArrayList<Instruction>();
            int last = program.size() - 1;
            while (last >= 0 && !emitsOutput(program.get(last))) last--;
            for (int i = 0; i < program.size(); i++) {
                var op = program.get(i);
                if (op instanceof TemplateOpCode.Comment || op instanceof TemplateOpCode.SetDelimiter) {
                    continue;
                }
                var instruction = Instruction.create(op, operation(op, params, i == last));
                if (op instanceof TemplateOpCode.InvokeDecorator || op instanceof TemplateOpCode.DecoratorBlock) {
                    decorators.add(instruction);
                } else {
                    body.add(instruction);
                }
            }
            return new Program(decorators.toArray(Instruction[]::new), body.toArray(Instruction[]::new));
        }

        private Operation operation(TemplateOpCode op, Set<String> params, boolean last) {
            return switch (op) {
                case TemplateOpCode.WriteStatic text -> (evaluation, context) -> evaluation.writeStatic(text, last);
                case TemplateOpCode.ResolvePath p -> {
                    var path = resolver(p.path(), params, true);
                    yield (evaluation, context) -> evaluation.write(
                            evaluation.interpolation(path.resolve(evaluation, context, false), context, params),
                            p.escaped());
                }
                case TemplateOpCode.InvokeHelper h -> {
                    var call = call(
                            h.call().name(), h.call().positionalArgs(), h.call().hashArgs(), params);
                    yield (evaluation, context) -> evaluation.write(
                            evaluation.interpolation(
                                    evaluation.helper(call, context, params, null, null, false, null), context, params),
                            h.escaped());
                }
                case TemplateOpCode.BranchBlock b -> {
                    if (b.call().name().equals("fragment")) {
                        var body = program(b.truthyBranch(), params);
                        yield (evaluation, context) -> evaluation.execute(body, context);
                    }
                    var call = call(
                            b.call().name(), b.call().positionalArgs(), b.call().hashArgs(), params);
                    var fn = block(b.truthyBranch(), b.rawSectionBody(), b.blockParams(), params);
                    var inverse = block(b.falsyBranch(), b.rawInverseBody(), List.of(), params);
                    yield (evaluation, context) -> evaluation.engine.writeBlockResult(evaluation.helper(
                            call, context, params, evaluation.block(fn), evaluation.block(inverse), false, b));
                }
                case TemplateOpCode.InvokePartial p -> {
                    var name = partialName(p.name(), p.isDynamic(), params);
                    var model = partialContext(p.contextArg(), true, params);
                    var hash = hash(p.hashArgs(), params);
                    var indent = indent(p.indent());
                    yield (evaluation, context) -> evaluation.engine.invokePartial(
                            name.evaluate(evaluation, context, params, false),
                            model.evaluate(evaluation, context, params, false),
                            evaluation.hash(hash, context, params),
                            indent);
                }
                case TemplateOpCode.InvokePartialBlock p ->
                    partialBlock(p.name(), p.isDynamic(), p.contextArg(), p.hashArgs(), p.defaultBlock(), null, params);
                case TemplateOpCode.InheritPartial p ->
                    partialBlock(p.name(), p.isDynamic(), p.contextArg(), p.hashArgs(), p.body(), p.indent(), params);
                case TemplateOpCode.DefineBlock b -> {
                    var body = program(b.defaultContent(), params);
                    var localIndent = indent(b.indent());
                    yield (evaluation, context) -> {
                        var engine = evaluation.engine;
                        var previousIndent = engine.getIndent();
                        if (localIndent != null) {
                            engine.write(localIndent);
                            engine.setIndent(combine(previousIndent, localIndent));
                        }
                        try {
                            var override = engine.findInlinePartial(b.name());
                            if (override == null) {
                                override = engine.getOverrideBlock(b.name());
                            }
                            if (override instanceof TemplateBlock block) {
                                evaluation.engine.renderBlock(block, context);
                            } else {
                                evaluation.execute(body, context);
                            }
                        } finally {
                            engine.setIndent(previousIndent);
                        }
                    };
                }
                case TemplateOpCode.InvokeDecorator d -> {
                    var call = call(
                            d.call().name(), d.call().positionalArgs(), d.call().hashArgs(), params);
                    yield (evaluation, context) -> evaluation.engine.invokeDecorator(
                            d.call().name(),
                            new Options(
                                    evaluation.engine,
                                    d.call().name(),
                                    context,
                                    evaluation.arguments(call.arguments(), context, params, false),
                                    evaluation.hash(call.hash(), context, params),
                                    TemplateBlock.NOOP,
                                    TemplateBlock.NOOP,
                                    false));
                }
                case TemplateOpCode.DecoratorBlock d -> {
                    var fn = block(d.body(), d.rawBody(), d.blockParams(), params);
                    if (d.call().name().equals("inline")) {
                        var name = ((TemplateOpCode.Arg.Literal)
                                        d.call().positionalArgs().getFirst())
                                .value()
                                .toString();
                        yield (evaluation, context) ->
                                evaluation.engine.registerInlinePartial(name, evaluation.block(fn));
                    }
                    var call = call(
                            d.call().name(), d.call().positionalArgs(), d.call().hashArgs(), params);
                    yield (evaluation, context) -> evaluation.engine.invokeDecorator(
                            d.call().name(),
                            new Options(
                                    evaluation.engine,
                                    d.call().name(),
                                    context,
                                    evaluation.arguments(call.arguments(), context, params, false),
                                    evaluation.hash(call.hash(), context, params),
                                    evaluation.block(fn),
                                    TemplateBlock.NOOP,
                                    true));
                }
                case TemplateOpCode.WriteText ignored ->
                    throw new IllegalStateException("Parser text must be encoded before runtime execution");
                case TemplateOpCode.Comment ignored -> throw new IllegalStateException("Comment requires no execution");
                case TemplateOpCode.SetDelimiter ignored ->
                    throw new IllegalStateException("Delimiter requires no execution");
            };
        }

        private @Nullable Block block(
                List<TemplateOpCode> body, String source, List<String> names, Set<String> params) {
            if (body.isEmpty()) {
                return null;
            }
            Set<String> visible;
            if (names.isEmpty()) {
                visible = params;
            } else {
                var combined = new HashSet<>(params);
                combined.addAll(names);
                visible = combined;
            }
            var staticText = TemplateOpCode.WriteStatic.fromProgram(body);
            return new Block(
                    blockCount++,
                    staticText == null ? program(body, visible) : null,
                    options.contains(CompilerOption.KEEP_SOURCE) || options.contains(CompilerOption.KEEP_BLOCK_SOURCE)
                            ? source
                            : templateName,
                    names.toArray(String[]::new),
                    staticText);
        }

        private ResolvedPath path(String name) {
            return paths.computeIfAbsent(name, path -> {
                var expression = PathExpression.parse(path);
                var segments = PathExpression.segments(expression.path()).stream()
                        .map(PathExpression::stripBrackets)
                        .toArray(String[]::new);
                boolean simple = !expression.explicitlyContextBound()
                        && segments.length == 1
                        && !expression.path().startsWith("[");
                return new ResolvedPath(expression, segments, simple ? helperIndex(segments[0]) : -1);
            });
        }

        private int helperIndex(String name) {
            return helpers.computeIfAbsent(name, ignored -> helpers.size());
        }

        private PathResolver resolver(String name, Set<String> params, boolean allowHelpers) {
            return resolvers.computeIfAbsent(new ResolverKey(name, params, allowHelpers), key -> {
                var resolved = path(key.name());
                var expression = resolved.expression();
                var segments = resolved.segments();
                int depth = expression.depth();
                if (segments.length == 0) {
                    return depth == 0
                            ? (evaluation, context, relaxed) -> context
                            : (evaluation, context, relaxed) -> evaluation.engine.parent(depth);
                }
                var root = segments[0];
                boolean data = expression.data();
                boolean explicit = expression.explicitlyContextBound();
                boolean blockParam = !explicit && key.params().contains(root);
                boolean helper = key.helpers() && resolved.helperIndex() >= 0;
                int helperIndex = resolved.helperIndex();
                boolean compatibilityLookup = compat && !explicit && !data && !blockParam;
                boolean leaf = segments.length == 1;
                if (leaf && blockParam) {
                    return (evaluation, context, relaxed) -> evaluation.engine.blockParam(root);
                }
                if (leaf && data) {
                    return (evaluation, context, relaxed) -> evaluation.engine.data(
                            depth, root, strict && !relaxed ? PropertyLookup.STRICT : PropertyLookup.DEFAULT);
                }
                return (evaluation, context, relaxed) -> {
                    var mode = strict && !relaxed ? PropertyLookup.STRICT : PropertyLookup.DEFAULT;
                    Object value;
                    if (blockParam) {
                        value = evaluation.engine.blockParam(root);
                    } else if (data) {
                        value = evaluation.engine.data(depth, root, mode);
                    } else {
                        if (helper && evaluation.helper(helperIndex) != null) {
                            return evaluation.invokeHelper(
                                    helperIndex,
                                    new Options(
                                            evaluation.engine,
                                            root,
                                            context,
                                            NO_ARGUMENTS,
                                            Map.of(),
                                            TemplateBlock.NOOP,
                                            TemplateBlock.NOOP,
                                            false));
                        }
                        var scope = depth == 0 ? context : evaluation.engine.parent(depth);
                        value = compatibilityLookup
                                ? evaluation.engine.lookupCompat(scope, root, mode)
                                : evaluation.engine.lookupProperty(scope, root, mode);
                        if (leaf && helper) {
                            return value == null
                                            && evaluation.helper(missingHelperIndex) != null
                                            && !strict
                                            && !knownHelpersOnly
                                    ? evaluation.invokeHelper(
                                            missingHelperIndex,
                                            new Options(
                                                    evaluation.engine,
                                                    root,
                                                    context,
                                                    null,
                                                    null,
                                                    TemplateBlock.NOOP,
                                                    TemplateBlock.NOOP,
                                                    false))
                                    : value;
                        }
                        if (helper
                                && value == null
                                && evaluation.helper(missingHelperIndex) != null
                                && !strict
                                && !knownHelpersOnly) {
                            return evaluation.invokeHelper(
                                    missingHelperIndex,
                                    new Options(
                                            evaluation.engine,
                                            root,
                                            context,
                                            null,
                                            null,
                                            TemplateBlock.NOOP,
                                            TemplateBlock.NOOP,
                                            false));
                        }
                    }
                    return leaf ? value : evaluation.properties(value, segments, 1, mode);
                };
            });
        }

        private CallSite callSite(String name) {
            return calls.computeIfAbsent(name, call -> {
                int split = lastSeparator(call);
                var methodName = call.substring(split + 1);
                return new CallSite(
                        call,
                        isSimpleId(call) || PathExpression.isNamespacedHelperId(call) ? helperIndex(call) : -1,
                        call,
                        split < 0 ? null : call.substring(0, split),
                        methodName,
                        !methodName.isEmpty() && !methodName.startsWith("[") && !methodName.startsWith("@"));
            });
        }

        private PreparedCall call(
                String name, List<TemplateOpCode.Arg> args, Map<String, TemplateOpCode.Arg> hash, Set<String> params) {
            var site = callSite(name);
            var arguments = args.stream().map(arg -> argument(arg, params)).toArray(Expression[]::new);
            var hashArguments = hash(hash, params);
            boolean blockParam = params.contains(name);
            return new PreparedCall(
                    site,
                    resolver(site.path(), params, false),
                    site.targetPath() == null ? null : resolver(site.targetPath(), params, false),
                    arguments,
                    hashArguments,
                    arguments.length > 0 || hashArguments.length > 0,
                    site.helperIndex() < 0,
                    name.equals("unless"),
                    blockParam,
                    modelMethods
                            && site.methodCandidate()
                            && !(site.targetPath() == null && blockParam)
                            && !PathExpression.isNamespacedHelperId(name),
                    new MethodCache());
        }

        private Expression argument(TemplateOpCode.Arg arg, Set<String> params) {
            return switch (arg) {
                case TemplateOpCode.Arg.Path p -> {
                    var path = resolver(p.name(), params, false);
                    yield (evaluation, context, currentParams, relaxed) -> path.resolve(evaluation, context, relaxed);
                }
                case TemplateOpCode.Arg.Literal l -> (evaluation, context, currentParams, relaxed) -> l.value();
                case TemplateOpCode.Arg.SubExpression s -> {
                    var call = call(
                            s.call().name(), s.call().positionalArgs(), s.call().hashArgs(), params);
                    var name = call.site().name();
                    var propertyOrHelper = call.site().helperIndex() >= 0 && !call.hasArgs();
                    yield (evaluation, context, currentParams, relaxed) -> {
                        var value = evaluation.helper(call, context, currentParams, null, null, relaxed, null);
                        // An existing property is a valid result, even when null; otherwise the name must be a helper
                        if (value == null
                                && propertyOrHelper
                                && !currentParams.contains(name)
                                && !evaluation.engine.hasProperty(context, name)
                                && evaluation.helper(call.site().helperIndex()) == null
                                && evaluation.helper(missingHelperIndex) == null) {
                            throw new UnsupportedOperationException("Missing helper: \"" + name + "\"");
                        }
                        return value;
                    };
                }
            };
        }

        private HashArgument[] hash(Map<String, TemplateOpCode.Arg> hash, Set<String> params) {
            return hash.entrySet().stream()
                    .map(entry -> new HashArgument(entry.getKey(), argument(entry.getValue(), params)))
                    .toArray(HashArgument[]::new);
        }

        private Expression partialName(String name, boolean dynamic, Set<String> params) {
            if (!dynamic) {
                if (name.equals("@partial-block") || policy.allowsPartial(name)) {
                    return (evaluation, context, currentParams, relaxed) -> name;
                }
                // Accepted as an inline partial of the template, which may not be in scope here
                return (evaluation, context, currentParams, relaxed) -> {
                    var inlinePartial = evaluation.engine.findInlinePartial(name);
                    if (inlinePartial != null || !evaluation.engine.hasTemplate(name)) {
                        return name;
                    }
                    throw new IllegalArgumentException("Partial '" + name + "' is not allowed by the template policy");
                };
            }
            var expression = dynamicNames.get(name);
            Expression target;
            if (expression.call().positionalArgs().isEmpty()
                    && expression.call().hashArgs().isEmpty()) {
                var path = resolver(expression.call().name(), params, true);
                target = (evaluation, context, currentParams, relaxed) -> path.resolve(evaluation, context, relaxed);
            } else {
                target = argument(expression, params);
            }
            if (!policy.restrictsPartials()) return target;
            return (evaluation, context, currentParams, relaxed) -> {
                var resolved = target.evaluate(evaluation, context, currentParams, relaxed);
                var partial = String.valueOf(resolved);
                if (!partial.equals("@partial-block") && !policy.allowsPartial(partial)) {
                    throw new IllegalArgumentException(
                            "Partial '" + partial + "' is not allowed by the template policy");
                }
                return resolved;
            };
        }

        private Expression partialContext(TemplateOpCode.Arg arg, boolean explicitOption, Set<String> params) {
            if (arg != null) return argument(arg, params);
            return explicitOption && options.contains(CompilerOption.EXPLICIT_PARTIAL_CONTEXT)
                    ? (evaluation, context, currentParams, relaxed) -> null
                    : (evaluation, context, currentParams, relaxed) -> context;
        }

        private Operation partialBlock(
                String name,
                boolean dynamic,
                TemplateOpCode.Arg arg,
                Map<String, TemplateOpCode.Arg> hash,
                List<TemplateOpCode> body,
                String indent,
                Set<String> params) {
            var overrides = new LinkedHashMap<String, Block>();
            var decorators = new ArrayList<Instruction>();
            var remaining = new ArrayList<TemplateOpCode>();
            for (var op : body) {
                if (op instanceof TemplateOpCode.DefineBlock b) {
                    overrides.put(b.name(), block(b.defaultContent(), b.tag().source(), List.of(), params));
                } else if (op instanceof TemplateOpCode.InvokeDecorator
                        || op instanceof TemplateOpCode.DecoratorBlock) {
                    decorators.add(Instruction.create(op, operation(op, params, false)));
                } else {
                    remaining.add(op);
                }
            }
            var partial = partialName(name, dynamic, params);
            var model = partialContext(arg, false, params);
            var values = hash(hash, params);
            var localIndent = indent(indent);
            var fallback = block(remaining, "", List.of(), params);
            var setup = new Program(decorators.toArray(Instruction[]::new), new Instruction[0]);
            var definesInlines = body.stream().anyMatch(TemplateOpCode.DecoratorBlock.class::isInstance);
            return (evaluation, context) -> {
                var blocks = new LinkedHashMap<String, TemplateBlock>();
                overrides.forEach((key, block) -> blocks.put(key, evaluation.block(block)));
                // Inline partials of the block are only visible to the called partial
                var inlines = definesInlines ? evaluation.engine.markInlinePartials() : null;
                evaluation.execute(setup, context);
                var partialName = partial.evaluate(evaluation, context, params, false);
                var partialModel = model.evaluate(evaluation, context, params, false);
                var partialHash = evaluation.hash(values, context, params);
                evaluation.engine.pushBlocks(blocks);
                try {
                    evaluation.engine.invokePartialBlock(
                            partialName, partialModel, partialHash, localIndent, evaluation.block(fallback));
                } finally {
                    evaluation.engine.popBlocks(blocks);
                    if (inlines != null) {
                        evaluation.engine.restoreInlinePartials(inlines);
                    }
                }
            };
        }

        private StaticText indent(String indent) {
            return indent == null || indent.isEmpty() || options.contains(CompilerOption.PREVENT_INDENT)
                    ? null
                    : new StaticText(indent);
        }

        private boolean emitsOutput(TemplateOpCode op) {
            return switch (op) {
                case TemplateOpCode.Comment ignored -> false;
                case TemplateOpCode.SetDelimiter ignored -> false;
                case TemplateOpCode.InvokeDecorator ignored -> false;
                case TemplateOpCode.DecoratorBlock ignored -> false;
                case TemplateOpCode.WriteStatic text -> !text.isEmpty();
                default -> true;
            };
        }
    }

    private final class Evaluation {
        private final RenderContext engine;
        private final TemplateBlock[] blocks = blockCount == 0 ? NO_BLOCKS : new TemplateBlock[blockCount];
        private final Object[] helpers = new Object[helperNames.length];

        private Evaluation(RenderContext engine) {
            this.engine = engine;
        }

        private void execute(Program program, @Nullable Object context) {
            try {
                // Decorators and inline partials are visible throughout their enclosing program.
                execute(program.decorators(), context);
                execute(program.body(), context);
            } catch (TemplateException e) {
                throw e;
            } catch (Exception e) {
                throw TemplateException.runtime(templateName, engine.getTag(), engine.getLine(), engine.getColumn(), e);
            }
        }

        private void execute(Instruction[] instructions, @Nullable Object context) {
            for (var instruction : instructions) {
                if (instruction.tracked()) {
                    engine.setTrace(instruction.tag(), instruction.line(), instruction.column());
                }
                instruction.operation().execute(this, context);
            }
        }

        private TemplateBlock block(Block block) {
            if (block == null) return TemplateBlock.NOOP;
            var value = blocks[block.index()];
            if (value == null) {
                var names = block.names().length == 0 ? null : block.names().clone();
                var text = block.staticText();
                value = text == null
                        ? TemplateBlock.create(
                                engine, block.source(), (session, context) -> execute(block.program(), context), names)
                        : TemplateBlock.staticText(engine, block.source(), text.outputText(), names);
                // Helpers can mutate the public block-parameter name array.
                if (block.names().length == 0) {
                    blocks[block.index()] = value;
                }
            }
            return value;
        }

        private @Nullable Object invokeHelper(int index, Options options) {
            var helper = helper(index);
            return helper == null
                    ? engine.invokeHelper(helperNames[index], options)
                    : engine.invokeHelper(helper, options);
        }

        private @Nullable Helper helper(int index) {
            var value = helpers[index];
            if (value == null) {
                var helper = policy.allowsHelper(helperNames[index]) ? engine.getHelper(helperNames[index]) : null;
                value = helper == null ? NO_HELPER : helper;
                helpers[index] = value;
            }
            return value == NO_HELPER ? null : (Helper) value;
        }

        private @Nullable Object properties(
                @Nullable Object value, String[] segments, int start, PropertyLookup.FallbackMode mode) {
            for (int i = start; i < segments.length; i++) {
                if (value == null && mode == PropertyLookup.STRICT) {
                    break;
                }
                value = engine.lookupProperty(value, segments[i], mode);
            }
            return value;
        }

        private @Nullable Object helper(
                PreparedCall prepared,
                @Nullable Object context,
                Set<String> params,
                TemplateBlock fn,
                TemplateBlock inverse,
                boolean relaxed,
                TemplateOpCode.BranchBlock section) {
            var call = prepared.site();
            var name = call.name();
            boolean isBlock = fn != null;
            var hasArgs = prepared.hasArgs();
            var values = arguments(prepared.arguments(), context, params, relaxed || prepared.relaxedArguments());
            var hashValues = hash(prepared.hash(), context, params);
            if (prepared.modelMethod() && (hasArgs || isBlock)) {
                var result = invokeMethod(prepared, values, hashValues, fn, inverse, isBlock, context, !hasArgs);
                if (result != NO_METHOD) return result;
            }
            // Context paths (./foo, foo.bar, ...) never resolve to registered helpers.
            boolean contextPath = prepared.contextPath();
            var registeredHelper = !contextPath ? helper(call.helperIndex()) : null;
            if (registeredHelper != null && !prepared.blockParam()) {
                if (isBlock && prepared.hash().length == 0 && values.length == 1) {
                    if (registeredHelper == BuiltinHelper.EACH) {
                        BuiltinHelper.each(values[0], context, fn, inverse);
                        return null;
                    }
                    if (registeredHelper == BuiltinHelper.IF) {
                        BuiltinHelper.ifBlock(values[0], context, fn, inverse);
                        return null;
                    }
                    if (registeredHelper == BuiltinHelper.UNLESS) {
                        BuiltinHelper.unless(values[0], context, fn, inverse);
                        return null;
                    }
                    if (registeredHelper == BuiltinHelper.WITH) {
                        BuiltinHelper.with(engine, values[0], context, fn, inverse);
                        return null;
                    }
                }
                var options = options(name, context, values, hashValues, fn, inverse, isBlock);
                return engine.invokeHelper(registeredHelper, options);
            }
            if (hasArgs) {
                var options = options(name, context, values, hashValues, fn, inverse, isBlock);
                if (knownHelpersOnly) {
                    throw new IllegalArgumentException("Unknown helper: '" + name + "'");
                }
                if (!contextPath) {
                    if (strict) {
                        throw new IllegalArgumentException("'" + name + "' not defined");
                    }
                    return invokeHelper(call.helperIndex(), options);
                }
                var value = prepared.path().resolve(this, context, relaxed);
                if (value != null || strict) {
                    return value;
                }
                if (helper(missingHelperIndex) != null) {
                    return invokeHelper(missingHelperIndex, options);
                }
                throw new IllegalArgumentException("Missing helper: \"" + name + "\"");
            }
            var value = prepared.path().resolve(this, context, relaxed);
            if (value == null && helper(missingHelperIndex) != null && !strict && !knownHelpersOnly) {
                var options = options(name, context, values, hashValues, fn, inverse, isBlock);
                value = invokeHelper(
                        missingHelperIndex,
                        isBlock
                                ? new Options(
                                        engine,
                                        name,
                                        context,
                                        values,
                                        options.hash,
                                        TemplateBlock.NOOP,
                                        TemplateBlock.NOOP,
                                        false)
                                : options);
            }
            if (section != null && value instanceof Lambda lambda) {
                if (section.inverted()) {
                    engine.renderBlock(fn, context);
                    return null;
                }
                return expandLambda(
                        invokeLambda(lambda, section.rawSectionBody()),
                        context,
                        params,
                        section.currentStartDelim(),
                        section.currentEndDelim());
            }
            if (isBlock) {
                return engine.blockHelperMissing(name, value, context, hashValues, fn, inverse);
            }
            return value;
        }

        private Options options(
                String name,
                @Nullable Object context,
                Object[] values,
                Map<String, Object> hash,
                TemplateBlock fn,
                TemplateBlock inverse,
                boolean isBlock) {
            return new Options(
                    engine,
                    name,
                    context,
                    values,
                    hash,
                    isBlock ? fn : TemplateBlock.NOOP,
                    isBlock ? inverse : TemplateBlock.NOOP,
                    isBlock);
        }

        private @Nullable Object interpolation(@Nullable Object value, @Nullable Object context, Set<String> params) {
            return value instanceof Lambda lambda
                    ? expandLambda(invokeLambda(lambda, null), context, params, "{{", "}}")
                    : value;
        }

        private @Nullable Object invokeLambda(Lambda lambda, @Nullable String body) {
            try {
                return body != null && lambda instanceof Lambda.Section section ? section.apply(body) : lambda.apply();
            } catch (Exception e) {
                throw Handlebars.Utils.sneakyThrow(e);
            }
        }

        private String expandLambda(
                @Nullable Object value,
                @Nullable Object context,
                Set<String> params,
                String startDelimiter,
                String endDelimiter) {
            var source = engine.formatRaw(value);
            if (source == null) return "";
            var parsed = new HandlebarsParser()
                    .parse(templateName + "#lambda", source.toString(), options, policy, startDelimiter, endDelimiter);
            var template = new RuntimeTemplate(parsed, options, policy, params);
            var pendingIndent = engine.getPendingIndent();
            engine.setPendingIndent(null);
            var previousOutput = engine.buffer();
            var previousTag = engine.getTag();
            int previousLine = engine.getLine();
            int previousColumn = engine.getColumn();
            var previousIndent = engine.getIndent();
            try (var buffer = engine.newBuffer()) {
                engine.setOut(buffer);
                // Keep the existing frame so ../, @root and block parameters retain their meaning.
                template.new Evaluation(engine).execute(template.program, context);
                return buffer.toUtf8String();
            } finally {
                engine.setOut(previousOutput);
                engine.setTrace(previousTag, previousLine, previousColumn);
                engine.setIndent(previousIndent);
                engine.setPendingIndent(pendingIndent);
            }
        }

        /**
         * Invokes a public model method before falling back to registered helpers. Parameters must
         * match the positional arguments, optionally followed by {@link Options}.
         */
        private @Nullable Object invokeMethod(
                PreparedCall prepared,
                Object[] values,
                Map<String, Object> hashValues,
                TemplateBlock fn,
                TemplateBlock inverse,
                boolean isBlock,
                @Nullable Object context,
                boolean requireOptions) {
            var targetPath = prepared.targetPath();
            var target = targetPath == null ? context : targetPath.resolve(this, context, true);
            if (target == null) return NO_METHOD;
            var candidates = prepared.methods()
                    .candidates(target.getClass(), prepared.site().methodName());
            if (candidates == null) return NO_METHOD;
            var name = prepared.site().name();
            for (var candidate : candidates) {
                boolean withOptions = candidate.withOptions();
                if ((requireOptions && !withOptions) || !candidate.accepts(values)) {
                    continue;
                }
                var options = withOptions ? options(name, context, values, hashValues, fn, inverse, isBlock) : null;
                try {
                    return candidate.handle().invokeExact(target, values, options);
                } catch (Throwable cause) {
                    throw Handlebars.Utils.sneakyThrow(cause);
                }
            }
            return NO_METHOD;
        }

        private Object[] arguments(Expression[] args, @Nullable Object context, Set<String> params, boolean relaxed) {
            if (args.length == 0) return NO_ARGUMENTS;
            var values = new Object[args.length];
            for (int i = 0; i < args.length; i++) {
                values[i] = args[i].evaluate(this, context, params, relaxed);
            }
            return values;
        }

        private Map<String, Object> hash(HashArgument[] args, @Nullable Object context, Set<String> params) {
            if (args.length == 0) return Map.of();
            var values = new LinkedHashMap<String, Object>(args.length * 4 / 3 + 1);
            for (var arg : args) {
                values.put(arg.name(), arg.expression().evaluate(this, context, params, true));
            }
            return values;
        }

        private void write(@Nullable Object value, boolean escaped) {
            // Boxed primitives use the engine's buffer-reusing writers instead of allocating via toString().
            if (value instanceof Integer number) {
                engine.writeFormatted(number.intValue(), escaped);
            } else if (value instanceof Double number) {
                engine.writeFormatted(number.doubleValue(), escaped);
            } else if (value instanceof Long number) {
                engine.writeFormatted(number.longValue(), escaped);
            } else if (value instanceof Float number) {
                engine.writeFormatted(number.floatValue(), escaped);
            } else if (value instanceof Boolean bool) {
                engine.writeFormatted(bool.booleanValue(), escaped);
            } else {
                engine.write(escaped ? engine.format(value) : engine.formatRaw(value));
            }
        }

        private void writeStatic(TemplateOpCode.WriteStatic text, boolean last) {
            engine.writeStatic(text.outputText(), engine.getIndent(), last);
        }
    }

    private static @Nullable StaticText combine(@Nullable StaticText parent, StaticText child) {
        if (parent == null) return child;
        return parent.concat(child);
    }

    private static final Object NO_METHOD = new Object();
}
