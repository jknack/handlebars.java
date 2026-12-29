/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.parser;

import dev.handlebarsjava.buffer.StaticText;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Intermediate opcode instructions produced by {@link HandlebarsParser} for both the AOT compiler and runtime
 * interpreter.
 */
public sealed interface TemplateOpCode {

    /**
     * Original token text and location, independent of the parser implementation.
     *
     * @param text Original spelling, including quotes or numeric formatting.
     * @param line One-based source line.
     * @param column Zero-based column within the source line.
     */
    record Symbol(String text, int line, int column) {}

    /**
     * Marker interface for any tag that participates in Handlebars' standalone line whitespace
     * removal rules (e.g., blocks and partials).
     */
    sealed interface StandaloneTag extends TemplateOpCode
            permits InvokePartial,
                    InvokePartialBlock,
                    BranchBlock,
                    Comment,
                    SetDelimiter,
                    DefineBlock,
                    InheritPartial,
                    InvokeDecorator,
                    DecoratorBlock {}

    /**
     * Original tag text and its one-based source location.
     *
     * @param source original tag text
     * @param line 1-based source line number
     * @param column 1-based source column number
     */
    record Tag(String source, int line, int column) {}

    /** Opcode backed by a source {@link Tag} for runtime trace and error reporting. */
    interface Tracked {
        /**
         * Returns the source tag associated with this instruction.
         *
         * @return source tag metadata
         */
        Tag tag();
    }

    /**
     * Raw unencoded static text segment before whitespace trimming and UTF-8 static encoding.
     *
     * @param content literal text content
     */
    record WriteText(String content) implements TemplateOpCode {}

    /** Pre-encoded static text segment carrying UTF-8 bytes and precomputed newline offsets. */
    final class WriteStatic implements TemplateOpCode {
        private final StaticText text;

        private WriteStatic(String text) {
            this.text = new StaticText(text);
        }

        /**
         * Encodes literal {@code text} as a {@link WriteStatic} instruction.
         *
         * @param text literal text content
         * @return encoded static instruction
         */
        public static WriteStatic fromText(String text) {
            return new WriteStatic(text);
        }

        /**
         * Combines a static-only program, or returns {@code null} if execution is required.
         *
         * @param program instruction list to inspect
         * @return combined static segment, or {@code null} if any non-static instruction is present
         */
        public static @Nullable WriteStatic fromProgram(List<TemplateOpCode> program) {
            var text = new StringBuilder();
            for (var op : program) {
                switch (op) {
                    case WriteStatic literal -> text.append(literal.content());
                    case Comment ignored -> {}
                    case SetDelimiter ignored -> {}
                    default -> {
                        return null;
                    }
                }
            }
            return fromText(text.toString());
        }

        /**
         * UTF-8 text. Read-only by convention; callers must not modify the returned array.
         *
         * @return UTF-8 encoded bytes
         */
        public byte[] bytes() {
            return text.bytes();
        }

        /**
         * Offsets just past each {@code '\n'} in {@link #bytes()}. Read-only by convention.
         *
         * @return byte offsets immediately following each newline
         */
        public int[] lineEnds() {
            return text.lineEnds();
        }

        /**
         * Returns whether this segment contains zero bytes.
         *
         * @return {@code true} if empty
         */
        public boolean isEmpty() {
            return bytes().length == 0;
        }

        /**
         * Returns the shared {@link StaticText} wrapper for direct buffer output.
         *
         * @return pre-encoded static text holder
         */
        public StaticText outputText() {
            return text;
        }

        /**
         * Original text, retained for character output and source generation.
         *
         * @return decoded literal text
         */
        public String content() {
            return text.toString();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof WriteStatic that && Arrays.equals(bytes(), that.bytes());
        }

        @Override
        public int hashCode() {
            return Arrays.hashCode(bytes());
        }

        @Override
        public String toString() {
            return "WriteStatic[" + content() + "]";
        }
    }

    /**
     * Resolves and outputs a bare path expression ({@code {{foo}}}, {@code {{{foo}}}}, or {@code {{&foo}}}).
     *
     * @param path raw path expression
     * @param escaped {@code true} to apply escaping, {@code false} for triple/ampersand output
     * @param stripLeft {@code true} if the opening delimiter carried {@code ~}
     * @param stripRight {@code true} if the closing delimiter carried {@code ~}
     * @param tag source tag metadata
     */
    record ResolvePath(String path, boolean escaped, boolean stripLeft, boolean stripRight, Tag tag)
            implements TemplateOpCode, Tracked {}

