/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Array;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

/** Reflectively adapts helper provider classes and instances to runtime helpers. */
final class HelperSources {
    private enum Role {
        OPTIONS,
        CONTEXT,
        FN,
        INVERSE,
        ARGUMENT
    }

    private record ParameterDef(Role role, Class<?> type, int positionalIndex, String name) {
        boolean isPositional() {
            return positionalIndex >= 0;
        }
    }

    private record HelperMethod(
            String name,
            Method method,
            boolean isStatic,
            List<ParameterDef> parameters,
            @Nullable MethodHandle invoker,
            Class<?>[] invocationTypes,
            boolean handlesBlock,
            @Nullable Set<String> hashNames) {}

    private record ScoredMethod(HelperMethod method, Object[] arguments) {}

    private record Selection(HelperMethod method, Object[] arguments) {}

    private static final ClassValue<List<HelperMethod>> METHODS = new ClassValue<>() {
        @Override
        protected List<HelperMethod> computeValue(Class<?> type) {
            return discoverMethods(type);
        }
    };

    private static final ClassValue<Map<String, List<HelperMethod>>> NAMED_METHODS = new ClassValue<>() {
        @Override
        protected Map<String, List<HelperMethod>> computeValue(Class<?> type) {
            var grouped = new LinkedHashMap<String, List<HelperMethod>>();
            var prefix = providerPrefix(type);
            for (var method : methods(type)) {
                grouped.computeIfAbsent(prefix + method.name(), ignored -> new ArrayList<>())
                        .add(method);
            }
            grouped.replaceAll((name, overloads) -> List.copyOf(overloads));
            return Map.copyOf(grouped);
        }
    };

    private static final ClassValue<ConcurrentHashMap<Class<?>, Integer>> REFERENCE_DISTANCES = new ClassValue<>() {
        @Override
        protected ConcurrentHashMap<Class<?>, Integer> computeValue(Class<?> type) {
            return new ConcurrentHashMap<>();
        }
    };

    private HelperSources() {}

    /** Registers helpers from a provider class; returns true when any helper method needs a provider instance. */
    public static boolean register(Map<String, Helper> helpers, Class<?> source) {
        return register(helpers, source, providerPrefix(source));
    }

    /** Registers helpers from a provider class with an explicit name prefix. */
    public static boolean register(Map<String, Helper> helpers, Class<?> source, String prefix) {
        Objects.requireNonNull(helpers, "Helpers");
        Objects.requireNonNull(source, "Helper source");
        Objects.requireNonNull(prefix, "Helper prefix");
        if (source.isEnum()) {
            if (!Helper.class.isAssignableFrom(source)) {
                throw new IllegalArgumentException(
                        "Enum helper provider '" + source.getName() + "' must implement Helper.");
            }
            for (var value : source.getEnumConstants()) {
                var constant = (Enum<?>) value;
                helpers.put(prefix + enumName(constant), (Helper) value);
            }
            return false;
        }

        var methods = methods(source);
        if (methods.isEmpty()) {
            throw new IllegalArgumentException("No public helper methods found in '" + source.getName() + "'.");
        }
        var grouped = new LinkedHashMap<String, List<HelperMethod>>();
        for (var method : methods) {
            grouped.computeIfAbsent(prefix + method.name(), ignored -> new ArrayList<>())
                    .add(method);
        }
        grouped.forEach((name, overloads) -> helpers.put(name, options -> {
            HelperMethod method;
            Object[] arguments;
            if (overloads.size() == 1) {
                method = overloads.getFirst();
                arguments = arguments(method, options);
            } else {
                var selection = select(name, overloads, options);
                method = selection.method();
                arguments = selection.arguments();
            }
            validateHash(name, method, options);
            var result = invoke(method, source, options, arguments);
            if (!options.isBlockHelper || method.handlesBlock()) {
                return result;
            }
            return options.renderContext.blockHelperMissing(
                    options.name, result, options.context, options.hash, options.fn, options.inverse);
        }));
        return methods.stream().anyMatch(method -> !method.isStatic());
    }

