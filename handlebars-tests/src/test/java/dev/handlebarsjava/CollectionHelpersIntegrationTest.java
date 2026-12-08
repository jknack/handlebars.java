/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static org.assertj.core.api.Assertions.assertThat;

import dev.handlebarsjava.helper.CollectionHelpers;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CollectionHelpersIntegrationTest {
    private static String render(String template, Object model) {
        var handlebars =
                RuntimeHandlebars.builder().withHelper(CollectionHelpers.class).build();
        return handlebars.render(handlebars.getInlineTemplate(template), model);
    }

    @Test
    void iterableHelpers() {
        assertThat(render(
                        "{{first items}}|{{last items}}|{{#if (contains items 'b')}}yes{{else}}no{{/if}}",
                        Map.of("items", List.of("a", "b", "c"))))
                .isEqualTo("a|c|yes");
        assertThat(render("{{first empty}}|{{last empty}}", Map.of("empty", List.of())))
                .isEqualTo("|");
    }

    @Test
    void mapHelpers() {
        var map = new LinkedHashMap<String, Object>();
        map.put("a", 1);
        map.put("b", 2);
        assertThat(render(
                        "{{#each (keys map) as |key|}}{{key}}{{/each}}|"
                                + "{{#each (values map) as |value|}}{{value}}{{/each}}|"
                                + "{{#each (entries map) as |value key|}}{{key}}={{value}};{{/each}}",
                        Map.of("map", map)))
                .isEqualTo("ab|12|a=1;b=2;");
    }
}
