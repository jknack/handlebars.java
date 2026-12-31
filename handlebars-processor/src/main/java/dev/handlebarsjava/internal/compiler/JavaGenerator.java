/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.internal.compiler;

import static dev.handlebarsjava.parser.PathExpression.isSimpleId;
import static dev.handlebarsjava.parser.PathExpression.segments;
import static dev.handlebarsjava.parser.PathExpression.stripBrackets;

import com.palantir.javapoet.*;
import dev.handlebarsjava.*;
import dev.handlebarsjava.ast.TemplateNode;
import dev.handlebarsjava.buffer.StaticText;
import dev.handlebarsjava.lookup.PropertyLookup;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.parser.HandlebarsErrorReporter;
import dev.handlebarsjava.parser.PathExpression;
import dev.handlebarsjava.parser.TemplateOpCode;
import dev.handlebarsjava.parser.TemplatePolicy;
import java.math.BigInteger;
import java.util.*;
import javax.lang.model.element.Modifier;
import org.jspecify.annotations.Nullable;

public class JavaGenerator {

    private static class TracePointer {
        private int line = -1;
        private String tag;
    }

    private record ChainResult(CodeBlock block, CompilerType physicalType, boolean canBeNull, String lastVarName) {}

    private record PropertyAccessor(
            String accessorName,
            boolean isMethod,
            CompilerType declaringClass,
            CompilerType genericReturnType,
            Boolean isNullable,
            String arguments) {
        PropertyAccessor(
                String accessorName,
                boolean isMethod,
                CompilerType declaringClass,
                CompilerType genericReturnType,
                Boolean isNullable) {
            this(accessorName, isMethod, declaringClass, genericReturnType, isNullable, "");
        }
    }

    private record ResolvedTarget(
            CompilerHelper helper, int depth, boolean isContextMethod, List<PropertyAccessor> chain) {}

    private final TypeSpec.Builder templateClass;

    private final Deque<CompilerType> typeStack = new ArrayDeque<>();
    private final CompilerType declaredType;
    private final CompilerType objectType;
    private final Deque<LexicalScope> scopeStack = new ArrayDeque<>();
    private MethodSpec.Builder computeIndent;

    private final List<MethodSpec.Builder> programs = new ArrayList<>();
    private final Set<CompilerOption> options;
    private final Map<String, CompilerHelper> knownHelpers = new HashMap<>();
    private final Map<String, List<CompilerHelper>> overloadHelpers = new HashMap<>();
    private final Set<String> runtimeHelperNames;
    private final Set<String> instanceProviders = new java.util.TreeSet<>();
    private final Map<String, Map<String, CompilerHelper>> modelHelperCache = new HashMap<>();

    private final Deque<Set<String>> activeBlockParams = new ArrayDeque<>();
    // Suppress strict lookup for hash arguments and non-inverted unless blocks.
    private final Deque<Boolean> strictStack = new ArrayDeque<>();
    private final Map<String, String> fragments = new LinkedHashMap<>();
    private final Map<String, TemplateOpCode.Arg.SubExpression> dynamicNames;
    private final Map<String, List<TemplateOpCode>> fragmentBodies;

    private final LexicalScope globalScope = new LexicalScope();
    private final Map<String, String> chunks = new HashMap<>();
    private final Map<String, String> constants = new HashMap<>();

    private static final ClassName ENGINE_TYPE = ClassName.get(RenderContext.class);
    private static final ClassName SESSION_TYPE = ClassName.get(RenderSession.class);
    private static final ClassName OBJECT_TYPE = ClassName.get(Object.class);
    private static final ClassName UTILS = ClassName.get(Handlebars.Utils.class);
    private static final ClassName TEMPLATE_BLOCK_TYPE = ClassName.get(TemplateBlock.class);
    private final Map<CodeBlock, CodeBlock[]> templateParts = new java.util.IdentityHashMap<>();
    private static final ClassName OPTIONS_TYPE = ClassName.get(Options.class);
    private static final ClassName BUILTIN_HELPER_TYPE = ClassName.get(BuiltinHelper.class);
    private static final ClassName LOOKUP_MODE = ClassName.get(PropertyLookup.class);
    private static final ClassName TEMPLATE_EXCEPTION = ClassName.get(TemplateException.class);
    private static final ClassName COMPILED_TEMPLATE_TYPE = ClassName.get(ExecutableTemplate.class);

    private final HandlebarsErrorReporter errorReporter;
    private final String templateName;
    private final @Nullable TemplateNode ast;
    private final TemplatePolicy policy;
    private int traceline = -1;
    private int tracecolumn = -1;

    public JavaGenerator(
            HandlebarsErrorReporter errorReporter,
            String className,
            String templateName,
            CompilerType declaredType,
            CompilerType objectType,
            Set<CompilerOption> options,
            List<CompilerHelper> helpers,
            Set<String> runtimeHelperNames,
            Map<String, TemplateOpCode.Arg.SubExpression> dynamicNames,
            Map<String, List<TemplateOpCode>> fragments,
            @Nullable TemplateNode ast,
            TemplatePolicy policy) {
        this.ast = ast;
        this.policy = policy;
        this.errorReporter = errorReporter;
        this.declaredType = declaredType;
        this.objectType = objectType;
        this.templateName = templateName;
        this.options = options;
        this.runtimeHelperNames = runtimeHelperNames;
        this.dynamicNames = dynamicNames;
        this.fragmentBodies = fragments;
        this.templateClass = TypeSpec.classBuilder(className)
                .addModifiers(Modifier.PUBLIC, Modifier.FINAL)
                .addSuperinterface(ParameterizedTypeName.get(COMPILED_TEMPLATE_TYPE, declaredType.typeName()));

        if (helpers != null) {
            for (var helper : helpers) {
                this.knownHelpers.put(helper.helperName(), helper);
                this.overloadHelpers
                        .computeIfAbsent(helper.helperName(), ignored -> new ArrayList<>())
                        .add(helper);
            }
            for (var entry : overloadHelpers.entrySet()) {
                var selectedProvider =
                        knownHelpers.get(entry.getKey()).sourceType().typeName();
                var candidates = entry.getValue().stream()
                        .filter(helper -> helper.sourceType().typeName().equals(selectedProvider))
                        .toList();
                entry.setValue(candidates);
            }
        }
        var rootValue = declaredType.optionalValue();
        typeStack.push(rootValue == null ? declaredType : rootValue);
    }

    /**
     * Returns the instance helper providers invoked by the generated code; valid after {@code generate}.
     *
     * @return qualified provider type names
     */
    public Set<String> instanceProviders() {
        return instanceProviders;
    }

    public JavaFile generate(List<TemplateOpCode> opCodes) {
        return generate("dev.handlebarsjava.generated", opCodes);
    }

    public JavaFile generate(String packageName, List<TemplateOpCode> opCodes) {
        var javaFile = JavaFile.builder(packageName, compile(opCodes))
                .addFileComment("GENERATED BY HANDLEBARS.JAVA - DO NOT MODIFY")
                .addStaticImport(UTILS, "sneakyThrow")
                .addStaticImport(LOOKUP_MODE, "DEFAULT");

        var strict = options.contains(CompilerOption.STRICT);
        if (strict) {
            javaFile.addStaticImport(LOOKUP_MODE, "STRICT");
        }
        return javaFile.build();
    }

    private TypeSpec compile(List<TemplateOpCode> opCodes) {
        var optionalRoot = declaredType.optionalValue() != null;
        var method = MethodSpec.methodBuilder("render")
                .addAnnotation(Override.class)
                .addModifiers(Modifier.PUBLIC)
                .addParameter(SESSION_TYPE, "session")
                .addParameter(declaredType.typeName(), optionalRoot ? "optDepth0" : "depth0");

        method.addStatement("var engine = ($T) session", ENGINE_TYPE);
        if (optionalRoot) {
            method.addStatement("var depth0 = optDepth0 != null ? optDepth0.orElse(null) : null");
        }
        method.addStatement("var inheritedIndent = engine.getIndent()");
        method.addStatement("engine.pushFrame(depth0)");
        method.beginControlFlow("try");

        compileProgram(opCodes, method);

        method.nextControlFlow("catch ($T e)", TEMPLATE_EXCEPTION);
        method.addStatement("throw e");
        method.nextControlFlow("catch (Exception e)");
        method.addStatement(
                "throw $T.runtime($S, engine.getTag(), engine.getLine(), engine.getColumn(), e)",
                TEMPLATE_EXCEPTION,
                templateName);
        method.nextControlFlow("finally");
        method.addStatement("engine.popFrame()");
        method.endControlFlow();

        templateClass.addMethod(method.build());

        if (!fragments.isEmpty()) {
            var fragmentMethod = MethodSpec.methodBuilder("renderFragment")
                    .addAnnotation(Override.class)
                    .addModifiers(Modifier.PUBLIC)
                    .addParameter(String.class, "fragment")
                    .addParameter(SESSION_TYPE, "session")
                    .addParameter(Object.class, optionalRoot ? "root0" : "depth0")
                    .addStatement("var engine = ($T) session", ENGINE_TYPE);
            if (optionalRoot) {
                fragmentMethod.addStatement(
                        "Object depth0 = root0 instanceof $T<?> optional ? optional.orElse(null) : root0",
                        java.util.Optional.class);
            }
            fragmentMethod.addStatement("engine.pushFrame(depth0)");

            fragmentMethod.beginControlFlow("try");
            fragmentMethod.beginControlFlow("switch (fragment)");

            for (var entry : fragments.entrySet()) {
                fragmentMethod.addStatement("case $S -> this.$N(engine, depth0)", entry.getKey(), entry.getValue());
            }

            fragmentMethod.addStatement(
                    "default -> throw $T.fragmentNotFound($S, fragment)", TEMPLATE_EXCEPTION, templateName);
            fragmentMethod.endControlFlow();

            fragmentMethod.nextControlFlow("catch ($T e)", TEMPLATE_EXCEPTION);
            fragmentMethod.addStatement("throw e");
            fragmentMethod.nextControlFlow("catch (Exception e)");
            fragmentMethod.addStatement(
                    "throw $T.runtime($S, engine.getTag(), engine.getLine(), engine.getColumn(), e)",
                    TEMPLATE_EXCEPTION,
                    templateName);
            fragmentMethod.nextControlFlow("finally");
            fragmentMethod.addStatement("engine.popFrame()");
            fragmentMethod.endControlFlow();

            templateClass.addMethod(fragmentMethod.build());
        }

        for (var program : programs) {
            program.nextControlFlow("catch (java.lang.Exception cause)");
            program.addStatement("throw $T.sneakyThrow(cause)", UTILS);
            program.endControlFlow();
            templateClass.addMethod(program.build());
        }

        if (computeIndent != null) {
            templateClass.addMethod(computeIndent.build());
        }

        if (ast != null) {
            templateClass.addType(AstSourceGenerator.generate("Ast", ast));
            templateClass.addMethod(MethodSpec.methodBuilder("ast")
                    .addAnnotation(Override.class)
                    .addModifiers(Modifier.PUBLIC)
                    .returns(TemplateNode.class)
                    .addStatement("return Ast.INSTANCE")
                    .build());
        }
        if (options.contains(CompilerOption.KEEP_SOURCE)) {
            generateSource(templateClass, errorReporter.getTemplateSource());
        }
        templateClass.addMethod(MethodSpec.methodBuilder("toString")
                .addAnnotation(Override.class)
                .addModifiers(Modifier.PUBLIC)
                .returns(String.class)
                .addStatement("return $S", templateName)
                .build());

        return templateClass.build();
    }

