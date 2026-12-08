/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.buffer;

/**
 * Base class for buffers owned by an {@link AbstractPooledOutputBufferFactory}. Closing is
 * idempotent, so a buffer can never be returned to the pool twice, and writes after close fail
 * fast instead of corrupting a buffer that may already be handed out again.
 */
abstract class PooledOutputBuffer implements OutputBuffer, OutputBufferMetrics {
    private final AbstractPooledOutputBufferFactory factory;
    private boolean released;

    PooledOutputBuffer(AbstractPooledOutputBufferFactory factory) {
        this.factory = factory;
    }

    final void reopen() {
        released = false;
    }

    protected final void ensureOpen() {
        if (released) {
            throw new IllegalStateException("Output buffer is closed");
        }
    }

    /** Clears the content so the buffer can be reused. */
    protected abstract void reset();

    @Override
    public final void close() {
        if (released) {
            return;
        }
        released = true;
        reset();
        factory.returnToPool(this);
    }
}
