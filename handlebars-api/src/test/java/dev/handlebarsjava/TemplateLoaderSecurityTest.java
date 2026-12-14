/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TemplateLoaderSecurityTest {

    @Test
    void filesystemRejectsTraversal(@TempDir Path dir) throws IOException {
        var root = Files.createDirectory(dir.resolve("root"));
        Files.writeString(root.resolve("ok.hbs"), "ok");
        Files.writeString(dir.resolve("secret.hbs"), "secret");
        var loader = TemplateLoader.filesystem(root, ".hbs");

        assertThat(loader.load("ok")).isEqualTo("ok");
        for (var name : new String[] {
            "../secret",
            "..\\secret",
            "a/../../secret",
            "/etc/passwd",
            dir.resolve("secret").toString(),
            "a\0b"
        }) {
            assertThatThrownBy(() -> loader.load(name)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void filesystemRejectsSymlinkEscape(@TempDir Path dir) throws IOException {
        var root = Files.createDirectory(dir.resolve("root"));
        Files.writeString(dir.resolve("secret.hbs"), "secret");
        try {
            Files.createSymbolicLink(root.resolve("link.hbs"), dir.resolve("secret.hbs"));
        } catch (UnsupportedOperationException | IOException e) {
            return;
        }
        var loader = TemplateLoader.filesystem(root, ".hbs");

        assertThatThrownBy(() -> loader.load("link")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void classpathRejectsTraversal() {
        var loader = TemplateLoader.classpath("/templates", ".hbs");
        for (var name : new String[] {"../secret", "..\\secret", "a/../../secret", "/etc/passwd"}) {
            assertThatThrownBy(() -> loader.load(name)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void urlSchemesAndFragmentsAreTreatedAsLiteralNames(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("secret"), "secret");
        var classpath = TemplateLoader.classpath("/templates", ".hbs");
        var filesystem = TemplateLoader.filesystem(dir.resolve("root"), ".hbs");

        for (var name : new String[] {
            "file:/etc/passwd#", "classpath:application.properties#", "file:" + dir.resolve("secret") + "#", "x?"
        }) {
            assertThat(classpath.load(name)).isNull();
            assertThat(filesystem.load(name)).isNull();
        }
    }

    @Test
    void percentEncodedTraversalIsNotDecoded(@TempDir Path dir) throws IOException {
        var root = Files.createDirectory(dir.resolve("root"));
        Files.writeString(dir.resolve("secret.hbs"), "secret");
        var filesystem = TemplateLoader.filesystem(root, ".hbs");
        var classpath = TemplateLoader.classpath("/templates", ".hbs");

        for (var name : new String[] {"%2e%2e/secret", "%2e%2e%2fsecret", "..%2fsecret", "%252e%252e/secret"}) {
            assertThat(filesystem.load(name)).isNull();
            assertThat(classpath.load(name)).isNull();
        }
    }

    @Test
    void classpathRequiresRootOrExtension() {
        assertThatThrownBy(() -> TemplateLoader.classpath("", "")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TemplateLoader.classpath("/", "")).isInstanceOf(IllegalArgumentException.class);
        assertThat(TemplateLoader.classpath("", ".hbs")).isNotNull();
        assertThat(TemplateLoader.classpath("templates", "")).isNotNull();
    }
}