    private void compileProgram(List<TemplateOpCode> opCodes, MethodSpec.Builder method) {
        compileProgram(opCodes, method, new LexicalScope());
    }

    private void compileProgram(List<TemplateOpCode> opCodes, MethodSpec.Builder method, LexicalScope scope) {
        scopeStack.push(scope);

        try {
            var trace = new TracePointer();

            // PASS 1: DECORATOR HOISTING
            for (var op : opCodes) {
                if (op instanceof TemplateOpCode.InvokeDecorator id) {
                    trace(method, op, trace);
                    invokeDecorator(method, id);
                } else if (op instanceof TemplateOpCode.DecoratorBlock db) {
                    trace(method, op, trace);
                    decoratorBlock(method, db);
                }
            }

            // PASS 2: TEMPLATE RENDERING
            var renderOps = opCodes.stream()
                    .filter(op -> !(op instanceof TemplateOpCode.InvokeDecorator
                            || op instanceof TemplateOpCode.DecoratorBlock))
                    .toList();
            var lastOutputIndex = renderOps.size() - 1;
            while (lastOutputIndex >= 0
                    && switch (renderOps.get(lastOutputIndex)) {
                        case TemplateOpCode.Comment ignored -> true;
                        case TemplateOpCode.SetDelimiter ignored -> true;
                        case TemplateOpCode.WriteStatic text -> text.isEmpty();
                        default -> false;
                    }) {
                lastOutputIndex--;
            }

            for (var i = 0; i < renderOps.size(); i++) {
                var op = renderOps.get(i);

                trace(method, op, trace);
                switch (op) {
                    case TemplateOpCode.WriteStatic ws -> writeStatic(method, ws, i >= lastOutputIndex);
                    case TemplateOpCode.ResolvePath rp -> resolvePath(method, rp);
                    case TemplateOpCode.BranchBlock bb -> {
                        if (bb.call().name().equals("fragment")) {
                            fragmentBlock(method, bb);
                        } else {
                            branchBlock(method, bb);
                        }
                    }
                    case TemplateOpCode.InvokeHelper ih -> invokeHelper(method, ih);
                    case TemplateOpCode.InvokePartial ip -> invokePartial(method, ip);
                    case TemplateOpCode.InvokePartialBlock ipb -> invokePartialBlock(method, ipb);
                    case TemplateOpCode.Comment comment -> comment(method, comment);
                    case TemplateOpCode.InheritPartial inheritPartial -> inheritPartial(method, inheritPartial);
                    case TemplateOpCode.DefineBlock db -> defineBlock(method, db);
                    default -> {}
                }
            }
        } finally {
            scopeStack.pop();
        }
    }

    // --- CORE UNIFIED EVALUATION ROUTER ---

    private CodeBlock compileHelperInvocation(
            MethodSpec.Builder method,
            String name,
            List<TemplateOpCode.Arg> posArgs,
            Map<String, TemplateOpCode.Arg> hashArgs,
            CodeBlock templates,
            boolean forceHelper) {

        var isBlock = templates != null;
        var hasArgs = (posArgs != null && !posArgs.isEmpty()) || (hashArgs != null && !hashArgs.isEmpty());

        if (isRuntimeHelper(name)) {
            return CodeBlock.of(
                    "engine.invokeHelper($S,$W$L)",
                    name,
                    compileOptions(method, name, posArgs, hashArgs, templates, isBlock));
        }

        var overloads = overloadHelpers.get(name);
        if (overloads != null && overloads.size() > 1) {
            validateHelperArguments(overloads, name, posArgs, hashArgs);
            return CodeBlock.of(
                    "engine.invokeProviderHelper($T.class,$S,$L)",
                    overloads.getFirst().sourceType().typeName(),
                    name,
                    compileOptions(method, name, posArgs, hashArgs, templates, isBlock));
        }

        var target = resolveTarget(name, hasArgs);
        var scope = scopeStack.peek();

        if (target != null && hasArgs && target.isContextMethod()) {
            if (target.helper() == null) {
                target = null;
            } else if (isSimpleId(name) && !acceptsArguments(target.helper())) {
                target = null;
            }
        }

        // FAST PATH
        if (target != null) {
            // 1. Pure Property Chain (e.g., {{user.address.city}})
            if (target.helper() == null && target.isContextMethod()) {
                if (scope.isCached(name)) {
                    return CodeBlock.of("$L", scope.getCachedVariable(name));
                }

                var checkHelperOverride = !options.contains(CompilerOption.KNOWN_HELPERS_ONLY) && isSimpleId(name);

                if (checkHelperOverride) {
                    var varName = scope.generateName(null, name);

                    method.addCode("Object $L;\n", varName);
                    var helperVar = beginHelperLookup(method, scope, name);
                    method.addStatement(
                            "$L = engine.invokeHelper($L, $L)",
                            varName,
                            helperVar,
                            compileOptions(method, name, posArgs, hashArgs, templates, isBlock));
                    method.nextControlFlow("else");

                    compilePropertyChain(method, scope, target.depth(), target.chain(), varName);

                    method.endControlFlow();

                    scope.cacheVariable(name, varName);
                    return CodeBlock.of("$L", varName);

                } else {
                    var chainResult = compilePropertyChain(method, scope, target.depth(), target.chain(), null);

                    if (chainResult.lastVarName() != null) {
                        scope.cacheVariable(name, chainResult.lastVarName());
                    }
                    return chainResult.block();
                }
            }

            // 2. Known Helper Compilation (e.g., {{uppercase "foo"}} or {{user.address.formatCity}})
            var knownHelper = target.helper();
            validateHelperArguments(List.of(knownHelper), name, posArgs, hashArgs);
            var argsBuilder = CodeBlock.builder();
            var first = true;

            for (var param : knownHelper.parameters()) {
                if (!first) argsBuilder.add(",$W");
                first = false;

                switch (param.role()) {
                    case CONTEXT -> argsBuilder.add("depth0");
                    case FN, INVERSE -> argsBuilder.add("$L", templatePart(templates, param.role()));
                    case OPTIONS ->
                        argsBuilder.add("$L", compileOptions(method, name, posArgs, hashArgs, templates, isBlock));
                    case ARGUMENT -> {
                        CodeBlock astArg = null;
                        TemplateOpCode.Arg boundArg = null;
                        var bound = false;

                        if (param.name() != null && hashArgs != null && hashArgs.containsKey(param.name())) {
                            boundArg = hashArgs.get(param.name());
                            astArg = compileArg(method, boundArg);
                            bound = true;
                        }

                        if (!bound && param.isPositional()) {
                            if (param.type().isArray()) {
                                var arrBuilder = CodeBlock.builder()
                                        .add(
                                                "new $T[]{",
                                                param.type().componentType().typeName());
                                var start = Math.max(0, param.positionalIndex());
                                if (posArgs != null) {
                                    for (var i = start; i < posArgs.size(); i++) {
                                        if (i > start) arrBuilder.add(", ");
                                        arrBuilder.add(compileArg(method, posArgs.get(i)));
                                    }
                                }
                                arrBuilder.add("}");
                                astArg = arrBuilder.build();
                                bound = true;
                            } else if (posArgs != null && posArgs.size() > param.positionalIndex()) {
                                boundArg = posArgs.get(param.positionalIndex());
                                astArg = compileArg(method, boundArg);
                                bound = true;
                            } else if (param.positionalIndex() == 0) {
                                astArg = CodeBlock.of("depth0");
                                bound = true;
                            }
                        }

                        if (!bound) astArg = defaultFalsyValue(param.type());

                        var argumentType = knownArgumentType(boundArg);
                        if (bound
                                && boundArg instanceof TemplateOpCode.Arg.Literal lit
                                && lit.value() instanceof Boolean flag
                                && param.type().is("java.lang.Boolean")) {
                            argsBuilder.add(flag ? "$T.TRUE" : "$T.FALSE", Boolean.class);
                        } else if (bound
                                && boundArg instanceof TemplateOpCode.Arg.Literal lit
                                && lit.value() instanceof Boolean
                                && param.type().is("boolean")) {
                            argsBuilder.add("$L", astArg);
                        } else if (param.type().is("java.lang.Object")
                                || param.type().isArray()
                                || !bound
                                || argumentType != null && isAssignable(argumentType, param.type())) {
                            argsBuilder.add("$L", astArg);
                        } else {
                            argsBuilder.add("($T) ($L)", param.type().typeName(), astArg);
                        }
                    }
                }
            }

            CodeBlock receiver;
            String nullableReceiver = null;
            if (target.isContextMethod()) {
                var chainResult = compilePropertyChain(method, scope, target.depth(), target.chain(), null);

                var finalVar = scope.generateName(chainResult.lastVarName(), knownHelper.methodName());
                method.addStatement("var $L = $L", finalVar, chainResult.block());

                var sourceClass = knownHelper.sourceType();
                var needsCast = chainResult.physicalType() == null
                        || !chainResult.physicalType().isAssignableTo(sourceClass);
                receiver = needsCast
                        ? CodeBlock.of("(($T) $L)", sourceClass.typeName(), finalVar)
                        : CodeBlock.of("$L", finalVar);
                if (chainResult.canBeNull()) {
                    nullableReceiver = finalVar;
                }
            } else if (knownHelper.enumConstant() != null) {
                return CodeBlock.of(
                        "$T.$L.$N($L)",
                        knownHelper.sourceType().typeName(),
                        knownHelper.enumConstant(),
                        knownHelper.methodName(),
                        argsBuilder.build());
            } else if (knownHelper.isStatic()) {
                receiver = CodeBlock.of("$T", knownHelper.sourceType().typeName());
            } else {
                instanceProviders.add(knownHelper.sourceType().typeName().toString());
                receiver = CodeBlock.of(
                        "engine.getHelper($T.class)", knownHelper.sourceType().typeName());
            }

            var invocation = CodeBlock.of("$L.$N($L)", receiver, knownHelper.methodName(), argsBuilder.build());
            if (knownHelper.returnType().is("void")) {
                if (nullableReceiver != null) {
                    method.beginControlFlow("if ($L != null)", nullableReceiver);
                }
                method.addStatement("$L", invocation);
                if (nullableReceiver != null) {
                    method.endControlFlow();
                }
                return CodeBlock.of("null");
            }
            return nullableReceiver == null
                    ? invocation
                    : CodeBlock.of("$L != null ? $L : null", nullableReceiver, invocation);
        }

        // SLOW PATH: Dynamic fallback via Registry & Context Properties
        var optionsBlock = compileOptions(method, name, posArgs, hashArgs, templates, isBlock);

        if (name.equals("this") || name.equals(".")) {
            return CodeBlock.of("depth0");
        }

        var isContextPath = !isSimpleId(name);

        if (options.contains(CompilerOption.KNOWN_HELPERS_ONLY)) {
            if (hasArgs || isBlock || forceHelper) {
                throw errorReporter.createSourceException(
                        "You specified knownHelpersOnly, but used the unknown helper: \"" + name + "\"",
                        name,
                        traceline,
                        tracecolumn);
            }

            if (scope.isCached(name)) {
                return CodeBlock.of("$L", scope.getCachedVariable(name));
            }

            var varName = scope.generateName(null, name);
            method.addStatement("var $L = $L", varName, compilePath(name));

            scope.cacheVariable(name, varName);

            return CodeBlock.of("$L", varName);
        }

        if (!isContextPath && (hasArgs || forceHelper)) {
            if (options.contains(CompilerOption.STRICT)) {
                var strictVar = scope.generateName(null, name);
                method.addCode("Object $L;\n", strictVar);
                var helperVar = beginHelperLookup(method, scope, name);
                method.addStatement("$L = engine.invokeHelper($L, $L)", strictVar, helperVar, optionsBlock);
                method.nextControlFlow("else");
                method.addStatement("throw new $T($S)", IllegalArgumentException.class, "'" + name + "' not defined");
                method.endControlFlow();
                return CodeBlock.of("$L", strictVar);
            }
            return CodeBlock.of("engine.invokeHelper($S,$W$L)", name, optionsBlock);
        }

        var varName = scope.generateName(null, name);

        if (isContextPath) {
            method.addStatement("var $L = $L", varName, compilePath(name));
            if (!options.contains(CompilerOption.STRICT)) {
                method.beginControlFlow("if ($L == null)", varName);
                var missingVar = beginHelperLookup(method, scope, "helperMissing");
                method.addStatement("$L = engine.invokeHelper($L, $L)", varName, missingVar, optionsBlock);
                method.nextControlFlow("else");
                if (hasArgs || forceHelper) {
                    method.addStatement(
                            "throw new $T($S)", IllegalArgumentException.class, "Missing helper: \"" + name + "\"");
                }
                method.endControlFlow();
                method.endControlFlow();
            }

            if (!hasArgs && !forceHelper) {
                scope.cacheVariable(name, varName);
            }

        } else {
            method.addStatement("Object $L = null", varName);
            var helperVar = beginHelperLookup(method, scope, name);
            method.addStatement("$L = engine.invokeHelper($L, $L)", varName, helperVar, optionsBlock);
            method.nextControlFlow("else");
            method.addStatement("$L = $L", varName, compilePath(name));

            if (!options.contains(CompilerOption.STRICT)) {
                method.beginControlFlow("if ($L == null)", varName);
                var missingVar = beginHelperLookup(method, scope, "helperMissing");
                method.addStatement("$L = engine.invokeHelper($L, $L)", varName, missingVar, optionsBlock);
                method.endControlFlow();
                method.endControlFlow();
            }

            method.endControlFlow();
        }

        return CodeBlock.of("$L", varName);
    }

