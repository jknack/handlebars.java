/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.test;

import static org.assertj.core.api.Assertions.*;

import dev.handlebarsjava.ExecutableTemplate;
import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.TemplateRegistry;
import dev.handlebarsjava.parser.CompilerOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TemplateRegistryTest {
    @TempDir
    Path directory;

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
        var root = templateRoot();
        write(root, "pages/home.hbs", "{{@model java.lang.String}}\nHello {{this}}! {{> footer.hbs}}");
        write(root, "footer.hbs", "Bye");
        var result = compile(root, """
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
    void processorGeneratesEmptyRegistry() throws Exception {
        var result = compile(templateRoot(), "package example; public class Client {}");
        assertThat(result.succeeded()).as(result.diagnostics()).isTrue();
        try (var loader = result.classLoader()) {
            var registry = (TemplateRegistry)
                    loader.loadClass("templates.Templates").getConstructor().newInstance();
            assertThat(registry.getTemplate("missing")).isNull();
        }
    }

    @Test
    void processorGeneratesKeywordAndObjectMethodAccessors() throws Exception {
        var root = templateRoot();
        write(root, "class.hbs", "");
        write(root, "wait.hbs", "");
        write(root, "to-string.hbs", "");
        var result = compile(root, "package example; public class Client {}");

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
        var root = templateRoot();
        write(root, "items.hbs", "{{@model java.util.List<java.lang.String>}}\n{{#each this}}{{this}}{{/each}}");
        var result = compile(root, """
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
        var root = templateRoot();
        write(root, "home.hbs", "{{@model java.lang.String}}\n{{this}}");
        var result = compile(root, """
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

    private Path templateRoot() throws Exception {
        return Files.createDirectories(directory.resolve("templates"));
    }

    private void write(Path root, String name, String content) throws Exception {
        var file = root.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private ProcessorTestCompiler.Result compile(Path root, String clientSource) throws Exception {
        return ProcessorTestCompiler.compile(
                List.of(root), List.of(), Set.<CompilerOption>of(), "example.Client", clientSource);
    }
}
