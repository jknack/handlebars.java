/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.specs.handlebars;

import static dev.handlebarsjava.Handlebars.Utils.mapOf;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.handlebarsjava.TemplateException;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.test.HandlebarsTest;
import java.util.List;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.DisplayName;

/** https://github.com/handlebars-lang/handlebars.js/blob/master/spec/strict.js */
@DisplayName("strict")
public class StrictTest {

    public record Strict00(String bar) {}

    @HandlebarsTest
    @DisplayName("should error on missing property lookup")
    void shoulderroronmissingpropertylookup() {
        assertThat(assertThrows(
                        TemplateException.class,
                        () -> expectTemplate("{{hello}}")
                                .withOption(CompilerOption.STRICT)
                                .rendersTo("")))
                .hasMessageContaining("'hello' not defined");

        assertThat(assertThrows(
                        TemplateException.class,
                        () -> expectTemplate("{{hello}}")
                                .withOption(CompilerOption.STRICT)
                                .withInput(mapOf())
                                .rendersTo("")))
                .hasMessageContaining("'hello' not defined");

        assertThat(assertThrows(
                        TemplateException.class,
                        () -> expectTemplate("""
                            {{@model dev.handlebarsjava.specs.handlebars.StrictTest$Strict00}}
                            {{bar}}
                            {{hello}}
                            """)
                                .withOption(CompilerOption.STRICT)
                                .withInput(new Strict00("foo"))
                                .rendersTo("")))
                .hasMessageMatching("(?s).*('hello' not defined).*");
    }

    public record Strict01() {}

    public record Strict02(Strict00 hello) {}

