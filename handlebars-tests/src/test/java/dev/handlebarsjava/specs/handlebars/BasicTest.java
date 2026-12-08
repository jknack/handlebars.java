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

import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.Options;
import dev.handlebarsjava.RenderSequence;
import dev.handlebarsjava.TemplateException;
import dev.handlebarsjava.test.HandlebarsTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;

/** See https://github.com/handlebars-lang/handlebars.js/blob/master/spec/basic.js */
@DisplayName("basic")
public class BasicTest {
    @HandlebarsTest
    void escaping() {
        expectTemplate("\\{{foo}}").withInput(Map.of("foo", "food")).rendersTo("{{foo}}");

        expectTemplate("content \\{{foo}}").withInput(Map.of("foo", "food")).rendersTo("content {{foo}}");

        expectTemplate("\\\\{{foo}}").withInput(Map.of("foo", "food")).rendersTo("\\food");

        expectTemplate("content \\\\{{foo}}").withInput(Map.of("foo", "food")).rendersTo("content \\food");

        expectTemplate("\\\\ {{foo}}").withInput(Map.of("foo", "food")).rendersTo("\\\\ food");
    }

    @HandlebarsTest
    @DisplayName("compiling with a basic context")
    void compilingWithBasicContext() {
        expectTemplate("Goodbye\n{{cruel}}\n{{world}}!")
                .withInput(Map.of(
                        "cruel", "cruel",
                        "world", "world"))
                .rendersTo("Goodbye\ncruel\nworld!");
    }

    @HandlebarsTest
    @DisplayName("compiling with a string context")
    void compilingWithStringContext() {
        expectTemplate("{{.}}{{length}}").withInput("bye").rendersTo("bye3");
    }

    @HandlebarsTest
    @DisplayName("compiling with an undefined context")
    void compilingWithUndefinedContext() {
        expectTemplate("Goodbye\n{{cruel}}\n{{world.bar}}!").rendersTo("Goodbye\n\n!");
        expectTemplate("{{#unless foo}}Goodbye{{../test}}{{test2}}{{/unless}}").rendersTo("Goodbye");
    }

    @HandlebarsTest
    void comments() {
        expectTemplate("{{! Goodbye}}Goodbye\n{{cruel}}\n{{world}}!")
                .withInput(Map.of(
                        "cruel", "cruel",
                        "world", "world"))
                .rendersTo("Goodbye\ncruel\nworld!");

        expectTemplate("    {{~! comment ~}}      blah").rendersTo("blah");

        expectTemplate("    {{~!-- long-comment --~}}      blah").rendersTo("blah");

        expectTemplate("    {{! comment ~}}      blah").rendersTo("    blah");

        expectTemplate("    {{!-- long-comment --~}}      blah").rendersTo("    blah");

        expectTemplate("    {{~! comment}}      blah").rendersTo("      blah");

        expectTemplate("    {{~!-- long-comment --}}      blah").rendersTo("      blah");

        expectTemplate("{{!-- This comment may contain mustaches {{ like }} --}}")
                .rendersTo("");
    }

    @HandlebarsTest
    @DisplayName("booleans show the contents when true")
    void boolTrue() {
        var string = "{{#goodbye}}GOODBYE {{/goodbye}}cruel {{world}}!";
        expectTemplate(string)
                .withInput(Map.of("goodbye", true, "world", "world"))
                .rendersTo("GOODBYE cruel world!");

        expectTemplate(string)
                .withInput(Map.of("goodbye", false, "world", "world"))
                .rendersTo("cruel world!");
    }

    @HandlebarsTest
    @DisplayName("booleans do not show the contents when false")
    void boolFalse() {
        var string = "{{#goodbye}}GOODBYE {{/goodbye}}cruel {{world}}!";
        expectTemplate(string)
                .withInput(Map.of("goodbye", false, "world", "world"))
                .rendersTo("cruel world!");
    }

    @HandlebarsTest
    void zeros() {
        expectTemplate("num1: {{num1}}, num2: {{num2}}")
                .withInput(Map.of(
                        "num1", 42,
                        "num2", 0))
                .rendersTo("num1: 42, num2: 0");

        expectTemplate("num: {{.}}").withInput(0).rendersTo("num: 0");

        expectTemplate("num: {{num1/num2}}")
                .withInput(Map.of("num1", Map.of("num2", 0)))
                .rendersTo("num: 0");
    }