    // --- AST NODE GENERATORS ---

    private void invokeHelper(MethodSpec.Builder method, TemplateOpCode.InvokeHelper ih) {
        method.addComment("$L", tagComment(ih.tag().source()));

        var expr = compileHelperInvocation(
                method, ih.call().name(), ih.call().positionalArgs(), ih.call().hashArgs(), null, false);

        if (!isVoidHelper(ih.call().name())) {
            method.addStatement("engine.writeFormatted($L,$W$L)", expr, ih.escaped());
        }
    }

    private void resolvePath(MethodSpec.Builder method, TemplateOpCode.ResolvePath rp) {
        var path = rp.path();

        if (path.equals("this") || path.equals(".")) {
            method.addStatement("engine.writeFormatted(depth0, $L)", rp.escaped());
            return;
        }

        var isBP = isBlockParam(path);
        var isSimpleId = !isBP && isSimpleId(path);
        var isKnown = !isBP && resolveTarget(path) != null;

        if (isSimpleId || isKnown) {
            var expr = compileHelperInvocation(method, path, null, null, null, false);

            if (!isVoidHelper(path)) {
                method.addStatement("engine.writeFormatted($L,$W$L)", expr, rp.escaped());
            }

        } else {
            method.addStatement("engine.writeFormatted($L,$W$L)", compilePath(path), rp.escaped());
        }
    }

    private void fragmentBlock(MethodSpec.Builder method, TemplateOpCode.BranchBlock bb) {
        var fragmentName = String.valueOf(
                ((TemplateOpCode.Arg.Literal) bb.call().positionalArgs().getFirst()).value());

        var fnName = sanitizeMethodName(fragmentName, "fragment");
        fragments.put(fragmentName, fnName);
        var fnMethod = createMethod(fnName, javadoc(bb, true), getContextType(0));
        fnMethod.addComment("$L", tagComment(bb.tag().source()));
        compileProgram(fragmentBodies.get(fragmentName), fnMethod);
        fnMethod.addComment("$L", tagComment(bb.closeTag()));
        programs.add(fnMethod);

        compileProgram(bb.truthyBranch(), method, new LexicalScope(scopeStack.element()));
    }

    private void branchBlock(MethodSpec.Builder method, TemplateOpCode.BranchBlock bb) {
        var baseBlockName =
                generateSemanticBlockName(bb.call().name(), bb.call().positionalArgs());

        var fnName = globalScope.generateName(null, baseBlockName);
        var inverseName = globalScope.generateName(null, baseBlockName + "Inverse");

        var currentBlockParams = bb.blockParams() != null ? new HashSet<>(bb.blockParams()) : Set.<String>of();

        var pushesFrame = pushFrame(bb);
        CompilerType nextType = pushesFrame ? objectType : getContextType(0);

        if (pushesFrame) {
            String pathString = null;
            var explicitHelper = false;

            if (bb.call().positionalArgs() != null
                    && !bb.call().positionalArgs().isEmpty()) {
                if (bb.call().positionalArgs().getFirst() instanceof TemplateOpCode.Arg.Path pathArg) {
                    pathString = pathArg.name();
                    explicitHelper = true;
                }
            } else {
                pathString = bb.call().name();
            }

            if (pathString != null) {
                var pathDepth = PathExpression.parse(pathString);
                var depth = pathDepth.depth();
                var baseName = pathDepth.path();

                var targetContext = getContextType(depth);
                var targetClass = targetContext;

                if (targetClass != null && !targetClass.is("java.lang.Object")) {
                    var returnType = targetContext;

                    if (!baseName.isEmpty() && !baseName.equals("this") && !baseName.equals(".")) {
                        for (var segment : segments(baseName)) {
                            returnType = resolvePropertyType(returnType, stripBrackets(segment));
                            if (returnType.is("java.lang.Object")) break;
                        }
                    }

                    if (explicitHelper) {
                        if ("each".equals(bb.call().name())) {
                            nextType = extractIterableType(returnType);
                        } else if ("with".equals(bb.call().name())) {
                            nextType = returnType;
                        }
                    } else {
                        var returnClass = returnType;
                        if (returnClass.is("boolean") || returnClass.is("java.lang.Boolean")) {
                            nextType = getContextType(0);
                        } else if (returnClass.isArray() || returnClass.isAssignableTo("java.lang.Iterable")) {
                            nextType = extractIterableType(returnType);
                        } else {
                            nextType = returnType;
                        }
                    }
                }
            }
        }

        var fnMethod = createMethod(fnName, javadoc(bb, true), nextType);

        activeBlockParams.push(currentBlockParams);
        strictStack.push("unless".equals(bb.call().name()) && !bb.tag().source().contains("^"));
        if (pushesFrame) typeStack.push(nextType);

        var fnVar = compileTemplateBlock(bb.truthyBranch(), bb.rawSectionBody(), fnMethod, bb.blockParams());

        activeBlockParams.pop();
        if (pushesFrame) typeStack.pop();

        CodeBlock inverseVar;
        if (bb.falsyBranch() != null && !bb.falsyBranch().isEmpty()) {
            var inverseMethod = createMethod(inverseName, javadoc(bb, false), getContextType(0));

            inverseVar = compileTemplateBlock(bb.falsyBranch(), bb.rawInverseBody(), inverseMethod, null);
        } else {
            inverseVar = CodeBlock.of("$T.NOOP", TEMPLATE_BLOCK_TYPE);
        }

        var hasArgs = (bb.call().positionalArgs() != null
                        && !bb.call().positionalArgs().isEmpty())
                || (bb.call().hashArgs() != null && !bb.call().hashArgs().isEmpty());
        var isBP = isBlockParam(bb.call().name());
        var isContextPath = isBP || !isSimpleId(bb.call().name());

        var templates = templates(fnVar, inverseVar);
        var target = !isBP ? resolveTarget(bb.call().name()) : null;

        var comparison = builtinComparison(bb, target);
        var builtinBlock = builtinBlock(bb, target);
        if (!isBP && isRuntimeHelper(bb.call().name())) {
            var expr = compileHelperInvocation(
                    method,
                    bb.call().name(),
                    bb.call().positionalArgs(),
                    bb.call().hashArgs(),
                    templates,
                    true);
            method.addStatement("engine.writeBlockResult($L)", expr);
        } else if (comparison != null) {
            var left = compileArg(method, bb.call().positionalArgs().get(0));
            var right = compileArg(method, bb.call().positionalArgs().get(1));
            writeConditional(
                    method,
                    CodeBlock.of("$T.compare($L, $L) $L 0", UTILS, left, right, comparison),
                    bb,
                    fnName,
                    inverseName);

        } else if ("ifBlock".equals(builtinBlock) || "unless".equals(builtinBlock)) {
            var argument = compileArg(method, bb.call().positionalArgs().getFirst());
            var condition = CodeBlock.of("$T.condition($L, depth0)", BUILTIN_HELPER_TYPE, argument);
            if ("unless".equals(builtinBlock)) {
                condition = CodeBlock.of("!$L", condition);
            }
            writeConditional(method, condition, bb, fnName, inverseName);

        } else if ("each".equals(builtinBlock)) {
            var argument = compileArg(method, bb.call().positionalArgs().getFirst());
            emitEachLoop(method, bb, argument, fnName, inverseName, nextType);

        } else if (builtinBlock != null) {
            var argument = compileArg(method, bb.call().positionalArgs().getFirst());
            var arguments = builtinBlock.equals("with")
                    ? CodeBlock.of("engine, $L, depth0, $L", argument, templates)
                    : CodeBlock.of("$L, depth0, $L", argument, templates);
            method.addStatement("$T.$N($L)", BUILTIN_HELPER_TYPE, builtinBlock, arguments);

        } else if (target != null) {
            if (target.helper() != null) {
                var expr = compileHelperInvocation(
                        method,
                        bb.call().name(),
                        bb.call().positionalArgs(),
                        bb.call().hashArgs(),
                        templates,
                        true);

                if (!isVoidHelper(bb.call().name())) {
                    method.addStatement("engine.writeBlockResult($L)", expr);
                }

            } else {
                var expr = compileHelperInvocation(
                        method,
                        bb.call().name(),
                        bb.call().positionalArgs(),
                        bb.call().hashArgs(),
                        null,
                        false);
                method.addStatement(
                        "engine.writeBlockResult(engine.blockHelperMissing($S, $L, depth0, $L, $L))",
                        bb.call().name(),
                        expr,
                        compileHashArgs(method, bb.call().hashArgs()),
                        templates);
            }

        } else if (!hasArgs && (isContextPath || options.contains(CompilerOption.KNOWN_HELPERS_ONLY))) {
            var expr = compileHelperInvocation(
                    method,
                    bb.call().name(),
                    bb.call().positionalArgs(),
                    bb.call().hashArgs(),
                    null,
                    false);
            method.addStatement(
                    "engine.writeBlockResult(engine.blockHelperMissing($S, $L, depth0, $L, $L))",
                    bb.call().name(),
                    expr,
                    compileHashArgs(method, bb.call().hashArgs()),
                    templates);

        } else if (hasArgs) {
            var expr = compileHelperInvocation(
                    method,
                    bb.call().name(),
                    bb.call().positionalArgs(),
                    bb.call().hashArgs(),
                    templates,
                    true);
            method.addStatement("engine.writeBlockResult($L)", expr);

        } else {
            var contextVar = scopeStack.peek().generateReusableName(bb.call().name());
            var helperVar =
                    beginHelperLookup(method, scopeStack.peek(), bb.call().name());
            method.addStatement(
                    "engine.writeBlockResult(engine.invokeHelper($L, $L))",
                    helperVar,
                    compileOptions(method, bb.call().name(), null, null, templates, true));
            method.nextControlFlow("else");

            method.addStatement(
                    "Object $L = $L", contextVar, compilePath(bb.call().name()));
            var missingVar = scopeStack.peek().generateName(null, "helperMissingHelper");
            var helperMissing = CodeBlock.builder()
                    .addStatement("var $L = engine.getHelper($S)", missingVar, "helperMissing")
                    .beginControlFlow("if ($L != null)", missingVar)
                    .addStatement(
                            "$L = engine.invokeHelper($L, $L)",
                            contextVar,
                            missingVar,
                            compileOptions(method, bb.call().name(), null, null, null, false))
                    .endControlFlow()
                    .build();

            method.beginControlFlow("if ($L == null)", contextVar)
                    .addCode(helperMissing)
                    .endControlFlow();

            method.addStatement(
                    "engine.writeBlockResult(engine.blockHelperMissing($S, $L, depth0, $L, $L))",
                    bb.call().name(),
                    contextVar,
                    compileHashArgs(method, bb.call().hashArgs()),
                    templates);
            method.endControlFlow();
        }
        strictStack.pop();
    }

