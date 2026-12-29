/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.compiler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.testing.compile.Compiler;
import com.google.testing.compile.JavaFileObjects;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.parser.HandlebarsParser;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.TypeElement;
import org.junit.jupiter.api.Test;

class HandlebarsCompilerApiTest {
    private static final HandlebarsParser PARSER = new HandlebarsParser();
    private static final Set<CompilerOption> AST = Set.of(CompilerOption.GENERATE_AST);

    @Test
    void derivesEnumConstantFromFragmentNames() {
        var cases = List.of(
                Map.entry("first", "FIRST"),
                Map.entry("first-second", "FIRST_SECOND"),
                Map.entry("first second", "FIRST_SECOND"),
                Map.entry("first_second", "FIRST_SECOND"),
                Map.entry("first.second", "FIRST_SECOND"),
                Map.entry("first/second", "FIRST_SECOND"),
                Map.entry("first\\second", "FIRST_SECOND"),
                Map.entry("first\u2014second", "FIRST_SECOND"),
                Map.entry("--first---second--", "FIRST_SECOND"),
                Map.entry("-A", "A"),
                Map.entry("", "__"),
                Map.entry("!!!", "__"),
                Map.entry("1", "_1"),
                Map.entry("9lives", "_9LIVES"),
                Map.entry("\u0661value", "_\u0661VALUE"),
                Map.entry("archiveActions", "ARCHIVE_ACTIONS"),
                Map.entry("HTTPServer", "HTTP_SERVER"),
                Map.entry("HTTP", "HTTP"),
                Map.entry("v2Value", "V2_VALUE"),
                Map.entry("\u01c5A", "\u01c4A"),
                Map.entry("first\u00e6\u00f8", "FIRST\u00c6\u00d8"),
                Map.entry("\ud801\udc28Name", "\ud801\udc00_NAME"));
        for (var entry : cases) {
            var actual = HandlebarsCompiler.fragmentConstantName(entry.getKey());
            assertThat(actual).as("fragment %s", entry.getKey()).isEqualTo(entry.getValue());
            assertThat(SourceVersion.isIdentifier(actual))
                    .as("valid identifier: %s", actual)
                    .isTrue();
            assertThat(SourceVersion.isKeyword(actual))
                    .as("not a keyword: %s", actual)
                    .isFalse();
        }
    }