    /**
     * Invocation metadata shared by helpers, decorators, blocks, and subexpressions.
     *
     * @param name target helper, decorator, or property name
     * @param positionalArgs ordered positional arguments
     * @param hashArgs named hash arguments preserving source order
     */
    record Call(String name, List<Arg> positionalArgs, Map<String, Arg> hashArgs) {}

    /** Instruction or argument carrying a {@link Call} invocation descriptor. */
    interface Called {
        /**
         * Returns the invocation descriptor.
         *
         * @return call metadata
         */
        Call call();
    }

    /** Argument passed to a helper, block, decorator, subexpression, or partial. */
    sealed interface Arg {

        /**
         * Returns the source token symbol for this argument.
         *
         * @return argument source symbol
         */
        Symbol symbol();

        /**
         * Context or {@code @data} path argument.
         *
         * @param name raw path string
         * @param symbol token symbol and location
         */
        record Path(String name, Symbol symbol) implements Arg {
            @Override
            public String toString() {
                return name;
            }
        }

        /**
         * Constant string, numeric, or boolean literal argument.
         *
         * @param value decoded Java literal value ({@link String}, {@link Number}, or {@link Boolean})
         * @param symbol original token symbol and location
         */
        record Literal(Object value, Symbol symbol) implements Arg {
            /**
             * Returns the unescaped string for quoted literals, or the original spelling for numeric and boolean
             * literals.
             *
             * @return text form of this literal
             */
            public String textValue() {
                return value instanceof String text ? text : symbol.text();
            }

            @Override
            public String toString() {
                return symbol.text();
            }
        }

        /**
         * Parenthesized helper subexpression argument.
         *
         * @param call nested helper invocation
         * @param symbol token symbol and location
         */
        record SubExpression(Call call, Symbol symbol) implements Arg, Called {
            @Override
            public String toString() {
                return call.name();
            }
        }
    }

    /**
     * Helper or method invocation mustache ({@code {{helper args...}}}).
     *
     * @param call helper invocation descriptor
     * @param escaped {@code true} to apply escaping, {@code false} for triple/ampersand output
     * @param stripLeft {@code true} if the opening delimiter carried {@code ~}
     * @param stripRight {@code true} if the closing delimiter carried {@code ~}
     * @param tag source tag metadata
     */
    record InvokeHelper(Call call, boolean escaped, boolean stripLeft, boolean stripRight, Tag tag)
            implements TemplateOpCode, Tracked, Called {}

    /**
     * Inline decorator invocation ({@code {{* name args...}}}).
     *
     * @param call decorator invocation descriptor
     * @param stripLeft {@code true} if the opening delimiter carried {@code ~}
     * @param stripRight {@code true} if the closing delimiter carried {@code ~}
     * @param tag source tag metadata
     */
    record InvokeDecorator(Call call, boolean stripLeft, boolean stripRight, Tag tag)
            implements StandaloneTag, Tracked, Called {}

    /**
     * Block decorator invocation ({@code {{#* name args...}} ... {{/name}}}).
     *
     * @param call decorator invocation descriptor
     * @param blockParams declared block parameter names
     * @param openLeft {@code true} if the opening tag left delimiter carried {@code ~}
     * @param openRight {@code true} if the opening tag right delimiter carried {@code ~}
     * @param closeLeft {@code true} if the closing tag left delimiter carried {@code ~}
     * @param closeRight {@code true} if the closing tag right delimiter carried {@code ~}
     * @param body decorator body instructions
     * @param rawBody raw unparsed body source, if retained
     * @param tag opening tag metadata
     * @param closeTag closing tag source text
     */
    record DecoratorBlock(
            Call call,
            List<String> blockParams,
            boolean openLeft,
            boolean openRight,
            boolean closeLeft,
            boolean closeRight,
            List<TemplateOpCode> body,
            String rawBody,
            Tag tag,
            String closeTag)
            implements StandaloneTag, Tracked, Called {
        /**
         * Returns a copy of this decorator block with a replaced instruction body.
         *
         * @param body optimized body instructions
         * @return updated decorator block instruction
         */
        public DecoratorBlock withBody(List<TemplateOpCode> body) {
            return new DecoratorBlock(
                    call, blockParams, openLeft, openRight, closeLeft, closeRight, body, rawBody, tag, closeTag);
        }
    }

