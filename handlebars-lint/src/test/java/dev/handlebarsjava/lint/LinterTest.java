/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.lint;

import static org.assertj.core.api.Assertions.*;

import dev.handlebarsjava.parser.TemplatePolicy;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LinterTest {
    private static final LintConfig WITH_HELPERS =
            LintConfig.builder().knownHelpers(Set.of("shout")).build();

    private static List<String> rules(LintConfig config, String source) {
        return new Linter(config)
                .lint("t.hbs", source).stream().map(Diagnostic::rule).toList();
    }

    @Test
    void cleanTemplateHasNoFindings() {
        assertThat(new Linter(WITH_HELPERS).lint("t.hbs", "{{#each items as |item|}}{{shout item.name}}{{/each}}"))
                .isEmpty();
    }

    @Test
    void reportsUnknownHelpersWithLocation() {
        var found = new Linter(WITH_HELPERS).lint("t.hbs", "ok\n  {{whisper name}}");
        assertThat(found).singleElement().satisfies(d -> {
            assertThat(d.rule()).isEqualTo("unknown-helper");
            assertThat(d.severity()).isEqualTo(Severity.ERROR);
            assertThat(d.message()).contains("whisper");
            assertThat(d.line()).isEqualTo(2);
            assertThat(d.column()).isEqualTo(5);
        });
        assertThat(rules(WITH_HELPERS, "{{#whisper a}}x{{/whisper}}")).containsExactly("unknown-helper");
        assertThat(rules(WITH_HELPERS, "{{shout (whisper a)}}")).containsExactly("unknown-helper");
        assertThat(rules(WITH_HELPERS, "{{#if a}}x{{else whisper b}}y{{/if}}")).containsExactly("unknown-helper");
    }

    @Test
    void doesNotReportPropertiesSectionsOrMethods() {
        assertThat(rules(WITH_HELPERS, "{{name}} {{#items}}{{.}}{{/items}} {{user.getName a}} {{this.x a}}"))
                .isEmpty();
    }

    @Test
    void skipsUnknownHelperRuleWithoutHelperList() {
        assertThat(rules(LintConfig.defaults(), "{{whisper name}}")).isEmpty();
    }

    @Test
    void reportsDuplicateInlinePartialsInTheSameScopeOnly() {
        assertThat(rules(LintConfig.defaults(), "{{#*inline \"a\"}}1{{/inline}}{{#*inline \"a\"}}2{{/inline}}"))
                .containsExactly("duplicate-inline-partial");
        assertThat(rules(
                        LintConfig.defaults(),
                        "{{#*inline \"a\"}}1{{/inline}}{{#if x}}{{#*inline \"a\"}}2{{/inline}}{{/if}}"))
                .isEmpty();
    }

    @Test
    void reportsUnusedBlockParams() {
        var found = new Linter(LintConfig.defaults())
                .lint("t.hbs", "{{#each items as |item index|}}{{item.name}}{{/each}}");
        assertThat(found).singleElement().satisfies(d -> {
            assertThat(d.rule()).isEqualTo("unused-block-param");
            assertThat(d.severity()).isEqualTo(Severity.WARNING);
            assertThat(d.message()).contains("index");
        });
        assertThat(rules(LintConfig.defaults(), "{{#each items as |item|}}{{#if item.ok}}x{{/if}}{{/each}}"))
                .isEmpty();
        assertThat(rules(LintConfig.defaults(), "{{#each items as |item|}}x{{/each}}"))
                .containsExactly("unused-block-param");
    }

    @Test
    void reportsSyntaxAndPolicyErrors() {
        var syntax = new Linter(LintConfig.defaults()).lint("t.hbs", "{{#if}}x{{/if}}");
        assertThat(syntax).singleElement().satisfies(d -> {
            assertThat(d.rule()).isEqualTo("syntax");
            assertThat(d.severity()).isEqualTo(Severity.ERROR);
        });
        var policy = LintConfig.builder().policy(TemplatePolicy.placeholders()).build();
        assertThat(new Linter(policy).lint("t.hbs", "{{> p}}")).singleElement().satisfies(d -> {
            assertThat(d.rule()).isEqualTo("policy");
            assertThat(d.message()).contains("Partials are not allowed");
        });
    }

    @Test
    void rulesCanBeDisabledOrReclassified() {
        var disabled = LintConfig.builder().disable("unused-block-param").build();
        assertThat(rules(disabled, "{{#each xs as |x|}}y{{/each}}")).isEmpty();
        var strict = LintConfig.builder()
                .severity("unused-block-param", Severity.ERROR)
                .build();
        assertThat(new Linter(strict)
                        .lint("t.hbs", "{{#each xs as |x|}}y{{/each}}")
                        .getFirst()
                        .severity())
                .isEqualTo(Severity.ERROR);
    }

    @Test
    void lintsDirectoriesWithRelativeNames(@TempDir Path root) throws IOException {
        Files.createDirectories(root.resolve("pages"));
        Files.writeString(root.resolve("pages/a.hbs"), "{{#each xs as |x|}}y{{/each}}");
        Files.writeString(root.resolve("b.hbs"), "fine");
        Files.writeString(root.resolve("ignored.txt"), "{{#each xs as |x|}}y{{/each}}");
        assertThat(new Linter(LintConfig.defaults()).lintDirectory(root))
                .extracting(Diagnostic::template)
                .containsExactly("pages/a.hbs");
    }

    @Test
    void rendersTextAndJson() {
        var found = List.of(new Diagnostic("a.hbs", "unused-block-param", Severity.WARNING, "say \"hi\"", 2, 3));
        assertThat(Reports.text(found)).isEqualTo("a.hbs:2:3: warning [unused-block-param] say \"hi\"\n");
        assertThat(Reports.json(found))
                .contains("\"template\":\"a.hbs\"", "\"message\":\"say \\\"hi\\\"\"", "\"line\":2");
        assertThat(Reports.json(List.of())).isEqualTo("[]");
    }

    @Test
    void severityNamesDoNotDependOnDefaultLocale() {
        var defaultLocale = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        try {
            var found = List.of(new Diagnostic("a.hbs", "unused-block-param", Severity.WARNING, "unused", 2, 3));
            assertThat(Reports.text(found)).isEqualTo("a.hbs:2:3: warning [unused-block-param] unused\n");
            assertThat(Reports.json(found)).contains("\"severity\":\"warning\"");
        } finally {
            Locale.setDefault(defaultLocale);
        }
    }
}
