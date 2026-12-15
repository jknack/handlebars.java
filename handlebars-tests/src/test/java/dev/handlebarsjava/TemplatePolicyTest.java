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

        assertThat(assertThatThrownBy(() -> expectTemplate("{{shout name}}")
                                .withPolicy(TemplatePolicy.placeholders())
                                .preparesSuccessfully())
                        .isInstanceOf(TemplateException.class)
                        .hasMessageContaining("template policy")
                        .actual()
                        .getMessage())
                .isEqualTo("""
                        placeholdersAllowOnlyMemberOutputAndComments.hbs:[1,2]: Helper 'shout' is not allowed by the template policy:
                           1 | {{shout name}}
                             |   ^^^^^\
                        """);
        assertThat(assertThatThrownBy(() -> expectTemplate("{{#items}}x{{/items}}")
                                .withPolicy(TemplatePolicy.placeholders())
                                .preparesSuccessfully())
                        .isInstanceOf(TemplateException.class)
                        .hasMessageContaining("template policy")
                        .actual()
                        .getMessage())
                .isEqualTo("""
                        placeholdersAllowOnlyMemberOutputAndComments.hbs:[1,2]: Sections are not allowed by the template policy:
                           1 | {{#items}}x{{/items}}
                             |   ^^^^^\
                        """);
        assertThat(assertThatThrownBy(() -> expectTemplate("{{{name}}}")
                                .withPolicy(TemplatePolicy.placeholders())
                                .preparesSuccessfully())
                        .isInstanceOf(TemplateException.class)
                        .hasMessageContaining("template policy")
                        .actual()
                        .getMessage())
                .isEqualTo("""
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

        assertThat(assertThatThrownBy(() -> expectTemplate("{{shout name}}")
                                .withPolicy(TemplatePolicy.builtinsOnly())
                                .preparesSuccessfully())
                        .isInstanceOf(TemplateException.class)
                        .hasMessageContaining("template policy")
                        .actual()
                        .getMessage())
                .isEqualTo("""
                        builtinsAllowControlFlowButRejectCustomHelpersAndPartials.hbs:[1,2]: Helper 'shout' is not allowed by the template policy:
                           1 | {{shout name}}
                             |   ^^^^^\
                        """);
        assertThat(assertThatThrownBy(() -> expectTemplate("{{> header}}")
                                .withPolicy(TemplatePolicy.builtinsOnly())
                                .preparesSuccessfully())
                        .isInstanceOf(TemplateException.class)
                        .hasMessageContaining("template policy")
                        .actual()
                        .getMessage())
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

        assertThat(assertThatThrownBy(() -> expectTemplate("{{#if enabled}}x{{/if}}")
                                .withPolicy(TemplatePolicy.mustache())
                                .preparesSuccessfully())
                        .isInstanceOf(TemplateException.class)
                        .hasMessageContaining("template policy")
                        .actual()
                        .getMessage())
                .isEqualTo("""
                        mustacheAllowsSectionsAndUnescapedOutputButRejectsHelpers.hbs:[1,2]: Helper 'if' is not allowed by the template policy:
                           1 | {{#if enabled}}x{{/if}}
                             |   ^^\
                        """);
        assertThat(assertThatThrownBy(() -> expectTemplate("{{if enabled}}")
                                .withPolicy(TemplatePolicy.mustache())
                                .preparesSuccessfully())
                        .isInstanceOf(TemplateException.class)
                        .hasMessageContaining("template policy")
                        .actual()
                        .getMessage())
                .isEqualTo("""
                        mustacheAllowsSectionsAndUnescapedOutputButRejectsHelpers.hbs:[1,2]: Helper 'if' is not allowed by the template policy:
                           1 | {{if enabled}}
                             |   ^^\
                        """);
    }
}
