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
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate("{{shout name}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Helper 'shout'")
                .hasMessageContaining("template policy");
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate("{{#if name}}x{{/if}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Helper 'if'")
                .hasMessageContaining("template policy");
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate("{{#items}}x{{/items}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Sections")
                .hasMessageContaining("template policy");
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate("{{{name}}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Unescaped")
                .hasMessageContaining("template policy");
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate("{{&name}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Unescaped")
                .hasMessageContaining("template policy");
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate("{{> p}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Partials")
                .hasMessageContaining("template policy");
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate("{{this}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Printing the context")
                .hasMessageContaining("template policy");
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate("{{.}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Printing the context")
                .hasMessageContaining("template policy");
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate("{{=<% %>=}}<%name%>"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Delimiter changes")
                .hasMessageContaining("template policy");
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate("{{#fragment \"f\"}}x{{/fragment}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Fragments")
                .hasMessageContaining("template policy");
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate("{{#*inline \"p\"}}x{{/inline}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Inline partials")
                .hasMessageContaining("template policy");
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
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate("{{shout name}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Helper 'shout'")
                .hasMessageContaining("template policy");
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate("{{#if (shout a)}}x{{/if}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Helper 'shout'")
                .hasMessageContaining("template policy");
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate("{{> p}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Partials")
                .hasMessageContaining("template policy");
    }

    @Test
    void mustacheOnly() {
        var policy = TemplatePolicy.mustache();
        assertThat(render(policy, "{{#feature}}yes{{/feature}}{{^missing}}!{{/missing}}", Map.of("feature", true)))
                .isEqualTo("yes!");
        assertThat(render(policy, "{{{name}}} {{this.name}}", Map.of("name", "<Ada>")))
                .isEqualTo("<Ada> &lt;Ada&gt;");
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate("{{#if feature}}x{{/if}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Helper 'if'")
                .hasMessageContaining("template policy");
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate("{{#each items}}x{{/each}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Helper 'each'")
                .hasMessageContaining("template policy");
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate("{{if feature}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Helper 'if'")
                .hasMessageContaining("template policy");
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate("{{#*inline \"p\"}}x{{/inline}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Inline partials")
                .hasMessageContaining("template policy");
        assertThatCode(() -> runtime(policy).getInlineTemplate("{{>*dynamic}}")).doesNotThrowAnyException();
    }

    @Test
    void allowsListedHelpersAndSubexpressions() {
        var policy = TemplatePolicy.builder().allowHelpers("shout").build();
        assertThat(render(policy, "{{shout name}}", Map.of("name", "a"))).isEqualTo("A");
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate("{{shout (shout name)}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Subexpressions")
                .hasMessageContaining("template policy");
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate("{{#if a}}x{{/if}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Helper 'if'")
                .hasMessageContaining("template policy");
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
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate("{{> footer}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Partial 'footer'")
                .hasMessageContaining("template policy");
        assertThatThrownBy(() -> runtime(policy).getInlineTemplate("{{> (lookup . 'p')}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Dynamic partials")
                .hasMessageContaining("template policy");
    }

    @Test
    void inlinePartialOutOfScopeDoesNotOpenTheAllowlist() {
        var policy = TemplatePolicy.builder()
                .allowPartials("header")
                .allow(Feature.INLINE_PARTIALS, Feature.SECTIONS)
                .build();
        var runtime = RuntimeHandlebars.builder()
                .withPolicy(policy)
                .withLoader(Map.of("secret", "SECRET", "header", "H")::get)
                .build();
        var declaration = "{{#missing}}{{#*inline \"secret\"}}mine{{/inline}}{{/missing}}";
        for (var call : List.of("{{> secret}}", "{{#> secret}}x{{/secret}}")) {
            assertThatThrownBy(() -> runtime.render(runtime.getInlineTemplate(declaration + call), Map.of()))
                    .hasMessageContaining("Partial 'secret'")
                    .hasMessageContaining("template policy");
        }
        assertThat(runtime.render(
                        runtime.getInlineTemplate("{{#*inline \"secret\"}}mine{{/inline}}{{> secret}}{{> header}}"),
                        Map.of()))
                .isEqualTo("mineH");
        // The default block of a partial that does not exist
        assertThat(runtime.render(
                        runtime.getInlineTemplate("{{#missing}}{{#*inline \"side\"}}mine{{/inline}}{{/missing}}"
                                + "{{#> side}}default{{/side}}"),
                        Map.of()))
                .isEqualTo("default");
    }

    @Test
    void parentAndRootContextOutput() {
        for (var source : List.of("{{@root}}", "{{..}}", "{{../this}}", "{{@../root}}", "{{@root/.}}", "{{@root/}}")) {
            assertThatThrownBy(() -> runtime(TemplatePolicy.placeholders()).getInlineTemplate(source))
                    .isInstanceOf(TemplateException.class)
                    .hasMessageContaining("Printing the context")
                    .hasMessageContaining("template policy");
        }
        assertThat(render(TemplatePolicy.builtinsOnly(), "{{@root}}", Map.of("a", 1)))
                .isEqualTo("{a&#x3D;1}");
    }

    @Test
    void lookupBlockIsUnescapedOutput() {
        var source = "{{#lookup . \"html\"}}{{/lookup}}";
        assertThatThrownBy(() -> runtime(TemplatePolicy.builtinsOnly()).getInlineTemplate(source))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Unescaped output")
                .hasMessageContaining("template policy");
        assertThat(render(TemplatePolicy.builtinsOnly(), "{{lookup . \"html\"}}", Map.of("html", "<b>")))
                .isEqualTo("&lt;b&gt;");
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
