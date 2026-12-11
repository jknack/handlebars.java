/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.processor;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.util.Trees;
import dev.handlebarsjava.Helper;
import dev.handlebarsjava.ModelTemplate;
import dev.handlebarsjava.TemplateException;
import dev.handlebarsjava.compiler.HandlebarsCompiler;
import dev.handlebarsjava.compiler.TemplateSourceGenerator;
import dev.handlebarsjava.compiler.UnresolvedTypeException;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.parser.HandlebarsParser;
import dev.handlebarsjava.parser.ParsedTemplate;
import dev.handlebarsjava.parser.TemplateExtensions;
import dev.handlebarsjava.parser.TemplatePolicy;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.annotation.processing.SupportedOptions;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;
import javax.tools.Diagnostic;
import javax.tools.StandardLocation;
import org.jspecify.annotations.Nullable;

/** Generates templates in the same javac invocation as their models and annotated helper providers. */
@SupportedAnnotationTypes("*")
@SupportedOptions({
    HandlebarsProcessor.INPUT_DIRECTORIES,
    HandlebarsProcessor.KNOWN_HELPERS,
    HandlebarsProcessor.DISCOVER_HELPERS,
    HandlebarsProcessor.COMPILER_OPTIONS,
    HandlebarsProcessor.DELIMITERS,
    HandlebarsProcessor.EXTENSIONS,
    HandlebarsProcessor.POLICY,
    HandlebarsProcessor.DEBUG
})
public class HandlebarsProcessor extends AbstractProcessor {
    /** Annotation processor option specifying template root directories separated by {@link File#pathSeparator}. */
    public static final String INPUT_DIRECTORIES = "handlebars.inputDirectories";
    /** Annotation processor option listing known helper classes, methods, or names. */
    public static final String KNOWN_HELPERS = "handlebars.knownHelpers";
    /** Annotation processor option controlling automatic discovery of {@link #HELPERS_DESCRIPTOR} resources. */
    public static final String DISCOVER_HELPERS = "handlebars.discoverHelpers";
    /** Classpath descriptor resource listing helper provider classes or method references. */
    public static final String HELPERS_DESCRIPTOR = "META-INF/handlebars/helpers";
    /** Annotation processor option specifying comma-separated {@link CompilerOption} names. */
    public static final String COMPILER_OPTIONS = "handlebars.compilerOptions";
    /** Annotation processor option specifying default opening and closing delimiters as {@code "<start> <end>"}. */
    public static final String DELIMITERS = "handlebars.delimiters";
    /** Comma-separated template file extensions; defaults to {@code .hbs,.hbs.html}. */
    public static final String EXTENSIONS = "handlebars.extensions";
    /** One of {@code trusted} (default), {@code placeholders}, {@code mustache}, or {@code builtins}. */
    public static final String POLICY = "handlebars.policy";
    /** Annotation processor option enabling verbose diagnostic notes when present. */
    public static final String DEBUG = "handlebars.debug";
    /** Output resource path listing generated Java source files produced during compilation. */
    public static final String GENERATED_FILES = "META-INF/handlebars/generated-files.txt";

    /** Creates the Handlebars annotation processor. */
    public HandlebarsProcessor() {}

