/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import dev.handlebarsjava.buffer.StaticText;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** Represents a compiled block of template code (the inside of a Block Helper). */
public class TemplateBlock {
    // Declared before NOOP because its constructor reads this field.
    private static final String[] EMPTY_PARAMS = new String[0];

    /** Empty block that produces no output. */
    public static final TemplateBlock NOOP = new TemplateBlock() {
        @Override
        public void accept(@Nullable Object context) {}

        @Override
        public void accept(@Nullable Object context, BlockScope scope) {}

        @Override
        ExecutableTemplate<Object> toTemplate() {
            return ExecutableTemplate.NOOP;
        }

        @Override
        public String toString() {
            return "";
        }
    };

    /** Compiled body callback executed by a {@link TemplateBlock}. */
    @FunctionalInterface
    public interface ExecutableBlock {
        /**
         * Renders the block body using the supplied session and context.
         *
         * @param engine the active render session
         * @param context the block context object, or {@code null}
         */
        void accept(RenderSession engine, Object context);
    }

    private final RenderSession engine;
    private final RenderContext renderContext;
    private final String source;
    private final ExecutableBlock chunk;

    /** Declared block parameter names ({@code as |...|}), in declaration order. */
    public final String[] blockParams;

    private TemplateBlock() {
        this(null, null, null, null);
    }

    private TemplateBlock(RenderSession engine, String source, ExecutableBlock chunk, String @Nullable [] blockParams) {
        this.engine = engine;
        this.renderContext = (RenderContext) engine;
        this.source = source;
        this.chunk = chunk;
        this.blockParams = blockParams == null ? EMPTY_PARAMS : blockParams;
    }

    /**
     * Executes this block against {@code context} with an empty {@link BlockScope}.
     *
     * @param context the context object for the block, or {@code null}
     */
    public void accept(@Nullable Object context) {
        accept(context, BlockScope.EMPTY);
    }

    /**
     * Executes this block against {@code context} with the given {@link BlockScope}.
     *
     * @param context the context object for the block, or {@code null}
     * @param scope additional data variables and block parameters for the block
     */
    public void accept(@Nullable Object context, BlockScope scope) {
        var push = shouldPushFrame(context, scope);
        if (push) pushFrame(context, scope);
        try {
            chunk.accept(engine, context);
        } finally {
            if (push) renderContext.popFrame();
        }
    }

    /**
     * Same as {@link #accept(Object)}, but returns the block output as a sequence.
     *
     * @param context the context object for the block, or {@code null}
     * @return a render-scoped sequence producing the block output
     */
    public RenderSequence apply(@Nullable Object context) {
        return apply(context, BlockScope.EMPTY);
    }

    /**
     * Same as {@link #accept(Object, BlockScope)}, but returns the block output as a sequence.
     *
     * @param context the context object for the block, or {@code null}
     * @param scope additional data variables and block parameters for the block
     * @return a render-scoped sequence producing the block output
     */
    public RenderSequence apply(@Nullable Object context, BlockScope scope) {
        return RenderSequence.block(renderContext, this, context, scope);
    }

    void acceptEach(Object context, int index, Object key, boolean first, boolean last) {
        if (this == NOOP) {
            return;
        }
        renderContext.pushEachFrame(context, index, key, first, last, blockParams);
        try {
            chunk.accept(engine, context);
        } finally {
            renderContext.popFrame();
        }
    }

    private boolean shouldPushFrame(Object context, BlockScope scope) {
        return
        // context changed?
        !Objects.equals(context, renderContext.peekFrame())
                ||
                // has block data
                !scope.data().isEmpty()
                || scope.blockParams().length > 0;
    }

    private void pushFrame(Object context, BlockScope scope) {
        renderContext.pushFrame(context);
        if (blockParams.length > 0) {
            var blockParamValues = scope.blockParams();
            var len = Math.min(blockParams.length, blockParamValues.length);
            for (int i = 0; i < len; i++) {
                renderContext.setBlockParam(blockParams[i], blockParamValues[i]);
            }
        }
        scope.data().forEach(renderContext::setData);
    }

    @Override
    public String toString() {
        return source;
    }

    ExecutableTemplate<Object> toTemplate() {
        return (engine, context) -> accept(context, BlockScope.EMPTY);
    }

    /**
     * Creates a session-bound {@link TemplateBlock} backed by an {@link ExecutableBlock}.
     *
     * @param ctx the active render session
     * @param source the original template source for this block
     * @param chunk the executable block body
     * @param blockParams declared block parameter names, or {@code null} for none
     * @return the created template block
     */
    public static TemplateBlock create(RenderSession ctx, String source, ExecutableBlock chunk, String[] blockParams) {
        return new TemplateBlock(ctx, source, chunk, blockParams);
    }

    /**
     * Creates a session-bound block that writes only static UTF-8 text, without a callback or context
     * frame. Source is the original block body, not necessarily the rendered text. The text and line
     * offsets are shared read-only and must not be modified after construction.
     *
     * @param ctx the active render session
     * @param source the original template source for this block
     * @param text pre-encoded UTF-8 bytes
     * @param lineEnds byte offsets immediately following each {@code '\n'} in {@code text}
     * @param blockParams declared block parameter names, or {@code null} for none
     * @return the created static template block
     */
    public static TemplateBlock staticText(
            RenderSession ctx, String source, byte[] text, int[] lineEnds, String[] blockParams) {
        return new ByteStaticTextBlock(ctx, source, text, lineEnds, blockParams);
    }

    /**
     * Creates a static block that supports both native text and pre-encoded byte output.
     *
     * @param ctx the active render session
     * @param source the original template source for this block
     * @param text pre-prepared static text
     * @param blockParams declared block parameter names, or {@code null} for none
     * @return the created static template block
     */
    public static TemplateBlock staticText(
            RenderSession ctx, String source, StaticText text, String @Nullable [] blockParams) {
        return new StaticTextBlock(ctx, source, text, blockParams);
    }

    private static final class StaticTextBlock extends TemplateBlock {
        private final RenderContext output;
        private final StaticText text;

        private StaticTextBlock(RenderSession ctx, String source, StaticText text, String @Nullable [] blockParams) {
            super(ctx, source, null, blockParams);
            output = (RenderContext) ctx;
            this.text = text;
        }

        @Override
        public void accept(@Nullable Object context, BlockScope scope) {
            output.writeStatic(text, output.getIndent(), true);
        }

        @Override
        void acceptEach(Object context, int index, Object key, boolean first, boolean last) {
            accept(context);
        }
    }

    private static final class ByteStaticTextBlock extends TemplateBlock {
        private final RenderContext output;
        private final byte[] text;
        private final int[] lineEnds;

        private ByteStaticTextBlock(
                RenderSession ctx, String source, byte[] text, int[] lineEnds, String[] blockParams) {
            super(ctx, source, null, blockParams);
            output = (RenderContext) ctx;
            this.text = text;
            this.lineEnds = lineEnds;
        }

        @Override
        public void accept(@Nullable Object context, BlockScope scope) {
            var indent = output.getIndent();
            output.writeStatic(text, lineEnds, indent == null ? null : indent.bytes(), true);
        }

        @Override
        void acceptEach(Object context, int index, Object key, boolean first, boolean last) {
            accept(context);
        }
    }
}
