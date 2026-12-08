/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.test;

import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.handlebarsjava.buffer.OutputBufferFactory;
import dev.handlebarsjava.parser.CompilerOption;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtensionConfigurationException;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.io.TempDir;
import org.opentest4j.AssertionFailedError;

class TestSupportEdgeCasesTest {

    @HandlebarsTestFactory
    List<DynamicNode> iterableFactory() {
        return List.of(
                DynamicTest.dynamicTest("iterable", () -> expectTemplate("x").rendersTo("x")));
    }

    @HandlebarsTestFactory
    Iterator<DynamicNode> iteratorFactory() {
        return List.<DynamicNode>of(DynamicTest.dynamicTest(
                        "iterator", () -> expectTemplate("x").rendersTo("x")))
                .iterator();
    }

    @HandlebarsTestFactory
    DynamicNode[] arrayFactory() {
        return new DynamicNode[] {
            DynamicTest.dynamicTest("array", () -> expectTemplate("x").rendersTo("x"))
        };
    }

    @HandlebarsTestFactory(HandlebarsTest.Engine.RUNTIME)
    DynamicNode singleNodeFactory() {
        return DynamicTest.dynamicTest("single", () -> expectTemplate("x").rendersTo("x"));
    }

    void plain() {}

    private static ExtensionContext context(Method method) {
        return (ExtensionContext) Proxy.newProxyInstance(
                ExtensionContext.class.getClassLoader(), new Class<?>[] {ExtensionContext.class}, (proxy, m, args) -> {
                    return switch (m.getName()) {
                        case "getRequiredTestMethod" -> method;
                        case "getConfigurationParameter" -> Optional.empty();
                        default -> throw new UnsupportedOperationException(m.getName());
                    };
                });
    }

    private static Object intercept(String methodName, Object factoryResult) throws Throwable {
        var method = TestSupportEdgeCasesTest.class.getDeclaredMethod(methodName);
        return new HandlebarsTestExtension().interceptTestFactoryMethod(() -> factoryResult, null, context(method));
    }

    @Test
    void ignoresFactoryInterceptionWithoutAnnotation() throws Throwable {
        assertThat(intercept("plain", "same")).isEqualTo("same");
    }

    @Test
    void rejectsUnsupportedFactoryResults() {
        assertThatThrownBy(() -> intercept("iterableFactory", "nope"))
                .isInstanceOf(ExtensionConfigurationException.class)
                .hasMessageContaining("must return a DynamicNode");
        assertThatThrownBy(() -> intercept("iterableFactory", Stream.of("nope")))
                .isInstanceOf(ExtensionConfigurationException.class)
                .hasMessageContaining("Unsupported dynamic node");
    }

    @Test
    void acceptsEveryFactoryResultShape() throws Throwable {
        var node = DynamicTest.dynamicTest("n", () -> {});
        assertThat((List<?>) intercept("iterableFactory", node)).isNotEmpty();
        assertThat((List<?>) intercept("iterableFactory", Stream.of(node))).isNotEmpty();
        assertThat((List<?>) intercept("iterableFactory", List.of(node))).isNotEmpty();
        assertThat((List<?>) intercept("iterableFactory", List.of(node).iterator()))
                .isNotEmpty();
        assertThat((List<?>) intercept("iterableFactory", new DynamicNode[] {node}))
                .isNotEmpty();
        assertThat((List<?>) intercept("singleNodeFactory", node)).hasSize(1);
    }

    @Test
    void reportsMissingClasses() throws Exception {
        var hasClass = HandlebarsTestExtension.class.getDeclaredMethod("hasClass", String.class);
        hasClass.setAccessible(true);

        assertThat(hasClass.invoke(null, "does.not.Exist")).isEqualTo(false);
        assertThat(hasClass.invoke(null, "java.lang.String")).isEqualTo(true);
    }

    @HandlebarsTest
    void failsHasSourceMismatch() {
        assertThatThrownBy(() -> expectTemplate("{{a}}").hasSource("other")).isInstanceOf(AssertionFailedError.class);
    }

    @HandlebarsTest
    void validatesClasspathAndFileTemplates(@TempDir Path directory) throws Exception {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> expectTemplate("classpath:/"))
                .withMessageContaining("Invalid classpath template");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> expectTemplate("classpath:../x"))
                .withMessageContaining("Invalid classpath template");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> expectTemplate("file: "))
                .withMessageContaining("must not be empty");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> expectTemplate("file:/"))
                .withMessageContaining("Invalid file template path");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> expectTemplate("file:bad\0name"))
                .withMessageContaining("Invalid file template path");
        assertThatThrownBy(() -> expectTemplate("file:" + directory.resolve("missing.hbs")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Cannot read file template");
    }

    @HandlebarsTest
    void supportsHtmlExtensionAndFailureMessageWithTemplateName(@TempDir Path directory) throws Exception {
        var file = directory.resolve("page.hbs.html");
        Files.writeString(file, "Hi {{name}}");

        expectTemplate("file:" + file).withInput(Map.of("name", "Ada")).rendersTo("Hi Ada");
        assertThatThrownBy(() -> expectTemplate("file:" + file)
                        .withInput(Map.of("name", "Ada"))
                        .rendersTo("nope"))
                .isInstanceOf(AssertionFailedError.class)
                .hasMessageContaining("page.hbs.html");
    }

    @HandlebarsTest
    void acceptsBufferFactoryAndPrintCode() {
        expectTemplate("{{name}}")
                .withBufferFactory(OutputBufferFactory.byteArray().build())
                .withInput(Map.of("name", "Ada"))
                .withOption(CompilerOption.STRICT)
                .rendersTo("Ada");
    }

    @Test
    void reportsFailedCompilations() throws Exception {
        var result = ProcessorTestCompiler.compile(
                List.of(),
                List.of(),
                Set.of(),
                "x.Bad",
                "package x; public class Bad { List l = new ArrayList(); int }");

        assertThat(result.succeeded()).isFalse();
        assertThatThrownBy(result::templateException)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Compilation failed");
        assertThatThrownBy(result::classLoader).isInstanceOf(IllegalStateException.class);
    }
}
