/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.Handlebars.Utils.mapOf;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.handlebarsjava.test.HandlebarsTest;
import java.util.List;
import java.util.Map;

public class LookupTest {

    @HandlebarsTest
    public void shouldResolveArrayLookup() {
        expectTemplate("{{lookup array 1}}")
                .withInput(Map.of("array", List.of(4, 5, 6)))
                .rendersTo("5");
    }

    @HandlebarsTest
    public void shouldNotWrapAroundLargeIndexes() {
        // 4294967296 is 0 as an int
        for (var items : List.of(List.of("a", "b"), new String[] {"a", "b"}, new int[] {1, 2})) {
            expectTemplate("[{{lookup items 4294967296}}{{items.[4294967297]}}{{lookup items 2147483648}}]")
                    .withInput(Map.of("items", items))
                    .rendersTo("[]");
        }
    }

    @HandlebarsTest
    public void shouldNotFailOnMissHit() {
        expectTemplate("{{lookup . bar}}").withInput(null).rendersTo("");
        expectTemplate("{{lookup . bar}}").withInput(Map.of()).rendersTo("");
    }

    @HandlebarsTest
    public void shouldResolveReference() {
        expectTemplate("{{lookup . bar}}")
                .withInput(Map.of("bar", "a", "a", "b"))
                .rendersTo("b");
    }

    @HandlebarsTest
    public void shouldLookupDottedLiterals() {
        expectTemplate("{{lookup . \"foo.js\"}}")
                .withInput(mapOf("foo.js", "x"))
                .rendersTo("x");
        expectTemplate("{{lookup . [foo.js]}}").withInput(mapOf("foo.js", "x")).rendersTo("");
    }

    @HandlebarsTest
    public void badUsage() {
        assertThat(assertThrows(
                                TemplateException.class,
                                () -> expectTemplate("{{lookup}}").preparesSuccessfully())
                        .getMessage())
                .isEqualTo("""
                        badUsage.hbs:[1,2]: '#lookup' requires exactly two arguments:
                           1 | {{lookup}}
                             |   ^^^^^^\
                        """);

        assertThat(assertThrows(
                                TemplateException.class,
                                () -> expectTemplate("{{lookup . }}").preparesSuccessfully())
                        .getMessage())
                .isEqualTo("""
                        badUsage.hbs:[1,2]: '#lookup' requires exactly two arguments:
                           1 | {{lookup . }}
                             |   ^^^^^^\
                        """);
    }
}
