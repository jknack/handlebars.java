/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.Handlebars.Utils.mapOf;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.test.HandlebarsTest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.DisplayName;

public class EdgeCaseTest {
    // --- 1. PRECEDENCE & SHADOWING ---

    public record Goodbye(String cruel, String world) {}

    public record CruelGoodbye(String world) {
        public String cruel(String world) {
            return "static cruel " + world.toUpperCase();
        }
    }

    public static class Helper00 {
        public static List<String> values() {
            return List.of("a", "b", "c");
        }
    }

    public record Bean00(List<Integer> values) {}

    @HandlebarsTest
    void renderDataIsMergedOverGlobals() {
        expectTemplate("{{@user}}|{{@tenant}}|{{@root.name}}")
                .withData("user", "global")
                .withData("tenant", "acme")
                .withRenderData(mapOf("user", "request"))
                .withInput(mapOf("name", "Ana"))
                .rendersTo("request|acme|Ana");
    }

    @HandlebarsTest
    public void shouldNotCallHelperWhenAnArgumentMatchesAHelperName() {
        expectTemplate("{{#each values}}{{this}}, {{/each}}")
                .withHelpers(Helper00.class)
                .withInput(new Bean00(List.of(1, 2, 3)))
                .rendersTo("1, 2, 3, ");

        expectTemplate("{{#each (values)}}{{this}}, {{/each}}")
                .withHelpers(Helper00.class)
                .withInput(new Bean00(List.of(1, 2, 3)))
                .rendersTo("a, b, c, ");
    }

    @HandlebarsTest
    public void shouldResolveSubExpressionToPropertyOrHelper() {
        var echo = Map.<String, Helper>of("echo", options -> options.arguments[0]);

        expectTemplate("{{echo degrees}}")
                .withHelpers(echo)
                .withInput(Map.of("degrees", 1))
                .rendersTo("1");

        expectTemplate("{{echo (degrees)}}")
                .withHelpers(echo)
                .withInput(Map.of("degrees", 1))
                .rendersTo("1");

        // handlebars.js throws for "subexpressions can't just be property lookups" because a JS property is data and
        // a function is callable. In Java a Map value or accessor is already the "function on the context", so a
        // property that exists resolves.
        expectTemplate("{{echo (bar)}}!")
                .withHelpers(Map.of("echo", options -> options.argument(0).toString() + options.argument(0)))
                .withInput(Map.of("bar", "LOL"))
                .rendersTo("LOLLOL!");

        // A property that exists but is null is a valid (empty) result, not a missing helper.
        expectTemplate("[{{echo (bar)}}]")
                .withHelpers(echo)
                .withInput(mapOf("bar", null))
                .rendersTo("[]");

        expectTemplate("{{echo (degrees)}}")
                .withHelpers(Map.of("echo", options -> options.arguments[0], "degrees", options -> 2))
                .withInput(Map.of())
                .rendersTo("2");

        var missing = assertThrows(
                TemplateException.class,
                () -> expectTemplate("{{echo (degrees)}}")
                        .withHelpers(echo)
                        .withInput(Map.of())
                        .rendersTo(""));
        assertThat(missing.getMessage())
                .isEqualTo(
                        "shouldResolveSubExpressionToPropertyOrHelper.hbs:[1,1] {{echo (degrees)}}: Missing helper: \"degrees\"");
    }

    @HandlebarsTest
    public void helperWith$ShouldWork() {
        String NOW = "2026-11-29 08:00:00";
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

        var helpers = Map.<String, Helper>of("$now", (options) -> NOW, "$timeBetween", (options) -> {
            return Math.abs(ChronoUnit.DAYS.between(
                    LocalDateTime.parse(options.arguments[0].toString(), formatter),
                    LocalDateTime.parse(options.arguments[1].toString(), formatter)));
        });

        expectTemplate("a {{$now}} b").withHelpers(helpers).rendersTo("a " + NOW + " b");

        expectTemplate("{{#with 'x' as |d|~}} {{d}} {{$now}} {{/with}}")
                .withHelpers(helpers)
                .rendersTo("x " + NOW + " ");

        expectTemplate("{{#with ($timeBetween ($now) \"2024-03-05 08:00:00\") as |days|~}}There are {{days}}"
                        + " between {{$now}} and 2024-03-05.{{/with}}")
                .withHelpers(helpers)
                .rendersTo("There are 999 between 2026-11-29 08:00:00 and 2024-03-05.");

        expectTemplate("{{#with ($timeBetween ($now) \"2024-03-05 08:00:00\") as |days|~}}There are {{days}}"
                        + " between {{$now what}} and 2024-03-05.{{/with}}")
                .withHelpers(helpers)
                .rendersTo("There are 999 between 2026-11-29 08:00:00 and 2024-03-05.");
    }