    private @Nullable String builtinComparison(TemplateOpCode.BranchBlock block, @Nullable ResolvedTarget target) {
        if (!isBuiltinBlock(block, target, 2)) {
            return null;
        }
        return switch (target.helper().enumConstant()) {
            case "EQ" -> "==";
            case "NEQ" -> "!=";
            case "LT" -> "<";
            case "LTE" -> "<=";
            case "GT" -> ">";
            case "GTE" -> ">=";
            default -> null;
        };
    }

    private @Nullable String builtinBlock(TemplateOpCode.BranchBlock block, @Nullable ResolvedTarget target) {
        if (!isBuiltinBlock(block, target, 1)) {
            return null;
        }
        return switch (target.helper().enumConstant()) {
            case "IF" -> "ifBlock";
            case "UNLESS" -> "unless";
            case "WITH" -> "with";
            case "EACH" -> "each";
            default -> null;
        };
    }

    private boolean isBuiltinBlock(
            TemplateOpCode.BranchBlock block, @Nullable ResolvedTarget target, int argumentCount) {
        return target != null
                && target.helper() != null
                && target.helper().sourceType().typeName().equals(BUILTIN_HELPER_TYPE)
                && block.call().positionalArgs() != null
                && block.call().positionalArgs().size() == argumentCount
                && (block.call().hashArgs() == null || block.call().hashArgs().isEmpty());
    }

    private boolean pushFrame(TemplateOpCode.BranchBlock bb) {
        return switch (bb.call().name()) {
            case "if", "unless", "eq", "neq", "lt", "lte", "gt", "gte", "and", "or", "not", "lookup" -> false;
            default -> true;
        };
    }

    // --- MINOR AST NODES & DECORATORS ---

    private void invokeDecorator(MethodSpec.Builder method, TemplateOpCode.InvokeDecorator id) {
        method.addComment("$L", tagComment(id.tag().source()));
        method.addStatement(
                "engine.invokeDecorator($S, $L)",
                id.call().name(),
                compileOptions(
                        method,
                        id.call().name(),
                        id.call().positionalArgs(),
                        id.call().hashArgs(),
                        null,
                        false));
    }

    private void decoratorBlock(MethodSpec.Builder method, TemplateOpCode.DecoratorBlock db) {
        method.addComment("$L", tagComment(db.tag().source()));

        CodeBlock fn;
        if (db.body() != null && !db.body().isEmpty()) {
            var safeName = sanitizeMethodName(db.call().name() + "Decorator");
            var fnName = globalScope.generateName(null, safeName + "Fn");

            var fnMethod = createMethod(fnName, javadoc(db), getContextType(0));
            var currentBlockParams = db.blockParams() != null ? new HashSet<>(db.blockParams()) : Set.<String>of();

            activeBlockParams.push(currentBlockParams);
            fn = compileTemplateBlock(db.body(), db.rawBody(), fnMethod, db.blockParams());
            activeBlockParams.pop();
        } else {
            fn = CodeBlock.of("$T.NOOP", TEMPLATE_BLOCK_TYPE);
        }

        if (db.call().name().equals("inline")) {
            var partialName =
                    ((TemplateOpCode.Arg.Literal) db.call().positionalArgs().getFirst()).value();
            method.addStatement("engine.registerInlinePartial($S, $L)", partialName, fn);
        } else {
            var templates = templates(fn, CodeBlock.of("$T.NOOP", TEMPLATE_BLOCK_TYPE));

            method.addStatement(
                    "engine.invokeDecorator($S, $L)",
                    db.call().name(),
                    compileOptions(
                            method,
                            db.call().name(),
                            db.call().positionalArgs(),
                            db.call().hashArgs(),
                            templates,
                            true));
        }
        method.addComment("$L", tagComment(db.closeTag()));
    }

    private void defineBlock(MethodSpec.Builder method, TemplateOpCode.DefineBlock db) {
        method.addComment("$L", tagComment(db.tag().source()));

        if (db.indent() != null && !db.indent().isEmpty()) {
            var indentField = compileStaticChunk(db.indent(), "INDENT_");

            method.addStatement("engine.write($N)", indentField);

            if (this.computeIndent == null) {
                this.computeIndent = MethodSpec.methodBuilder("computeIndent")
                        .addModifiers(Modifier.PRIVATE)
                        .returns(StaticText.class)
                        .addParameter(ENGINE_TYPE, "engine")
                        .addParameter(StaticText.class, "blockIndent")
                        .addStatement("var prevIndent = engine.getIndent()")
                        .beginControlFlow("if (prevIndent == null)")
                        .addStatement("return blockIndent")
                        .endControlFlow()
                        .addStatement("return prevIndent.concat(blockIndent)");
            }

            method.addStatement("var prevIndent = engine.getIndent()");
            method.addStatement("engine.setIndent(computeIndent(engine, $N))", indentField);
            method.beginControlFlow("try");
        }

        var overrideVar = scopeStack.peek().generateName(null, "override");
        method.addStatement("Object $L = engine.findInlinePartial($S)", overrideVar, db.name());
        method.beginControlFlow("if ($L == null)", overrideVar);
        method.addStatement("$L = engine.getOverrideBlock($S)", overrideVar, db.name());
        method.endControlFlow();

        method.beginControlFlow("if ($L instanceof $T block)", overrideVar, TEMPLATE_BLOCK_TYPE);

        method.addStatement("engine.renderBlock(block, depth0)");

        if (!db.defaultContent().isEmpty()) {
            var safeName = sanitizeMethodName(db.name());
            var fnName = globalScope.generateName(null, safeName + "Fn");

            var fnMethod = createMethod(fnName, javadoc(db), getContextType(0));
            compileProgram(db.defaultContent(), fnMethod);
            programs.add(fnMethod);

            method.nextControlFlow("else");
            method.addStatement("this.$N(engine, depth0)", fnName);
        }
        method.endControlFlow();

        if (db.indent() != null && !db.indent().isEmpty()) {
            method.nextControlFlow("finally");
            method.addStatement("engine.setIndent(prevIndent)");
            method.endControlFlow();
        }

        method.addComment("$L", tagComment(db.closeTag()));
    }

    private void inheritPartial(MethodSpec.Builder method, TemplateOpCode.InheritPartial ip) {
        var safeName = sanitizeMethodName("inheritPartial");
        method.addComment("$L", tagComment(ip.tag().source()));

        // Inline partials of the block are only visible to the called partial
        var inlinePartialMark = inlinePartialMark(method, safeName, ip.body());
        var renderOpCodes = new ArrayList<TemplateOpCode>();
        var overrideBlocks = new ArrayList<TemplateOpCode.DefineBlock>();

        for (var op : ip.body()) {
            switch (op) {
                case TemplateOpCode.InvokeDecorator idOp -> invokeDecorator(method, idOp);
                case TemplateOpCode.DecoratorBlock dbOp -> decoratorBlock(method, dbOp);
                case TemplateOpCode.DefineBlock defOp -> overrideBlocks.add(defOp);
                case null, default -> renderOpCodes.add(op);
            }
        }

        var mapVar = compileOverrideBlocks(method, safeName, overrideBlocks);
        CodeBlock fn;
        if (renderOpCodes.isEmpty()) {
            fn = CodeBlock.of("$T.NOOP", TEMPLATE_BLOCK_TYPE);
        } else {
            var fnName = globalScope.generateName(null, safeName + "Fn");
            var fnMethod = createMethod(fnName, javadoc(ip), getContextType(0));
            fn = compileTemplateBlock(renderOpCodes, ip.tag().source(), fnMethod, null);
        }

        var nameBlock = resolvePartialName(method, ip.isDynamic(), ip.name());
        var contextBlock = ip.contextArg() == null ? CodeBlock.of("depth0") : compileArg(method, ip.contextArg());
        var hashBlock = compileHashArgs(method, ip.hashArgs());

        method.addStatement("engine.pushBlocks($L)", mapVar);
        method.beginControlFlow("try");

        var preventIndent = options.contains(CompilerOption.PREVENT_INDENT);

        if (ip.indent() != null && !ip.indent().isEmpty() && !preventIndent) {
            var indentField = compileStaticChunk(ip.indent(), "INDENT_");
            method.addStatement(
                    "engine.invokePartialBlock($L, $L, $L, $N, $L)",
                    nameBlock,
                    contextBlock,
                    hashBlock,
                    indentField,
                    fn);
        } else {
            method.addStatement(
                    "engine.invokePartialBlock($L, $L, $L, null, $L)", nameBlock, contextBlock, hashBlock, fn);
        }

        method.nextControlFlow("finally");
        method.addStatement("engine.popBlocks($L)", mapVar);
        if (inlinePartialMark != null) {
            method.addStatement("engine.restoreInlinePartials($L)", inlinePartialMark);
        }
        method.endControlFlow();

        method.addComment("$L", tagComment(ip.closeTag()));
    }

