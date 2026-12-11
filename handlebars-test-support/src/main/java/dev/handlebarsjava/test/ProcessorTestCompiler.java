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
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

final class ProcessorTestCompiler {
    private static final Pattern TEMPLATE_ERROR =
            Pattern.compile("(.+?):\\[(\\d+),(\\d+)\\] (.*?):\\n(.*)", Pattern.DOTALL);

    private ProcessorTestCompiler() {}

    /** Virtual template root; it only names the generated package and registry. */
    static final Path ROOT = Path.of("templates").toAbsolutePath().normalize();

    static Result compile(
            Map<String, String> templates,
            Collection<Class<?>> helpers,
            Set<CompilerOption> compilerOptions,
            String sourceName,
            String source)
            throws IOException {
        return compile(templates, helpers, compilerOptions, null, null, false, sourceName, source);
    }

    static Result compile(
            Map<String, String> templates,
            Collection<Class<?>> helpers,
            Set<CompilerOption> compilerOptions,
            @Nullable String delimiters,
            @Nullable String policy,
            boolean discoverHelpers,
            String sourceName,
            String source)
            throws IOException {
        // A valueless option makes the processor run; the in-memory processor supplies the templates.
        var options = new ArrayList<>(List.of("--release", "21", "-A" + HandlebarsProcessor.INPUT_DIRECTORIES));
        // The runtime engine only sees explicitly registered helpers, so build time must not discover more.
        if (!discoverHelpers) options.add("-A" + HandlebarsProcessor.DISCOVER_HELPERS + "=false");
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
        if (policy != null) {
            options.add("-A" + HandlebarsProcessor.POLICY + "=" + policy);
        }
        var compilation = Compiler.javac()
                .withProcessors(new InMemoryHandlebarsProcessor(ROOT, templates))
                .withOptions(options)
                .compile(JavaFileObjects.forSourceString(sourceName, source));
        if (compilation.status() != Compilation.Status.SUCCESS) {
            return new Result(compilation, null);
        }
        var classes = new LinkedHashMap<String, byte[]>();
        for (var file : compilation.generatedFiles()) {
            if (file.getKind() != javax.tools.JavaFileObject.Kind.CLASS) continue;
            var path = Path.of(file.toUri().getPath());
            var relative = path.subpath(1, path.getNameCount()).toString().replace('\\', '/');
            try (var input = file.openInputStream()) {
                classes.put(
                        relative.substring(0, relative.length() - ".class".length())
                                .replace('/', '.'),
                        input.readAllBytes());
            }
        }
        return new Result(compilation, classes);
    }

    record Result(Compilation compilation, @Nullable Map<String, byte[]> classes) {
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
            return path.startsWith(ROOT) ? ROOT.relativize(path).toString().replace('\\', '/') : reported;
        }

        String templateClassName(Path root, String templateName) {
            return HandlebarsCompiler.templateClassName(root, templateName);
        }

        InMemoryClassLoader classLoader() {
            if (classes == null) {
                throw new IllegalStateException("Cannot load classes from a failed compilation");
            }
            return new InMemoryClassLoader(classes, getClass().getClassLoader());
        }
    }

    static final class InMemoryClassLoader extends ClassLoader implements AutoCloseable {
        private final Map<String, byte[]> classes;

        InMemoryClassLoader(Map<String, byte[]> classes, ClassLoader parent) {
            super(parent);
            this.classes = classes;
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            var bytes = classes.get(name);
            if (bytes == null) throw new ClassNotFoundException(name);
            return defineClass(name, bytes, 0, bytes.length);
        }

        @Override
        public void close() {}
    }
}
