/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.*;

import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.test.HandlebarsTest;

public class ErrorReportTest {

    @HandlebarsTest
    void matchHandlebarjsErrors() {
        assertThatThrownBy(() -> expectTemplate("{{if}}")
                        .withOption(CompilerOption.KNOWN_HELPERS_ONLY)
                        .preparesSuccessfully())
                .isInstanceOf(TemplateException.class)
                .hasMessage("""
                        matchHandlebarjsErrors.hbs:[1,2]: '#if' requires exactly one argument:
                           1 | {{if}}
                             |   ^^\
                        """);
    }

    @HandlebarsTest(HandlebarsTest.Engine.BUILD_TIME)
    void extralineReporter() {
        var cause = assertThrows(
                TemplateException.class,
                () -> expectTemplate("""
                        {{@model dev.handlebarsjava.ErrorReportTest}}

                        Hello {{sayHi name}}!

                        Text
                        """)
                        .withOption(CompilerOption.KNOWN_HELPERS_ONLY)
                        .preparesSuccessfully());
        assertNotNull(cause.getMessage());
        var message = cause.getMessage();
        assertThat(message).isEqualTo("""
            extralineReporter.hbs:[3,8]: You specified knownHelpersOnly, but used the unknown helper: "sayHi":
               2 |\s
               3 | Hello {{sayHi name}}!
                 |         ^^^^^
               4 |\s""");
    }

    @HandlebarsTest
    void shouldNotUseInvertedWithDecorator() {
        var cause = assertThrows(
                TemplateException.class,
                () -> expectTemplate("{{^*invalid}}{{/invalid}}").preparesSuccessfully());
        assertNotNull(cause.getMessage());
        var message = cause.getMessage();

        assertThat(message).isEqualTo("""
            shouldNotUseInvertedWithDecorator.hbs:[1,3]: Decorators cannot be used as inverted blocks:
               1 | {{^*invalid}}{{/invalid}}
                 |    ^""");
    }

    @HandlebarsTest
    void shouldNotUseInvertedBlockWithDecorator() {
        var cause =
                assertThrows(TemplateException.class, () -> expectTemplate("""
                        {{#*decorator}}
                        {{else}}
                          invalid
                        {{/decorator}}
                        """).preparesSuccessfully());
        assertNotNull(cause.getMessage());
        var message = cause.getMessage();

        assertThat(message).isEqualTo("""
            shouldNotUseInvertedBlockWithDecorator.hbs:[2,1]: Unexpected inverse block on decorator:
               1 | {{#*decorator}}
               2 | {{else}}
                 |  ^^
               3 |   invalid""");
    }

    @HandlebarsTest
    void shouldDetectMismatchedBlockTags() {
        var cause =
                assertThrows(TemplateException.class, () -> expectTemplate("""
                        {{#people}}
                          {{name}}
                        {{else if none}}
                          {{none}}
                        {{/if}}
                        """).preparesSuccessfully());
        assertNotNull(cause.getMessage());
        var message = cause.getMessage();

        assertThat(message).isEqualTo("""
            shouldDetectMismatchedBlockTags.hbs:[5,3]: Mismatched block tags: opened with 'people' but closed with 'if':
               4 |   {{none}}
               5 | {{/if}}
                 |    ^^""");
    }

    @HandlebarsTest
    void shouldNotAllowMoreThanOneArgumentOnPartials() {
        var cause = assertThrows(
                TemplateException.class,
                () -> expectTemplate("Dudes: {{>dude dudes foo bar=baz}}").preparesSuccessfully());
        assertNotNull(cause.getMessage());
        var message = cause.getMessage();

        assertThat(message).isEqualTo("""
            shouldNotAllowMoreThanOneArgumentOnPartials.hbs:[1,21]: Unsupported number of partial arguments(2):
               1 | Dudes: {{>dude dudes foo bar=baz}}
                 |                      ^^^""");
    }