    private void invokePartial(MethodSpec.Builder method, TemplateOpCode.InvokePartial ip) {
        method.addComment("$L", tagComment(ip.tag().source()));

        var nameBlock = resolvePartialName(method, ip.isDynamic(), ip.name());
        var contextBlock = ip.contextArg() != null
                ? compileArg(method, ip.contextArg())
                : (options.contains(CompilerOption.EXPLICIT_PARTIAL_CONTEXT)
                        ? CodeBlock.of("null")
                        : CodeBlock.of("depth0"));
        var hashBlock = compileHashArgs(method, ip.hashArgs());

        var preventIndent = options.contains(CompilerOption.PREVENT_INDENT);

        if (ip.indent() != null && !ip.indent().isEmpty() && !preventIndent) {
            var indentField = compileStaticChunk(ip.indent(), "INDENT_");
            method.addStatement(
                    "engine.invokePartial($L, $L, $L, $N)", nameBlock, contextBlock, hashBlock, indentField);
        } else {
            method.addStatement("engine.invokePartial($L, $L, $L, null)", nameBlock, contextBlock, hashBlock);
        }
    }

    private void invokePartialBlock(MethodSpec.Builder method, TemplateOpCode.InvokePartialBlock ipb) {
        var safeName = sanitizeMethodName("partialBlock");
        method.addComment("$L", tagComment(ipb.tag().source()));

        // Inline partials of the block are only visible to the called partial
        var inlinesVar = inlinePartialMark(method, safeName, ipb.defaultBlock());
        var renderOpCodes = new ArrayList<TemplateOpCode>();
        var overrideBlocks = new ArrayList<TemplateOpCode.DefineBlock>();

        for (var op : ipb.defaultBlock()) {
            switch (op) {
                case TemplateOpCode.InvokeDecorator idOp -> invokeDecorator(method, idOp);
                case TemplateOpCode.DecoratorBlock dbOp -> decoratorBlock(method, dbOp);
                case TemplateOpCode.DefineBlock defOp -> overrideBlocks.add(defOp);
                case null, default -> renderOpCodes.add(op);
            }
        }

        var mapVar = compileOverrideBlocks(method, safeName, overrideBlocks);

        CodeBlock fn;
        if (renderOpCodes.isEmpty()) {
            fn = CodeBlock.of("$T.NOOP", TEMPLATE_BLOCK_TYPE);
        } else {
            var fnName = globalScope.generateName(null, safeName + "Fn");
            var fnMethod = createMethod(fnName, javadoc(ipb), getContextType(0));
            fn = compileTemplateBlock(renderOpCodes, ipb.tag().source(), fnMethod, null);
        }

        var nameBlock = resolvePartialName(method, ipb.isDynamic(), ipb.name());
        var contextBlock = ipb.contextArg() == null ? CodeBlock.of("depth0") : compileArg(method, ipb.contextArg());
        var hashBlock = compileHashArgs(method, ipb.hashArgs());

        method.addStatement("engine.pushBlocks($L)", mapVar);
        method.beginControlFlow("try");

        method.addStatement("engine.invokePartialBlock($L, $L, $L, null, $L)", nameBlock, contextBlock, hashBlock, fn);

        method.nextControlFlow("finally");
        method.addStatement("engine.popBlocks($L)", mapVar);
        if (inlinesVar != null) {
            method.addStatement("engine.restoreInlinePartials($L)", inlinesVar);
        }
        method.endControlFlow();

        method.addComment("$L", tagComment(ipb.closeTag()));
    }

    // --- COMPILATION UTILITIES ---

    private CodeBlock templates(CodeBlock fn, CodeBlock inverse) {
        var templates = CodeBlock.of("$L, $L", fn, inverse);
        templateParts.put(templates, new CodeBlock[] {fn, inverse});
        return templates;
    }

    private CodeBlock templatePart(CodeBlock templates, CompilerHelper.Role role) {
        var parts = templates == null ? null : templateParts.get(templates);
        if (parts == null) return CodeBlock.of("$T.NOOP", TEMPLATE_BLOCK_TYPE);
        return role == CompilerHelper.Role.FN ? parts[0] : parts[1];
    }

    private CodeBlock compileTemplateBlock(
            List<TemplateOpCode> body, String source, MethodSpec.Builder method, List<String> blockParams) {
        var blockSource =
                options.contains(CompilerOption.KEEP_SOURCE) || options.contains(CompilerOption.KEEP_BLOCK_SOURCE)
                        ? source
                        : templateName;
        var text = TemplateOpCode.WriteStatic.fromProgram(body);
        if (text != null) {
            var field = compileStaticChunk(text.content(), "TEXT_");
            return CodeBlock.of(
                    "$T.staticText(engine, $L, $N, $L)",
                    TEMPLATE_BLOCK_TYPE,
                    escapeJavaString(blockSource),
                    field,
                    compileBlockParams(blockParams));
        }
        compileProgram(body, method);
        programs.add(method);
        return CodeBlock.of(
                "$T.create(engine, $L, this::$N, $L)",
                TEMPLATE_BLOCK_TYPE,
                escapeJavaString(blockSource),
                method.build().name(),
                compileBlockParams(blockParams));
    }

    private void writeConditional(
            MethodSpec.Builder method,
            CodeBlock condition,
            TemplateOpCode.BranchBlock bb,
            String fnName,
            String inverseName) {
        var hasTruthy = bb.truthyBranch() != null && !bb.truthyBranch().isEmpty();
        var hasFalsy = bb.falsyBranch() != null && !bb.falsyBranch().isEmpty();
        if (hasTruthy) {
            method.beginControlFlow("if ($L)", condition);
            writeBranch(method, bb.truthyBranch(), fnName);
            if (hasFalsy) {
                method.nextControlFlow("else");
                writeBranch(method, bb.falsyBranch(), inverseName);
            }
            method.endControlFlow();
        } else if (hasFalsy) {
            method.beginControlFlow("if (!($L))", condition);
            writeBranch(method, bb.falsyBranch(), inverseName);
            method.endControlFlow();
        } else {
            // Conditions can have side effects, such as predicates or helper calls.
            method.addStatement("boolean $L = $L", scopeStack.peek().generateName(null, "ignored"), condition);
        }
    }

    private void writeBranch(MethodSpec.Builder method, List<TemplateOpCode> body, String name) {
        var text = TemplateOpCode.WriteStatic.fromProgram(body);
        if (text != null) {
            writeStatic(method, text, true);
        } else {
            method.addStatement("this.$N(engine, depth0)", name);
        }
    }

    private void emitEachLoop(
            MethodSpec.Builder method,
            TemplateOpCode.BranchBlock block,
            CodeBlock iterable,
            String bodyName,
            String inverseName,
            CompilerType bodyType) {
        var each = scopeStack.peek().generateName(null, "each");
        method.addStatement("var $L = $T.eachIterator($L)", each, UTILS, iterable);
        var body = block.truthyBranch();
        method.beginControlFlow("while ($L.next())", each);
        if (TemplateOpCode.WriteStatic.fromProgram(body) != null) {
            // Static text ignores the frame, so there is nothing to push.
            writeEachBranch(method, body, bodyName, CodeBlock.of("depth0"), bodyType);
        } else {
            var params = block.blockParams();
            if (params == null || params.isEmpty()) {
                method.addStatement("engine.pushEachFrame($L)", each);
            } else {
                method.addStatement(
                        "engine.pushEachFrame($L, $S, $S)",
                        each,
                        params.get(0),
                        params.size() > 1 ? params.get(1) : null);
            }
            method.beginControlFlow("try");
            writeEachBranch(method, body, bodyName, CodeBlock.of("$L.value()", each), bodyType);
            method.nextControlFlow("finally");
            method.addStatement("engine.popFrame()");
            method.endControlFlow();
        }
        method.endControlFlow();
        var inverse = block.falsyBranch();
        if (inverse != null && !inverse.isEmpty()) {
            method.beginControlFlow("if ($L.isEmpty())", each);
            writeEachBranch(method, inverse, inverseName, CodeBlock.of("depth0"), getContextType(0));
            method.endControlFlow();
        }
    }

    private void writeEachBranch(
            MethodSpec.Builder method,
            List<TemplateOpCode> body,
            String name,
            CodeBlock context,
            CompilerType bodyType) {
        if (body == null || body.isEmpty()) {
            return;
        }
        var text = TemplateOpCode.WriteStatic.fromProgram(body);
        if (text != null) {
            if (!text.isEmpty()) {
                writeStatic(method, text, true);
            }
        } else if (bodyType == null || bodyType.is("java.lang.Object")) {
            method.addStatement("this.$N(engine, $L)", name, context);
        } else {
            method.addStatement("this.$N(engine, ($T) $L)", name, bodyType.typeName(), context);
        }
    }

    private CodeBlock compileArg(MethodSpec.Builder method, TemplateOpCode.Arg arg) {
        return switch (arg) {
            case TemplateOpCode.Arg.Path p -> {
                var target = isBlockParam(p.name()) ? null : resolveTarget(p.name(), false);

                // A bare argument is a property lookup; only sub-expressions call helpers
                if (target != null && target.helper() == null && !isRuntimeHelper(p.name())) {
                    yield compileHelperInvocation(method, p.name(), null, null, null, false);
                }

                yield compilePath(p.name());
            }
            case TemplateOpCode.Arg.Literal l ->
                switch (l.value()) {
                    case null -> CodeBlock.of("null");
                    case Long value -> CodeBlock.of("$LL", value);
                    case BigInteger value ->
                        compileConstant(
                                BigInteger.class,
                                "BIG_INTEGER_",
                                CodeBlock.of("new $T($S)", BigInteger.class, value.toString()));
                    case Double value
                    when !Double.isFinite(value) ->
                        compileConstant(
                                Double.class,
                                "DOUBLE_",
                                CodeBlock.of(
                                        "$T.valueOf($S)",
                                        Double.class,
                                        l.symbol().text()));
                    case Boolean value -> CodeBlock.of("$L", value);
                    case Number value -> CodeBlock.of("$L", value);
                    default -> CodeBlock.of("$L", escapeJavaString((String) l.value()));
                };
            case TemplateOpCode.Arg.SubExpression sub -> {
                if (isVoidHelper(sub.call().name())) {
                    throw new IllegalStateException(
                            "Helper '" + sub.call().name() + "' returns void and cannot be used as a subexpression.");
                }
                var call = sub.call();
                var noArgs =
                        (call.positionalArgs() == null || call.positionalArgs().isEmpty())
                                && (call.hashArgs() == null || call.hashArgs().isEmpty());
                var value = compileHelperInvocation(
                        method, call.name(), call.positionalArgs(), call.hashArgs(), null, false);
                if (!noArgs || !isSimpleId(call.name()) || isBlockParam(call.name())) yield value;
                // An existing property is a valid result, even when null; otherwise the name must be a helper
                var target = resolveTarget(call.name(), false);
                if (target != null && target.helper() == null) yield value;
                var result = scopeStack.peek().generateName(null, call.name());
                method.addStatement("var $L = $L", result, value);
                method.beginControlFlow(
                        "if ($L == null && !engine.hasProperty(depth0, $S) && engine.getHelper($S) == null"
                                + " && engine.getHelper($S) == null)",
                        result,
                        call.name(),
                        call.name(),
                        "helperMissing");
                method.addStatement(
                        "throw new $T($S)",
                        UnsupportedOperationException.class,
                        "Missing helper: \"" + call.name() + "\"");
                method.endControlFlow();
                yield CodeBlock.of("$L", result);
            }
        };
    }

