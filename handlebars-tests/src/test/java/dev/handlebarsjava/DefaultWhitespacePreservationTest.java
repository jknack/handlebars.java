/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;

import dev.handlebarsjava.test.HandlebarsTest;
import java.util.Map;

public class DefaultWhitespacePreservationTest {

    @HandlebarsTest
    public void testVariableWhitespaceRetention() {
        expectTemplate("""
            Name:\s
              {{name}} \s
            End\
            """).withInput(Map.of("name", "Luke")).rendersTo("""
            Name:\s
              Luke \s
            End\
            """);
    }

    @HandlebarsTest
    public void testEmptyVariableWhitespaceRetention() {
        expectTemplate("""
            [
              {{missing}} \s
            ]\
            """).rendersTo("""
            [
               \s
            ]\
            """);
    }

    @HandlebarsTest
    public void testInlineBlockHelperTruthyWhitespace() {
        expectTemplate("""
            <ul>
              Prefix {{#if jedi}}
                <li>Master</li>
              {{/if}} Suffix
            </ul>\
            """).withInput(Map.of("jedi", true)).rendersTo("""
            <ul>
              Prefix\s
                <li>Master</li>
               Suffix
            </ul>\
            """);
    }

    @HandlebarsTest
    public void testInlineBlockHelperFalsyWhitespace() {
        expectTemplate("""
            <div>
              Prefix {{#if jedi}}
                <span>Light</span>
              {{else}} Middle Text
                <span>Dark</span>
              {{/if}} Suffix
            </div>\
            """).withInput(Map.of("jedi", false)).rendersTo("""
            <div>
              Prefix  Middle Text
                <span>Dark</span>
               Suffix
            </div>\
            """);
    }

    @HandlebarsTest
    public void testInlineHelperWhitespace() throws Exception {
        expectTemplate("Status:   {{translate 'ready'}}   \n")
                .withHelper("translate", (options) -> {
                    if ("ready".equals(options.argument(0))) return "Standing By";
                    return "Unknown";
                })
                .rendersTo("Status:   Standing By   \n");
    }

    @HandlebarsTest
    public void testWhitespaceControlInElseChain() {
        var input = Map.of("yes", true);
        expectTemplate("{{#if no}}a{{else if yes}} b {{~/if}}|")
                .withInput(input)
                .rendersTo(" b|");
        expectTemplate("{{#if no}}a{{else if yes}} b {{~else}} c {{/if}}|")
                .withInput(input)
                .rendersTo(" b|");
        expectTemplate("{{#if no}}a{{else if no}} b {{else~}} c {{~/if}}|")
                .withInput(input)
                .rendersTo("c|");
    }

    @HandlebarsTest
    public void testWhitespaceControlInPartialBlocks() {
        expectTemplate("{{#> layout~}} a {{~/layout}} |")
                .withPartial("layout", "[{{> @partial-block}}]")
                .rendersTo("[a] |");
        expectTemplate("{{#> layout}} a {{/layout~}} |")
                .withPartial("layout", "[{{> @partial-block}}]")
                .rendersTo("[ a ]|");
        expectTemplate("{{#*inline 'item'~}} a {{~/inline~}} |[{{> item}}]").rendersTo("|[a]");
    }

    @HandlebarsTest
    public void testIndentedPartialBlockFallback() {
        expectTemplate("<div>\n  {{#> missing}}\n  a\n  b\n  {{/missing}}\n</div>\n")
                .rendersTo("<div>\n  a\n  b\n</div>\n");
        expectTemplate("<div>\n\t{{#> missing}}\n\ta\n\tb\n\t{{/missing}}\n</div>\n")
                .rendersTo("<div>\n\ta\n\tb\n</div>\n");
    }

    @HandlebarsTest
    public void testIndentedPartialBlockWithPartial() {
        expectTemplate("<div>\n  {{#> lines}}\n  unused\n  {{/lines}}\n</div>\n")
                .withPartial("lines", "a\nb\n")
                .rendersTo("<div>\na\nb\n</div>\n");
        expectTemplate("<div>\n  {{#> layout}}\n  body\n  {{/layout}}\n</div>\n")
                .withPartial("layout", "<i>\n{{> @partial-block}}</i>\n")
                .rendersTo("<div>\n<i>\n  body\n</i>\n</div>\n");
    }

    @HandlebarsTest
    public void testPartialBlockKeepsIndentWhenNotAloneOnLine() {
        expectTemplate("  {{#> one}} {{#if t}}\n  x\n  {{/if}}\n  {{/one}}\n")
                .withInput(Map.of("t", true))
                .withPartial("one", "P")
                .rendersTo("  P");
        expectTemplate("  {{#> one}}{{! c }}\n  x\n  {{/one}}\n")
                .withPartial("one", "P")
                .rendersTo("  P");
    }
}
