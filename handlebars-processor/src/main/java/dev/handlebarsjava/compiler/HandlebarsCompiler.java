/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.compiler;

import com.palantir.javapoet.*;
import dev.handlebarsjava.ExecutableTemplate;
import dev.handlebarsjava.TemplateFragment;
import dev.handlebarsjava.TemplateRegistry;
import dev.handlebarsjava.internal.compiler.CompilerHelper;
import dev.handlebarsjava.internal.compiler.CompilerType;
import dev.handlebarsjava.internal.compiler.JavaGenerator;
import dev.handlebarsjava.internal.compiler.ProcessingTypes;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.parser.ParsedTemplate;
import dev.handlebarsjava.parser.TemplateExtensions;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Function;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Modifier;

/**
 * Compiles {@link ParsedTemplate} instruction streams and registries into Java source files for
 * ahead-of-time template execution.
 */
public class HandlebarsCompiler {
    private final Set<CompilerOption> options;
    private volatile List<CompilerHelper> knownHelpers;
    private final ProcessingTypes processingTypes;
    private final List<String> helperClassNames;
    private final Set<String> runtimeHelperNames;
    private final TemplateExtensions extensions;

    private HandlebarsCompiler(
            ProcessingEnvironment environment,
            Collection<String> helperClassNames,
            Set<CompilerOption> options,
            Collection<String> runtimeHelperNames,
            TemplateExtensions extensions) {
        this.processingTypes = new ProcessingTypes(Objects.requireNonNull(environment, "Processing environment"));
        this.helperClassNames = List.copyOf(Objects.requireNonNull(helperClassNames, "Helper class names"));
        this.options = Set.copyOf(Objects.requireNonNull(options, "Compiler options"));
        this.runtimeHelperNames = Set.copyOf(Objects.requireNonNull(runtimeHelperNames, "Runtime helper names"));
        this.extensions = Objects.requireNonNull(extensions, "Template extensions");
    }

    /**
     * Creates a compiler backed by javac symbols, including types in the current processing round.
     * Only explicitly named helper classes/methods and built-in helpers are registered; application classes
     * are never loaded or scanned. Missing types throw {@link UnresolvedTypeException}, allowing a
     * processor to retry in a later round.
     *
     * @param environment active annotation-processing environment
     * @param helperClassNames qualified helper class or method names
     * @param options compiler options controlling code generation
     * @return configured compiler instance
     */
    public static HandlebarsCompiler forProcessing(
            ProcessingEnvironment environment, Collection<String> helperClassNames, Set<CompilerOption> options) {
        return forProcessing(environment, helperClassNames, options, Set.of());
    }

    /**
     * Creates a compiler that also recognizes named helpers supplied by the runtime registry.
     * These names take precedence over unqualified model properties and compile-time helpers.
     *
     * @param environment active annotation-processing environment
     * @param helperClassNames qualified helper class or method names
     * @param options compiler options controlling code generation
     * @param runtimeHelperNames bare helper names resolved via {@link dev.handlebarsjava.RenderContext} at runtime
     * @return configured compiler instance
     */
    public static HandlebarsCompiler forProcessing(
            ProcessingEnvironment environment,
            Collection<String> helperClassNames,
            Set<CompilerOption> options,
            Collection<String> runtimeHelperNames) {
        return forProcessing(environment, helperClassNames, options, runtimeHelperNames, TemplateExtensions.DEFAULT);
    }

    /**
     * Creates a compiler that derives the class name of a file template from its path, without the extension
     * matched by {@code extensions}.
     *
     * @param environment active annotation-processing environment
     * @param helperClassNames qualified helper class or method names
     * @param options compiler options controlling code generation
     * @param runtimeHelperNames bare helper names resolved via {@link dev.handlebarsjava.RenderContext} at runtime
     * @param extensions template file extensions stripped when naming generated classes
     * @return configured compiler instance
     */
    public static HandlebarsCompiler forProcessing(
            ProcessingEnvironment environment,
            Collection<String> helperClassNames,
            Set<CompilerOption> options,
            Collection<String> runtimeHelperNames,
            TemplateExtensions extensions) {
        return new HandlebarsCompiler(environment, helperClassNames, options, runtimeHelperNames, extensions);
    }

    /**
     * Generates a Java template class in {@code dev.handlebarsjava.generated} for {@code template}.
     *
     * @param template parsed template to compile
     * @return generated Java source code
     */
    public String compile(ParsedTemplate template) {
        return compile(
                ClassName.get("dev.handlebarsjava.generated", withTemplateSuffix(toClassName(template.templateName()))),
                template);
    }

