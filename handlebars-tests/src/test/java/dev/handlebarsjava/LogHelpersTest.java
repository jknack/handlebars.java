/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.Handlebars.Utils.mapOf;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.assertj.core.api.Assertions.assertThat;

import dev.handlebarsjava.helper.LogHelpers;
import dev.handlebarsjava.test.HandlebarsTest;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import org.junit.jupiter.api.Test;

/** slf4j-simple (a real SLF4J binding writing to System.err) is on the test class path. */
public class LogHelpersTest {

    private static String capture(boolean err, Runnable action) {
        var original = err ? System.err : System.out;
        var buffer = new ByteArrayOutputStream();
        var stream = new PrintStream(buffer, true);
        if (err) System.setErr(stream);
        else System.setOut(stream);
        try {
            action.run();
        } finally {
            if (err) System.setErr(original);
            else System.setOut(original);
        }
        return buffer.toString().replace("\r\n", "\n");
    }

    private static void render(String template, Object input, String expected) {
        expectTemplate(template).withHelpers(LogHelpers.class).withInput(input).rendersTo(expected);
    }

    @HandlebarsTest
    void logsThroughSlf4j() {
        var out = capture(true, () -> render("a{{log 'this is' v 'a simple log output'}}b", mapOf("v", 42), "ab"));
        assertThat(out).contains("INFO handlebars - this is 42 a simple log output\n");
    }

    @HandlebarsTest
    void logLevelAndLogger() {
        var out = capture(true, () -> render("{{log 'careful' level='warn' logger='app'}}", mapOf(), ""));
        assertThat(out).contains("WARN app - careful\n");
    }

    @HandlebarsTest
    void rejectsUnknownLevel() {
        var out = capture(true, () -> {
            try {
                render("{{log 'x' level='loud'}}", mapOf(), "");
            } catch (RuntimeException | AssertionError e) {
                System.err.println("failed");
            }
        });
        assertThat(out).contains("failed");
    }

    @Test
    void fallsBackToSystemOutWithoutSlf4j() {
        var sink = LogHelpers.resolve(ClassLoader.getPlatformClassLoader());
        var out = capture(false, () -> sink.log("warn", "app", "hello"));
        assertThat(out).isEqualTo("[WARN] hello\n");
    }

    @Test
    void resolvesSlf4jFromTheClassPath() {
        var sink = LogHelpers.resolve(getClass().getClassLoader());
        var out = capture(true, () -> sink.log("error", "app", "boom"));
        assertThat(out).contains("ERROR app - boom\n");
    }
}
