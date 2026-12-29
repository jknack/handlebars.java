/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.test;

import dev.handlebarsjava.*;
import dev.handlebarsjava.MessageSource;
import dev.handlebarsjava.Renderer;
import dev.handlebarsjava.ast.TemplateNode;
import dev.handlebarsjava.buffer.OutputBufferFactory;
import dev.handlebarsjava.lookup.PropertyLookup;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.parser.TemplatePolicy;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.test.HandlebarsTest.Engine;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneId;
import java.util.*;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.opentest4j.AssertionFailedError;

/** Fluent assertion entry point for testing Handlebars templates across build-time and runtime engines. */
public final class HandlebarsAssertions {
    private HandlebarsAssertions() {}

    /**
     * Fluent builder and assertion helper for configuring and verifying a single Handlebars template under the active
     * {@link HandlebarsTest} or {@link HandlebarsTestFactory} engine.
     */
    public static class TemplateAssert {
        private final Engine mode = HandlebarsTestExtension.currentEngine();
        private final Handlebars.Builder handlebars =
                mode == Engine.RUNTIME ? RuntimeHandlebars.builder() : Handlebars.builder();
        private final String template;
        private final @Nullable String templateName;
        private TemplatePolicy policy = TemplatePolicy.trusted();
        private @Nullable Object input;
        private static final UnaryOperator<Renderer<Object>> NOOP_RENDERER = r -> r;
        private UnaryOperator<Renderer<Object>> renderSettings = NOOP_RENDERER;
        private UnaryOperator<Renderer<Object>> fragmentSelection = NOOP_RENDERER;
        private final List<Class<?>> helperSources = new ArrayList<>();
        private Set<CompilerOption> options = EnumSet.noneOf(CompilerOption.class);
        private final Map<String, String> partials = new LinkedHashMap<>();
        private TemplateRegistry registry = name -> null;
        private boolean printCode;
        private @Nullable String[] delimiters;

        private TemplateAssert(String template) {
            var resolved = resolveTemplate(template);
            this.template = resolved.source();
            this.templateName = resolved.name();
        }

        /**
         * Sets the root model object passed when rendering the template.
         *
         * @param input root model context, or {@code null}
         * @return this assertion builder
         */
        public TemplateAssert withInput(@Nullable Object input) {
            this.input = input;
            return this;
        }

        /**
         * Applies a template policy to runtime parsing and build-time compilation.
         *
         * @param policy template policy
         * @return this assertion builder
         */
        public TemplateAssert withPolicy(TemplatePolicy policy) {
            this.policy = Objects.requireNonNull(policy, "Template policy");
            return this;
        }

        private @Nullable String processorPolicy() {
            if (policy.equals(TemplatePolicy.trusted())) return null;
            if (policy.equals(TemplatePolicy.placeholders())) return "placeholders";
            if (policy.equals(TemplatePolicy.mustache())) return "mustache";
            if (policy.equals(TemplatePolicy.builtinsOnly())) return "builtins";
            throw new IllegalStateException("Build-time assertions support only named TemplatePolicy presets");
        }

        /**
         * Verifies that the template compiles or prepares without errors under the active engine.
         *
         * @return this assertion builder
         */
        public TemplateAssert preparesSuccessfully() {
            prepareTemplate();
            return this;
        }

        /**
         * Renders the template with the configured input and asserts exact equality against {@code expected}.
         *
         * @param expected expected rendered output
         * @return this assertion builder
         */
        public TemplateAssert rendersTo(String expected) {
            return assertRendering(it -> it.equals(expected), expected);
        }

        /**
         * Renders the template with the configured input and asserts that the output matches at least one of
         * {@code expected}.
         *
         * @param expected acceptable rendered outputs
         * @return this assertion builder
         */
        public TemplateAssert rendersToAnyOf(String... expected) {
            var values = List.of(expected);
            return assertRendering(values::contains, String.join(" || ", values));
        }

        /**
         * Enables {@link CompilerOption#KEEP_SOURCE}, prepares the template, and asserts that the prepared
         * {@link ExecutableTemplate}'s {@code toString()} output equals {@code expected}.
         *
         * @param expected expected retained template source
         * @return this assertion builder
         */
        public TemplateAssert hasSource(String expected) {
            withOption(CompilerOption.KEEP_SOURCE);
            var actual = prepareTemplate().template().getSource();
            if (!expected.equals(actual)) {
                throw cleanStackTrace(new AssertionFailedError(failureMessage(expected, actual), expected, actual));
            }
            return this;
        }

