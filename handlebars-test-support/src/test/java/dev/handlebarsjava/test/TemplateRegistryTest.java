/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.test;

import static org.assertj.core.api.Assertions.*;

import dev.handlebarsjava.ExecutableTemplate;
import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.TemplateFragment;
import dev.handlebarsjava.TemplateRegistry;
import dev.handlebarsjava.parser.CompilerOption;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TemplateRegistryTest {
    @Test
    void composesRegistriesInRegistrationOrder() {
        ExecutableTemplate<Object> firstTemplate = (engine, context) -> {};
        ExecutableTemplate<Object> secondTemplate = (engine, context) -> {};
        ExecutableTemplate<Object> thirdTemplate = (engine, context) -> {};
        TemplateRegistry first = name -> switch (name) {
            case "shared", "first" -> firstTemplate;
            default -> null;
        };
        TemplateRegistry second = name -> switch (name) {
            case "shared", "second" -> secondTemplate;
            default -> null;
        };
        TemplateRegistry third = name -> name.equals("third") ? thirdTemplate : null;

        var handlebars = Handlebars.builder()
                .withRegistry(first, second)
                .withRegistry(third)
                .build();

        assertThat(handlebars.getTemplate("shared")).isSameAs(firstTemplate);
        assertThat(handlebars.getTemplate("second")).isSameAs(secondTemplate);
        assertThat(handlebars.getTemplate("third")).isSameAs(thirdTemplate);
    }

    @Test
    void processorGeneratesRegistryWithTypedAccessorsAndPartials() throws Exception {
        var result = compile(
                Map.of(
                        "pages/home.hbs", "{{@model java.lang.String}}\nHello {{this}}! {{> footer.hbs}}",
                        "footer.hbs", "Bye"),
                """
                package example;
                import dev.handlebarsjava.*;
                import templates.Templates;
                public class Client {
                    public static String render() {
                        ExecutableTemplate<String> home = Templates.pagesHome();
                        return Handlebars.builder().withRegistry(new Templates()).build().render(home, "Ada");
                    }
                }
                """);

        assertThat(result.succeeded()).as(result.diagnostics()).isTrue();
        try (var loader = result.classLoader()) {
            var client = loader.loadClass("example.Client");
            assertThat(client.getMethod("render").invoke(null)).isEqualTo("Hello Ada! Bye");
            var type = loader.loadClass("templates.Templates");
            var registry = (TemplateRegistry) type.getConstructor().newInstance();
            assertThat(registry.getTemplate("pages/home.hbs"))
                    .isSameAs(type.getMethod("pagesHome").invoke(null));
            assertThat(registry.getTemplate("missing")).isNull();
            assertThat(Handlebars.builder().withRegistry(registry).build().render("footer.hbs", Map.of()))
                    .isEqualTo("Bye");
        }
    }

    @Test
    void generatedFragmentEnumPreservesNamesAndRendersFragments() throws Exception {
        var result =
                compile(Map.of("user.hbs", "before{{#fragment \"archive-actions\"}}archived{{/fragment}}after"), """
                package example;
                import dev.handlebarsjava.*;
                import templates.Templates;
                public class Client {
                    public static String render() {
                        TemplateFragment fragment = Templates.User.ARCHIVE_ACTIONS;
                        var renderer = Handlebars.builder().build().renderer(Templates.user());
                        var selected = renderer.fragment(fragment);
                        return renderer.render(null) + "|" + selected.render(null);
                    }
                    public static String name() {
                        return Templates.User.ARCHIVE_ACTIONS.fragmentName();
                    }
                }
                """);

        assertThat(result.succeeded()).as(result.diagnostics()).isTrue();
        try (var loader = result.classLoader()) {
            var client = loader.loadClass("example.Client");
            assertThat(client.getMethod("name").invoke(null)).isEqualTo("archive-actions");
            assertThat(client.getMethod("render").invoke(null)).isEqualTo("beforearchivedafter|archived");
        }
    }

    @Test
    void fragmentContractRejectsNullFragmentAndName() {
        ExecutableTemplate<Object> template = (engine, context) -> {};
        var renderer = Handlebars.builder().build().renderer(template);
        assertThatNullPointerException().isThrownBy(() -> renderer.fragment((TemplateFragment) null));
        assertThatNullPointerException().isThrownBy(() -> renderer.fragment(() -> null));
    }

    @Test
    void generatedFragmentEnumRejectsMisspelledConstant() throws Exception {
        var result = compile(Map.of("user.hbs", "{{#fragment \"archive-actions\"}}archived{{/fragment}}"), """
                package example;
                import dev.handlebarsjava.*;
                import templates.Templates;
                public class Client {
                    public static void render() {
                        Handlebars.builder().build().renderer(Templates.user())
                            .fragment(Templates.User.ARCHIVE_ACTION);
                    }
                }
                """);
        assertThat(result.succeeded()).isFalse();
        assertThat(result.diagnostics()).contains("ARCHIVE_ACTION");
    }

    @Test
    void rendersMultipleGeneratedFragmentConstants() throws Exception {
        var result = compile(
                Map.of(
                        "user.hbs",
                        "{{#fragment \"first-item\"}}First{{/fragment}}"
                                + "{{#fragment \"second-item\"}}Second{{/fragment}}"),
                """
                package example;
                import dev.handlebarsjava.*;
                import templates.Templates;
                public class Client {
                    public static String render() {
                        return Handlebars.builder().build().renderer(Templates.user())
                            .fragment(Templates.User.SECOND_ITEM)
                            .render(null);
                    }
                    public static String renderStrings() {
                        return Handlebars.builder().build().renderer(Templates.user())
                            .fragment("first-item", "second-item").render(null);
                    }
                    public static String renderJoined() {
                        var renderer = Handlebars.builder().build().renderer(Templates.user())
                            .fragmentSeparator("|", "[", "]")
                            .fragment(Templates.User.SECOND_ITEM, Templates.User.FIRST_ITEM);
                        var out = new java.io.StringWriter();
                        renderer.streamTo(null, out);
                        return renderer.render(null) + "/" + out + "/"
                            + renderer.fragmentSeparator("-").render(null);
                    }
                }
                """);
        assertThat(result.succeeded()).as(result.diagnostics()).isTrue();
        try (var loader = result.classLoader()) {
            var client = loader.loadClass("example.Client");
            assertThat(client.getMethod("render").invoke(null)).isEqualTo("Second");
            assertThat(client.getMethod("renderStrings").invoke(null)).isEqualTo("FirstSecond");
            assertThat(client.getMethod("renderJoined").invoke(null))
                    .isEqualTo("[Second|First]/[Second|First]/Second-First");
        }
    }

    @Test
    void processorGeneratesEmptyRegistry() throws Exception {
        var result = compile(Map.of(), "package example; public class Client {}");
        assertThat(result.succeeded()).as(result.diagnostics()).isTrue();
        try (var loader = result.classLoader()) {
            var registry = (TemplateRegistry)
                    loader.loadClass("templates.Templates").getConstructor().newInstance();
            assertThat(registry.getTemplate("missing")).isNull();
        }
    }

    @Test
    void processorGeneratesKeywordAndObjectMethodAccessors() throws Exception {
        var result = compile(
                Map.of("class.hbs", "", "wait.hbs", "", "to-string.hbs", ""),
                "package example; public class Client {}");

        assertThat(result.succeeded()).as(result.diagnostics()).isTrue();
        try (var loader = result.classLoader()) {
            var registry = loader.loadClass("templates.Templates");
            assertThat(registry.getMethod("classTemplate")).isNotNull();
            assertThat(registry.getMethod("waitTemplate")).isNotNull();
            assertThat(registry.getMethod("toStringTemplate")).isNotNull();
        }
    }

    @Test
    void processorPreservesParameterizedModelTypes() throws Exception {
        var result = compile(
                Map.of("items.hbs", "{{@model java.util.List<java.lang.String>}}\n{{#each this}}{{this}}{{/each}}"),
                """
                package example;
                import dev.handlebarsjava.*;
                import templates.Templates;
                import java.util.List;
                public class Client {
                    public static String render() {
                        ExecutableTemplate<List<String>> items = Templates.items();
                        return Handlebars.builder().build().render(items, List.of("a", "b"));
                    }
                }
                """);

        assertThat(result.succeeded()).as(result.diagnostics()).isTrue();
        try (var loader = result.classLoader()) {
            assertThat(loader.loadClass("example.Client").getMethod("render").invoke(null))
                    .isEqualTo("ab");
        }
    }

    @Test
    void generatedTypedAccessorRejectsWrongModelAtJavaCompilation() throws Exception {
        var result = compile(Map.of("home.hbs", "{{@model java.lang.String}}\n{{this}}"), """
                package example;
                import dev.handlebarsjava.*;
                import templates.Templates;
                public class Client {
                    public static String render() {
                        return Handlebars.builder().build().render(Templates.home(), 42);
                    }
                }
                """);

        assertThat(result.succeeded()).isFalse();
        assertThat(result.diagnostics()).contains("incompatible bounds");
    }

    private ProcessorTestCompiler.Result compile(Map<String, String> templates, String clientSource) throws Exception {
        return ProcessorTestCompiler.compile(
                templates, List.of(), Set.<CompilerOption>of(), "example.Client", clientSource);
    }
}
