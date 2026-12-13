/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.precompile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.handlebarsjava.TemplateLoader;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class PrecompileHelperTest {
    private static final Map<String, String> SOURCES = Map.ofEntries(
            Map.entry("greeting", "Hello {{name}}!"),
            Map.entry("it's\\a\n</script>", "x"),
            Map.entry("a\rb", "x"),
            Map.entry("unsafe", "</script><!-- {{name}}"),
            Map.entry("broken", "{{#if}}"),
            Map.entry("root", "<div>{{> first}}{{> second}}</div>"),
            Map.entry("first", "A{{> nested}}"),
            Map.entry("second", "B"),
            Map.entry("nested", "N{{value}}"),
            Map.entry("cycle-root", "{{> cycle-a}}"),
            Map.entry("cycle-a", "{{> cycle-b}}"),
            Map.entry("cycle-b", "{{> cycle-a}}"),
            Map.entry("missing-reference", "{{> absent}}"),
            Map.entry("dynamic-reference", "{{> (lookup . \"which\")}}"));

    private static String render(String template) {
        return render(template, Map.of());
    }

    private static String render(String template, Map<String, Object> context) {
        var loader = (TemplateLoader) SOURCES::get;
        var engine = RuntimeHandlebars.builder()
                .withLoader(loader)
                .withHelpers(new PrecompileHelper(loader, RhinoPrecompilerTest.precompiler()))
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
    void recursivelyPrecompilesAndRegistersPartials() throws Exception {
        var js = render("{{precompile \"root\" includePartials=true}}");

        assertThat(js).contains("partials['first']", "partials['second']", "partials['nested']");
        assertThat(RhinoPrecompilerTest.run(js, "Handlebars.templates['root']({value: '!'})"))
                .isEqualTo("<div>AN!B</div>");
    }

    @Test
    void handlesPartialCyclesWithoutDuplicatingTemplates() {
        var js = render("{{precompile \"cycle-root\" includePartials=true}}");

        assertThat(js).contains("partials['cycle-a']", "partials['cycle-b']");
        assertThat(js.indexOf("partials['cycle-a']")).isEqualTo(js.lastIndexOf("partials['cycle-a']"));
    }

    @Test
    void reportsUnbundleablePartials() {
        assertThatThrownBy(() -> render("{{precompile \"missing-reference\" includePartials=true}}"))
                .hasStackTraceContaining("Partial not found: absent");
        assertThatThrownBy(() -> render("{{precompile \"dynamic-reference\" includePartials=true}}"))
                .hasStackTraceContaining("template 'dynamic-reference'")
                .hasStackTraceContaining("dynamic partial reference (name expression type: SubExpression)");
        assertThatThrownBy(() -> render("{{precompile \"root\" includePartials=true wrapper=\"none\"}}"))
                .hasStackTraceContaining("requires the default wrapper");
        assertThatThrownBy(() -> render("{{precompile \"broken\"}}"))
                .hasStackTraceContaining("Cannot precompile template 'broken'");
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
    void passesAdditionalHandlebarsJsCompileOptions() {
        var seenOptions = new AtomicReference<Map<String, Object>>();
        var precompiler = new JsPrecompiler() {
            @Override
            public String precompile(String template, Map<String, Object> options) {
                seenOptions.set(options);
                return "{}";
            }
        };
        var loader = (TemplateLoader) SOURCES::get;
        var helpers = new PrecompileHelper(loader, precompiler);
        var engine = RuntimeHandlebars.builder().withHelpers(helpers).build();

        engine.render(
                engine.getInlineTemplate(
                        "{{precompile \"greeting\" wrapper=\"none\" data=false explicitPartialContext=true"
                                + " ignoreStandalone=true preventIndent=true}}"),
                Map.of());

        assertThat(seenOptions.get())
                .containsEntry("data", false)
                .containsEntry("explicitPartialContext", true)
                .containsEntry("ignoreStandalone", true)
                .containsEntry("preventIndent", true);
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
        assertThatThrownBy(() -> new PrecompileHelper(null, RhinoPrecompilerTest.precompiler()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new PrecompileHelper(SOURCES::get, null)).isInstanceOf(NullPointerException.class);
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
        var helpers = new PrecompileHelper(failing, RhinoPrecompilerTest.precompiler());

        assertThatThrownBy(() -> helpers.precompile("x", null, null, null, null, null, null, null))
                .isInstanceOf(java.io.UncheckedIOException.class);
    }
}