    /**
     * Reports hash options no overload declares, and literal values no declaring overload accepts. Helpers receiving
     * {@code Options} read the hash themselves and are not checked.
     */
    private void validateHelperArguments(
            List<CompilerHelper> overloads,
            String name,
            @Nullable List<TemplateOpCode.Arg> posArgs,
            @Nullable Map<String, TemplateOpCode.Arg> hashArgs) {
        var declared = new LinkedHashMap<String, List<CompilerHelper.Parameter>>();
        for (var helper : overloads) {
            var parameters = helper.parameters();
            var noDeclaredHash =
                    parameters.stream().noneMatch(p -> p.role() == CompilerHelper.Role.ARGUMENT && !p.isPositional());
            for (var param : parameters) {
                if (param.role() == CompilerHelper.Role.OPTIONS && noDeclaredHash) return;
                if (param.role() == CompilerHelper.Role.ARGUMENT && param.name() != null) {
                    declared.computeIfAbsent(param.name(), ignored -> new ArrayList<>())
                            .add(param);
                }
            }
        }
        if (hashArgs != null) {
            for (var entry : hashArgs.entrySet()) {
                var key = entry.getKey();
                var candidates = declared.get(key);
                if (candidates == null) {
                    throw errorReporter.createHashKeyException(
                            "Unknown option '" + key + "' for helper '" + name + "'. Supported options: "
                                    + declared.keySet(),
                            key,
                            entry.getValue().symbol());
                }
                TemplateException firstProblem = null;
                var accepted = false;
                for (var candidate : candidates) {
                    try {
                        validateLiteral(name, key, candidate.type(), entry.getValue());
                        accepted = true;
                        break;
                    } catch (TemplateException e) {
                        if (firstProblem == null) firstProblem = e;
                    }
                }
                if (!accepted && firstProblem != null) throw firstProblem;
            }
        }
        // Positional literals are only checked when the helper has a single overload.
        if (posArgs != null && overloads.size() == 1) {
            for (var param : overloads.getFirst().parameters()) {
                if (param.role() != CompilerHelper.Role.ARGUMENT
                        || !param.isPositional()
                        || param.type().isArray()
                        || (hashArgs != null && hashArgs.containsKey(param.name()))) continue;
                if (param.positionalIndex() < posArgs.size()) {
                    validateLiteral(name, param.name(), param.type(), posArgs.get(param.positionalIndex()));
                }
            }
        }
    }

    private void validateLiteral(String helper, String argument, CompilerType type, TemplateOpCode.Arg arg) {
        if (!(arg instanceof TemplateOpCode.Arg.Literal literal)) return;
        var expected = switch (type.typeName().toString()) {
            case "boolean", "java.lang.Boolean" -> "boolean";
            case "byte",
                    "short",
                    "int",
                    "long",
                    "java.lang.Byte",
                    "java.lang.Short",
                    "java.lang.Integer",
                    "java.lang.Long",
                    "java.math.BigInteger" -> "integer";
            case "float", "double", "java.lang.Float", "java.lang.Double", "java.math.BigDecimal" -> "number";
            case "java.lang.String" -> "string";
            default -> null;
        };
        if (expected == null) return;
        var value = literal.value();
        var valid = switch (expected) {
            case "boolean" -> value instanceof Boolean;
            case "integer" ->
                value instanceof Number number
                        && !(number instanceof Double
                                || number instanceof Float
                                || number instanceof java.math.BigDecimal);
            case "number" -> value instanceof Number;
            default -> value instanceof String;
        };
        if (value == null && !type.isPrimitive()) valid = true;
        if (!valid) {
            throw errorReporter.createSourceException(
                    "Invalid value " + literal.symbol().text() + " for '" + argument + "' of helper '" + helper
                            + "': expected " + expected,
                    literal.symbol());
        }
    }

    private @Nullable CompilerType knownArgumentType(TemplateOpCode.@Nullable Arg arg) {
        if (arg == null) return null;
        return switch (arg) {
            case TemplateOpCode.Arg.Path path ->
                !options.contains(CompilerOption.KNOWN_HELPERS_ONLY) && isSimpleId(path.name())
                        ? null
                        : knownTargetType(path.name());
            case TemplateOpCode.Arg.SubExpression sub ->
                knownTargetType(sub.call().name());
            case TemplateOpCode.Arg.Literal ignored -> null;
        };
    }

    private @Nullable CompilerType knownTargetType(String name) {
        var target = resolveTarget(name);
        if (target == null) return null;
        if (target.helper() != null) return target.helper().returnType();
        return target.chain().isEmpty() ? null : target.chain().getLast().genericReturnType();
    }

    private boolean isAssignable(CompilerType source, CompilerType target) {
        if (source.isPrimitive() || target.isPrimitive()) {
            return source.typeName().equals(target.typeName());
        }
        return source.isAssignableTo(target);
    }

    private CodeBlock compilePositionalArgs(MethodSpec.Builder method, List<TemplateOpCode.Arg> args) {
        if (args == null || args.isEmpty()) return CodeBlock.of("null");
        return CodeBlock.of(
                "new Object[]{$L}",
                CodeBlock.join(args.stream().map(arg -> compileArg(method, arg)).toList(), ",$W"));
    }

    private CodeBlock compileBlockParams(List<String> params) {
        if (params == null || params.isEmpty()) return CodeBlock.of("null");
        return CodeBlock.of(
                "new String[]{$L}",
                CodeBlock.join(
                        params.stream().map(param -> CodeBlock.of("$S", param)).toList(), ", "));
    }

    private CodeBlock compileHashArgs(MethodSpec.Builder method, Map<String, TemplateOpCode.Arg> hashArgs) {
        if (hashArgs == null || hashArgs.isEmpty()) return CodeBlock.of("null");

        strictStack.push(true);
        var builder = CodeBlock.builder();
        builder.add("$T.mapOf(", UTILS);
        var first = true;
        for (var entry : hashArgs.entrySet()) {
            if (!first) builder.add(",$W");
            builder.add("$S, $L", entry.getKey(), compileArg(method, entry.getValue()));
            first = false;
        }
        builder.add(")");
        strictStack.pop();
        return builder.build();
    }

    private CodeBlock compileOptions(
            MethodSpec.Builder method,
            String name,
            List<TemplateOpCode.Arg> posArgs,
            Map<String, TemplateOpCode.Arg> hashArgs,
            CodeBlock templates,
            boolean isBlock) {
        var pArgs = compilePositionalArgs(method, posArgs);
        var hArgs = compileHashArgs(method, hashArgs);
        return CodeBlock.of(
                "new $T(engine,$W$S,$Wdepth0,$W$L,$W$L,$W$L,$W$L)",
                OPTIONS_TYPE,
                name,
                pArgs,
                hArgs,
                templates != null
                        ? templates
                        : CodeBlock.of("$T.NOOP, $T.NOOP", TEMPLATE_BLOCK_TYPE, TEMPLATE_BLOCK_TYPE),
                isBlock);
    }

    private boolean isStrictOnStack() {
        return !strictStack.isEmpty() && strictStack.peek() == Boolean.TRUE;
    }

    private CodeBlock compilePath(String path) {
        if (path.equals("this") || path.equals(".")) return CodeBlock.of("depth0");

        var pathDepth = PathExpression.parse(path);
        var isData = pathDepth.data();
        var remainingPath = pathDepth.path();
        var depth = pathDepth.depth();

        var segments = segments(remainingPath);
        var strictMode = options.contains(CompilerOption.STRICT) && !isStrictOnStack();
        var lookupMethod = (options.contains(CompilerOption.COMPAT) && depth == 0) ? "lookupCompat" : "lookupProperty";
        var lookupType = CodeBlock.of("$L", strictMode ? "STRICT" : "DEFAULT");
        if (strictMode && !isData) {
            requireModelProperties(path, pathDepth, segments);
        }
        if (isData) {
            var root = stripBrackets(segments.getFirst());
            var current = depth == 0 && isBlockParam(root)
                    ? CodeBlock.of("engine.blockParam($S)", root)
                    : CodeBlock.of("engine.data($L, $S, $L)", depth, root, lookupType);
            for (var i = 1; i < segments.size(); i++) {
                current = CodeBlock.of(
                        "engine.$L($L,$W$S,$W$L)", lookupMethod, current, stripBrackets(segments.get(i)), lookupType);
            }
            return current;
        }

        var current = depth == 0 ? CodeBlock.of("depth0") : CodeBlock.of("engine.parent($L)", depth);
        if (remainingPath.isEmpty() || segments.isEmpty()) return current;

        var root = stripBrackets(segments.getFirst());
        var isBP = depth == 0 && !pathDepth.explicitlyContextBound() && isBlockParam(root);
        if (isBP) {
            current = CodeBlock.of("engine.blockParam($S)", root);
        } else {
            current = CodeBlock.of("engine.$L($L,$W$S,$W$L)", lookupMethod, current, root, lookupType);
        }

        for (var i = 1; i < segments.size(); i++) {
            current = CodeBlock.of(
                    "engine.lookupProperty($L,$W$S,$W$L)", current, stripBrackets(segments.get(i)), lookupType);
        }
        return current;
    }

    /**
     * STRICT lookups throw at render time on a missing property. When the context type is statically known the same
     * failure is reported at build time. Untyped ({@code Object}), {@code Map}, {@code List} and array contexts are
     * resolved dynamically and are never checked.
     */
    private void requireModelProperties(String path, PathExpression pathDepth, List<String> segments) {
        if (segments.isEmpty()) return;
        var root = stripBrackets(segments.getFirst());
        if (pathDepth.depth() == 0 && !pathDepth.explicitlyContextBound() && isBlockParam(root)) return;

        var type = getContextType(pathDepth.depth());
        for (var rawSegment : segments) {
            if (type == null || isDynamicType(type)) return;
            var segment = stripBrackets(rawSegment);
            var accessor = resolveAccessor(type, segment);
            if (accessor != null) {
                type = accessor.genericReturnType();
            } else if (contextHelper(type, segment) != null) {
                return;
            } else {
                throw errorReporter.createSourceException(
                        "'" + segment + "' not defined on " + type.typeName(), path, traceline, tracecolumn);
            }
        }
    }

    private boolean isDynamicType(CompilerType type) {
        return type.is("java.lang.Object")
                || type.isArray()
                || type.isAssignableTo("java.util.Map")
                || type.isAssignableTo("java.util.List");
    }

    private ChainResult compilePropertyChain(
            MethodSpec.Builder method,
            LexicalScope scope,
            int depth,
            List<PropertyAccessor> chain,
            String assignToVar) {

        var currentPhysicalType = getContextType(depth);
        CodeBlock currentBlock;

        if (depth == 0) {
            currentBlock = CodeBlock.of("depth0");
        } else {
            var parentVar = scope.generateName(null, "parent");
            if (currentPhysicalType != null && !currentPhysicalType.is("java.lang.Object")) {
                method.addStatement(
                        "var $L = ($T) engine.parent($L)", parentVar, currentPhysicalType.typeName(), depth);
            } else {
                method.addStatement("var $L = engine.parent($L)", parentVar, depth);
            }
            currentBlock = CodeBlock.of("$L", parentVar);
        }

        String previousVarName = null;
        var parentCanBeNull = declaredType.optionalValue() != null && depth == typeStack.size() - 1;

        for (var i = 0; i < chain.size(); i++) {
            var accessor = chain.get(i);
            var assignToExisting = i == chain.size() - 1 && assignToVar != null;

            var varName = assignToExisting ? assignToVar : scope.generateName(previousVarName, accessor.accessorName());

            var needsCast =
                    currentPhysicalType == null || !currentPhysicalType.isAssignableTo(accessor.declaringClass());
            var receiver = needsCast
                    ? CodeBlock.of("(($T) $L)", accessor.declaringClass().typeName(), currentBlock)
                    : currentBlock;
            var access = accessor.isMethod()
                    ? CodeBlock.of("$L.$N($L)", receiver, accessor.accessorName(), accessor.arguments())
                    : CodeBlock.of("$L.$N", receiver, accessor.accessorName());
            if (parentCanBeNull) {
                access = CodeBlock.of("$L != null ? $L : null", currentBlock, access);
            }
            method.addStatement((assignToExisting ? "$L" : "var $L") + " = $L", varName, access);

            parentCanBeNull |= !Boolean.FALSE.equals(accessor.isNullable());

            currentBlock = CodeBlock.of("$L", varName);
            previousVarName = varName;
            currentPhysicalType = accessor.genericReturnType();
        }

        return new ChainResult(currentBlock, currentPhysicalType, parentCanBeNull, previousVarName);
    }

