/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.processor;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.testing.compile.Compiler;
import com.google.testing.compile.JavaFileObjects;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HandlebarsProcessorOptionsTest {
    private static final String PLAIN = "package example; public class Unused {}";

    @TempDir
    Path directory;

    @Test
    void reportsInvalidOptions() throws Exception {
        var root = templates("hello {{name}}");
        assertThat(errors(root, Map.of(HandlebarsProcessor.COMPILER_OPTIONS, "STRICT, NOPE")))
                .startsWith("Handlebars: Unknown compiler option: NOPE")
                .endsWith("(set with -Ahandlebars.compilerOptions)");
        assertThat(errors(root, Map.of(HandlebarsProcessor.DELIMITERS, "<%")))
                .startsWith("Handlebars: Delimiters must be '<start> <end>'")
                .endsWith("(set with -Ahandlebars.delimiters)");
        assertThat(errors(root, Map.of(HandlebarsProcessor.POLICY, "nope")))
                .startsWith("Handlebars: Policy must be one of")
                .endsWith("(set with -Ahandlebars.policy)");
        assertThat(errors(root, Map.of(HandlebarsProcessor.EXTENSIONS, "hbs, a/b")))
                .startsWith("Handlebars: Invalid template extension: ' a/b'")
                .endsWith("(set with -Ahandlebars.extensions)");
    }

    @Test
    void reportsUnknownAliasesAndMissingProviderDependencies() throws Exception {
        var root = templates("hello");
        assertThat(errors(root, Map.of(HandlebarsProcessor.KNOWN_HELPERS, "@unknown")))
                .contains("Unknown helper provider alias '@unknown'", "@json", "@string")
                .endsWith("(set with -Ahandlebars.knownHelpers)");
        for (var alias : List.of("@json", "@precompile")) {
            assertThat(errors(root, Map.of(HandlebarsProcessor.KNOWN_HELPERS, alias)))
                    .contains("Helper provider alias '" + alias + "' requires", "on the compile classpath")
                    .endsWith("(set with -Ahandlebars.knownHelpers)");
        }
    }

    @Test
    void readsTemplatesWithConfiguredExtensions() throws Exception {
        var root = Files.createDirectories(directory.resolve("views"));
        Files.writeString(root.resolve("page.mustache"), "page {{name}}");
        Files.writeString(root.resolve("layout.html"), "layout");
        Files.writeString(root.resolve("ignored.hbs"), "ignored");
        assertThat(generatedClasses(root, Map.of(HandlebarsProcessor.EXTENSIONS, "mustache, .html")))
                .contains("views.PageTemplate", "views.LayoutTemplate")
                .doesNotContain("views.IgnoredTemplate");
        assertThat(generatedClasses(root, Map.of()))
                .contains("views.IgnoredTemplate")
                .doesNotContain("views.PageTemplate");
    }

    @Test
    void reportsMissingInputDirectoryWithTheOptionToFix() {
        var missing = directory.resolve("missing");
        assertThat(errors(missing, Map.of()))
                .isEqualTo("Handlebars: Template input directory does not exist: " + missing
                        + " (set with -Ahandlebars.inputDirectories)");
    }

    @Test
    void acceptsEveryPolicyAndDebugOutput() throws Exception {
        var root = templates("hello {{name}}");
        for (var policy : List.of("trusted", "placeholders", "mustache", "builtins", " ", "")) {
            var options = Map.of(
                    HandlebarsProcessor.POLICY,
                    policy,
                    HandlebarsProcessor.DEBUG,
                    "true",
                    HandlebarsProcessor.COMPILER_OPTIONS,
                    "STRICT,, GENERATE_AST",
                    HandlebarsProcessor.KNOWN_HELPERS,
                    " ,runtimeOne, ",
                    HandlebarsProcessor.DELIMITERS,
                    "  ");
            assertThat(errors(root, options)).as(policy).isEmpty();
        }
        assertThat(errors(root, Map.of(HandlebarsProcessor.DEBUG, "1"))).isEmpty();
    }

    @Test
    void reportsEmptyOrMissingInputDirectories() throws Exception {
        var empty = Files.createDirectories(directory.resolve("empty"));
        assertThat(errors(empty, Map.of())).isEmpty();
        assertThat(errors(directory.resolve("missing"), Map.of())).isNotNull();
        assertThat(errors(null, Map.of(HandlebarsProcessor.DEBUG, "true"))).isEmpty();
    }

    @Test
    void handlesBlankOptionValuesAndCollidingRoots() throws Exception {
        var root = templates("hello");
        var other = Files.createDirectories(directory.resolve("other"));
        Files.writeString(other.resolve("hello.hbs"), "again");
        for (var blank : List.of("", " ")) {
            assertThat(errors(
                            null,
                            Map.of(
                                    HandlebarsProcessor.INPUT_DIRECTORIES,
                                    blank,
                                    HandlebarsProcessor.KNOWN_HELPERS,
                                    blank,
                                    HandlebarsProcessor.COMPILER_OPTIONS,
                                    blank,
                                    HandlebarsProcessor.DELIMITERS,
                                    blank,
                                    HandlebarsProcessor.POLICY,
                                    blank)))
                    .isEmpty();
        }
        var both = root + java.io.File.pathSeparator + other;
        assertThat(errors(null, Map.of(HandlebarsProcessor.INPUT_DIRECTORIES, both)))
                .isNotNull();
        assertThat(errors(root, Map.of(HandlebarsProcessor.KNOWN_HELPERS, "example.Missing.method,other.Gone")))
                .isNotNull();
    }

    @Test
    void honoursInlineDelimitersAndAstGeneration() throws Exception {
        var sources = Map.of("example.Angle", """
                package example;
                import dev.handlebarsjava.ModelTemplate;
                @ModelTemplate(startDelimiter = "<%", endDelimiter = "%>", value = "A <% name %>")
                public record Angle(String name) {}
                """, "example.Plain", """
                package example;
                import dev.handlebarsjava.ModelTemplate;
                @ModelTemplate("P {{name}}")
                public record Plain(String name) {}
                """, "example.Clash", """
                package example;
                import dev.handlebarsjava.ModelTemplate;
                @ModelTemplate(name = "a/b.hbs", value = "x")
                public record Clash() {}
                """);
        var compilation = Compiler.javac()
                .withProcessors(new HandlebarsProcessor())
                .withOptions(
                        "-A" + HandlebarsProcessor.COMPILER_OPTIONS + "=GENERATE_AST",
                        "-A" + HandlebarsProcessor.POLICY + "=builtins")
                .compile(sources.entrySet().stream()
                        .map(e -> JavaFileObjects.forSourceString(e.getKey(), e.getValue()))
                        .toList());
        assertThat(compilation.diagnostics().stream()
                        .filter(d -> d.getKind() == Diagnostic.Kind.ERROR)
                        .toList())
                .isEmpty();
    }

    @Test
    void rejectsInlineTemplatesOnUnsupportedElements() throws Exception {
        var compilation = Compiler.javac()
                .withProcessors(new HandlebarsProcessor())
                .compile(JavaFileObjects.forSourceString("example.Marker", """
                        package example;
                        import dev.handlebarsjava.ModelTemplate;
                        @ModelTemplate("x")
                        public interface Marker {}
                        """));
        assertThat(compilation.diagnostics()).isNotNull();
    }

    @Test
    void checksTheRealOutputDirectory() throws Exception {
        var root = templates("hello");
        for (var output : List.of("target/classes", "other/classes")) {
            var classes = Files.createDirectories(
                    directory.resolve(output.replace('/', '_')).resolve(output));
            var source = directory.resolve(output.replace('/', '_') + ".java");
            Files.writeString(source, "package example; class Unused {}");
            var compiler = ToolProvider.getSystemJavaCompiler();
            var diagnostics = new DiagnosticCollector<JavaFileObject>();
            try (var manager = compiler.getStandardFileManager(diagnostics, null, null)) {
                var options = new ArrayList<>(List.of(
                        "-d",
                        classes.toString(),
                        "-cp",
                        System.getProperty("java.class.path"),
                        "-A" + HandlebarsProcessor.INPUT_DIRECTORIES + "=" + root,
                        "-A" + HandlebarsProcessor.DEBUG + "=true"));
                var task = compiler.getTask(
                        new StringWriter(), manager, diagnostics, options, null, manager.getJavaFileObjects(source));
                task.setProcessors(List.of(new HandlebarsProcessor()));
                task.call();
            }
            assertThat(diagnostics.getDiagnostics().stream()
                            .filter(d -> d.getKind() == Diagnostic.Kind.ERROR)
                            .toList())
                    .isEmpty();
        }
    }

    private Path templates(String content) throws IOException {
        var root = Files.createDirectories(directory.resolve("templates"));
        Files.writeString(root.resolve("hello.hbs"), content);
        return root;
    }

    private List<String> generatedClasses(Path root, Map<String, String> processorOptions) {
        var options = new ArrayList<String>();
        options.add("-A" + HandlebarsProcessor.INPUT_DIRECTORIES + "=" + root);
        processorOptions.forEach((k, v) -> options.add("-A" + k + "=" + v));
        var compilation = Compiler.javac()
                .withProcessors(new HandlebarsProcessor())
                .withOptions(options)
                .compile(JavaFileObjects.forSourceString("example.Unused", PLAIN));
        assertThat(compilation.errors()).isEmpty();
        return compilation.generatedSourceFiles().stream()
                .map(file -> file.getName()
                        .replaceFirst("^/SOURCE_OUTPUT/", "")
                        .replace(".java", "")
                        .replace('/', '.'))
                .toList();
    }

    private String errors(Path root, Map<String, String> processorOptions) {
        var options = new ArrayList<String>();
        if (root != null) options.add("-A" + HandlebarsProcessor.INPUT_DIRECTORIES + "=" + root);
        processorOptions.forEach((k, v) -> options.add("-A" + k + "=" + v));
        var compilation = Compiler.javac()
                .withProcessors(new HandlebarsProcessor())
                .withOptions(options)
                .compile(JavaFileObjects.forSourceString("example.Unused", PLAIN));
        return compilation.errors().stream().map(d -> d.getMessage(null)).collect(Collectors.joining("\n"));
    }
}
