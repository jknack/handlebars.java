/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.handlebarsjava.helper.I18nHelpers;
import dev.handlebarsjava.helper.LogHelpers;
import dev.handlebarsjava.helper.StringHelpers;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import org.junit.jupiter.api.Test;

class StringHelpersIntegrationTest {
    private static String render(String template, Object model, MessageSource messages) {
        var builder = RuntimeHandlebars.builder()
                .withHelper(StringHelpers.class)
                .withHelper(I18nHelpers.class)
                .withHelper(LogHelpers.class);
        if (messages != null) builder.withMessages(messages);
        var handlebars = builder.build();
        return handlebars.render(handlebars.getInlineTemplate(template), model);
    }

    private static String render(String template, Object model) {
        return render(template, model, null);
    }

    @Test
    void dateFormatVariants() {
        var instant = Instant.parse("2024-03-05T10:15:30Z");
        var model = new HashMap<String, Object>();
        model.put("i", instant);
        model.put("d", Date.from(instant));
        var cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        cal.setTime(Date.from(instant));
        model.put("c", cal);
        model.put("z", ZonedDateTime.ofInstant(instant, ZoneOffset.UTC));
        model.put("ld", LocalDate.of(2024, 3, 5));
        model.put("zone", ZoneId.of("UTC"));
        model.put("tz", TimeZone.getTimeZone("UTC"));
        model.put("bad", 12);

        assertThat(render("{{dateFormat i 'yyyy-MM-dd' tz='UTC'}}", model)).isEqualTo("2024-03-05");
        assertThat(render("{{dateFormat d 'yyyy' tz=zone}}", model)).isEqualTo("2024");
        assertThat(render("{{dateFormat c 'yyyy' tz=tz}}", model)).isEqualTo("2024");
        assertThat(render("{{dateFormat z 'yyyy-MM-dd HH'}}", model)).isEqualTo("2024-03-05 10");
        assertThat(render("{{dateFormat ld 'yyyy'}}", model)).isEqualTo("2024");
        assertThat(render("{{dateFormat i 'short' 'en'}}", model)).isNotEmpty();
        assertThat(render("{{dateFormat i 'full' 'en' time='short' tz='UTC'}}", model))
                .contains("2024");
        assertThat(render("{{dateFormat i 'long' time='bogus' tz='UTC'}}", model))
                .contains("2024");
        assertThat(render("{{dateFormat i tz='UTC'}}", model)).contains("2024");
        assertThat(render("{{dateFormat i '' tz='UTC'}}", model)).contains("2024");
        assertThat(render("[{{dateFormat nothing}}]", model)).isEqualTo("[]");
        assertThat(render("{{dateFormat value=i format='yyyy' tz='UTC'}}", model))
                .isEqualTo("2024");
        assertThatThrownBy(() -> render("{{dateFormat bad}}", model)).hasMessageContaining("TemporalAccessor");
        assertThat(render("{{now 'yyyy' tz='UTC'}}", model)).hasSize(4);
        assertThat(render("{{now format='yyyy' locale='en'}}", model)).hasSize(4);
    }

    @Test
    void numberFormatVariants() {
        var model = new HashMap<String, Object>();
        model.put("n", 1234.567);
        model.put("s", "x");
        assertThat(render("{{numberFormat n locale='en'}}", model)).isEqualTo("1,234.567");
        assertThat(render("{{numberFormat n 'integer' 'en'}}", model)).isEqualTo("1,235");
        assertThat(render("{{numberFormat n 'percent' 'en'}}", model)).isEqualTo("123,457%");
        assertThat(render("{{numberFormat n 'currency' 'en_US'}}", model)).startsWith("$");
        assertThat(render("{{numberFormat n '#.#' 'en'}}", model)).isEqualTo("1234.6");
        assertThat(render("{{numberFormat n ' ' 'en'}}", model)).isEqualTo("1,234.567");
        assertThat(render(
                        "{{numberFormat n 'default' 'en' groupingUsed=false maximumFractionDigits=1"
                                + " maximumIntegerDigits=3 minimumFractionDigits=1 minimumIntegerDigits=1"
                                + " parseIntegerOnly=true roundingMode='down'}}",
                        model))
                .isEqualTo("234.5");
        assertThat(render("[{{numberFormat nothing}}]", model)).isEqualTo("[]");
        assertThat(render("{{numberFormat value=n locale='en'}}", model)).isEqualTo("1,234.567");
        assertThatThrownBy(() -> render("{{numberFormat s}}", model)).hasMessageContaining("expected 'number'");
    }

    @Test
    void i18nBranches() {
        MessageSource messages = (key, locale) -> key.equals("hi") ? "Hi {0}" : null;
        assertThat(render("{{i18n 'hi' 'Ana'}}", Map.of(), messages)).isEqualTo("Hi Ana");
        assertThat(render("{{i18n 'hi'}}", Map.of(), messages)).isEqualTo("Hi {0}");
        assertThat(render("{{i18n 'nope' default='dflt'}}", Map.of(), messages)).isEqualTo("dflt");
        assertThat(render("{{i18n 'nope'}}", Map.of(), messages)).isEqualTo("???nope???");
        assertThat(render("{{i18n 'nope'}}", Map.of(), null)).isEqualTo("???nope???");
        assertThat(render("{{i18n 'nope' default='d'}}", Map.of(), null)).isEqualTo("d");
        assertThatThrownBy(() -> render("{{i18n}}", Map.of(), messages)).hasMessageContaining("expected 'key'");
        assertThatThrownBy(() -> render("{{i18n ''}}", Map.of(), messages)).hasMessageContaining("expected 'key'");
        assertThatThrownBy(() -> render("{{i18n 3}}", Map.of(), messages)).hasMessageContaining("expected 'key'");
    }

    @Test
    void messageSourceBundle() {
        var source = MessageSource.bundle("i18n/messages");
        assertThat(source.message("hello", Locale.ROOT)).isNotNull();
        assertThat(source.message("no.such.key", Locale.ROOT)).isNull();
        assertThat(MessageSource.bundle("no/such/bundle").message("x", Locale.ROOT))
                .isNull();
        var previous = Thread.currentThread().getContextClassLoader();
        try {
            Thread.currentThread().setContextClassLoader(null);
            assertThat(MessageSource.bundle("i18n/messages").message("hello", Locale.ROOT))
                    .isNotNull();
        } finally {
            Thread.currentThread().setContextClassLoader(previous);
        }
    }

    @Test
    void logSinkFallbackAndLevels() {
        var original = System.out;
        var captured = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(captured, true));
            LogHelpers.Sink sink = LogHelpers.resolve(new ClassLoader(null) {});
            sink.log("warn", "x", "hello");
        } finally {
            System.setOut(original);
        }
        assertThat(captured.toString()).contains("[WARN] hello");
        assertThat(LogHelpers.resolve(getClass().getClassLoader())).isNotNull();
        assertThatThrownBy(() -> render("{{log 'a' level='bogus'}}", Map.of()))
                .hasMessageContaining("expected 'level'");
        assertThat(render("{{log 'a' 1 level='DEBUG' logger='t'}}", Map.of())).isEmpty();
    }
}
