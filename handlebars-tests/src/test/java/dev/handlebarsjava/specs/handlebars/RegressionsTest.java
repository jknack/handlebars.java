/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.specs.handlebars;

import static dev.handlebarsjava.Handlebars.Utils.mapOf;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;

import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.Helper;
import dev.handlebarsjava.Options;
import dev.handlebarsjava.test.HandlebarsTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;

/** https://github.com/handlebars-lang/handlebars.js/blob/master/spec/regressions.js */
@DisplayName("regressions")
public class RegressionsTest {

    public record Author(String name) {}

    public record Book(String title, Author author) {}

    public record Books(List<Book> books) {}

    @HandlebarsTest
    @DisplayName("Cannot read property of undefined")
    public void cannotreadpropertyofundefined() {
        expectTemplate("{{#books}}{{title}}{{author.name}}{{/books}}")
                .withInput(mapOf(
                        "books",
                        List.of(
                                mapOf("title", "The origin of species", "author", mapOf("name", "Charles Darwin")),
                                mapOf("title", "Lazarillo de Tormes"))))
                .rendersTo("The origin of speciesCharles DarwinLazarillo de Tormes");

        expectTemplate("{{#books}}{{title}}{{author.name}}{{/books}}")
                .withInput(new Books(List.of(
                        new Book("The origin of species", new Author("Charles Darwin")),
                        new Book("Lazarillo de Tormes", null))))
                .rendersTo("The origin of speciesCharles DarwinLazarillo de Tormes");
    }

    @HandlebarsTest
    @DisplayName("Inverted sections print when they shouldn't")
    public void invertedsectionsprintwhentheyshouldnt() {
        var string = "{{^set}}not set{{/set}} :: {{#set}}set{{/set}}";

        expectTemplate(string).rendersTo("not set :: ");

        expectTemplate(string).withInput(mapOf("set", null)).rendersTo("not set :: ");

        expectTemplate(string).withInput(mapOf("set", false)).rendersTo("not set :: ");

        expectTemplate(string).withInput(mapOf("set", true)).rendersTo(" :: set");
    }

    public record ArrayLike(int[] arr) {}

    public record ListLike(List<Integer> arr) {}

    @HandlebarsTest
    @DisplayName("Using array index twice, breaks the template")
    public void Usingarrayindextwicebreaksthetemplate() {
        expectTemplate("{{arr.[0]}}, {{arr.[1]}}")
                .withInput(new ListLike(List.of(1, 2)))
                .rendersTo("1, 2");

        expectTemplate("{{arr.[0]}}, {{arr.[1]}}")
                .withInput(new ArrayLike(new int[] {1, 2}))
                .rendersTo("1, 2");

        expectTemplate("{{arr.[0]}}, {{arr.[1]}}")
                .withInput(mapOf("arr", List.of(1, 2)))
                .rendersTo("1, 2");
    }

    public record Thing(String word, String className) {}

    public record Things(List<Thing> things, boolean hasThings) {
        public String thing() {
            return "blah";
        }
    }

    @HandlebarsTest
    @DisplayName("lambdas weren't being properly resolved")
    public void lambdaswerentbeingproperlyresolved() {
        var string = """
        <strong>This is a slightly more complicated {{thing}}.</strong>.
        {{! Just ignore this business. }}
        Check this out:
        {{#hasThings}}
        <ul>
        {{#things}}
        <li class={{className}}>{{word}}</li>
        {{/things}}</ul>.
        {{/hasThings}}
        {{^hasThings}}

        <small>Nothing to check out...</small>
        {{/hasThings}}\
        """;

        expectTemplate(string)
                .withInput(new Things(
                        List.of(new Thing("@fat", "one"), new Thing("@dhg", "two"), new Thing("@sayrer", "three")),
                        true))
                .rendersTo("""
            <strong>This is a slightly more complicated blah.</strong>.
            Check this out:
            <ul>
            <li class=one>@fat</li>
            <li class=two>@dhg</li>
            <li class=three>@sayrer</li>
            </ul>.
            """);
    }

