/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.assertj.core.api.Assertions.assertThat;

import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.test.HandlebarsTest;

public class TemplateSourceTest {
    @Helper.Provider
    public static class Source {
        public static String source(Options options) {
            return options.fn.toString();
        }
    }

    @HandlebarsTest
    void shouldGetTemplateBlockSource() {
        expectTemplate("{{#source}}{{foo}}{{/source}}")
                .withOption(CompilerOption.KEEP_SOURCE)
                .withHelpers(Source.class)
                .rendersTo("{{foo}}");
        expectTemplate("{{#source}}{{ foo }}{{/source}}")
                .withOption(CompilerOption.KEEP_SOURCE)
                .withHelpers(Source.class)
                .rendersTo("{{ foo }}");
        expectTemplate("{{#source}}\n{{ foo }}\n{{/source}}")
                .withOption(CompilerOption.KEEP_SOURCE)
                .withHelpers(Source.class)
                .rendersTo("\n{{ foo }}\n");
        expectTemplate("{{#source}}\n-{{ foo }}-\n{{/source}}")
                .withOption(CompilerOption.KEEP_SOURCE)
                .withHelpers(Source.class)
                .rendersTo("\n-{{ foo }}-\n");
    }

    @HandlebarsTest
    void shouldUseTemplateNameForBlockSourceByDefault() {
        for (var body : new String[] {"static{{! comment}}", "{{foo}}"}) {
            expectTemplate("{{#inspect}}" + body + "{{else}}" + body + "{{/inspect}}")
                    .withInput(new Model("value"))
                    .withHelper("inspect", options -> {
                        assertThat(options.fn.toString()).isEqualTo("shouldUseTemplateNameForBlockSourceByDefault.hbs");
                        assertThat(options.inverse.toString()).isEqualTo(options.fn.toString());
                        return options.fn();
                    })
                    .rendersTo(body.startsWith("static") ? "static" : "value");
        }
    }

    @HandlebarsTest
    void shouldKeepBothBlockSourcesWhenEnabled() {
        for (var body : new String[] {"static{{! comment}}", "{{foo}}"}) {
            expectTemplate("{{#inspect}}" + body + "{{else}}" + body + "{{/inspect}}")
                    .withOption(CompilerOption.KEEP_SOURCE)
                    .withInput(new Model("value"))
                    .withHelper("inspect", options -> {
                        assertThat(options.fn.toString()).isEqualTo(body);
                        assertThat(options.inverse.toString()).isEqualTo(body);
                        return options.inverse();
                    })
                    .rendersTo(body.startsWith("static") ? "static" : "value");
        }
    }

    @HandlebarsTest
    void shouldGetTemplateSource() {
        expectTemplate("{{ foo }}").hasSource("{{ foo }}");
        expectTemplate("Hello {{ foo }}!").hasSource("Hello {{ foo }}!");

        expectTemplate("{{ \"foo\" }}").hasSource("{{ \"foo\" }}");

        expectTemplate("{{#source}}{{foo}}{{/source}}").hasSource("{{#source}}{{foo}}{{/source}}");
        expectTemplate("{{#source}}{{ foo }}{{/source}}").hasSource("{{#source}}{{ foo }}{{/source}}");
        expectTemplate("{{#source}}\n{{ foo }}\n{{/source}}").hasSource("{{#source}}\n{{ foo }}\n{{/source}}");
        expectTemplate("{{#source}}\n-{{ foo }}-\n{{/source}}").hasSource("{{#source}}\n-{{ foo }}-\n{{/source}}");
    }

    public record Model(String foo) {}

    @HandlebarsTest
    void noModelDirective() {
        expectTemplate("{{@model dev.handlebarsjava.TemplateSourceTest$Model}}\n\nHello {{foo}}!\n\nText\n")
                .hasSource("\nHello {{foo}}!\n\nText\n");
        expectTemplate("{{@model dev.handlebarsjava.TemplateSourceTest$Model}}{{foo}}")
                .hasSource("{{foo}}");
        expectTemplate("{{@model dev.handlebarsjava.TemplateSourceTest$Model}}{{foo}}")
                .withInput(new Model("bar"))
                .rendersTo("bar");
        expectTemplate("{{@model dev.handlebarsjava.TemplateSourceTest$Model}}\n{{foo}}")
                .hasSource("{{foo}}");
        expectTemplate("{{@model dev.handlebarsjava.TemplateSourceTest$Model}}\n{{foo}}")
                .withInput(new Model("bar"))
                .rendersTo("bar");
        expectTemplate(" \n\n{{@model dev.handlebarsjava.TemplateSourceTest$Model}}Hello {{foo}}")
                .hasSource("Hello {{foo}}");
        expectTemplate("ignored \n{{@model dev.handlebarsjava.TemplateSourceTest$Model}}Hello {{foo}}")
                .hasSource("Hello {{foo}}");
        expectTemplate("ignored \n{{@model dev.handlebarsjava.TemplateSourceTest$Model}}Hello {{foo}}")
                .withInput(new Model("bar"))
                .rendersTo("Hello bar");
        expectTemplate("ignored \n{{@model dev.handlebarsjava.TemplateSourceTest$Model}} \n Hello {{foo}}")
                .hasSource(" Hello {{foo}}");
        expectTemplate("ignored \n{{@model dev.handlebarsjava.TemplateSourceTest$Model}}\n Hello {{foo}}")
                .withInput(new Model("bar"))
                .rendersTo(" Hello bar");
        expectTemplate("ignored \n{{@model dev.handlebarsjava.TemplateSourceTest$Model}}\n{{foo}}")
                .hasSource("{{foo}}");
        expectTemplate("ignored \n{{@model dev.handlebarsjava.TemplateSourceTest$Model}}\n{{foo}}")
                .withInput(new Model("bar"))
                .rendersTo("bar");
    }
}
