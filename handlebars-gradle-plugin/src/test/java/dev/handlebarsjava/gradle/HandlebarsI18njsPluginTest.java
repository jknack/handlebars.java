package dev.handlebarsjava.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HandlebarsI18njsPluginTest {
    @TempDir
    Path project;

    private void setup(String config) throws IOException {
        Files.writeString(project.resolve("settings.gradle"), "rootProject.name = 'demo'");
        Files.writeString(
                project.resolve("build.gradle"),
                "plugins { id 'java'; id 'dev.handlebarsjava.i18njs' }\nhandlebarsI18njs { " + config + " }\n");
        var dir = Files.createDirectories(project.resolve("src/main/resources"));
        Files.writeString(dir.resolve("messages.properties"), "hello=Hi {0}\nuser.name=Name\n");
        Files.writeString(dir.resolve("messages_es.properties"), "hello=Hola {0}\n");
    }

    private GradleRunner runner() {
        return GradleRunner.create()
                .withProjectDir(project.toFile())
                .withPluginClasspath()
                .withArguments("handlebarsI18njs");
    }

    private Path out(String name) {
        return project.resolve("build/handlebars/i18njs").resolve(name);
    }

    @Test
    void generatesOneJsonFilePerLocaleAndIsUpToDate() throws IOException {
        setup("");
        var first = runner().build();
        assertEquals(TaskOutcome.SUCCESS, first.task(":handlebarsI18njs").getOutcome());
        var es = Files.readString(out("messages_es.json"));
        assertTrue(es.startsWith("{") && es.contains("\"hello\": \"Hola {{arg0}}\""), es);
        assertTrue(Files.readString(out("messages.json")).contains("\"user\": {"));
        var second = runner().build();
        assertEquals(TaskOutcome.UP_TO_DATE, second.task(":handlebarsI18njs").getOutcome());
    }

    @Test
    void mergesScripts() throws IOException {
        setup("format = 'script'; merge = true");
        runner().build();
        var js = Files.readString(out("messages.js"));
        assertTrue(js.startsWith("(function() {"), js);
        assertTrue(js.contains("addResourceBundle(\"en\"") && js.contains("addResourceBundle(\"es\""), js);
    }

    @Test
    void generatesFlatJson() throws IOException {
        setup("nested = false");
        runner().build();
        assertTrue(Files.readString(out("messages.json")).contains("\"user.name\": \"Name\""));
    }
}