    @HandlebarsTest
    void shouldNotAllowArgumentsOnContextReference() {
        var cause = assertThrows(
                TemplateException.class, () -> expectTemplate("{{this foo}}").preparesSuccessfully());
        assertNotNull(cause.getMessage());
        var message = cause.getMessage();

        assertThat(message).isEqualTo("""
            shouldNotAllowArgumentsOnContextReference.hbs:[1,7]: Cannot pass arguments to context reference 'this':
               1 | {{this foo}}
                 |        ^^^""");
    }

    @HandlebarsTest
    void shouldReportInvalidPathDottedThis() {
        var cause = assertThrows(
                TemplateException.class,
                () -> expectTemplate("{{foo.this.bar}}").preparesSuccessfully());
        assertNotNull(cause.getMessage());
        var message = cause.getMessage();

        assertThat(message).isEqualTo("""
            shouldReportInvalidPathDottedThis.hbs:[1,6]: Invalid path 'foo.this.bar': The 'this' keyword is only allowed at the beginning/end of a path.:
               1 | {{foo.this.bar}}
                 |       ^^^^""");
    }

    @HandlebarsTest
    void shouldReportInvalidPathPathThis() {
        var cause = assertThrows(
                TemplateException.class,
                () -> expectTemplate("{{foo/this/bar}}").preparesSuccessfully());
        assertNotNull(cause.getMessage());
        var message = cause.getMessage();

        assertThat(message).isEqualTo("""
            shouldReportInvalidPathPathThis.hbs:[1,6]: Invalid path 'foo/this/bar': The 'this' keyword is only allowed at the beginning/end of a path.:
               1 | {{foo/this/bar}}
                 |       ^^^^""");
    }

    @HandlebarsTest
    void shouldReportInvalidPathParentReference() {
        var cause = assertThrows(
                TemplateException.class, () -> expectTemplate("{{foo/../bar}}").preparesSuccessfully());
        assertNotNull(cause.getMessage());
        var message = cause.getMessage();

        assertThat(message).isEqualTo("""
            shouldReportInvalidPathParentReference.hbs:[1,6]: Invalid path 'foo/../bar': The '/../' expression is not allowed here.:
               1 | {{foo/../bar}}
                 |       ^^""");
    }

    @HandlebarsTest
    void shouldReportInvalidIdentifier() {
        var cause = assertThrows(
                TemplateException.class, () -> expectTemplate("{{fo\"o}}").preparesSuccessfully());
        assertNotNull(cause.getMessage());
        var message = cause.getMessage();

        assertThat(message).isEqualTo("""
            shouldReportInvalidIdentifier.hbs:[1,4]: Invalid path 'fo"o': '"' is not a valid identifier.:
               1 | {{fo"o}}
                 |     ^""");
    }

    @HandlebarsTest
    void shouldReportDuplicatedFragment() {
        var cause =
                assertThrows(TemplateException.class, () -> expectTemplate("""
                        {{hello}}
                        {{#fragment "foo"}}
                        {{/fragment}}
                        {{goodbye}}
                        {{#fragment "foo"}}
                        {{/fragment}}
                        """).preparesSuccessfully());
        assertNotNull(cause.getMessage());
        var message = cause.getMessage();

        assertThat(message).isEqualTo("""
            shouldReportDuplicatedFragment.hbs:[5,12]: Duplicate fragment 'foo'. It was previously defined at [2,1]:
               4 | {{goodbye}}
               5 | {{#fragment "foo"}}
                 |             ^^^^^
               6 | {{/fragment}}""");
    }

    @HandlebarsTest
    void shouldReportInlineDecoratorBadUsage() {
        var cause =
                assertThrows(TemplateException.class, () -> expectTemplate("""
                        {{#*inline "a" "b"}}
                        {{/inline}}
                        """).preparesSuccessfully());
        assertNotNull(cause.getMessage());
        var message = cause.getMessage();

        assertThat(message).isEqualTo("""
            shouldReportInlineDecoratorBadUsage.hbs:[1,15]: '#inline' requires exactly one argument:
               1 | {{#*inline "a" "b"}}
                 |                ^^^
               2 | {{/inline}}""");
    }

