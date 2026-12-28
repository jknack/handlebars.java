/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.parser;

import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Parse time has to grow with the template, not with its square. The limit is deliberately generous. */
public class LargeTemplateParseTest {

    @Test
    public void manyLines() {
        parse("<li>{{item}}</li>\n{{#if a}}\n  b\n{{else}}\n  c\n{{/if}}\n".repeat(15_000));
    }

    @Test
    public void oneLongLine() {
        parse("{{a}} ".repeat(80_000));
    }

    @Test
    public void adjacentComments() {
        parse("{{!x}}".repeat(160_000));
    }

    @Test
    public void commentsSeparatedByWhitespace() {
        parse(" \t{{!x}}".repeat(100_000));
    }

    @Test
    public void adjacentEmptyBlocks() {
        parse("{{#if x}}{{/if}}".repeat(60_000));
    }

    private static void parse(String template) {
        assertTimeoutPreemptively(
                Duration.ofSeconds(30), () -> new HandlebarsParser().parse("large.hbs", template, Set.of()));
    }
}
