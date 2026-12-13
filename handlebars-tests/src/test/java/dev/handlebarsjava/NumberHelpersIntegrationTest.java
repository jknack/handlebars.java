/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.handlebarsjava.helper.NumberHelpers;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;

class NumberHelpersIntegrationTest {
    private static String render(String template, Object model) {
        var handlebars =
                RuntimeHandlebars.builder().withHelpers(NumberHelpers.class).build();
        return handlebars.render(handlebars.getInlineTemplate(template), model);
    }

    @Test
    void subexpression() {
        assertThat(render("{{#if (even n)}}E{{else}}O{{/if}}", Map.of("n", 4))).isEqualTo("E");
        assertThat(render("{{#if (even n)}}E{{else}}O{{/if}}", Map.of("n", 3))).isEqualTo("O");
        assertThat(render("{{#if (odd n)}}O{{else}}E{{/if}}", Map.of("n", -3L))).isEqualTo("O");
        assertThat(render("{{#if (odd n)}}O{{else}}E{{/if}}", Map.of("n", new BigDecimal("2.0"))))
                .isEqualTo("E");
    }

    @Test
    void block() {
        assertThat(render("{{#even n}}even{{else}}odd{{/even}}", Map.of("n", 2)))
                .isEqualTo("even");
        assertThat(render("{{#even n}}even{{else}}odd{{/even}}", Map.of("n", 1)))
                .isEqualTo("odd");
        assertThat(render("{{#odd n}}odd{{else}}even{{/odd}}", Map.of("n", 1))).isEqualTo("odd");
        assertThat(render("{{#odd n}}odd{{/odd}}", Map.of("n", 2))).isEmpty();
        assertThat(render(
                        "{{#each items}}{{#odd this}}[{{this}}]{{/odd}}{{/each}}",
                        Map.of("items", java.util.List.of(1, 2, 3))))
                .isEqualTo("[1][3]");
    }

    @Test
    void edgeCases() {
        assertThat(render("{{#even n}}y{{else}}n{{/even}}", Map.of())).isEqualTo("n");
        assertThat(render("{{#odd n}}y{{else}}n{{/odd}}", Map.of())).isEqualTo("n");
        assertThatThrownBy(() -> render("{{even n}}", Map.of("n", 1.5)))
                .hasStackTraceContaining("expected an integral number");
    }

    @Test
    void sign() {
        var t = "{{#positive n}}P{{/positive}}{{#negative n}}N{{/negative}}{{#zero n}}Z{{/zero}}";
        assertThat(render(t, Map.of("n", 5))).isEqualTo("P");
        assertThat(render(t, Map.of("n", -2.5))).isEqualTo("N");
        assertThat(render(t, Map.of("n", 0))).isEqualTo("Z");
        assertThat(render(t, Map.of("n", new BigDecimal("0.00")))).isEqualTo("Z");
        assertThat(render(t, Map.of("n", Double.NaN))).isEmpty();
        assertThat(render(t, Map.of())).isEmpty();
        assertThat(render("{{#if (positive n)}}y{{else}}n{{/if}}", Map.of("n", 1)))
                .isEqualTo("y");
        assertThat(render("{{#if (negative n)}}y{{else}}n{{/if}}", Map.of("n", 1)))
                .isEqualTo("n");
        assertThat(render("{{#if (zero n)}}y{{else}}n{{/if}}", Map.of("n", 0))).isEqualTo("y");
    }
}
