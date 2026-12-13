/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.test;

import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.assertj.core.api.Assertions.*;

import dev.handlebarsjava.*;
import dev.handlebarsjava.ast.Node;
import dev.handlebarsjava.ast.Reference;
import dev.handlebarsjava.lookup.PropertyLookup;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.test.HandlebarsTest.Engine;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtensionConfigurationException;
import org.junit.jupiter.api.io.TempDir;
import org.opentest4j.AssertionFailedError;

public class HandlebarsAssertionsTest {
    @Test
    void discoversAvailableEnginesWhenNoConfigurationIsProvided() {
        assertThat(HandlebarsTestExtension.selectEngines(new Engine[0], null, "@HandlebarsTest", engine -> true))
                .containsExactly(Engine.BUILD_TIME, Engine.RUNTIME);
        assertThat(HandlebarsTestExtension.selectEngines(
                        new Engine[0], null, "@HandlebarsTest", engine -> engine == Engine.RUNTIME))
                .containsExactly(Engine.RUNTIME);
    }

    @Test
    void failsWhenNoEngineIsAvailable() {
        assertThatThrownBy(() ->
                        HandlebarsTestExtension.selectEngines(new Engine[0], null, "@HandlebarsTest", engine -> false))
                .isInstanceOf(ExtensionConfigurationException.class)
                .hasMessageContaining("No Handlebars test engine is available");
    }

    @Test
    void selectsConfiguredEnginesForUnqualifiedAnnotations() {
        assertThat(HandlebarsTestExtension.selectEngines(new Engine[0], "runtime", "@HandlebarsTest", engine -> true))
                .containsExactly(Engine.RUNTIME);
        assertThat(HandlebarsTestExtension.selectEngines(
                        new Engine[0], "BUILD_TIME, runtime", "@HandlebarsTestFactory", engine -> true))
                .containsExactly(Engine.BUILD_TIME, Engine.RUNTIME);
    }

    @Test
    void explicitAnnotationSelectionOverridesConfiguration() {
        assertThat(HandlebarsTestExtension.selectEngines(
                        new Engine[] {Engine.BUILD_TIME}, "RUNTIME", "@HandlebarsTest", engine -> true))
                .containsExactly(Engine.BUILD_TIME);
    }

    @Test
    void configuredEnginesDoNotFallBackToDiscovery() {
        assertThatThrownBy(() -> HandlebarsTestExtension.selectEngines(
                        new Engine[0], "BUILD_TIME", "@HandlebarsTest", engine -> engine == Engine.RUNTIME))
                .isInstanceOf(ExtensionConfigurationException.class)
                .hasMessageContaining("selected BUILD_TIME");
    }

    @Test
    void rejectsInvalidEngineConfiguration() {
        assertThatThrownBy(() ->
                        HandlebarsTestExtension.selectEngines(new Engine[0], "both", "@HandlebarsTest", engine -> true))
                .isInstanceOf(ExtensionConfigurationException.class)
                .hasMessageContaining(HandlebarsTest.ENGINE_CONFIGURATION_PARAMETER);
    }

    @Test
    void requiresAnExplicitTestEngine() {
        assertThatIllegalStateException()
                .isThrownBy(() -> expectTemplate("hello"))
                .withMessageContaining("@HandlebarsTest");
    }

    @HandlebarsTest
    void reportsTheSelectedEngine(Engine engine) {
        assertThat(HandlebarsTestExtension.currentEngine()).isEqualTo(engine);
        assertThatThrownBy(() -> expectTemplate("{{name}}")
                        .withInput(Map.of("name", "actual"))
                        .rendersTo("expected"))
                .isInstanceOf(AssertionFailedError.class)
                .hasMessageContaining("[" + engine + "]")
                .hasMessageContaining("Test: reportsTheSelectedEngine")
                .hasMessageContaining("  {{name}}")
                .hasMessageContaining("\"actual\"");
    }

