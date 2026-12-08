/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.lint;

import static org.assertj.core.api.Assertions.assertThat;

import dev.handlebarsjava.parser.CompilerOption;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LintCoverageTest {
    private static final LintConfig HELPERS =
            LintConfig.builder().knownHelpers(Set.of("shout")).build();

    private static List<String> rules(LintConfig config, String source) {
        return new Linter(config)
                .lint("t.hbs", source).stream().map(Diagnostic::rule).toList();
    }

    @Test
    void builderOptionsDelimitersAndCustomRules() {
        var seen = new java.util.ArrayList<String>();
        LintRule custom = new LintRule() {
            @Override
            public String id() {
                return "custom";
            }

            @Override
            public Severity defaultSeverity() {
                return Severity.WARNING;
            }

            @Override
            public void check(Context context, Reporter reporter) {
                seen.add(context.source());
                reporter.report(context.document().nodes().getFirst().span(), "hello");
            }
        };
        var config = LintConfig.builder()
                .options(Set.of(CompilerOption.GENERATE_AST))
                .delimiters("<%", "%>")
                .rules(List.of(custom))
                .build();
        assertThat(config.options()).containsExactly(CompilerOption.GENERATE_AST);
        assertThat(config.startDelimiter()).isEqualTo("<%");
        assertThat(config.endDelimiter()).isEqualTo("%>");
        assertThat(config.rules()).containsExactly(custom);
        assertThat(config.knownHelpers()).isEmpty();
        assertThat(new Linter(config).lint("t.hbs", "<%x%>")).singleElement().satisfies(d -> {
            assertThat(d.rule()).isEqualTo("custom");
            assertThat(d.message()).isEqualTo("hello");
        });
        assertThat(seen).containsExactly("<%x%>");
    }

    @Test
    void jsonEscapesEveryControlCharacter() {
        var message = "q\" b\\ n\n r\r t\t c\u0001";
        var found = List.of(
                new Diagnostic("a.hbs", "r", Severity.ERROR, message, 1, 1),
                new Diagnostic("b.hbs", "r", Severity.WARNING, "ok", 2, 2));
        assertThat(Reports.json(found))
                .contains("q\\\" b\\\\ n\\n r\\r t\\t c\\u0001")
                .contains("},\n  {\"template\":\"b.hbs\"")
                .endsWith("\n]");
    }

    @Test
    void unknownHelperEdgeCases() {
        assertThat(rules(HELPERS, "{{{{raw}}}}{{whisper a}}{{{{/raw}}}}")).isEmpty();
        assertThat(rules(HELPERS, "{{whisper}}")).isEmpty();
        assertThat(rules(HELPERS, "{{#whisper}}x{{/whisper}}")).isEmpty();
        assertThat(rules(HELPERS, "{{#*decorate a}}x{{/decorate}}")).isEmpty();
        assertThat(rules(HELPERS, "{{^whisper a}}x{{/whisper}}")).containsExactly("unknown-helper");
        assertThat(rules(HELPERS, "{{#if a}}x{{else whisper}}y{{/if}}")).isEmpty();
        assertThat(rules(HELPERS, "{{#if a}}x{{else}}y{{/if}}")).isEmpty();
        assertThat(rules(HELPERS, "{{@root.x a}}")).isEmpty();
        assertThat(rules(HELPERS, "{{@index a}}")).isEmpty();
        assertThat(rules(HELPERS, "{{[odd name] a}}")).isEmpty();
        assertThat(rules(HELPERS, "{{a.b c}}")).isEmpty();
        assertThat(rules(HELPERS, "{{#each xs as |fn|}}{{fn a}}{{/each}}")).isEmpty();
        assertThat(rules(HELPERS, "{{shout a}}{{helperMissing a}}{{fragment 'x'}}"))
                .isEmpty();
    }

    @Test
    void duplicateInlinePartialEdgeCases() {
        assertThat(rules(
                        LintConfig.defaults(),
                        "{{#> layout}}{{#*inline \"a\"}}1{{/inline}}{{#*inline \"a\"}}2{{/inline}}{{/layout}}"))
                .containsExactly("duplicate-inline-partial");
        assertThat(rules(
                        LintConfig.defaults(),
                        "{{#if x}}y{{else}}{{#*inline \"a\"}}1{{/inline}}{{#*inline \"a\"}}2{{/inline}}{{/if}}"))
                .containsExactly("duplicate-inline-partial");
        assertThat(rules(
                        LintConfig.defaults(),
                        "{{#*other \"a\"}}1{{/other}}{{#*other \"a\"}}2{{/other}}"
                                + "{{#*inline \"a\"}}1{{/inline}}{{#*inline \"b\"}}2{{/inline}}"))
                .isEmpty();
        assertThat(rules(LintConfig.defaults(), "{{#if a}}1{{/if}}{{#if a}}1{{/if}}"))
                .isEmpty();
    }

    @Test
    void unusedBlockParamEdgeCases() {
        assertThat(rules(LintConfig.defaults(), "{{#each xs as |x|}}{{[x]}}{{/each}}"))
                .isEmpty();
        assertThat(rules(LintConfig.defaults(), "{{#each xs as |x|}}{{this}}{{.}}{{../x}}{{/each}}"))
                .containsExactly("unused-block-param");
        assertThat(rules(LintConfig.defaults(), "{{#each xs as |x|}}{{x}}{{else}}no{{/each}}"))
                .isEmpty();
        assertThat(rules(LintConfig.defaults(), "{{#if a as |x|}}y{{else if b as |z|}}{{z}}{{/if}}"))
                .containsExactly("unused-block-param");
    }

    @Test
    void lintFileAndDirectoriesWithDefaultExtensions(@TempDir Path root) throws IOException {
        var bad = "{{#each xs as |x|}}y{{/each}}";
        Files.writeString(root.resolve("a.hbs.html"), bad);
        Files.writeString(root.resolve("b.hbs"), bad);
        Files.writeString(root.resolve("c.txt"), bad);
        Files.writeString(root.resolve("d.hbs5"), bad);
        var linter = new Linter(LintConfig.defaults());
        assertThat(linter.lintDirectory(root)).extracting(Diagnostic::template).containsExactly("a.hbs.html", "b.hbs");
        assertThat(linter.lintFile(root, root.resolve("d.hbs5"))).hasSize(1);
    }

    @Test
    void lintDirectoryUsesConfiguredExtensions(@TempDir Path root) throws IOException {
        var bad = "{{#each xs as |x|}}y{{/each}}";
        Files.writeString(root.resolve("a.hbs"), bad);
        Files.writeString(root.resolve("b.mustache"), bad);
        Files.writeString(root.resolve("c.hbs5"), bad);
        var config = LintConfig.builder()
                .extensions(dev.handlebarsjava.parser.TemplateExtensions.of("mustache", ".hbs5"))
                .build();
        assertThat(new Linter(config).lintDirectory(root))
                .extracting(Diagnostic::template)
                .containsExactly("b.mustache", "c.hbs5");
    }

    @Test
    void syntaxErrorsHaveCleanMessages() {
        for (var source : List.of("{{#if a}}x", "{{foo", "{{/if}}", "{{a b=}}", "{{> }}", "{{#each as |}}x{{/each}}")) {
            var found = new Linter(LintConfig.defaults()).lint("t.hbs", source);
            assertThat(found).singleElement().satisfies(d -> {
                assertThat(d.rule()).isEqualTo("syntax");
                assertThat(d.message()).doesNotContain("\n").doesNotStartWith("t.hbs");
            });
        }
    }

    @Test
    void oddCallShapes() {
        for (var source : List.of(
                "{{(whisper a) b}}",
                "{{\"str\" a}}",
                "{{#*inline}}x{{/inline}}",
                "{{#*inline a}}x{{/inline}}",
                "{{#*inline a}}x{{/inline}}{{#*inline a}}y{{/inline}}",
                "{{#*(x) \"a\"}}x{{/x}}",
                "{{#each xs as |[x]|}}{{x}}{{/each}}",
                "{{#each xs as |x|}}{{[x}}{{/each}}",
                "{{this a}}{{. a}}{{a.b a}}{{whisper.x a}}{{(this a)}}{{(. a)}}{{(@root a)}}{{(shout a)}}",
                "{{#this a}}x{{/this}}{{#. a}}x{{/.}}{{#@root a}}x{{/@root}}{{#a.b c}}x{{/a.b}}",
                "{{#if a}}x{{else this}}y{{else}}{{/if}}")) {
            rules(HELPERS, source);
            rules(LintConfig.defaults(), source);
        }
    }
}
