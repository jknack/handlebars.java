/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.Handlebars.Utils.mapOf;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.test.HandlebarsTest;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

public class FragmentTest {

    public record Employee(String name, double salary) {}

    public record Company(String companyName, List<Employee> employees) {}

    @HandlebarsTest
    void fragmentsShouldNotCollideEachOther() {
        expectTemplate("""
            {{#fragment "first"}}{{foo}}{{/fragment}}
            {{#fragment "second"}}{{foo}}{{/fragment}}\
            """).withInput(mapOf("foo", "A")).rendersTo("A\nA");
    }

    @HandlebarsTest
    void fragmentVariablesDoNotCollideWithEnclosingVariables() {
        expectTemplate("{{foo}}|{{#fragment \"first\"}}{{foo}}{{/fragment}}|"
                        + "{{#fragment \"second\"}}{{foo}}{{foo1}}{{/fragment}}|{{foo}}")
                .withInput(mapOf("foo", "A", "foo1", "B"))
                .rendersTo("A|A|AB|A")
                .withFragment("first", "second")
                .rendersTo("AAB")
                .withOption(CompilerOption.KNOWN_HELPERS_ONLY)
                .rendersTo("AAB")
                .withFragment((String) null)
                .rendersTo("A|A|AB|A");
    }

    @HandlebarsTest
    void rendererRendersMultipleFragmentsInOrder() {
        var assertion = expectTemplate("before{{#fragment \"first\"}}A{{@x}}{{/fragment}}"
                        + "{{#fragment \"second\"}}B{{@x}}{{/fragment}}after")
                .withRenderData(mapOf("x", "1"));
        assertion
                .rendersTo("beforeA1B1after")
                .withFragment("second", "first", "second")
                .rendersTo("B1A1B1")
                .withRenderData(mapOf("x", "2"))
                .rendersTo("B2A2B2")
                .withFragment("first")
                .rendersTo("A2")
                .withFragment(() -> "second", () -> "first")
                .rendersTo("B2A2")
                .withFragment((String) null)
                .rendersTo("beforeA2B2after");
        assertThatThrownBy(() -> assertion.withFragment("first", "missing").rendersTo(""))
                .isInstanceOf(TemplateException.FragmentNotFound.class);
    }

    @HandlebarsTest
    void joinsSelectedFragmentsWithSeparatorPrefixAndSuffix() {
        expectTemplate("before{{#fragment \"first\"}}A{{@x}}{{/fragment}}"
                        + "{{#fragment \"second\"}}B{{@x}}{{/fragment}}"
                        + "{{#fragment \"empty\"}}{{/fragment}}after")
                .withFragmentSeparator("|", "[", "]")
                .withRenderData(mapOf("x", "1"))
                .rendersTo("beforeA1B1after")
                .withFragment("second", "first", "second")
                .rendersTo("[B1|A1|B1]")
                .withFragment("first")
                .rendersTo("[A1]")
                .withFragment("empty", "first", "empty")
                .rendersTo("[|A1|]")
                .withFragment("empty")
                .rendersTo("[]")
                .withFragment(() -> "first", () -> "second")
                .withFragmentSeparator("/")
                .rendersTo("A1/B1");
    }