    /**
     * Partial inclusion ({@code {{> partial}}}).
     *
     * @param name static partial name or synthetic dynamic-name key
     * @param isDynamic {@code true} if {@code name} references a dynamic-name subexpression
     * @param contextArg optional explicit context argument, or {@code null}
     * @param hashArgs hash parameters passed to the partial
     * @param stripLeft {@code true} if the opening delimiter carried {@code ~}
     * @param stripRight {@code true} if the closing delimiter carried {@code ~}
     * @param indent standalone leading whitespace indentation inherited by the partial
     * @param tag source tag metadata
     */
    record InvokePartial(
            String name,
            boolean isDynamic,
            Arg contextArg,
            Map<String, Arg> hashArgs,
            boolean stripLeft,
            boolean stripRight,
            String indent,
            Tag tag)
            implements StandaloneTag, Tracked {
        /**
         * Returns a copy of this partial instruction with the specified standalone indentation prefix.
         *
         * @param indent leading indentation string
         * @return updated partial instruction
         */
        public InvokePartial withIndent(String indent) {
            return new InvokePartial(name, isDynamic, contextArg, hashArgs, stripLeft, stripRight, indent, tag);
        }
    }

    /**
     * Partial block invocation ({@code {{#> partial}}...{{/partial}}}).
     *
     * @param name static partial name or synthetic dynamic-name key
     * @param isDynamic {@code true} if {@code name} references a dynamic-name subexpression
     * @param contextArg optional explicit context argument, or {@code null}
     * @param hashArgs hash parameters passed to the partial
     * @param openLeft whitespace control on the left of the opening tag
     * @param openRight whitespace control on the right of the opening tag
     * @param closeLeft whitespace control on the left of the closing tag
     * @param closeRight whitespace control on the right of the closing tag
     * @param defaultBlock fallback block body instructions
     * @param tag opening tag metadata
     * @param closeTag closing tag source text
     */
    record InvokePartialBlock(
            String name,
            boolean isDynamic,
            Arg contextArg,
            Map<String, Arg> hashArgs,
            boolean openLeft,
            boolean openRight,
            boolean closeLeft,
            boolean closeRight,
            List<TemplateOpCode> defaultBlock,
            Tag tag,
            String closeTag)
            implements StandaloneTag, Tracked {
        /**
         * Returns a copy of this partial block with a replaced fallback instruction body.
         *
         * @param defaultBlock optimized fallback instructions
         * @return updated partial block instruction
         */
        public InvokePartialBlock withDefaultBlock(List<TemplateOpCode> defaultBlock) {
            return new InvokePartialBlock(
                    name,
                    isDynamic,
                    contextArg,
                    hashArgs,
                    openLeft,
                    openRight,
                    closeLeft,
                    closeRight,
                    defaultBlock,
                    tag,
                    closeTag);
        }
    }

    /**
     * Block helper, section, or inverted section ({@code {{#...}}} / {@code {{^...}}}) with optional inverse branch.
     *
     * @param call block helper or path invocation descriptor
     * @param blockParams declared {@code as |...|} block parameter names
     * @param openLeft {@code true} if the opening tag left delimiter carried {@code ~}
     * @param openRight {@code true} if the opening tag right delimiter carried {@code ~}
     * @param elseLeft {@code true} if the {@code else} tag left delimiter carried {@code ~}
     * @param elseRight {@code true} if the {@code else} tag right delimiter carried {@code ~}
     * @param closeLeft {@code true} if the closing tag left delimiter carried {@code ~}
     * @param closeRight {@code true} if the closing tag right delimiter carried {@code ~}
     * @param truthyBranch primary block body instructions
     * @param falsyBranch inverse ({@code else}) branch instructions
     * @param rawSectionBody raw template text of the primary branch
     * @param rawInverseBody raw template text of the inverse branch
     * @param currentStartDelim active opening delimiter at this block
     * @param currentEndDelim active closing delimiter at this block
     * @param tag opening tag metadata
     * @param closeTag closing tag source text
     * @param inverted {@code true} for inverted sections ({@code {{^...}}})
     */
    record BranchBlock(
            Call call,
            List<String> blockParams,
            boolean openLeft,
            boolean openRight,
            boolean elseLeft,
            boolean elseRight,
            boolean closeLeft,
            boolean closeRight,
            List<TemplateOpCode> truthyBranch,
            List<TemplateOpCode> falsyBranch,
            String rawSectionBody,
            String rawInverseBody,
            String currentStartDelim,
            String currentEndDelim,
            Tag tag,
            String closeTag,
            boolean inverted)
            implements StandaloneTag, Tracked, Called {

        /**
         * Returns a copy of this branch block with replaced primary and inverse instruction lists.
         *
         * @param truthyBranch optimized primary branch instructions
         * @param falsyBranch optimized inverse branch instructions
         * @return updated branch block instruction
         */
        public BranchBlock withBranches(List<TemplateOpCode> truthyBranch, List<TemplateOpCode> falsyBranch) {
            return new BranchBlock(
                    call,
                    blockParams,
                    openLeft,
                    openRight,
                    elseLeft,
                    elseRight,
                    closeLeft,
                    closeRight,
                    truthyBranch,
                    falsyBranch,
                    rawSectionBody,
                    rawInverseBody,
                    currentStartDelim,
                    currentEndDelim,
                    tag,
                    closeTag,
                    inverted);
        }
    }