    static Object invokeProvider(Class<?> source, String name, Options options) throws Exception {
        var matching = NAMED_METHODS.get(source).get(name);
        if (matching == null || matching.isEmpty()) {
            throw new IllegalArgumentException("No helper '" + name + "' found in '" + source.getName() + "'.");
        }
        var selection = select(name, matching, options);
        validateHash(name, selection.method(), options);
        return invoke(selection.method(), source, options, selection.arguments());
    }

    /** Registers helpers from an enum constant or from a provider instance; returns true if an instance is used. */
    public static boolean register(Map<String, Helper> helpers, Object source) {
        Objects.requireNonNull(source, "Helper source");
        return register(helpers, source, providerPrefix(source.getClass()));
    }

    /** Registers helpers from an enum constant or provider instance with an explicit name prefix. */
    public static boolean register(Map<String, Helper> helpers, Object source, String prefix) {
        Objects.requireNonNull(source, "Helper source");
        Objects.requireNonNull(prefix, "Helper prefix");
        if (source instanceof Enum<?> constant && source instanceof Helper helper) {
            helpers.put(prefix + enumName(constant), helper);
            return false;
        }
        return register(helpers, source.getClass(), prefix);
    }

    private static String providerPrefix(Class<?> source) {
        var provider = source.getAnnotation(Helper.Provider.class);
        return provider == null ? "" : provider.prefix();
    }

    /** Fails fast when the default factory cannot instantiate an instance-method provider. */
    static void requireDefaultConstructor(Class<?> source) {
        try {
            source.getConstructor();
            if (Modifier.isAbstract(source.getModifiers()) || source.isInterface()) {
                throw new NoSuchMethodException("Helper provider is abstract");
            }
        } catch (ReflectiveOperationException | SecurityException e) {
            throw new IllegalArgumentException(
                    "Instance helper provider '" + source.getName()
                            + "' must have a public no-argument constructor or be created by a HelperFactory.",
                    e);
        }
    }

    private static String enumName(Enum<?> constant) {
        try {
            var annotation =
                    constant.getDeclaringClass().getField(constant.name()).getAnnotation(Helper.Method.class);
            var name = annotation == null ? null : annotation.value();
            return name == null || name.isBlank() ? constant.name().toLowerCase(Locale.ROOT) : name;
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException("Cannot inspect helper " + constant, e);
        }
    }

    private static List<HelperMethod> methods(Class<?> source) {
        return METHODS.get(source);
    }

    private static List<HelperMethod> discoverMethods(Class<?> source) {
        var candidates = new ArrayList<Method>();
        for (var method : source.getMethods()) {
            if (Modifier.isPublic(method.getModifiers())
                    && method.getDeclaringClass() != Object.class
                    && !method.isBridge()
                    && !method.isSynthetic()
                    && !objectMethod(method)) {
                candidates.add(method);
            }
        }
        var hasAnnotatedMethods =
                candidates.stream().anyMatch(method -> method.isAnnotationPresent(Helper.Method.class));
        var result = new ArrayList<HelperMethod>();
        for (var method : candidates) {
            if (hasAnnotatedMethods && !method.isAnnotationPresent(Helper.Method.class)) continue;
            var annotation = method.getAnnotation(Helper.Method.class);
            var alias = annotation == null ? null : annotation.value();
            var name = alias == null || alias.isBlank() ? method.getName() : alias;
            var parameters = new ArrayList<ParameterDef>();
            int positional = 0;
            int blocks = 0;
            for (Parameter parameter : method.getParameters()) {
                var type = parameter.getType();
                if (Options.class.isAssignableFrom(type)) {
                    parameters.add(new ParameterDef(Role.OPTIONS, type, -1, null));
                } else if (TemplateBlock.class.isAssignableFrom(type) && blocks < 2) {
                    parameters.add(new ParameterDef(blocks++ == 0 ? Role.FN : Role.INVERSE, type, -1, null));
                } else if (parameter.isAnnotationPresent(Helper.Context.class)) {
                    parameters.add(new ParameterDef(Role.CONTEXT, type, -1, null));
                } else if (parameter.isAnnotationPresent(Helper.Hash.class)) {
                    var hashAlias = parameter.getAnnotation(Helper.Hash.class).value();
                    var hash = hashAlias == null || hashAlias.isBlank() ? parameter.getName() : hashAlias;
                    parameters.add(new ParameterDef(Role.ARGUMENT, type, -1, hash));
                } else {
                    parameters.add(new ParameterDef(Role.ARGUMENT, type, positional++, parameter.getName()));
                }
            }
            result.add(new HelperMethod(
                    name,
                    method,
                    Modifier.isStatic(method.getModifiers()),
                    parameters,
                    invoker(method),
                    method.getParameterTypes(),
                    parameters.stream()
                            .anyMatch(parameter -> parameter.role() == Role.OPTIONS
                                    || parameter.role() == Role.FN
                                    || parameter.role() == Role.INVERSE),
                    hashNames(parameters)));
        }
        return result;
    }