    @HandlebarsTest
    public void rawHelperWorks() {
        expectTemplate("{{{{raw}}}}{{ ... }}{{{{/raw}}}}")
                .withHelper("raw", Options::fn)
                .rendersTo("{{ ... }}");
    }

    @HandlebarsTest
    public void differentHelperMissing() {
        expectTemplate("{{missing something}}")
                .withHelper("helperMissing", options -> options.arguments.length)
                .rendersTo("1");

        expectTemplate("{{missing}}")
                .withHelper("helperMissing", options -> options.arguments.length)
                .rendersTo("0");
    }

    @HandlebarsTest
    public void incorrectScopeOnLast() {
        expectTemplate("<ul>\n" + " {{#each data as |value key|}}\n"
                        + "    {{#each @value}}{{{fieldName}}} {{#unless @last}}&& {{/unless}}{{/each}}\n"
                        + "    <br/>\n"
                        + " {{/each}}\n"
                        + "</ul>")
                .withInput(mapOf(
                        "data",
                        mapOf(
                                "identity1",
                                List.of(
                                        Map.of("fieldType", "ID", "fieldName", "id1"),
                                        mapOf("fieldType", "Passport", "fieldName", "passport1")),
                                "identity2",
                                List.of(
                                        mapOf("fieldType", "ID", "fieldName", "id2"),
                                        mapOf("fieldType", "Passport", "fieldName", "passport2")))))
                .rendersTo("<ul>\n" + "    id1 && passport1 \n"
                        + "    <br/>\n"
                        + "    id2 && passport2 \n"
                        + "    <br/>\n"
                        + "</ul>");
    }

    @HandlebarsTest
    public void shouldResolveThis() {
        expectTemplate("{{#each items as |item i|}}{{this.i}}: {{this.j}}\n{{/each}}")
                .withInput(mapOf("items", List.of(mapOf("i", "a", "j", "b"), mapOf("i", 1, "j", 2))))
                .rendersTo("a: b\n1: 2\n");
    }

    @HandlebarsTest
    public void shouldAcceptNullContext() {
        expectTemplate("{{> partial null b=map.b}}\n{{> partial null c=map.c}}")
                .withInput(mapOf("map", mapOf("b", "bData", "c", "cData"), "a", "aData"))
                .withPartial("partial", """
                        {{#with a}}
                          a: {{.}}
                        {{/with}}

                        {{#with b}}
                          b: {{.}}
                        {{/with}}

                        {{#with c}}
                          c: {{.}}
                        {{/with}}
                        """)
                .rendersTo("""

                          b: bData



                          c: cData
                        """);
    }

    @HandlebarsTest
    public void shouldRenderPartialBlockInsideInlinePartial() {
        expectTemplate("{{#*inline \"hello\"}}Hello{{/inline}}"
                        + "{{#*inline \"render\"}}{{> @partial-block}}{{/inline}}"
                        + "{{#> render}}"
                        + "{{#*inline \"inlineTemplate\"}}{{#> hello}}{{/hello}}{{/inline}}"
                        + "{{> inlineTemplate}}"
                        + "{{/render}}")
                .rendersTo("Hello");
    }

    @HandlebarsTest
    public void shouldNotThrowSyntaxError() {
        expectTemplate("${var1}$. ${var2}$")
                .withDelimiters("${", "}$")
                .withInput(Map.of("var1", "a", "var2", "b"))
                .rendersTo("a. b");
    }

    @HandlebarsTest
    public void shouldEscapeSingleCurlyBraces() {
        expectTemplate("\\{text}").withDelimiters("{", "}").rendersTo("{text}");

        expectTemplate("{text}")
                .withDelimiters("{", "}")
                .withInput(Map.of("text", "ab"))
                .rendersTo("ab");

        expectTemplate("\\<text>").withDelimiters("<", ">").rendersTo("<text>");

        expectTemplate("\\<<text>>").withDelimiters("<<", ">>").rendersTo("<<text>>");
    }

