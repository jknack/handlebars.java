/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.lookup;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Strategy for resolving named properties or indices on template context objects.
 */
public interface PropertyLookup {

    /** Default fallback mode that returns {@code null} for undefined properties. */
    FallbackMode DEFAULT = (scope, key, cause) -> null;

    /** Strict fallback mode that throws {@link IllegalArgumentException} for undefined properties. */
    FallbackMode STRICT = (scope, key, cause) -> {
        throw new IllegalArgumentException("'" + key + "' not defined", cause);
    };

    /**
     * Callback invoked when a property lookup cannot resolve a key on the target scope.
     */
    @FunctionalInterface
    interface FallbackMode {
        /**
         * Resolves a missing property lookup.
         *
         * @param scope the target object being inspected, or {@code null}
         * @param key the unresolved property name, or {@code null}
         * @param cause an underlying resolution failure, or {@code null}
         * @return a fallback value, or {@code null}
         */
        @Nullable
        Object resolve(@Nullable Object scope, @Nullable String key, @Nullable Throwable cause);
    }

    /**
     * Returns whether this lookup supports resolving properties on {@code scope}.
     *
     * @param scope the candidate context object, or {@code null}
     * @return {@code true} if {@link #lookup(Object, String, FallbackMode)} can handle {@code scope}
     */
    boolean supports(@Nullable Object scope);

    /**
     * Looks up {@code path} on {@code scope}, delegating missing properties to {@code mode}.
     *
     * @param scope the target context object, or {@code null}
     * @param path the property name or index to resolve, or {@code null}
     * @param mode fallback strategy for missing properties
     * @return the resolved value, or the result of {@code mode}
     */
    @Nullable
    Object lookup(@Nullable Object scope, @Nullable String path, FallbackMode mode);

    /**
     * Chains two lookups, delegating to {@code head} when {@link #supports(Object)} returns
     * {@code true} and otherwise to {@code tail}.
     *
     * @param head primary lookup strategy
     * @param tail fallback lookup strategy
     * @return a composite {@link PropertyLookup}
     */
    static PropertyLookup chain(PropertyLookup head, PropertyLookup tail) {
        return new PropertyLookup() {
            @Override
            public boolean supports(Object scope) {
                return head.supports(scope) || tail.supports(scope);
            }

            @Override
            public Object lookup(Object scope, String path, FallbackMode mode) {
                if (head.supports(scope)) {
                    return head.lookup(scope, path, mode);
                }
                return tail.lookup(scope, path, mode);
            }
        };
    }

    /**
     * Chains an ordered list of lookups, delegating to the first lookup whose
     * {@link #supports(Object)} returns {@code true}, or to {@code mode} if none matches.
     *
     * @param lookups ordered list of lookup strategies
     * @return a composite {@link PropertyLookup}
     */
    static PropertyLookup chain(List<PropertyLookup> lookups) {
        return new PropertyLookup() {
            @Override
            public boolean supports(Object scope) {
                return lookups.stream().anyMatch(l -> l.supports(scope));
            }

            @Override
            public Object lookup(Object scope, String path, FallbackMode mode) {
                for (var lookup : lookups) {
                    if (lookup.supports(scope)) {
                        return lookup.lookup(scope, path, mode);
                    }
                }
                return mode.resolve(scope, path, null);
            }
        };
    }
}