    public record Model(String name) {}

    @HandlebarsTest
    @DisplayName("Multiple loops fail")
    public void multipleloopsfail() {
        expectTemplate("""
            {{@model java.util.List}}
            {{#.}}{{name}}{{/.}}{{#.}}{{name}}{{/.}}{{#.}}{{name}}{{/.}}\
            """)
                .withInput(List.of(
                        mapOf("name", "John Doe", "location", mapOf("city", "Chicago")),
                        mapOf("name", "Jane Doe", "location", mapOf("city", "New York"))))
                .rendersTo("John DoeJane DoeJohn DoeJane DoeJohn DoeJane Doe");

        expectTemplate("""
            {{@model java.util.List<dev.handlebarsjava.specs.handlebars.RegressionsTest$Model>}}
            {{#.}}{{name}}{{/.}}{{#.}}{{name}}{{/.}}{{#.}}{{name}}{{/.}}\
            """)
                .withInput(List.of(new Model("John Doe"), new Model("Jane Doe")))
                .rendersTo("John DoeJane DoeJohn DoeJane DoeJohn DoeJane Doe");

        expectTemplate("""
            {{@model java.util.List<dev.handlebarsjava.specs.handlebars.RegressionsTest$Model>}}
            {{#each this}}{{name}}{{/each}}{{#each this}}{{name}}{{/each}}{{#each this}}{{name}}{{/each}}\
            """)
                .withInput(List.of(new Model("John Doe"), new Model("Jane Doe")))
                .rendersTo("John DoeJane DoeJohn DoeJane DoeJohn DoeJane Doe");
    }

    @HandlebarsTest
    @DisplayName("Nested if else rendering")
    public void Nestedifelserendering() {
        Map<String, Helper> helpers = Map.of(
                "blk", Options::fn,
                "inverse", Options::inverse);
        expectTemplate("{{#inverse}} {{#blk}} Unexpected {{/blk}} {{else}}  {{#blk}} Expected {{/blk}}"
                        + " {{/inverse}}")
                .withHelpers(helpers)
                .rendersTo("   Expected  ");

        expectTemplate("{{#inverse}} {{#blk}} Unexpected {{/blk}} {{else}} {{#blk}} Expected {{/blk}}"
                        + " {{/inverse}}")
                .withHelpers(helpers)
                .rendersTo("  Expected  ");
    }

    @HandlebarsTest
    @DisplayName("Scoped this identifier")
    public void Scopedthisidentifier() {
        expectTemplate("{{./foo}}").withInput(mapOf("foo", "bar")).rendersTo("bar");
    }

    @HandlebarsTest
    @DisplayName("Unicode line terminators")
    public void Unicodelineterminators() {
        expectTemplate("\u2028").rendersTo("\u2028");
    }

    @HandlebarsTest
    @DisplayName("Using array in escaping mustache fails")
    public void Usingarrayinescapingmustachefails() {
        expectTemplate("{{arr}}").withInput(mapOf("arr", List.of(1, 2))).rendersTo("[1, 2]");

        expectTemplate("{{arr}}").withInput(mapOf("arr", new int[] {1, 2})).rendersTo("[1, 2]");
    }

    @HandlebarsTest
    @DisplayName("Mustache man page")
    public void mustachemanpage() {
        expectTemplate("Hello {{name}}. You have just won ${{value}}!{{#in_ca}} Well, ${{taxed_value}}, after"
                        + " taxes.{{/in_ca}}")
                .withInput(mapOf("name", "Chris", "value", 10000, "taxed_value", 10000 - 10000 * 0.4, "in_ca", true))
                .rendersTo("Hello Chris. You have just won $10000! Well, $6000.0, after taxes.");
    }

