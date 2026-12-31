/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.handlebarsjava.test.HandlebarsTest;
import java.util.List;
import java.util.Map;

public class SharedParserSemanticsTest {
    @HandlebarsTest
    void preservesBracketedDecimalAndExplicitContextPaths() {
        expectTemplate("{{values.1.25.name}}/{{values.[a.b/c]}}/{{[this]}}/{{./name}}")
                .withInput(Map.of(
                        "values", Map.of("1.25", Map.of("name", "decimal"), "a.b/c", "bracket"),
                        "this", "key",
                        "name", "context"))
                .withHelper("name", o -> "helper")
                .rendersTo("decimal/bracket/key/context");
        expectTemplate("{{#with child}}{{../this.name}}/{{@root.name}}{{/with}}")
                .withInput(Map.of("name", "parent", "child", Map.of("name", "child")))
                .rendersTo("parent/parent");
    }

    @HandlebarsTest
    void resolvesIndexesOfNamesEndingInADigit() {
        expectTemplate("{{line1.0}}/{{order.line2.1.sku}}/{{#each h1.0}}{{this}}{{/each}}")
                .withInput(Map.of(
                        "line1", List.of("a", "b"),
                        "order", Map.of("line2", List.of(Map.of("sku", "x"), Map.of("sku", "y"))),
                        "h1", List.of(List.of(1, 2))))
                .rendersTo("a/y/12");
    }

    @HandlebarsTest
    void decodesEscapesForArgumentsFragmentsAndInlinePartials() {
        expectTemplate("{{{echo 'a\\nb\\t\\\\\\'\\\"\\q'}}}")
                .withHelper("echo", o -> o.argument(0))
                .rendersTo("a\nb\t\\'\"\\q");
        expectTemplate("{{#fragment 'a\\'b'}}fragment{{/fragment}}")
                .withFragment("a'b")
                .rendersTo("fragment");
        expectTemplate("{{#*inline 'a\\'b'}}inline{{/inline}}{{> \"a'b\"}}").rendersTo("inline");
    }

    @HandlebarsTest
    void sharesNumericLiteralValues() {
        expectTemplate("{{echo 0010}}/{{echo 2147483648}}/{{echo 9223372036854775808}}/{{echo .5}}/{{echo -.5}}")
                .withHelper("echo", o -> o.argument(0))
                .rendersTo("10/2147483648/9223372036854775808/0.5/-0.5");
    }

    @Helper.Provider
    public static class PartialHelpers {
        public static String card() {
            return "card";
        }
    }

    @HandlebarsTest
    void sharesDynamicPartialExpressionsAndTheirDiagnostics() {
        expectTemplate("{{> (choose name suffix='!')}}")
                .withHelper("choose", o -> o.argument(0) + o.hash("suffix").toString())
                .withInput(Map.of("name", "card"))
                .withPartial("card!", "chosen")
                .rendersTo("chosen");
        expectTemplate("{{> (card)}}")
                .withHelpers(PartialHelpers.class)
                .withPartial("card", "known helper")
                .rendersTo("known helper");
        assertThatThrownBy(() ->
                        expectTemplate("before\n  {{> (choose (this bad))}}").preparesSuccessfully())
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("sharesDynamicPartialExpressionsAndTheirDiagnostics.hbs:[2,20]: "
                        + "Cannot pass arguments to context reference 'this'");
    }
}