    /**
     * Generates a typed template implementation for a {@link dev.handlebarsjava.ModelTemplate}.
     *
     * @param modelName qualified (or default-package simple) name of the annotated model type
     * @param template parsed template for {@code modelName}
     * @return generated Java source code
     */
    public String compileInlineTemplate(String modelName, ParsedTemplate template) {
        Objects.requireNonNull(modelName, "Model name");
        Objects.requireNonNull(template, "Template");
        return compile(inlineTemplateType(modelName), template);
    }

    /**
     * Generates the registry for templates declared with {@link dev.handlebarsjava.ModelTemplate}.
     *
     * @param packageName package declaring the model classes
     * @param templates parsed inline templates in {@code packageName}
     * @param modelName maps each template to its declaring model class name
     * @return generated registry Java source code
     */
    public String compileInlineRegistry(
            String packageName, Collection<ParsedTemplate> templates, Function<ParsedTemplate, String> modelName) {
        Objects.requireNonNull(packageName, "Model package name");
        Objects.requireNonNull(modelName, "Model name");
        return compileRegistry(
                inlineRegistryClassName(packageName),
                templates,
                template -> inlineTemplateType(modelName.apply(template)),
                template -> toClassName(simpleName(modelName.apply(template))),
                ParsedTemplate::templateName);
    }

    /**
     * Generates {@code dev.handlebarsjava.generated.Templates} for the supplied parsed templates.
     *
     * @param templates parsed templates to expose from the registry
     * @return generated registry Java source code
     */
    public String compileRegistry(Collection<ParsedTemplate> templates) {
        return compileRegistry(
                "dev.handlebarsjava.generated.Templates",
                templates,
                template -> ClassName.get(
                        "dev.handlebarsjava.generated", withTemplateSuffix(toClassName(template.templateName()))));
    }

    /**
     * Generates a registry with typed static accessors and exact logical-name lookup.
     * A simple class name uses {@code dev.handlebarsjava.generated}; a qualified name selects its own package.
     *
     * @param className simple or qualified registry class name
     * @param templates parsed templates to expose from the registry
     * @return generated registry Java source code
     */
    public String compileRegistry(String className, Collection<ParsedTemplate> templates) {
        return compileRegistry(
                className,
                templates,
                template -> ClassName.get(
                        "dev.handlebarsjava.generated", withTemplateSuffix(toClassName(template.templateName()))));
    }

    /**
     * Compiles a file template using its root directory as the base package.
     *
     * @param root template input directory used to derive the target package
     * @param template parsed file template
     * @return generated Java source code
     */
    public String compile(Path root, ParsedTemplate template) {
        return compile(templateClassType(root, template.templateName(), extensions), template);
    }

    private String compile(ClassName className, ParsedTemplate parseResult) {
        var generator = generator(className, parseResult);
        var javaFile = generator.generate(className.packageName(), parseResult.instructions());
        return javaFile.toString();
    }

    private JavaGenerator generator(ClassName className, ParsedTemplate parseResult) {
        var declaredType = modelType(parseResult);
        return new JavaGenerator(
                parseResult.errorReporter(),
                className.simpleName(),
                parseResult.templateName(),
                declaredType,
                objectType(),
                options,
                knownHelpers(),
                runtimeHelperNames,
                parseResult.dynamicNames(),
                parseResult.fragments(),
                options.contains(CompilerOption.GENERATE_AST) ? parseResult.ast() : null,
                parseResult.policy());
    }

    private Set<String> usedInstanceProviders(
            Collection<ParsedTemplate> templates, Function<ParsedTemplate, ClassName> implementationName) {
        var used = new HashSet<String>();
        for (var template : templates) {
            var className = implementationName.apply(template);
            var generator = generator(className, template);
            generator.generate(className.packageName(), template.instructions());
            used.addAll(generator.instanceProviders());
        }
        return used;
    }

    /**
     * Describes every helper registered for compilation, for diagnostics.
     *
     * @return human-readable descriptions of resolved compile-time helpers
     */
    public List<String> describeKnownHelpers() {
        return knownHelpers().stream()
                .map(h -> h.helperName() + " -> " + h.sourceType().typeName() + "." + h.methodName()
                        + (h.isStatic() ? " [static]" : " [instance]")
                        + (h.isBlockHelper() ? " [options]" : "")
                        + " params="
                        + h.parameters().stream()
                                .map(prm -> prm.role() + ":" + prm.type().typeName())
                                .toList())
                .toList();
    }