    @HandlebarsTest
    @DisplayName("zero context rendering")
    public void zerocontextrendering() {
        expectTemplate("{{#foo}} This is {{bar}} ~ {{/foo}}")
                .withInput(mapOf("foo", 0, "bar", "OK"))
                .rendersTo(" This is  ~ ");

        expectTemplate("{{#foo}}This is {{bar}} ~ {{/foo}}")
                .withInput(mapOf("foo", 1, "bar", "OK"))
                .rendersTo("This is  ~ ");
    }

    @HandlebarsTest
    @DisplayName("zero pathed rendering")
    public void zeropathedrendering() {
        expectTemplate("{{foo.bar}}").withInput(mapOf("foo", 0)).rendersTo("");
    }

    @HandlebarsTest
    @DisplayName("undefined values for helpers")
    public void undefinedvaluesforhelpers() {
        expectTemplate("{{str bar.baz}}")
                .withHelper("str", (options) -> "" + options.argument(0))
                .rendersTo("null");
    }

    @HandlebarsTest
    @DisplayName("Depths and de-dupe")
    public void Depthsanddedupe() {
        expectTemplate("{{#if dater}}{{#each data}}{{../name}}{{/each}}{{else}}{{#each"
                        + " notData}}{{../name}}{{/each}}{{/if}}")
                .withInput(mapOf("name", "foo", "data", List.of(1), "notData", List.of(1)))
                .rendersTo("foo");
    }

    @HandlebarsTest
    @DisplayName("Each empty string key")
    public void Eachemptystringkey() {
        expectTemplate("{{#each data}}Key: {{@key}}\n{{/each}}")
                .withInput(mapOf("data", mapOf("", "foo", "name", "Chris", "value", 10000)))
                .rendersTo("Key: \nKey: name\nKey: value\n");
    }

    @HandlebarsTest
    @DisplayName("Should handle simple safe string responses")
    public void Shouldhandlesimplesafestringresponses() {
        expectTemplate("{{#wrap}}{{>partial}}{{/wrap}}")
                .withHelper("wrap", options -> new Handlebars.SafeString(options.fn()))
                .withPartial("partial", "{{#wrap}}<partial>{{/wrap}}")
                .rendersTo("<partial>");
    }

    @HandlebarsTest
    @DisplayName("Sparse arrays")
    public void Sparsearrays() {
        // index is always 0-int-base
        expectTemplate("{{#each array}}{{@index}}{{.}}{{/each}}")
                .withInput(mapOf("array", mapOf("1", "foo", "3", "bar")))
                .rendersTo("0foo1bar");
        // use key for maps
        expectTemplate("{{#each array}}{{@key}}{{.}}{{/each}}")
                .withInput(mapOf("array", mapOf("1", "foo", "3", "bar")))
                .rendersTo("1foo3bar");
    }

    @HandlebarsTest
    @DisplayName("should support multiple levels of inline partials")
    public void shouldsupportmultiplelevelsofinlinepartials() {
        expectTemplate("{{#> layout}}{{#*inline \"subcontent\"}}subcontent{{/inline}}{{/layout}}")
                .withPartial("doctype", "doctype{{> content}}")
                .withPartial(
                        "layout", "{{#> doctype}}{{#*inline \"content\"}}layout{{> subcontent}}{{/inline}}{{/doctype}}")
                .rendersTo("doctypelayoutsubcontent");
    }

    @HandlebarsTest
    @DisplayName("should support failover content in multiple levels of inline partials")
    public void shouldsupportfailovercontentinmultiplelevelsofinlinepartials() {
        expectTemplate("{{#> layout}}{{/layout}}")
                .withPartial("doctype", "doctype{{> content}}")
                .withPartial(
                        "layout",
                        "{{#> doctype}}{{#*inline \"content\"}}layout{{#>"
                                + " subcontent}}subcontent{{/subcontent}}{{/inline}}{{/doctype}}")
                .rendersTo("doctypelayoutsubcontent");
    }

    @HandlebarsTest
    @DisplayName("should support greater than 3 nested levels of inline partials")
    public void shouldsupportgreaterthan3nestedlevelsofinlinepartials() {
        expectTemplate("{{#> layout}}Outer{{/layout}}")
                .withPartial("inner", "")
                .withPartial("layout", "{{#> inner}}Inner{{/inner}}{{> @partial-block }}")
                .rendersTo("Outer");
    }

