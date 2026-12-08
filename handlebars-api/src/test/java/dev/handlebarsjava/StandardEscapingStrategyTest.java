/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class StandardEscapingStrategyTest {
    private static String esc(StandardEscapingStrategy s, CharSequence v) {
        return String.valueOf(s.escape(v));
    }

    @Test
    void nullEmptyAndNone() {
        for (var s : StandardEscapingStrategy.values()) {
            assertThat(s.escape(null)).isNull();
            assertThat(esc(s, "")).isEmpty();
            assertThat(esc(s, "plain")).isEqualTo("plain");
        }
        assertThat(esc(StandardEscapingStrategy.NONE, "<&>")).isEqualTo("<&>");
    }

    @Test
    void html() {
        var html = StandardEscapingStrategy.HTML;
        assertThat(esc(html, "&<>\"'`=x")).isEqualTo("&amp;&lt;&gt;&quot;&#x27;&#x60;&#x3D;x");
        assertThat(esc(html, new StringBuilder("a<b&c"))).isEqualTo("a&lt;b&amp;c");
        assertThat(esc(html, new StringBuilder("abc"))).isEqualTo("abc");
        assertThat(esc(html, "a=b<c")).isEqualTo("a&#x3D;b&lt;c");
    }

    @Test
    void java() {
        var java = StandardEscapingStrategy.JAVA;
        assertThat(esc(java, "\b\n\t\f\r\\\"'\u0001x")).isEqualTo("\\b\\n\\t\\f\\r\\\\\\\"\\'\\u0001x");
        assertThat(esc(java, "a\u0001")).isEqualTo("a\\u0001");
    }

    @Test
    void json() {
        var json = StandardEscapingStrategy.JSON;
        assertThat(esc(json, "\"\\/\b\n\t\f\r\u001fx")).isEqualTo("\\\"\\\\\\/\\b\\n\\t\\f\\r\\u001fx");
    }

    @Test
    void js() {
        var js = StandardEscapingStrategy.JS;
        assertThat(esc(js, "\b\n\t\f\r\\/\"'`$<>&\u2028\u2029\u0001x"))
                .isEqualTo("\\b\\n\\t\\f\\r\\\\\\/\\u0022\\u0027\\u0060\\u0024\\u003c\\u003e\\u0026\\u2028\\u2029"
                        + "\\u0001x");
    }

    @Test
    void csv() {
        var csv = StandardEscapingStrategy.CSV;
        assertThat(esc(csv, "a,b")).isEqualTo("\"a,b\"");
        assertThat(esc(csv, "a\"b")).isEqualTo("\"a\"\"b\"");
        assertThat(esc(csv, "a\nb")).isEqualTo("\"a\nb\"");
        assertThat(esc(csv, "a\rb")).isEqualTo("\"a\rb\"");
        assertThat(esc(csv, "ab")).isEqualTo("ab");
        assertThat(csv.escape((CharSequence) null)).isNull();
        assertThat(csv.escape("")).isEqualTo("");
    }
}
