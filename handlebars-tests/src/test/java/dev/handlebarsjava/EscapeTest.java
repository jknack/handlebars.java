/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;

import dev.handlebarsjava.test.HandlebarsTest;
import java.util.Map;

class EscapeTest {
    @HandlebarsTest
    void escapeSingleBraceDelimiters() {
        var input = Map.of("text", "value");

        expectTemplate("\\{text}").withDelimiters("{", "}").rendersTo("{text}").hasSource("\\{text}");
        expectTemplate("content \\{text}").withDelimiters("{", "}").rendersTo("content {text}");
        expectTemplate("\\\\{text}").withDelimiters("{", "}").withInput(input).rendersTo("\\value");
        expectTemplate("\\\\ {text}").withDelimiters("{", "}").withInput(input).rendersTo("\\\\ value");

        expectTemplate("\\{\\{text}}").withDelimiters("{", "}").rendersTo("{{text}}");

        expectTemplate("\\{\\{\\{text}}}").withDelimiters("{", "}").rendersTo("{{{text}}}");
        expectTemplate("\\{!comment}").withDelimiters("{", "}").rendersTo("{!comment}");
        expectTemplate("\\{!--comment--}").withDelimiters("{", "}").rendersTo("{!--comment--}");
        expectTemplate("\\{\\{~text}}").withDelimiters("{", "}").rendersTo("{{~text}}");
        expectTemplate("\\{=<% %>=}<%text%>").withDelimiters("{", "}").rendersTo("{=<% %>=}<%text%>");
    }

    @HandlebarsTest
    void escapeComments() {
        expectTemplate("\\{!comment}").withDelimiters("{", "}").rendersTo("{!comment}");
        expectTemplate("\\{{!comment}}").rendersTo("{{!comment}}");
        expectTemplate("\\{{!--comment--}}").rendersTo("{{!--comment--}}");
        expectTemplate("x\\{{!comment}}y").rendersTo("x{{!comment}}y");
    }

    @HandlebarsTest
    void escapeSingleAngleBracketDelimiters() {
        var input = Map.of("text", "value");

        expectTemplate("\\<text>").withDelimiters("<", ">").rendersTo("<text>").hasSource("\\<text>");
        expectTemplate("{{=<% %>=}}\\\\<%text%>").withInput(input).rendersTo("\\value");
    }

    @HandlebarsTest
    void escapeDoubleAngleBracketDelimiters() {
        expectTemplate("\\<<text>>")
                .withDelimiters("<<", ">>")
                .rendersTo("<<text>>")
                .hasSource("\\<<text>>");
    }

    @HandlebarsTest
    void escapeInlineSetDelimiters() {
        var input = Map.of("text", "value");

        expectTemplate("{{={ }=}}\\{text}").withInput(input).rendersTo("{text}");
        expectTemplate("{{={ }=}}\\\\{text}").withInput(input).rendersTo("\\value");
        expectTemplate("{{={ }=}}\\{\\{text}}").withInput(input).rendersTo("{{text}}");
        expectTemplate("{{=<% %>=}}\\<%text%>").withInput(input).rendersTo("<%text%>");
        expectTemplate("{{=<% %>=}}\\\\<%text%>").withInput(input).rendersTo("\\value");
    }

    @HandlebarsTest
    void shouldEscapeSingleCharExpression() {
        expectTemplate("\\{text}").withDelimiters("{", "}").rendersTo("{text}");
        expectTemplate("x\\{text}y").withDelimiters("{", "}").rendersTo("x{text}y");
    }
}