        /**
         * Asserts the parsed AST structure using the selected engine's AST integration. Build-time tests query a
         * generated registry accessor; runtime tests inspect inline source. AST generation is enabled only for this
         * assertion, preserving configured compiler options.
         *
         * @param assertion consumer validating the parsed {@link TemplateNode}
         * @return this assertion builder
         */
        public TemplateAssert hasAst(Consumer<TemplateNode> assertion) {
            Objects.requireNonNull(assertion, "Ast assertion");
            var name = resolvedTemplateName();
            var ast = handlebars instanceof RuntimeHandlebars.Builder runtime
                    ? prepareRuntime(runtime, true)
                            .getInlineTemplate(name, template)
                            .ast()
                    : Objects.requireNonNull(
                            compileTemplate(name, template, true).ast());
            assertion.accept(ast);
            return this;
        }

        private String resolvedTemplateName() {
            return templateName == null ? toTemplateName(figureItOutTestName()) : templateName;
        }

        private RuntimeHandlebars prepareRuntime(RuntimeHandlebars.Builder runtime) {
            return prepareRuntime(runtime, false);
        }

        private RuntimeHandlebars prepareRuntime(RuntimeHandlebars.Builder runtime, boolean inspect) {
            helperSources.forEach(runtime::withHelpers);
            if (delimiters != null) {
                runtime.withDelimiters(delimiters[0], delimiters[1]);
            }
            var runtimeOptions = EnumSet.noneOf(CompilerOption.class);
            runtimeOptions.addAll(options);
            if (inspect) runtimeOptions.add(CompilerOption.GENERATE_AST);
            return runtime.withOptions(runtimeOptions)
                    .withPolicy(policy)
                    .withRegistry(registry)
                    .withLoader(partials::get)
                    .build();
        }

        private PreparedTemplate prepareTemplate() {
            var resolvedTemplateName = resolvedTemplateName();
            if (handlebars instanceof RuntimeHandlebars.Builder runtime) {
                var instance = prepareRuntime(runtime);
                return new PreparedTemplate(instance, instance.getInlineTemplate(resolvedTemplateName, template));
            }
            var compiled =
                    compileTemplate(resolvedTemplateName, template, false).template();
            var compiledPartials = new HashMap<String, ExecutableTemplate<Object>>();
            partials.forEach((partialName, source) -> compiledPartials.put(
                    partialName, compileTemplate(partialName, source, false).template()));
            var instance = handlebars
                    .withRegistry(name -> {
                        var external = registry.getTemplate(name);
                        return external != null ? external : compiledPartials.get(name);
                    })
                    .build();
            return new PreparedTemplate(instance, compiled);
        }

        private static ResolvedTemplate resolveTemplate(String value) {
            if (value.regionMatches(true, 0, "classpath:", 0, "classpath:".length())) {
                var resourceName = value.substring("classpath:".length()).replaceFirst("^/+", "");
                var resourcePath = Path.of(resourceName).normalize();
                if (resourceName.isBlank() || resourcePath.isAbsolute() || resourcePath.startsWith("..")) {
                    throw new IllegalArgumentException("Invalid classpath template resource: " + value);
                }
                var name = withTemplateExtension(resourcePath.toString().replace('\\', '/'));
                var normalizedResourceName = resourcePath.toString().replace('\\', '/');
                try (var resource =
                        HandlebarsAssertions.class.getClassLoader().getResourceAsStream(normalizedResourceName)) {
                    if (resource == null) {
                        throw new IllegalArgumentException("Classpath template resource not found: " + value);
                    }
                    return new ResolvedTemplate(name, new String(resource.readAllBytes(), StandardCharsets.UTF_8));
                } catch (IOException e) {
                    throw new IllegalStateException("Cannot read classpath template resource: " + value, e);
                }
            }
            if (value.regionMatches(true, 0, "file:", 0, "file:".length())) {
                var location = value.substring("file:".length());
                if (location.isBlank()) {
                    throw new IllegalArgumentException("File template path must not be empty");
                }
                try {
                    var path = Path.of(location);
                    var fileName = path.getFileName();
                    if (fileName == null) {
                        throw new IllegalArgumentException("File template path must name a file: " + value);
                    }
                    var name = withTemplateExtension(fileName.toString());
                    return new ResolvedTemplate(name, Files.readString(path));
                } catch (IOException e) {
                    throw new IllegalStateException("Cannot read file template: " + location, e);
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("Invalid file template path: " + value, e);
                }
            }
            return new ResolvedTemplate(null, value);
        }