    @HandlebarsTest
    void shouldReportInlineDecoratorBadArgument() {
        var cause =
                assertThrows(TemplateException.class, () -> expectTemplate("""
                        {{#*inline foo}}
                        {{/inline}}
                        """).preparesSuccessfully());
        assertNotNull(cause.getMessage());
        var message = cause.getMessage();

        assertThat(message).isEqualTo("""
            shouldReportInlineDecoratorBadArgument.hbs:[1,11]: '#inline' requires a string literal as a partial name:
               1 | {{#*inline foo}}
                 |            ^^^
               2 | {{/inline}}""");
    }

    @HandlebarsTest
    void shouldReportMissingHelper() {
        var cause = assertThrows(
                TemplateException.class,
                () -> expectTemplate("{{awesome frank}}").rendersTo(""));
        var message = cause.getMessage();
        assertThat(message).isEqualTo("""
            shouldReportMissingHelper.hbs:[1,1] {{awesome frank}}: Missing helper: 'awesome'""");
    }

    @HandlebarsTest
    void shouldReportMissingClosingBrace() {
        var cause =
                assertThrows(TemplateException.class, () -> expectTemplate("""
                        header template
                        <div class="nav">
                          Welcome back, {{ user.name }
                        </div>
                        end template
                        """).preparesSuccessfully());
        assertNotNull(cause.getMessage());
        var message = cause.getMessage();

        assertThat(message).isEqualTo("""
            shouldReportMissingClosingBrace.hbs:[3,28]: unexpected character '}':
               2 | <div class="nav">
               3 |   Welcome back, {{ user.name }
                 |                              ^
               4 | </div>""");
    }

    @HandlebarsTest
    void shouldReportInvalidCharacterInPath() {
        var cause =
                assertThrows(TemplateException.class, () -> expectTemplate("""
                        <div class="nav">
                          {{ user.name! }}
                        </div>
                        """).preparesSuccessfully());
        var message = cause.getMessage();

        assertThat(message).isEqualTo("""
            shouldReportInvalidCharacterInPath.hbs:[2,13]: unexpected character '!':
               1 | <div class="nav">
               2 |   {{ user.name! }}
                 |               ^
               3 | </div>""");
    }

    @HandlebarsTest
    void shouldReportMissingHashValue() {
        // Testing a Parser syntax failure where a hash argument is missing its value
        var template = """
        <div class="user-profile">
          {{ component name= }}
        </div>
        """;

        var cause = assertThrows(
                TemplateException.class, () -> expectTemplate(template).preparesSuccessfully());
        var message = cause.getMessage();

        assertThat(message).isEqualTo("""
            shouldReportMissingHashValue.hbs:[2,14]: found 'name', expected closing tag:
               1 | <div class="user-profile">
               2 |   {{ component name= }}
                 |                ^^^^
               3 | </div>""");
    }

    @HandlebarsTest
    void shouldReportUnclosedBlockAtEof() {
        // Testing a severe Parser failure where a block is opened but the file ends
        var template = """
        <ul>
          {{#each users}}
            <li>{{this.name}}</li>
        </ul>\
        """;

        var cause = assertThrows(
                TemplateException.class, () -> expectTemplate(template).preparesSuccessfully());
        var message = cause.getMessage();

        // Note: ANTLR typically highlights the <EOF> at the very end of the last line
        assertThat(message).isEqualTo("""
            shouldReportUnclosedBlockAtEof.hbs:[4,5]: unexpected end of file (unclosed block or missing tag):
               3 |     <li>{{this.name}}</li>
               4 | </ul>
                 |       ^""");
    }

    public record Developer(String name, Project primaryProject) {}

    public class Project {
        private String name;
        private String status;

        public Project(String name, String status) {
            this.name = name;
            this.status = status;
        }

        public Project(String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }

        public String getStatus() {
            if (status == null) {
                throw new IllegalStateException("No status");
            }
            return status;
        }
    }

