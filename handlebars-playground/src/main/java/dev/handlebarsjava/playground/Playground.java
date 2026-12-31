/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.playground;

import dev.handlebarsjava.Helper;
import dev.handlebarsjava.StandardEscapingStrategy;
import dev.handlebarsjava.TemplateException;
import dev.handlebarsjava.lint.Diagnostic;
import dev.handlebarsjava.lint.LintConfig;
import dev.handlebarsjava.lint.Linter;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.parser.HandlebarsParser;
import dev.handlebarsjava.parser.TemplatePolicy;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.tools.DiagnosticCollector;
import javax.tools.FileObject;
import javax.tools.ForwardingJavaFileManager;
import javax.tools.JavaFileManager;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/** JavaScript-facing entry points for the browser playground. */
public final class Playground {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String TEMPLATE_NAME = "playground.hbs";
    private static final String HELPERS_NAME = "dev.handlebarsjava.playground.generated.Helpers";
    private static final String HASH_DESCRIPTOR = Type.getDescriptor(Helper.Hash.class);
    private static final String HELPERS_SOURCE_PREFIX = """
            package dev.handlebarsjava.playground.generated;

            import dev.handlebarsjava.*;
            import dev.handlebarsjava.helper.*;
            import java.math.*;
            import java.time.*;
            import java.util.*;
            import org.jspecify.annotations.Nullable;

            @Helper.Provider
            public final class Helpers {
            """;
    private static final int HELPERS_LINE_OFFSET =
            (int) HELPERS_SOURCE_PREFIX.lines().count();
    private static final int HELPER_CACHE_SIZE = 32;
    private static final Map<String, CompiledHelpers> HELPER_CACHE = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, CompiledHelpers> eldest) {
            return size() > HELPER_CACHE_SIZE;
        }
    };

    private Playground() {}

    /**
     * Returns the Handlebars.java version embedded in the playground JAR manifest.
     *
     * @return the Handlebars.java version
     */
    public static String version() {
        var version = Playground.class.getPackage().getImplementationVersion();
        return version == null ? "unknown" : version;
    }

    /**
     * Renders a template and returns the output, AST, linter diagnostics, and any error as JSON.
     *
     * @param template Handlebars template source
     * @param inputJson JSON rendering context
     * @param partialsJson JSON object mapping partial names to source
     * @param optionsJson JSON rendering options
     * @return JSON response string
     */
    public static String render(String template, String inputJson, String partialsJson, String optionsJson) {
        return render(template, inputJson, partialsJson, optionsJson, "");
    }

    /**
     * Renders a template with optional user-defined Java helper methods.
     *
     * @param template Handlebars template source
     * @param inputJson JSON rendering context
     * @param partialsJson JSON object mapping partial names to source
     * @param optionsJson JSON rendering options
     * @param helperMethods Java method declarations placed inside a generated helper provider class
     * @return JSON response string
     */
    public static String render(
            String template, String inputJson, String partialsJson, String optionsJson, String helperMethods) {
        var started = System.nanoTime();
        var response = new LinkedHashMap<String, Object>();
        response.put("output", null);
        response.put("ast", null);
        response.put("diagnostics", new ArrayList<>());
        response.put("error", null);

        try {
            var options = readOptions(optionsJson);
            var context = parseJson(inputJson, "{}");
            var partials = readPartials(partialsJson);
            var lintConfig = LintConfig.builder()
                    .options(
                            options.compat() ? EnumSet.of(CompilerOption.COMPAT) : EnumSet.noneOf(CompilerOption.class))
                    .policy(options.policy())
                    .build();
            var findings = new Linter(lintConfig).lint(TEMPLATE_NAME, template);
            response.put(
                    "diagnostics", findings.stream().map(Playground::diagnostic).toList());
            response.put(
                    "ast",
                    new HandlebarsParser().analyze(TEMPLATE_NAME, template).toString());

            var compilerOptions = EnumSet.of(CompilerOption.GENERATE_AST);
            if (options.compat()) compilerOptions.add(CompilerOption.COMPAT);
            var handlebars = RuntimeHandlebars.builder()
                    .withOptions(compilerOptions)
                    .withPolicy(options.policy())
                    .withLoader(partials::get)
                    .withEscapingStrategy(options.escaping());

            if (helperMethods != null && !helperMethods.isBlank()) {
                handlebars.withHelpers(compileHelpers(helperMethods));
            }

            var engine = handlebars.build();
            var compiled = engine.getInlineTemplate(TEMPLATE_NAME, template);
            var renderer = engine.renderer(compiled);
            if (!options.fragment().isEmpty()) renderer = renderer.fragment(options.fragment());
            response.put("output", renderer.render(context));
        } catch (RuntimeException error) {
            response.put("error", describe(error));
        }

        response.put("durationMs", (System.nanoTime() - started) / 1_000_000.0);
        return JSON.writeValueAsString(response);
    }

    private static Class<?> compileHelpers(String methods) {
        CompiledHelpers cached;
        synchronized (HELPER_CACHE) {
            cached = HELPER_CACHE.get(methods);
        }
        if (cached != null) return cached.resolve();

        CompiledHelpers compiled;
        try {
            compiled = new CompiledHelpers(compileHelpersUncached(methods), null);
        } catch (HelperCompilationException error) {
            compiled = new CompiledHelpers(null, error);
        }

        synchronized (HELPER_CACHE) {
            HELPER_CACHE.put(methods, compiled);
        }
        return compiled.resolve();
    }

    private static Class<?> compileHelpersUncached(String methods) {
        var compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            throw new IllegalStateException("The Java compiler is unavailable in this browser runtime");
        }

        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        try (var standard = compiler.getStandardFileManager(diagnostics, Locale.ROOT, StandardCharsets.UTF_8);
                var files = new MemoryFileManager(standard)) {
            var source = new SourceFile(HELPERS_NAME, HELPERS_SOURCE_PREFIX + methods + "\n}");
            var compilerOptions = List.of("-proc:none", "-parameters", "-classpath", compilerClasspath());
            var success = Boolean.TRUE.equals(
                    compiler.getTask(null, files, diagnostics, compilerOptions, null, List.of(source))
                            .call());
            if (!success) throw compilationFailure(diagnostics);

            var byteCodes = files.byteCodes();
            byteCodes.computeIfPresent(HELPERS_NAME, (name, bytes) -> transformHelperClass(bytes));
            return new MemoryClassLoader(byteCodes, Playground.class.getClassLoader()).loadClass(HELPERS_NAME);
        } catch (IOException | ClassNotFoundException error) {
            throw new IllegalStateException("Unable to compile helper methods", error);
        }
    }

    /**
     * Makes package-private helper methods {@code public} and copies parameter names from the {@code MethodParameters}
     * attribute into bare {@code @Helper.Hash} annotations so hash binding works even when the runtime ignores
     * {@code -parameters}.
     */
    private static byte[] transformHelperClass(byte[] byteCode) {
        var reader = new ClassReader(byteCode);
        var writer = new ClassWriter(reader, 0);

        reader.accept(
                new ClassVisitor(Opcodes.ASM9, writer) {
                    @Override
                    public MethodVisitor visitMethod(
                            int access, String name, String descriptor, String signature, String[] exceptions) {
                        boolean isRegularMethod = !name.equals("<init>")
                                && !name.equals("<clinit>")
                                && (access & (Opcodes.ACC_SYNTHETIC | Opcodes.ACC_BRIDGE)) == 0;

                        if (isRegularMethod
                                && (access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED)) == 0) {
                            access |= Opcodes.ACC_PUBLIC;
                        }

                        var mv = super.visitMethod(access, name, descriptor, signature, exceptions);
                        if (!isRegularMethod) return mv;

                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            private final List<String> paramNames = new ArrayList<>();

                            @Override
                            public void visitParameter(String paramName, int paramAccess) {
                                paramNames.add(paramName);
                                super.visitParameter(paramName, paramAccess);
                            }

                            @Override
                            public AnnotationVisitor visitParameterAnnotation(
                                    int parameter, String annDescriptor, boolean visible) {
                                var av = super.visitParameterAnnotation(parameter, annDescriptor, visible);
                                if (!visible
                                        || !HASH_DESCRIPTOR.equals(annDescriptor)
                                        || parameter >= paramNames.size()) {
                                    return av;
                                }
                                var paramName = paramNames.get(parameter);
                                if (paramName == null || paramName.isBlank()) return av;

                                return new AnnotationVisitor(Opcodes.ASM9, av) {
                                    private boolean hasExplicitName;

                                    @Override
                                    public void visit(String attrName, Object value) {
                                        if ("value".equals(attrName) && value instanceof String s && !s.isBlank()) {
                                            hasExplicitName = true;
                                        }
                                        super.visit(attrName, value);
                                    }

                                    @Override
                                    public void visitEnd() {
                                        if (!hasExplicitName) {
                                            super.visit("value", paramName);
                                        }
                                        super.visitEnd();
                                    }
                                };
                            }
                        };
                    }
                },
                0);

        return writer.toByteArray();
    }

    private static String compilerClasspath() {
        var classpath = System.getProperty("java.class.path", "");
        var codeSource = Playground.class.getProtectionDomain().getCodeSource();
        if (codeSource == null) return classpath;
        try {
            var location = codeSource.getLocation().toURI().getPath();
            if (classpath.isBlank()) return location;
            return classpath + java.io.File.pathSeparator + location;
        } catch (java.net.URISyntaxException error) {
            throw new IllegalStateException("Unable to resolve the playground compiler classpath", error);
        }
    }

    private static HelperCompilationException compilationFailure(DiagnosticCollector<JavaFileObject> diagnostics) {
        var messages = new ArrayList<String>();
        long line = 0;
        long column = 0;
        for (var diagnostic : diagnostics.getDiagnostics()) {
            if (diagnostic.getKind() != javax.tools.Diagnostic.Kind.ERROR) continue;
            var userLine = diagnostic.getLineNumber() - HELPERS_LINE_OFFSET;
            if (line == 0 && userLine > 0) {
                line = userLine;
                column = diagnostic.getColumnNumber();
            }
            messages.add("line " + Math.max(1, userLine) + ":" + diagnostic.getColumnNumber() + ": "
                    + diagnostic.getMessage(Locale.ROOT));
        }
        return new HelperCompilationException(
                "Could not compile Java helper methods:\n" + String.join("\n", messages), line, column);
    }

    private record CompiledHelpers(Class<?> helperClass, HelperCompilationException error) {
        private Class<?> resolve() {
            if (error != null) throw error;
            return helperClass;
        }
    }

    private static final class SourceFile extends SimpleJavaFileObject {
        private final String source;

        private SourceFile(String className, String source) {
            super(URI.create("string:///" + className.replace('.', '/') + Kind.SOURCE.extension), Kind.SOURCE);
            this.source = source;
        }

        @Override
        public CharSequence getCharContent(boolean ignoreEncodingErrors) {
            return source;
        }
    }

    private static final class ByteCodeFile extends SimpleJavaFileObject {
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        private ByteCodeFile(String className, Kind kind) {
            super(URI.create("mem:///" + className.replace('.', '/') + kind.extension), kind);
        }

        @Override
        public OutputStream openOutputStream() {
            return bytes;
        }

        private byte[] bytes() {
            return bytes.toByteArray();
        }
    }

    private static final class MemoryFileManager extends ForwardingJavaFileManager<StandardJavaFileManager> {
        private final Map<String, ByteCodeFile> classes = new HashMap<>();

        private MemoryFileManager(StandardJavaFileManager fileManager) {
            super(fileManager);
        }

        @Override
        public JavaFileObject getJavaFileForOutput(
                JavaFileManager.Location location, String className, JavaFileObject.Kind kind, FileObject sibling) {
            var output = new ByteCodeFile(className, kind);
            classes.put(className, output);
            return output;
        }

        private Map<String, byte[]> byteCodes() {
            var result = new HashMap<String, byte[]>();
            classes.forEach((name, output) -> result.put(name, output.bytes()));
            return result;
        }
    }

    private static final class MemoryClassLoader extends ClassLoader {
        private final Map<String, byte[]> classes;

        private MemoryClassLoader(Map<String, byte[]> classes, ClassLoader parent) {
            super(parent);
            this.classes = classes;
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            var byteCode = classes.get(name);
            if (byteCode == null) return super.findClass(name);
            return defineClass(name, byteCode, 0, byteCode.length);
        }
    }

    private static final class HelperCompilationException extends RuntimeException {
        private final long line;
        private final long column;

        private HelperCompilationException(String message, long line, long column) {
            super(message);
            this.line = line;
            this.column = column;
        }
    }

    private static Object parseJson(String source, String defaultValue) {
        var json = source == null || source.isBlank() ? defaultValue : source;
        return JSON.readValue(json, Object.class);
    }

    private static Map<String, String> readPartials(String source) {
        var parsed = parseJson(source, "{}");
        if (!(parsed instanceof Map<?, ?> values)) {
            throw new IllegalArgumentException("Partials JSON must be an object mapping names to template strings");
        }
        var partials = new LinkedHashMap<String, String>();
        values.forEach((name, content) -> {
            if (!(name instanceof String) || !(content instanceof String)) {
                throw new IllegalArgumentException("Each partial must have a string name and string template source");
            }
            partials.put((String) name, (String) content);
        });
        return Map.copyOf(partials);
    }

    private static Options readOptions(String source) {
        var parsed = parseJson(source, "{}");
        if (!(parsed instanceof Map<?, ?> values)) {
            throw new IllegalArgumentException("Options JSON must be an object");
        }
        return new Options(
                booleanOption(values, "compat", false),
                escapingOption(values),
                stringOption(values, "fragment", ""),
                policyOption(values));
    }

    private static boolean booleanOption(Map<?, ?> values, String name, boolean defaultValue) {
        var value = values.get(name);
        if (value == null) return defaultValue;
        if (value instanceof Boolean result) return result;
        throw new IllegalArgumentException("Option '" + name + "' must be a boolean");
    }

    private static String stringOption(Map<?, ?> values, String name, String defaultValue) {
        var value = values.get(name);
        if (value == null) return defaultValue;
        if (value instanceof String result) return result;
        throw new IllegalArgumentException("Option '" + name + "' must be a string");
    }

    private static StandardEscapingStrategy escapingOption(Map<?, ?> values) {
        var value = stringOption(values, "escaping", "HTML");
        try {
            return StandardEscapingStrategy.valueOf(value);
        } catch (IllegalArgumentException error) {
            throw new IllegalArgumentException("Option 'escaping' must be HTML, JSON, CSV, or NONE", error);
        }
    }

    private static TemplatePolicy policyOption(Map<?, ?> values) {
        return switch (stringOption(values, "policy", "trusted")) {
            case "trusted" -> TemplatePolicy.trusted();
            case "placeholders" -> TemplatePolicy.placeholders();
            case "mustache" -> TemplatePolicy.mustache();
            case "builtins" -> TemplatePolicy.builtinsOnly();
            default ->
                throw new IllegalArgumentException(
                        "Option 'policy' must be trusted, placeholders, mustache, or builtins");
        };
    }

    private static Map<String, Object> diagnostic(Diagnostic finding) {
        var result = new LinkedHashMap<String, Object>();
        result.put("severity", finding.severity().name().toLowerCase(Locale.ROOT));
        result.put("rule", finding.rule());
        result.put("line", finding.line());
        result.put("column", finding.column());
        result.put("message", finding.message());
        return result;
    }

    private static Map<String, Object> describe(RuntimeException error) {
        var result = new LinkedHashMap<String, Object>();
        result.put("message", error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
        if (error instanceof TemplateException templateError) {
            result.put("line", templateError.getLine());
            result.put("column", templateError.getColumn());
        } else if (error instanceof JacksonException jsonError && jsonError.getLocation() != null) {
            result.put("line", jsonError.getLocation().getLineNr());
            result.put("column", jsonError.getLocation().getColumnNr());
        } else if (error instanceof HelperCompilationException compilationError) {
            result.put("line", compilationError.line);
            result.put("column", compilationError.column);
        } else {
            result.put("line", 0);
            result.put("column", 0);
        }
        return result;
    }

    private record Options(boolean compat, StandardEscapingStrategy escaping, String fragment, TemplatePolicy policy) {}
}