        private static String withTemplateExtension(String name) {
            return name.endsWith(".hbs") || name.endsWith(".hbs.html") ? name : name + ".hbs";
        }

        private static String toTemplateName(@Nullable String value) {
            if (value == null || value.isBlank()) {
                return "template.hbs";
            }

            return withTemplateExtension(value);
        }

        /** Test names and display names may hold characters that are invalid in Windows file names. */
        private static String fileSystemSafe(String name) {
            return name.replaceAll("[<>:\"|?*\\p{Cntrl}]", "_");
        }

        @SuppressWarnings("unchecked")
        private CompiledTemplate compileTemplate(String name, String source, boolean inspect) {
            try {
                var templateName = withTemplateExtension(fileSystemSafe(name));
                var compilationOptions = EnumSet.noneOf(CompilerOption.class);
                compilationOptions.addAll(options);
                if (inspect) compilationOptions.add(CompilerOption.GENERATE_AST);
                var result = ProcessorTestCompiler.compile(
                        Map.of(templateName, source),
                        helperSources,
                        compilationOptions,
                        delimiters == null ? null : delimiters[0] + " " + delimiters[1],
                        processorPolicy(),
                        "generated.TestInput",
                        "package generated; public final class TestInput {}");
                if (!result.succeeded()) {
                    throw result.templateException();
                }
                var className = result.templateClassName(ProcessorTestCompiler.ROOT, templateName);
                if (printCode) {
                    result.compilation().generatedSourceFile(className).ifPresent(file -> {
                        try {
                            System.out.println(file.getCharContent(false));
                        } catch (IOException e) {
                            throw new IllegalStateException("Cannot read generated template " + className, e);
                        }
                    });
                }
                try (var classLoader = result.classLoader()) {
                    var type = classLoader.loadClass(className);
                    var instance = type.getDeclaredConstructor().newInstance();
                    if (!(instance instanceof ExecutableTemplate<?> compiledTemplate)) {
                        throw new AssertionError(type.getName() + " does not implement ExecutableTemplate");
                    }
                    var ast = inspect ? compiledTemplate.ast() : null;
                    return new CompiledTemplate((ExecutableTemplate<Object>) compiledTemplate, ast);
                }
            } catch (InvocationTargetException e) {
                throw Handlebars.Utils.sneakyThrow(e.getCause());
            } catch (ReflectiveOperationException | IOException e) {
                throw new IllegalStateException("Cannot compile or instantiate generated template " + name, e);
            }
        }

        private record PreparedTemplate(Handlebars handlebars, ExecutableTemplate<Object> template) {}

        private record CompiledTemplate(
                ExecutableTemplate<Object> template,
                @Nullable TemplateNode ast) {}

        private record ResolvedTemplate(@Nullable String name, String source) {}

        private TemplateAssert assertRendering(Predicate<String> expected, String description) {
            var prepared = prepareTemplate();
            var renderer = fragmentSelection.apply(
                    renderSettings.apply(prepared.handlebars().renderer(prepared.template())));
            var actual = new String(renderer.toBytes(input), StandardCharsets.UTF_8);
            if (!expected.test(actual)) {
                throw cleanStackTrace(
                        new AssertionFailedError(failureMessage(description, actual), description, actual));
            }
            return this;
        }

        private String failureMessage(String expected, String actual) {
            var source = templateName != null ? templateName : indent(template);
            return "Template rendering failed [" + mode + "]\n"
                    + "Test: " + figureItOutTestName() + "\n"
                    + "Input: " + input + "\n"
                    + "Template:\n" + source + "\n\n"
                    + "Expected (" + lines(expected) + "):\n  " + quote(expected) + "\n"
                    + "Actual (" + lines(actual) + "):\n  " + quote(actual);
        }

