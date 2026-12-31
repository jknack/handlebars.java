/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static com.google.common.truth.Truth.assertThat;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.handlebarsjava.helper.CollectionHelpers;
import dev.handlebarsjava.test.HandlebarsTest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

class CollectionHelpersTest {
    @HandlebarsTest
    void iterableHelpers() {
        expectTemplate("{{first items}}|{{last items}}|{{#if (contains items 'b')}}yes{{else}}no{{/if}}")
                .withHelpers(CollectionHelpers.class)
                .withInput(Map.of("items", List.of("a", "b", "c")))
                .rendersTo("a|c|yes");
        expectTemplate("{{first empty}}|{{last empty}}")
                .withHelpers(CollectionHelpers.class)
                .withInput(Map.of("empty", List.of()))
                .rendersTo("|");
    }

    @HandlebarsTest
    void stringHelpers() {
        expectTemplate("{{contains v 'bars'}}|{{contains v 'x'}}|{{contains missing 'x'}}|{{first v}}|{{last v}}")
                .withHelpers(CollectionHelpers.class)
                .withInput(Map.of("v", "Handlebars"))
                .rendersTo("true|false|false|H|s");
    }

    @HandlebarsTest
    void firstAndLastPreserveSurrogatePairs() {
        expectTemplate("{{first v}}|{{last v}}")
                .withHelpers(CollectionHelpers.class)
                .withInput(Map.of("v", "\uD83D\uDE00A\uD83D\uDE00"))
                .rendersTo("\uD83D\uDE00|\uD83D\uDE00");
    }

    @HandlebarsTest
    void firstAndLastOfASingleSupplementaryCharacter() {
        expectTemplate("{{first v}}|{{last v}}")
                .withHelpers(CollectionHelpers.class)
                .withInput(Map.of("v", "\uD83D\uDE00"))
                .rendersTo("\uD83D\uDE00|\uD83D\uDE00");
    }

    @HandlebarsTest
    void firstAndLastOfPlainAndEmptyStrings() {
        expectTemplate("{{first v}}|{{last v}}")
                .withHelpers(CollectionHelpers.class)
                .withInput(Map.of("v", "Handlebars"))
                .rendersTo("H|s");
        expectTemplate("{{first v}}{{last v}}")
                .withHelpers(CollectionHelpers.class)
                .withInput(Map.of("v", ""))
                .rendersTo("");
    }

    @HandlebarsTest
    void containsBlockHelper() {
        expectTemplate("{{#contains items 'b'}}found{{else}}missing{{/contains}}|"
                        + "{{#contains items 'x'}}found{{else}}missing{{/contains}}|"
                        + "{{#contains text 'bars'}}found{{else}}missing{{/contains}}|"
                        + "{{#contains dictionary 'key'}}found{{else}}missing{{/contains}}|"
                        + "{{#contains dictionary 'value'}}found{{else}}missing{{/contains}}")
                .withHelpers(CollectionHelpers.class)
                .withInput(Map.of(
                        "items", List.of("a", "b"),
                        "text", "Handlebars",
                        "dictionary", Map.of("key", "value")))
                .rendersTo("found|missing|found|found|missing");
    }

    @HandlebarsTest
    void containsOnMapsAndSetsThatRejectTheItem() {
        expectTemplate("{{contains dictionary missing}}|{{contains tags missing}}|"
                        + "{{contains sorted missing}}|{{contains sorted 1}}")
                .withHelpers(CollectionHelpers.class)
                .withInput(Map.of(
                        "dictionary", Map.of("key", "value"),
                        "tags", Set.of("a", "b"),
                        "sorted", new TreeSet<>(List.of("a", "b"))))
                .rendersTo("false|false|false|false");
    }

    @HandlebarsTest
    void exceptionCheck() {
        var caught = assertThrows(
                TemplateException.class,
                () -> expectTemplate("{{contains items 'b'}}")
                        .withHelpers(CollectionHelpers.class)
                        .withInput(Map.of("items", new Object()))
                        .rendersTo(""));
        assertThat(caught.getMessage())
                .isEqualTo(
                        "exceptionCheck.hbs:[1,1] {{contains items 'b'}}: expected an Iterable, Map or String, found 'java.lang.Object'");
    }

    @HandlebarsTest
    void mapHelpers() {
        var map = new LinkedHashMap<String, Object>();
        map.put("a", 1);
        map.put("b", 2);
        expectTemplate("{{#each (keys map) as |key|}}{{key}}{{/each}}|"
                        + "{{#each (values map) as |value|}}{{value}}{{/each}}|"
                        + "{{#each (entries map) as |value key|}}{{key}}={{value}};{{/each}}")
                .withHelpers(CollectionHelpers.class)
                .withInput(Map.of("map", map))
                .rendersTo("ab|12|a=1;b=2;");
    }
}
