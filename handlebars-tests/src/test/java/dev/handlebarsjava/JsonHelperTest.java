/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.Handlebars.Utils.mapOf;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.annotation.JsonView;
import dev.handlebarsjava.jackson.JsonHelpers;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.processor.HandlebarsProcessor;
import dev.handlebarsjava.test.HandlebarsTest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

public class JsonHelperTest {
    public static class Views {
        public static class Public {}
    }

    public static class User {
        @JsonView(Views.Public.class)
        public String name = "edgar";

        public String password = "secret";
    }

    @HandlebarsTest
    void rendersJson() {
        expectTemplate("{{json this}}")
                .withHelpers(JsonHelpers.class)
                .withInput(mapOf("model", mapOf("a", 1, "b", List.of("x"))))
                .rendersTo("{\"model\":{\"a\":1,\"b\":[\"x\"]}}");

        expectTemplate("{{json model}}")
                .withHelpers(JsonHelpers.class)
                .withInput(mapOf("model", mapOf("a", 1, "b", List.of("x"))))
                .rendersTo("{\"a\":1,\"b\":[\"x\"]}");
    }

    @HandlebarsTest
    void usesDefaultWhenModelIsNull() {
        expectTemplate("{{json model}}|{{json model default=\"{}\"}}|{{json missing default=\"[]\"}}")
                .withHelpers(JsonHelpers.class)
                .withInput(mapOf("model", null))
                .rendersTo("|{}|[]");
    }

    @HandlebarsTest
    void prettyPrints() {
        expectTemplate("{{json model pretty=true}}")
                .withHelpers(JsonHelpers.class)
                .withInput(mapOf("model", mapOf("a", 1)))
                .rendersTo("{\n  \"a\" : 1\n}".replace("\n", System.lineSeparator()));
    }

    @HandlebarsTest
    void htmlSafeByDefault() {
        expectTemplate("{{json model}}")
                .withHelpers(JsonHelpers.class)
                .withInput(mapOf("model", mapOf("a", "</script>&'")))
                .rendersTo("{\"a\":\"\\u003C/script\\u003E\\u0026\\u0027\"}");
    }

    @HandlebarsTest
    void canDisableHtmlSafe() {
        expectTemplate("{{json model htmlSafe=false}}")
                .withHelpers(JsonHelpers.class)
                .withInput(mapOf("model", mapOf("a", "<b>")))
                .rendersTo("{\"a\":\"<b>\"}");
    }

    @HandlebarsTest
    void appliesViews() {
        expectTemplate("{{json model view=\"" + Views.Public.class.getName() + "\"}}")
                .withHelpers(JsonHelpers.class)
                .withInput(mapOf("model", new User()))
                .rendersTo("{\"name\":\"edgar\"}");
    }

    @HandlebarsTest
    void parsesJson() {
        expectTemplate(
                        "{{#each (parseJson payload)}}{{@key}}={{this}};{{/each}}|{{#with (parseJson payload)}}{{b}}{{/with}}|{{parseJson blank}}")
                .withHelpers(JsonHelpers.class)
                .withInput(mapOf("payload", "{\"a\":1,\"b\":\"x\"}", "blank", " "))
                .rendersTo("a=1;b=x;|x|");
    }

    @HandlebarsTest
    void extractsWithJsonPointer() {
        expectTemplate("{{jsonPath model \"/user/name\"}}|{{jsonPath model \"/items/1\"}}|{{jsonPath model \"/nope\"}}"
                        + "|{{jsonPath doc \"/a\"}}")
                .withHelpers(JsonHelpers.class)
                .withInput(mapOf(
                        "model",
                        mapOf("user", mapOf("name", "edgar"), "items", List.of(10, 20)),
                        "doc",
                        "{\"a\":\"s\"}"))
                .rendersTo("edgar|20||s");
    }

    @HandlebarsTest
    void listsKeys() {
        expectTemplate("{{#each (jsonKeys model)}}{{this}},{{/each}}|{{#each (jsonKeys list)}}{{this}},{{/each}}"
                        + "|{{#each (jsonKeys missing)}}x{{/each}}")
                .withHelpers(JsonHelpers.class)
                .withInput(mapOf("model", mapOf("a", 1, "b", 2), "list", List.of("x", "y")))
                .rendersTo("a,b,|0,1,|");
    }