    @HandlebarsTest
    public void unlessPassesContextAndHashArgumentsToHelper() {
        expectTemplate("{{#myHelper foo}} aa {{else if bar}} bb {{else if bat}} cc {{else}} dd {{/myHelper}}")
                .withHelper("myHelper", Options::inverse)
                .withInput(Map.of("bar", "a"))
                .rendersTo(" bb ");
        expectTemplate("{{#myHelper foo}} aa {{else if bar}} bb {{else if bat}} cc {{else}} dd {{/myHelper}}")
                .withHelper("myHelper", options -> options.inverse(null))
                .withInput(Map.of("bar", "a"))
                .rendersTo(" dd ");
        expectTemplate("{{^myHelper foo scope=\"deps\"}}{{/myHelper}}")
                .withInput(Map.of("foo", "bar"))
                .withHelper(
                        "myHelper", options -> "context=" + options.arguments[0] + ",scope=" + options.hash("scope"))
                .rendersTo("context=bar,scope=deps");

        expectTemplate("{{^myHelper foo bar}}{{/myHelper}}")
                .withInput(Map.of("foo", "a", "bar", "b"))
                .withHelper("myHelper", options -> List.of(options.arguments).toString())
                .rendersTo("[a, b]");

        expectTemplate("{{^myHelper foo bar}}no match{{/myHelper}}")
                .withInput(Map.of("foo", "a", "bar", "b"))
                .withHelper(
                        "myHelper",
                        options -> Objects.equals(options.arguments[0], options.arguments[1])
                                ? options.fn()
                                : options.inverse())
                .rendersTo("no match");

        expectTemplate("{{^myHelper foo bar}}no match{{else}}match{{/myHelper}}")
                .withInput(Map.of("foo", "a", "bar", "a"))
                .withHelper(
                        "myHelper",
                        options -> Objects.equals(options.arguments[0], options.arguments[1])
                                ? options.fn()
                                : options.inverse())
                .rendersTo("match");

        expectTemplate("{{^myHelper}}...{{/myHelper}}")
                .withHelper("myHelper", Options::fn)
                .rendersTo("");

        expectTemplate("{{^myHelper}}...{{/myHelper}}")
                .withHelper("myHelper", Options::inverse)
                .rendersTo("...");

        expectTemplate("{{^myHelper}}then{{else}}{{/myHelper}}").rendersTo("then");

        expectTemplate("{{^myHelper}}then{{else}}{{/myHelper}}")
                .withInput(Map.of("myHelper", true))
                .rendersTo("");

        expectTemplate("{{^myHelper}}then{{else}}{{/myHelper}}")
                .withInput(Map.of("myHelper", false))
                .rendersTo("then");

        expectTemplate("{{^myHelper}}then{{else}}{{/myHelper}}")
                .withInput(Map.entry("myHelper", true))
                .rendersTo("then");

        expectTemplate("{{^myHelper}}then{{/myHelper}}").rendersTo("then");
    }

    @HandlebarsTest
    void varNamedOnSameScope() {
        expectTemplate("{{foo}} .. {{foo}}").withInput(Map.of("foo", "bar")).rendersTo("bar .. bar");

        expectTemplate("{{foo}} .. {{#bar}}{{foo}}{{/bar}}")
                .withPrintCode(true)
                .withInput(Map.of("foo", "bar", "bar", mapOf("foo", "bar-foo")))
                .rendersTo("bar .. bar-foo");
    }

    @HandlebarsTest
    void listLength() {
        expectTemplate("""
                {{@model java.util.List<java.lang.String>}}
                {{this.size}}\
                """).withInput(List.of("a", "b", "c")).rendersTo("3");

        // alias for size
        expectTemplate("""
                {{@model java.util.List<java.lang.String>}}
                {{this.length}}\
                """).withInput(List.of("a", "b", "c")).rendersTo("3");

        // alias for size on strict mode
        expectTemplate("""
                {{@model java.util.List<java.lang.String>}}
                {{this.length}}\
                """)
                .withOption(CompilerOption.STRICT)
                .withInput(List.of("a", "b", "c"))
                .rendersTo("3");
    }

