/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.specs.handlebars;

import static dev.handlebarsjava.Handlebars.Utils.mapOf;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.handlebarsjava.TemplateException;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.test.HandlebarsTest;
import java.util.List;
import org.junit.jupiter.api.DisplayName;

/** https://github.com/handlebars-lang/handlebars.js/blob/master/spec/blocks.js */
@DisplayName("blocks")
public class BlockTest {

    @HandlebarsTest
    void arrays() {
        var string = "{{#goodbyes}}{{text}}! {{/goodbyes}}cruel {{world}}!";

        expectTemplate(string)
                .withInput(mapOf(
                        "goodbyes",
                        List.of(mapOf("text", "goodbye"), mapOf("text", "Goodbye"), mapOf("text", "GOODBYE")),
                        "world",
                        "world"))
                .rendersTo("goodbye! Goodbye! GOODBYE! cruel world!");

        expectTemplate(string).withInput(mapOf("world", "world")).rendersTo("cruel world!");
    }

    @HandlebarsTest
    @DisplayName("arrays without data")
    void arraysWithoutData() {
        expectTemplate("{{#goodbyes}}{{text}}{{/goodbyes}} {{#goodbyes}}{{text}}{{/goodbyes}}")
                .withInput(mapOf(
                        "goodbyes",
                        List.of(mapOf("text", "goodbye"), mapOf("text", "Goodbye"), mapOf("text", "GOODBYE")),
                        "world",
                        "world"))
                .rendersTo("goodbyeGoodbyeGOODBYE goodbyeGoodbyeGOODBYE");
    }

    @HandlebarsTest
    @DisplayName("arrays with index")
    void arraysWithIndex() {
        expectTemplate("{{#goodbyes}}{{@index}}. {{text}}! {{/goodbyes}}cruel {{world}}!")
                .withInput(mapOf(
                        "goodbyes",
                        List.of(mapOf("text", "goodbye"), mapOf("text", "Goodbye"), mapOf("text", "GOODBYE")),
                        "world",
                        "world"))
                .rendersTo("0. goodbye! 1. Goodbye! 2. GOODBYE! cruel world!");
    }

    @HandlebarsTest
    @DisplayName("empty block")
    void emptyBlock() {
        expectTemplate("{{#goodbyes}}{{/goodbyes}}cruel {{world}}!")
                .withInput(mapOf(
                        "goodbyes",
                        List.of(mapOf("text", "goodbye"), mapOf("text", "Goodbye"), mapOf("text", "GOODBYE")),
                        "world",
                        "world"))
                .rendersTo("cruel world!");

        expectTemplate("{{#goodbyes}}{{/goodbyes}}cruel {{world}}!")
                .withInput(mapOf("world", "world"))
                .rendersTo("cruel world!");
    }

    public record Goodbye(String text) {}

    public record Goodbye00(String name, List<Goodbye> goodbyes) {}