    private CodeBlock resolvePartialName(MethodSpec.Builder method, boolean isDynamic, String path) {
        var name = resolveDynamicName(method, isDynamic, path);
        if (!policy.restrictsPartials()
                || (!isDynamic && (path.equals("@partial-block") || policy.allowsPartial(path)))) {
            return name;
        }
        if (!isDynamic) {
            method.beginControlFlow("if (engine.findInlinePartial($S) == null && engine.hasTemplate($S))", path, path);
            method.addStatement(
                    "throw new $T($S)",
                    IllegalArgumentException.class,
                    "Partial '" + path + "' is not allowed by the template policy");
            method.endControlFlow();
            return name;
        }
        var value = scopeStack.peek().generateName(null, "partialValue");
        var variable = scopeStack.peek().generateName(null, "partialName");
        method.addStatement("Object $L = $L", value, name);
        method.addStatement("var $L = $T.valueOf($L)", variable, String.class, value);
        var allowed = Objects.requireNonNull(policy.allowedPartials());
        var condition = CodeBlock.builder().add("!$S.equals($L)", "@partial-block", variable);
        allowed.stream().sorted().forEach(partial -> condition.add(" && !$S.equals($L)", partial, variable));
        method.beginControlFlow("if ($L)", condition.build());
        method.addStatement(
                "throw new $T($S + $L + $S)",
                IllegalArgumentException.class,
                "Partial '",
                variable,
                "' is not allowed by the template policy");
        method.endControlFlow();
        return CodeBlock.of("$L", value);
    }

    private CodeBlock resolveDynamicName(MethodSpec.Builder method, boolean isDynamic, String path) {
        if (!isDynamic) return CodeBlock.of("$S", path);
        var expression = dynamicNames.get(path);
        if (!expression.call().positionalArgs().isEmpty()
                || !expression.call().hashArgs().isEmpty()
                || isRuntimeHelper(expression.call().name())
                || resolveTarget(expression.call().name()) != null) {
            return compileArg(method, expression);
        }
        path = expression.call().name();

        var isSimpleId = !isBlockParam(path) && isSimpleId(path);

        var varName = scopeStack.peek().generateName(null, "name");
        method.addCode("Object $L;\n", varName);

        if (isSimpleId) {
            var scope = scopeStack.peek();
            var helperVar = beginHelperLookup(method, scope, path);
            method.addStatement(
                    "$L = engine.invokeHelper($L, $L)",
                    varName,
                    helperVar,
                    compileOptions(method, path, null, null, null, false));
            method.nextControlFlow("else");
            method.addStatement("$L = $L", varName, compilePath(path));

            method.beginControlFlow("if ($L == null)", varName);
            var missingVar = beginHelperLookup(method, scope, "helperMissing");
            method.addStatement(
                    "$L = engine.invokeHelper($L, $L)",
                    varName,
                    missingVar,
                    compileOptions(method, path, null, null, null, false));
            method.endControlFlow();
            method.endControlFlow();
            method.endControlFlow();
        } else {
            method.addStatement("$L = $L", varName, compilePath(path));
        }

        return CodeBlock.of("$L", varName);
    }

    private @Nullable String inlinePartialMark(MethodSpec.Builder method, String safeName, List<TemplateOpCode> body) {
        if (body.stream().noneMatch(TemplateOpCode.DecoratorBlock.class::isInstance)) {
            return null;
        }
        var inlinesVar = globalScope.generateName(null, safeName + "Inlines");
        method.addStatement("var $L = engine.markInlinePartials()", inlinesVar);
        return inlinesVar;
    }

    private String compileOverrideBlocks(
            MethodSpec.Builder method, String safeName, List<TemplateOpCode.DefineBlock> overrideBlocks) {
        var mapVar = globalScope.generateName(null, safeName);

        if (overrideBlocks.isEmpty()) {
            method.addStatement(
                    "$T<$T, $T> $L = $T.of()", Map.class, String.class, TEMPLATE_BLOCK_TYPE, mapVar, Map.class);
        } else {
            method.addStatement(
                    "$T<$T, $T> $L = new $T<>()", Map.class, String.class, TEMPLATE_BLOCK_TYPE, mapVar, HashMap.class);

            for (var defOp : overrideBlocks) {
                var overrideFnName = globalScope.generateName(null, safeName + "Fn");
                var overrideFnMethod = createMethod(overrideFnName, javadoc(defOp), getContextType(0));

                method.addStatement(
                        "$L.put($S, $L)",
                        mapVar,
                        defOp.name(),
                        compileTemplateBlock(defOp.defaultContent(), defOp.tag().source(), overrideFnMethod, null));
            }
        }
        return mapVar;
    }

    private CodeBlock defaultFalsyValue(CompilerType type) {
        if (!type.isPrimitive()) return CodeBlock.of("null");
        if (type.is("boolean")) return CodeBlock.of("false");
        if (type.is("long")) return CodeBlock.of("0L");
        if (type.is("float")) return CodeBlock.of("0.0f");
        if (type.is("double")) return CodeBlock.of("0.0d");
        if (type.is("char")) return CodeBlock.of("'\\u0000'");
        return CodeBlock.of("0");
    }

    // --- TRACE, JAVADOC, & TYPE FORMATTING ---

    private void trace(MethodSpec.Builder currentMethod, TemplateOpCode op, TracePointer trace) {
        if (op instanceof TemplateOpCode.Tracked tracked) {
            traceline = tracked.tag().line();
            tracecolumn = tracked.tag().column();

            // Conditionally emit bytecode to avoid duplicate setTrace calls on the same line
            if (tracked.tag().line() != trace.line || !tracked.tag().source().equals(trace.tag)) {
                currentMethod.addStatement(
                        "engine.setTrace($L, $L, $L)",
                        escapeJavaString(tracked.tag().source()),
                        tracked.tag().line(),
                        tracked.tag().column());
                trace.line = tracked.tag().line();
                trace.tag = tracked.tag().source();
            }
        }
    }

    private void writeStatic(MethodSpec.Builder currentMethod, TemplateOpCode.WriteStatic ws, boolean isLastOp) {
        if (ws.isEmpty()) return;
        var text = compileStaticChunk(ws.content(), "TEXT_");
        if (ws.lineEnds().length == 0) {
            currentMethod.addStatement("engine.write($N)", text);
        } else {
            currentMethod.addStatement("engine.writeStatic($N, inheritedIndent, $L)", text, isLastOp);
        }
    }

    /** Emits a single registry lookup and opens {@code if (helper != null)}; returns the helper variable. */
    private String beginHelperLookup(MethodSpec.Builder method, LexicalScope scope, String name) {
        var helperVar = scope.generateName(null, name + "Helper");
        method.addStatement("var $L = engine.getHelper($S)", helperVar, name);
        method.beginControlFlow("if ($L != null)", helperVar);
        return helperVar;
    }

    /** Hoists an immutable literal into a static field so rendering does not rebuild it. */
    private CodeBlock compileConstant(Class<?> type, String prefix, CodeBlock initializer) {
        var name = constants.computeIfAbsent(initializer.toString(), key -> {
            var field = globalScope.generateStaticName(prefix);
            templateClass.addField(FieldSpec.builder(type, field, Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL)
                    .initializer(initializer)
                    .build());
            return field;
        });
        return CodeBlock.of("$N", name);
    }

    private String compileStaticChunk(String text, String prefix) {
        return chunks.computeIfAbsent(text, chunk -> {
            var name = globalScope.generateStaticName(prefix);
            templateClass.addField(
                    FieldSpec.builder(StaticText.class, name, Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL)
                            .initializer("new $T($L)", StaticText.class, escapeJavaString(chunk))
                            .build());
            return name;
        });
    }

    private void comment(MethodSpec.Builder method, TemplateOpCode.Comment comment) {
        var cleanComment = comment.content()
                .replaceFirst("^\\{\\{!--?", "")
                .replaceFirst("--?}}$", "")
                .trim();
        if (cleanComment.contains("\n")) {
            method.addCode("/*\n$L\n*/\n", cleanComment);
        } else {
            method.addCode("// $L\n", cleanComment);
        }
    }

    private MethodSpec.Builder createMethod(String name, String javadoc, CompilerType contextType) {
        var mb = MethodSpec.methodBuilder(name)
                .addModifiers(Modifier.PRIVATE)
                .addJavadoc("$L", javadoc)
                .addParameter(SESSION_TYPE, "session")
                .addParameter(OBJECT_TYPE, contextType.is("java.lang.Object") ? "depth0" : "context");

        mb.addStatement("var engine = ($T) session", ENGINE_TYPE);

        if (!name.equals("render")) {
            mb.beginControlFlow("try");
        }

        if (contextType != null && !contextType.is("java.lang.Object")) {
            mb.addStatement("var depth0 = ($T) context", contextType.typeName());
        }

        mb.addStatement("var inheritedIndent = engine.getIndent()");

        return mb;
    }

    private String generateSemanticBlockName(String helperName, List<TemplateOpCode.Arg> args) {
        var base = sanitizeMethodName(helperName);

        // Fallback if there are no arguments (e.g., {{#hasThings}})
        if (args == null || args.isEmpty()) {
            return base + "Fn";
        }

        var suffixRaw = switch (args.getFirst()) {
            case TemplateOpCode.Arg.Path p -> p.name();
            case TemplateOpCode.Arg.Literal l -> l.toString();
            case TemplateOpCode.Arg.SubExpression sub -> sub.call().name();
            case null -> "";
        };

        if (suffixRaw == null || suffixRaw.isEmpty()) {
            return base + "Fn";
        }

        // Split on anything that isn't alphanumeric (handles dots, slashes, hyphens)
        var parts = suffixRaw.split("[^a-zA-Z0-9]+");
        var suffix = new StringBuilder();
        for (var part : parts) {
            if (!part.isEmpty()) {
                suffix.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
            }
        }

        // Fallback if the argument was entirely symbols (e.g., {{#with .}})
        if (suffix.isEmpty()) {
            return base + "Fn";
        }

        return base + suffix;
    }

    private String sanitizeMethodName(String name) {
        return sanitizeMethodName(name, "block");
    }