    @HandlebarsTest
    void ifIncludeZero() {
        expectTemplate("{{#if 0 includeZero=true}}" + "<h1>Does render</h1>" + "{{/if}}")
                .rendersTo("<h1>Does render</h1>");

        expectTemplate("{{#if 0}}" + "<h1>Does render</h1>" + "{{/if}}").rendersTo("");
    }

    @HandlebarsTest
    public void dataBubbleUp() {
        expectTemplate("""
                {{#each users}}
                  {{#with profile}}
                    User number: {{@index}}
                  {{/with}}
                {{/each}}
                """)
                .withInput(Map.of(
                        "users",
                        List.of(Map.of("profile", Map.of("name", "A")), Map.of("profile", Map.of("name", "B")))))
                .rendersTo("    User number: 0\n    User number: 1\n");
    }

    @HandlebarsTest
    @DisplayName("block helper missing precedence: kill everything")
    public void blockHelperMissingPrecedence() {
        expectTemplate("{{#books}}{{@index}}. {{title}} {{/books}}")
                .withInput(mapOf(
                        "books",
                        List.of(mapOf("title", "The origin of species"), mapOf("title", "Lazarillo de Tormes"))))
                .rendersTo("0. The origin of species 1. Lazarillo de Tormes ");

        // All sections are dead!!
        expectTemplate("{{#books}}{{@index}}. {{title}} {{/books}}")
                .withInput(mapOf(
                        "books",
                        List.of(mapOf("title", "The origin of species"), mapOf("title", "Lazarillo de Tormes"))))
                .withHelper("blockHelperMissing", options -> {
                    return "STOP";
                })
                .rendersTo("STOP");

        // Kind of redo default behavior using blockHelperMissing
        expectTemplate("{{#books}}{{@index}}. {{title}} {{/books}}")
                .withInput(mapOf(
                        "books",
                        List.of(mapOf("title", "The origin of species"), mapOf("title", "Lazarillo de Tormes"))))
                .withHelper("blockHelperMissing", options -> {
                    var resolvedValue = options.arguments.length == 0 ? options.context : options.arguments[0];

                    if (resolvedValue instanceof Iterable<?> iterable) {
                        var sb = new StringBuilder();
                        int index = 0;
                        for (Object item : iterable) {
                            // Push index into the block scope to support {{@index}}
                            var blockScope = new BlockScope(Map.of("index", index++));
                            sb.append(options.fn(item, blockScope));
                        }
                        return sb.toString();
                    }

                    // Fallback for truthy objects
                    return Handlebars.Utils.isTruthy(resolvedValue)
                            ? options.fn(resolvedValue)
                            : options.inverse(options.context);
                })
                .rendersTo("0. The origin of species 1. Lazarillo de Tormes ");

        // Each Is not affected
        expectTemplate("{{#each books}}{{@index}}. {{title}} {{/each}}")
                .withInput(mapOf(
                        "books",
                        List.of(mapOf("title", "The origin of species"), mapOf("title", "Lazarillo de Tormes"))))
                .withHelper("blockHelperMissing", options -> {
                    return "STOP";
                })
                .rendersTo("0. The origin of species 1. Lazarillo de Tormes ");
    }

    public static class StaticHelper2 {
        public static CharSequence cruel() throws Exception {
            return "static cruel";
        }

        public static CharSequence world() throws Exception {
            return "static world";
        }
    }

    @HandlebarsTest(HandlebarsTest.Engine.BUILD_TIME)
    @DisplayName("helper precedence: no helper, we use static property")
    public void mustBindToStaticPropertyBuildtimeOnly() {
        // runtime helpers are ignored.
        expectTemplate("""
                {{@model dev.handlebarsjava.EdgeCaseTest$Goodbye}}
                {{cruel}} {{world}}\
                """)
                .withOption(CompilerOption.KNOWN_HELPERS_ONLY)
                .withHelper("cruel", (options) -> "cruel-helper")
                .withHelper("world", (options) -> "world-helper")
                .withInput(new Goodbye("cruel", "world"))
                .rendersTo("cruel world");

        // static helpers are NOT ignored when KNOWN_HELPERS_ONLY is ON.
        expectTemplate("""
                {{@model dev.handlebarsjava.EdgeCaseTest$Goodbye}}
                {{cruel}} {{world}}\
                """)
                .withOption(CompilerOption.KNOWN_HELPERS_ONLY)
                .withHelpers(StaticHelper2.class)
                .withInput(new Goodbye("cruel", "world"))
                .rendersTo("static cruel static world");
    }

