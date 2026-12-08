/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.lookup;

import dev.handlebarsjava.Options;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Single, per-class reflection index shared by property lookup, {@code each} iteration, and method calls.
 *
 * <p>Each class is scanned once ({@link Class#getMethods()} + one {@code unreflect} per method); the property,
 * iteration, and invocable views are derived lazily from that scan. All access goes through {@link MethodHandle}s
 * obtained from {@link MethodHandles#publicLookup()}, so inaccessible members are skipped.
 */
public final class ReflectionCache {
    private static final MethodType GETTER_TYPE = MethodType.methodType(Object.class, Object.class);
    private static final MethodType INVOKER_TYPE =
            MethodType.methodType(Object.class, Object.class, Object[].class, Options.class);

    private static final ClassValue<TypeInfo> TYPES = new ClassValue<>() {
        @Override
        protected TypeInfo computeValue(Class<?> type) {
            return new TypeInfo(type);
        }
    };

    private ReflectionCache() {}

    /**
     * Returns the cached reflection data for the given class.
     *
     * @param type the class to inspect
     * @return the cached {@link TypeInfo} for {@code type}
     */
    public static TypeInfo of(Class<?> type) {
        return TYPES.get(type);
    }

    /**
     * A named, directly invocable {@code (Object) -> Object} property accessor.
     *
     * @param name the property name
     * @param getter the adapted {@code (Object) -> Object} method handle
     */
    public record Property(String name, MethodHandle getter) {
        /**
         * Reads this property from {@code target}.
         *
         * @param target the target object instance
         * @return the property value, or {@code null}
         */
        public @Nullable Object get(Object target) {
            try {
                return (Object) getter.invokeExact(target);
            } catch (Throwable cause) {
                throw dev.handlebarsjava.Handlebars.Utils.sneakyThrow(cause);
            }
        }
    }

    /**
     * A public instance method adapted to {@code (target, arguments, options) -> result}.
     *
     * @param handle The spread handle; invoke with {@code invokeExact(target, args, options)}.
     * @param parameterTypes The declared parameter types, excluding a trailing {@link Options}.
     * @param withOptions Whether the method declares a trailing {@link Options} parameter.
     */
    public record Invoker(MethodHandle handle, Class<?>[] parameterTypes, boolean withOptions) {
        /**
         * Returns whether {@code values} are compatible with {@link #parameterTypes()}.
         *
         * @param values the positional argument values to test
         * @return {@code true} if the arity and runtime types match
         */
        public boolean accepts(Object[] values) {
            if (parameterTypes.length != values.length) return false;
            for (int i = 0; i < values.length; i++) {
                if (!accepts(parameterTypes[i], values[i])) return false;
            }
            return true;
        }

        private static boolean accepts(Class<?> parameterType, Object value) {
            if (!parameterType.isPrimitive()) {
                return value == null || parameterType.isInstance(value);
            }
            if (value == null) return false;
            if (parameterType == boolean.class) return value instanceof Boolean;
            if (parameterType == char.class) return value instanceof Character;
            if (value instanceof Character) {
                return isNumber(parameterType);
            }
            if (!(value instanceof Number)) return false;
            var sourceType = value.getClass();
            if (sourceType == Byte.class) {
                return isByteNumber(parameterType);
            }
            if (sourceType == Short.class) {
                return isShortNumber(parameterType);
            }
            if (sourceType == Integer.class) {
                return isNumber(parameterType);
            }
            if (sourceType == Long.class) {
                return parameterType == long.class || parameterType == float.class || parameterType == double.class;
            }
            if (sourceType == Float.class) return parameterType == float.class || parameterType == double.class;
            return sourceType == Double.class && parameterType == double.class;
        }

        private static boolean isShortNumber(Class<?> parameterType) {
            return parameterType == short.class || isNumber(parameterType);
        }

        private static boolean isByteNumber(Class<?> parameterType) {
            return parameterType == byte.class || parameterType == short.class || isNumber(parameterType);
        }

        private static boolean isNumber(Class<?> parameterType) {
            return parameterType == int.class
                    || parameterType == long.class
                    || parameterType == float.class
                    || parameterType == double.class;
        }
    }

    /** Reflection data for one class. Views are computed on first use. */
    public static final class TypeInfo {
        private record Candidate(Method method, MethodHandle handle) {}

        private final Class<?> type;
        private volatile Candidate[] candidates;
        private volatile Map<String, MethodHandle> properties;
        private volatile Property[] entries;
        private volatile Map<String, Invoker[]> invokers;

        private TypeInfo(Class<?> type) {
            this.type = type;
        }

        private Candidate[] candidates() {
            var result = candidates;
            if (result == null) {
                var lookup = MethodHandles.publicLookup();
                var list = new ArrayList<Candidate>();
                for (var method : type.getMethods()) {
                    if (Modifier.isStatic(method.getModifiers()) || method.getDeclaringClass() == Object.class) {
                        continue;
                    }
                    try {
                        list.add(new Candidate(method, lookup.unreflect(method)));
                    } catch (IllegalAccessException e) {
                        // Not accessible through the public lookup; the engine cannot invoke it.
                    }
                }
                candidates = result = list.toArray(new Candidate[0]);
            }
            return result;
        }

        /**
         * Returns public no-arg methods keyed by property name ({@code getX}/{@code isX} map to {@code x}), as
         * {@code (Object) -> Object} handles suitable for {@code invokeExact}.
         *
         * @return the property accessor map, or an empty map for non-public classes
         */
        public Map<String, MethodHandle> properties() {
            var result = properties;
            if (result == null) {
                if (!Modifier.isPublic(type.getModifiers())) {
                    result = Map.of();
                } else {
                    var getters = new HashMap<String, MethodHandle>();
                    for (var candidate : candidates()) {
                        var method = candidate.method();
                        if (method.getParameterCount() != 0) {
                            continue;
                        }
                        var handle = candidate.handle().asType(GETTER_TYPE);
                        var name = method.getName();
                        if (name.startsWith("get") && name.length() > 3) {
                            getters.put(Character.toLowerCase(name.charAt(3)) + name.substring(4), handle);
                        } else if (name.startsWith("is") && name.length() > 2) {
                            getters.put(Character.toLowerCase(name.charAt(2)) + name.substring(3), handle);
                        } else {
                            getters.putIfAbsent(name, handle);
                        }
                    }
                    result = getters;
                }
                properties = result;
            }
            return result;
        }

        /**
         * Returns the entries exposed when iterating a record (its components, in declaration order) or a bean (its
         * {@code getX}/{@code isX} getters).
         *
         * @return the iterable property entries, or an empty array for non-public classes
         */
        public Property[] entries() {
            var result = entries;
            if (result == null) {
                var list = new ArrayList<Property>();
                if (Modifier.isPublic(type.getModifiers())) {
                    var lookup = MethodHandles.publicLookup();
                    if (type.isRecord()) {
                        for (var component : type.getRecordComponents()) {
                            try {
                                list.add(new Property(
                                        component.getName(),
                                        lookup.unreflect(component.getAccessor())
                                                .asType(GETTER_TYPE)));
                            } catch (IllegalAccessException e) {
                                // Skip inaccessible components.
                            }
                        }
                    } else {
                        for (var candidate : candidates()) {
                            var method = candidate.method();
                            var name = method.getName();
                            if (method.getParameterCount() != 0) {
                                continue;
                            }
                            if (name.startsWith("get") && name.length() > 3) {
                                list.add(new Property(
                                        Character.toLowerCase(name.charAt(3)) + name.substring(4),
                                        candidate.handle().asType(GETTER_TYPE)));
                            } else if (name.startsWith("is") && name.length() > 2) {
                                list.add(new Property(
                                        Character.toLowerCase(name.charAt(2)) + name.substring(3),
                                        candidate.handle().asType(GETTER_TYPE)));
                            }
                        }
                    }
                }
                entries = result = list.toArray(new Property[0]);
            }
            return result;
        }

        /**
         * Returns public instance methods keyed by name, adapted for {@code invokeExact(target, args, options)}.
         *
         * @return the invoker arrays keyed by method name
         */
        public Map<String, Invoker[]> invokers() {
            var result = invokers;
            if (result == null) {
                var byName = new HashMap<String, List<Invoker>>();
                for (var candidate : candidates()) {
                    var method = candidate.method();
                    var types = method.getParameterTypes();
                    boolean withOptions = types.length > 0 && types[types.length - 1] == Options.class;
                    int argumentCount = types.length - (withOptions ? 1 : 0);
                    var handle = candidate.handle().asSpreader(1, Object[].class, argumentCount);
                    if (!withOptions) {
                        handle = MethodHandles.dropArguments(handle, 2, Options.class);
                    }
                    handle = handle.asType(INVOKER_TYPE);
                    var parameterTypes = withOptions ? java.util.Arrays.copyOf(types, argumentCount) : types;
                    byName.computeIfAbsent(method.getName(), ignored -> new ArrayList<>())
                            .add(new Invoker(handle, parameterTypes, withOptions));
                }
                var frozen = new HashMap<String, Invoker[]>(byName.size() * 2);
                byName.forEach((name, list) -> frozen.put(name, list.toArray(new Invoker[0])));
                invokers = result = frozen;
            }
            return result;
        }
    }
}
