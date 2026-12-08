/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.test;

import dev.handlebarsjava.test.HandlebarsTest.Engine;
import java.lang.reflect.Method;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.extension.*;

final class HandlebarsTestExtension implements TestTemplateInvocationContextProvider, InvocationInterceptor {
    private static final ThreadLocal<Engine> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<String> DYNAMIC_TEST_NAME = new ThreadLocal<>();

    static Engine currentEngine() {
        var engine = CURRENT.get();
        if (engine == null) {
            throw new IllegalStateException("Use @HandlebarsTest for assertions that require an engine");
        }
        return engine;
    }

    /** Display name of the running {@link HandlebarsTestFactory} dynamic test, if any. */
    static Optional<String> currentDynamicTestName() {
        return Optional.ofNullable(DYNAMIC_TEST_NAME.get());
    }

    @Override
    public boolean supportsTestTemplate(ExtensionContext context) {
        return context.getRequiredTestMethod().isAnnotationPresent(HandlebarsTest.class);
    }

    @Override
    public Stream<TestTemplateInvocationContext> provideTestTemplateInvocationContexts(ExtensionContext context) {
        var annotation = context.getRequiredTestMethod().getAnnotation(HandlebarsTest.class);
        var engines = selectedEngines(
                        annotation.value(),
                        context.getConfigurationParameter(HandlebarsTest.ENGINE_CONFIGURATION_PARAMETER)
                                .orElse(null),
                        "@HandlebarsTest")
                .toList();
        return engines.stream().map(engine -> new TestTemplateInvocationContext() {
            @Override
            public String getDisplayName(int invocationIndex) {
                return engine.name();
            }

            @Override
            public List<Extension> getAdditionalExtensions() {
                return List.of(new EngineContext(engine));
            }
        });
    }

    @Override
    public <T> T interceptTestFactoryMethod(
            Invocation<T> invocation,
            ReflectiveInvocationContext<Method> invocationContext,
            ExtensionContext extensionContext)
            throws Throwable {
        var annotation = extensionContext.getRequiredTestMethod().getAnnotation(HandlebarsTestFactory.class);
        if (annotation == null) {
            return invocation.proceed();
        }
        var engines = selectedEngines(
                        annotation.value(),
                        extensionContext
                                .getConfigurationParameter(HandlebarsTest.ENGINE_CONFIGURATION_PARAMETER)
                                .orElse(null),
                        "@HandlebarsTestFactory")
                .toList();
        var nodes = toDynamicNodes(invocation.proceed());
        if (engines.size() == 1) {
            @SuppressWarnings("unchecked")
            var single =
                    (T) nodes.stream().map(node -> bind(node, engines.get(0))).toList();
            return single;
        }
        @SuppressWarnings("unchecked")
        var result = (T) engines.stream()
                .map(engine -> (DynamicNode) DynamicContainer.dynamicContainer(
                        engine.name(), nodes.stream().map(node -> bind(node, engine))))
                .toList();
        return result;
    }

    static Stream<Engine> selectedEngines(Engine[] annotated, @Nullable String configured, String annotation) {
        return selectEngines(annotated, configured, annotation, HandlebarsTestExtension::isAvailable);
    }

    static Stream<Engine> selectEngines(
            Engine[] annotated, @Nullable String configured, String annotation, Predicate<Engine> available) {
        if (annotated.length > 0) {
            return requireAvailable(Arrays.stream(annotated).distinct().toList(), annotation, available);
        }
        if (configured == null) {
            var discovered = Arrays.stream(Engine.values()).filter(available).toList();
            if (discovered.isEmpty()) {
                throw new ExtensionConfigurationException("No Handlebars test engine is available on the classpath");
            }
            return discovered.stream();
        }
        var engines = Arrays.stream(configured.split(",", -1))
                .map(String::trim)
                .map(value -> {
                    try {
                        return Engine.valueOf(value.toUpperCase(Locale.ROOT));
                    } catch (IllegalArgumentException e) {
                        throw new ExtensionConfigurationException(
                                "Invalid " + HandlebarsTest.ENGINE_CONFIGURATION_PARAMETER + " value '" + configured
                                        + "'. Use BUILD_TIME, RUNTIME, or a comma-separated list.");
                    }
                })
                .distinct()
                .toList();
        if (engines.isEmpty()) {
            throw new ExtensionConfigurationException(annotation + " must select at least one engine");
        }
        return requireAvailable(engines, annotation, available);
    }