    @HandlebarsTest
    @DisplayName("helper precedence: no helper, we use static property")
    public void mustBindToStaticProperty() {
        expectTemplate("""
                {{@model dev.handlebarsjava.EdgeCaseTest$Goodbye}}
                {{cruel}} {{world}}\
                """)
                .withHelper("cruel", (options) -> "cruel-helper")
                .withHelper("world", (options) -> "world-helper")
                .withInput(new Goodbye("cruel", "world"))
                .rendersTo("cruel-helper world-helper");

        var error = assertThrows(
                TemplateException.class,
                () -> expectTemplate("""
                        {{@model dev.handlebarsjava.EdgeCaseTest$Goodbye}}
                        {{cruel world}}\
                        """)
                        .withInput(new Goodbye("cruel", "world"))
                        .rendersTo("cruel world"));
        assertInstanceOf(UnsupportedOperationException.class, error.getCause());
    }

    @HandlebarsTest(HandlebarsTest.Engine.BUILD_TIME)
    @DisplayName("helper precedence: runtime helper override static property")
    public void runtimeHelperMustOverrideStaticPropertyBuildtimeOnly() {
        // You specified knownHelpersOnly, but used the unknown helper cruel - 1:0
        assertThrows(
                TemplateException.class,
                () -> expectTemplate("""
                        {{@model dev.handlebarsjava.EdgeCaseTest$Goodbye}}
                        {{cruel world}}\
                        """)
                        .withOption(CompilerOption.KNOWN_HELPERS_ONLY)
                        .withInput(new Goodbye("fail", "world"))
                        .rendersTo("cruel WORLD"));
    }

    @HandlebarsTest
    @DisplayName("helper precedence: runtime helper override static property")
    public void runtimeHelperMustOverrideStaticProperty() {
        expectTemplate("""
                {{@model dev.handlebarsjava.EdgeCaseTest$CruelGoodbye}}
                {{cruel world}}\
                """)
                .withHelper(
                        "cruel",
                        (options) -> "cruel " + options.argument(0).toString().toUpperCase())
                .withInput(new CruelGoodbye("world"))
                .rendersTo("static cruel WORLD");

        expectTemplate("""
                {{@model dev.handlebarsjava.EdgeCaseTest$Goodbye}}
                {{cruel world}}\
                """)
                .withHelper(
                        "cruel",
                        (options) -> "cruel " + options.argument(0).toString().toUpperCase())
                .withInput(new Goodbye("fail", "world"))
                .rendersTo("cruel WORLD");

        expectTemplate("{{cruel world}}")
                .withHelper(
                        "cruel",
                        (options) -> "cruel " + options.argument(0).toString().toUpperCase())
                .withInput(mapOf("cruel", "fail", "world", "world"))
                .rendersTo("cruel WORLD");
    }

    @Helper.Provider
    public static class StaticHelper {
        public static CharSequence cruel(Options options) throws Exception {
            return "cruel " + options.argument(0).toString().toUpperCase();
        }
    }

    @HandlebarsTest
    @DisplayName("helper precedence: static/well-known helper override static property")
    public void wellKnownHelperMustOverrideStaticProperty() {
        expectTemplate("""
                {{@model dev.handlebarsjava.EdgeCaseTest$Goodbye}}
                {{cruel world}}\
                """)
                .withHelpers(StaticHelper.class)
                .withInput(new Goodbye("fail", "world"))
                .rendersTo("cruel WORLD");

        expectTemplate("{{cruel world}}")
                .withHelpers(StaticHelper.class)
                .withInput(mapOf("cruel", "fail", "world", "world"))
                .rendersTo("cruel WORLD");
    }