        private static String indent(String text) {
            return "  " + text.replace("\n", "\n  ");
        }

        private static String lines(String text) {
            var count = text.isEmpty() ? 0 : text.split("\n", -1).length;
            return count + (count == 1 ? " line" : " lines");
        }

        private static String quote(String text) {
            return "\""
                    + text.replace("\\", "\\\\")
                            .replace("\"", "\\\"")
                            .replace("\n", "\\n")
                            .replace("\r", "\\r")
                            .replace("\t", "\\t")
                    + "\"";
        }

        private static String figureItOutTestName() {
            return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE)
                    .walk(frames -> frames.flatMap(frame -> Arrays.stream(
                                            frame.getDeclaringClass().getDeclaredMethods())
                                    .filter(method -> method.getName().equals(frame.getMethodName())
                                            && method.isAnnotationPresent(HandlebarsTest.class)))
                            .findFirst())
                    .map(method -> {
                        var displayName = method.getAnnotation(DisplayName.class);
                        return displayName == null ? method.getName() : displayName.value();
                    })
                    .or(HandlebarsTestExtension::currentDynamicTestName)
                    .orElse("Unknown");
        }

        private <T extends Throwable> T cleanStackTrace(T throwable) {
            var trace = throwable.getStackTrace();
            int startIndex = 0;
            while (startIndex < trace.length
                    && trace[startIndex].getClassName().startsWith(HandlebarsAssertions.class.getName())) {
                startIndex++;
            }
            throwable.setStackTrace(Arrays.copyOfRange(trace, startIndex, trace.length));
            return throwable;
        }

        /**
         * Registers a global {@code @data} variable on the engine builder.
         *
         * @param name variable name without {@code @}
         * @param value variable value
         * @return this assertion builder
         */
        public TemplateAssert withData(String name, Object value) {
            handlebars.withData(name, value);
            return this;
        }

        /**
         * Registers multiple global {@code @data} variables on the engine builder.
         *
         * @param globals map of variable names to values
         * @return this assertion builder
         */
        public TemplateAssert withData(Map<String, Object> globals) {
            handlebars.withData(globals);
            return this;
        }

        /**
         * Adds a property lookup strategy to the engine builder.
         *
         * @param propertyLookup property lookup implementation
         * @return this assertion builder
         */
        public TemplateAssert withPropertyLookup(PropertyLookup propertyLookup) {
            handlebars.withPropertyLookup(propertyLookup);
            return this;
        }

        /**
         * Registers a named helper on the engine builder.
         *
         * @param name helper name
         * @param helper helper implementation
         * @return this assertion builder
         */
        public TemplateAssert withHelper(String name, Helper helper) {
            handlebars.withHelper(name, helper);
            return this;
        }

        /**
         * Registers a named decorator on the engine builder.
         *
         * @param name decorator name
         * @param decorator decorator implementation
         * @return this assertion builder
         */
        public TemplateAssert withDecorator(String name, Decorator decorator) {
            handlebars.withDecorator(name, decorator);
            return this;
        }

        /**
         * Sets an external template registry used to resolve partials and templates.
         *
         * @param registry template registry
         * @return this assertion builder
         */
        public TemplateAssert withRegistry(TemplateRegistry registry) {
            this.registry = Objects.requireNonNull(registry);
            return this;
        }

        /**
         * Sets the value formatter on the engine builder.
         *
         * @param formatter value formatter
         * @return this assertion builder
         */
        public TemplateAssert withFormatter(ValueFormatter formatter) {
            handlebars.withFormatter(formatter);
            return this;
        }

        /**
         * Sets the escaping strategy on the engine builder.
         *
         * @param escaper escaping strategy
         * @return this assertion builder
         */
        public TemplateAssert withEscapingStrategy(EscapingStrategy escaper) {
            handlebars.withEscapingStrategy(escaper);
            return this;
        }

        /**
         * Sets the default locale on the engine builder.
         *
         * @param locale default engine locale
         * @return this assertion builder
         */
        public TemplateAssert withLocale(Locale locale) {
            handlebars.withLocale(locale);
            return this;
        }

        /**
         * Sets the message source used by the {@code i18n} helper.
         *
         * @param messages message source
         * @return this assertion builder
         */
        public TemplateAssert withMessages(MessageSource messages) {
            handlebars.withMessages(messages);
            return this;
        }

