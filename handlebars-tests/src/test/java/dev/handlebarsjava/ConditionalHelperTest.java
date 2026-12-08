/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.Handlebars.Utils.mapOf;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.handlebarsjava.test.HandlebarsTest;
import java.util.List;
import java.util.Map;

public class ConditionalHelperTest {

    @HandlebarsTest
    void testEqualityOperators() {
        var template = """
        EQ: {{#eq val1 val2}}Yes{{else}}No{{/eq}}
        NEQ: {{#neq val1 val2}}Yes{{else}}No{{/neq}}\
        """;
        expectTemplate(template)
                .withInput(Map.of("val1", "Admin", "val2", "Admin"))
                .rendersTo("EQ: Yes\nNEQ: No");

        assertThrows(
                TemplateException.class,
                () -> expectTemplate(template)
                        .withInput(Map.of("val1", 100, "val2", "100"))
                        .rendersTo(""));

        expectTemplate(template).withInput(Map.of("val1", "Admin")).rendersTo("EQ: No\nNEQ: Yes");
    }

    @HandlebarsTest
    void testRelationalOperators() {
        var template = """
        LT: {{#lt a b}}Yes{{else}}No{{/lt}}
        GT: {{#gt a b}}Yes{{else}}No{{/gt}}\
        """;

        // a < b
        expectTemplate(template).withInput(Map.of("a", 10, "b", 50)).rendersTo("LT: Yes\nGT: No");

        // a > b
        expectTemplate(template).withInput(Map.of("a", 100, "b", 50)).rendersTo("LT: No\nGT: Yes");

        expectTemplate(template).withInput(Map.of("a", 50, "b", 50)).rendersTo("LT: No\nGT: No");

        var inclusiveTemplate = """
        LTE: {{#lte a b}}Yes{{else}}No{{/lte}}
        GTE: {{#gte a b}}Yes{{else}}No{{/gte}}\
        """;

        expectTemplate(inclusiveTemplate).withInput(Map.of("a", 50, "b", 50)).rendersTo("LTE: Yes\nGTE: Yes");

        // a < b (LTE true, GTE false)
        expectTemplate(inclusiveTemplate).withInput(Map.of("a", 10, "b", 50)).rendersTo("LTE: Yes\nGTE: No");
    }

    @HandlebarsTest
    void testLogicalOperators() {
        var template = """
        AND: {{#and a b}}Both{{else}}Not Both{{/and}}
        OR: {{#or a b}}Either{{else}}Neither{{/or}}
        NOT: {{#not c}}Falsy{{else}}Truthy{{/not}}\
        """;

        expectTemplate(template)
                .withInput(mapOf("a", true, "b", "Some String", "c", List.of()))
                .rendersTo("AND: Both\nOR: Either\nNOT: Falsy");

        expectTemplate(template)
                .withInput(mapOf("a", false, "c", List.of("Item 1")))
                .rendersTo("AND: Not Both\nOR: Neither\nNOT: Truthy");
    }

    public record PlayerStats(int score, String rank, boolean active) {}

    @HandlebarsTest
    void testStaticTypedConditionals() {
        var template = """
        {{@model dev.handlebarsjava.ConditionalHelperTest$PlayerStats}}
        {{#gt score 1000}}High Score!{{else}}Keep Trying!{{/gt}}
        {{#eq rank "Diamond"}}Top Tier!{{/eq}}
        {{#and active score}}Playing currently{{/and}}
        {{#not active}}Offline{{/not}}\
        """;

        expectTemplate(template)
                .withInput(new PlayerStats(1500, "Diamond", true))
                .rendersTo("""
            High Score!
            Top Tier!
            Playing currently
            """);

        expectTemplate(template)
                .withInput(new PlayerStats(500, "Bronze", false))
                .rendersTo("""
            Keep Trying!


            Offline\
            """);
    }
}
