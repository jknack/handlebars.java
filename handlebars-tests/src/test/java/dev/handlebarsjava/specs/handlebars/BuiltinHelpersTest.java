/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.specs.handlebars;

import static dev.handlebarsjava.Handlebars.Utils.mapOf;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.assertj.core.api.Assertions.assertThat;

import dev.handlebarsjava.Helper;
import dev.handlebarsjava.Options;
import dev.handlebarsjava.RenderSequence;
import dev.handlebarsjava.test.HandlebarsTest;
import java.util.*;
import java.util.function.Predicate;
import org.junit.jupiter.api.DisplayName;

/** https://github.com/handlebars-lang/handlebars.js/blob/master/spec/builtins.js */
@DisplayName("builtins")
public class BuiltinHelpersTest {

    @HandlebarsTest
    @DisplayName("if")
    void ifHelper() {
        expectTemplate("{{#if goodbye}}GOODBYE {{/if}}cruel {{world}}!")
                .withInput(mapOf("goodbye", true, "world", "world"))
                .rendersTo("GOODBYE cruel world!");

        expectTemplate("{{#if goodbye}}GOODBYE {{/if}}cruel {{world}}!")
                .withInput(mapOf("goodbye", "dummy", "world", "world"))
                .rendersTo("GOODBYE cruel world!");

        expectTemplate("{{#if goodbye}}GOODBYE {{/if}}cruel {{world}}!")
                .withInput(mapOf("goodbye", false, "world", "world"))
                .rendersTo("cruel world!");

        expectTemplate("{{#if goodbye}}GOODBYE {{/if}}cruel {{world}}!")
                .withInput(mapOf("world", "world"))
                .rendersTo("cruel world!");

        expectTemplate("{{#if goodbye}}GOODBYE {{/if}}cruel {{world}}!")
                .withInput(mapOf("goodbye", new String[0], "world", "world"))
                .rendersTo("cruel world!");

        expectTemplate("{{#if goodbye}}GOODBYE {{/if}}cruel {{world}}!")
                .withInput(mapOf("goodbye", 0, "world", "world"))
                .rendersTo("cruel world!");
    }

    public record If00(boolean goodbye, String world) {}

    public record If01(String world) {
        public String goodbye() {
            return world();
        }
    }

    public record If02(String world) {
        public String goodbye() {
            return null;
        }
    }