        /**
         * Sets the locale passed to the {@link Renderer#locale(Locale)} call for this render.
         *
         * @param locale render locale
         * @return this assertion builder
         */
        public TemplateAssert withRenderLocale(Locale locale) {
            var previous = renderSettings;
            renderSettings = r -> previous.apply(r).locale(locale);
            return this;
        }

        /**
         * Sets the default time zone on the engine builder.
         *
         * @param timeZone default time zone
         * @return this assertion builder
         */
        public TemplateAssert withTimeZone(ZoneId timeZone) {
            handlebars.withTimeZone(timeZone);
            return this;
        }

        /**
         * Sets the default clock on the engine builder.
         *
         * @param clock default engine clock
         * @return this assertion builder
         */
        public TemplateAssert withClock(Clock clock) {
            handlebars.withClock(clock);
            return this;
        }

        /**
         * Sets the time zone passed to {@link Renderer#timeZone(ZoneId)} for this render.
         *
         * @param timeZone render time zone
         * @return this assertion builder
         */
        public TemplateAssert withRenderTimeZone(ZoneId timeZone) {
            var previous = renderSettings;
            renderSettings = r -> previous.apply(r).timeZone(timeZone);
            return this;
        }

        /**
         * Sets the clock passed to {@link Renderer#clock(Clock)} for this render.
         *
         * @param clock render clock
         * @return this assertion builder
         */
        public TemplateAssert withRenderClock(Clock clock) {
            var previous = renderSettings;
            renderSettings = r -> previous.apply(r).clock(clock);
            return this;
        }

        /**
         * Sets per-render {@code @data} variables passed to {@link Renderer#data(Map)}.
         *
         * @param data per-render data variables
         * @return this assertion builder
         */
        public TemplateAssert withRenderData(Map<String, @Nullable Object> data) {
            var previous = renderSettings;
            renderSettings = r -> previous.apply(r).data(data);
            return this;
        }

        /**
         * Sets the output buffer factory on the engine builder.
         *
         * @param bufferFactory output buffer factory
         * @return this assertion builder
         */
        public TemplateAssert withBufferFactory(OutputBufferFactory bufferFactory) {
            handlebars.withBufferFactory(bufferFactory);
            return this;
        }

        /**
         * Registers an inline partial template available during compilation and rendering.
         *
         * @param name partial name
         * @param template partial source
         * @return this assertion builder
         */
        public TemplateAssert withPartial(String name, String template) {
            partials.put(name, template);
            return this;
        }

        /**
         * Registers a {@link Helper.Provider} class or static helper holder for both runtime and build-time tests.
         *
         * @param helperSource helper provider class
         * @return this assertion builder
         */
        public TemplateAssert withHelpers(Class<?> helperSource) {
            helperSources.add(Objects.requireNonNull(helperSource, "Helper source"));
            return this;
        }

        /**
         * Registers helpers from a provider instance, enum constant, or {@link Class} provider.
         *
         * @param helperSource helper provider instance, enum constant, or {@link Class}
         * @return this assertion builder
         */
        public TemplateAssert withHelpers(Object helperSource) {
            if (helperSource instanceof Class<?> type) {
                return withHelpers(type);
            }
            handlebars.withHelpers(helperSource);
            return this;
        }

        /**
         * Registers public helper methods from a provider class under the given name prefix.
         *
         * @param prefix prefix prepended to each helper name
         * @param helperSource helper provider class
         * @return this assertion builder
         */
        public TemplateAssert withHelpers(String prefix, Class<?> helperSource) {
            handlebars.withHelpers(prefix, helperSource);
            return this;
        }

        /**
         * Registers public helper methods from a provider instance, enum constant, or {@link Class} under the given
         * name prefix.
         *
         * @param prefix prefix prepended to each helper name
         * @param helperSource helper provider instance, enum constant, or {@link Class}
         * @return this assertion builder
         */
        public TemplateAssert withHelpers(String prefix, Object helperSource) {
            handlebars.withHelpers(prefix, helperSource);
            return this;
        }

