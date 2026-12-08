/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.buffer;

/** Creates output buffers. Output is always UTF-8. */
public interface OutputBufferFactory {
    /** Default initial capacity in bytes for newly allocated buffers. */
    int DEFAULT_INITIAL_CAPACITY = 4096;
    /** Buffers that grew beyond this size are not retained by the pool. */
    int DEFAULT_MAX_CAPACITY = 65536;
    /** Maximum number of idle buffers retained per (platform) thread. */
    int DEFAULT_MAX_POOLED = 16;

    /**
     * Acquires a standard, contiguous output buffer.
     *
     * @return a ready-to-use {@link OutputBuffer}
     */
    OutputBuffer acquire();

    /**
     * Acquires a buffer that grows by chaining pooled chunks instead of copying.
     *
     * @return a ready-to-use composite {@link OutputBuffer}
     */
    OutputBuffer acquireComposite();

    /**
     * Drops the idle buffers pooled for the current thread. Call it before returning a thread to a
     * container (or on undeploy) to avoid retaining buffers and class loaders.
     */
    default void clearPool() {}

    /**
     * Creates a builder for standard byte-array-backed output buffers.
     *
     * @return a new {@link ByteArrayBuilder}
     */
    static ByteArrayBuilder byteArray() {
        return new ByteArrayBuilder();
    }

    /**
     * Creates a builder for NIO (heap or direct) output buffers.
     *
     * @return a new {@link NioBuilder}
     */
    static NioBuilder nio() {
        return new NioBuilder();
    }

    /**
     * Base builder for pooled {@link OutputBufferFactory} implementations.
     *
     * @param <B> the concrete builder subtype
     */
    abstract class Builder<B extends Builder<B>> {
        int initialCapacity = DEFAULT_INITIAL_CAPACITY;
        int maxRetainedCapacity = DEFAULT_MAX_CAPACITY;
        int maxPooled = DEFAULT_MAX_POOLED;

        Builder() {}

        @SuppressWarnings("unchecked")
        private B self() {
            return (B) this;
        }

        /**
         * Sets the initial byte capacity of newly allocated buffers.
         *
         * @param initialCapacity positive initial capacity in bytes
         * @return this builder
         * @throws IllegalArgumentException if {@code initialCapacity <= 0}
         */
        public B initialCapacity(int initialCapacity) {
            if (initialCapacity <= 0) {
                throw new IllegalArgumentException("initialCapacity must be positive: " + initialCapacity);
            }
            this.initialCapacity = initialCapacity;
            return self();
        }

        /**
         * Buffers that grew beyond this capacity are discarded instead of returned to the pool.
         *
         * @param maxRetainedCapacity positive maximum retained capacity in bytes
         * @return this builder
         * @throws IllegalArgumentException if {@code maxRetainedCapacity <= 0}
         */
        public B maxRetainedCapacity(int maxRetainedCapacity) {
            if (maxRetainedCapacity <= 0) {
                throw new IllegalArgumentException("maxRetainedCapacity must be positive: " + maxRetainedCapacity);
            }
            this.maxRetainedCapacity = maxRetainedCapacity;
            return self();
        }

        /**
         * Maximum idle buffers retained per thread; {@code 0} disables pooling.
         *
         * @param maxPooled non-negative maximum pooled buffers per thread
         * @return this builder
         * @throws IllegalArgumentException if {@code maxPooled < 0}
         */
        public B maxPooled(int maxPooled) {
            if (maxPooled < 0) {
                throw new IllegalArgumentException("maxPooled must not be negative: " + maxPooled);
            }
            this.maxPooled = maxPooled;
            return self();
        }

        void validate() {
            if (maxRetainedCapacity < initialCapacity) {
                throw new IllegalArgumentException("maxRetainedCapacity (" + maxRetainedCapacity
                        + ") must not be less than initialCapacity (" + initialCapacity + ")");
            }
        }

        /**
         * Validates configuration and builds the {@link OutputBufferFactory}.
         *
         * @return the configured {@link OutputBufferFactory}
         * @throws IllegalArgumentException if {@code maxRetainedCapacity < initialCapacity}
         */
        public abstract OutputBufferFactory build();
    }

    /** Builder for byte-array-backed {@link OutputBufferFactory} instances. */
    final class ByteArrayBuilder extends Builder<ByteArrayBuilder> {
        /** Creates a new byte-array buffer factory builder. */
        private ByteArrayBuilder() {}

        @Override
        public OutputBufferFactory build() {
            validate();
            return new ByteArrayOutputBufferFactoryImpl(initialCapacity, maxRetainedCapacity, maxPooled);
        }
    }

    /** Builder for NIO {@link java.nio.ByteBuffer}-backed {@link OutputBufferFactory} instances. */
    final class NioBuilder extends Builder<NioBuilder> {
        private boolean direct;

        private NioBuilder() {}

        /**
         * Sets the maximum retained buffer capacity in bytes.
         *
         * @param maxCapacity positive maximum retained capacity in bytes
         * @return this builder
         * @deprecated use {@link #maxRetainedCapacity(int)}.
         */
        @Deprecated
        public NioBuilder maxCapacity(int maxCapacity) {
            return maxRetainedCapacity(maxCapacity);
        }

        /**
         * Allocates off-heap buffers; pooled buffers keep their native memory until discarded.
         *
         * @param direct {@code true} to allocate direct buffers, {@code false} for heap buffers
         * @return this builder
         */
        public NioBuilder direct(boolean direct) {
            this.direct = direct;
            return this;
        }

        @Override
        public OutputBufferFactory build() {
            validate();
            return new NioOutputBufferFactoryImpl(initialCapacity, maxRetainedCapacity, maxPooled, direct);
        }
    }
}