    @Test
    void derivesClassNamesFromTemplateNames() {
        assertThat(HandlebarsCompiler.toClassName("hello-world.hbs")).isEqualTo("HelloWorld");
        assertThat(HandlebarsCompiler.toClassName("caf\u00e9.hbs")).isEqualTo("Cafe");
        assertThat(HandlebarsCompiler.toClassName("\u00e6\u00f8.hbs")).isEqualTo("UE6UF8");
        assertThat(HandlebarsCompiler.toClassName("\u2014x.hbs")).isEqualTo("X");
        assertThat(HandlebarsCompiler.toClassName("1st.hbs")).isEqualTo("_1st");
        assertThat(HandlebarsCompiler.toClassName("plain")).isEqualTo("Plain");
        assertThat(HandlebarsCompiler.toClassName("a".repeat(200) + ".hbs")).hasSize(128);
        assertThatThrownBy(() -> HandlebarsCompiler.toClassName("!!!.hbs"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Cannot derive");
        assertThatThrownBy(() -> HandlebarsCompiler.toClassName("con.hbs"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("reserved on Windows");
        assertThatThrownBy(() -> HandlebarsCompiler.toClassName("lpt1.hbs"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void derivesAccessorsAndRegistryNames() {
        assertThat(HandlebarsCompiler.templateAccessorName("hello.hbs")).isEqualTo("hello");
        assertThat(HandlebarsCompiler.templateAccessorName("foo.hbs.html")).isEqualTo("foo");
        assertThat(HandlebarsCompiler.templateAccessorName("class.hbs")).isEqualTo("classTemplate");
        assertThat(HandlebarsCompiler.templateAccessorName("get-class.hbs")).isEqualTo("getClassTemplate");
        assertThat(HandlebarsCompiler.templateAccessorName("Hash-Code.hbs")).isEqualTo("hashCodeTemplate");

        assertThat(HandlebarsCompiler.registryClassName(Path.of("/x/views"))).isEqualTo("views.ViewsTemplates");
        assertThat(HandlebarsCompiler.registryClassName(Path.of("/x/mailTemplate")))
                .isEqualTo("mailtemplate.MailTemplates");
        assertThat(HandlebarsCompiler.registryClassName(Path.of("/x/mailTemplates")))
                .isEqualTo("mailtemplates.MailTemplates");
        assertThatThrownBy(() -> HandlebarsCompiler.registryClassName(Path.of("/")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("directory name");

        assertThat(HandlebarsCompiler.inlineRegistryClassName("com.acme")).isEqualTo("com.acme.AcmeTemplates");
        assertThat(HandlebarsCompiler.inlineRegistryClassName("com.acmeTemplate"))
                .isEqualTo("com.acmeTemplate.AcmeTemplates");
        assertThat(HandlebarsCompiler.inlineRegistryClassName("com.acmeTemplates"))
                .isEqualTo("com.acmeTemplates.AcmeTemplates");
        assertThat(HandlebarsCompiler.inlineRegistryClassName("acme")).isEqualTo("acme.AcmeTemplates");
        assertThatThrownBy(() -> HandlebarsCompiler.inlineRegistryClassName(null))
                .isInstanceOf(NullPointerException.class);

        assertThat(HandlebarsCompiler.inlineTemplateClassName("Greeting"))
                .isEqualTo("dev.handlebarsjava.generated.GreetingTemplate");
        assertThat(HandlebarsCompiler.inlineTemplateClassName("a.b.Greeting")).isEqualTo("a.b.GreetingTemplate");
        assertThat(HandlebarsCompiler.inlineTemplateClassName("a.b.GreetingTemplate"))
                .isEqualTo("a.b.GreetingTemplate");
        assertThat(HandlebarsCompiler.inlineTemplateClassName("a.b.GreetingTemplates"))
                .isEqualTo("a.b.GreetingTemplates");
    }

    @Test
    void derivesTemplateClassNamesFromRoots() {
        var root = Path.of("/x/views");
        assertThat(HandlebarsCompiler.templateClassName(root, "home.hbs")).isEqualTo("views.HomeTemplate");
        assertThat(HandlebarsCompiler.templateClassName(root, "admin/users/list.hbs.html"))
                .isEqualTo("views.admin.users.ListTemplate");
        assertThat(HandlebarsCompiler.templateClassName(root, "admin\\int/list.hbs"))
                .isEqualTo("views.admin.int_.ListTemplate");
        assertThat(HandlebarsCompiler.templateClassName(root, "plain")).isEqualTo("views.PlainTemplate");
        assertThat(HandlebarsCompiler.templateClassName(Path.of("/x/class"), "a.hbs"))
                .isEqualTo("class_.ATemplate");
    }

    @Test
    void compilesFilesRegistriesAndInlineTemplates() throws Exception {
        javac(environment -> {
            var compiler = HandlebarsCompiler.forProcessing(environment, List.of("sample.Helpers"), AST);
            var root = Path.of("/x/views");
            var first = PARSER.parse("a/home.hbs", "{{shout title}}", AST);
            var second = PARSER.parse("b.hbs", "{{@model sample.Item}}\n{{title}}", AST);
            var multi = HandlebarsCompiler.forProcessing(environment, List.of("sample.Helpers", "sample.Other"), AST);
            assertThat(multi.compileRegistry(root, List.of(PARSER.parse("i.hbs", "{{inst title}}", AST))))
                    .contains("List.of(Helpers.class)")
                    .doesNotContain("Other.class");
            assertThat(multi.compileRegistry(root, List.of(first))).doesNotContain("helperProviders");
            assertThat(compiler.compile(root, first)).contains("package views.a;", "class HomeTemplate");
            assertThat(compiler.compileRegistry(root, List.of(first, second)))
                    .contains("package views;", "class ViewsTemplates", "aHome");
            assertThat(compiler.compileRegistry("Reg", List.of(first, second)))
                    .contains("dev.handlebarsjava.generated", "class Reg");
            assertThat(compiler.compileRegistry("a.b.Reg", List.of(first))).contains("package a.b;");
            assertThat(compiler.compileInlineTemplate("sample.Item", second)).contains("class ItemTemplate");
            assertThat(compiler.compileInlineRegistry("sample", List.of(second), template -> "sample.Item"))
                    .contains("class SampleTemplates", "item");
            assertThat(compiler.describeKnownHelpers())
                    .anyMatch(line -> line.contains("shout") && line.contains("[static]"))
                    .anyMatch(line -> line.contains("inst") && line.contains("[instance]"))
                    .anyMatch(line -> line.contains("[options]"));
        });
    }

    @Test
    void rejectsInvalidRegistries() throws Exception {
        javac(environment -> {
            var plain = HandlebarsCompiler.forProcessing(environment, List.of(), Set.of());
            var ast = HandlebarsCompiler.forProcessing(environment, List.of(), AST);
            var one = PARSER.parse("one.hbs", "x", Set.of());
            var two = PARSER.parse("two.hbs", "y", Set.of());
            var astOne = PARSER.parse("one.hbs", "x", AST);
            var astTwo = PARSER.parse("two.hbs", "x", AST);
            assertThatThrownBy(() -> plain.compileRegistry((String) null, List.of(one)))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> plain.compileRegistry("Reg", null)).isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> plain.compileRegistry("var", List.of(one)))
                    .hasMessageContaining("Invalid registry class name");
            assertThatThrownBy(() -> plain.compileRegistry("not valid", List.of(one)))
                    .hasMessageContaining("not a valid name");
            assertThatThrownBy(() -> plain.compileRegistry("Reg", List.of(one, one)))
                    .hasMessageContaining("Duplicate template name");
            assertThatThrownBy(() -> plain.compileRegistry("dev.handlebarsjava.generated.OneTemplate", List.of(one)))
                    .hasMessageContaining("Generated class name collision");
            assertThatThrownBy(() -> plain.compileInlineRegistry("p", List.of(one, two), template -> "q.Same"))
                    .hasMessageContaining("Generated class name collision");
            assertThatThrownBy(() -> plain.compileInlineRegistry(
                            "p", List.of(one, two), template -> template == one ? "a.Same" : "b.Same"))
                    .hasMessageContaining("accessor name collision");
            assertThatThrownBy(() -> plain.compileInlineTemplate(null, one)).isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> plain.compileInlineTemplate("a.B", null)).isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> plain.compileInlineRegistry(null, List.of(), t -> "a.B"))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> plain.compileInlineRegistry("p", List.of(), null))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> HandlebarsCompiler.forProcessing(null, List.of(), Set.of()))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> HandlebarsCompiler.forProcessing(environment, null, Set.of()))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> HandlebarsCompiler.forProcessing(environment, List.of(), null))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> HandlebarsCompiler.forProcessing(environment, List.of(), Set.of(), null))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> HandlebarsCompiler.forProcessing(environment, List.of("sample.Nope"), Set.of())
                            .describeKnownHelpers())
                    .isInstanceOf(UnresolvedTypeException.class)
                    .satisfies(e ->
                            assertThat(((UnresolvedTypeException) e).typeName()).isEqualTo("sample.Nope"));
            assertThatThrownBy(() -> plain.compile(PARSER.parse("bad", "{{@model int}}\nx", Set.of())))
                    .hasMessageContaining("Model must be a class or interface");
            assertThatThrownBy(() -> HandlebarsCompiler.inlineRegistryClassName(""))
                    .isInstanceOf(IllegalArgumentException.class);
        });
    }

    private void javac(Consumer<ProcessingEnvironment> action) {
        var failure = new Throwable[1];
        var processor = new AbstractProcessor() {
            private boolean processed;

            @Override
            public Set<String> getSupportedAnnotationTypes() {
                return Set.of("*");
            }

            @Override
            public SourceVersion getSupportedSourceVersion() {
                return SourceVersion.latestSupported();
            }

            @Override
            public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
                if (!processed && !round.processingOver()) {
                    processed = true;
                    try {
                        action.accept(processingEnv);
                    } catch (Throwable e) {
                        failure[0] = e;
                    }
                }
                return false;
            }
        };
        var sources = Map.of(
                "sample.Other",
                "package sample; public class Other { public String more(String s) { return s; } }",
                "sample.Item",
                "package sample; public class Item { public String title; }",
                "sample.Helpers",
                """
                    package sample;
                    import dev.handlebarsjava.*;
                    public class Helpers {
                        public static String shout(String s) { return s; }
                        public String inst(String s) { return s; }
                        public static String block(Options options) { return ""; }
                    }
                    """);
        Compiler.javac()
                .withProcessors(processor)
                .compile(sources.entrySet().stream()
                        .map(entry -> JavaFileObjects.forSourceString(entry.getKey(), entry.getValue()))
                        .toList());
        if (failure[0] != null) {
            if (failure[0] instanceof Error error) throw error;
            throw new AssertionError(failure[0]);
        }
    }
}
