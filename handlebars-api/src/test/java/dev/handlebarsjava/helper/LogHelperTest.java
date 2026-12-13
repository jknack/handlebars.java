/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.helper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import org.junit.jupiter.api.Test;

/** slf4j-simple (a real SLF4J binding writing to System.err) is on the test class path. */
public class LogHelperTest {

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

    @Test
    void fallsBackToSystemOutWithoutSlf4j() {
        var sink = LogHelper.resolve(ClassLoader.getPlatformClassLoader());
        var out = capture(false, () -> sink.log("app", "warn", "hello"));
        assertThat(out).isEqualTo("[WARN] hello\n");
    }

    @Test
    void resolvesSlf4jFromTheClassPath() {
        var sink = LogHelper.resolve(getClass().getClassLoader());
        var out = capture(true, () -> sink.log("app", "error", "boom"));
        assertThat(out).contains("ERROR app - boom\n");
    }

    @Test
    void resolvesSlf4jFromTheClassPathReportWrongLevel() {
        var sink = LogHelper.resolve(getClass().getClassLoader());
        assertThatThrownBy(() -> capture(true, () -> sink.log("app", "foo", "boom")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("found 'foo', expected 'level' to be one of trace, debug, info, warn or error");
    }
}
