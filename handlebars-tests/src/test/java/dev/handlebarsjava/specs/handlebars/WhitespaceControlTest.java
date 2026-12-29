/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.specs.handlebars;

import static dev.handlebarsjava.Handlebars.Utils.mapOf;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;

import dev.handlebarsjava.test.HandlebarsTest;
import org.junit.jupiter.api.DisplayName;

/** https://github.com/handlebars-lang/handlebars.js/blob/master/spec/whitespace-control.js */
@DisplayName("whitespace-control")
public class WhitespaceControlTest {

    @HandlebarsTest
    @DisplayName("should strip whitespace around mustache calls")
    void shouldstripwhitespacearoundmustachecalls() {
        var hash = mapOf("foo", "bar<");

        expectTemplate(" {{~foo~}} ").withInput(hash).rendersTo("bar&lt;");

        expectTemplate(" {{~foo}} ").withInput(hash).rendersTo("bar&lt; ");

        expectTemplate(" {{foo~}} ").withInput(hash).rendersTo(" bar&lt;");

        expectTemplate(" {{~&foo~}} ").withInput(hash).rendersTo("bar<");

        expectTemplate(" {{~{foo}~}} ").withInput(hash).rendersTo("bar<");

        expectTemplate("1\n{{foo~}} \n\n 23\n{{bar}}4").rendersTo("1\n23\n4");
    }

    @HandlebarsTest
    @DisplayName("should strip whitespace around simple block calls")
    void shouldstripwhitespacearoundsimpleblockcalls() {
        var hash = mapOf("foo", "bar<");

        expectTemplate(" {{~#if foo~}} bar {{~/if~}} ").withInput(hash).rendersTo("bar");

        expectTemplate(" {{#if foo~}} bar {{/if~}} ").withInput(hash).rendersTo(" bar ");

        expectTemplate(" {{~#if foo}} bar {{~/if}} ").withInput(hash).rendersTo(" bar ");

        expectTemplate(" {{#if foo}} bar {{/if}} ").withInput(hash).rendersTo("  bar  ");

        expectTemplate(" \n\n{{~#if foo~}} \n\nbar \n\n{{~/if~}}\n\n ")
                .withInput(hash)
                .rendersTo("bar");

        expectTemplate(" a\n\n{{~#if foo~}} \n\nbar \n\n{{~/if~}}\n\na ")
                .withInput(hash)
                .rendersTo(" abara ");
    }

    @HandlebarsTest
    @DisplayName("should strip whitespace around inverse block calls")
    void shouldstripwhitespacearoundinverseblockcalls() {
        expectTemplate(" {{~^if foo~}} bar {{~/if~}} ").rendersTo("bar");

        expectTemplate(" {{^if foo~}} bar {{/if~}} ").rendersTo(" bar ");

        expectTemplate(" {{~^if foo}} bar {{~/if}} ").rendersTo(" bar ");

        expectTemplate(" {{^if foo}} bar {{/if}} ").rendersTo("  bar  ");

        expectTemplate(" \n\n{{~^if foo~}} \n\nbar \n\n{{~/if~}}\n\n ").rendersTo("bar");
    }

    @HandlebarsTest
    @DisplayName("should strip whitespace around complex block calls")
    void shouldstripwhitespacearoundcomplexblockcalls() {
        var hash = mapOf("foo", "bar<");

        expectTemplate("{{#if foo~}} bar {{~^~}} baz {{~/if}}").withInput(hash).rendersTo("bar");

        expectTemplate("{{#if foo~}} bar {{^~}} baz {{/if}}").withInput(hash).rendersTo("bar ");

        expectTemplate("{{#if foo}} bar {{~^~}} baz {{~/if}}").withInput(hash).rendersTo(" bar");

        expectTemplate("{{#if foo}} bar {{^~}} baz {{/if}}").withInput(hash).rendersTo(" bar ");

        expectTemplate("{{#if foo~}} bar {{~else~}} baz {{~/if}}")
                .withInput(hash)
                .rendersTo("bar");

        expectTemplate("\n\n{{~#if foo~}} \n\nbar \n\n{{~^~}} \n\nbaz \n\n{{~/if~}}\n\n")
                .withInput(hash)
                .rendersTo("bar");

        expectTemplate("\n\n{{~#if foo~}} \n\n{{{foo}}} \n\n{{~^~}} \n\nbaz \n\n{{~/if~}}\n\n")
                .withInput(hash)
                .rendersTo("bar<");

        expectTemplate("{{#if foo~}} bar {{~^~}} baz {{~/if}}").rendersTo("baz");

        expectTemplate("{{#if foo}} bar {{~^~}} baz {{/if}}").rendersTo("baz ");

        expectTemplate("{{#if foo~}} bar {{~^}} baz {{~/if}}").rendersTo(" baz");

        expectTemplate("{{#if foo~}} bar {{~^}} baz {{/if}}").rendersTo(" baz ");

        expectTemplate("{{#if foo~}} bar {{~else~}} baz {{~/if}}").rendersTo("baz");

        expectTemplate("\n\n{{~#if foo~}} \n\nbar \n\n{{~^~}} \n\nbaz \n\n{{~/if~}}\n\n")
                .rendersTo("baz");
    }

