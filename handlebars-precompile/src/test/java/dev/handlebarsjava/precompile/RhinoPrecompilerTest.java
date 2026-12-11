/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.precompile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

class RhinoPrecompilerTest {
    private static final String WEBJAR = "META-INF/resources/webjars/handlebars/4.7.10/dist/";

    static RhinoPrecompiler precompiler() {
        return RhinoPrecompiler.fromResource(RhinoPrecompilerTest.class.getClassLoader(), WEBJAR + "handlebars.js");
    }

    /** Evaluates scripts together with handlebars.runtime.js, the way a browser would. */
    static String run(String... scripts) throws Exception {
        try (var context = Context.enter()) {
            context.setOptimizationLevel(-1);
            var scope = context.initSafeStandardObjects();
            try (var runtime =
                    RhinoPrecompilerTest.class.getClassLoader().getResourceAsStream(WEBJAR + "handlebars.runtime.js")) {
                context.evaluateString(scope, new String(runtime.readAllBytes()), "handlebars.runtime.js", 1, null);
            }
            Object result = null;
            for (var script : scripts) {
                result = context.evaluateString(scope, script, "test.js", 1, null);
            }
            return Context.toString(result);
        }
    }

    @Test
    void precompilesToSpecExecutableByTheRuntime() throws Exception {
        var spec = precompiler().precompile("Hello {{name}}! {{#each items}}[{{this}}]{{/each}}");

        assertThat(spec).startsWith("{").contains("\"compiler\"", "\"main\"");
        assertThat(run("Handlebars.template(" + spec + ")({name: 'World', items: [1, 2]})"))
                .isEqualTo("Hello World! [1][2]");
    }

    @Test
    void passesCompileOptions() throws Exception {
        var spec = precompiler().precompile("{{name}}", Map.of("noEscape", true));

        assertThat(run("Handlebars.template(" + spec + ")({name: '<b>'})")).isEqualTo("<b>");
        assertThat(run("Handlebars.template(" + precompiler().precompile("{{name}}") + ")({name: '<b>'})"))
                .isEqualTo("&lt;b&gt;");
    }

    @Test
    void discoversStaticAndBlockPartials() {
        assertThat(precompiler().partialNames("{{> first}}{{#> \"layout\"}}body{{/layout}}"))
                .containsExactly("first", "layout");
    }

    @Test
    void rejectsDynamicPartialsDuringDiscovery() {
        assertThatThrownBy(() -> precompiler().partialNames("{{> (lookup . \"which\")}}"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("dynamic partial");
    }

    @Test
    void reportsTemplateSyntaxErrors() {
        assertThatThrownBy(() -> precompiler().precompile("{{#if}}"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Parse error");
    }

    @Test
    void rejectsLibrariesWithoutTheCompiler() {
        assertThatThrownBy(() -> RhinoPrecompiler.fromResource(
                        RhinoPrecompilerTest.class.getClassLoader(), WEBJAR + "handlebars.runtime.js"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Handlebars.precompile is not defined");
        assertThatThrownBy(() -> new RhinoPrecompiler("syntax error here"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Cannot evaluate handlebars.js");
        assertThatThrownBy(
                        () -> RhinoPrecompiler.fromResource(RhinoPrecompilerTest.class.getClassLoader(), "missing.js"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Resource not found");
    }

    @Test
    void scriptsCannotReachJava() {
        var probe = new RhinoPrecompiler("var Handlebars = {precompile: function() {"
                + "return typeof Packages + '/' + typeof java + '/' + typeof Java; }};");

        assertThat(probe.precompile("")).isEqualTo("undefined/undefined/undefined");
    }

    @Test
    void isThreadSafe() throws Exception {
        var precompiler = precompiler();
        try (var executor = Executors.newFixedThreadPool(4)) {
            var results = IntStream.range(0, 40)
                    .mapToObj(i -> executor.submit(() -> precompiler.precompile("n" + i + " {{x}}")))
                    .toList();
            for (var i = 0; i < results.size(); i++) {
                assertThat(results.get(i).get()).contains("\"n" + i + " \"");
            }
        }
    }

    @Test
    void readsFromPath() throws Exception {
        var file = java.nio.file.Files.createTempFile(java.nio.file.Path.of("target"), "hbs", ".js");
        try {
            java.nio.file.Files.writeString(file, "var Handlebars = {precompile: function() { return 'ok'; }};");

            assertThat(RhinoPrecompiler.fromPath(file).precompile("")).isEqualTo("ok");
        } finally {
            java.nio.file.Files.deleteIfExists(file);
        }
        assertThatThrownBy(() -> RhinoPrecompiler.fromPath(java.nio.file.Path.of("target", "missing.js")))
                .isInstanceOf(java.io.UncheckedIOException.class);
    }

    @Test
    void rejectsMissingHandlebarsGlobal() {
        assertThatThrownBy(() -> new RhinoPrecompiler("var x = 1;")).isInstanceOf(IllegalArgumentException.class);
    }
}