    private static Stream<Engine> requireAvailable(
            List<Engine> engines, String annotation, Predicate<Engine> available) {
        for (var engine : engines) {
            if (!available.test(engine)) {
                throw new ExtensionConfigurationException(
                        annotation + " selected " + engine + ", but its test-support dependencies are not on "
                                + "the classpath. Add handlebars-processor and compile-testing for BUILD_TIME, "
                                + "or handlebars-runtime for RUNTIME.");
            }
        }
        return engines.stream();
    }

    private static boolean isAvailable(Engine engine) {
        return switch (engine) {
            case BUILD_TIME ->
                hasClass("dev.handlebarsjava.processor.HandlebarsProcessor")
                        && hasClass("com.google.testing.compile.Compiler");
            case RUNTIME -> hasClass("dev.handlebarsjava.runtime.RuntimeHandlebars");
        };
    }

    private static boolean hasClass(String name) {
        try {
            Class.forName(name, false, HandlebarsTestExtension.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    private static DynamicNode bind(Node node, Engine engine) {
        var uri = node.source().getTestSourceUri().orElse(null);
        var name = node.source().getDisplayName();
        if (node.source() instanceof DynamicTest test) {
            return DynamicTest.dynamicTest(name, uri, () -> {
                CURRENT.set(engine);
                DYNAMIC_TEST_NAME.set(name);
                try {
                    test.getExecutable().execute();
                } finally {
                    CURRENT.remove();
                    DYNAMIC_TEST_NAME.remove();
                }
            });
        }
        return DynamicContainer.dynamicContainer(
                name, uri, node.children().stream().map(child -> bind(child, engine)));
    }

    /**
     * Materializes the factory result: dynamic tests are replayed once per engine, so streams and iterators
     * can't be consumed lazily.
     */
    private static List<Node> toDynamicNodes(Object result) {
        Stream<?> stream;
        if (result instanceof DynamicNode node) {
            stream = Stream.of(node);
        } else if (result instanceof Stream<?> s) {
            stream = s;
        } else if (result instanceof Iterable<?> iterable) {
            stream = StreamSupport.stream(iterable.spliterator(), false);
        } else if (result instanceof Iterator<?> iterator) {
            stream = StreamSupport.stream(Spliterators.spliteratorUnknownSize(iterator, 0), false);
        } else if (result instanceof Object[] array) {
            stream = Arrays.stream(array);
        } else {
            throw new ExtensionConfigurationException("@HandlebarsTestFactory method must return a DynamicNode, "
                    + "Stream, Iterable, Iterator or array of DynamicNode: " + result);
        }
        try (stream) {
            return stream.map(HandlebarsTestExtension::materialize).toList();
        }
    }

    private static Node materialize(Object value) {
        if (value instanceof DynamicContainer container) {
            try (var children = container.getChildren()) {
                return new Node(
                        container,
                        children.map(HandlebarsTestExtension::materialize).toList());
            }
        }
        if (value instanceof DynamicTest test) {
            return new Node(test, List.of());
        }
        throw new ExtensionConfigurationException("Unsupported dynamic node: " + value);
    }

    private record Node(DynamicNode source, List<Node> children) {}

    private record EngineContext(Engine engine) implements BeforeEachCallback, AfterEachCallback, ParameterResolver {
        @Override
        public void beforeEach(ExtensionContext context) {
            CURRENT.set(engine);
        }

        @Override
        public void afterEach(ExtensionContext context) {
            CURRENT.remove();
        }

        @Override
        public boolean supportsParameter(ParameterContext parameter, ExtensionContext context) {
            return parameter.getParameter().getType() == Engine.class;
        }

        @Override
        public Object resolveParameter(ParameterContext parameter, ExtensionContext context) {
            return engine;
        }
    }
}
