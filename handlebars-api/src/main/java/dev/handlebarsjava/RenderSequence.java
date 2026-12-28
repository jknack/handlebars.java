/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import dev.handlebarsjava.buffer.OutputBuffer;
import dev.handlebarsjava.buffer.OutputBufferFactory;
import dev.handlebarsjava.buffer.StaticText;
import dev.handlebarsjava.buffer.StringBuilderOutputBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Composable rendered output. The engine streams sequences without intermediate strings; character
 * access materializes and caches the result. Appended text is rendered verbatim, like template text,
 * not HTML-escaped. Escape untrusted values before appending them.
 *
 * <p>Sequences containing blocks belong to the current synchronous render. Do not retain them for
 * later renders or asynchronous use. They capture explicit context and scope, not the frame stack or
 * indentation. Streaming an unmaterialized sequence again re-executes its blocks. Materialize within
 * the active scope when a stable, reusable string is needed.
 */
public abstract sealed class RenderSequence implements CharSequence {
    private static final int INITIAL_CAPACITY = 128;
    private static final OutputBufferFactory BUFFERS = OutputBufferFactory.byteArray()
            .initialCapacity(INITIAL_CAPACITY)
            .maxPooled(0)
            .build();
    /** Follows a line break in verbatim text: the sequence continues without indentation, its caller may add one. */
    private static final StaticText NO_INDENT = new StaticText("");

    private @Nullable String materialized;
    /** Indentation that a block has left after the last line break of the materialized text. */
    private @Nullable StaticText nextIndent;

    private RenderSequence() {}

    /**
     * Returns a new builder for assembling a {@link RenderSequence}.
     *
     * @return a new sequence builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Returns an empty {@link RenderSequence}.
     *
     * @return an empty sequence
     */
    public static RenderSequence empty() {
        return Text.EMPTY;
    }

    static RenderSequence block(
            RenderSession session, TemplateBlock block, @Nullable Object context, BlockScope scope) {
        return block == TemplateBlock.NOOP ? Text.EMPTY : new Block((RenderContext) session, block, context, scope);
    }

    final void writeTo(RenderSession session) {
        if (materialized == null) {
            render(session);
        } else if (!materialized.isEmpty()) {
            // Only a block writes the waiting indentation. Text of a helper is written verbatim, even when the previous
            // block has just ended an indented line.
            if (this instanceof Block) session.flushIndent();
            session.buffer.write(materialized);
            session.pendingIndent =
                    materialized.endsWith("\n") ? Objects.requireNonNullElse(nextIndent, NO_INDENT) : null;
        }
    }

    abstract void render(RenderSession session);

    /** Whether there is text to write, without running any block to find out. */
    boolean hasText() {
        return materialized != null && !materialized.isEmpty();
    }

    /** Whether rendering is char-based; byte-oriented blocks need a byte buffer instead. */
    boolean textOutput() {
        return true;
    }

    @Override
    public final String toString() {
        if (materialized == null) {
            if (textOutput()) {
                var builder = new StringBuilder(INITIAL_CAPACITY);
                nextIndent = renderTo(new StringBuilderOutputBuffer(builder));
                materialized = builder.toString();
            } else {
                try (var output = BUFFERS.acquire()) {
                    nextIndent = renderTo(output);
                    materialized = output.toUtf8String();
                }
            }
        }
        return materialized;
    }

    private @Nullable StaticText renderTo(OutputBuffer output) {
        var session = new RenderSession(output);
        render(session);
        return session.pendingIndent;
    }

    @Override
    public final int length() {
        return toString().length();
    }

    @Override
    public final char charAt(int index) {
        return toString().charAt(index);
    }

    @Override
    public final CharSequence subSequence(int start, int end) {
        return toString().subSequence(start, end);
    }

    /** Builds immutable sequences, retaining nested sequences without materializing them. */
    public static final class Builder {
        private final List<RenderSequence> pieces = new ArrayList<>();

        private Builder() {}

        /**
         * Appends a sequence lazily; other character sequences are snapshotted as text. Null appends
         * {@code "null"}, matching string concatenation.
         *
         * @param value the character sequence or {@link RenderSequence} to append
         * @return this builder
         */
        public Builder append(@Nullable CharSequence value) {
            pieces.add(value instanceof RenderSequence sequence ? sequence : new Text(String.valueOf(value)));
            return this;
        }

        /**
         * Appends a sequence lazily, or the value's string representation.
         *
         * @param value the value to append
         * @return this builder
         */
        public Builder append(@Nullable Object value) {
            return append(value instanceof CharSequence text ? text : String.valueOf(value));
        }

        /**
         * Builds an immutable {@link RenderSequence} from the appended pieces.
         *
         * @return the built sequence
         */
        public RenderSequence build() {
            return switch (pieces.size()) {
                case 0 -> Text.EMPTY;
                case 1 -> pieces.getFirst();
                default -> new Composite(List.copyOf(pieces));
            };
        }
    }

    private static final class Text extends RenderSequence {
        private static final RenderSequence EMPTY = new Text("");

        private final String text;

        private Text(String text) {
            this.text = text;
            super.materialized = text;
        }

        @Override
        void render(RenderSession session) {
            session.buffer.write(text);
        }
    }

    private static final class Block extends RenderSequence {
        private final RenderContext engine;
        private final TemplateBlock block;
        private final @Nullable Object context;
        private final BlockScope scope;

        private Block(RenderContext engine, TemplateBlock block, @Nullable Object context, BlockScope scope) {
            this.engine = Objects.requireNonNull(engine, "session");
            this.block = Objects.requireNonNull(block, "block");
            this.context = context;
            this.scope = Objects.requireNonNull(scope, "scope");
        }

        @Override
        boolean textOutput() {
            return engine.buffer.isCharacterOutput();
        }

        @Override
        void render(RenderSession session) {
            if (session == engine) {
                block.accept(context, scope);
                return;
            }
            var original = engine.buffer;
            var pending = engine.pendingIndent;
            try {
                engine.setOut(session.buffer);
                engine.pendingIndent = session.pendingIndent;
                block.accept(context, scope);
            } finally {
                // The next block in the same output continues the line. Outside indented partials, a render does not
                // record its line breaks.
                session.pendingIndent = engine.pendingIndent;
                engine.setOut(original);
                engine.pendingIndent = pending;
            }
        }
    }

    private static final class Composite extends RenderSequence {
        private final List<RenderSequence> pieces;

        private Composite(List<RenderSequence> pieces) {
            this.pieces = pieces;
        }

        @Override
        boolean textOutput() {
            return pieces.stream().allMatch(RenderSequence::textOutput);
        }

        @Override
        void render(RenderSession session) {
            for (var piece : pieces) {
                piece.writeTo(session);
            }
        }

        @Override
        boolean hasText() {
            if (super.hasText()) return true;
            // A loop, not a stream: sequences can be nested deeply, and this must not need more stack than render().
            for (var piece : pieces) {
                if (piece.hasText()) return true;
            }
            return false;
        }
    }
}