    private static @Nullable MethodHandle invoker(Method method) {
        try {
            var handle = MethodHandles.publicLookup().unreflect(method);
            if (Modifier.isStatic(method.getModifiers())) {
                handle = MethodHandles.dropArguments(handle, 0, Object.class);
            }
            if (method.getReturnType() == void.class) {
                handle = MethodHandles.filterReturnValue(handle, MethodHandles.constant(Object.class, null));
            }
            return handle.asSpreader(1, Object[].class, method.getParameterCount())
                    .asType(MethodType.methodType(Object.class, Object.class, Object[].class));
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    private static Selection select(String name, List<HelperMethod> methods, Options options) {
        int bestScore = Integer.MAX_VALUE;
        var best = new ArrayList<ScoredMethod>();
        for (var method : methods) {
            var arguments = arguments(method, options, true);
            var score = score(method, arguments, options);
            if (score < 0) continue;
            if (score < bestScore) {
                bestScore = score;
                best.clear();
            }
            if (score == bestScore) best.add(new ScoredMethod(method, arguments));
        }
        if (best.isEmpty()) {
            throw new IllegalArgumentException(
                    "No applicable overload for helper '" + name + "' with arguments " + argumentTypes(options) + ".");
        }
        if (best.size() == 1)
            return new Selection(
                    best.getFirst().method(), arguments(best.getFirst().method(), options));
        var mostSpecific = best.stream()
                .filter(candidate -> best.stream()
                        .allMatch(other -> candidate == other
                                || compareSpecificity(
                                                candidate.method(),
                                                other.method(),
                                                candidate.arguments(),
                                                other.arguments())
                                        > 0))
                .toList();
        if (mostSpecific.size() != 1) {
            var candidates = methods.stream()
                    .filter(method -> best.stream().anyMatch(candidate -> candidate.method() == method))
                    .map(method -> method.method().toGenericString())
                    .sorted()
                    .toList();
            throw new IllegalArgumentException("Ambiguous overload for helper '" + name + "' with arguments "
                    + argumentTypes(options) + ": " + candidates);
        }
        var selected = mostSpecific.getFirst();
        return new Selection(selected.method(), arguments(selected.method(), options));
    }

    /** Names of the declared hash options, or {@code null} when the helper reads the hash itself via Options. */
    private static @Nullable Set<String> hashNames(List<ParameterDef> parameters) {
        var names = new LinkedHashSet<String>();
        var hasOptions = parameters.stream().anyMatch(parameter -> parameter.role() == Role.OPTIONS);
        for (var parameter : parameters) {
            if (parameter.role() == Role.ARGUMENT && parameter.name() != null) names.add(parameter.name());
        }
        return hasOptions && names.isEmpty() ? null : names;
    }

    /** Rejects hash options that the helper does not declare. Values are left to fail on invocation. */
    private static void validateHash(String name, HelperMethod method, Options options) {
        if (options.hash.isEmpty()) return;
        var declared = method.hashNames();
        if (declared == null) return;
        for (var key : options.hash.keySet()) {
            if (!declared.contains(key)) {
                throw new IllegalArgumentException(
                        "Unknown option '" + key + "' for helper '" + name + "'. Supported options: " + declared);
            }
        }
    }

    private static Object[] arguments(HelperMethod method, Options options) {
        return arguments(method, options, false);
    }

    private static Object[] arguments(HelperMethod method, Options options, boolean forSelection) {
        var result = new Object[method.parameters().size()];
        for (int i = 0; i < result.length; i++) {
            var parameter = method.parameters().get(i);
            result[i] = switch (parameter.role()) {
                case OPTIONS -> options;
                case CONTEXT -> options.context;
                case FN -> options.fn;
                case INVERSE -> options.inverse;
                case ARGUMENT ->
                    forSelection && parameter.isPositional() && parameter.type().isArray()
                            ? options.arguments
                            : argument(parameter, options);
            };
        }
        return result;
    }

    private static int score(HelperMethod method, Object[] values, Options options) {
        int score = 0;
        int positionalCount = 0;
        int consumed = 0;
        boolean handlesBlock = false;
        for (int i = 0; i < method.parameters().size(); i++) {
            var parameter = method.parameters().get(i);
            handlesBlock |=
                    parameter.role() == Role.OPTIONS || parameter.role() == Role.FN || parameter.role() == Role.INVERSE;
            if (parameter.isPositional()) {
                positionalCount++;
                if (parameter.type().isArray()) {
                    consumed = options.arguments.length;
                    for (int j = parameter.positionalIndex(); j < options.arguments.length; j++) {
                        int valueScore = conversionScore(parameter.type().componentType(), options.arguments[j]);
                        if (valueScore < 0) return -1;
                        score += valueScore;
                    }
                    continue;
                }
                if (parameter.positionalIndex() < options.arguments.length) consumed++;
            }
            int valueScore = conversionScore(method.invocationTypes()[i], values[i]);
            if (valueScore < 0) return -1;
            score += valueScore;
            if (parameter.isPositional()
                    && parameter.positionalIndex() >= options.arguments.length
                    && parameter.positionalIndex() != 0) {
                score += 12;
            }
        }
        score += Math.max(0, positionalCount - consumed) * 4;
        score += Math.max(0, options.arguments.length - consumed) * 8;
        if (options.isBlockHelper && !handlesBlock) score += 8;
        if (method.method().isVarArgs()) score++;
        return score;
    }

    private static int conversionScore(Class<?> target, @Nullable Object value) {
        if (value == null) return target.isPrimitive() ? -1 : 16;
        var actual = value.getClass();
        if (target == actual) return target.isPrimitive() ? 1 : 0;
        if (!target.isPrimitive()) {
            if (!target.isAssignableFrom(actual)) return -1;
            return 1 + referenceDistance(actual, target);
        }
        var source = primitive(actual);
        if (source == null || !canWiden(source, target)) return -1;
        return 16 + primitiveDistance(source, target);
    }

    private static int referenceDistance(Class<?> source, Class<?> target) {
        return REFERENCE_DISTANCES.get(source).computeIfAbsent(target, key -> computeReferenceDistance(source, key));
    }

    private static int computeReferenceDistance(Class<?> source, Class<?> target) {
        if (source == target) return 0;
        var seen = new java.util.HashSet<Class<?>>();
        var queue = new java.util.ArrayDeque<Class<?>>();
        var distances = new java.util.ArrayDeque<Integer>();
        queue.add(source);
        distances.add(0);
        while (!queue.isEmpty()) {
            var current = queue.removeFirst();
            int distance = distances.removeFirst();
            if (!seen.add(current)) continue;
            if (current == target) return distance;
            var parent = current.getSuperclass();
            if (parent != null) {
                queue.addLast(parent);
                distances.addLast(distance + 1);
            }
            for (var type : current.getInterfaces()) {
                queue.addLast(type);
                distances.addLast(distance + 1);
            }
        }
        return 32;
    }

    private static @Nullable Class<?> primitive(Class<?> boxed) {
        if (boxed == Byte.class) return byte.class;
        if (boxed == Short.class) return short.class;
        if (boxed == Integer.class) return int.class;
        if (boxed == Long.class) return long.class;
        if (boxed == Float.class) return float.class;
        if (boxed == Double.class) return double.class;
        if (boxed == Character.class) return char.class;
        if (boxed == Boolean.class) return boolean.class;
        return null;
    }

    private static boolean canWiden(Class<?> source, Class<?> target) {
        if (source == target) return true;
        if (source == byte.class)
            return target == short.class
                    || target == int.class
                    || target == long.class
                    || target == float.class
                    || target == double.class;
        if (source == short.class || source == char.class)
            return target == int.class || target == long.class || target == float.class || target == double.class;
        if (source == int.class) return target == long.class || target == float.class || target == double.class;
        if (source == long.class) return target == float.class || target == double.class;
        return source == float.class && target == double.class;
    }

    private static int primitiveDistance(Class<?> source, Class<?> target) {
        if (source == target) return 0;
        var chain = source == byte.class
                ? List.of(short.class, int.class, long.class, float.class, double.class)
                : source == short.class
                        ? List.of(int.class, long.class, float.class, double.class)
                        : source == char.class
                                ? List.of(int.class, long.class, float.class, double.class)
                                : source == int.class
                                        ? List.of(long.class, float.class, double.class)
                                        : source == long.class
                                                ? List.of(float.class, double.class)
                                                : source == float.class ? List.of(double.class) : List.of();
        int index = chain.indexOf(target);
        return index < 0 ? 32 : index + 1;
    }

    private static int compareSpecificity(
            HelperMethod candidate, HelperMethod current, Object[] candidateArgs, Object[] currentArgs) {
        if (candidate.invocationTypes().length != current.invocationTypes().length) return 0;
        boolean candidateMoreSpecific = false;
        boolean currentMoreSpecific = false;
        for (int i = 0; i < candidate.invocationTypes().length; i++) {
            if (candidate.parameters().get(i).role() == Role.OPTIONS) continue;
            var left = candidate.invocationTypes()[i];
            var right = current.invocationTypes()[i];
            if (left == right) continue;
            if (!left.isPrimitive() && !right.isPrimitive()) {
                if (right.isAssignableFrom(left)) candidateMoreSpecific = true;
                else if (left.isAssignableFrom(right)) currentMoreSpecific = true;
            } else {
                var actual = candidateArgs[i] != null ? candidateArgs[i] : currentArgs[i];
                var source = actual == null ? null : primitive(actual.getClass());
                if (source != null) {
                    int leftDistance = conversionScore(left, actual);
                    int rightDistance = conversionScore(right, actual);
                    if (leftDistance < rightDistance) candidateMoreSpecific = true;
                    else if (rightDistance < leftDistance) currentMoreSpecific = true;
                }
            }
        }
        if (candidateMoreSpecific == currentMoreSpecific) return 0;
        return candidateMoreSpecific ? 1 : -1;
    }

    private static String argumentTypes(Options options) {
        return Arrays.toString(Arrays.stream(options.arguments)
                .map(value -> value == null ? "null" : value.getClass().getTypeName())
                .toArray());
    }

    private static boolean objectMethod(Method method) {
        var name = method.getName();
        var count = method.getParameterCount();
        return (count == 0
                        && List.of("toString", "hashCode", "clone", "finalize", "getClass", "notify", "notifyAll")
                                .contains(name))
                || (name.equals("equals") && count == 1 && method.getParameterTypes()[0] == Object.class)
                || name.equals("wait");
    }

    private static Object invoke(HelperMethod helper, Class<?> source, Options options, Object[] args) {
        try {
            var target = helper.isStatic() ? null : options.renderContext.getHelper(source);
            var invoker = helper.invoker();
            if (invoker != null) return invoker.invokeExact(target, args);
            return helper.method().invoke(target, args);
        } catch (InvocationTargetException e) {
            throw Handlebars.Utils.sneakyThrow(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot invoke helper " + helper.name(), e);
        } catch (Throwable cause) {
            throw Handlebars.Utils.sneakyThrow(cause);
        }
    }

    private static @Nullable Object argument(ParameterDef parameter, Options options) {
        if (parameter.name() != null && options.hash.containsKey(parameter.name())) {
            return options.hash.get(parameter.name());
        }
        if (parameter.isPositional() && parameter.type().isArray()) {
            int start = parameter.positionalIndex();
            var array =
                    Array.newInstance(parameter.type().componentType(), Math.max(0, options.arguments.length - start));
            for (int i = start; i < options.arguments.length; i++) {
                Array.set(array, i - start, options.arguments[i]);
            }
            return array;
        }
        if (parameter.isPositional()) {
            if (parameter.positionalIndex() < options.arguments.length) {
                return options.argument(parameter.positionalIndex());
            }
            if (parameter.positionalIndex() == 0) return options.context;
        }
        return parameter.type().isPrimitive() ? Array.get(Array.newInstance(parameter.type(), 1), 0) : null;
    }
}
