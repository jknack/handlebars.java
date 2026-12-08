/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.buffer;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Thread-local pool of physical buffers. Each thread retains at most {@code maxPooled} buffers, and
 * buffers that grew beyond {@code maxCapacity} are discarded on close. Virtual threads bypass the
 * pool: they are short-lived and numerous, so per-thread pools would only add churn.
 */
abstract class AbstractPooledOutputBufferFactory implements OutputBufferFactory {
    protected final int initialCapacity;
    protected final int maxCapacity;
    protected final int maxPooled;

    private final ThreadLocal<Deque<PooledOutputBuffer>> pool = ThreadLocal.withInitial(ArrayDeque::new);

    protected AbstractPooledOutputBufferFactory(int initialCapacity, int maxCapacity, int maxPooled) {
        this.initialCapacity = initialCapacity;
        this.maxCapacity = maxCapacity;
        this.maxPooled = maxPooled;
    }

    @Override
    public OutputBuffer acquire() {
        if (!pooling()) {
            return createNew();
        }
        var buffer = pool.get().poll();
        if (buffer == null) {
            return createNew();
        }
        buffer.reopen();
        return buffer;
    }

    @Override
    public OutputBuffer acquireComposite() {
        return new CompositeOutputBufferImpl(this);
    }

    @Override
    public void clearPool() {
        pool.remove();
    }

    protected abstract PooledOutputBuffer createNew();

    void returnToPool(PooledOutputBuffer buffer) {
        // Oversized buffers are left to the GC (or the native cleaner for direct buffers).
        if (!pooling() || buffer.capacity() > maxCapacity) {
            return;
        }
        var deque = pool.get();
        if (deque.size() < maxPooled) {
            deque.push(buffer);
        }
    }

    private boolean pooling() {
        return maxPooled > 0 && !Thread.currentThread().isVirtual();
    }
}