    private String sanitizeMethodName(String name, String defaultName) {
        if (name == null || name.isEmpty() || name.equals(".")) return "context";
        if (name.equals("this")) return "context";

        if (name.startsWith("@")) name = name.substring(1);

        var parts = name.split("-");
        var sb = new StringBuilder(parts[0]);
        for (var i = 1; i < parts.length; i++) {
            if (!parts[i].isEmpty()) {
                sb.append(Character.toUpperCase(parts[i].charAt(0))).append(parts[i].substring(1));
            }
        }

        var safeName = sb.toString().replaceAll("[^a-zA-Z0-9_]", "");

        if (safeName.isEmpty()) {
            return defaultName;
        }

        if (Character.isDigit(safeName.charAt(0))) {
            return "expr_" + safeName;
        }

        return safeName;
    }

    private boolean isBlockParam(String path) {
        if (activeBlockParams.isEmpty()) return false;
        var root = segments(path).stream().findFirst().orElse(path);
        for (var params : activeBlockParams) {
            if (params.contains(root)) return true;
        }
        return false;
    }

    private static String tagComment(String tag) {
        if (tag == null) return "";
        // Collapse all newlines, returns, and multiple spaces into a single space
        var clean = tag.replace("\n", " ")
                .replace("\r", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return clean.length() > 80 ? clean.substring(0, 77) + "..." : clean;
    }

    private String javadoc(TemplateOpCode.DefineBlock db) {
        return formatJavadocBlock(
                "Evaluates the default content for inline block", db.tag().source(), null);
    }

    private String javadoc(TemplateOpCode.InvokePartialBlock ipb) {
        return formatJavadocBlock(
                "Evaluates the nested block content for partial", ipb.tag().source(), null);
    }

    private String javadoc(TemplateOpCode.InheritPartial ip) {
        return formatJavadocBlock(
                "Evaluates the inherited layout blocks for", ip.tag().source(), null);
    }

    private String javadoc(TemplateOpCode.DecoratorBlock db) {
        return formatJavadocBlock("Evaluates the block for decorator", db.tag().source(), db.rawBody());
    }

    private String javadoc(TemplateOpCode.BranchBlock bb, boolean branch) {
        if (branch) {
            return formatJavadocBlock(
                    "Evaluates the truthy branch for", bb.tag().source(), bb.rawSectionBody());
        }
        var inverseTag =
                bb.rawInverseBody() != null && bb.rawInverseBody().trim().startsWith("{{")
                        ? "Inverse Block"
                        : bb.tag().source() + " (Inverse)";
        return formatJavadocBlock("Evaluates the falsy/inverse branch for", inverseTag, bb.rawInverseBody());
    }

    private boolean isVoidHelper(String name) {
        var overloads = overloadHelpers.get(name);
        if (overloads != null && overloads.size() > 1) return false;
        var target = resolveTarget(name);
        return target != null
                && target.helper() != null
                && target.helper().returnType().is("void");
    }

    private CompilerType getContextType(int depth) {
        if (typeStack.size() <= depth) return objectType;
        var it = typeStack.iterator();
        for (var i = 0; i < depth; i++) it.next();
        return it.next();
    }

    private CompilerType resolvePropertyType(CompilerType clazz, String property) {
        var accessor = resolveAccessor(clazz, property);
        return accessor != null ? accessor.genericReturnType() : objectType;
    }

    private CompilerType extractIterableType(CompilerType type) {
        return type.iterableType();
    }

    private @Nullable CompilerHelper contextHelper(@Nullable CompilerType clazz, String methodName) {
        if (clazz == null || clazz.is("java.lang.Object")) return null;

        var classHelpers = modelHelperCache.computeIfAbsent(clazz.typeName().toString(), k -> {
            var map = new HashMap<String, CompilerHelper>();
            for (var helper : clazz.helpers()) {
                map.put(helper.helperName(), helper);
            }
            // alias for collection like
            if (clazz.isAssignableTo("java.util.Collection")) {
                map.put("length", map.get("size"));
            }
            if (clazz.isArray()) {
                map.put("size", map.get("length"));
            }
            return map;
        });

        return classHelpers.get(methodName);
    }

    private @Nullable ResolvedTarget resolveTarget(@Nullable String path) {
        return resolveTarget(path, true);
    }

    /**
     * Resolves a path to a helper or property chain. A bare reference ({@code hasArgs == false}) never binds to a
     * helper whose first argument cannot take the context when the context type has a property with that name.
     */
    private @Nullable ResolvedTarget resolveTarget(@Nullable String path, boolean hasArgs) {
        if (path == null || path.isEmpty()) return null;
        if (isRuntimeHelper(path)) return null;

        if (path.startsWith("$")) {
            var namespacedHelper = knownHelpers.get(path);
            if (namespacedHelper != null) {
                return new ResolvedTarget(namespacedHelper, 0, false, List.of());
            }
        }

        var pathDepth = PathExpression.parse(path);
        if (pathDepth.data()) return null;
        var explicitlyContextBound = pathDepth.explicitlyContextBound();
        var depth = pathDepth.depth();
        var remainingPath = pathDepth.path();

        var segments = segments(remainingPath);

        if (segments.isEmpty()) return null;

        if (segments.size() > 1) {
            explicitlyContextBound = true;
        }

        if (!explicitlyContextBound) {
            var helper = knownHelpers.get(remainingPath);
            if (helper != null
                    && !hasArgs
                    && !acceptsContext(helper, getContextType(depth))
                    && resolveAccessor(getContextType(depth), remainingPath) != null) {
                helper = null;
            }
            if (helper != null) {
                return new ResolvedTarget(helper, depth, false, List.of());
            }
        }

        var methodName = stripBrackets(segments.getLast());
        var currentClass = getContextType(depth);

        if (depth == 0 && isBlockParam(stripBrackets(segments.getFirst()))) {
            return null;
        }

        var chain = new ArrayList<PropertyAccessor>();
        currentClass = unwrapOptional(chain, currentClass);
        for (var i = 0; i < segments.size() - 1; i++) {
            if (currentClass == null || currentClass.is("java.lang.Object")) return null;
            var segment = stripBrackets(segments.get(i));

            var accessor = resolveAccessor(currentClass, segment);
            if (accessor != null) {
                chain.add(accessor);
                currentClass = unwrapOptional(chain, accessor.genericReturnType());
            } else {
                return null;
            }
        }

        if (currentClass != null && !currentClass.is("java.lang.Object")) {
            var helper = contextHelper(currentClass, methodName);
            if (helper != null) {
                if (!acceptsArguments(helper) && !helper.returnType().is("void")) {
                    var finalAccessor = new PropertyAccessor(
                            helper.methodName(), true, helper.sourceType(), helper.returnType(), helper.nullable());
                    chain.add(finalAccessor);
                    return new ResolvedTarget(null, depth, true, chain);
                }

                return new ResolvedTarget(helper, depth, true, chain);
            }

            var finalAccessor = resolveAccessor(currentClass, methodName);
            if (finalAccessor != null) {
                chain.add(finalAccessor);
                unwrapOptional(chain, finalAccessor.genericReturnType());
                return new ResolvedTarget(null, depth, true, chain);
            }
        }

        return null;
    }

    private boolean isRuntimeHelper(String name) {
        if (!runtimeHelperNames.contains(name)) return false;
        var path = PathExpression.parse(name);
        return !path.data() && !path.explicitlyContextBound() && path.depth() == 0 && !isBlockParam(name);
    }

    private boolean acceptsContext(CompilerHelper helper, CompilerType context) {
        return helper.parameters().stream()
                .filter(param -> param.role() == CompilerHelper.Role.ARGUMENT && param.positionalIndex() == 0)
                .allMatch(param -> param.type().is("java.lang.Object") || context.isAssignableTo(param.type()));
    }

    private boolean acceptsArguments(CompilerHelper helper) {
        return helper.parameters().stream().anyMatch(param -> switch (param.role()) {
            case ARGUMENT, OPTIONS, FN, INVERSE -> true;
            default -> false;
        });
    }

    /** Appends an {@code orElse(null)} step when the type is an Optional; returns the resulting type. */
    private @Nullable CompilerType unwrapOptional(List<PropertyAccessor> chain, @Nullable CompilerType type) {
        var value = type == null ? null : type.optionalValue();
        if (value == null) return type;
        chain.add(new PropertyAccessor("orElse", true, type, value, true, "null"));
        return value;
    }

    private @Nullable PropertyAccessor resolveAccessor(@Nullable CompilerType clazz, String property) {
        if (clazz == null) return null;
        var accessor = clazz.accessor(property);
        return accessor == null
                ? null
                : new PropertyAccessor(
                        accessor.name(), accessor.method(), accessor.owner(), accessor.type(), accessor.nullable());
    }

    private void generateSource(TypeSpec.Builder templateClass, String source) {
        templateClass.addField(FieldSpec.builder(String.class, "TEMPLATE_SOURCE")
                .addModifiers(Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL)
                .initializer("$L", escapeJavaString(source))
                .build());

        templateClass.addMethod(MethodSpec.methodBuilder("getSource")
                .addAnnotation(Override.class)
                .addModifiers(Modifier.PUBLIC)
                .returns(String.class)
                .addStatement("return TEMPLATE_SOURCE")
                .build());
    }

    public static String escapeJavaString(String input) {
        // Modified UTF-8 needs at most three bytes per UTF-16 code unit. Avoid constant
        // concatenation: javac would fold it back into one oversized constant-pool entry.
        int chunkSize = 20000;
        if (input.length() > chunkSize) {
            var chunks = new StringJoiner(",\n", "java.lang.String.join(\"\", new String[] {\n", "\n})");
            for (int start = 0; start < input.length(); ) {
                int end = Math.min(input.length(), start + chunkSize);
                if (end < input.length()
                        && Character.isHighSurrogate(input.charAt(end - 1))
                        && Character.isLowSurrogate(input.charAt(end))) {
                    end--;
                }
                chunks.add(escapeJavaString(input.substring(start, end)));
                start = end;
            }
            return chunks.toString();
        }
        var sb = new StringBuilder(input.length() + 16);
        sb.append('"');
        for (var i = 0; i < input.length(); i++) {
            var c = input.charAt(i);
            switch (c) {
                case '\\' -> sb.append("\\\\");
                case '"' -> sb.append("\\\"");
                case '\b' -> sb.append("\\b");
                case '\t' -> sb.append("\\t");
                case '\n' -> sb.append("\\n");
                case '\f' -> sb.append("\\f");
                case '\r' -> sb.append("\\r");
                default -> {
                    if (c < 0x20 || c == '\u2028' || c == '\u2029') {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append('"');
        return sb.toString();
    }

    private String escapeJavadoc(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("@", "&#64;") // Prevent Javadoc from parsing @model or @key as annotations
                .replace("*/", "*&#47;"); // Prevent accidental Javadoc block termination
    }

    private String truncateTemplate(String text) {
        if (text == null) return "";
        var lines = text.trim().split("\\r?\\n");
        if (lines.length > 4) {
            return lines[0] + "\n" + lines[1] + "\n" + lines[2] + "\n...";
        }
        if (text.length() > 150) {
            return text.substring(0, 147) + "...";
        }
        return text.trim();
    }

    private String formatJavadocBlock(String description, String tag, String body) {
        var sb = new StringBuilder();
        sb.append(description).append(" <code>").append(escapeJavadoc(tag)).append("</code>\n");
        if (body != null && !body.isBlank()) {
            sb.append("<pre>\n").append(escapeJavadoc(truncateTemplate(body))).append("\n</pre>\n");
        }
        return sb.toString();
    }
}