    @HandlebarsTestFactory
    Stream<DynamicNode> runsDynamicTestsOncePerEngine() {
        var engines = new ArrayList<Engine>();
        return Stream.of(
                DynamicTest.dynamicTest("binds the engine", () -> {
                    engines.add(HandlebarsTestExtension.currentEngine());
                    expectTemplate("{{name}}")
                            .withInput(Map.of("name", "Ada"))
                            .hasDocument(
                                    document -> assertThat(document.source()).isEqualTo("{{name}}"))
                            .rendersTo("Ada");
                }),
                DynamicContainer.dynamicContainer(
                        "nested",
                        Stream.of(DynamicTest.dynamicTest(
                                "uses the dynamic test name",
                                () -> assertThatThrownBy(
                                                () -> expectTemplate("{{name}}").rendersTo("expected"))
                                        .hasMessageContaining("Test: uses the dynamic test name")))),
                DynamicTest.dynamicTest("ran on every engine", () -> {
                    if (HandlebarsTestExtension.currentEngine() == Engine.RUNTIME) {
                        assertThat(engines).containsExactly(Engine.BUILD_TIME, Engine.RUNTIME);
                    }
                }));
    }

    @HandlebarsTest
    void keepsTheAssertionFluentAndAllowsAlternativeOutputs() {
        expectTemplate("{{name}}")
                .withInput(Map.of("name", "Ada"))
                .preparesSuccessfully()
                .rendersToAnyOf("Ada", "Grace")
                .rendersTo("Ada")
                .hasSource("{{name}}")
                .preparesSuccessfully();
    }

    @HandlebarsTest
    void assertsDocumentsThroughBothEngines() {
        var source = "{{! preserved}}{{#if paid}}{{total}}{{else}}{{{total}}}{{/if}}";
        var callbacks = new AtomicInteger();
        expectTemplate(source)
                .withInput(Map.of("paid", true, "total", "42"))
                .hasDocument(document -> {
                    callbacks.incrementAndGet();
                    assertThat(document.source()).isEqualTo(source);
                    assertThat(document.nodes(Node.CommentNode.class)).hasSize(1);
                    assertThat(document.nodes(Node.BlockNode.class)).hasSize(1);
                    assertThat(document.nodes(Node.OutputNode.class).filter(output -> !output.escaped()))
                            .hasSize(1);
                    assertThat(document.references().stream().map(Reference::path))
                            .containsExactly("if", "paid", "total", "total");
                })
                .rendersTo("42")
                .hasDocument(document -> assertThat(document.source()).isEqualTo(source));
        assertThat(callbacks).hasValue(1);
    }

    @HandlebarsTest
    void documentAssertionsPreserveOptionsHelpersAndDelimiters() {
        expectTemplate("<%upper name%>")
                .withDelimiters("<%", "%>")
                .withOption(CompilerOption.KNOWN_HELPERS_ONLY, CompilerOption.STRICT)
                .withHelpers(Helpers.class)
                .withInput(Map.of("name", "Ada"))
                .hasDocument(document -> {
                    assertThat(document.source()).isEqualTo("<%upper name%>");
                    assertThat(document.references().stream()
                                    .filter(reference -> reference.kind() == Reference.Kind.ARGUMENT)
                                    .map(Reference::path))
                            .containsExactly("name");
                })
                .rendersTo("ADA");
    }

    @HandlebarsTest
    void documentAssertionsPreserveCallbackFailures() {
        var failure = new AssertionFailedError("ast mismatch");
        assertThatThrownBy(() -> expectTemplate("{{name}}").hasDocument(document -> {
                    throw failure;
                }))
                .isSameAs(failure);
    }

    @HandlebarsTest
    void documentAssertionsReportParsingErrorsWithoutCallingCallback() {
        var callbacks = new AtomicInteger();
        assertThatThrownBy(() -> expectTemplate("{{#if paid}}").hasDocument(document -> callbacks.incrementAndGet()))
                .isInstanceOf(TemplateException.class);
        assertThat(callbacks).hasValue(0);
    }

    @HandlebarsTest
    void documentAssertionsRejectNullCallbacks() {
        assertThatNullPointerException()
                .isThrownBy(() -> expectTemplate("{{name}}").hasDocument(null))
                .withMessage("Document assertion");
    }

    @HandlebarsTest
    void documentAssertionsKeepStrictOptionsAfterInspection() {
        var assertion = expectTemplate("{{missing}}")
                .withOption(CompilerOption.STRICT)
                .hasDocument(document ->
                        assertThat(document.nodes(Node.OutputNode.class)).hasSize(1));
        assertThatThrownBy(() -> assertion.rendersTo(""))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("'missing' not defined");
    }

    @HandlebarsTest
    void documentAssertionsUseReservedAccessorNaming(@TempDir Path directory) throws Exception {
        var file = directory.resolve("class.hbs");
        Files.writeString(file, "{{name}}");
        expectTemplate("file:" + file).hasDocument(document -> {
            assertThat(document.templateName()).isEqualTo("class.hbs");
            assertThat(document.references().stream().map(Reference::path)).containsExactly("name");
        });
    }