    @HandlebarsTest
    void falsy() {
        expectTemplate("val1: {{val1}}, val2: {{val2}}")
                .withInput(Map.of("val1", false, "val2", Boolean.FALSE))
                .rendersTo("val1: false, val2: false");

        expectTemplate("val: {{.}}").withInput(false).rendersTo("val: false");

        expectTemplate("val: {{val1/val2}}")
                .withInput(Map.of("val1", Map.of("val2", false)))
                .rendersTo("val: false");

        expectTemplate("val1: {{{val1}}}, val2: {{{val2}}}")
                .withInput(Map.of("val1", false, "val2", Boolean.FALSE))
                .rendersTo("val1: false, val2: false");

        expectTemplate("val: {{{val1/val2}}}")
                .withInput(Map.of("val1", Map.of("val2", false)))
                .rendersTo("val: false");
    }

    @HandlebarsTest
    @DisplayName("escaping text")
    void escapingText() {
        expectTemplate("Awesome's").rendersTo("Awesome's");

        expectTemplate("Awesome\\").rendersTo("Awesome\\");

        expectTemplate("Awesome\\\\ foo").rendersTo("Awesome\\\\ foo");

        expectTemplate("Awesome {{foo}}").withInput(Map.of("foo", "\\")).rendersTo("Awesome \\");

        expectTemplate(" ' ' ").rendersTo(" ' ' ");
    }

    @HandlebarsTest
    @DisplayName("escaping expressions")
    void escapingExpressions() {
        expectTemplate("{{{awesome}}}").withInput(Map.of("awesome", "&'\\<>")).rendersTo("&'\\<>");

        expectTemplate("{{&awesome}}").withInput(Map.of("awesome", "&'\\<>")).rendersTo("&'\\<>");

        expectTemplate("{{awesome}}")
                .withInput(Map.of("awesome", "&\"'`\\<>"))
                .rendersTo("&amp;&quot;&#x27;&#x60;\\&lt;&gt;");

        expectTemplate("{{awesome}}")
                .withInput(Map.of("awesome", "Escaped, <b> looks like: &lt;b&gt;"))
                .rendersTo("Escaped, &lt;b&gt; looks like: &amp;lt;b&amp;gt;");

        expectTemplate("{{hello.bar.ff}}")
                .withInput(mapOf("hello.bar.ff", "ignored", "hello", mapOf("bar", mapOf("ff", "nested"))))
                .rendersTo("nested");
    }

    @HandlebarsTest
    void newlines() {
        expectTemplate("Alan's\nTest").rendersTo("Alan's\nTest");

        expectTemplate("Alan's\rTest").rendersTo("Alan's\rTest");
    }

    public record SafeStringModel() {
        public CharSequence awesome() {
            return new Handlebars.SafeString("&'\\<>");
        }
    }

    @HandlebarsTest
    @DisplayName("functions returning safestrings shouldn't be escaped")
    void shouldNotEscapeSafeStrings() {
        expectTemplate("{{awesome}}").withInput(new SafeStringModel()).rendersTo("&'\\<>");
    }

    public record Fun0() {
        public String awesome() {
            return "Awesome";
        }
    }

    public record Fun00(String more) {
        public String awesome() {
            return this.more;
        }
    }

