/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.handlebarsjava.parser.TemplatePolicy;
import dev.handlebarsjava.test.HandlebarsTest;
import java.util.List;
import java.util.Map;

class TemplatePolicyTest {

    @HandlebarsTest
    void placeholdersAllowOnlyMemberOutputAndComments() {
        expectTemplate("{{name}} {{user.email}} {{! comment }}")
                .withPolicy(TemplatePolicy.placeholders())
                .withInput(Map.of("name", "Ada", "user", Map.of("email", "ada@example.com")))
                .rendersTo("Ada ada@example.com ");

        assertThat(assertRejected("{{shout name}}", TemplatePolicy.placeholders()))
                .isEqualTo("""
                        placeholdersAllowOnlyMemberOutputAndComments.hbs:[1,2]: Helper 'shout' is not allowed by the template policy:
                           1 | {{shout name}}
                             |   ^^^^^\
                        """);
        assertThat(assertRejected("{{#items}}x{{/items}}", TemplatePolicy.placeholders()))
                .isEqualTo("""
                        placeholdersAllowOnlyMemberOutputAndComments.hbs:[1,2]: Sections are not allowed by the template policy:
                           1 | {{#items}}x{{/items}}
                             |   ^^^^^\
                        """);
        assertThat(assertRejected("{{{name}}}", TemplatePolicy.placeholders())).isEqualTo("""
                        placeholdersAllowOnlyMemberOutputAndComments.hbs:[1,2]: Unescaped output is not allowed by the template policy:
                           1 | {{{name}}}
                             |   ^^^^\
                        """);
    }

    @HandlebarsTest
    void builtinsAllowControlFlowButRejectCustomHelpersAndPartials() {
        expectTemplate("{{#if enabled}}{{#each items}}{{this}}{{/each}}{{/if}}")
                .withPolicy(TemplatePolicy.builtinsOnly())
                .withInput(Map.of("enabled", true, "items", List.of("a", "b")))
                .rendersTo("ab");

        assertThat(assertRejected("{{shout name}}", TemplatePolicy.builtinsOnly()))
                .isEqualTo("""
                        builtinsAllowControlFlowButRejectCustomHelpersAndPartials.hbs:[1,2]: Helper 'shout' is not allowed by the template policy:
                           1 | {{shout name}}
                             |   ^^^^^\
                        """);
        assertThat(assertRejected("{{> header}}", TemplatePolicy.builtinsOnly()))
                .isEqualTo("""
                        builtinsAllowControlFlowButRejectCustomHelpersAndPartials.hbs:[1,2]: Partials are not allowed by the template policy:
                           1 | {{> header}}
                             |   ^^^^^^\
                        """);
    }

    @HandlebarsTest
    void mustacheAllowsSectionsAndUnescapedOutputButRejectsHelpers() {
        expectTemplate("{{#enabled}}{{{name}}}{{/enabled}}{{^enabled}}missing{{/enabled}}")
                .withPolicy(TemplatePolicy.mustache())
                .withInput(Map.of("enabled", true, "name", "<Ada>"))
                .rendersTo("<Ada>");

        assertThat(assertRejected("{{#if enabled}}x{{/if}}", TemplatePolicy.mustache()))
                .isEqualTo("""
                        mustacheAllowsSectionsAndUnescapedOutputButRejectsHelpers.hbs:[1,2]: Helper 'if' is not allowed by the template policy:
                           1 | {{#if enabled}}x{{/if}}
                             |   ^^\
                        """);
        assertThat(assertRejected("{{if enabled}}", TemplatePolicy.mustache())).isEqualTo("""
                        mustacheAllowsSectionsAndUnescapedOutputButRejectsHelpers.hbs:[1,2]: Helper 'if' is not allowed by the template policy:
                           1 | {{if enabled}}
                             |   ^^\
                        """);
    }

    private static String assertRejected(String source, TemplatePolicy policy) {
        var cause = assertThatThrownBy(
                        () -> expectTemplate(source).withPolicy(policy).preparesSuccessfully())
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("template policy")
                .actual();
        return cause.getMessage();
    }
}
