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
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

public class ConditionalHelperTest {

    @HandlebarsTest
    void testBigDecimalTruthiness() {
        var template = "{{#if value}}yes{{else}}no{{/if}}|{{#unless value}}no{{else}}yes{{/unless}}";

        for (var value : List.of(new BigDecimal("1E-400"), new BigDecimal("-1E-400"), new BigDecimal("0.125"))) {
            expectTemplate(template).withInput(Map.of("value", value)).rendersTo("yes|yes");
        }
        for (var value : List.of(new BigDecimal("0.000"), 0, -0.0d)) {
            expectTemplate(template).withInput(Map.of("value", value)).rendersTo("no|no");
        }

        expectTemplate("{{#if value includeZero=true}}yes{{else}}no{{/if}}")
                .withInput(Map.of("value", new BigDecimal("0.000")))
                .rendersTo("yes");
    }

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
    void testComparisonOfLargeNumbersKeepsPrecision() {
        var template = """
        EQ: {{#eq a b}}Yes{{else}}No{{/eq}}
        NEQ: {{#neq a b}}Yes{{else}}No{{/neq}}
        LT: {{#lt a b}}Yes{{else}}No{{/lt}}
        GT: {{#gt a b}}Yes{{else}}No{{/gt}}\
        """;

        // 2^53 and 2^53 + 1 are the same double
        expectTemplate(template)
                .withInput(Map.of("a", 9007199254740992L, "b", 9007199254740993L))
                .rendersTo("EQ: No\nNEQ: Yes\nLT: Yes\nGT: No");

        expectTemplate(template)
                .withInput(Map.of(
                        "a", new BigInteger("123456789012345678901234567891"),
                        "b", new BigInteger("123456789012345678901234567890")))
                .rendersTo("EQ: No\nNEQ: Yes\nLT: No\nGT: Yes");

        expectTemplate(template)
                .withInput(Map.of("a", new BigDecimal("0.10000000000000000001"), "b", new BigDecimal("0.1")))
                .rendersTo("EQ: No\nNEQ: Yes\nLT: No\nGT: Yes");

        // same value, different scale
        expectTemplate(template)
                .withInput(Map.of("a", new BigDecimal("2.0"), "b", new BigDecimal("2.00")))
                .rendersTo("EQ: Yes\nNEQ: No\nLT: No\nGT: No");

        // mixed number types still compare by value
        expectTemplate(template).withInput(Map.of("a", 2, "b", 2.0d)).rendersTo("EQ: Yes\nNEQ: No\nLT: No\nGT: No");

        // a Number type that isn't Comparable (AtomicLong) still compares by value
        expectTemplate(template)
                .withInput(Map.of("a", new AtomicLong(1), "b", new AtomicLong(2)))
                .rendersTo("EQ: No\nNEQ: Yes\nLT: Yes\nGT: No");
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