    @HandlebarsTest
    @DisplayName("block with complex lookup")
    void blockWithComplexLookup() {
        expectTemplate("{{#goodbyes}}{{text}} cruel {{../name}}! {{/goodbyes}}")
                .withInput(mapOf(
                        "name",
                        "Alan",
                        "goodbyes",
                        List.of(mapOf("text", "goodbye"), mapOf("text", "Goodbye"), mapOf("text", "GOODBYE"))))
                .rendersTo("goodbye cruel Alan! Goodbye cruel Alan! GOODBYE cruel Alan! ");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BlockTest$Goodbye00}}
            {{#goodbyes}}{{text}} cruel {{../name}}! {{/goodbyes}}\
            """)
                .withInput(new Goodbye00(
                        "Alan", List.of(new Goodbye("goodbye"), new Goodbye("Goodbye"), new Goodbye("GOODBYE"))))
                .rendersTo("goodbye cruel Alan! Goodbye cruel Alan! GOODBYE cruel Alan! ");

        expectTemplate("{{foo}}").rendersTo("");
    }

    @HandlebarsTest
    @DisplayName("multiple blocks with complex lookup")
    void multipleBlocksWithComplexLookup() {
        expectTemplate("{{#goodbyes}}{{../name}}{{../name}}{{/goodbyes}}")
                .withInput(mapOf(
                        "name",
                        "Alan",
                        "goodbyes",
                        List.of(mapOf("text", "goodbye"), mapOf("text", "Goodbye"), mapOf("text", "GOODBYE"))))
                .rendersTo("AlanAlanAlanAlanAlanAlan");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.BlockTest$Goodbye00}}
            {{#goodbyes}}{{../name}}{{../name}}{{/goodbyes}}\
            """)
                .withInput(new Goodbye00(
                        "Alan", List.of(new Goodbye("goodbye"), new Goodbye("Goodbye"), new Goodbye("GOODBYE"))))
                .rendersTo("AlanAlanAlanAlanAlanAlan");
    }

    @HandlebarsTest
    @DisplayName("block with complex lookup using nested context")
    void blockWithComplexLookupUsingNestedContext() {
        assertThrows(
                TemplateException.class,
                () -> expectTemplate("{{#goodbyes}}{{text}} cruel {{foo/../name}}! {{/goodbyes}}")
                        .rendersTo(""));
    }

    @HandlebarsTest
    @DisplayName("block with deep nested complex lookup")
    void blockWithDeepNestedComplexLookup() {
        expectTemplate("{{#outer}}Goodbye {{#inner}}cruel {{../sibling}} {{../../omg}}{{/inner}}{{/outer}}")
                .withInput(mapOf(
                        "omg",
                        "OMG!",
                        "outer",
                        List.of(mapOf("sibling", "sad", "inner", List.of(mapOf("text", "goodbye"))))))
                .rendersTo("Goodbye cruel sad OMG!");
    }

    @HandlebarsTest
    @DisplayName("works with cached blocks")
    void worksWithCachedBlocks() {
        expectTemplate("{{#each person}}{{#with .}}{{first}} {{last}}{{/with}}{{/each}}")
                .withInput(mapOf(
                        "person",
                        List.of(mapOf("first", "Alan", "last", "Johnson"), mapOf("first", "Alan", "last", "Johnson"))))
                .rendersTo("Alan JohnsonAlan Johnson");
    }

    @HandlebarsTest
    @DisplayName("inverted sections with unset value")
    void invertedSectionWithUnsetValue() {
        expectTemplate("{{#goodbyes}}{{this}}{{/goodbyes}}{{^goodbyes}}Right On!{{/goodbyes}}")
                .rendersTo("Right On!");
    }

    @HandlebarsTest
    @DisplayName("inverted section with false value")
    void invertedSectionWithFalseValue() {
        expectTemplate("{{#goodbyes}}{{this}}{{/goodbyes}}{{^goodbyes}}Right On!{{/goodbyes}}")
                .withInput(mapOf("goodbyes", false))
                .rendersTo("Right On!");
    }

    @HandlebarsTest
    @DisplayName("inverted section with empty set")
    void invertedSectionWithEmptySet() {
        expectTemplate("{{#goodbyes}}{{this}}{{/goodbyes}}{{^goodbyes}}Right On!{{/goodbyes}}")
                .withInput(mapOf("goodbyes", List.of()))
                .rendersTo("Right On!");
    }

    @HandlebarsTest
    @DisplayName("block inverted sections")
    void blockInvertedSections() {
        expectTemplate("{{#people}}{{name}}{{^}}{{none}}{{/people}}")
                .withInput(mapOf("none", "No people"))
                .rendersTo("No people");
    }

    @HandlebarsTest
    @DisplayName("chained inverted sections")
    void chainedInvertedSections() {
        expectTemplate("{{#people}}{{name}}{{else if none}}{{none}}{{/people}}")
                .withInput(mapOf("none", "No people"))
                .rendersTo("No people");

        expectTemplate("{{#people}}{{name}}{{else if nothere}}fail{{else unless nothere}}{{none}}{{/people}}")
                .withInput(mapOf("none", "No people"))
                .rendersTo("No people");

        expectTemplate("{{#people}}{{name}}{{else if none}}{{none}}{{else}}fail{{/people}}")
                .withInput(mapOf("none", "No people"))
                .rendersTo("No people");
    }

    @HandlebarsTest
    @DisplayName("chained inverted sections with mismatch")
    void chainedInvertedSectionsWithMismatch() {
        assertThrows(
                TemplateException.class,
                () -> expectTemplate("{{#people}}{{name}}{{else if none}}{{none}}{{/if}}")
                        .withInput(mapOf("none", "No people"))
                        .rendersTo("No people"));
    }

    @HandlebarsTest
    @DisplayName("block inverted sections with empty arrays")
    void blockInvertedSectionsWithEmptyArrays() {
        expectTemplate("{{#people}}{{name}}{{^}}{{none}}{{/people}}")
                .withInput(mapOf("none", "No people", "people", List.of()))
                .rendersTo("No people");
    }

    @HandlebarsTest
    @DisplayName("block standalone else sections")
    void blockstandaloneelsesections() {
        expectTemplate("{{#people}}\n{{name}}\n{{^}}\n{{none}}\n{{/people}}\n")
                .withInput(mapOf("none", "No people"))
                .rendersTo("No people\n");

        expectTemplate("{{#none}}\n{{.}}\n{{^}}\n{{none}}\n{{/none}}\n")
                .withInput(mapOf("none", "No people"))
                .rendersTo("No people\n");

        expectTemplate("{{#people}}\n{{name}}\n{{^}}\n{{none}}\n{{/people}}\n")
                .withInput(mapOf("none", "No people"))
                .rendersTo("No people\n");
    }

    @HandlebarsTest
    @DisplayName("block standalone else sections can be disabled")
    void blockstandaloneelsesectionscanbedisabled() {
        expectTemplate("{{#people}}\n{{name}}\n{{^}}\n{{none}}\n{{/people}}\n")
                .withInput(mapOf("none", "No people"))
                .withOption(CompilerOption.IGNORE_STAND_ALONE)
                .rendersTo("\nNo people\n\n");

        expectTemplate("{{#none}}\n{{.}}\n{{^}}\nFail\n{{/none}}\n")
                .withInput(mapOf("none", "No people"))
                .withOption(CompilerOption.IGNORE_STAND_ALONE)
                .rendersTo("\nNo people\n\n");
    }

    @HandlebarsTest
    @DisplayName("block standalone chained else sections")
    void block_standalone_chained_else_sections() {
        expectTemplate("{{#people}}\n{{name}}\n{{else if none}}\n{{none}}\n{{/people}}\n")
                .withInput(mapOf("none", "No people"))
                .rendersTo("No people\n");

        expectTemplate("{{#people}}\n{{name}}\n{{else if none}}\n{{none}}\n{{^}}\n{{/people}}\n")
                .withInput(mapOf("none", "No people"))
                .rendersTo("No people\n");
    }

    @HandlebarsTest
    @DisplayName("iterates over an Iterable that is not a Collection")
    void iteratesOverAnIterableThatIsNotACollection() {
        Iterable<String> items = () -> List.of("a", "b").iterator();
        Iterable<String> none = () -> List.<String>of().iterator();
        expectTemplate("{{#items}}{{@index}}{{.}} {{else}}empty{{/items}}")
                .withInput(mapOf("items", items))
                .rendersTo("0a 1b ");
        expectTemplate("{{#items}}{{.}}{{else}}empty{{/items}}{{^items}}!{{/items}}")
                .withInput(mapOf("items", none))
                .rendersTo("empty!");
    }

    @HandlebarsTest
    @DisplayName("should handle nesting")
    void should_handle_nesting() {
        expectTemplate("{{#data}}\n{{#if true}}\n{{.}}\n{{/if}}\n{{/data}}\nOK.")
                .withInput(mapOf("data", List.of(1, 3, 5)))
                .rendersTo("1\n3\n5\nOK.");
    }

    @HandlebarsTest
    @DisplayName("block with deep recursive lookup lookup")
    void blockwithdeeprecursivelookuplookup() {
        expectTemplate("{{#outer}}Goodbye {{#inner}}cruel {{omg}}{{/inner}}{{/outer}}")
                .withOption(CompilerOption.COMPAT)
                .withInput(mapOf("omg", "OMG!", "outer", List.of(mapOf("inner", List.of(mapOf("text", "goodbye"))))))
                .rendersTo("Goodbye cruel OMG!");
    }

    @HandlebarsTest
    @DisplayName("block with deep recursive pathed lookup")
    void blockwithdeeprecursivepathedlookup() {
        expectTemplate("{{#outer}}Goodbye {{#inner}}cruel {{omg.yes}}{{/inner}}{{/outer}}")
                .withOption(CompilerOption.COMPAT)
                .withInput(mapOf(
                        "omg", mapOf("yes", "OMG!"),
                        "outer", List.of(mapOf("inner", List.of(mapOf("yes", "no", "text", "goodbye"))))))
                .rendersTo("Goodbye cruel OMG!");
    }
}