    @HandlebarsTest
    @DisplayName("Context handling within each iteration")
    public void Contexthandlingwithineachiteration() {
        expectTemplate("""
            {{#each array}}
             1. IF: {{#if true}}{{../name}}-{{../../name}}-{{../../../name}}{{/if}}
             2. MYIF: {{#myif true}}{{../name}}={{../../name}}={{../../../name}}{{/myif}}
            {{/each}}\
            """)
                .withInput(mapOf("array", List.of(1), "name", "John"))
                .withHelper("myif", options -> options.argument(0, false) ? options.fn() : options.inverse())
                .rendersTo(" 1. IF: John--\n 2. MYIF: John==\n");
    }

    @HandlebarsTest
    @DisplayName("Support block params for existing programs")
    public void Supportblockparamsforexistingprograms() {
        expectTemplate("{{#*inline \"test\"}}{{> @partial-block }}{{/inline}}"
                        + "{{#>test }}{{#each listOne as |item|}}{{ item }}{{/each}}{{/test}}"
                        + "{{#>test }}{{#each listTwo as |item|}}{{ item }}{{/each}}{{/test}}")
                .withInput(mapOf("listOne", List.of("a"), "listTwo", List.of("b")))
                .rendersTo("ab");
    }

    @HandlebarsTest
    @DisplayName("should allow hash with protected array names")
    public void shouldallowhashwithprotectedarraynames() {
        expectTemplate("{{helpa length=\"foo\"}}")
                .withInput(mapOf("array", List.of(1), "name", "John"))
                .withHelper("helpa", options -> options.hash("length"))
                .rendersTo("foo");
    }

    @HandlebarsTest
    @DisplayName("\"unless\" breaks when \"each\" value equals \"null\"")
    public void unlessbreakswheneachvalueequalsnull() {
        expectTemplate("{{#each list}}{{#unless ./prop}}parent={{../value}} {{/unless}}{{/each}}")
                .withInput(mapOf("value", "parent", "list", new Object[] {null, "a"}))
                .rendersTo("parent=parent parent=parent ");
    }

    @HandlebarsTest
    @DisplayName("breaks {{#if @partial-block}} usage")
    public void breakspartialblockusage() {
        expectTemplate("template {{>partial}} template")
                .withPartial("partialWithBlock", "{{#if @partial-block}} block {{> @partial-block}} block {{/if}}")
                .withPartial("partial", "{{#> partialWithBlock}} partial {{/partialWithBlock}}")
                .rendersTo("template  block  partial  block  template");
    }

    @HandlebarsTest
    public void probewearedoingitwrong() {
        var template = """
        {{#each array}}
          {{#mywith user}}
          Item: {{../name}}
          Root: {{../../name}}
          {{/mywith}}
        {{/each}}
        """;
        var mywith_this = new Helper() {
            @Override
            public Object apply(Options options) throws Exception {
                return options.fn(options.context);
            }
        };
        var mywith = new Helper() {
            @Override
            public Object apply(Options options) throws Exception {
                return options.fn(options.arguments[0]);
            }
        };
        expectTemplate(template)
                .withHelper("mywith", mywith_this)
                .withInput(mapOf(
                        "name",
                        "Global_Admin",
                        "array",
                        List.of(mapOf("name", "Local_John", "user", mapOf("role", "Manager")))))
                .rendersTo("""
              Item: Global_Admin
              Root:\s
            """);

        // setting context to first argument of helper
        expectTemplate(template)
                .withHelper("mywith", mywith)
                .withInput(mapOf(
                        "name",
                        "Global_Admin",
                        "array",
                        List.of(mapOf("name", "Local_John", "user", mapOf("role", "Manager")))))
                .rendersTo("""
              Item: Local_John
              Root: Global_Admin
            """);
    }
}