    private List<CompilerHelper> knownHelpers() {
        var helpers = knownHelpers;
        if (helpers == null) {
            synchronized (this) {
                helpers = knownHelpers;
                if (helpers == null) {
                    knownHelpers = helpers = processingTypes.helpers(helperClassNames);
                }
            }
        }
        return helpers;
    }

    /**
     * Generates a registry named after {@code root}, in that root's package.
     *
     * @param root template input directory
     * @param templates parsed templates located under {@code root}
     * @return generated registry Java source code
     */
    public String compileRegistry(Path root, Collection<ParsedTemplate> templates) {
        return compileRegistry(
                registryClassName(root),
                templates,
                template -> templateClassType(root, template.templateName(), extensions));
    }

    private String compileRegistry(
            String className,
            Collection<ParsedTemplate> templates,
            Function<ParsedTemplate, ClassName> implementationName) {
        return compileRegistry(
                className,
                templates,
                implementationName,
                template -> templateAccessorName(template.templateName(), extensions),
                ParsedTemplate::templateName);
    }

    private String compileRegistry(
            String className,
            Collection<ParsedTemplate> templates,
            Function<ParsedTemplate, ClassName> implementationName,
            Function<ParsedTemplate, String> accessorName,
            Function<ParsedTemplate, String> lookupName) {
        Objects.requireNonNull(className, "Registry class name");
        Objects.requireNonNull(templates, "Templates");
        Objects.requireNonNull(implementationName, "Implementation name");
        Objects.requireNonNull(accessorName, "Accessor name");
        var registryName = className.contains(".") ? className : "dev.handlebarsjava.generated." + className;
        var separator = registryName.lastIndexOf('.');
        var registryType = ClassName.get(registryName.substring(0, separator), registryName.substring(separator + 1));
        if (!SourceVersion.isName(registryName)
                || Set.of("var", "yield", "record", "sealed", "permits").contains(registryType.simpleName())) {
            throw new IllegalArgumentException("Invalid registry class name: " + className);
        }
        var registry = TypeSpec.classBuilder(registryType.simpleName())
                .addModifiers(Modifier.PUBLIC, Modifier.FINAL)
                .addSuperinterface(TemplateRegistry.class)
                .addMethod(MethodSpec.constructorBuilder()
                        .addModifiers(Modifier.PUBLIC)
                        .build());
        var lookup = MethodSpec.methodBuilder("getTemplate")
                .addAnnotation(Override.class)
                .addModifiers(Modifier.PUBLIC)
                .returns(ParameterizedTypeName.get(
                        ClassName.get(ExecutableTemplate.class), WildcardTypeName.subtypeOf(Object.class)))
                .addParameter(String.class, "name");
        lookup.beginControlFlow("switch (name)");
        var names = new HashSet<String>();
        var implementations = new HashSet<String>();
        var accessors = new HashSet<String>();
        var sorted = new ArrayList<>(templates);
        sorted.sort(Comparator.comparing(ParsedTemplate::templateName));
        for (var template : sorted) {
            var name = lookupName.apply(template);
            if (!names.add(name)) {
                throw new IllegalArgumentException("Duplicate template name: " + name);
            }
            var implementation = implementationName.apply(template);
            if (!implementations.add(implementation.canonicalName()) || implementation.equals(registryType)) {
                throw new IllegalArgumentException("Generated class name collision for template: " + name);
            }
            var simpleName = accessorName.apply(template);
            var accessor = toAccessorName(simpleName);
            if (!accessors.add(accessor)) {
                throw new IllegalArgumentException("Generated accessor name collision for template: " + name);
            }
            if (options.contains(CompilerOption.GENERATE_AST) && template.ast() == null) {
                throw new IllegalArgumentException(
                        "Template ast missing for " + name + ": parse with GENERATE_AST enabled");
            }
            TypeName model = modelType(template).typeName();
            var templateType = ParameterizedTypeName.get(ClassName.get(ExecutableTemplate.class), model);
            var field = "TEMPLATE_" + (names.size() - 1);
            registry.addField(FieldSpec.builder(templateType, field, Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL)
                    .initializer("new $T()", implementation)
                    .build());
            registry.addMethod(MethodSpec.methodBuilder(accessor)
                    .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                    .returns(templateType)
                    .addStatement("return $N", field)
                    .build());
            if (!template.fragments().isEmpty()) {
                var enumName = Character.toUpperCase(accessor.charAt(0)) + accessor.substring(1);
                if (enumName.equals(registryType.simpleName())) {
                    throw new IllegalArgumentException("Generated fragment enum name collision for template: " + name);
                }
                registry.addType(
                        fragmentEnum(enumName, name, template.fragments().keySet()));
            }
            lookup.addStatement("case $S: return $N", name, field);
        }
        lookup.addStatement("default: return null");
        lookup.endControlFlow();
        registry.addMethod(lookup.build());
        var used = usedInstanceProviders(templates, implementationName);
        var providers = knownHelpers().stream()
                .filter(h -> !h.isStatic() && h.enumConstant() == null)
                .map(h -> h.sourceType().typeName())
                .filter(type -> used.contains(type.toString()))
                .distinct()
                .toList();
        if (!providers.isEmpty()) {
            var collection = ParameterizedTypeName.get(
                    ClassName.get(Collection.class),
                    ParameterizedTypeName.get(ClassName.get(Class.class), WildcardTypeName.subtypeOf(Object.class)));
            var listOf = CodeBlock.builder().add("return $T.of(", List.class);
            for (int i = 0; i < providers.size(); i++) {
                listOf.add(i == 0 ? "$T.class" : ", $T.class", providers.get(i));
            }
            registry.addMethod(MethodSpec.methodBuilder("helperProviders")
                    .addAnnotation(Override.class)
                    .addModifiers(Modifier.PUBLIC)
                    .returns(collection)
                    .addStatement(listOf.add(")").build())
                    .build());
        }
        return JavaFile.builder(registryType.packageName(), registry.build())
                .addFileComment("GENERATED BY HANDLEBARS.JAVA - DO NOT MODIFY")
                .build()
                .toString();
    }