        /**
         * Creates provider instances for instance helper methods.
         *
         * @param helperFactory the factory used to instantiate helper providers
         * @return this assertion builder
         */
        public TemplateAssert withHelperFactory(HelperFactory helperFactory) {
            handlebars.withHelperFactory(helperFactory);
            return this;
        }

        /**
         * Registers all helpers in the given map on the engine builder.
         *
         * @param helpers map of helper names to implementations
         * @return this assertion builder
         */
        public TemplateAssert withHelpers(Map<String, Helper> helpers) {
            helpers.forEach(handlebars::withHelper);
            return this;
        }

        /**
         * Restricts rendering assertions to the named {@code {{#fragment}}} block, or renders the full template when
         * {@code null}.
         *
         * @param fragment fragment name, or {@code null}
         * @return this assertion builder
         */
        public TemplateAssert withFragment(@Nullable String fragment) {
            if (fragment == null) {
                fragmentSelection = NOOP_RENDERER;
                return this;
            }
            return withFragment(List.of(fragment));
        }

        /**
         * Restricts rendering assertions to the named {@code {{#fragment}}} block, or renders the full template when
         * {@code null}.
         *
         * @param fragment fragment name, or {@code null}
         * @return this assertion builder
         */
        public TemplateAssert withFragment(TemplateFragment fragment) {
            return withFragment(List.of(fragment.fragmentName()));
        }

        /**
         * Restricts rendering assertions to the named fragments, in order, replacing any earlier selection.
         *
         * @param fragment fragment names
         * @return this assertion builder
         */
        public TemplateAssert withFragment(String... fragment) {
            return withFragment(Arrays.asList(fragment));
        }

        /**
         * Restricts rendering assertions to the identified fragments, in order, replacing any earlier selection.
         *
         * @param fragment fragments to render
         * @return this assertion builder
         */
        public TemplateAssert withFragment(TemplateFragment... fragment) {
            return withFragment(
                    Stream.of(fragment).map(TemplateFragment::fragmentName).toList());
        }

        private TemplateAssert withFragment(List<String> fragments) {
            fragmentSelection = r -> r.fragment(fragments.toArray(String[]::new));
            return this;
        }

        /**
         * Separates selected fragments with the given text.
         *
         * @param separator text placed between fragments
         * @return this assertion builder
         */
        public TemplateAssert withFragmentSeparator(String separator) {
            return withFragmentSeparator(separator, "", "");
        }

        /**
         * Joins selected fragments with the given separator, prefix, and suffix.
         *
         * @param separator text placed between fragments
         * @param prefix text placed before the first fragment
         * @param suffix text placed after the last fragment
         * @return this assertion builder
         */
        public TemplateAssert withFragmentSeparator(String separator, String prefix, String suffix) {
            Objects.requireNonNull(separator, "separator");
            Objects.requireNonNull(prefix, "prefix");
            Objects.requireNonNull(suffix, "suffix");
            var previous = renderSettings;
            renderSettings = r -> previous.apply(r).fragmentSeparator(separator, prefix, suffix);
            return this;
        }

        /**
         * Configures the compiler options for this assertion, replacing any previously set options.
         *
         * @param option primary compiler option
         * @param options additional compiler options
         * @return this assertion builder
         */
        public TemplateAssert withOption(CompilerOption option, CompilerOption... options) {
            this.options = EnumSet.of(option, options);
            return this;
        }

        /**
         * Sets the initial delimiters: the builder option at runtime, {@code -Ahandlebars.delimiters} when compiled.
         *
         * @param start opening delimiter
         * @param end closing delimiter
         * @return this assertion builder
         */
        public TemplateAssert withDelimiters(String start, String end) {
            this.delimiters = new String[] {start, end};
            return this;
        }

        /**
         * Controls whether build-time tests print generated Java template source to standard output.
         *
         * @param printCode {@code true} to print generated source code
         * @return this assertion builder
         */
        public TemplateAssert withPrintCode(boolean printCode) {
            this.printCode = printCode;
            return this;
        }
    }

    /**
     * Starts a fluent assertion for an inline template string, a {@code classpath:} resource, or a {@code file:} path.
     *
     * @param template inline template source or {@code classpath:}/{@code file:} location
     * @return new {@link TemplateAssert} builder
     */
    public static TemplateAssert expectTemplate(String template) {
        return new TemplateAssert(template);
    }
}