    @HandlebarsTest
    @DisplayName("should error on missing child")
    void shoulderroronmissingchild() {
        expectTemplate("{{hello.bar}}")
                .withInput(mapOf("hello", mapOf("bar", "foo")))
                .rendersTo("foo");

        assertThat(assertThrows(
                        TemplateException.class,
                        () -> expectTemplate("{{hello.bar}}")
                                .withOption(CompilerOption.STRICT)
                                .withInput(mapOf("hello", mapOf()))
                                .rendersTo("")))
                .hasMessageContaining("'bar' not defined");

        assertThat(assertThrows(
                        TemplateException.class,
                        () -> expectTemplate("""
                            {{@model dev.handlebarsjava.specs.handlebars.StrictTest$Strict01}}
                            {{hello.bar}}
                            """)
                                .withOption(CompilerOption.STRICT)
                                .withInput(new Strict01())
                                .rendersTo("")))
                .hasMessageMatching("(?s).*('hello' not defined).*");

        // null is OK
        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.StrictTest$Strict02}}
            {{hello.bar}}\
            """)
                .withOption(CompilerOption.STRICT)
                .withInput(new Strict02(null))
                .rendersTo("");
    }

    @HandlebarsTest
    @DisplayName("should handle array length")
    void shouldhandlearraylength() {
        // array length on STRICT vs NO STRICT mode
        expectTemplate("{{hello.length}}")
                .withOption(CompilerOption.STRICT)
                .withInput(mapOf("hello", new Object[] {1, 2, 3}))
                .rendersTo("3");
        expectTemplate("{{hello.length}}")
                .withInput(mapOf("hello", new Object[] {1, 2, 3}))
                .rendersTo("3");

        // List
        expectTemplate("{{hello.size}}")
                .withOption(CompilerOption.STRICT)
                .withInput(mapOf("hello", List.of(1, 2, 3)))
                .rendersTo("3");
        expectTemplate("{{hello.size}}")
                .withInput(mapOf("hello", List.of(1, 2, 3)))
                .rendersTo("3");
    }

    @HandlebarsTest
    @DisplayName("should handle string length")
    void shouldhandlestringlength() {
        expectTemplate("{{hello.length}}")
                .withOption(CompilerOption.STRICT)
                .withInput(mapOf("hello", "world"))
                .rendersTo("5");
        expectTemplate("{{hello.length}}").withInput(mapOf("hello", "world")).rendersTo("5");

        expectTemplate("""
            {{@model java.lang.String}}
            {{length}}\
            """).withOption(CompilerOption.STRICT).withInput("world").rendersTo("5");
    }

    @HandlebarsTest
    @DisplayName("should error on missing property lookup in known helpers mode")
    void shoulderroronmissingpropertylookupinknownhelpersmode() {
        assertThat(assertThrows(
                        TemplateException.class,
                        () -> expectTemplate("{{hello}}")
                                .withOption(CompilerOption.STRICT, CompilerOption.KNOWN_HELPERS_ONLY)
                                .rendersTo("")))
                .hasMessageContaining("'hello' not defined");
    }

    @HandlebarsTest
    @DisplayName("should error on missing data lookup")
    void shoulderroronmissingdatalookup() {
        assertThat(assertThrows(
                        TemplateException.class,
                        () -> expectTemplate("{{@hello}}")
                                .withOption(CompilerOption.STRICT)
                                .rendersTo("")))
                .hasMessageContaining("'hello' not defined");

        assertThat(assertThrows(
                        TemplateException.class,
                        () -> expectTemplate("{{@hello.bar}}")
                                .withOption(CompilerOption.STRICT)
                                .withData(mapOf("hello", mapOf()))
                                .rendersTo("")))
                .hasMessageContaining("'bar' not defined");
    }

    @HandlebarsTest
    @DisplayName("should not run helperMissing for helper calls")
    void shouldnotrunhelperMissingforhelpercalls() {
        assertThat(assertThrows(
                        TemplateException.class,
                        () -> expectTemplate("{{hello foo}}")
                                .withOption(CompilerOption.STRICT)
                                .withInput(mapOf("foo", "bar"))
                                .rendersTo("")))
                .hasMessageContaining("'hello' not defined");
    }

    @HandlebarsTest
    @DisplayName("should throw on ambiguous blocks")
    void shouldthrowonambiguousblocks() {
        assertThat(assertThrows(
                        TemplateException.class,
                        () -> expectTemplate("{{#hello}}{{/hello}}")
                                .withOption(CompilerOption.STRICT)
                                .rendersTo("")))
                .hasMessageContaining("'hello' not defined");

        assertThat(assertThrows(
                        TemplateException.class,
                        () -> expectTemplate("{{^hello}}{{/hello}}")
                                .withOption(CompilerOption.STRICT)
                                .rendersTo("")))
                .hasMessageContaining("'hello' not defined");

        assertThat(assertThrows(
                        TemplateException.class,
                        () -> expectTemplate("{{#hello.bar}}{{/hello.bar}}")
                                .withOption(CompilerOption.STRICT)
                                .withInput(mapOf("hello", mapOf()))
                                .rendersTo("")))
                .hasMessageContaining("'bar' not defined");
    }

    @HandlebarsTest
    @DisplayName("should allow undefined parameters when passed to helpers")
    void shouldallowundefinedparameterswhenpassedtohelpers() {
        expectTemplate("{{#unless foo}}success{{/unless}}")
                .withOption(CompilerOption.STRICT)
                .rendersTo("success");
    }

    @HandlebarsTest
    @DisplayName("should allow undefined hash when passed to helpers")
    void shouldallowundefinedhashwhenpassedtohelpers() {
        expectTemplate("{{helper value=@foo}}")
                .withOption(CompilerOption.STRICT)
                .withHelper("helper", (options) -> options.hash("value") == null ? "success" : "failure")
                .rendersTo("success");
    }

    @HandlebarsTest
    @DisplayName("should show error location on missing property lookup")
    void shouldshowerrorlocationonmissingpropertylookup() {
        assertThat(assertThrows(
                        TemplateException.class,
                        () -> expectTemplate("\n\n\n   {{hello}}")
                                .withOption(CompilerOption.STRICT)
                                .rendersTo("")))
                .hasMessageContaining(
                        "should show error location on missing property lookup.hbs:[4,4] {{hello}}: 'hello' not defined");
    }

    @HandlebarsTest
    @DisplayName("strict and compat mode")
    void strictandcompatmode() {
        expectTemplate("{{v}}")
                .withOption(CompilerOption.STRICT, CompilerOption.COMPAT_MODE)
                .withInput(mapOf("v", "a"))
                .rendersTo("a");

        assertThat(assertThrows(
                        TemplateException.class,
                        () -> expectTemplate("{{v}}")
                                .withOption(CompilerOption.STRICT, CompilerOption.COMPAT_MODE)
                                .rendersTo("a")))
                .hasMessageContaining("'v' not defined");

        expectTemplate("{{#foo}}Hello {{bar}}{{/foo}}")
                .withOption(CompilerOption.STRICT, CompilerOption.COMPAT_MODE)
                .withInput(mapOf("foo", true, "bar", "World"))
                .rendersTo("Hello World");

        assertThat(assertThrows(
                        TemplateException.class,
                        () -> expectTemplate("{{#each items}}{{name}}{{/each}}")
                                .withOption(CompilerOption.STRICT, CompilerOption.COMPAT_MODE)
                                .withInput(mapOf("items", List.of(1, 2)))
                                .rendersTo("")))
                .hasMessageContaining("'name' not defined");

        expectTemplate("{{#each items}}{{name}}{{/each}}")
                .withOption(CompilerOption.STRICT, CompilerOption.COMPAT_MODE)
                .withInput(mapOf("name", "root", "items", List.of(mapOf())))
                .rendersTo("root");

        expectTemplate("{{#with child}}{{name.first}}{{/with}}")
                .withOption(CompilerOption.STRICT, CompilerOption.COMPAT_MODE)
                .withInput(mapOf("name", mapOf("first", "root"), "child", mapOf("x", "y")))
                .rendersTo("root");

        expectTemplate("{{#each items}}{{name}}{{/each}}")
                .withOption(CompilerOption.STRICT, CompilerOption.COMPAT_MODE)
                .withInput(mapOf("name", "root", "items", List.of(mapOf("name", null))))
                .rendersTo("");
    }

    public record Strict03(@NonNull String bar) {}

    public record Strict04(@NonNull Strict03 hello) {}

    @HandlebarsTest
    @DisplayName("assume objects")
    void assumeobjects() {
        // All these tests are here, but we don't offer such option on Stembars:
        expectTemplate("{{hello}}").rendersTo("");

        expectTemplate("{{hello.bar}}").withInput(mapOf("hello", mapOf())).rendersTo("");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.StrictTest$Strict04}}
            {{hello.bar}}\
            """).withInput(new Strict04(new Strict03("x"))).rendersTo("x");
    }
}
