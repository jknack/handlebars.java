/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.compiler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.handlebarsjava.parser.TemplateExtensions;
import dev.handlebarsjava.parser.TemplatePolicy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TemplateSourceGeneratorTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void readsSupportedTemplatesFromOutermostRootsOnly() throws Exception {
        var web = Files.createDirectories(temporaryDirectory.resolve("web-templates"));
        var admin = Files.createDirectories(web.resolve("admin"));
        var email = Files.createDirectories(temporaryDirectory.resolve("email-templates"));
        Files.writeString(web.resolve("main.hbs"), "Web");
        Files.writeString(admin.resolve("main.hbs"), "Admin");
        Files.writeString(email.resolve("main.hbs.html"), "Email");
        Files.writeString(web.resolve("ignore.txt"), "not a template");

        var templates = TemplateSourceGenerator.readTemplates(List.of(admin, web, web.resolve("."), email), Set.of());

        assertThat(templates)
                .containsOnlyKeys(
                        web.toAbsolutePath().normalize(), email.toAbsolutePath().normalize());
        assertThat(templates.get(web.toAbsolutePath().normalize()))
                .extracting(template -> template.templateName())
                .containsExactly("admin/main.hbs", "main.hbs");
        assertThat(templates.get(email.toAbsolutePath().normalize()))
                .extracting(template -> template.templateName())
                .containsExactly("main.hbs.html");
    }

    @Test
    void rejectsMissingTemplateRoot() {
        assertThatThrownBy(() ->
                        TemplateSourceGenerator.readTemplates(List.of(temporaryDirectory.resolve("missing")), Set.of()))
                .isInstanceOf(java.io.IOException.class)
                .hasMessageContaining("Template input directory does not exist");
    }

    @Test
    void readsCustomExtensionsAndWrapsParseErrors() throws Exception {
        var root = Files.createDirectories(temporaryDirectory.resolve("v5"));
        Files.writeString(root.resolve("a.hbs5"), "A");
        Files.writeString(root.resolve("b.hbs"), "B");
        var key = root.toAbsolutePath().normalize();
        assertThat(TemplateSourceGenerator.readTemplates(List.of(root), Set.of())
                        .get(key))
                .extracting(template -> template.templateName())
                .containsExactly("b.hbs");
        var custom = TemplateSourceGenerator.readTemplates(
                List.of(root), Set.of(), TemplatePolicy.trusted(), "{{", "}}", TemplateExtensions.of("hbs5", ".hbs"));
        assertThat(custom.get(key))
                .extracting(template -> template.templateName())
                .containsExactly("a.hbs5", "b.hbs");
        Files.writeString(root.resolve("bad.hbs"), "{{#if}}");
        assertThatThrownBy(() -> TemplateSourceGenerator.readTemplates(List.of(root), Set.of()))
                .isInstanceOf(java.io.IOException.class);
    }
}
