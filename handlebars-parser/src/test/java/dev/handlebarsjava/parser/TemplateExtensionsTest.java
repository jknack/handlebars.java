/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.parser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class TemplateExtensionsTest {
    @Test
    void defaultsToHbsAndHbsHtml() {
        assertThat(TemplateExtensions.DEFAULT.values()).containsExactly(".hbs", ".hbs.html");
        assertThat(TemplateExtensions.parse(null)).isEqualTo(TemplateExtensions.DEFAULT);
        assertThat(TemplateExtensions.parse("  ")).isEqualTo(TemplateExtensions.DEFAULT);
        assertThat(TemplateExtensions.DEFAULT.matches("a.hbs5")).isFalse();
    }

    @Test
    void addsTheLeadingDotAndRemovesDuplicates() {
        assertThat(TemplateExtensions.of("hbs", ".hbs", " .html ").values()).containsExactly(".hbs", ".html");
        assertThat(TemplateExtensions.parse("mustache, ,.hbs,").values()).containsExactly(".mustache", ".hbs");
        assertThat(TemplateExtensions.of(List.of("x")).toString()).isEqualTo(".x");
    }

    @Test
    void stripsTheLongestMatchingExtension() {
        var extensions = TemplateExtensions.of(".html", ".hbs.html");
        assertThat(extensions.strip("a.hbs.html")).isEqualTo("a");
        assertThat(extensions.strip("a.html")).isEqualTo("a");
        assertThat(extensions.strip("a.txt")).isEqualTo("a.txt");
        assertThat(extensions.matches("a.hbs.html")).isTrue();
        assertThat(extensions.matches("a.txt")).isFalse();
    }

    @Test
    void rejectsInvalidExtensions() {
        assertThatThrownBy(() -> TemplateExtensions.of(List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TemplateExtensions.of(".")).hasMessageContaining("Invalid template extension");
        assertThatThrownBy(() -> TemplateExtensions.of("a/b")).hasMessageContaining("a/b");
        assertThatThrownBy(() -> TemplateExtensions.of("a\\b")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void comparesByValue() {
        assertThat(TemplateExtensions.of("hbs"))
                .isEqualTo(TemplateExtensions.of(".hbs"))
                .hasSameHashCodeAs(TemplateExtensions.of(".hbs"));
        assertThat(TemplateExtensions.of("hbs"))
                .isNotEqualTo(TemplateExtensions.of("html"))
                .isNotEqualTo("hbs");
    }
}
