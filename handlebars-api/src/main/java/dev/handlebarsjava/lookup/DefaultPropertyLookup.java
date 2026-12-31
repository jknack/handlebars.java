/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.lookup;

import dev.handlebarsjava.Handlebars;
import java.lang.reflect.Array;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Default {@link PropertyLookup} supporting {@link Map}, {@link List}, arrays (numeric indices and
 * {@code length}/{@code size}), JavaBeans, and Java records via {@link ReflectionCache}.
 */
public class DefaultPropertyLookup implements PropertyLookup {

    /** Creates a default property lookup instance. */
    public DefaultPropertyLookup() {}

    private static int parseIndex(String path) {
        int len = path.length();
        if (len == 0) return -1;
        int num = 0;
        for (int i = 0; i < len; i++) {
            char c = path.charAt(i);
            if (c < '0' || c > '9') return -1;
            int digit = c - '0';
            // An index above Integer.MAX_VALUE would wrap around to an existing element
            if (num > (Integer.MAX_VALUE - digit) / 10) return -1;
            num = num * 10 + digit;
        }
        return num;
    }

    @Override
    public boolean supports(@Nullable Object scope) {
        return true;
    }

    @Override
    public @Nullable Object lookup(@Nullable Object scope, @Nullable String path, FallbackMode mode) {
        var value = lookupValue(scope instanceof Optional<?> optional ? optional.orElse(null) : scope, path, mode);
        return value instanceof Optional<?> optional ? optional.orElse(null) : value;
    }

    private @Nullable Object lookupValue(@Nullable Object scope, @Nullable String path, FallbackMode mode) {
        if (scope == null || path == null || path.isEmpty()) {
            return mode.resolve(scope, path, null);
        }

        // Map: Single lookup optimization
        if (scope instanceof Map<?, ?> map) {
            var value = map.get(path);
            if (value != null || map.containsKey(path)) {
                return value;
            }
            return mode.resolve(scope, path, null);
        }

        // List strict check
        if (scope instanceof List<?> values) {
            return switch (path) {
                case "length", "size" -> values.size();
                default -> {
                    int index = parseIndex(path);
                    if (index >= 0 && index < values.size()) {
                        yield values.get(index);
                    }
                    yield mode.resolve(scope, path, null);
                }
            };
        }

        // Array: Object array fast-path (bypasses JNI)
        if (scope.getClass().isArray()) {
            return switch (path) {
                case "length", "size" -> Array.getLength(scope);
                default -> {
                    int index = parseIndex(path);
                    if (index >= 0) {
                        if (scope instanceof Object[] objArr) {
                            if (index < objArr.length) yield objArr[index];
                        } else if (index < Array.getLength(scope)) {
                            yield Array.get(scope, index);
                        }
                    }
                    yield mode.resolve(scope, path, null);
                }
            };
        }

        // Bean/Record: MethodHandle invocation
        var getters = ReflectionCache.of(scope.getClass()).properties();
        var getter = getters.get(path);
        if (getter != null) {
            try {
                return getter.invokeExact(scope);
            } catch (Throwable cause) { // invokeExact throws Throwable
                throw Handlebars.Utils.sneakyThrow(cause);
            }
        } else {
            return mode.resolve(scope, path, null);
        }
    }
}