    @HandlebarsTest(HandlebarsTest.Engine.BUILD_TIME)
    void strictShouldFailOnUnknownModelProperty() {
        var message = assertThrows(
                        TemplateException.class,
                        () -> expectTemplate("""
                            {{@model dev.handlebarsjava.ErrorReportTest$Developer}}
                            Hello {{primaryProject.title}}!
                            """)
                                .withOption(CompilerOption.STRICT)
                                .preparesSuccessfully())
                .getMessage();
        assertThat(message)
                .contains("[2,")
                .contains("'title' not defined on dev.handlebarsjava.ErrorReportTest.Project")
                .contains("primaryProject.title");
    }

    @HandlebarsTest(HandlebarsTest.Engine.BUILD_TIME)
    void strictShouldAllowKnownAndDynamicModelProperties() {
        expectTemplate("""
                {{@model dev.handlebarsjava.ErrorReportTest$Developer}}
                {{name}} {{primaryProject.name}} {{#with primaryProject as |p|}}{{p.whatever}}{{/with}}\
                """).withOption(CompilerOption.STRICT).preparesSuccessfully();
    }

    public static class Person {
        public String nickname = "JD";

        public String getName() {
            return "John";
        }

        public boolean isActive() {
            return true;
        }
    }

    public interface Titled {
        default String getTitle() {
            return "Dr";
        }
    }

    public static class Staff extends Person implements Titled {}

    public static class Box<T> {
        private final T content;

        public Box(T content) {
            this.content = content;
        }

        public T getContent() {
            return content;
        }
    }

    public static class PersonBox extends Box<Person> {
        public PersonBox() {
            super(new Person());
        }
    }

    @HandlebarsTest(HandlebarsTest.Engine.BUILD_TIME)
    void strictShouldResolveInheritedModelProperties() {
        expectTemplate("""
                {{@model dev.handlebarsjava.ErrorReportTest$Staff}}
                {{name}} {{nickname}} {{active}} {{title}}\
                """)
                .withOption(CompilerOption.STRICT)
                .withInput(new Staff())
                .rendersTo("John JD true Dr");

        expectTemplate("""
                {{@model dev.handlebarsjava.ErrorReportTest$PersonBox}}
                {{content.name}} {{content.nickname}}\
                """)
                .withOption(CompilerOption.STRICT)
                .withInput(new PersonBox())
                .rendersTo("John JD");
    }

    @HandlebarsTest(HandlebarsTest.Engine.BUILD_TIME)
    void strictShouldFailOnMissingPropertyOfInheritedGenericType() {
        var message = assertThrows(
                        TemplateException.class,
                        () -> expectTemplate("""
                            {{@model dev.handlebarsjava.ErrorReportTest$PersonBox}}
                            {{content.missing}}
                            """)
                                .withOption(CompilerOption.STRICT)
                                .preparesSuccessfully())
                .getMessage();
        assertThat(message).contains("'missing' not defined on dev.handlebarsjava.ErrorReportTest.Person");
    }

    @HandlebarsTest(HandlebarsTest.Engine.BUILD_TIME)
    void unknownModelPropertyShouldBeAllowedWithoutStrict() {
        expectTemplate("""
                {{@model dev.handlebarsjava.ErrorReportTest$Developer}}
                {{missing}}\
                """).preparesSuccessfully();
    }

    @HandlebarsTest
    void runtimePartialError() {
        var mainTemplate = """
        {{@model dev.handlebarsjava.ErrorReportTest$Developer}}
        {{> shared/devCard}}\
        """;

        var message = assertThrows(
                        TemplateException.class,
                        () -> expectTemplate(mainTemplate)
                                .withInput(new Developer("John", new Project("Stembars Engine")))
                                .withPartial("shared/devCard", """
                            {{@model dev.handlebarsjava.ErrorReportTest$Developer}}
                            Dev: {{name}} (Works on: {{primaryProject.name}} {{primaryProject.status}}) {{missingField}}
                            """)
                                .rendersTo(""))
                .getMessage();
        assertThat(message).contains("shared/devCard");
    }
}
