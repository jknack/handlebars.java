/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.handlebarsjava.helper.i18n.I18nJs;
import dev.handlebarsjava.helper.i18n.I18nJsGenerator;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class I18nJsGeneratorTest {
    @TempDir
    Path dir;

    Path classes;
    Path out;

    @BeforeEach
    void setup() throws IOException {
        classes = Files.createDirectories(dir.resolve("classes"));
        out = dir.resolve("out");
        Files.writeString(classes.resolve("messages.properties"), "hello=Hello {0}\nuser.name=Name\n");
        Files.writeString(classes.resolve("messages_es.properties"), "hello=\u00a1Hola {0}!\n");
        Files.writeString(classes.resolve("messages_es_AR.properties"), "bye=Chau\n");
        Files.writeString(classes.resolve("other.properties"), "x=y\n");
    }

    private I18nJsGenerator.Options options(String bundle, boolean merge, I18nJs.Settings settings) {
        return new I18nJsGenerator.Options(
                bundle, List.of(classes), out, merge, StandardCharsets.UTF_8, "en", settings);
    }

    private String read(String name) throws IOException {
        return Files.readString(out.resolve(name));
    }

    @Test
    void generatesOneFilePerLocale() throws IOException {
        var files = I18nJsGenerator.generate(options("messages", false, I18nJs.Settings.defaults()));
        assertThat(files)
                .extracting(f -> f.getFileName().toString())
                .containsExactly("messages.js", "messages_es.js", "messages_es_AR.js");
        assertThat(read("messages.js"))
                .isEqualTo("(function() {\n  i18next.addResourceBundle(\"en\", \"translation\", {\n"
                        + "    \"hello\": \"Hello {{arg0}}\",\n"
                        + "    \"user\": {\n      \"name\": \"Name\"\n    }\n"
                        + "  }, true, true);\n})();\n");
        assertThat(read("messages_es.js")).contains("addResourceBundle(\"es\"").contains("\u00a1Hola {{arg0}}!");
        // inherits from the parent bundles, but not from the JVM default locale
        assertThat(read("messages_es_AR.js"))
                .contains("\"es-AR\"")
                .contains("\"bye\": \"Chau\"")
                .contains("Hola");
    }

    @Test
    void mergesIntoOneScript() throws IOException {
        var files = I18nJsGenerator.generate(options("messages", true, I18nJs.Settings.defaults()));
        assertThat(files).hasSize(1);
        var js = read("messages.js");
        assertThat(js).startsWith("(function() {\n").endsWith("})();\n");
        assertThat(js).contains("addResourceBundle(\"en\"", "addResourceBundle(\"es\"");
    }

    @Test
    void generatesJson() throws IOException {
        var settings = new I18nJs.Settings("i18next", "json", "translation", false, true);
        I18nJsGenerator.generate(options("messages", false, settings));
        assertThat(read("messages_es.json"))
                .startsWith("{")
                .contains("\"hello\": ")
                .doesNotContain("i18next");
        assertThat(read("messages.json")).contains("\"user.name\": \"Name\"");
    }

    @Test
    void mergesJsonIntoI18nextResources() throws IOException {
        var settings = new I18nJs.Settings("i18next", "json", "translation", true, true);
        var files = I18nJsGenerator.generate(options("messages", true, settings));
        assertThat(files).extracting(f -> f.getFileName().toString()).containsExactly("messages.json");
        assertThat(read("messages.json"))
                .isEqualTo("{\n"
                        + "  \"en\": {\n    \"translation\": {\n"
                        + "      \"hello\": \"Hello {{arg0}}\",\n"
                        + "      \"user\": {\n        \"name\": \"Name\"\n      }\n"
                        + "    }\n  },\n"
                        + "  \"es\": {\n    \"translation\": {\n"
                        + "      \"hello\": \"\u00a1Hola {{arg0}}!\",\n"
                        + "      \"user\": {\n        \"name\": \"Name\"\n      }\n"
                        + "    }\n  },\n"
                        + "  \"es-AR\": {\n    \"translation\": {\n"
                        + "      \"bye\": \"Chau\",\n"
                        + "      \"hello\": \"\u00a1Hola {{arg0}}!\",\n"
                        + "      \"user\": {\n        \"name\": \"Name\"\n      }\n"
                        + "    }\n  }\n}");
    }

    @Test
    void mergedJsonRejectsDuplicatedLanguages() throws IOException {
        Files.writeString(classes.resolve("messages_en.properties"), "hello=Hey\n");
        var settings = new I18nJs.Settings("i18next", "json", "translation", true, true);
        assertThatThrownBy(() -> I18nJsGenerator.generate(options("messages", true, settings)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("duplicated language 'en'");
    }

    @Test
    void supportsPackageAndPathBundleNames() throws IOException {
        var pkg = Files.createDirectories(classes.resolve("com/acme"));
        Files.writeString(pkg.resolve("labels.properties"), "a=b\n");
        assertThat(I18nJsGenerator.generate(options("com.acme.labels", false, I18nJs.Settings.defaults())))
                .hasSize(1);
        assertThat(I18nJsGenerator.generate(options("com/acme/labels", false, I18nJs.Settings.defaults())))
                .hasSize(1);
    }

    @Test
    void noBundlesGeneratesNothing() throws IOException {
        assertThat(I18nJsGenerator.generate(options("missing", false, I18nJs.Settings.defaults())))
                .isEmpty();
        assertThat(out).doesNotExist();
    }
}