    @HandlebarsTest
    @DisplayName("should strip whitespace around partials")
    void shouldstripwhitespacearoundpartials() {
        expectTemplate("foo {{~> dude~}} ").withPartial("dude", "bar").rendersTo("foobar");

        expectTemplate("foo {{> dude~}} ").withPartial("dude", "bar").rendersTo("foo bar");

        expectTemplate("foo {{> dude}} ").withPartial("dude", "bar").rendersTo("foo bar ");

        expectTemplate("foo\n {{~> dude}} ").withPartial("dude", "bar").rendersTo("foobar");

        expectTemplate("foo\n {{> dude}} ").withPartial("dude", "bar").rendersTo("foo\n bar");
    }

    @HandlebarsTest
    @DisplayName("standalone comments separated by whitespace")
    void standaloneCommentsSeparatedByWhitespace() {
        expectTemplate("before\n  {{!a}}{{!b}}\nafter\n").rendersTo("before\nafter\n");
        expectTemplate("before\r\n  {{!a}} \t{{!b}}\r\nafter\r\n").rendersTo("before\r\nafter\r\n");
        expectTemplate("before {{!a}} {{!b}} after\n").rendersTo("before   after\n");
        expectTemplate("before\n{{#if yes}} {{!a}} {{!b}} {{/if}}\nafter\n")
                .withInput(mapOf("yes", true))
                .rendersTo("before\nafter\n");
        expectTemplate("{{!c}}{{~! c ~}}a{{!c}} {{= <% %> =}}<%!x%><%={{ }}=%> ")
                .rendersTo("a  ");
    }

    @HandlebarsTest
    @DisplayName("partials that share the line with other tags are not standalone")
    void partialsSharingTheLineAreNotStandalone() {
        String[][] cases = {
            {"{{#if yes}}{{> p}}\n{{/if}}after", "1\n2\n\nafter"},
            {"{{#if yes}}  {{> p}}\n{{/if}}after", "  1\n2\n\nafter"},
            {"{{#if yes}}{{> p}} {{/if}}\nafter", "1\n2\n \nafter"},
            {"{{#if no}}{{else}}{{> p}}\n{{/if}}after", "1\n2\n\nafter"},
            {"{{!c}} {{> p}}\nafter", " 1\n2\n\nafter"},
            {"{{> p}} {{!c}}\nafter", "1\n2\n \nafter"},
            {"{{!c}}{{> p}}\nafter", "1\n2\n\nafter"},
            {"{{> p}}{{!c}}\nafter", "1\n2\n\nafter"},
            {"{{> p}} {{!c}}", "1\n2\n "},
            {"{{> p}}", "1\n2\n"},
            {"  {{> p}}  ", "  1\n  2\n"},
            {"{{#if yes}}\n{{> p}}{{/if}}after", "1\n2\nafter"},
            {"{{#if yes}}\n{{> p}}  {{/if}}after", "1\n2\n  after"},
            {"{{#if yes}}\n{{> p}}  {{/if}}\nafter", "1\n2\n  \nafter"},
            {"{{#> b}}{{/b}}\nafter", "[]\nafter"},
            {"{{#if yes}}\n  {{> p}}\n{{/if}}\nafter", "  1\n  2\nafter"},
            {"{{#> b}}\n  {{> p}}\n{{/b}}\nafter", "[  1\n  2\n]after"},
        };
        for (var testCase : cases) {
            expectTemplate(testCase[0])
                    .withInput(mapOf("yes", true))
                    .withPartial("p", "1\n2\n")
                    .withPartial("b", "[{{> @partial-block}}]")
                    .rendersTo(testCase[1]);
        }
    }

    @HandlebarsTest
    @DisplayName("whitespace after inheritance")
    void whitespaceAfterInheritance() {
        expectTemplate("x{{<p}}{{$b}}{{/b}}\n\t{{/p}}{{!c}}\t")
                .withPartial("p", "P")
                .rendersTo("xP\t");
    }

    @HandlebarsTest
    @DisplayName("should only strip whitespace once")
    void shouldonlystripwhitespaceonce() {
        expectTemplate(" {{~foo~}} {{foo}} {{foo}} ")
                .withInput(mapOf("foo", "bar"))
                .rendersTo("barbar bar ");
    }
}