    @HandlebarsTest(HandlebarsTest.Engine.BUILD_TIME)
    void badOptionCheckOnCompileTime() {
        assertThatThrownBy(() -> expectTemplate("{{json this prettier=true}}")
                        .withHelpers(JsonHelpers.class)
                        .withInput(new Object())
                        .preparesSuccessfully())
                .isInstanceOf(TemplateException.class)
                .hasMessage("""
                        badOptionCheckOnCompileTime.hbs:[1,12]: Unknown option 'prettier' for helper 'json'. Supported options: [value, default, view, htmlSafe, pretty]:
                           1 | {{json this prettier=true}}
                             |             ^^^^^^^^\
                        """);

        assertThatThrownBy(() -> expectTemplate("{{json this pretty='yes'}}")
                        .withHelpers(JsonHelpers.class)
                        .withInput(new Object())
                        .preparesSuccessfully())
                .isInstanceOf(TemplateException.class)
                .hasMessage("""
                        badOptionCheckOnCompileTime.hbs:[1,19]: Invalid value 'yes' for 'pretty' of helper 'json': expected boolean:
                           1 | {{json this pretty='yes'}}
                             |                    ^^^^^\
                        """);
    }

    @HandlebarsTest(HandlebarsTest.Engine.RUNTIME)
    void badOptionCheckOnRuntime() {
        assertThatThrownBy(() -> expectTemplate("{{json this prettier=true}}")
                        .withHelpers(JsonHelpers.class)
                        .withInput(new Object())
                        .rendersTo(""))
                .isInstanceOf(TemplateException.class)
                .hasMessage(
                        "badOptionCheckOnRuntime.hbs:[1,1] {{json this prettier=true}}: Unknown option 'prettier' for helper 'json'. Supported options: [value, default, view, htmlSafe, pretty]");
    }

    @HandlebarsTest
    void helperIsKnownFromExplicitProvider() {
        expectTemplate("{{json model pretty=true}}")
                .withHelpers(JsonHelpers.class)
                .withOption(CompilerOption.KNOWN_HELPERS_ONLY)
                .withInput(mapOf("model", mapOf("a", 1)))
                .rendersTo("{\n  \"a\" : 1\n}".replace("\n", System.lineSeparator()));
    }

    @Test
    void processorResolvesJsonAliasFromCompileClasspath(@TempDir Path directory) throws Exception {
        var templates = Files.createDirectories(directory.resolve("templates"));
        Files.writeString(
                templates.resolve("hello.hbs"),
                "{{json this}}|{{parseJson this}}|{{jsonPath this \"/name\"}}|{{jsonKeys this}}");
        var source = directory.resolve("Unused.java");
        Files.writeString(source, "package example; public class Unused {}");
        var output = Files.createDirectories(directory.resolve("target/classes"));
        var generated = Files.createDirectories(directory.resolve("generated"));
        var compiler = javax.tools.ToolProvider.getSystemJavaCompiler();
        var diagnostics = new java.io.StringWriter();
        try (var manager = compiler.getStandardFileManager(null, null, null)) {
            var task = compiler.getTask(
                    diagnostics,
                    manager,
                    null,
                    List.of(
                            "--release",
                            "21",
                            "-classpath",
                            System.getProperty("java.class.path"),
                            "-d",
                            output.toString(),
                            "-s",
                            generated.toString(),
                            "-A" + HandlebarsProcessor.INPUT_DIRECTORIES + "=" + templates,
                            "-A" + HandlebarsProcessor.KNOWN_HELPERS + "=@json",
                            "-A" + HandlebarsProcessor.COMPILER_OPTIONS + "=KNOWN_HELPERS_ONLY"),
                    null,
                    manager.getJavaFileObjects(source));
            task.setProcessors(List.of(new HandlebarsProcessor()));
            assertThat(task.call()).as(diagnostics.toString()).isTrue();
        }
        assertThat(Files.readString(generated.resolve("templates/HelloTemplate.java")))
                .contains("JsonHelpers.class", ".json(", ".parseJson(", ".jsonPath(", ".jsonKeys(");
    }

    @Test
    void usesTheGivenMapperAndAliases() {
        var helpers = new JsonHelpers(JsonMapper.builder()
                        .enable(SerializationFeature.INDENT_OUTPUT)
                        .build())
                .viewAlias("public", Views.Public.class);

        assertThat(helpers.json(new User(), null, "public", null, null)
                        .toString()
                        .replace("\r\n", "\n"))
                .isEqualTo("{\n  \"name\" : \"edgar\"\n}");
        assertThat(helpers.json(Map.of("a", 1), null, null, null, null)
                        .toString()
                        .replace("\r\n", "\n"))
                .isEqualTo("{\n  \"a\" : 1\n}");
    }

    @Test
    void failsOnUnknownView() {
        assertThatThrownBy(() -> new JsonHelpers().json("x", null, "no.Such", null, null))
                .isInstanceOf(ClassNotFoundException.class)
                .hasMessage("no.Such");
    }
}