    private static TypeSpec fragmentEnum(String enumName, String templateName, Set<String> fragmentNames) {
        var result = TypeSpec.enumBuilder(enumName)
                .addModifiers(Modifier.PUBLIC)
                .addSuperinterface(TemplateFragment.class)
                .addField(String.class, "fragmentName", Modifier.PRIVATE, Modifier.FINAL)
                .addMethod(MethodSpec.constructorBuilder()
                        .addParameter(String.class, "fragmentName")
                        .addStatement("this.fragmentName = fragmentName")
                        .build())
                .addMethod(MethodSpec.methodBuilder("fragmentName")
                        .addAnnotation(Override.class)
                        .addModifiers(Modifier.PUBLIC)
                        .returns(String.class)
                        .addStatement("return fragmentName")
                        .build());
        var constants = new HashMap<String, String>();
        for (var fragment : fragmentNames.stream().sorted().toList()) {
            var constant = fragmentConstantName(fragment);
            var previous = constants.putIfAbsent(constant, fragment);
            if (previous != null) {
                throw new IllegalArgumentException("Generated fragment constant name collision in template "
                        + templateName + ": " + previous + " and " + fragment);
            }
            result.addEnumConstant(
                    constant, TypeSpec.anonymousClassBuilder("$S", fragment).build());
        }
        return result.build();
    }

    /*package*/ static String fragmentConstantName(String fragment) {
        var codePoints = fragment.codePoints().toArray();
        var name = new StringBuilder();
        for (int i = 0; i < codePoints.length; i++) {
            int current = codePoints[i];
            if (!Character.isLetterOrDigit(current)) {
                if (!name.isEmpty() && name.charAt(name.length() - 1) != '_') name.append('_');
                continue;
            }
            if (i > 0
                    && !name.isEmpty()
                    && name.charAt(name.length() - 1) != '_'
                    && Character.isUpperCase(current)
                    && (Character.isLowerCase(codePoints[i - 1])
                            || Character.isDigit(codePoints[i - 1])
                            || (Character.isUpperCase(codePoints[i - 1])
                                    && i + 1 < codePoints.length
                                    && Character.isLowerCase(codePoints[i + 1])))) {
                name.append('_');
            }
            name.appendCodePoint(Character.toUpperCase(current));
        }
        if (!name.isEmpty() && name.charAt(name.length() - 1) == '_') name.setLength(name.length() - 1);
        if (name.isEmpty()) return "__";
        if (!Character.isJavaIdentifierStart(name.codePointAt(0))) name.insert(0, '_');
        return name.toString();
    }

    private static ClassName inlineTemplateType(String modelName) {
        var packageName = packageName(modelName);
        var generatedPackage = packageName.isEmpty() ? "dev.handlebarsjava.generated" : packageName;
        return ClassName.get(generatedPackage, withTemplateSuffix(toClassName(simpleName(modelName))));
    }

