/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.compiler;

import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.FieldSpec;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import com.palantir.javapoet.TypeSpec;
import dev.handlebarsjava.ast.*;
import dev.handlebarsjava.internal.compiler.JavaGenerator;
import java.util.ArrayList;
import java.util.List;
import javax.lang.model.element.Modifier;

/** Emits constructor calls, not source parsing, in a lazy nested registry holder. */
final class DocumentSourceGenerator {
    private final TypeSpec.Builder holder;
    private int nextMethod;

    private DocumentSourceGenerator(String name) {
        holder = TypeSpec.classBuilder(name).addModifiers(Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL);
    }

    static TypeSpec generate(String name, TemplateNode document) {
        var generator = new DocumentSourceGenerator(name);
        var nodes = generator.list(document.nodes());
        generator.holder.addField(
                FieldSpec.builder(TemplateNode.class, "INSTANCE", Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL)
                        .initializer(
                                "new $T($L, $L, $L)",
                                TemplateNode.class,
                                string(document.templateName()),
                                string(document.source()),
                                nodes)
                        .build());
        return generator.holder.build();
    }

    private CodeBlock value(Object value) {
        if (value == null) return CodeBlock.of("null");
        return switch (value) {
            case String text -> string(text);
            case Boolean flag -> CodeBlock.of("$L", flag);
            case Enum<?> constant -> CodeBlock.of("$T.$L", constant.getDeclaringClass(), constant.name());
            case SourceSpan s ->
                CodeBlock.of(
                        "new $T($L, $L, $L, $L, $L, $L)",
                        SourceSpan.class,
                        s.startOffset(),
                        s.endOffset(),
                        s.startLine(),
                        s.startColumn(),
                        s.endLine(),
                        s.endColumn());
            case WhitespaceControl w -> construct(WhitespaceControl.class, w.left(), w.right());
            case Tag t -> construct(Tag.class, t.span(), t.whitespace());
            case BlockParamNode p -> construct(BlockParamNode.class, p.span(), p.name());
            case HashPairNode p -> construct(HashPairNode.class, p.span(), p.name(), p.value());
            case BranchNode b ->
                construct(BranchNode.class, b.span(), b.tag(), b.caret(), b.condition(), b.blockParams(), b.body());
            case Expression.PathNode p -> construct(Expression.PathNode.class, p.span(), p.path());
            case Expression.StringLiteralNode l ->
                construct(Expression.StringLiteralNode.class, l.span(), l.value(), l.doubleQuoted());
            case Expression.NumberLiteralNode l -> construct(Expression.NumberLiteralNode.class, l.span(), l.text());
            case Expression.BooleanLiteralNode l -> construct(Expression.BooleanLiteralNode.class, l.span(), l.value());
            case Expression.CallNode c ->
                construct(Expression.CallNode.class, c.span(), c.target(), c.arguments(), c.hash());
            case Expression.SubExpressionNode s -> construct(Expression.SubExpressionNode.class, s.span(), s.call());
            case Node.TextNode t -> construct(Node.TextNode.class, t.span(), t.text());
            case Node.CommentNode c ->
                construct(Node.CommentNode.class, c.span(), c.content(), c.block(), c.whitespace());
            case Node.DelimitersNode d -> construct(Node.DelimitersNode.class, d.span(), d.start(), d.end());
            case Node.ModelDirectiveNode d ->
                construct(Node.ModelDirectiveNode.class, d.span(), d.type(), d.whitespace());
            case Node.OutputNode o -> construct(Node.OutputNode.class, o.span(), o.call(), o.style(), o.whitespace());
            case Node.InlineDecoratorNode d ->
                construct(Node.InlineDecoratorNode.class, d.span(), d.call(), d.whitespace());
            case Node.BlockNode b ->
                construct(
                        Node.BlockNode.class,
                        b.span(),
                        b.kind(),
                        b.raw(),
                        b.head(),
                        b.blockParams(),
                        b.openTag(),
                        b.body(),
                        b.branches(),
                        b.closeTag(),
                        b.closeName());
            case Node.PartialNode p ->
                construct(
                        Node.PartialNode.class,
                        p.span(),
                        p.kind(),
                        p.name(),
                        p.context(),
                        p.hash(),
                        p.openTag(),
                        p.body(),
                        p.closeTag());
            case Node.BlockDefinitionNode b ->
                construct(
                        Node.BlockDefinitionNode.class,
                        b.span(),
                        b.name(),
                        b.openTag(),
                        b.body(),
                        b.closeTag(),
                        b.closeName());
            case List<?> elements -> list(elements);
            default ->
                throw new IllegalArgumentException(
                        "Unsupported ast value: " + value.getClass().getName());
        };
    }

    private CodeBlock construct(Class<?> type, Object... arguments) {
        var code = CodeBlock.builder().add("new $T(", type);
        for (int i = 0; i < arguments.length; i++) {
            if (i != 0) code.add(", ");
            code.add("$L", value(arguments[i]));
        }
        code.add(")");
        // A separate method for every record prevents large templates overflowing one method's bytecode.
        var method = "node" + nextMethod++;
        holder.addMethod(MethodSpec.methodBuilder(method)
                .addModifiers(Modifier.PRIVATE, Modifier.STATIC)
                .returns(type)
                .addStatement("return $L", code.build())
                .build());
        return CodeBlock.of("$N()", method);
    }

    private CodeBlock list(List<?> values) {
        if (values.isEmpty()) return CodeBlock.of("$T.of()", List.class);
        if (values.size() > 100) {
            Class<?> elementType = switch (values.getFirst()) {
                case Node ignored -> Node.class;
                case Expression ignored -> Expression.class;
                case BranchNode ignored -> BranchNode.class;
                case HashPairNode ignored -> HashPairNode.class;
                case BlockParamNode ignored -> BlockParamNode.class;
                default -> throw new IllegalArgumentException("Unsupported ast list");
            };
            var listType = ParameterizedTypeName.get(ClassName.get(List.class), ClassName.get(elementType));
            var method = "list" + nextMethod++;
            var builder = MethodSpec.methodBuilder(method)
                    .addModifiers(Modifier.PRIVATE, Modifier.STATIC)
                    .returns(listType)
                    .addStatement("var result = new $T<$T>($L)", ArrayList.class, elementType, values.size());
            for (int start = 0; start < values.size(); start += 100) {
                var chunk = values.subList(start, Math.min(start + 100, values.size()));
                var chunkMethod = "list" + nextMethod++;
                holder.addMethod(MethodSpec.methodBuilder(chunkMethod)
                        .addModifiers(Modifier.PRIVATE, Modifier.STATIC)
                        .returns(listType)
                        .addStatement("return $L", list(chunk))
                        .build());
                builder.addStatement("result.addAll($N())", chunkMethod);
            }
            holder.addMethod(
                    builder.addStatement("return $T.copyOf(result)", List.class).build());
            return CodeBlock.of("$N()", method);
        }
        var code = CodeBlock.builder().add("$T.of(", List.class);
        for (int i = 0; i < values.size(); i++) {
            if (i != 0) code.add(", ");
            code.add("$L", value(values.get(i)));
        }
        return code.add(")").build();
    }

    private static CodeBlock string(String text) {
        return CodeBlock.of("$L", JavaGenerator.escapeJavaString(text));
    }
}
