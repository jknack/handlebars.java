/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.precompile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.runtime.TemplateLoader;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PrecompileHelpersTest {
    private static final Map<String, String> SOURCES = Map.of(
            "greeting", "Hello {{name}}!",
            "it's\\a\n</script>", "x",
            "a\rb", "x",
            "unsafe", "</script><!-- {{name}}",
            "broken", "{{#if}}");

    private static String render(String template) {
        return render(template, Map.of());
    }

    private static String render(String template, Map<String, Object> context) {
        var loader = (TemplateLoader) SOURCES::get;
        var engine = RuntimeHandlebars.builder()
                .withLoader(loader)
                .withHelper(new PrecompileHelpers(loader, RhinoPrecompilerTest.precompiler()))
                .build();
        return engine.render(engine.getInlineTemplate(template), context);
    }

    @Test
    void wrapsTheSpecByDefault() throws Exception {
        var js = render("{{precompile \"greeting\"}}");

        assertThat(js).startsWith("(function() {").contains("templates['greeting'] = template({");
        assertThat(RhinoPrecompilerTest.run(js, "Handlebars.templates['greeting']({name: 'World'})"))
                .isEqualTo("Hello World!");
    }

    @Test
    void supportsBareSpec() throws Exception {
        var js = render("{{precompile \"greeting\" wrapper=\"none\"}}");

        assertThat(RhinoPrecompilerTest.run("Handlebars.template(" + js + ")({name: 'Spec'})"))
                .isEqualTo("Hello Spec!");
    }

    @Test
    void passesCompileOptions() throws Exception {
        var js = render("{{precompile \"greeting\" wrapper=\"none\" noEscape=true}}");

        assertThat(RhinoPrecompilerTest.run("Handlebars.template(" + js + ")({name: '<b>'})"))
                .isEqualTo("Hello <b>!");
    }

    @Test
    void outputIsNotHtmlEscapedButCannotBreakOutOfScripts() throws Exception {
        var js = render("{{precompile \"unsafe\"}}");

        assertThat(js).doesNotContain("</", "<!--");
        assertThat(RhinoPrecompilerTest.run(js, "Handlebars.templates['unsafe']({name: 'n'})"))
                .isEqualTo("</script><!-- n");
    }

    @Test
    void quotesTemplateNames() throws Exception {
        var js = render("{{precompile name}}", Map.of("name", "it's\\a\n</script>"));

        assertThat(js).contains("templates['it\\'s\\\\a\\n\\u003c/script\\u003e']");
        assertThat(RhinoPrecompilerTest.run(js, "Object.keys(Handlebars.templates)[0]"))
                .isEqualTo("it's\\a\n</script>");
    }

    @Test
    void reportsInvalidUsage() {
        assertThatThrownBy(() -> render("{{precompile \"missing\"}}"))
                .hasStackTraceContaining("Template not found: missing");
        assertThatThrownBy(() -> render("{{precompile \"greeting\" wrapper=\"cjs\"}}"))
                .hasStackTraceContaining("Unknown wrapper 'cjs'");
        assertThatThrownBy(() -> render("{{precompile \"broken\"}}")).hasStackTraceContaining("Parse error");
    }

    @Test
    void requiresCollaborators() {
        assertThatThrownBy(() -> new PrecompileHelpers(null, RhinoPrecompilerTest.precompiler()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new PrecompileHelpers(SOURCES::get, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void emptyWrapperIsDefault() {
        assertThat(render("{{precompile \"greeting\" wrapper=\"\"}}")).startsWith("(function() {");
    }

    @Test
    void quotesCarriageReturnsInNames() {
        var js = render("{{precompile name}}", Map.of("name", "a\rb"));

        assertThat(js).contains("templates['a\\rb']");
    }

    @Test
    void wrapsLoaderFailures() {
        TemplateLoader failing = name -> {
            throw new java.io.IOException("boom");
        };
        var helpers = new PrecompileHelpers(failing, RhinoPrecompilerTest.precompiler());

        assertThatThrownBy(() -> helpers.precompile("x", null, null, null, null, null, null))
                .isInstanceOf(java.io.UncheckedIOException.class);
    }
}
