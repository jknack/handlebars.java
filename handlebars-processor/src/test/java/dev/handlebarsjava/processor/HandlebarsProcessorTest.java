/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.processor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.testing.compile.Compiler;
import com.google.testing.compile.JavaFileObjects;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.TypeElement;
import javax.tools.StandardLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HandlebarsProcessorTest {
    @TempDir
    Path directory;

    @Test
    void writesGeneratedFilesManifest() throws Exception {
        var root = Files.createDirectories(directory.resolve("templates"));
        Files.writeString(root.resolve("hello.hbs"), "Hello {{name}}!");
        var compilation = Compiler.javac()
                .withProcessors(new HandlebarsProcessor())
                .withOptions("--release", "21", "-A" + HandlebarsProcessor.INPUT_DIRECTORIES + "=" + root)
                .compile(JavaFileObjects.forSourceString("example.Unused", "package example; public class Unused {}"));
        assertThat(compilation.status())
                .as(compilation.diagnostics().toString())
                .isEqualTo(com.google.testing.compile.Compilation.Status.SUCCESS);
        assertThat(compilation.generatedFile(StandardLocation.CLASS_OUTPUT, HandlebarsProcessor.GENERATED_FILES))
                .isPresent();
    }

    @Test
    void documentGenerationIsDisabledByDefault() throws Exception {
        var result = compile("Hello {{name}}!", Map.of("Unused", "package example; public class Unused {}"), "");
        assertThat(result.success()).as(result.messages()).isTrue();
        assertThat(Files.readString(result.generated().resolve("templates/Templates.java")))
                .doesNotContain("Tree", "dev.handlebarsjava.ast");
    }

    @Test
    void generatesDocumentsInExistingRegistryWithoutParserRuntimeDependencies() throws Exception {
        var source = "{{! source comment}}Hello {{name}}!\n{{#if paid}}Paid{{else}}Pending{{/if}}";
        var result = compile(
                source, Map.of("Unused", "package example; public class Unused {}"), "", Set.of("GENERATE_AST"));
        assertThat(result.success()).as(result.messages()).isTrue();
        var registry = Files.readString(result.generated().resolve("templates/Templates.java"));
        assertThat(registry).contains("helloTree()", "TemplateNode").doesNotContain("HandlebarsParser");
        assertThat(result.generated().resolve("templates/TemplateNodes.java")).doesNotExist();
        try (var loader = new URLClassLoader(
                new URL[] {
                    result.classes().toUri().toURL(),
                    dev.handlebarsjava.ExecutableTemplate.class
                            .getProtectionDomain()
                            .getCodeSource()
                            .getLocation(),
                    dev.handlebarsjava.ast.TemplateNode.class
                            .getProtectionDomain()
                            .getCodeSource()
                            .getLocation(),
                    org.jspecify.annotations.Nullable.class
                            .getProtectionDomain()
                            .getCodeSource()
                            .getLocation()
                },
                ClassLoader.getPlatformClassLoader())) {
            assertThatThrownBy(() -> loader.loadClass("dev.handlebarsjava.parser.HandlebarsParser"))
                    .isInstanceOf(ClassNotFoundException.class);
            assertThatThrownBy(() -> loader.loadClass("dev.handlebarsjava.runtime.RuntimeHandlebars"))
                    .isInstanceOf(ClassNotFoundException.class);
            var catalog = loader.loadClass("templates.Templates");
            assertThat(catalog.getMethod("hello").invoke(null)).isNotNull();
            var document = catalog.getMethod("helloTree").invoke(null);
            assertThat(document.getClass().getMethod("source").invoke(document)).isEqualTo(source);
            assertThat(document.getClass().getMethod("templateName").invoke(document))
                    .isEqualTo("hello.hbs");
            assertThat(catalog.getMethod("helloTree").invoke(null)).isSameAs(document);
        }
    }

    @Test
    void rejectsDocumentAccessorCollisions() throws Exception {
        var root = Files.createDirectories(directory.resolve("templates"));
        Files.writeString(root.resolve("hello.hbs"), "{{name}}");
        Files.writeString(root.resolve("helloTree.hbs"), "{{name}}");
        var result = compile(
                List.of(root), Map.of("Unused", "package example; public class Unused {}"), "", Set.of("GENERATE_AST"));
        assertThat(result.success()).isFalse();
        assertThat(result.messages()).contains("Generated accessor name collision");
    }

    @Test
    void generatedDocumentsMatchSourceAnalysisIncludingLongLiterals() throws Exception {
        var source = "x".repeat(70000)
                + "{{! comment}}{{{name}}}{{#each users as |user|}}"
                + "{{format user.name suffix=\"!\"}}{{else}}empty{{/each}}"
                + "{{> (choose target) person greeting=(format name)}}";
        var result = compile(
                source, Map.of("Unused", "package example; public class Unused {}"), "", Set.of("GENERATE_AST"));
        assertThat(result.success()).as(result.messages()).isTrue();
        try (var loader = new URLClassLoader(
                new URL[] {result.classes().toUri().toURL()}, getClass().getClassLoader())) {
            var document = loader.loadClass("templates.Templates")
                    .getMethod("helloTree")
                    .invoke(null);
            assertThat(document)
                    .isEqualTo(new dev.handlebarsjava.parser.HandlebarsParser().analyze("hello.hbs", source));
        }
    }

    @Test
    void generatesEverySyntaxKindAndLargeFlatDocuments() throws Exception {
        var source = "{{@model java.lang.Object}}\n"
                + "{{!-- block comment --}}{{& name}}"
                + "{{#if ok includeZero=true}}{{value}}{{else if other}}other{{else}}none{{/if}}"
                + "{{^missing}}inverse{{/missing}}"
                + "{{#*inline \"card\"}}inline{{/inline}}{{*decorate value}}"
                + "{{#> layout person title=\"hi\"}}fallback{{/layout}}"
                + "{{< layout}}{{$body}}content{{/body}}{{/layout}}"
                + "{{{{raw}}}}{{notAnExpression}}{{{{/raw}}}}"
                + "{{format 12.50 true \"double\" 'single'}}"
                + "{{! preserved only in the ast}}".repeat(2000)
                + "{{=<% %>=}}<%name%>";
        var result = compile(
                source, Map.of("Unused", "package example; public class Unused {}"), "", Set.of("GENERATE_AST"));
        assertThat(result.success()).as(result.messages()).isTrue();
        try (var loader = new URLClassLoader(
                new URL[] {result.classes().toUri().toURL()}, getClass().getClassLoader())) {
            var document = loader.loadClass("templates.Templates")
                    .getMethod("helloTree")
                    .invoke(null);
            assertThat(document)
                    .isEqualTo(new dev.handlebarsjava.parser.HandlebarsParser().analyze("hello.hbs", source));
        }
    }

    @Test
    void inlineDocumentsUseAnnotationSourceWithoutSyntheticModelDirective() throws Exception {
        var result = compile(List.of(), Map.of("Invoice", """
                        package example;
                        import dev.handlebarsjava.ModelTemplate;
                        @ModelTemplate("Hello {{name}}!")
                        public record Invoice(String name) {}
                        """), "", Set.of("GENERATE_AST"), false);
        assertThat(result.success()).as(result.messages()).isTrue();
        try (var loader = new URLClassLoader(
                new URL[] {result.classes().toUri().toURL()}, getClass().getClassLoader())) {
            var document = loader.loadClass("example.ExampleTemplates")
                    .getMethod("invoiceTree")
                    .invoke(null);
            assertThat(document)
                    .isEqualTo(
                            new dev.handlebarsjava.parser.HandlebarsParser().analyze("invoice.hbs", "Hello {{name}}!"));
        }
    }

    @Test
    void documentsPreserveConfiguredDelimiters() throws Exception {
        var root = Files.createDirectories(directory.resolve("templates"));
        var source = "Hello <%name%>!";
        Files.writeString(root.resolve("hello.hbs"), source);
        var result = compile(
                List.of(root),
                Map.of("Unused", "package example; public class Unused {}"),
                "",
                Set.of("GENERATE_AST"),
                true,
                Map.of(HandlebarsProcessor.DELIMITERS, "<% %>"));
        assertThat(result.success()).as(result.messages()).isTrue();
        try (var loader = new URLClassLoader(
                new URL[] {result.classes().toUri().toURL()}, getClass().getClassLoader())) {
            var document = loader.loadClass("templates.Templates")
                    .getMethod("helloTree")
                    .invoke(null);
            assertThat(document)
                    .isEqualTo(
                            new dev.handlebarsjava.parser.HandlebarsParser().analyze("hello.hbs", source, "<%", "%>"));
        }
    }

    @Test
    void policyRejectsDisallowedTemplateFeatures() throws Exception {
        var root = Files.createDirectories(directory.resolve("restricted"));
        Files.writeString(root.resolve("page.hbs"), "{{#if a}}x{{/if}} {{> footer}}");
        var result = compile(
                List.of(root),
                Map.of("Unused", "package example; public class Unused {}"),
                "",
                Set.of(),
                true,
                Map.of(HandlebarsProcessor.POLICY, "placeholders"));
        assertThat(result.success()).isFalse();
        assertThat(result.messages()).contains("not allowed by the template policy");
    }

    @Test
    void policyAcceptsAllowedTemplates() throws Exception {
        var root = Files.createDirectories(directory.resolve("allowed"));
        Files.writeString(root.resolve("page.hbs"), "{{#if a}}{{name}}{{/if}}");
        var result = compile(
                List.of(root),
                Map.of("Unused", "package example; public class Unused {}"),
                "",
                Set.of(),
                true,
                Map.of(HandlebarsProcessor.POLICY, "builtins"));
        assertThat(result.success()).as(result.messages()).isTrue();
    }

    @Test
    void rejectsUnknownPolicy() throws Exception {
        var root = Files.createDirectories(directory.resolve("unknown"));
        Files.writeString(root.resolve("page.hbs"), "x");
        var result = compile(
                List.of(root),
                Map.of("Unused", "package example; public class Unused {}"),
                "",
                Set.of(),
                true,
                Map.of(HandlebarsProcessor.POLICY, "nope"));
        assertThat(result.success()).isFalse();
    }

    @Test
    void acceptsMixedProviderMethodAndRuntimeHelperEntries() throws Exception {
        var result = compile(
                "{{whole}}|{{renamed}}|{{runtime}}",
                Map.of(
                        "Whole", """
                            package example;
                            public class Whole {
                                public static String whole() { return "class"; }
                            }
                            """,
                        "Selected", """
                            package example;
                            import dev.handlebarsjava.Helper;
                            public class Selected {
                                @Helper.Method("renamed")
                                public static String chosen() { return "method"; }
                                @Helper.Method
                                public static String ignored() { return "ignored"; }
                            }
                            """,
                        "Client", """
                            package example;
                            import dev.handlebarsjava.*;
                            import templates.Templates;
                            public class Client {
                                public static String render() {
                                    return Handlebars.builder().withHelper("runtime", options -> "runtime")
                                        .build().render(Templates.hello(), null);
                                }
                            }
                            """),
                " example.Whole, example.Selected.chosen, runtime, example.Selected.chosen ",
                Set.of("KNOWN_HELPERS_ONLY"));
        assertThat(result.success()).as(result.messages()).isTrue();
        assertThat(render(result)).isEqualTo("class|method|runtime");
        assertThat(Files.readString(result.generated().resolve("templates/HelloTemplate.java")))
                .contains("Whole.whole()", "Selected.chosen()", "engine.invokeHelper(\"runtime\"");
    }

    @Test
    void selectedMethodExcludesOtherDiscoveredMethods() throws Exception {
        var result = compile(
                "{{ignored \"value\"}}",
                Map.of("Selected", """
                    package example;
                    import dev.handlebarsjava.Helper;
                    public class Selected {
                        @Helper.Method public static String chosen() { return "chosen"; }
                        @Helper.Method public static String ignored(String value) { return value; }
                    }
                    """),
                "example.Selected.chosen",
                Set.of("KNOWN_HELPERS_ONLY"));
        assertThat(result.success()).isFalse();
        assertThat(result.messages()).contains("unknown helper", "ignored");
    }

    @Test
    void selectsUnannotatedMethodWithoutRegisteringOtherMethods() throws Exception {
        var result =
                compile("{{chosen}}", Map.of("Selected", """
                            package example;
                            public class Selected {
                                private Selected() {}
                                public static String chosen() { return "chosen"; }
                                public String ignored() { return "ignored"; }
                            }
                            """), "example.Selected.chosen", Set.of("KNOWN_HELPERS_ONLY"));
        assertThat(result.success()).as(result.messages()).isTrue();
        assertThat(Files.readString(result.generated().resolve("templates/HelloTemplate.java")))
                .contains("Selected.chosen()")
                .doesNotContain("getHelperInstance");
    }

    @Test
    void reportsMissingSelectedMethod() throws Exception {
        var result = compile("{{chosen}}", Map.of("Selected", """
                    package example;
                    public class Selected {
                        public static String chosen() { return "chosen"; }
                    }
                    """), "example.Selected.missing");
        assertThat(result.success()).isFalse();
        assertThat(result.messages()).contains("No public helper methods found in 'example.Selected.missing'");
    }

    @Test
    void dependencyHelpersRequireExplicitKnownHelpers() throws Exception {
        var sources = Map.of("Unused", "package example; public class Unused {}");
        var options = Set.of("KNOWN_HELPERS_ONLY");
        var missing = compile("{{upper \"hello\"}}", sources, "", options);
        assertThat(missing.success()).isFalse();
        assertThat(missing.messages()).contains("unknown helper", "upper");

        var explicit = compile("{{upper \"hello\"}}", sources, "dev.handlebarsjava.helper.StringHelpers", options);
        assertThat(explicit.success()).as(explicit.messages()).isTrue();
        assertThat(Files.readString(explicit.generated().resolve("templates/HelloTemplate.java")))
                .contains("StringHelpers.upper(");
    }

    @Test
    void expandsProviderAliasesAndPreservesBareRuntimeHelperNames() throws Exception {
        var result = compile(
                "{{upper \"hello\"}}|{{first \"abc\"}}|{{json}}",
                Map.of("Client", """
                    package example;
                    import dev.handlebarsjava.*;
                    import templates.Templates;
                    public class Client {
                        public static String render() {
                            return Handlebars.builder().withHelper("json", options -> "runtime")
                                .build().render(Templates.hello(), null);
                        }
                    }
                    """),
                " @string, @collection, json, dev.handlebarsjava.helper.StringHelpers, @string ",
                Set.of("KNOWN_HELPERS_ONLY"));
        assertThat(result.success()).as(result.messages()).isTrue();
        assertThat(render(result)).isEqualTo("HELLO|a|runtime");
        assertThat(Files.readString(result.generated().resolve("templates/HelloTemplate.java")))
                .contains("StringHelpers.upper(", "CollectionHelpers.class,\"first\"", "engine.invokeHelper(\"json\"");
    }

    @Test
    void resolvesEveryCoreProviderAlias() throws Exception {
        var result = compile(
                "hello",
                Map.of("Unused", "package example; public class Unused {}"),
                "@string,@collection,@number,@log,@i18n,@embedded",
                Set.of("KNOWN_HELPERS_ONLY"));
        assertThat(result.success()).as(result.messages()).isTrue();
    }

    @Test
    void recognizesRuntimeHelperNamesWithAndWithoutKnownHelpersOnly() throws Exception {
        var root = Files.createDirectories(directory.resolve("templates"));
        Files.writeString(
                root.resolve("hello.hbs"),
                "{{@model example.Person}}\n{{greet}}|{{greet name suffix=\"!\"}}|{{echo (greet)}}|{{echo greet}}|{{#wrap}}body{{else}}empty{{/wrap}}|{{#wrap false ignored=true}}body{{else}}empty{{/wrap}}|{{this.greet}}");
        var sources = Map.of(
                "Person", "package example; public record Person(String name, String greet) {}",
                "Client", """
                    package example;
                    import dev.handlebarsjava.*;
                    import templates.Templates;
                    public class Client {
                        public static String render() {
                            return Handlebars.builder()
                                .withHelper("greet", options -> options.argument(0) == null
                                    ? "hello" : options.argument(0) + options.<String>hash("suffix"))
                                .withHelper("echo", options -> options.argument(0))
                                .withHelper("wrap", options -> Boolean.FALSE.equals(options.argument(0))
                                    ? options.inverse() : options.fn())
                                .build().render(Templates.hello(), new Person("Ada", "property"));
                        }
                    }
                    """);
        for (var options : List.of(Set.<String>of(), Set.of("KNOWN_HELPERS_ONLY", "STRICT"))) {
            var result = compile(
                    List.of(root),
                    sources,
                    "",
                    options,
                    true,
                    Map.of(HandlebarsProcessor.KNOWN_HELPERS, " greet, echo,wrap, greet, "));
            assertThat(result.success()).as(result.messages()).isTrue();
            assertThat(render(result)).isEqualTo("hello|Ada!|hello|property|body|empty|property");
            assertThat(Files.readString(result.generated().resolve("templates/HelloTemplate.java")))
                    .contains("engine.invokeHelper(\"greet\"", "engine.invokeHelper(\"wrap\"", "depth0.greet()")
                    .doesNotContain("engine.hasHelper(\"greet\")", "engine.hasHelper(\"wrap\")");
        }
    }

    @Test
    void compilesSameModuleModelHelpersAndClientTogether() throws Exception {
        var result = compile(
                "{{@model example.Person}}\n{{shout name suffix=\"!\"}}",
                Map.of(
                        "Person", """
                            package example;
                            public record Person(String name) {}
                            """,
                        "Helpers", """
                            package example;
                            import dev.handlebarsjava.Helper;
                            @Helper.Provider
                            public class Helpers {
                                @Helper.Method("shout")
                                public static String uppercase(String name, @Helper.Hash("suffix") String suffix) {
                                    return name.toUpperCase() + suffix;
                                }
                            }
                            """,
                        "Client", """
                            package example;
                            import dev.handlebarsjava.*;
                            import templates.Templates;
                            public class Client {
                                public static String render() {
                                    ExecutableTemplate<Person> view = Templates.hello();
                                    return Handlebars.builder().build().render(view, new Person("Ada"));
                                }
                            }
                            """),
                "example.Helpers");
        assertThat(result.success()).as(result.messages()).isTrue();
        assertThat(Files.readString(result.generated().resolve("templates/HelloTemplate.java")))
                .contains("Helpers.uppercase(")
                .contains(".name()");
        assertThat(render(result)).isEqualTo("ADA!");
    }

    @Test
    void recognizesStandardMavenAndGradleMainOutputDirectories() {
        assertThat(HandlebarsProcessor.isSupportedOutputDirectory(Path.of("/project/target/classes")))
                .isTrue();
        assertThat(HandlebarsProcessor.isSupportedOutputDirectory(Path.of("/project/build/classes/java/main")))
                .isTrue();
        assertThat(HandlebarsProcessor.isSupportedOutputDirectory(Path.of("/project/target/test-classes")))
                .isFalse();
        assertThat(HandlebarsProcessor.isSupportedOutputDirectory(Path.of("/project/build/classes/java/test")))
                .isFalse();
    }

    @Test
    void compilesInlineTemplatesBoundToTheirAnnotatedModel() throws Exception {
        var result = compileWithoutInputDirectories(Map.of(
                "app.model.Profile", """
                            package app.model;
                            import dev.handlebarsjava.ModelTemplate;
                            @ModelTemplate("Hello {{name}}.")
                            public record Profile(String name) {}
                            """,
                "app.model.ProfileSummary", """
                            package app.model;
                            import dev.handlebarsjava.ModelTemplate;
                            @ModelTemplate("Templates {{name}}.")
                            public record ProfileSummary(String name) {}
                            """,
                "app.report.Report", """
                            package app.report;
                            import dev.handlebarsjava.ModelTemplate;
                            @ModelTemplate("Report {{name}}.")
                            public record Report(String name) {}
                            """,
                "app.account.Account", """
                            package app.account;
                            import dev.handlebarsjava.ModelTemplate;
                            @ModelTemplate(name = "billing/account.hbs", value = "Account {{name}}.")
                            public record Account(String name) {}
                            """,
                "app.angle.Angle", """
                            package app.angle;
                            import dev.handlebarsjava.ModelTemplate;
                            @ModelTemplate(startDelimiter = "<%", endDelimiter = "%>", value = "Angle <% name %> {{name}}.")
                            public record Angle(String name) {}
                            """,
                "Client", """
                            package example;
                            import app.account.Account;
                            import app.model.ModelTemplates;
                            import app.model.Profile;
                            import app.model.ProfileSummary;
                            import dev.handlebarsjava.runtime.RuntimeHandlebars;
                            import app.account.AccountTemplates;
                            import app.report.ReportTemplates;
                            public class Client {
                                public static String render() {
                                    var runtime = RuntimeHandlebars.builder()
                                        .withRegistry(
                                            new ModelTemplates(), new ReportTemplates(), new AccountTemplates(),
                                            new app.angle.AngleTemplates())
                                        .build();
                                    var profile = new Profile("Ada");
                                    var templatesProfile = new ProfileSummary("Lin");
                                    return runtime.render(ModelTemplates.profile(), profile).strip()
                                        + "|" + runtime.render(ModelTemplates.profileSummary(), templatesProfile).strip()
                                        + "|" + runtime.render(ReportTemplates.report(),
                                            new app.report.Report("Grace")).strip()
                                        + "|" + runtime.render(AccountTemplates.account(), new Account("Edsger")).strip()
                                        + "|" + runtime.render(app.angle.AngleTemplates.angle(), new app.angle.Angle("Joan")).strip();
                                }
                            }
                            """));

        assertThat(result.success()).as(result.messages()).isTrue();
        assertThat(Files.readString(result.generated().resolve("app/model/ProfileTemplate.java")))
                .contains("\"profile.hbs\"")
                .doesNotContain("\"app.model.Profile\"")
                .contains(".name()")
                .doesNotContain("InlineProfile");
        assertThat(Files.readString(result.generated().resolve("app/report/ReportTemplate.java")))
                .contains("\"report.hbs\"");
        assertThat(Files.readString(result.generated().resolve("app/model/ModelTemplates.java")))
                .contains("case \"profile.hbs\"", "case \"profile-summary.hbs\"");
        assertThat(Files.readString(result.generated().resolve("app/account/AccountTemplates.java")))
                .contains("case \"billing/account.hbs\"");
        assertThat(render(result))
                .isEqualTo("Hello Ada.|Templates Lin.|Report Grace.|Account Edsger.|Angle Joan {{name}}.");
    }

    @Test
    void resolvesInheritedGenericPropertiesAndIterableItems() throws Exception {
        var result = compile(
                "{{@model example.People}}\n{{#each values}}{{name}};{{/each}}",
                Map.of(
                        "Person", "package example; public record Person(String name) {}",
                        "Base", """
                            package example;
                            public class Base<T> {
                                private final java.util.List<T> values;
                                public Base(java.util.List<T> values) { this.values = values; }
                                public java.util.List<T> getValues() { return values; }
                            }
                            """,
                        "People", """
                            package example;
                            public class People extends Base<Person> {
                                public People() { super(java.util.List.of(new Person("Ada"))); }
                            }
                            """,
                        "Client", """
                            package example;
                            import dev.handlebarsjava.*;
                            import templates.Templates;
                            public class Client {
                                public static String render() {
                                    return Handlebars.builder().build().render(Templates.hello(), new People());
                                }
                            }
                            """),
                "");
        assertThat(result.success()).as(result.messages()).isTrue();
        assertThat(render(result)).isEqualTo("Ada;");
        assertThat(Files.readString(result.generated().resolve("templates/HelloTemplate.java")))
                .contains(".getValues()")
                .contains(".name()");
    }

    @Test
    void preservesParameterizedModelAndRejectsWrongClientType() throws Exception {
        var result = compile(
                "{{@model java.util.List<example.Person>}}\n{{#each this}}{{name}}{{/each}}",
                Map.of(
                        "Person", "package example; public record Person(String name) {}",
                        "Client", """
                            package example;
                            import dev.handlebarsjava.*;
                            import templates.Templates;
                            public class Client {
                                public static String render() {
                                    return Handlebars.builder().build().render(Templates.hello(), "wrong");
                                }
                            }
                            """),
                "");
        assertThat(result.success()).isFalse();
        assertThat(result.messages()).contains("incompatible");
    }

    @Test
    void discoversAnnotatedProvidersWithoutExplicitNames() throws Exception {
        var result = compile("{{shout \"Ada\"}}", Map.of("Helpers", """
                            package example;
                            import dev.handlebarsjava.Helper;
                            @Helper.Provider
                            public class Helpers {
                                public static String shout(String name) { return name.toUpperCase(); }
                            }
                            """), "");
        assertThat(result.success()).as(result.messages()).isTrue();
        assertThat(Files.readString(result.generated().resolve("templates/HelloTemplate.java")))
                .contains("Helpers.shout(");
    }

    @Test
    void discoversClassAnnotatedNestedProvidersAndMergesExplicitNames() throws Exception {
        var result = compile(
                "{{shout \"Ada\"}} {{extra}}",
                Map.of(
                        "Helpers", """
                    package example;
                    import dev.handlebarsjava.Helper;
                    public class Helpers {
                        @Helper.Provider
                        public static class Nested {
                            @Helper.Method("shout")
                            public static String shout(String name) { return name.toUpperCase(); }
                            public static String ignored() { return "ignored"; }
                        }
                    }
                    """,
                        "Additional", """
                    package example;
                    public class Additional {
                        public static String extra() { return "extra"; }
                    }
                    """),
                "example.Helpers.Nested,example.Additional");
        assertThat(result.success()).as(result.messages()).isTrue();
        assertThat(Files.readString(result.generated().resolve("templates/HelloTemplate.java")))
                .contains("Nested.shout(", "Additional.extra(");
    }

    @Test
    void discoversMethodOnlyAnnotatedProvidersWithKnownHelpersOnly() throws Exception {
        var result = compile("{{shout \"Ada\"}}", Map.of("Helpers", """
                    package example;
                    import dev.handlebarsjava.Helper;
                    public class Helpers {
                        @Helper.Method("shout")
                        public static String uppercase(String name) { return name.toUpperCase(); }
                        public static String ignored() { return "ignored"; }
                    }
                    """), "", Set.of("KNOWN_HELPERS_ONLY"));
        assertThat(result.success()).as(result.messages()).isTrue();
        assertThat(Files.readString(result.generated().resolve("templates/HelloTemplate.java")))
                .contains("Helpers.uppercase(")
                .doesNotContain("Helpers.ignored(");
    }

    @Test
    void discoversNestedInstanceMethodProvidersWithoutClassAnnotation() throws Exception {
        var result = compile("{{sayHi \"Ada\"}}", Map.of("Helpers", """
                    package example;
                    import dev.handlebarsjava.Helper;
                    public class Helpers {
                        public static class Nested {
                            @Helper.Method
                            public String sayHi(String name) { return "Hi " + name; }
                        }
                    }
                    """), "", Set.of("KNOWN_HELPERS_ONLY"));
        assertThat(result.success()).as(result.messages()).isTrue();
        assertThat(Files.readString(result.generated().resolve("templates/HelloTemplate.java")))
                .contains("Nested.class", ".sayHi(");
    }

    @Test
    void discoversEnumConstantProvidersWithoutClassAnnotation() throws Exception {
        var result = compile("{{greet}}", Map.of("Helpers", """
                    package example;
                    import dev.handlebarsjava.Helper;
                    import dev.handlebarsjava.Options;
                    public enum Helpers implements Helper {
                        @Helper.Method("greet") HELLO;
                        public Object apply(Options options) { return "Hi"; }
                    }
                    """), "", Set.of("KNOWN_HELPERS_ONLY"));
        assertThat(result.success()).as(result.messages()).isTrue();
        assertThat(Files.readString(result.generated().resolve("templates/HelloTemplate.java")))
                .contains("Helpers.HELLO.apply(");
    }

    @Test
    void registersOnlyMethodsMarkedAsHelpers() throws Exception {
        var result = compile("{{shout \"Ada\"}}", Map.of("Helpers", """
                    package example;
                    import dev.handlebarsjava.Helper;
                    @Helper.Provider
                    public class Helpers {
                        @Helper.Method("shout")
                        public static String shout(String name) { return name.toUpperCase(); }
                        public static String ignored() { return "ignored"; }
                    }
                    """), "");
        assertThat(result.success()).as(result.messages()).isTrue();
        var generated = Files.readString(result.generated().resolve("templates/HelloTemplate.java"));
        assertThat(generated).contains("Helpers.shout(").doesNotContain("Helpers.ignored(");
    }

    @Test
    void bindsContextMethodsPrimitiveArgumentsAndVarargsHelpers() throws Exception {
        var result = compile(
                "{{@model example.Person}}\n{{greet \"Hi\"}} {{sum 2 3 4}}",
                Map.of(
                        "Person", """
                            package example;
                            public record Person(String name) {
                                public String greet(String greeting) { return greeting + " " + name; }
                            }
                            """,
                        "Helpers", """
                            package example;
                            public class Helpers {
                                public static int sum(int... values) {
                                    return java.util.Arrays.stream(values).sum();
                                }
                            }
                            """,
                        "Client", """
                            package example;
                            import dev.handlebarsjava.*;
                            import templates.Templates;
                            public class Client {
                                public static String render() {
                                    return Handlebars.builder().build().render(Templates.hello(), new Person("Ada"));
                                }
                            }
                            """),
                "example.Helpers");
        assertThat(result.success()).as(result.messages()).isTrue();
        assertThat(render(result)).isEqualTo("Hi Ada 9");
    }

    @Test
    void bindsEnumHelpersWithoutLoadingApplicationClasses() throws Exception {
        var result = compile(
                "{{loud}}",
                Map.of(
                        "Helpers", """
                            package example;
                            import dev.handlebarsjava.*;
                            public enum Helpers implements Helper {
                                @Helper.Method("loud") UPPER;
                                public Object apply(Options options) { return "LOUD"; }
                            }
                            """,
                        "Client", """
                            package example;
                            import dev.handlebarsjava.*;
                            import templates.Templates;
                            public class Client {
                                public static String render() {
                                    return Handlebars.builder().build().render(Templates.hello(), new Object());
                                }
                            }
                            """),
                "example.Helpers");
        assertThat(result.success()).as(result.messages()).isTrue();
        assertThat(render(result)).isEqualTo("LOUD");
    }

    @Test
    void bindsSourceContextInjectionAndInstanceHelpers() throws Exception {
        var result = compile(
                "{{@model example.Person}}\n{{welcome prefix=\"Hi\"}} {{welcome prefix=\"Hi\"}}",
                Map.of(
                        "Person", "package example; public record Person(String name) {}",
                        "Helpers", """
                            package example;
                            import dev.handlebarsjava.Helper;
                            public class Helpers {
                                private int calls;
                                public String welcome(@Helper.Context Person person, @Helper.Hash("prefix") String prefix) {
                                    return prefix + " " + person.name() + ++calls;
                                }
                            }
                            """,
                        "Client", """
                            package example;
                            import dev.handlebarsjava.*;
                            import templates.Templates;
                            public class Client {
                                public static String render() {
                                    return Handlebars.builder().build().render(Templates.hello(), new Person("Ada"));
                                }
                            }
                            """),
                "example.Helpers");
        assertThat(result.success()).as(result.messages()).isTrue();
        assertThat(render(result)).isEqualTo("Hi Ada1 Hi Ada2");
        assertThat(render(result)).isEqualTo("Hi Ada1 Hi Ada2");
    }

    @Test
    void reportsInstanceProviderConstructionFailuresWithTemplateContext() throws Exception {
        for (var constructor : List.of(
                "public Helpers(String value) {}",
                "public Helpers() { throw new IllegalArgumentException(\"broken provider\"); }")) {
            var result = compile(
                    "{{welcome}}",
                    Map.of(
                            "Helpers",
                            "package example; public class Helpers { " + constructor
                                    + " public String welcome() { return \"Hi\"; } }",
                            "Client",
                            """
                                package example;
                                import dev.handlebarsjava.*;
                                import templates.Templates;
                                public class Client {
                                    public static String render() {
                                        return Handlebars.builder().build().render(Templates.hello(), new Object());
                                    }
                                }
                                """),
                    "example.Helpers");
            assertThat(result.success()).as(result.messages()).isTrue();
            var expected = constructor.contains("String value") ? "public no-argument constructor" : "broken provider";
            assertThatThrownBy(() -> render(result))
                    .cause()
                    .isInstanceOf(dev.handlebarsjava.TemplateException.class)
                    .hasMessageContaining("hello.hbs")
                    .hasMessageContaining(expected);
        }
    }

    @Test
    void reportsMissingModelAndHelperThroughJavacDiagnostics() throws Exception {
        var model = compile(
                "{{@model example.Missing}}\n{{name}}",
                Map.of("Client", "package example; class Client { templates.Templates templates; }"),
                "");
        assertThat(model.success()).isFalse();
        assertThat(model.messages())
                .containsPattern("[/\\\\][^\\n]*hello\\.hbs:\\[1,10\\] Cannot resolve type 'example\\.Missing'")
                .contains("1 | {{@model example.Missing}}", "^^^^^^^^^^^^^")
                .doesNotContain("Handlebars:");

        var helper = compile("Hello", Map.of("Client", "package example; class Client {}"), "example.MissingHelpers");
        assertThat(helper.success()).isFalse();
        assertThat(helper.messages()).contains("example.MissingHelpers").doesNotContain("Handlebars:");
    }

    @Test
    void reportsTemplateSyntaxWithSourceEvidence() throws Exception {
        var result =
                compile("{{#if name}}\nhello\n{{/each}}", Map.of("Client", "package example; class Client {}"), "");
        assertThat(result.success()).isFalse();
        assertThat(result.messages())
                .containsPattern("[/\\\\][^\\n]*hello\\.hbs:\\[3,\\d+\\] Mismatched block tags")
                .contains("^")
                .doesNotContain("Handlebars:");
    }

    @Test
    void reportsCompileErrorsWithFullTemplatePathInJavacFormat() throws Exception {
        var result = compile(
                "{{@model example.Stocks}}\nItems: {{itemstypo}}",
                Map.of("Stocks", "package example; public record Stocks(String items) {}"),
                "",
                Set.of("STRICT"));
        assertThat(result.success()).isFalse();
        assertThat(result.messages())
                .containsPattern("[/\\\\][^\\n]*hello\\.hbs:\\[2,\\d+\\] 'itemstypo' not defined on example\\.Stocks:")
                .contains("^")
                .doesNotContain("Handlebars:");
    }

    @Test
    void reportsInlineTemplateErrorsAgainstTheJavaSourceFile() throws Exception {
        var source = directory.resolve("src/app/Profile.java");
        Files.createDirectories(source.getParent());
        Files.writeString(source, """
                package app;
                import dev.handlebarsjava.ModelTemplate;
                @ModelTemplate(\"\"\"
                        {{#if name}}
                        hello
                          {{/each}}\"\"\")
                public record Profile(String name) {}
                """);
        var diagnostics = new java.io.StringWriter();
        var compiler = javax.tools.ToolProvider.getSystemJavaCompiler();
        var task = compiler.getTask(
                diagnostics,
                null,
                null,
                List.of(
                        "--release",
                        "21",
                        "-d",
                        Files.createDirectories(directory.resolve("target/classes"))
                                .toString()),
                null,
                compiler.getStandardFileManager(null, null, null).getJavaFileObjects(source));
        task.setProcessors(List.of(new HandlebarsProcessor()));
        assertThat(task.call()).isFalse();
        assertThat(diagnostics.toString())
                .contains(source + ":[6,13] Mismatched block tags", "   5 | hello", "   6 |   {{/each}}")
                .doesNotContain("@model");
    }

    @Test
    void appliesCompilerOptionsToParsingAndGeneration() throws Exception {
        var result = compile("{{! comment}}\nHello", Map.of("Client", """
                            package example;
                            import dev.handlebarsjava.*;
                            import templates.Templates;
                            public class Client {
                                public static String render() {
                                    return Handlebars.builder().build().render(Templates.hello(), new Object());
                                }
                            }
                            """), "", Set.of("IGNORE_STAND_ALONE", "STRICT"));
        assertThat(result.success()).as(result.messages()).isTrue();
        assertThat(render(result)).isEqualTo("\nHello");
        assertThat(Files.readString(result.generated().resolve("templates/HelloTemplate.java")))
                .contains("import static dev.handlebarsjava.lookup.PropertyLookup.STRICT;");
    }

    @Test
    void embedsTemplateSourceOnlyWhenRequested() throws Exception {
        var client = Map.of("Client", """
                package example;
                import templates.Templates;
                public class Client {
                    public static String render() {
                        return Templates.hello().getName() + "|" + Templates.hello().getSource();
                    }
                }
                """);
        for (var options : List.of(Set.<String>of(), Set.of("KEEP_SOURCE"))) {
            var result = compile("Hello {{name}}", client, "", options);
            assertThat(result.success()).as(result.messages()).isTrue();
            assertThat(render(result)).isEqualTo(options.isEmpty() ? "hello.hbs|null" : "hello.hbs|Hello {{name}}");
            var generated = Files.readString(result.generated().resolve("templates/HelloTemplate.java"));
            if (options.isEmpty()) {
                assertThat(generated).doesNotContain("TEMPLATE_SOURCE");
            } else {
                assertThat(generated).contains("TEMPLATE_SOURCE");
            }
        }
    }

    @Test
    void reportsUnknownCompilerOptions() throws Exception {
        var result = compile(
                "Hello", Map.of("Client", "package example; class Client {}"), "", Set.of("NOT_A_COMPILER_OPTION"));
        assertThat(result.success()).isFalse();
        assertThat(result.messages())
                .contains("Handlebars: Unknown compiler option: NOT_A_COMPILER_OPTION")
                .contains("(set with -Ahandlebars.compilerOptions)");
    }

    @Test
    void scansBothTemplateExtensionsAndPreservesLogicalNames() throws Exception {
        var roots = Files.createDirectories(directory.resolve("templates"));
        Files.writeString(roots.resolve("mail.hbs.html"), "<b>Mail</b>");
        Files.writeString(roots.resolve("ignored.txt"), "{{invalid");
        var result = compile("Hello", Map.of("Client", "package example; class Client {}"), "");
        assertThat(result.success()).as(result.messages()).isTrue();
        var registry = Files.readString(result.generated().resolve("templates/Templates.java"));
        assertThat(registry)
                .contains("case \"hello.hbs\"", "case \"mail.hbs.html\"")
                .doesNotContain("ignored.txt");
    }

    @Test
    void resolvesNestedModelAndArrayElements() throws Exception {
        var result = compile(
                "{{@model example.Models.People}}\n{{#each people}}{{name}}{{/each}}",
                Map.of(
                        "Models", """
                            package example;
                            public class Models {
                                public record Person(String name) {}
                                public record People(Person[] people) {}
                            }
                            """,
                        "Client", """
                            package example;
                            import dev.handlebarsjava.*;
                            import templates.Templates;
                            public class Client {
                                public static String render() {
                                    return Handlebars.builder().build().render(Templates.hello(),
                                        new Models.People(new Models.Person[] {new Models.Person("Ada")}));
                                }
                            }
                            """),
                "");
        assertThat(result.success()).as(result.messages()).isTrue();
        assertThat(render(result)).isEqualTo("Ada");
    }

    @Test
    void rejectsGeneratedClassNameCollision() throws Exception {
        var roots = Files.createDirectories(directory.resolve("templates"));
        Files.writeString(roots.resolve("a-b.hbs"), "Hello");
        Files.createDirectories(roots.resolve("a"));
        Files.writeString(roots.resolve("a_b.hbs"), "Hello");
        var result = compile("Hi", Map.of("Client", "package example; class Client {}"), "");
        assertThat(result.success()).isFalse();
        assertThat(result.messages()).contains("class name collision");
    }

    @Test
    void waitsForModelGeneratedByAnotherProcessor() throws Exception {
        var generator = new AbstractProcessor() {
            private boolean generated;

            @Override
            public java.util.Set<String> getSupportedAnnotationTypes() {
                return java.util.Set.of("*");
            }

            @Override
            public SourceVersion getSupportedSourceVersion() {
                return SourceVersion.latestSupported();
            }

            @Override
            public boolean process(java.util.Set<? extends TypeElement> annotations, RoundEnvironment round) {
                if (!generated && !round.processingOver()) {
                    generated = true;
                    try (var writer = processingEnv
                            .getFiler()
                            .createSourceFile("example.Person")
                            .openWriter()) {
                        writer.write("package example; public record Person(String name) {}");
                    } catch (IOException e) {
                        throw new IllegalStateException(e);
                    }
                }
                return false;
            }
        };
        var result = compile(
                "{{@model example.Person}}\n{{name}}",
                Map.of("Client", "package example; class Client {}"),
                "",
                generator);
        assertThat(result.success()).as(result.messages()).isTrue();
        assertThat(result.generated().resolve("templates/Templates.java")).exists();
    }

    private record Compilation(boolean success, String messages, Path classes, Path generated) {}

    @Test
    void generatesIndependentRootRegistriesAndDeduplicatesNestedInputs() throws Exception {
        var web = Files.createDirectories(directory.resolve("web-templates"));
        var admin = Files.createDirectories(web.resolve("admin"));
        var user = Files.createDirectories(web.resolve("user"));
        var email = Files.createDirectories(directory.resolve("email-templates"));
        Files.writeString(web.resolve("main.hbs"), "Web {{name}}");
        Files.writeString(admin.resolve("main.hbs"), "Admin");
        Files.writeString(user.resolve("user.hbs"), "User");
        Files.writeString(user.resolve("123.hbs"), "Number");
        var keyword = Files.createDirectories(web.resolve("class"));
        Files.writeString(keyword.resolve("view.hbs.html"), "Keyword");
        Files.writeString(email.resolve("main.hbs"), "Email");
        var result = compile(List.of(admin, email, web, web.resolve(".")), Map.of("Client", """
                    package example;
                    import dev.handlebarsjava.*;
                    import webtemplates.WebTemplates;
                    import emailtemplates.EmailTemplates;
                    public class Client {
                        public static String render() {
                            ExecutableTemplate<Object> user = new webtemplates.user.UserTemplate();
                            var web = Handlebars.builder().withRegistry(new WebTemplates()).build();
                            var email = Handlebars.builder().withRegistry(new EmailTemplates()).build();
                            return web.render("main.hbs", java.util.Map.of("name", "Ada"))
                                + "|" + web.render("admin/main.hbs", new Object())
                                + "|" + web.render(user, new Object())
                                + "|" + email.render("main.hbs", new Object());
                        }
                    }
                    """), "", Set.of());

        assertThat(result.success()).as(result.messages()).isTrue();
        assertThat(render(result)).isEqualTo("Web Ada|Admin|User|Email");
        assertThat(result.generated().resolve("webtemplates/MainTemplate.java")).exists();
        assertThat(result.generated().resolve("webtemplates/user/UserTemplate.java"))
                .exists();
        assertThat(result.generated().resolve("webtemplates/user/_123Template.java"))
                .exists();
        assertThat(result.generated().resolve("webtemplates/class_/ViewTemplate.java"))
                .exists();
        assertThat(result.generated().resolve("admin/AdminTemplate.java")).doesNotExist();
    }

    private Compilation compile(
            String template, Map<String, String> sources, String helpers, AbstractProcessor... additionalProcessors)
            throws IOException {
        return compile(template, sources, helpers, Set.of(), additionalProcessors);
    }

    private Compilation compile(
            String template,
            Map<String, String> sources,
            String helpers,
            Set<String> compilerOptions,
            AbstractProcessor... additionalProcessors)
            throws IOException {
        var roots = Files.createDirectories(directory.resolve("templates"));
        Files.writeString(roots.resolve("hello.hbs"), template);
        return compile(List.of(roots), sources, helpers, compilerOptions, additionalProcessors);
    }

    private Compilation compile(
            List<Path> roots,
            Map<String, String> sources,
            String helpers,
            Set<String> compilerOptions,
            AbstractProcessor... additionalProcessors)
            throws IOException {
        return compile(roots, sources, helpers, compilerOptions, true, additionalProcessors);
    }

    private Compilation compileWithoutInputDirectories(Map<String, String> sources) throws IOException {
        return compile(List.of(), sources, "", Set.of(), false);
    }

    private Compilation compile(
            List<Path> roots,
            Map<String, String> sources,
            String helpers,
            Set<String> compilerOptions,
            boolean includeInputDirectories,
            AbstractProcessor... additionalProcessors)
            throws IOException {
        return compile(
                roots, sources, helpers, compilerOptions, includeInputDirectories, Map.of(), additionalProcessors);
    }

    private Compilation compile(
            List<Path> roots,
            Map<String, String> sources,
            String helpers,
            Set<String> compilerOptions,
            boolean includeInputDirectories,
            Map<String, String> processorOptions,
            AbstractProcessor... additionalProcessors)
            throws IOException {
        var classes = Files.createTempDirectory(directory, "classes");
        var generated = Files.createTempDirectory(directory, "generated");
        var files = sources.entrySet().stream()
                .map(entry -> JavaFileObjects.forSourceString(
                        entry.getKey().contains(".") ? entry.getKey() : "example." + entry.getKey(), entry.getValue()))
                .toList();
        var options = new ArrayList<>(List.of("--release", "21"));
        processorOptions.forEach((name, value) -> options.add("-A" + name + "=" + value));
        if (includeInputDirectories) {
            options.add("-A" + HandlebarsProcessor.INPUT_DIRECTORIES + "="
                    + roots.stream()
                            .map(Path::toString)
                            .collect(java.util.stream.Collectors.joining(File.pathSeparator)));
        }
        if (!helpers.isEmpty()) {
            options.add("-A" + HandlebarsProcessor.KNOWN_HELPERS + "=" + helpers);
        }
        if (!compilerOptions.isEmpty()) {
            options.add("-A" + HandlebarsProcessor.COMPILER_OPTIONS + "=" + String.join(",", compilerOptions));
        }
        var processors = new ArrayList<AbstractProcessor>();
        processors.add(new HandlebarsProcessor());
        processors.addAll(List.of(additionalProcessors));
        var compilation =
                Compiler.javac().withProcessors(processors).withOptions(options).compile(files);
        if (compilation.status() == com.google.testing.compile.Compilation.Status.SUCCESS) {
            for (var file : compilation.generatedFiles()) {
                if (file.getKind() != javax.tools.JavaFileObject.Kind.SOURCE
                        && file.getKind() != javax.tools.JavaFileObject.Kind.CLASS) continue;
                var path = Path.of(file.toUri().getPath());
                var relative = path.subpath(1, path.getNameCount());
                var output = file.getKind() == javax.tools.JavaFileObject.Kind.SOURCE ? generated : classes;
                var target = output.resolve(relative);
                Files.createDirectories(target.getParent());
                if (file.getKind() == javax.tools.JavaFileObject.Kind.SOURCE) {
                    Files.writeString(target, file.getCharContent(false));
                } else {
                    try (var input = file.openInputStream()) {
                        Files.copy(input, target);
                    }
                }
            }
        }
        var messages = compilation.diagnostics().stream()
                .map(Object::toString)
                .collect(java.util.stream.Collectors.joining("\n"));
        return new Compilation(
                compilation.status() == com.google.testing.compile.Compilation.Status.SUCCESS,
                messages,
                classes,
                generated);
    }

    private Object render(Compilation compilation) throws Exception {
        try (var loader = new URLClassLoader(
                new URL[] {compilation.classes().toUri().toURL()}, getClass().getClassLoader())) {
            return loader.loadClass("example.Client").getMethod("render").invoke(null);
        }
    }
}