    /**
     * Comment directive ({@code {{! ...}}} or {@code {{!-- ... --}}}), retained for whitespace trimming.
     *
     * @param content comment text
     * @param stripLeft {@code true} if the opening delimiter carried {@code ~}
     * @param stripRight {@code true} if the closing delimiter carried {@code ~}
     */
    record Comment(String content, boolean stripLeft, boolean stripRight) implements StandaloneTag {}

    /** Delimiter change marker ({@code {{=<% %>=}}}), retained for standalone line whitespace removal. */
    record SetDelimiter() implements StandaloneTag {}

    /**
     * Named template inheritance block definition ({@code {{$name}} default {{/name}}}).
     *
     * @param name block name
     * @param defaultContent default body instructions rendered when no override is supplied
     * @param indent standalone leading whitespace indentation
     * @param tag opening tag metadata
     * @param closeTag closing tag source text
     */
    record DefineBlock(String name, List<TemplateOpCode> defaultContent, String indent, Tag tag, String closeTag)
            implements StandaloneTag, Tracked {
        /**
         * Returns a copy of this block definition with updated default content.
         *
         * @param defaultContent optimized default instructions
         * @return updated block definition instruction
         */
        public DefineBlock withDefaultContent(List<TemplateOpCode> defaultContent) {
            return withDefaultContent(defaultContent, indent);
        }

        /**
         * Returns a copy of this block definition with updated default content and standalone indentation.
         *
         * @param defaultContent optimized default instructions
         * @param indent leading indentation string
         * @return updated block definition instruction
         */
        public DefineBlock withDefaultContent(List<TemplateOpCode> defaultContent, String indent) {
            return new DefineBlock(name, defaultContent, indent, tag, closeTag);
        }
    }

    /**
     * Template inheritance partial invocation ({@code {{< layout}}...{{/layout}}}).
     *
     * @param name static partial name or synthetic dynamic-name key
     * @param isDynamic {@code true} if {@code name} references a dynamic-name subexpression
     * @param contextArg optional explicit context argument, or {@code null}
     * @param hashArgs hash parameters passed to the parent template
     * @param body body instructions supplying block overrides
     * @param indent standalone leading whitespace indentation
     * @param tag opening tag metadata
     * @param closeTag closing tag source text
     */
    record InheritPartial(
            String name,
            boolean isDynamic,
            Arg contextArg,
            Map<String, Arg> hashArgs,
            List<TemplateOpCode> body,
            String indent,
            Tag tag,
            String closeTag)
            implements StandaloneTag, Tracked {
        /**
         * Returns a copy of this inheritance instruction with updated body instructions.
         *
         * @param body optimized override instructions
         * @return updated inheritance instruction
         */
        public InheritPartial withBody(List<TemplateOpCode> body) {
            return withBody(body, indent);
        }

        /**
         * Returns a copy of this inheritance instruction with updated body instructions and standalone indentation.
         *
         * @param body optimized override instructions
         * @param indent leading indentation string
         * @return updated inheritance instruction
         */
        public InheritPartial withBody(List<TemplateOpCode> body, String indent) {
            return new InheritPartial(name, isDynamic, contextArg, hashArgs, body, indent, tag, closeTag);
        }
    }
}