    /**
     * Returns the default registry accessor name for a root-relative template name.
     *
     * @param templateName logical template name
     * @return Java method name used for the typed registry accessor
     */
    public static String templateAccessorName(String templateName) {
        return templateAccessorName(templateName, TemplateExtensions.DEFAULT);
    }

    /**
     * Returns the default registry accessor name for a root-relative template name.
     *
     * @param templateName logical template name
     * @param extensions template file extensions stripped when deriving the accessor
     * @return Java method name used for the typed registry accessor
     */
    public static String templateAccessorName(String templateName, TemplateExtensions extensions) {
        return toAccessorName(toClassName(extensions.strip(templateName)));
    }

    private static String toAccessorName(String simpleName) {
        var accessor = Character.toLowerCase(simpleName.charAt(0)) + simpleName.substring(1);
        if (SourceVersion.isKeyword(accessor)
                || Set.of("getClass", "hashCode", "toString", "clone", "finalize", "notify", "notifyAll", "wait")
                        .contains(accessor)) {
            accessor += "Template";
        }
        return accessor;
    }

    private CompilerType objectType() {
        return processingTypes.resolve("java.lang.Object");
    }

    /**
     * Returns the qualified class name for a template relative to a root directory.
     *
     * @param root template input directory
     * @param templateName root-relative template file name
     * @return canonical Java class name
     */
    public static String templateClassName(Path root, String templateName) {
        return templateClassName(root, templateName, TemplateExtensions.DEFAULT);
    }

    /**
     * Like {@link #templateClassName(Path, String)}, dropping the extension matched by {@code extensions}.
     *
     * @param root template input directory
     * @param templateName root-relative template file name
     * @param extensions template file extensions stripped when deriving the simple class name
     * @return canonical Java class name
     */
    public static String templateClassName(Path root, String templateName, TemplateExtensions extensions) {
        return templateClassType(root, templateName, extensions).canonicalName();
    }

    private static ClassName templateClassType(Path root, String templateName, TemplateExtensions extensions) {
        var parts = templateName.replace('\\', '/').split("/");
        var name = new StringBuilder(rootPackage(root));
        for (int i = 0; i < parts.length - 1; i++) {
            name.append('.').append(packageSegment(parts[i]));
        }
        var fileName = extensions.strip(parts[parts.length - 1]);
        return ClassName.get(name.toString(), withTemplateSuffix(toClassName(fileName + ".hbs")));
    }

    /**
     * Returns the generated {@link TemplateRegistry} class name for templates located beneath {@code root}.
     *
     * @param root template input directory
     * @return qualified Java class name for the root registry
     */
    public static String registryClassName(Path root) {
        var name = toClassName(rootName(root) + ".hbs");
        var registryName =
                name.endsWith("Templates") ? name : name.endsWith("Template") ? name + "s" : name + "Templates";
        return rootPackage(root) + "." + registryName;
    }

    /**
     * Returns the generated inline-template registry class name.
     *
     * @param packageName package declaring the {@link dev.handlebarsjava.ModelTemplate} model classes
     * @return qualified (or default-package) Java class name for the inline template registry
     */
    public static String inlineRegistryClassName(String packageName) {
        Objects.requireNonNull(packageName, "Model package name");
        var registryName = withTemplatesSuffix(toClassName(simpleName(packageName)));
        return packageName.isEmpty() ? registryName : packageName + "." + registryName;
    }

    /**
     * Returns the generated implementation class name for an annotated model.
     *
     * @param modelName qualified (or default-package simple) name of the model class
     * @return canonical Java class name for the generated template implementation
     */
    public static String inlineTemplateClassName(String modelName) {
        return inlineTemplateType(modelName).canonicalName();
    }

    private static String withTemplateSuffix(String name) {
        return name.endsWith("Template") || name.endsWith("Templates") ? name : name + "Template";
    }

    private static String withTemplatesSuffix(String name) {
        return name.endsWith("Templates") ? name : name.endsWith("Template") ? name + "s" : name + "Templates";
    }

    private static String packageName(String qualifiedName) {
        var separator = qualifiedName.lastIndexOf('.');
        return separator < 0 ? "" : qualifiedName.substring(0, separator);
    }

    private static String simpleName(String qualifiedName) {
        var separator = qualifiedName.lastIndexOf('.');
        return qualifiedName.substring(separator + 1);
    }