    @HandlebarsTest
    public void withWithSubexpression() {
        var formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        expectTemplate("""
                {{#with ($timeBetween ($now) "2026-06-01 08:00:00") as |days|~}}
                  There are {{days}} between {{ $now }} and 2026-06-01.
                {{~/with}}\
                """)
                .withHelper("$timeBetween", (options) -> {
                    var left = formatter.parse(options.argument(0).toString(), LocalDateTime::from);
                    var right = formatter.parse(options.argument(1), LocalDateTime::from);
                    return ChronoUnit.DAYS.between(right, left);
                })
                .withHelper("$now", (options) -> {
                    return "2026-06-11 08:00:00";
                })
                .rendersTo("There are 10 between 2026-06-11 08:00:00 and 2026-06-01.");
    }

    @HandlebarsTest
    public void shouldCompileOK() {
        expectTemplate("{{value}}}").rendersTo("}");

        // must be a block definition from mustache
        expectTemplate("{{$value}}{{/value}}").preparesSuccessfully();

        expectTemplate("{{ $value}}").preparesSuccessfully();
    }

    @HandlebarsTest
    public void helperTakesPrecedenceOverProperty() {
        // TRICKY: The context has a property "foo", but helpers always win in a direct call.
        expectTemplate("{{foo}}")
                .withHelper("foo", (options) -> "helper_value")
                .withInput(Map.of("foo", "property_value"))
                .rendersTo("helper_value");
    }

    @HandlebarsTest
    public void localPathBypassesHelperPrecedence() {
        // TRICKY: Adding `./` or `this.` forces the engine to bypass the helper registry
        // and strictly evaluate the context property.
        expectTemplate("{{./foo}} - {{this.foo}}")
                .withHelper("foo", (options) -> "helper_value")
                .withInput(Map.of("foo", "property_value"))
                .rendersTo("property_value - property_value");
    }

    // --- 2. THE CONTEXT WALK (From our previous analysis) ---

    @HandlebarsTest
    public void withBlockContextShadowing() {
        // The inner "foo" finds the nested map's "foo".
        expectTemplate("{{#with foo}}{{foo}}{{/with}}")
                .withInput(Map.of("foo", Map.of("foo", "inner_value")))
                .rendersTo("inner_value");
    }

    @HandlebarsTest
    @DisplayName("with block dynamic fallback walk: mustache check, handlebarsjs print an empty string")
    public void withBlockDynamicFallbackWalk() {
        // TRICKY: "foo" is a string ("outer"). Inside the block, the context is "outer".
        // "outer" has no property "foo". The engine MUST walk up to depth 1 and resolve it again.
        expectTemplate("{{#with foo}}{{foo}}{{/with}}")
                .withInput(Map.of("foo", "outer_value"))
                .rendersTo("");

        expectTemplate("{{#with foo}}{{foo}}{{/with}}")
                .withInput(Map.of("foo", "outer_value"))
                .withOption(CompilerOption.COMPAT)
                .rendersTo("outer_value");
    }

    // --- 3. LITERALS VS. PATHS VS. SUB-EXPRESSIONS ---

    @HandlebarsTest
    public void stringLiteralVsPathInSubExpression() {
        // TRICKY: nested quotes vs unquoted strings in sub-expressions.
        expectTemplate("{{foo 'bar'}} | {{foo bar}}")
                .withHelper("foo", (options) -> "val:" + options.argument(0))
                .withInput(Map.of("bar", "resolved_bar"))
                .rendersTo("val:bar | val:resolved_bar");
    }

    // --- 4. ADVANCED LOOKUPS & BLOCK PARAMS ---

    @HandlebarsTest
    public void blockParamShadowingParentContext() {
        // TRICKY: The block parameter `|item|` should completely shadow the parent property `item`.
        expectTemplate("{{#each array as |item|}}{{item}}{{/each}}")
                .withInput(Map.of("item", "parent_value", "array", List.of("A", "B", "C")))
                .rendersTo("ABC");
    }

    @HandlebarsTest
    public void lookupHelperWithSubExpressionKey() {
        // TRICKY: Resolving an array/map dynamically using another property as the key index.
        expectTemplate("{{lookup target key}}")
                .withInput(Map.of("target", Map.of("dynamic_key", "success!"), "key", "dynamic_key"))
                .rendersTo("success!");
    }

    // --- 5. THE MISSING HELPER FALLBACKS ---