    @HandlebarsTest
    @DisplayName("if with function argument")
    void ifwithfunctionargument() {
        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BuiltinHelpersTest$If00}}
            {{#if goodbye}}GOODBYE {{/if}}cruel {{world}}!\
            """).withInput(new If00(true, "world")).rendersTo("GOODBYE cruel world!");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BuiltinHelpersTest$If01}}
            {{#if goodbye}}GOODBYE {{/if}}cruel {{world}}!\
            """).withInput(new If01("world")).rendersTo("GOODBYE cruel world!");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BuiltinHelpersTest$If00}}
            {{#if goodbye}}GOODBYE {{/if}}cruel {{world}}!\
            """).withInput(new If00(false, "world")).rendersTo("cruel world!");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BuiltinHelpersTest$If02}}
            {{#if goodbye}}GOODBYE {{/if}}cruel {{world}}!\
            """).withInput(new If02("world")).rendersTo("cruel world!");
    }

    public record If03(boolean goodbye) {}

    public record If04(String world, If03 foo) {}

    @HandlebarsTest
    @DisplayName("should not change the depth list")
    void shouldnotchangethedepthlist() {
        expectTemplate("{{#with foo}}{{#if goodbye}}GOODBYE cruel {{../world}}!{{/if}}{{/with}}")
                .withInput(mapOf("foo", mapOf("goodbye", true), "world", "world"))
                .rendersTo("GOODBYE cruel world!");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BuiltinHelpersTest$If04}}
            {{#with foo}}{{#if goodbye}}GOODBYE cruel {{../world}}!{{/if}}{{/with}}\
            """).withInput(new If04("world", new If03(true))).rendersTo("GOODBYE cruel world!");
    }

    @HandlebarsTest
    @DisplayName("with")
    void withHelper() {
        expectTemplate("{{#with person}}{{first}} {{last}}{{/with}}")
                .withInput(mapOf("person", mapOf("first", "Alan", "last", "Johnson")))
                .rendersTo("Alan Johnson");
    }

    @HandlebarsTest
    @DisplayName("with with else")
    void withWithElse() {
        expectTemplate("{{#with person}}Person is present{{else}}Person is not present{{/with}}")
                .rendersTo("Person is not present");
    }

    @HandlebarsTest
    @DisplayName("with without a main block")
    void withWithoutMainBlock() {
        var hash = mapOf("person", mapOf("first", "Alan"));

        expectTemplate("[{{#with person}}{{/with}}]").withInput(hash).rendersTo("[]");

        expectTemplate("[{{#with person as |foo|}}{{/with}}]").withInput(hash).rendersTo("[]");

        expectTemplate("[{{#with person}}{{! nothing yet }}{{/with}}]")
                .withInput(hash)
                .rendersTo("[]");

        expectTemplate("[{{#with person}}{{else}}Person is not present{{/with}}]")
                .withInput(hash)
                .rendersTo("[]");

        expectTemplate("[{{^with person}}Person is not present{{/with}}]")
                .withInput(hash)
                .rendersTo("[]");
    }

    public record With00(String first, String last) {}

    public record With01(With00 person) {}

    @HandlebarsTest
    @DisplayName("with provides block parameter")
    void withprovidesblockparameter() {
        expectTemplate("{{#with person as |foo|}}{{foo.first}} {{last}}{{/with}}")
                .withInput(mapOf("person", mapOf("first", "Alan", "last", "Johnson")))
                .rendersTo("Alan Johnson");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BuiltinHelpersTest$With01}}
            {{#with person as |foo|}}{{foo.first}} {{last}}{{/with}}\
            """).withInput(new With01(new With00("Alan", "Johnson"))).rendersTo("Alan Johnson");
    }

    @HandlebarsTest
    void each() {
        expectTemplate("{{#each goodbyes}}{{text}}! {{/each}}cruel {{world}}!")
                .withInput(mapOf(
                        "goodbyes",
                        List.of(mapOf("text", "goodbye"), mapOf("text", "Goodbye"), mapOf("text", "GOODBYE")),
                        "world",
                        "world"))
                .rendersTo("goodbye! Goodbye! GOODBYE! cruel world!");

        expectTemplate("{{#each goodbyes}}{{text}}! {{/each}}cruel {{world}}!")
                .withInput(mapOf("goodbyes", List.of(), "world", "world"))
                .rendersTo("cruel world!");

        expectTemplate("{{#each goodbyes}}{{text}}! {{/each}}cruel {{world}}!")
                .withInput(null)
                .rendersTo("cruel !");
    }

    @HandlebarsTest
    void eachEvaluatesIterableOnce() {
        var calls = new ArrayList<Object>();
        var input = mapOf("title", "outer");
        expectTemplate("{{#each (items)}}{{this}}{{/each}}")
                .withInput(input)
                .withHelper("items", options -> {
                    calls.add(options.context);
                    return List.of("a", "b");
                })
                .rendersTo("ab");
        assertThat(calls).containsExactly(input);
    }

    @HandlebarsTest
    void eachEvaluatesHashArguments() {
        var calls = new ArrayList<String>();
        expectTemplate("{{#each this ignored=(hashValue)}}{{this}}{{/each}}")
                .withInput(List.of(1, 2))
                .withHelper("hashValue", options -> {
                    calls.add("hash");
                    return "ignored";
                })
                .rendersTo("12");
        assertThat(calls).containsExactly("hash");
    }

    @HandlebarsTest
    void eachDoesNotFormatItsNullReturn() {
        var template = "{{#each values}}{{this}}{{else}}empty:{{title}}{{/each}}";
        expectTemplate(template)
                .withInput(mapOf("values", List.of("a", "b"), "title", "outer"))
                .withFormatter(value -> value == null ? "[null]" : value.toString())
                .rendersTo("ab");
        expectTemplate(template)
                .withInput(mapOf("values", List.of(), "title", "outer"))
                .withFormatter(value -> value == null ? "[null]" : value.toString())
                .rendersTo("empty:outer");
    }

    @Helper.Provider
    public static class EachOverride {
        @Helper.Method("each")
        public static Object each(Options options) {
            return RenderSequence.builder()
                    .append(options.inverse())
                    .append("custom")
                    .build();
        }
    }

    @HandlebarsTest
    void eachCanBeOverriddenByHelperProvider() {
        expectTemplate("{{#each values}}builtin{{else}}{{title}}{{/each}}")
                .withInput(mapOf("values", List.of(1, 2), "title", "outer:"))
                .withHelpers(EachOverride.class)
                .rendersTo("outer:custom");
    }

    @HandlebarsTest
    void conditionalsTreatNaNAsFalsy() {
        expectTemplate("{{#if value}}if{{else}}else{{/if}}|"
                        + "{{#unless value}}unless{{else}}else{{/unless}}|"
                        + "{{#if value includeZero=true}}if{{else}}else{{/if}}")
                .withInput(mapOf("value", Double.NaN))
                .rendersTo("else|unless|else");
    }

    @HandlebarsTest
    void conditionalsPassContextToPredicates() {
        var contexts = new ArrayList<Object>();
        Predicate<Object> admin = context -> {
            contexts.add(context);
            return true;
        };
        var input = mapOf("admin", admin, "title", "outer");
        expectTemplate("{{#if admin}}if:{{title}} {{/if}}{{#unless admin}}hidden{{else}}unless:{{title}}{{/unless}}")
                .withInput(input)
                .rendersTo("if:outer unless:outer");
        assertThat(contexts).containsExactly(input, input);
    }

    @HandlebarsTest
    void conditionalsHonorIncludeZero() {
        expectTemplate("{{#if zero includeZero=true}}if{{/if}}|"
                        + "{{#unless zero includeZero=true}}hidden{{else}}unless{{/unless}}")
                .withInput(mapOf("zero", 0))
                .rendersTo("if|unless");
    }

    @HandlebarsTest
    void conditionalsEvaluateHashArguments() {
        var calls = new ArrayList<String>();
        expectTemplate("{{#if this ignored=(hashValue)}}if{{/if}}"
                        + "{{#unless this ignored=(hashValue)}}{{else}}unless{{/unless}}"
                        + "{{#with this ignored=(hashValue)}}{{title}}{{/with}}")
                .withInput(mapOf("title", "with"))
                .withHelper("hashValue", options -> {
                    calls.add("hash");
                    return "ignored";
                })
                .rendersTo("ifunlesswith");
        assertThat(calls).containsExactly("hash", "hash", "hash");
    }

    @HandlebarsTest
    void invertedConditionalsRenderTheirBody() {
        expectTemplate("{{^if flag}}if{{/if}}|{{^unless flag}}unless{{/unless}}|{{^with person}}{{title}}{{/with}}")
                .withInput(mapOf("flag", false, "title", "with"))
                .rendersTo("if||with");
    }

    @HandlebarsTest
    void withBlockParamsKeepCurrentData() {
        expectTemplate("{{#each people}}{{#with this as |person|}}{{@index}}:{{person.name}} {{/with}}{{/each}}")
                .withInput(mapOf("people", List.of(mapOf("name", "Alan"), mapOf("name", "Yehuda"))))
                .rendersTo("0:Alan 1:Yehuda ");
    }

    @HandlebarsTest
    void blockHelpersDoNotFormatTheirNullReturn() {
        var template = "{{#if flag}}if{{/if}}|{{#unless flag}}{{else}}unless{{/unless}}|"
                + "{{#with person}}{{name}}{{else}}{{title}}{{/with}}|{{#eq left right}}eq{{/eq}}";
        expectTemplate(template)
                .withInput(
                        mapOf("flag", true, "person", mapOf("name", "Alan"), "title", "outer", "left", 1, "right", 1))
                .withFormatter(value -> value == null ? "[null]" : value.toString())
                .rendersTo("if|unless|Alan|eq");
        expectTemplate(template)
                .withInput(mapOf("flag", false, "title", "outer", "left", 1, "right", 2))
                .withFormatter(value -> value == null ? "[null]" : value.toString())
                .rendersTo("||outer|");
    }

    @Helper.Provider
    public static class ConditionalOverride {
        @Helper.Method("if")
        public static Object ifHelper(Options options) {
            return "if:" + options.arguments[0];
        }

        @Helper.Method("unless")
        public static Object unless(Options options) {
            return "unless:" + options.arguments[0];
        }

        @Helper.Method("with")
        public static Object with(Options options) {
            return "with:" + options.arguments[0];
        }
    }

    @HandlebarsTest
    void conditionalsCanBeOverriddenByHelperProvider() {
        expectTemplate("{{#if flag}}builtin{{/if}} {{#unless flag}}builtin{{/unless}} {{#with flag}}builtin{{/with}}")
                .withInput(mapOf("flag", true))
                .withHelpers(ConditionalOverride.class)
                .rendersTo("if:true unless:true with:true");
    }

    public record Each00(String text) {}

    public record Each01(Each00 first, Each00 second) {}

    public record Each02(Each01 goodbyes, String world) {}

    public record Each03(int intValue, String stringValue, Each00 bean) {}

    @HandlebarsTest
    @DisplayName("each with an object and @key")
    void eachwithanobjectandkey() {
        // dynamic:
        expectTemplate("{{#each goodbyes}}{{@key}}. {{text}}! {{/each}}cruel {{world}}!")
                .withInput(mapOf(
                        "goodbyes",
                        mapOf("<b>#1</b>", mapOf("text", "goodbye"), "2", mapOf("text", "GOODBYE")),
                        "world",
                        "world"));

        expectTemplate("{{#each goodbyes}}{{@key}}. {{text}}! {{/each}}cruel {{world}}!")
                .withInput(new Each02(new Each01(new Each00("goodbye"), new Each00("GOODBYE")), "world"))
                .rendersToAnyOf(
                        "first. goodbye! second. GOODBYE! cruel world!",
                        "second. GOODBYE! cruel world! first. goodbye!");
        expectTemplate("{{#each goodbyes}}{{@key}}. {{text}}! {{/each}}cruel {{world}}!")
                .withInput(mapOf(
                        "goodbyes",
                        mapOf("first", mapOf("text", "goodbye"), "second", mapOf("text", "GOODBYE")),
                        "world",
                        "world"))
                .rendersToAnyOf(
                        "first. goodbye! second. GOODBYE! cruel world!",
                        "second. GOODBYE! cruel world! first. goodbye!");
        expectTemplate("""
            {{#each this}}{{@key}}: {{{.}}} {{/each}}\
            """)
                .withInput(new Each03(43, "world", new Each00("...")))
                .rendersTo("intValue: 43 stringValue: world bean: Each00[text=...] ");

        // static:
        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BuiltinHelpersTest$Each02}}
            {{#each goodbyes}}{{@key}}. {{text}}! {{/each}}cruel {{world}}!\
            """)
                .withInput(new Each02(new Each01(new Each00("goodbye"), new Each00("GOODBYE")), "world"))
                .rendersToAnyOf(
                        "first. goodbye! second. GOODBYE! cruel world!",
                        "second. GOODBYE! cruel world! first. goodbye!");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BuiltinHelpersTest$Each03}}
            {{#each this}}{{@key}}: {{{.}}} {{/each}}\
            """)
                .withInput(new Each03(43, "world", new Each00("...")))
                .rendersTo("intValue: 43 stringValue: world bean: Each00[text=...] ");
    }

    @HandlebarsTest
    @DisplayName("each with @index")
    void eachWithIndex() {
        expectTemplate("{{#each goodbyes}}{{@index}}. {{text}}! {{/each}}cruel {{world}}!")
                .withInput(mapOf(
                        "goodbyes",
                        List.of(mapOf("text", "goodbye"), mapOf("text", "Goodbye"), mapOf("text", "GOODBYE")),
                        "world",
                        "world"))
                .rendersTo("0. goodbye! 1. Goodbye! 2. GOODBYE! cruel world!");
    }

    @HandlebarsTest
    @DisplayName("each with nested @index")
    void eachWithNestedIndex() {
        expectTemplate("{{#each goodbyes}}{{@index}}. {{text}}! {{#each ../goodbyes}}{{@index}} {{/each}}After"
                        + " {{@index}} {{/each}}{{@index}}cruel {{world}}!")
                .withInput(mapOf(
                        "goodbyes",
                        List.of(mapOf("text", "goodbye"), mapOf("text", "Goodbye"), mapOf("text", "GOODBYE")),
                        "world",
                        "world"))
                .rendersTo("0. goodbye! 0 1 2 After 0 1. Goodbye! 0 1 2 After 1 2. GOODBYE! 0 1 2 After 2 cruel"
                        + " world!");
    }

    public record Each04(List<Each00> goodbyes, String world) {}

    @HandlebarsTest
    @DisplayName("each with block params")
    void eachWithBlockParams() {
        expectTemplate("{{#each goodbyes as |value index|}}{{index}}. {{value.text}}! {{#each ../goodbyes as"
                        + " |childValue childIndex|}} {{index}} {{childIndex}}{{/each}} After {{index}}"
                        + " {{/each}}{{index}}cruel {{world}}!")
                .withInput(mapOf(
                        "goodbyes", List.of(mapOf("text", "goodbye"), mapOf("text", "Goodbye")), "world", "world"))
                .rendersTo("0. goodbye!  0 0 0 1 After 0 1. Goodbye!  1 0 1 1 After 1 cruel world!");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BuiltinHelpersTest$Each04}}
            {{#each goodbyes as |value index|}}{{index}}. {{value.text}}! {{#each ../goodbyes as |childValue childIndex|}} {{index}} {{childIndex}}{{/each}} After {{index}} {{/each}}{{index}}cruel {{world}}!\
            """)
                .withInput(new Each04(List.of(new Each00("goodbye"), new Each00("Goodbye")), "world"))
                .rendersTo("0. goodbye!  0 0 0 1 After 0 1. Goodbye!  1 0 1 1 After 1 cruel world!");
    }

    @HandlebarsTest
    @DisplayName("each object with @index")
    void eachObjectWithIndex() {
        expectTemplate("{{#each goodbyes}}{{@index}}. {{text}}! {{/each}}cruel {{world}}!")
                .withInput(mapOf(
                        "goodbyes",
                        mapOf("a", new Each00("goodbye"), "b", new Each00("Goodbye"), "c", new Each00("GOODBYE")),
                        "world",
                        "world"))
                .rendersTo("0. goodbye! 1. Goodbye! 2. GOODBYE! cruel world!");
    }

    @HandlebarsTest
    @DisplayName("each with @first")
    void eachwithfirst() {
        expectTemplate("{{#each goodbyes}}{{#if @first}}{{text}}! {{/if}}{{/each}}cruel {{world}}!")
                .withInput(mapOf(
                        "goodbyes",
                        List.of(new Each00("goodbye"), new Each00("Goodbye"), new Each00("GOODBYE")),
                        "world",
                        "world"))
                .rendersTo("goodbye! cruel world!");
    }

    @HandlebarsTest
    @DisplayName("each with nested @first")
    void eachwithnestedfirst() {
        expectTemplate("{{#each goodbyes}}({{#if @first}}{{text}}! {{/if}}{{#each ../goodbyes}}{{#if"
                        + " @first}}{{text}}!{{/if}}{{/each}}{{#if @first}} {{text}}!{{/if}})"
                        + " {{/each}}cruel {{world}}!")
                .withInput(mapOf(
                        "goodbyes",
                        List.of(new Each00("goodbye"), new Each00("Goodbye"), new Each00("GOODBYE")),
                        "world",
                        "world"))
                .rendersTo("(goodbye! goodbye! goodbye!) (goodbye!) (goodbye!) cruel world!");
    }

    @HandlebarsTest
    @DisplayName("each object with @first")
    void eachobjectwithfirst() {
        expectTemplate("{{#each goodbyes}}{{#if @first}}{{text}}! {{/if}}{{/each}}cruel {{world}}!")
                .withInput(mapOf("goodbyes", List.of(new Each00("goodbye"), new Each00("Goodbye")), "world", "world"))
                .rendersTo("goodbye! cruel world!");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BuiltinHelpersTest$Each04}}
            {{#each goodbyes}}{{#if @first}}{{text}}! {{/if}}{{/each}}cruel {{world}}!\
            """)
                .withInput(new Each04(List.of(new Each00("goodbye"), new Each00("Goodbye")), "world"))
                .rendersTo("goodbye! cruel world!");
    }

    @HandlebarsTest
    @DisplayName("each with @last")
    void eachwithlast() {
        expectTemplate("{{#each goodbyes}}{{#if @last}}{{text}}! {{/if}}{{/each}}cruel {{world}}!")
                .withInput(mapOf(
                        "goodbyes",
                        mapOf("foo", mapOf("text", "goodbye"), "bar", mapOf("text", "Goodbye")),
                        "world",
                        "world"))
                .rendersTo("Goodbye! cruel world!");
    }

    @HandlebarsTest
    @DisplayName("each with nested @last")
    void eachwithnestedlast() {
        expectTemplate("{{#each goodbyes}}({{#if @last}}{{text}}! {{/if}}{{#each ../goodbyes}}{{#if"
                        + " @last}}{{text}}!{{/if}}{{/each}}{{#if @last}} {{text}}!{{/if}}) {{/each}}cruel"
                        + " {{world}}!")
                .withInput(mapOf(
                        "goodbyes",
                        List.of(new Each00("goodbye"), new Each00("Goodbye"), new Each00("GOODBYE")),
                        "world",
                        "world"))
                .rendersTo("(GOODBYE!) (GOODBYE!) (GOODBYE! GOODBYE! GOODBYE!) cruel world!");
    }

    @HandlebarsTest
    @DisplayName("each object when last key is an empty string")
    void eachobjectwhenlastkeyisanemptystring() {
        expectTemplate("{{#each goodbyes}}{{@index}}. {{text}}! {{/each}}cruel {{world}}!")
                .withInput(mapOf(
                        "goodbyes",
                        mapOf(
                                "a",
                                mapOf("text", "goodbye"),
                                "b",
                                mapOf("text", "Goodbye"),
                                "",
                                mapOf("text", "GOODBYE")),
                        "world",
                        "world"))
                .rendersTo("0. goodbye! 1. Goodbye! 2. GOODBYE! cruel world!");
    }

    @HandlebarsTest
    @DisplayName("data passed to helpers")
    void datapassedtohelpers() {
        expectTemplate("{{#each letters}}{{this}}{{detectDataInsideEach}}{{/each}}")
                .withInput(mapOf("letters", new String[] {"a", "b", "c"}))
                .withData("exclaim", "!")
                .withHelper("detectDataInsideEach", (options) -> options.data("exclaim"))
                .rendersTo("a!b!c!");
    }

    public record EachMap00(int one, int two, int three) {}

    public record EachMap(EachMap00 map) {}

    @HandlebarsTest
    @DisplayName("each on Map")
    void eachonMap() {
        // dynamic:
        expectTemplate("{{#each map}}{{@key}}(i{{@index}}) {{.}} {{/each}}")
                .withInput(mapOf("map", mapOf("1", "one", "2", "two", "3", "three")))
                .rendersTo("1(i0) one 2(i1) two 3(i2) three ");

        expectTemplate("{{#each map}}{{#if @first}}{{.}}{{/if}}{{/each}}")
                .withInput(mapOf("map", mapOf("1", "one", "2", "two", "3", "three")))
                .rendersTo("one");

        expectTemplate("{{#each map}}{{#if @last}}{{.}}{{/if}}{{/each}}")
                .withInput(mapOf("map", mapOf("1", "one", "2", "two", "3", "three")))
                .rendersTo("three");

        expectTemplate("{{#each map}}{{.}}{{/each}}not-in-each")
                .withInput(mapOf("map", mapOf()))
                .rendersTo("not-in-each");

        // static:
        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BuiltinHelpersTest$EachMap}}
            {{#each map}}{{@key}}(i{{@index}}) {{.}} {{/each}}\
            """)
                .withInput(new EachMap(new EachMap00(1, 2, 3)))
                .rendersTo("one(i0) 1 two(i1) 2 three(i2) 3 ");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BuiltinHelpersTest$EachMap}}
            {{#each map}}{{#if @first}}{{.}}{{/if}}{{/each}}\
            """).withInput(new EachMap(new EachMap00(1, 2, 3))).rendersTo("1");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BuiltinHelpersTest$EachMap}}
            {{#each map}}{{#if @last}}{{.}}{{/if}}{{/each}}\
            """).withInput(new EachMap(new EachMap00(1, 2, 3))).rendersTo("3");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BuiltinHelpersTest$EachMap}}
            {{#each map}}{{.}}{{/each}}not-in-each\
            """).withInput(new EachMap(null)).rendersTo("not-in-each");
    }

    @HandlebarsTest
    @DisplayName("each on Set")
    void eachOnSet() {
        var set = new TreeSet<>(List.of(1, 2, 3));

        expectTemplate("{{#each set}}{{@key}}(i{{@index}}) {{.}} {{/each}}")
                .withInput(mapOf("set", set))
                .rendersTo("0(i0) 1 1(i1) 2 2(i2) 3 ");

        expectTemplate("{{#each set}}{{#if @first}}{{.}}{{/if}}{{/each}}")
                .withInput(mapOf("set", set))
                .rendersTo("1");

        expectTemplate("{{#each set}}{{#if @last}}{{.}}{{/if}}{{/each}}")
                .withInput(mapOf("set", set))
                .rendersTo("3");

        expectTemplate("{{#each set}}{{.}}{{/each}}not-in-each")
                .withInput(mapOf("set", Set.of()))
                .rendersTo("not-in-each");
        expectTemplate("{{#each set}}{{.}}{{/each}}not-in-each")
                .withInput(mapOf("set", null))
                .rendersTo("not-in-each");
    }

    @HandlebarsTest
    @DisplayName("each on List")
    void eachOnList() {
        var set = List.of(1, 2, 3);

        expectTemplate("{{#each set}}{{@key}}(i{{@index}}) {{.}} {{/each}}")
                .withInput(mapOf("set", set))
                .rendersTo("0(i0) 1 1(i1) 2 2(i2) 3 ");

        expectTemplate("{{#each set}}{{#if @first}}{{.}}{{/if}}{{/each}}")
                .withInput(mapOf("set", set))
                .rendersTo("1");

        expectTemplate("{{#each set}}{{#if @last}}{{.}}{{/if}}{{/each}}")
                .withInput(mapOf("set", set))
                .rendersTo("3");

        expectTemplate("{{#each set}}{{.}}{{/each}}not-in-each")
                .withInput(mapOf("set", Set.of()))
                .rendersTo("not-in-each");
        expectTemplate("{{#each set}}{{.}}{{/each}}not-in-each")
                .withInput(mapOf("set", null))
                .rendersTo("not-in-each");
    }

    @HandlebarsTest
    @DisplayName("each on Iterable")
    void eachOnIterable() {
        var set = new Iterable<Integer>() {
            @Override
            public Iterator<Integer> iterator() {
                return List.of(1, 2, 3).iterator();
            }
        };

        expectTemplate("{{#each set}}{{@key}}(i{{@index}}) {{.}} {{/each}}")
                .withInput(mapOf("set", set))
                .rendersTo("0(i0) 1 1(i1) 2 2(i2) 3 ");

        expectTemplate("{{#each set}}{{#if @first}}{{.}}{{/if}}{{/each}}")
                .withInput(mapOf("set", set))
                .rendersTo("1");

        expectTemplate("{{#each set}}{{#if @last}}{{.}}{{/if}}{{/each}}")
                .withInput(mapOf("set", set))
                .rendersTo("3");

        expectTemplate("{{#each set}}{{.}}{{/each}}not-in-each")
                .withInput(mapOf("set", Set.of()))
                .rendersTo("not-in-each");
        expectTemplate("{{#each set}}{{.}}{{/each}}not-in-each")
                .withInput(mapOf("set", null))
                .rendersTo("not-in-each");
    }

    @HandlebarsTest
    @DisplayName("each on Iterator")
    void eachOnIterator() {
        var set = List.of(1, 2, 3);

        expectTemplate("{{#each set}}{{@key}}(i{{@index}}) {{.}} {{/each}}")
                .withInput(mapOf("set", set.iterator()))
                .rendersTo("0(i0) 1 1(i1) 2 2(i2) 3 ");

        expectTemplate("{{#each set}}{{#if @first}}{{.}}{{/if}}{{/each}}")
                .withInput(mapOf("set", set.iterator()))
                .rendersTo("1");

        expectTemplate("{{#each set}}{{#if @last}}{{.}}{{/if}}{{/each}}")
                .withInput(mapOf("set", set.iterator()))
                .rendersTo("3");

        expectTemplate("{{#each set}}{{.}}{{/each}}not-in-each")
                .withInput(mapOf("set", Collections.emptyIterator()))
                .rendersTo("not-in-each");
        expectTemplate("{{#each set}}{{.}}{{/each}}not-in-each")
                .withInput(mapOf("set", null))
                .rendersTo("not-in-each");
    }

    @HandlebarsTest
    @DisplayName("each on primitive arrays")
    void eachOnPrimitiveArray() {
        var set = new int[] {1, 2, 3};

        expectTemplate("{{#each set}}{{@key}}(i{{@index}}) {{.}} {{/each}}")
                .withInput(mapOf("set", set))
                .rendersTo("0(i0) 1 1(i1) 2 2(i2) 3 ");

        expectTemplate("{{#each set}}{{#if @first}}{{.}}{{/if}}{{/each}}")
                .withInput(mapOf("set", set))
                .rendersTo("1");

        expectTemplate("{{#each set}}{{#if @last}}{{.}}{{/if}}{{/each}}")
                .withInput(mapOf("set", set))
                .rendersTo("3");

        expectTemplate("{{#each set}}{{.}}{{/each}}not-in-each")
                .withInput(mapOf("set", Set.of()))
                .rendersTo("not-in-each");
        expectTemplate("{{#each set}}{{.}}{{/each}}not-in-each")
                .withInput(mapOf("set", null))
                .rendersTo("not-in-each");
    }

    @HandlebarsTest
    @DisplayName("each on arrays")
    void eachOnArray() {
        var set = new Object[] {1, 2, 3};

        expectTemplate("{{#each set}}{{@key}}(i{{@index}}) {{.}} {{/each}}")
                .withInput(mapOf("set", set))
                .rendersTo("0(i0) 1 1(i1) 2 2(i2) 3 ");

        expectTemplate("{{#each set}}{{#if @first}}{{.}}{{/if}}{{/each}}")
                .withInput(mapOf("set", set))
                .rendersTo("1");

        expectTemplate("{{#each set}}{{#if @last}}{{.}}{{/if}}{{/each}}")
                .withInput(mapOf("set", set))
                .rendersTo("3");

        expectTemplate("{{#each set}}{{.}}{{/each}}not-in-each")
                .withInput(mapOf("set", Set.of()))
                .rendersTo("not-in-each");
        expectTemplate("{{#each set}}{{.}}{{/each}}not-in-each")
                .withInput(mapOf("set", null))
                .rendersTo("not-in-each");
    }
}