    private static String rootPackage(Path root) {
        return packageSegment(rootName(root));
    }

    private static String rootName(Path root) {
        var name = root.toAbsolutePath().normalize().getFileName();
        if (name == null) {
            throw new IllegalArgumentException("Template root must have a directory name: " + root);
        }
        return name.toString();
    }

    private static String packageSegment(String name) {
        var segment = toClassName(name + ".hbs").toLowerCase(Locale.ROOT);
        return SourceVersion.isKeyword(segment) ? segment + "_" : segment;
    }

    private CompilerType modelType(ParsedTemplate template) {
        if (template.declaredType() == null) return objectType();
        try {
            return processingTypes.resolve(template.declaredType());
        } catch (UnresolvedTypeException e) {
            throw e;
        } catch (IllegalArgumentException e) {
            throw template.errorReporter()
                    .createSourceException(
                            "Invalid model '" + template.declaredType() + "': " + e.getMessage(),
                            template.declaredType(),
                            1,
                            1);
        }
    }

    /**
     * Converts a template name into a portable, valid Java class name. The result contains only ASCII
     * letters, digits and underscores, so it is safe on every file system and unaffected by Unicode
     * normalization or the default locale. Accents are stripped (e.g. {@code café -> Cafe}); other
     * non-ASCII letters, digits and symbols are encoded as {@code U<hex>}.
     *
     * @param templateName logical template name or path
     * @return valid ASCII Java simple class name
     * @throws IllegalArgumentException if a valid, non-reserved Java class name cannot be derived
     */
    /*public*/ static String toClassName(String templateName) {
        var lastIndex = templateName.lastIndexOf('.');
        if (lastIndex > 0) {
            templateName = templateName.substring(0, lastIndex);
        }
        var name = new StringBuilder();
        if (templateName != null) {
            var word = new StringBuilder();
            Runnable flushWord = () -> {
                if (!word.isEmpty()) {
                    name.append(Character.toUpperCase(word.charAt(0))).append(word, 1, word.length());
                    word.setLength(0);
                }
            };
            java.text.Normalizer.normalize(templateName, java.text.Normalizer.Form.NFKD)
                    .replaceAll("\\p{M}+", "")
                    .codePoints()
                    .forEach(cp -> {
                        if (cp < 128 && Character.isLetterOrDigit(cp)) {
                            word.appendCodePoint(cp);
                            return;
                        }
                        flushWord.run();
                        boolean encodable = cp >= 128
                                && switch (Character.getType(cp)) {
                                    case Character.UPPERCASE_LETTER,
                                            Character.LOWERCASE_LETTER,
                                            Character.TITLECASE_LETTER,
                                            Character.MODIFIER_LETTER,
                                            Character.OTHER_LETTER,
                                            Character.DECIMAL_DIGIT_NUMBER,
                                            Character.LETTER_NUMBER,
                                            Character.OTHER_NUMBER,
                                            Character.MATH_SYMBOL,
                                            Character.CURRENCY_SYMBOL,
                                            Character.MODIFIER_SYMBOL,
                                            Character.OTHER_SYMBOL -> true;
                                    default -> false;
                                };
                        if (encodable) {
                            name.append('U').append(Integer.toHexString(cp).toUpperCase(java.util.Locale.ROOT));
                        }
                    });
            flushWord.run();
        }

        if (name.isEmpty()) {
            throw new IllegalArgumentException("Cannot derive a Java class name from template: '" + templateName + "'");
        }
        if (Character.isDigit(name.charAt(0))) {
            name.insert(0, '_');
        }

        // Keep file names well below file system limits; the hash keeps truncated names distinct.
        int maxLength = 128;
        if (name.length() > maxLength) {
            var hash = String.format("_%08X", templateName.hashCode());
            name.setLength(maxLength - hash.length());
            name.append(hash);
        }

        // Device names that cannot be used as file names on Windows, regardless of extension.
        if (java.util.regex.Pattern.matches("(?i)CON|PRN|AUX|NUL|COM[0-9]|LPT[0-9]", name)) {
            throw new IllegalArgumentException(
                    "Template name '" + templateName + "' produces a class name reserved on Windows: " + name);
        }

        var className = name.toString();
        if (!javax.lang.model.SourceVersion.isName(className, javax.lang.model.SourceVersion.latest())) {
            throw new IllegalArgumentException(
                    "Invalid Java class name '" + className + "' for template: '" + templateName + "'");
        }
        return className;
    }
}