    private Map<Path, List<ParsedTemplate>> templates;
    private int roundNumber;
    private final List<Element> origins = new ArrayList<>();
    private final Set<String> discoveredHelpers = new TreeSet<>();
    private boolean finished;
    private String unresolved;
    private @Nullable Element unresolvedElement;
    private @Nullable String unresolvedDiagnostic;

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
        roundNumber++;
        if (finished) return false;
        if (round.processingOver()) {
            if (unresolved != null) {
                error(unresolved, unresolvedElement);
            }
            return false;
        }
        try {
            var outputUri = processingEnv
                    .getFiler()
                    .getResource(StandardLocation.CLASS_OUTPUT, "", ".handlebars-output")
                    .toUri();
            if ("file".equalsIgnoreCase(outputUri.getScheme())) {
                var classOutput = Path.of(outputUri).getParent().normalize();
                if (!isSupportedOutputDirectory(classOutput)) {
                    finished = true;
                    debug("skipping processor: unsupported class output directory=" + classOutput);
                    return false;
                }
                debug("class output directory=" + classOutput);
            } else {
                debug("class output location is not a filesystem path; output-directory check skipped: " + outputUri);
            }
        } catch (IOException e) {
            finished = true;
            error(e.getMessage());
            return false;
        }
        var inlineElements = round.getElementsAnnotatedWith(ModelTemplate.class);
        if (!processingEnv.getOptions().containsKey(INPUT_DIRECTORIES) && inlineElements.isEmpty()) return false;
        origins.addAll(round.getRootElements());
        for (var annotated : round.getElementsAnnotatedWith(Helper.Provider.class)) {
            if (annotated instanceof TypeElement type) {
                discoveredHelpers.add(type.getQualifiedName().toString());
            }
        }
        for (var annotated : round.getElementsAnnotatedWith(Helper.Method.class)) {
            if ((annotated.getKind() == ElementKind.METHOD || annotated.getKind() == ElementKind.ENUM_CONSTANT)
                    && annotated.getEnclosingElement() instanceof TypeElement type) {
                discoveredHelpers.add(type.getQualifiedName().toString());
            }
        }
        debug("round " + roundNumber + ": root elements=" + round.getRootElements());
        debug("round " + roundNumber + ": @Helper.Provider/@Helper.Method classes discovered so far="
                + discoveredHelpers);
        debug("round " + roundNumber + ": @ModelTemplate elements=" + inlineElements);
        try {
            var policy = policy();
            Set<CompilerOption> compilerOptions = compilerOptions();
            if (!policy.isTrusted()) {
                // Backstop for what the syntax alone cannot decide: {{foo}} stays a property.
                var restricted = EnumSet.noneOf(CompilerOption.class);
                restricted.addAll(compilerOptions);
                restricted.add(CompilerOption.KNOWN_HELPERS_ONLY);
                compilerOptions = restricted;
            }
            var delimiters = delimiters();
            var extensions = extensions();
            debug("compiler options=" + compilerOptions);
            debug("-A" + EXTENSIONS + "=" + extensions);
            debug("-A" + INPUT_DIRECTORIES + "=" + processingEnv.getOptions().get(INPUT_DIRECTORIES));
            debug("-A" + KNOWN_HELPERS + "=" + processingEnv.getOptions().get(KNOWN_HELPERS));
            if (templates == null) {
                templates = readTemplates(
                        processingEnv.getOptions().get(INPUT_DIRECTORIES),
                        compilerOptions,
                        policy,
                        delimiters,
                        extensions);
            }
            for (var entry : templates.entrySet()) {
                debug("templates in " + entry.getKey() + ": "
                        + entry.getValue().stream()
                                .map(ParsedTemplate::templateName)
                                .toList());
            }
            var configuredHelpers = knownHelpers();
            var helperClasses = new TreeSet<>(discoveredHelpers);
            for (var name : configuredHelpers) {
                var separator = name.lastIndexOf('.');
                if (separator > 0 && processingEnv.getElementUtils().getTypeElement(name) == null) {
                    var owner = name.substring(0, separator);
                    if (!configuredHelpers.contains(owner)) helperClasses.remove(owner);
                }
            }
            configuredHelpers.stream().filter(name -> name.contains(".")).forEach(helperClasses::add);
            var runtimeHelpers = configuredHelpers.stream()
                    .filter(name -> !name.contains("."))
                    .toList();
            debug("helper providers/methods registered=" + helperClasses);
            debug("runtime helper names=" + runtimeHelpers);
            var compiler = HandlebarsCompiler.forProcessing(
                    processingEnv, helperClasses, compilerOptions, runtimeHelpers, extensions);
            if (processingEnv.getOptions().containsKey(DEBUG)) {
                compiler.describeKnownHelpers().forEach(h -> debug("known helper: " + h));
            }
            var sources = new LinkedHashMap<String, String>();
            var inlineTemplates = new LinkedHashMap<String, List<ParsedTemplate>>();
            var inlineModels = new java.util.IdentityHashMap<ParsedTemplate, String>();
            var inlineOrigins = new java.util.IdentityHashMap<ParsedTemplate, Element>();
            var parser = new HandlebarsParser();
            for (var element : inlineElements) {
                if (!(element instanceof TypeElement type)) {
                    throw new ProcessorError("@ModelTemplate can only annotate a class or record.", element);
                }
                var modelName = type.getQualifiedName().toString();
                var annotation = type.getAnnotation(ModelTemplate.class);
                var templateName = ModelTemplate.Names.resolve(
                        annotation, type.getSimpleName().toString());
                var packageName = processingEnv
                        .getElementUtils()
                        .getPackageOf(type)
                        .getQualifiedName()
                        .toString();
                var start = annotation.startDelimiter().isEmpty() ? delimiters[0] : annotation.startDelimiter();
                var end = annotation.endDelimiter().isEmpty() ? delimiters[1] : annotation.endDelimiter();
                var parsed = parser.parse(
                        templateName,
                        errorOrigin(type, templateName),
                        start + "@model " + modelName + end + "\n" + annotation.value(),
                        compilerOptions,
                        policy,
                        start,
                        end);
                if (compilerOptions.contains(CompilerOption.GENERATE_AST)) {
                    // The model directive above is compiler metadata, not part of the annotation source.
                    parsed = new ParsedTemplate(
                            parsed.templateName(),
                            parsed.instructions(),
                            parsed.errorReporter(),
                            parsed.declaredType(),
                            parsed.dynamicNames(),
                            parsed.fragments(),
                            parser.analyze(templateName, annotation.value(), start, end));
                }
                inlineModels.put(parsed, modelName);
                inlineOrigins.put(parsed, type);
                inlineTemplates
                        .computeIfAbsent(packageName, ignored -> new ArrayList<>())
                        .add(parsed);
            }
            for (var entry : inlineTemplates.entrySet()) {
                var packageTemplates = entry.getValue();
                packageTemplates.sort(Comparator.comparing(ParsedTemplate::templateName));
                for (var template : packageTemplates) {
                    var model = inlineModels.get(template);
                    var name = HandlebarsCompiler.inlineTemplateClassName(model);
                    var origin = inlineOrigins.get(template);
                    String generated;
                    try {
                        generated = compiler.compileInlineTemplate(model, template);
                    } catch (UnresolvedTypeException e) {
                        unresolvedDiagnostic = null;
                        unresolvedElement = origin;
                        throw e;
                    }
                    if (sources.putIfAbsent(name, generated) != null) {
                        throw new ProcessorError(
                                "Generated class name collision for inline template: " + template.templateName(),
                                origin);
                    }
                }
                var registry = HandlebarsCompiler.inlineRegistryClassName(entry.getKey());
                if (sources.containsKey(registry)) {
                    throw new IllegalArgumentException("Generated class name collision for registry: " + registry);
                }
                sources.put(
                        registry, compiler.compileInlineRegistry(entry.getKey(), packageTemplates, inlineModels::get));
            }
            for (var entry : templates.entrySet()) {
                var root = entry.getKey();
                for (var template : entry.getValue()) {
                    var name = HandlebarsCompiler.templateClassName(root, template.templateName(), extensions);
                    if (sources.containsKey(name)) {
                        throw new IllegalArgumentException(
                                "Generated class name collision for template: " + template.templateName());
                    }
                    var file = root.resolve(template.templateName());
                    try {
                        sources.put(name, compiler.compile(root, template));
                    } catch (UnresolvedTypeException e) {
                        unresolvedDiagnostic = unresolvedModel(file, template, e);
                        unresolvedElement = null;
                        throw e;
                    } catch (TemplateException e) {
                        throw new ProcessorError(TemplateSourceGenerator.diagnostic(file.toString(), e), null);
                    }
                }
                var registry = HandlebarsCompiler.registryClassName(root);
                if (sources.containsKey(registry)) {
                    throw new IllegalArgumentException("Generated class name collision for registry: " + registry);
                }
                sources.put(registry, compiler.compileRegistry(root, entry.getValue()));
            }
            for (var source : sources.entrySet()) {
                var file = processingEnv.getFiler().createSourceFile(source.getKey(), origins.toArray(Element[]::new));
                try (var writer = file.openWriter()) {
                    writer.write(source.getValue());
                }
            }
            var generatedFiles = new TreeSet<String>();
            for (var name : sources.keySet()) {
                generatedFiles.add(name.replace('.', '/') + ".java");
            }
            var manifest = processingEnv
                    .getFiler()
                    .createResource(
                            StandardLocation.CLASS_OUTPUT, "", GENERATED_FILES, origins.toArray(Element[]::new));
            try (var writer = manifest.openWriter()) {
                if (!generatedFiles.isEmpty()) {
                    writer.write(String.join("\n", generatedFiles));
                    writer.write("\n");
                }
            }
            finished = true;
        } catch (UnresolvedTypeException e) {
            // Another processor may generate this model/helper in a subsequent round.
            unresolved = unresolvedDiagnostic == null ? e.getMessage() : unresolvedDiagnostic;
            debug("round " + roundNumber + ": unresolved type, retrying in next round: " + unresolved);
        } catch (ConfigurationError e) {
            finished = true;
            error("Handlebars: " + e.getMessage() + " (set with -A" + e.option + ")");
        } catch (ProcessorError e) {
            finished = true;
            error(e.getMessage(), e.element);
        } catch (TemplateException e) {
            finished = true;
            var name = e.getTemplateName();
            error(name == null ? e.getMessage() : TemplateSourceGenerator.diagnostic(name, e));
        } catch (IOException | IllegalArgumentException | IllegalStateException e) {
            finished = true;
            error(e.getMessage());
        }
        // Never claim annotations belonging to application processors.
        return false;
    }

    private Collection<String> knownHelpers() {
        var helpers = new TreeSet<String>();
        var value = processingEnv.getOptions().get(KNOWN_HELPERS);
        if (value != null && !value.isBlank()) {
            Arrays.stream(value.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .forEach(helpers::add);
        }
        if (!"false".equalsIgnoreCase(processingEnv.getOptions().get(DISCOVER_HELPERS))) {
            helpers.addAll(descriptorHelpers());
        }
        return helpers;
    }

    /**
     * Reads {@value #HELPERS_DESCRIPTOR} descriptors from dependencies. Entries are separated by commas or line breaks
     * and use the same forms as {@code handlebars.knownHelpers}. Descriptors are read as text; nothing is loaded.
     */
    private Collection<String> descriptorHelpers() {
        var contents = new ArrayList<String>();
        try {
            var resources = getClass().getClassLoader().getResources(HELPERS_DESCRIPTOR);
            while (resources.hasMoreElements()) {
                try (InputStream in = resources.nextElement().openStream()) {
                    contents.add(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                }
            }
        } catch (IOException e) {
            debug("unable to read " + HELPERS_DESCRIPTOR + " from the processor class loader: " + e.getMessage());
        }
        // The compile classpath is not visible to the processor class loader when a processor path is used.
        try {
            var file = processingEnv.getFiler().getResource(StandardLocation.CLASS_PATH, "", HELPERS_DESCRIPTOR);
            contents.add(file.getCharContent(true).toString());
        } catch (IOException | RuntimeException e) {
            debug("no " + HELPERS_DESCRIPTOR + " on the compile classpath");
        }
        var helpers = new TreeSet<String>();
        for (var content : contents) {
            content.lines()
                    .map(line -> line.startsWith("#") ? "" : line)
                    .flatMap(line -> Arrays.stream(line.split(",")))
                    .map(String::trim)
                    .filter(entry -> !entry.isEmpty())
                    .forEach(helpers::add);
        }
        debug("helpers discovered from " + HELPERS_DESCRIPTOR + "=" + helpers);
        return helpers;
    }

    private Set<CompilerOption> compilerOptions() {
        var configured = processingEnv.getOptions().get(COMPILER_OPTIONS);
        if (configured == null || configured.isBlank()) {
            return Set.of();
        }
        var options = EnumSet.noneOf(CompilerOption.class);
        for (var value : configured.split(",")) {
            var name = value.trim();
            if (!name.isEmpty()) {
                try {
                    options.add(CompilerOption.valueOf(name));
                } catch (IllegalArgumentException e) {
                    throw new ConfigurationError(
                            COMPILER_OPTIONS,
                            "Unknown compiler option: " + name + ". Expected one of "
                                    + Arrays.toString(CompilerOption.values()));
                }
            }
        }
        return options;
    }

    /** Parses {@code handlebars.delimiters} as "start end", defaulting to {{ and }}. */
    private String[] delimiters() {
        var configured = processingEnv.getOptions().get(DELIMITERS);
        if (configured == null || configured.isBlank()) {
            return new String[] {"{{", "}}"};
        }
        var parts = configured.trim().split("\\s+");
        if (parts.length != 2) {
            throw new ConfigurationError(DELIMITERS, "Delimiters must be '<start> <end>', got: '" + configured + "'");
        }
        return parts;
    }

    /** Parses {@code handlebars.extensions}, defaulting to {@code .hbs} and {@code .hbs.html}. */
    private TemplateExtensions extensions() {
        try {
            return TemplateExtensions.parse(processingEnv.getOptions().get(EXTENSIONS));
        } catch (IllegalArgumentException e) {
            throw new ConfigurationError(EXTENSIONS, e.getMessage());
        }
    }

    private TemplatePolicy policy() {
        var configured = processingEnv.getOptions().get(POLICY);
        if (configured == null || configured.isBlank()) {
            return TemplatePolicy.trusted();
        }
        return switch (configured.trim()) {
            case "trusted" -> TemplatePolicy.trusted();
            case "placeholders" -> TemplatePolicy.placeholders();
            case "mustache" -> TemplatePolicy.mustache();
            case "builtins" -> TemplatePolicy.builtinsOnly();
            default ->
                throw new ConfigurationError(
                        POLICY,
                        "Policy must be one of trusted, placeholders, mustache, builtins; got: '" + configured + "'");
        };
    }

    /**
     * Reads and parses the templates to compile, grouped by their root. Override to supply templates that do not
     * live in {@link #INPUT_DIRECTORIES}.
     *
     * @param configured value of {@link #INPUT_DIRECTORIES}, or {@code null} when it has no value
     * @param options compiler options controlling parsing and AST retention
     * @param policy capability policy enforced during parsing
     * @param delimiters initial opening and closing delimiters
     * @param extensions template file extensions to include
     * @return parsed templates grouped by root
     * @throws IOException if a template cannot be read or fails to parse
     */
    protected Map<Path, List<ParsedTemplate>> readTemplates(
            @Nullable String configured,
            Set<CompilerOption> options,
            TemplatePolicy policy,
            String[] delimiters,
            TemplateExtensions extensions)
            throws IOException {
        var roots = configured == null || configured.isBlank()
                ? List.<Path>of()
                : Arrays.stream(configured.split(Pattern.quote(File.pathSeparator)))
                        .map(Path::of)
                        .toList();
        for (var root : roots) {
            if (!Files.isDirectory(root)) {
                throw new ConfigurationError(
                        INPUT_DIRECTORIES,
                        "Template input directory does not exist: "
                                + root.toAbsolutePath().normalize());
            }
        }
        return TemplateSourceGenerator.readTemplates(roots, options, policy, delimiters[0], delimiters[1], extensions);
    }

    static boolean isSupportedOutputDirectory(Path output) {
        return output.endsWith(Path.of("target", "classes"))
                || output.endsWith(Path.of("build", "classes", "java", "main"));
    }

    private void debug(String message) {
        if (processingEnv.getOptions().containsKey(DEBUG)) {
            processingEnv.getMessager().printMessage(Diagnostic.Kind.NOTE, "Handlebars[debug]: " + message);
        }
    }

    /**
     * Where errors in an inline template are reported: the Java file declaring it, the line where the template text
     * starts and, for text blocks, its indentation. The synthetic {@code @model} line the processor prepends is hidden.
     * Falls back to the template name when javac does not expose the source.
     */
    private HandlebarsParser.ErrorOrigin errorOrigin(Element element, String fallback) {
        var unknown = new HandlebarsParser.ErrorOrigin(fallback, 1, 1, 0);
        try {
            var trees = Trees.instance(processingEnv);
            var path = trees.getPath(element);
            if (path == null) return unknown;
            var unit = path.getCompilationUnit();
            var uri = unit.getSourceFile().toUri();
            if (!"file".equalsIgnoreCase(uri.getScheme())) return unknown;
            var start = templateStart(trees, unit, element);
            return new HandlebarsParser.ErrorOrigin(Path.of(uri).toString(), 1, start[0], start[1]);
        } catch (IOException | RuntimeException | LinkageError ignored) {
            // Diagnostics only: not javac, a wrapped environment or any unexpected Tree API failure keeps the template
            // name.
            return unknown;
        }
    }

    /**
     * Returns {@code {line, indentation}} of the annotation value. A text block starts on the line after its opening
     * delimiter and has its common indentation stripped; any other literal starts on its own line, unindented.
     */
    private static int[] templateStart(Trees trees, CompilationUnitTree unit, Element element) throws IOException {
        for (var mirror : element.getAnnotationMirrors()) {
            var annotation = (TypeElement) mirror.getAnnotationType().asElement();
            if (!annotation.getQualifiedName().contentEquals(ModelTemplate.class.getCanonicalName())) continue;
            for (var entry : mirror.getElementValues().entrySet()) {
                if (!entry.getKey().getSimpleName().contentEquals("value")) continue;
                var tree = trees.getTree(element, mirror, entry.getValue());
                if (tree == null) return new int[] {1, 0};
                var start = (int) trees.getSourcePositions().getStartPosition(unit, tree);
                if (start < 0) return new int[] {1, 0};
                var line = (int) unit.getLineMap().getLineNumber(start);
                var source = unit.getSourceFile().getCharContent(true).toString();
                if (!source.startsWith("\"\"\"", start)) return new int[] {line, 0};
                var end = source.indexOf("\"\"\"", start + 3);
                return new int[] {line + 1, end < 0 ? 0 : textBlockIndent(source.substring(start + 3, end + 3))};
            }
        }
        return new int[] {1, 0};
    }

    /** Common leading whitespace javac strips from a text block, given the text after the opening delimiter. */
    private static int textBlockIndent(String body) {
        var lines = body.split("\r?\n", -1);
        var indent = Integer.MAX_VALUE;
        for (int i = 1; i < lines.length; i++) {
            var content = i == lines.length - 1 ? lines[i].substring(0, lines[i].length() - 3) : lines[i];
            var stripped = content.stripLeading();
            if (stripped.isEmpty() && i != lines.length - 1) continue;
            indent = Math.min(indent, content.length() - stripped.length());
        }
        return indent == Integer.MAX_VALUE ? 0 : indent;
    }

    /** Locates an unresolved {@code @model} type at the template that declares it. */
    private static String unresolvedModel(Path file, ParsedTemplate template, UnresolvedTypeException error) {
        var reporter = template.errorReporter();
        if (reporter.modelLine() == 0 || !error.typeName().equals(template.declaredType())) {
            return file + ": " + error.getMessage();
        }
        return TemplateSourceGenerator.diagnostic(
                file.toString(),
                reporter.createSourceException(
                        error.getMessage(), error.typeName(), reporter.modelLine(), reporter.modelColumn()));
    }

    /** An invalid processor option; the message points the user to the option to fix. */
    private static final class ConfigurationError extends RuntimeException {
        private final String option;

        ConfigurationError(String option, String message) {
            super(message);
            this.option = option;
        }
    }

    /** A failure javac reports at {@code element}, or without position when it is {@code null}. */
    private static final class ProcessorError extends RuntimeException {
        private final transient @Nullable Element element;

        ProcessorError(String message, @Nullable Element element) {
            super(message);
            this.element = element;
        }
    }

    /** Reports like javac: {@code path:line: error: message} with an element, a plain {@code error: message} without. */
    private void error(String message) {
        error(message, null);
    }

    private void error(String message, @Nullable Element element) {
        if (element == null) {
            processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, message);
        } else {
            processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, message, element);
        }
    }
}
