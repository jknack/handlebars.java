/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.test;

import com.google.testing.compile.Compilation;
import com.google.testing.compile.Compiler;
import com.google.testing.compile.JavaFileObjects;
import dev.handlebarsjava.TemplateException;
import dev.handlebarsjava.compiler.HandlebarsCompiler;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.processor.HandlebarsProcessor;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

final class ProcessorTestCompiler {
    private static final Pattern TEMPLATE_ERROR =
            Pattern.compile("(.+?):\\[(\\d+),(\\d+)\\] (.*?):\\n(.*)", Pattern.DOTALL);

    private ProcessorTestCompiler() {}

    static Result compile(
            Collection<Path> roots,
            Collection<Class<?>> helpers,
            Set<CompilerOption> compilerOptions,
            String sourceName,
            String source)
            throws IOException {
        return compile(roots, helpers, compilerOptions, null, sourceName, source);
    }

    static Result compile(
            Collection<Path> roots,
            Collection<Class<?>> helpers,
            Set<CompilerOption> compilerOptions,
            @Nullable String delimiters,
            String sourceName,
            String source)
            throws IOException {
        var options = new ArrayList<>(List.of(
                "--release",
                "21",
                "-A" + HandlebarsProcessor.INPUT_DIRECTORIES + "="
                        + roots.stream()
                                .map(Path::toString)
                                .collect(java.util.stream.Collectors.joining(File.pathSeparator))));
        if (!helpers.isEmpty()) {
            options.add("-A" + HandlebarsProcessor.KNOWN_HELPERS + "="
                    + helpers.stream().map(Class::getName).collect(java.util.stream.Collectors.joining(",")));
        }
        if (!compilerOptions.isEmpty()) {
            options.add("-A" + HandlebarsProcessor.COMPILER_OPTIONS + "="
                    + compilerOptions.stream().map(Enum::name).collect(java.util.stream.Collectors.joining(",")));
        }
        if (delimiters != null) {
            options.add("-A" + HandlebarsProcessor.DELIMITERS + "=" + delimiters);
        }
        var compilation = Compiler.javac()
                .withProcessors(new HandlebarsProcessor())
                .withOptions(options)
                .compile(JavaFileObjects.forSourceString(sourceName, source));
        if (compilation.status() != Compilation.Status.SUCCESS) {
            return new Result(compilation, null, roots);
        }
        var classes = Files.createTempDirectory("handlebars-compiled-tests");
        for (var file : compilation.generatedFiles()) {
            if (file.getKind() != javax.tools.JavaFileObject.Kind.CLASS) continue;
            var path = Path.of(file.toUri().getPath());
            var relative = path.subpath(1, path.getNameCount());
            var target = classes.resolve(relative);
            Files.createDirectories(target.getParent());
            try (var input = file.openInputStream()) {
                Files.copy(input, target);
            }
        }
        return new Result(compilation, classes, roots);
    }

    record Result(Compilation compilation, @Nullable Path classes, Collection<Path> roots) {
        boolean succeeded() {
            return compilation.status() == Compilation.Status.SUCCESS;
        }

        String diagnostics() {
            return compilation.diagnostics().stream()
                    .map(Object::toString)
                    .collect(java.util.stream.Collectors.joining("\n"));
        }

        TemplateException templateException() {
            for (var diagnostic : compilation.diagnostics()) {
                if (diagnostic.getKind() != javax.tools.Diagnostic.Kind.ERROR) continue;
                var matcher = TEMPLATE_ERROR.matcher(diagnostic.getMessage(null));
                if (matcher.find()) {
                    var evidence = matcher.group(5)
                            .lines()
                            .map(line -> line.startsWith("  ") ? line.substring(2) : line)
                            .collect(java.util.stream.Collectors.joining("\n"));
                    return TemplateException.build(
                            relativeName(matcher.group(1)),
                            Integer.parseInt(matcher.group(2)),
                            Integer.parseInt(matcher.group(3)),
                            matcher.group(4),
                            evidence);
                }
            }
            throw new IllegalStateException("Compilation failed:\n" + diagnostics());
        }

        private String relativeName(String reported) {
            var path = Path.of(reported);
            for (var root : roots) {
                var absolute = root.toAbsolutePath().normalize();
                if (path.startsWith(absolute)) {
                    return absolute.relativize(path).toString().replace('\\', '/');
                }
            }
            return reported;
        }

        String templateClassName(Path root, String templateName) {
            return HandlebarsCompiler.templateClassName(root, templateName);
        }

        URLClassLoader classLoader() throws IOException {
            if (classes == null) {
                throw new IllegalStateException("Cannot load classes from a failed compilation");
            }
            return new URLClassLoader(
                    new URL[] {classes.toUri().toURL()}, getClass().getClassLoader()) {
                @Override
                public void close() throws IOException {
                    try {
                        super.close();
                    } finally {
                        deleteClasses(classes);
                    }
                }
            };
        }

        private static void deleteClasses(Path classes) throws IOException {
            try (var files = Files.walk(classes)) {
                for (var file :
                        files.sorted(java.util.Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(file);
                }
            }
        }
    }
}