    @HandlebarsTest
    @DisplayName("functions are called and render their output")
    void functions() {
        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BasicTest$Fun0}}
            {{awesome}}\
            """).withInput(new Fun0()).rendersTo("Awesome");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BasicTest$Fun00}}
            {{awesome}}\
            """).withInput(new Fun00("More Awesome")).rendersTo("More Awesome");
    }

    @HandlebarsTest
    @DisplayName("model functions with arguments")
    void modelFunctionsWithArguments() {
        expectTemplate("""
            {{@model java.lang.String}}
            {{concat " world"}}\
            """).withInput("hello").rendersTo("hello world");
    }

    public record FunCtx00(String frank) {
        public String awesome(String context) {
            return context;
        }
    }

    public record FunCtx01() {
        public String awesome(String context) {
            return context;
        }
    }

    public record FunCtx02(FunCtx01 bar, String frank) {}

    @HandlebarsTest
    @DisplayName("functions with context argument")
    void functionsWithContextArgument() {
        expectTemplate("""
            {{awesome frank}}\
            """)
                .withInput(mapOf("frank", "Frank"))
                .withHelper("awesome", options -> options.arguments[0])
                .rendersTo("Frank");

        expectTemplate("""
            {{awesome frank}}\
            """)
                .withInput(mapOf("frank", "Frank"))
                .withHelper("awesome", options -> options.arguments[0])
                .withHelper("frank", options -> "should NOT OVERRIDE")
                .rendersTo("Frank");
    }

    @HandlebarsTest
    @DisplayName("model functions with context argument")
    void modelFunctionsWithContextArgument() {
        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BasicTest$FunCtx00}}
            {{awesome frank}}\
            """).withInput(new FunCtx00("Frank")).rendersTo("Frank");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BasicTest$FunCtx02}}
            {{bar.awesome frank}}\
            """).withInput(new FunCtx02(new FunCtx01(), "Frank")).rendersTo("Frank");
    }

    @HandlebarsTest
    @DisplayName("depthed functions with context argument")
    void depthedFunctionsWithContextArgument() {
        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BasicTest$FunCtx00}}
            {{#with frank}}{{../awesome .}}{{/with}}\
            """).withInput(new FunCtx00("Frank")).rendersTo("Frank");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BasicTest$FunCtx02}}
            {{#with bar}}
            {{awesome frank}}
            {{~/with}}\
            """).withInput(new FunCtx02(new FunCtx01(), "Frank")).rendersTo("");
    }

    public record FunCtx03() {
        public RenderSequence awesome(int data, Options options) {
            return options.fn(data);
        }
    }

    @HandlebarsTest
    @DisplayName("block functions with context argument")
    void blockFunctionsWithContextArgument() {
        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BasicTest$FunCtx03}}
            {{#awesome 1}}inner {{.}}{{/awesome}}\
            """).withInput(new FunCtx03()).rendersTo("inner 1");
    }

    public record FunCtx04(boolean value) {
        public RenderSequence awesome(int data, Options options) {
            return options.fn(data);
        }
    }

    @HandlebarsTest
    @DisplayName("depthed block functions with context argument")
    void depthedBlockFunctionsWithContextArgument() {
        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BasicTest$FunCtx04}}
            {{#with value}}{{#../awesome 1}}inner {{.}}{{/../awesome}}{{/with}}\
            """).withInput(new FunCtx04(true)).rendersTo("inner 1");
    }

    public record FunCtx05() {
        public RenderSequence awesome(Options options) {
            return options.fn(this);
        }
    }

    @HandlebarsTest
    @DisplayName("block functions without context argument")
    void blockFunctionsWithoutContextArgument() {
        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BasicTest$FunCtx05}}
            {{#awesome}}inner{{/awesome}}\
            """).withInput(new FunCtx05()).rendersTo("inner");
    }

    public record FunCtx06() {
        public FunCtx06 awesome() {
            return this;
        }
    }

    public record FunCtx07(FunCtx06 foo) {}

    @HandlebarsTest
    @DisplayName("pathed block functions without context argument")
    void pathedBlockFunctionsWithoutContextArgument() {
        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BasicTest$FunCtx07}}
            {{#foo.awesome}}inner{{/foo.awesome}}\
            """).withInput(new FunCtx07(new FunCtx06())).rendersTo("inner");
    }

    public record FunCtx08(boolean value) {
        public FunCtx08 awesome() {
            return this;
        }
    }

    @HandlebarsTest
    @DisplayName("depthed block functions without context argument")
    void depthedBlockFunctionsWithoutContextArgument() {
        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BasicTest$FunCtx08}}
            {{#with value}}{{#../awesome}}inner{{/../awesome}}{{/with}}\
            """).withInput(new FunCtx08(true)).rendersTo("inner");
    }

    @HandlebarsTest
    @DisplayName("paths with hyphens")
    void pathsWithHyphens() {
        expectTemplate("{{foo-bar}}").withInput(Map.of("foo-bar", "baz")).rendersTo("baz");

        expectTemplate("{{foo.foo-bar}}")
                .withInput(Map.of("foo", Map.of("foo-bar", "baz")))
                .rendersTo("baz");

        expectTemplate("{{foo/foo-bar}}")
                .withInput(Map.of("foo", Map.of("foo-bar", "baz")))
                .rendersTo("baz");
    }

    @HandlebarsTest
    @DisplayName("nested paths")
    void nestedPaths() {
        expectTemplate("Goodbye {{alan/expression}} world!")
                .withInput(Map.of("alan", Map.of("expression", "beautiful")))
                .rendersTo("Goodbye beautiful world!");
    }

    @HandlebarsTest
    @DisplayName("nested paths with empty string value")
    void nestedPathsWithEmptyString() {
        expectTemplate("Goodbye {{alan/expression}} world!")
                .withInput(Map.of("alan", Map.of("expression", "")))
                .rendersTo("Goodbye  world!");
    }

    @HandlebarsTest
    @DisplayName("literal paths")
    void literalPaths() {
        expectTemplate("Goodbye {{[@alan]/expression}} world!")
                .withInput(Map.of("@alan", Map.of("expression", "beautiful")))
                .rendersTo("Goodbye beautiful world!");

        expectTemplate("Goodbye {{[foo bar]/expression}} world!")
                .withInput(Map.of("foo bar", Map.of("expression", "beautiful")))
                .rendersTo("Goodbye beautiful world!");
    }

    @HandlebarsTest
    @DisplayName("literal references")
    void literalReferences() {
        expectTemplate("Goodbye {{[foo bar]}} world!")
                .withInput(Map.of("foo bar", "beautiful"))
                .rendersTo("Goodbye beautiful world!");

        expectTemplate("Goodbye {{\"foo bar\"}} world!")
                .withInput(Map.of("foo bar", "beautiful"))
                .rendersTo("Goodbye beautiful world!");

        expectTemplate("Goodbye {{'foo bar'}} world!")
                .withInput(Map.of("foo bar", "beautiful"))
                .rendersTo("Goodbye beautiful world!");

        expectTemplate("Goodbye {{\"foo'bar\"}} world!")
                .withInput(Map.of("foo'bar", "beautiful"))
                .rendersTo("Goodbye beautiful world!");

        expectTemplate("Goodbye {{'foo\"bar'}} world!")
                .withInput(Map.of("foo\"bar", "beautiful"))
                .rendersTo("Goodbye beautiful world!");
    }

    @HandlebarsTest
    @DisplayName("literal reference containing an opening bracket")
    void literalReferenceContainingBracket() {
        expectTemplate("Goodbye {{\"foo[bar\"}} world!")
                .withInput(Map.of("foo[bar", "beautiful"))
                .rendersTo("Goodbye beautiful world!");
    }

    @HandlebarsTest
    @DisplayName("that current context path ({{.}}) doesn't hit helpers")
    void thatCurrentContextPathDoesntHitHelpers() {
        expectTemplate("test: {{.}}")
                .withInput(null)
                .withHelper("helper", (options) -> "awseome")
                .rendersTo("test: ");
    }

    @HandlebarsTest
    @DisplayName("complex but empty paths")
    void complexButEmptyPaths() {
        expectTemplate("{{person/name}}")
                .withInput(Map.of("person", mapOf("name", null)))
                .rendersTo("");

        expectTemplate("{{person/name}}").withInput(Map.of("person", Map.of())).rendersTo("");
    }

    public record StaticHello(String text) {}

    public record StaticHellos(List<StaticHello> hellos) {}

    @HandlebarsTest
    @DisplayName("this keyword in paths")
    void thisKeywordInPaths() {
        expectTemplate("{{#goodbyes}}{{this}}{{/goodbyes}}")
                .withInput(Map.of("goodbyes", new String[] {"goodbye", "Goodbye", "GOODBYE"}))
                .rendersTo("goodbyeGoodbyeGOODBYE");

        expectTemplate("{{#hellos}}{{this/text}}{{/hellos}}")
                .withInput(Map.of(
                        "hellos", List.of(Map.of("text", "hello"), Map.of("text", "Hello"), Map.of("text", "HELLO"))))
                .rendersTo("helloHelloHELLO");

        // Static as dynamic :S
        expectTemplate("{{#hellos}}{{this/text}}{{/hellos}}")
                .withInput(new StaticHellos(
                        List.of(new StaticHello("hello"), new StaticHello("Hello"), new StaticHello("HELLO"))))
                .rendersTo("helloHelloHELLO");
        // Truly Static :)
        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BasicTest$StaticHellos}}
            {{#hellos}}{{this/text}}{{/hellos}}\
            """)
                .withInput(new StaticHellos(
                        List.of(new StaticHello("hello"), new StaticHello("Hello"), new StaticHello("HELLO"))))
                .rendersTo("helloHelloHELLO");
    }

    @HandlebarsTest
    @DisplayName("this keyword nested inside path")
    void thisKeywordNestedInsidePath() {
        assertThat(assertThrows(
                                TemplateException.class,
                                () -> expectTemplate("{{#hellos}}{{text/this/foo}}{{/hellos}}")
                                        .rendersTo(""))
                        .getMessage())
                .contains("Invalid path 'text/this/foo': The 'this' keyword is only allowed at the beginning/end"
                        + " of a path.");

        expectTemplate("{{[this]}}").withInput(Map.of("this", "bar")).rendersTo("bar");

        expectTemplate("{{text/[this]}}")
                .withInput(Map.of("text", Map.of("this", "bar")))
                .rendersTo("bar");
    }

    @HandlebarsTest
    @DisplayName("this keyword in helpers")
    void thisKeywordInHelpers() {
        expectTemplate("{{#goodbyes}}{{foo this}}{{/goodbyes}}")
                .withHelper("foo", (options) -> "bar " + options.argument(0))
                .withInput(Map.of("goodbyes", new String[] {"goodbye", "Goodbye", "GOODBYE"}))
                .rendersTo("bar goodbyebar Goodbyebar GOODBYE");

        expectTemplate("{{#hellos}}{{foo this.text}}{{/hellos}}")
                .withInput(new StaticHellos(
                        List.of(new StaticHello("hello"), new StaticHello("Hello"), new StaticHello("HELLO"))))
                .withHelper("foo", (options) -> "bar " + options.argument(0))
                .rendersTo("bar hellobar Hellobar HELLO");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BasicTest$StaticHellos}}
            {{#hellos}}{{foo this.text}}{{/hellos}}\
            """)
                .withInput(new StaticHellos(
                        List.of(new StaticHello("hello"), new StaticHello("Hello"), new StaticHello("HELLO"))))
                .withHelper("foo", (options) -> "bar " + options.argument(0))
                .rendersTo("bar hellobar Hellobar HELLO");
    }

    public record FunCtxInt09() {
        public int foo(int value) {
            return value;
        }

        public int getThis() {
            return 98;
        }
    }

    public record FunCtxString09() {
        public String foo(String value) {
            return value;
        }

        public String getThis() {
            return "bar";
        }
    }

    public record FunCtx10b() {
        public String getThis() {
            return "bar";
        }
    }

    public record FunCtx10(FunCtx10b text) {
        public String foo(String value) {
            return value;
        }
    }

    @HandlebarsTest
    @DisplayName("this keyword nested inside helpers param")
    void thisKeywordNestedInsideHelpersParam() {
        assertThrows(
                TemplateException.class,
                () -> expectTemplate("\n{{#hellos}}\n{{foo text/this/foo}}\n{{/hellos}}")
                        .rendersTo(""));
    }

    @HandlebarsTest
    @DisplayName("this keyword in model function arguments")
    void thisKeywordInModelFunctionArguments() {
        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BasicTest$FunCtxString09}}
            {{foo [this]}}\
            """).withInput(new FunCtxString09()).rendersTo("bar");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BasicTest$FunCtxInt09}}
            {{foo [this]}}\
            """).withInput(new FunCtxInt09()).rendersTo("98");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BasicTest$FunCtx10}}
            {{foo text/[this]}}\
            """).withInput(new FunCtx10(new FunCtx10b())).rendersTo("bar");
    }

    @HandlebarsTest
    @DisplayName("pass string literals")
    void passStringLiterals() {
        expectTemplate("{{\"foo\"}}").rendersTo("");

        expectTemplate("{{\"foo\"}}").withInput(Map.of("foo", "bar")).rendersTo("bar");

        expectTemplate("{{#\"foo\"}}{{.}}{{/\"foo\"}}")
                .withInput(Map.of("foo", List.of("bar", "baz")))
                .rendersTo("barbaz");
    }

    @HandlebarsTest
    @DisplayName("pass number literals")
    void passNumberLiterals() {
        expectTemplate("{{12}}").rendersTo("");
        expectTemplate("{{12}}").withInput(Map.of("12", "bar")).rendersTo("bar");
    }

    @HandlebarsTest
    @DisplayName("pass decimal number literals")
    void passDecimalNumberLiterals() {
        expectTemplate("{{12.34}}").rendersTo("");
        expectTemplate("{{12.34}}").withInput(Map.of("12.34", "bar")).rendersTo("bar");
    }

    @HandlebarsTest
    @DisplayName("pass boolean literals")
    void passBooleanLiterals() {
        expectTemplate("{{true}}").rendersTo("");
        expectTemplate("{{true}}").withInput(Map.of("", "foo")).rendersTo("");
        expectTemplate("{{false}}").withInput(Map.of("false", "foo")).rendersTo("foo");
    }

    public static class FunCtx11 {
        public String getFalse() {
            return "bar";
        }
    }

    @HandlebarsTest
    @DisplayName("should handle literals in subexpression")
    void shouldHandleLiteralsInSubexpression() {
        expectTemplate("{{foo (false)}}")
                .withHelper("foo", (options) -> options.argument(0))
                .withInput(Map.of("false", "bar"))
                .rendersTo("bar");

        expectTemplate("{{foo (false)}}")
                .withHelper("foo", (options) -> options.argument(0))
                .withInput(new FunCtx11())
                .rendersTo("bar");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BasicTest$FunCtx11}}
            {{foo (false)}}\
            """)
                .withHelper("foo", (options) -> options.argument(0))
                .withInput(new FunCtx11())
                .rendersTo("bar");
    }
}