    @HandlebarsTest
    void loadsClasspathTemplates() {
        expectTemplate("classpath:/templates/hello.hbs")
                .withInput(Map.of("name", "Ada"))
                .rendersTo("Hello Ada!\n")
                .hasDocument(document -> {
                    assertThat(document.templateName()).isEqualTo("templates/hello.hbs");
                    assertThat(document.source()).isEqualTo("Hello {{name}}!\n");
                })
                .hasSource("Hello {{name}}!\n");
    }

    @HandlebarsTest
    void loadsFileTemplates(@TempDir Path directory) throws Exception {
        var template = directory.resolve("file-template.hbs");
        Files.writeString(template, "File {{name}}!");

        expectTemplate("file:" + template)
                .withInput(Map.of("name", "Ada"))
                .rendersTo("File Ada!")
                .hasDocument(document -> {
                    assertThat(document.templateName()).isEqualTo("file-template.hbs");
                    assertThat(document.source()).isEqualTo("File {{name}}!");
                })
                .hasSource("File {{name}}!");
    }

    @HandlebarsTest
    void keepsUnschemedTemplatesAsInlineSource() {
        expectTemplate("Inline {{name}}!").withInput(Map.of("name", "Ada")).rendersTo("Inline Ada!");
    }

    @HandlebarsTest
    void reportsMissingClasspathTemplatesClearly() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> expectTemplate("classpath:/missing/template.hbs"))
                .withMessageContaining("Classpath template resource not found");
    }

    @HandlebarsTest
    void combinesPartialsAndAnExternalRegistry() {
        ExecutableTemplate<Object> external = (engine, input) -> engine.write("external");
        expectTemplate("{{> local}}/{{> external}}")
                .withPartial("local", "local {{name}}")
                .withRegistry(name -> name.equals("external") ? external : null)
                .withInput(Map.of("name", "Ada"))
                .rendersTo("local Ada/external");
    }

    @HandlebarsTest
    void givesExternalTemplatesPriorityOverPartialSources() {
        ExecutableTemplate<Object> external = (engine, input) -> engine.write("external");
        expectTemplate("{{> shared}}")
                .withPartial("shared", "inline")
                .withRegistry(name -> name.equals("shared") ? external : null)
                .rendersTo("external");
    }

    @HandlebarsTest
    void supportsNestedAndDynamicPartials() {
        expectTemplate("{{> (selected) user}}")
                .withPartial("card", "[{{> name}}]")
                .withPartial("name", "{{name}}")
                .withInput(Map.of("selected", "card", "user", Map.of("name", "Ada")))
                .rendersTo("[Ada]");
    }

    @HandlebarsTest
    void supportsHelpersDecoratorsAndGlobalData() {
        expectTemplate("{{@global}}/{{@local}}/{{wrap name}}{{*setup}}")
                .withInput(Map.of("name", "Ada"))
                .withHelpers(Map.of("wrap", options -> "[" + options.argument(0) + "]"))
                .withDecorator("setup", options -> options.setData("local", "decorated"))
                .withData(Map.of("global", "before"))
                .withData("global", "global")
                .rendersTo("global/decorated/[Ada]");
    }

    @HandlebarsTest
    void supportsFormattingAndEscaping() {
        expectTemplate("{{name}}/{{{name}}}")
                .withInput(Map.of("name", "Ada"))
                .withFormatter(value -> "[" + value + "]")
                .withEscapingStrategy(value -> "<" + value + ">")
                .rendersTo("<[Ada]>/[Ada]");
    }

    private record Model(String value) {}

    public static class ModelWithStaticMethod {
        public String getValue() {
            return "value";
        }

        public static String helper() {
            return "helper";
        }
    }

    @HandlebarsTest(Engine.RUNTIME)
    void ignoresStaticMethodsWhenLookingUpBeanProperties() {
        expectTemplate("{{value}}").withInput(new ModelWithStaticMethod()).rendersTo("value");
    }

    @HandlebarsTest
    void supportsCustomPropertyLookup() {
        expectTemplate("{{value}}")
                .withInput(new Model("custom"))
                .withPropertyLookup(new PropertyLookup() {
                    @Override
                    public boolean supports(Object scope) {
                        return scope instanceof Model;
                    }

                    @Override
                    public Object lookup(Object scope, String path, FallbackMode mode) {
                        return path.equals("value") ? ((Model) scope).value() : mode.resolve(scope, path, null);
                    }
                })
                .rendersTo("custom");
    }

    @HandlebarsTest
    void supportsFragmentsAndPreservesMissingFragmentErrors() {
        expectTemplate("before{{#fragment 'card'}}Hello {{name}}{{/fragment}}after")
                .withInput(Map.of("name", "Ada"))
                .withFragment("card")
                .hasDocument(document -> assertThat(document.source())
                        .isEqualTo("before{{#fragment 'card'}}Hello {{name}}{{/fragment}}after"))
                .rendersTo("Hello Ada");
        assertThatThrownBy(() -> expectTemplate("hello").withFragment("missing").rendersTo(""))
                .isInstanceOf(TemplateException.class);
    }

    @HandlebarsTest
    void passesOptionsThroughAndPreservesRenderErrors() {
        assertThatThrownBy(() -> expectTemplate("{{missing}}")
                        .withOption(CompilerOption.STRICT)
                        .rendersTo(""))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("'missing' not defined");
    }

    public static class Helpers {
        public static String upper(String value) {
            return value.toUpperCase(java.util.Locale.ROOT);
        }

        public static String surrounded(String value, @Helper.Hash("suffix") String suffix) {
            return "[" + value + suffix + "]";
        }

        public static String joined(String... values) {
            return String.join("-", values);
        }

        public static Object context(@Helper.Context Object context) {
            return context;
        }

        public static RenderSequence repeat(Options options) {
            return RenderSequence.builder()
                    .append(options.fn())
                    .append(options.fn())
                    .build();
        }

        public String lower(String value) {
            return value.toLowerCase(java.util.Locale.ROOT);
        }
    }

    @HandlebarsTest
    void supportsHelperSourcesForBothEngines() {
        expectTemplate("{{upper 'ada'}}/{{surrounded 'x' suffix='!'}}/" + "{{context}}/{{#repeat}}!{{/repeat}}")
                .withHelpers(Helpers.class)
                .withInput("ctx")
                .rendersTo("ADA/[x!]/ctx/!!");
    }

    @HandlebarsTest
    void bindsHelperHashArgumentsByParameterName() {
        expectTemplate("{{upper value='ada'}}/{{upper value=(upper value='bob')}}/" + "{{upper 'ignored' value='eve'}}")
                .withHelpers(Helpers.class)
                .withInput("context")
                .rendersTo("ADA/BOB/EVE");
    }

    @HandlebarsTest(Engine.RUNTIME)
    void supportsRuntimeInstanceAndVarargsHelperSources() {
        expectTemplate("{{lower 'ADA'}}/{{joined 'a' 'b'}}")
                .withHelpers(Helpers.class)
                .rendersTo("ada/a-b");
    }

    public static class PredicateHelpers {
        public static boolean even(int value) {
            return value % 2 == 0;
        }
    }

    @HandlebarsTest(Engine.RUNTIME)
    void routesOrdinaryHelperResultsThroughBlockHelperMissing() {
        expectTemplate("{{#even 2}}yes{{else}}no{{/even}}/{{#even 3}}yes{{else}}no{{/even}}")
                .withHelpers(PredicateHelpers.class)
                .rendersTo("yes/no");
    }

    public enum EnumHelpers implements Helper {
        GREETING;

        @Override
        public Object apply(Options options) {
            return "Hello " + options.argument(0);
        }
    }

    @HandlebarsTest
    void supportsEnumHelperSources() {
        expectTemplate("{{greeting 'Ada'}}").withHelpers(EnumHelpers.class).rendersTo("Hello Ada");
    }

    @HandlebarsTest
    void assertionsDoNotLeakConfiguration() {
        expectTemplate("{{name}}").withHelper("name", options -> "helper").rendersTo("helper");
        expectTemplate("{{name}}").withInput(Map.of("name", "model")).rendersTo("model");
    }

    @HandlebarsTest(Engine.BUILD_TIME)
    void canSelectOnlyBuildTime(Engine engine) {
        assertThat(engine).isEqualTo(Engine.BUILD_TIME);
        expectTemplate("build").rendersTo("build");
    }

    @HandlebarsTest(Engine.RUNTIME)
    void canSelectOnlyRuntime(Engine engine) {
        assertThat(engine).isEqualTo(Engine.RUNTIME);
        expectTemplate("runtime").rendersTo("runtime");
    }
}
