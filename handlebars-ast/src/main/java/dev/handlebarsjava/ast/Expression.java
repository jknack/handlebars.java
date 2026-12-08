/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.ast;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

/** Expressions appearing inside tags. */
public sealed interface Expression extends SyntaxNode {

    /**
     * A path exactly as written, e.g. {@code ../foo.[bar baz]}.
     *
     * @param span source span of the path expression
     * @param path raw path text
     */
    record PathNode(SourceSpan span, String path) implements Expression {
        @Override
        public String toString() {
            return AstRenderer.render(this);
        }

        /**
         * Splits {@code path} on {@code .} and {@code /} outside of brackets. Segments keep their
         * brackets; leading {@code ..} and {@code .} are segments of their own.
         *
         * @return immutable list of path segments
         */
        public List<String> segments() {
            var segments = new ArrayList<String>();
            int i = 0;
            while (true) {
                if (path.startsWith("../", i)) {
                    segments.add("..");
                    i += 3;
                } else if (path.startsWith("./", i)) {
                    segments.add(".");
                    i += 2;
                } else {
                    break;
                }
            }
            var rest = path.substring(i);
            if (rest.equals(".") || rest.equals("..")) {
                segments.add(rest);
                return List.copyOf(segments);
            }
            var current = new StringBuilder();
            boolean bracket = false;
            for (int j = 0; j < rest.length(); j++) {
                char c = rest.charAt(j);
                if (c == '[') bracket = true;
                if (c == ']') bracket = false;
                if (!bracket && (c == '/' || c == '.')) {
                    if (!current.isEmpty()) {
                        segments.add(current.toString());
                        current.setLength(0);
                    }
                } else {
                    current.append(c);
                }
            }
            if (!current.isEmpty()) segments.add(current.toString());
            return List.copyOf(segments);
        }

        @Override
        public List<SyntaxNode> children() {
            return List.of();
        }
    }

    /** Marker supertype for literal expressions (string, number, boolean). */
    sealed interface Literal extends Expression {}

    /**
     * Quoted string literal; {@code value} is unescaped.
     *
     * @param span source span including surrounding quotes
     * @param value unescaped string value
     * @param doubleQuoted {@code true} if written with double quotes, {@code false} for single quotes
     */
    record StringLiteralNode(SourceSpan span, String value, boolean doubleQuoted) implements Literal {
        @Override
        public String toString() {
            return AstRenderer.render(this);
        }

        @Override
        public List<SyntaxNode> children() {
            return List.of();
        }
    }

    /**
     * Numeric literal kept as written.
     *
     * @param span source span of the number literal
     * @param text raw numeric literal text
     */
    record NumberLiteralNode(SourceSpan span, String text) implements Literal {
        @Override
        public String toString() {
            return AstRenderer.render(this);
        }

        /**
         * Parses {@link #text()} as {@link Integer}, {@link Long}, {@link BigInteger}, or {@link Double},
         * following the compiler's literal rules.
         *
         * @return parsed numeric value
         */
        public Number value() {
            if (text.indexOf('.') >= 0) return Double.valueOf(text);
            var number = new BigInteger(text);
            if (number.bitLength() < 32) return number.intValue();
            if (number.bitLength() < 64) return number.longValue();
            return number;
        }

        @Override
        public List<SyntaxNode> children() {
            return List.of();
        }
    }

    /**
     * Boolean literal ({@code true} or {@code false}).
     *
     * @param span source span of the boolean literal
     * @param value boolean value
     */
    record BooleanLiteralNode(SourceSpan span, boolean value) implements Literal {
        @Override
        public String toString() {
            return AstRenderer.render(this);
        }

        @Override
        public List<SyntaxNode> children() {
            return List.of();
        }
    }

    /**
     * Name followed by positional arguments and hash pairs. A bare {@code {{foo}}} is a call with no
     * arguments.
     *
     * @param span source span of the call expression
     * @param target a {@link PathNode} or {@link Literal}
     * @param arguments positional argument expressions
     * @param hash named hash parameter pairs
     */
    record CallNode(SourceSpan span, Expression target, List<Expression> arguments, List<HashPairNode> hash)
            implements Expression {
        @Override
        public String toString() {
            return AstRenderer.render(this);
        }

        /** Normalizes argument and hash lists to unmodifiable copies. */
        public CallNode {
            arguments = List.copyOf(arguments);
            hash = List.copyOf(hash);
        }

        /**
         * Returns whether this call has neither positional arguments nor hash parameters.
         *
         * @return {@code true} if {@code arguments} and {@code hash} are both empty
         */
        public boolean bare() {
            return arguments.isEmpty() && hash.isEmpty();
        }

        @Override
        public List<SyntaxNode> children() {
            var all = new ArrayList<SyntaxNode>();
            all.add(target);
            all.addAll(arguments);
            all.addAll(hash);
            return List.copyOf(all);
        }
    }

    /**
     * Parenthesized call; the span includes the parentheses.
     *
     * @param span source span including enclosing parentheses
     * @param call the inner call expression
     */
    record SubExpressionNode(SourceSpan span, CallNode call) implements Expression {
        @Override
        public String toString() {
            return AstRenderer.render(this);
        }

        @Override
        public List<SyntaxNode> children() {
            return List.of(call);
        }
    }
}