    @HandlebarsTest
    public void standardHelperMissingTrigger() {
        // TRICKY: Bypassing normal property resolution to hit the global helperMissing catch-all.
        expectTemplate("{{unknown_call 123}}")
                .withHelper("helperMissing", (options) -> options.name + " called with " + options.argument(0))
                .rendersTo("unknown_call called with 123");
    }

    @HandlebarsTest
    public void blockHelperMissingImplicitEach() {
        // TRICKY: If a block helper is undefined, but the target is an iterable,
        // Handlebars implicitly treats it like an {{#each}}.
        expectTemplate("{{#unknown_block}}{{this}}{{/unknown_block}}")
                .withInput(Map.of("unknown_block", List.of(1, 2, 3)))
                .rendersTo("123");
    }

    @HandlebarsTest
    public void partialHashedAreAccessibleDownstream() {
        expectTemplate("{{> testParamPage param=\"hello\"}}")
                .withPartial("testParamPage", "{{> parameters}}")
                .withPartial("parameters", "{{param}}")
                .rendersTo("hello");

        expectTemplate("{{> testParamPage param=\"hello\"}}")
                .withPartial("testParamPage", "{{param}}\n{{> parameters param=\"goodbye\"}}")
                .withPartial("parameters", "{{param}}")
                .rendersTo("hello\ngoodbye");
    }

    @HandlebarsTest
    public void shouldResolveIdentifiersThatStartWithDigits() {
        expectTemplate("<p>{{24HrServicePh}}</p>")
                .withInput(Map.of("24HrServicePh", "1-800-000-0000"))
                .rendersTo("<p>1-800-000-0000</p>");
    }

    @HandlebarsTest
    public void shouldResolveDigitLeadingIdentifiersInBlocks() {
        expectTemplate("{{#if 24Hr}}yes{{/if}}").withInput(Map.of("24Hr", true)).rendersTo("yes");
    }

    @HandlebarsTest
    @DisplayName("comment keeps the closing brace that follows it")
    public void commentBeforeClosingBrace() {
        expectTemplate("a { {{! comment }}}").rendersTo("a { }");
        expectTemplate("a { {{!comment}}}}").rendersTo("a { }}");
        expectTemplate("a { {{!-- comment --}}}").rendersTo("a { }");
        expectTemplate("a { {{! comment ~}}}").rendersTo("a { }");
        expectTemplate("a { {{! comment ~}} }").rendersTo("a { }");
        expectTemplate("{{=<< >>=}}<<! comment >>>").rendersTo(">");
    }

    @HandlebarsTest
    public void asIsOnlyAKeywordBeforeBlockParams() {
        var input = mapOf("as", "link", "o", mapOf("as", "nested"), "items", List.of("x", "y"));
        expectTemplate("{{as}}|{{{as}}}|{{o.as}}|{{#if as}}yes{{/if}}|{{#with o}}{{as}} {{../as}}{{/with}}")
                .withInput(input)
                .rendersTo("link|link|nested|yes|nested link");
        expectTemplate("{{tag as=\"a\"}}|{{tag as=as}}|{{tag as}} |")
                .withInput(input)
                .withHelper("tag", options -> options.hash("as", "param " + options.argument(0)))
                .rendersTo("a|link|param link |");
        expectTemplate("{{> button as=\"a\"}}|{{> button}}|{{#> button as=o.as}}{{/button}}")
                .withPartial("button", "<{{as}}>")
                .withInput(input)
                .rendersTo("<a>|<link>|<nested>");
        expectTemplate("{{#each items as |item i|}}{{i}}{{item}}{{/each}}|{{#with as as\n|x|}}{{x}}{{/with}}")
                .withInput(input)
                .rendersTo("0x1y|link");
        expectTemplate("{{#as}}{{this}}{{/as}}|{{#with as as|x|}}{{x}}{{/with}}")
                .withInput(input)
                .rendersTo("link|link");
    }

    @HandlebarsTest
    public void asWithoutPipesIsNotABlockParam() {
        var error = assertThrows(
                TemplateException.class,
                () -> expectTemplate("{{#each items as item}}{{item}}{{/each}}").preparesSuccessfully());
        assertThat(error.getMessage()).contains("'#each' requires exactly one argument");
    }
}