    @Test
    void rendererRejectsInvalidFragmentSelections() {
        ExecutableTemplate<Object> template = (engine, context) -> {};
        var renderer = Handlebars.builder().build().renderer(template);
        assertThatThrownBy(() -> renderer.fragment(new String[0])).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> renderer.fragment(new TemplateFragment[0]))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> renderer.fragment((String[]) null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> renderer.fragment((TemplateFragment[]) null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> renderer.fragment("first", null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> renderer.fragment((TemplateFragment) () -> "first", null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> renderer.fragment((TemplateFragment) () -> "first", () -> null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> renderer.fragmentSeparator(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> renderer.fragmentSeparator(",", null, "]")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> renderer.fragmentSeparator(",", "[", null)).isInstanceOf(NullPointerException.class);
    }

    @HandlebarsTest
    void shouldUnindentSingleLineFragments() {
        var source = """
        {{@model dev.handlebarsjava.FragmentTest$Company}}
        <div class="company">{{companyName}}</div>
        <tbody>
          {{#each employees}}
            {{#fragment "employee-row"}}
              <tr id="{{name}}"><td>{{salary}}</td></tr>
            {{/fragment}}
          {{/each}}
        </tbody>\
        """;
        expectTemplate(source)
                .withInput(new Company("Acme", List.of(new Employee("Alice", 100.50), new Employee("Bob", 20000))))
                .rendersTo("""
            <div class="company">Acme</div>
            <tbody>
                  <tr id="Alice"><td>100.5</td></tr>
                  <tr id="Bob"><td>20000.0</td></tr>
            </tbody>\
            """)
                .withFragment("employee-row")
                .withInput(new Employee("Alice", 100.50))
                .rendersTo("""
            <tr id="Alice"><td>100.5</td></tr>\
            """);
    }

    @HandlebarsTest
    void shouldTrimFragments() {
        var source = """
        {{@model dev.handlebarsjava.FragmentTest$Company}}
        <div class="company">{{companyName}}</div>
        <tbody>
          {{#each employees}}
            {{#fragment "employee-row"}}

              <tr id="{{name}}"><td>{{salary}}</td></tr>

            {{/fragment}}
          {{/each}}
        </tbody>\
        """;
        expectTemplate(source)
                .withInput(new Company("Acme", List.of(new Employee("Alice", 100.50), new Employee("Bob", 20000))))
                .rendersTo("""
            <div class="company">Acme</div>
            <tbody>

                  <tr id="Alice"><td>100.5</td></tr>


                  <tr id="Bob"><td>20000.0</td></tr>

            </tbody>\
            """)
                .withFragment("employee-row")
                .withInput(new Employee("Alice", 100.50))
                .rendersTo("""
            <tr id="Alice"><td>100.5</td></tr>\
            """);
    }

    @HandlebarsTest
    void shouldUnindentMultilineFragments() {
        var source = """
        {{@model dev.handlebarsjava.FragmentTest$Company}}
        <div class="company">{{companyName}}</div>
        <tbody>
          {{#each employees}}
            {{#fragment "employee-row"}}
              <tr id="{{name}}">
                <td>{{salary}}</td>
              </tr>
            {{/fragment}}
          {{/each}}
        </tbody>\
        """;
        expectTemplate(source)
                .withInput(new Company("Acme", List.of(new Employee("Alice", 100.50), new Employee("Bob", 20000))))
                .rendersTo("""
            <div class="company">Acme</div>
            <tbody>
                  <tr id="Alice">
                    <td>100.5</td>
                  </tr>
                  <tr id="Bob">
                    <td>20000.0</td>
                  </tr>
            </tbody>\
            """)
                .withFragment("employee-row")
                .withInput(new Employee("Alice", 100.50))
                .rendersTo("""
            <tr id="Alice">
              <td>100.5</td>
            </tr>\
            """);
    }

    @HandlebarsTest
    void shouldUnindentFragmentsWithInnerBlocks() {
        var source = """
        {{@model dev.handlebarsjava.FragmentTest$Company}}
        <tbody>
          {{#fragment "status-panel"}}
            <div class="panel">
              {{#if employees}}
                <span>Has Employees</span>
              {{/if}}
            </div>
          {{/fragment}}
        </tbody>\
        """;

        expectTemplate(source)
                .withInput(new Company("Acme", List.of(new Employee("Alice", 100.50))))
                .rendersTo("""
            <tbody>
                <div class="panel">
                    <span>Has Employees</span>
                </div>
            </tbody>\
            """)
                .withFragment("status-panel")
                .withInput(new Company("Acme", List.of(new Employee("Alice", 100.50))))
                .rendersTo("""
            <div class="panel">
            \s\s\s\s<span>Has Employees</span>
            </div>\
            """);
    }

    @HandlebarsTest
    void shouldHandleEmptyFragments() {
        var source = """
        {{@model dev.handlebarsjava.FragmentTest$Company}}
        <div>
          {{#fragment "empty"}}
          {{/fragment}}
        </div>\
        """;

        expectTemplate(source)
                .withInput(new Company("Acme", List.of()))
                .rendersTo("""
            <div>
            </div>\
            """)
                .withFragment("empty")
                .withInput(new Company("Acme", List.of()))
                .rendersTo("");
    }

    @HandlebarsTest
    void shouldFailOnDuplicatedFragments() {
        assertThat(assertThrows(
                        TemplateException.class, () -> expectTemplate("""
                                {{#fragment "employee-row"}}
                                  <tr id="{{name}}"><td>{{salary}}</td></tr>
                                {{/fragment}}
                                {{#fragment "employee-row"}}
                                {{/fragment}}
                            """).preparesSuccessfully()))
                .hasMessage("""
            shouldFailOnDuplicatedFragments.hbs:[4,16]: Duplicate fragment 'employee-row'. It was previously defined at [1,5]:
               3 |     {{/fragment}}
               4 |     {{#fragment "employee-row"}}
                 |                 ^^^^^^^^^^^^^^
               5 |     {{/fragment}}\
            """);
    }

    @HandlebarsTest
    void shouldValidateUsage() {
        assertThat(assertThrows(
                        TemplateException.class, () -> expectTemplate("""
                                {{#fragment}}
                                  <tr id="{{name}}"><td>{{salary}}</td></tr>
                                {{/fragment}}
                            """).preparesSuccessfully()))
                .hasMessage("""
            shouldValidateUsage.hbs:[1,6]: '#fragment' requires exactly one argument:
               1 |     {{#fragment}}
                 |       ^^^^^^^^
               2 |       <tr id="{{name}}"><td>{{salary}}</td></tr>\
            """);

        assertThat(assertThrows(
                        TemplateException.class, () -> expectTemplate("""
                                {{#fragment pat}}
                                  <tr id="{{name}}"><td>{{salary}}</td></tr>
                                {{/fragment}}
                            """).preparesSuccessfully()))
                .hasMessage("""
            shouldValidateUsage.hbs:[1,16]: '#fragment' requires a string literal argument:
               1 |     {{#fragment pat}}
                 |                 ^^^
               2 |       <tr id="{{name}}"><td>{{salary}}</td></tr>\
            """);
    }

    @HandlebarsTest
    void shouldFailOnUnknownFragment() {
        assertThat(assertThrows(
                        TemplateException.class,
                        () -> expectTemplate("""
                            {{@model dev.handlebarsjava.FragmentTest$Company}}
                            {{#fragment "employee-row"}}
                              <tr><td>{{name}}</td></tr>
                            {{/fragment}}\
                            """)
                                .withFragment("does-not-exist")
                                .withInput(new Employee("Alice", 100.50))
                                .rendersTo("")))
                .hasMessageEndingWith("Fragment not found: 'does-not-exist'");
    }

    @HandlebarsTest
    void shouldFailOnNoFragmentAtAll() {
        assertThat(assertThrows(
                        TemplateException.class,
                        () -> expectTemplate("""
                            {{@model dev.handlebarsjava.FragmentTest$Company}}
                            <tr><td>{{name}}</td></tr>
                            """)
                                .withFragment("does-not-exist")
                                .withInput(new Employee("Alice", 100.50))
                                .rendersTo("")))
                .hasMessageEndingWith("Fragment not found: 'does-not-exist'");
    }

    @Test
    void rendererIsImmutableAndRendersFragments() throws Exception {
        var hbs = RuntimeHandlebars.builder().build();
        var template = hbs.getInlineTemplate("a{{@x}}{{#fragment \"f\"}}F{{@x}}{{/fragment}}");
        var base = hbs.renderer(template);
        var withData = base.data(mapOf("x", "1"));
        Assertions.assertThat(base.render(null)).isEqualTo("aF");
        Assertions.assertThat(withData.render(null)).isEqualTo("a1F1");
        Assertions.assertThat(withData.fragment("f").render(null)).isEqualTo("F1");
        var out = new StringWriter();
        withData.fragment("f").to(null, out);
        Assertions.assertThat(out).hasToString("F1");
        Assertions.assertThat(withData.toBytes(null)).isEqualTo("a1F1".getBytes(StandardCharsets.UTF_8));
    }
}
