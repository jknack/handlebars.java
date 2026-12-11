/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.runtime;

import static org.assertj.core.api.Assertions.*;

import dev.handlebarsjava.BuiltinHelper;
import dev.handlebarsjava.Options;
import dev.handlebarsjava.TemplateException;
import dev.handlebarsjava.parser.TemplatePolicy;
import dev.handlebarsjava.parser.TemplatePolicy.Feature;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class TemplatePolicyTest {

    public static class Model {
        public String name = "Ada";

        public String deleteAll(Options options) {
            return "DELETED";
        }

        public String name() {
            return name;
        }
    }

    private static RuntimeHandlebars runtime(TemplatePolicy policy) {
        return RuntimeHandlebars.builder()
                .withPolicy(policy)
                .withHelper("shout", o -> (o.argument(0) + "").toUpperCase())
                .build();
    }

    private static String render(TemplatePolicy policy, String source, Object model) {
        var runtime = runtime(policy);
        return runtime.render(runtime.getInlineTemplate(source), model);
    }

    private static void rejected(TemplatePolicy policy, String source, String message) {
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate(source))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining(message)
                .hasMessageContaining("template policy");
    }

    @Test
    void trustedAllowsEverything() {
        assertThat(render(TemplatePolicy.trusted(), "{{{shout name}}}", Map.of("name", "a")))
                .isEqualTo("A");
    }

    @Test
    void placeholdersOnly() {
        var policy = TemplatePolicy.placeholders();
        assertThat(render(
                        policy, "{{name}} {{user.email}} {{!c}}", Map.of("name", "Ada", "user", Map.of("email", "e"))))
                .isEqualTo("Ada e ");
        rejected(policy, "{{shout name}}", "Helper 'shout'");
        rejected(policy, "{{#if name}}x{{/if}}", "Helper 'if'");
        rejected(policy, "{{#items}}x{{/items}}", "Sections");
        rejected(policy, "{{{name}}}", "Unescaped");
        rejected(policy, "{{&name}}", "Unescaped");
        rejected(policy, "{{> p}}", "Partials");
        rejected(policy, "{{this}}", "Printing the context");
        rejected(policy, "{{.}}", "Printing the context");
        rejected(policy, "{{=<% %>=}}<%name%>", "Delimiter changes");
        rejected(policy, "{{#fragment \"f\"}}x{{/fragment}}", "Fragments");
        rejected(policy, "{{#*inline \"p\"}}x{{/inline}}", "Inline partials");
    }

    @Test
    void membersAreStillAllowedWithoutContextOutput() {
        assertThat(render(
                        TemplatePolicy.placeholders(),
                        "{{a.b}} {{@root.name}} {{./name}}",
                        Map.of("name", "Ada", "a", Map.of("b", 1))))
                .isEqualTo("1 Ada Ada");
    }

    @Test
    void builtinsOnly() {
        var policy = TemplatePolicy.builtinsOnly();
        assertThat(render(
                        policy,
                        "{{#if (eq a 1)}}yes{{else}}no{{/if}}{{#each l}}{{.}}{{/each}}",
                        Map.of("a", 1, "l", List.of(1, 2))))
                .isEqualTo("yes12");
        assertThat(render(policy, "{{#items}}{{.}}{{/items}}", Map.of("items", List.of(1, 2))))
                .isEqualTo("12");
        rejected(policy, "{{shout name}}", "Helper 'shout'");
        rejected(policy, "{{#if (shout a)}}x{{/if}}", "Helper 'shout'");
        rejected(policy, "{{> p}}", "Partials");
    }

    @Test
    void mustacheOnly() {
        var policy = TemplatePolicy.mustache();
        assertThat(render(policy, "{{#feature}}yes{{/feature}}{{^missing}}!{{/missing}}", Map.of("feature", true)))
                .isEqualTo("yes!");
        assertThat(render(policy, "{{{name}}} {{this.name}}", Map.of("name", "<Ada>")))
                .isEqualTo("<Ada> &lt;Ada&gt;");
        rejected(policy, "{{#if feature}}x{{/if}}", "Helper 'if'");
        rejected(policy, "{{#each items}}x{{/each}}", "Helper 'each'");
        rejected(policy, "{{if feature}}", "Helper 'if'");
        rejected(policy, "{{#*inline \"p\"}}x{{/inline}}", "Inline partials");
        assertThatCode(() -> runtime(policy).getInlineTemplate("{{>*dynamic}}")).doesNotThrowAnyException();
    }

    @Test
    void allowsListedHelpersAndSubexpressions() {
        var policy = TemplatePolicy.builder().allowHelpers("shout").build();
        assertThat(render(policy, "{{shout name}}", Map.of("name", "a"))).isEqualTo("A");
        rejected(policy, "{{shout (shout name)}}", "Subexpressions");
        rejected(policy, "{{#if a}}x{{/if}}", "Helper 'if'");
    }

    @Test
    void partialAllowlist() {
        var policy = TemplatePolicy.builder()
                .allowPartials("header")
                .allow(Feature.INLINE_PARTIALS)
                .build();
        var runtime = RuntimeHandlebars.builder().withPolicy(policy).build();
        assertThat(runtime.render(runtime.getInlineTemplate("{{#*inline \"mine\"}}in{{/inline}}{{> mine}}"), Map.of()))
                .isEqualTo("in");
        rejected(policy, "{{> footer}}", "Partial 'footer'");
        rejected(policy, "{{> (lookup . 'p')}}", "Dynamic partials");
    }

    @Test
    void helperDoesNotOverridePropertyWhenNotAllowed() {
        assertThat(render(TemplatePolicy.placeholders(), "{{shout}}", Map.of("shout", "prop")))
                .isEqualTo("prop");
    }

    @Test
    void modelMethodsAreNotInvokedThroughSections() {
        var policy = TemplatePolicy.builtinsOnly();
        assertThat(render(policy, "{{#deleteAll}}x{{/deleteAll}}", new Model())).doesNotContain("DELETED");
        var open = TemplatePolicy.builder()
                .allow(Feature.SECTIONS, Feature.MODEL_METHODS)
                .build();
        assertThat(render(open, "{{#deleteAll}}x{{/deleteAll}}", new Model())).contains("DELETED");
    }

    @Test
    void errorsPointToTheTag() {
        assertThatThrownBy(() -> runtime(TemplatePolicy.placeholders()).getInlineTemplate("ab\n  {{shout x}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("inline:[2,");
    }

    @Test
    void policiesAreValueObjects() {
        assertThat(TemplatePolicy.builder()
                        .allowAllHelpers()
                        .allow(Feature.values())
                        .build())
                .isSameAs(TemplatePolicy.trusted());
        assertThat(TemplatePolicy.trusted().isTrusted()).isTrue();
        assertThat(TemplatePolicy.placeholders().isTrusted()).isFalse();
    }

    @Test
    void builtinHelperNamesMatchTheEngine() {
        var expected = Arrays.stream(BuiltinHelper.values())
                .map(h -> h.name().toLowerCase())
                .collect(Collectors.toSet());
        expected.removeIf(n -> n.equals("block_helper_missing"));
        var actual =
                TemplatePolicy.BUILTIN_HELPERS.stream().map(String::toLowerCase).collect(Collectors.toSet());
        assertThat(actual).isEqualTo(expected);
    }
}
