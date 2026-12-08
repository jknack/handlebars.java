/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.runtime;

import dev.handlebarsjava.ExecutableTemplate;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * Stores prepared templates for one {@link RuntimeHandlebars} environment.
 *
 * <p>Implementations must be thread-safe. Do not share a cache between environments: loaders,
 * compiler options, and registries may differ. Runtime executables retain their AST only when
 * GENERATE_AST is enabled; inspection shares these entries. Inline templates bypass this cache.
 *
 * <p>The only required operation is {@link #get}, so any cache library binds with a lambda:
 *
 * <pre>{@code
 * TemplateCache cache = (key, factory) -> caffeine.get(key, k -> factory.get());
 * }</pre>
 *
 * Caches that also support eviction implement {@link Evictable}.
 */
@FunctionalInterface
public interface TemplateCache {
    /** A cache that invokes the factory on every lookup and retains no templates. */
    TemplateCache NOOP = (key, factory) -> {
        Objects.requireNonNull(key, "Template key");
        return Objects.requireNonNull(factory, "Template factory").apply(key);
    };

    /**
     * Returns a cached template, or computes and stores it on a miss. A {@code null} result means
     * the template is missing and must not be cached. Factory failures must propagate unchanged
     * and must not be cached. Implementations may coordinate concurrent computations per key.
     *
     * @param key cache lookup key
     * @param factory supplier invoked on a cache miss
     * @return the cached or computed template, or {@code null} if missing
     */
    @Nullable
    ExecutableTemplate<?> get(Key key, Function<Key, @Nullable ExecutableTemplate<?>> factory);

    /**
     * A cache that can also drop entries, which lets tooling such as the Spring MVC dev mode reload
     * template sources. Removing an entry also removes any inspection data retained with it.
     */
    interface Evictable extends TemplateCache {
        /**
         * Removes a cached template, if present.
         *
         * @param key cache key to evict
         */
        void invalidate(Key key);

        /** Removes all cached templates. */
        void clear();
    }

    /**
     * Creates a fresh, unbounded, {@link Evictable} cache backed by a concurrent map.
     *
     * @return a new concurrent-map-backed {@link Evictable} cache
     */
    static Evictable concurrentMap() {
        return new Evictable() {
            private final ConcurrentHashMap<Key, ExecutableTemplate<?>> templates = new ConcurrentHashMap<>();

            @Override
            public @Nullable ExecutableTemplate<?> get(
                    Key key, Function<Key, @Nullable ExecutableTemplate<?>> factory) {
                Objects.requireNonNull(factory, "Template factory");
                return templates.computeIfAbsent(Objects.requireNonNull(key, "Template key"), factory);
            }

            @Override
            public void invalidate(Key key) {
                templates.remove(Objects.requireNonNull(key, "Template key"));
            }

            @Override
            public void clear() {
                templates.clear();
            }
        };
    }

    /** Immutable identity that distinguishes logical names and model types. */
    final class Key {
        private enum Kind {
            NAMED,
            MODEL
        }

        private final Kind kind;
        private final Object identity;

        private Key(Kind kind, Object identity) {
            this.kind = kind;
            this.identity = identity;
        }

        /**
         * Identifies a template resolved by logical name, including partials.
         *
         * @param name logical template name
         * @return cache key for {@code name}
         */
        public static Key named(String name) {
            return new Key(Kind.NAMED, Objects.requireNonNull(name, "Template name"));
        }

        /**
         * Identifies an annotated model by its actual class, including class-loader identity.
         *
         * @param modelType model class annotated with {@link dev.handlebarsjava.ModelTemplate}
         * @return cache key for {@code modelType}
         */
        public static Key model(Class<?> modelType) {
            return new Key(Kind.MODEL, Objects.requireNonNull(modelType, "Model type"));
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key key && kind == key.kind && identity.equals(key.identity);
        }

        @Override
        public int hashCode() {
            return 31 * kind.hashCode() + identity.hashCode();
        }

        @Override
        public String toString() {
            return kind + ":" + identity;
        }
    }
}
