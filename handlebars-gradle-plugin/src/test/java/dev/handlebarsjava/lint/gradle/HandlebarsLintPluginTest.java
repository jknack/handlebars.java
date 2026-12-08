package dev.handlebarsjava.lint.gradle;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.gradle.testkit.runner.GradleRunner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HandlebarsLintPluginTest {
    @TempDir
    Path project;

    private void setup(String config, String template) throws IOException {
        Files.writeString(project.resolve("settings.gradle"), "rootProject.name = 'demo'");
        Files.writeString(
                project.resolve("build.gradle"),
                "plugins { id 'java'; id 'dev.handlebarsjava.lint' }\nhandlebarsLint { " + config + " }\n");
        var dir = Files.createDirectories(project.resolve("src/main/resources/templates"));
        Files.writeString(dir.resolve("a.hbs"), template);
    }

    private GradleRunner runner() {
        return GradleRunner.create()
                .withProjectDir(project.toFile())
                .withPluginClasspath()
                .withArguments("handlebarsLint");
    }

    @Test
    void reportsFindingsAndFailsOnErrors() throws IOException {
        setup("knownHelpers = ['shout']", "{{whisper name}}{{#each xs as |x|}}y{{/each}}");
        var result = runner().buildAndFail();
        assertTrue(result.getOutput().contains("a.hbs:1:3: error [unknown-helper]"), result.getOutput());
        assertTrue(result.getOutput().contains("[unused-block-param]"), result.getOutput());
    }

    @Test
    void warningsDoNotFailByDefault() throws IOException {
        setup("", "{{#each xs as |x|}}y{{/each}}");
        var result = runner().build();
        assertTrue(result.getOutput().contains("0 error(s), 1 warning(s)"), result.getOutput());
    }

    @Test
    void failOnWarningFails() throws IOException {
        setup("failOnWarning = true", "{{#each xs as |x|}}y{{/each}}");
        runner().buildAndFail();
    }

    @Test
    void runsBeforeProcessResourcesAndIsUpToDateWhenUnchanged() throws IOException {
        setup("", "{{name}}");
        var first = runner().withArguments("processResources").build();
        assertTrue(first.getOutput().contains("Handlebars lint: 0 error(s)"), first.getOutput());
        var second = runner().withArguments("processResources").build();
        assertTrue(second.getOutput().contains(":handlebarsLint UP-TO-DATE"), second.getOutput());
    }
}
