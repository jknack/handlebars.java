/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.Handlebars.Utils.mapOf;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.handlebarsjava.helper.I18nHelpers;
import dev.handlebarsjava.helper.LogHelpers;
import dev.handlebarsjava.helper.StringHelpers;
import dev.handlebarsjava.test.HandlebarsAssertions;
import dev.handlebarsjava.test.HandlebarsTest;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

public class StringHelpersTest {

    private static HandlebarsAssertions.TemplateAssert template(String source, Object input, Class<?>... helpers) {
        var assertion = expectTemplate(source).withInput(input);
        for (var helper : helpers) {
            assertion.withHelpers(helper);
        }
        return assertion;
    }

    @HandlebarsTest
    void capitalizeFirst() {
        template(
                        "{{capitalizeFirst v}}|{{capitalizeFirst e}}|{{capitalizeFirst n}}",
                        mapOf("v", "handlebars.java", "e", "", "n", null),
                        StringHelpers.class)
                .rendersTo("Handlebars.java||");
    }

    @HandlebarsTest
    void capitalize() {
        template("{{capitalize v}}|{{capitalize v fully=true}}", mapOf("v", "my fIRST  post"), StringHelpers.class)
                .rendersTo("My FIRST  Post|My First  Post");
    }

    @HandlebarsTest
    void padding() {
        var input = mapOf("v", "Handlebars.java");
        template("[{{center v size=19}}]", input, StringHelpers.class).rendersTo("[  Handlebars.java  ]");
        template("[{{center v 18 pad=\"*\"}}]", input, StringHelpers.class).rendersTo("[*Handlebars.java**]");
        template("[{{ljust v 17}}]|[{{ljust v size=17 pad=\"ab\"}}]", input, StringHelpers.class)
                .rendersTo("[Handlebars.java  ]|[Handlebars.javaab]");
        template("[{{rjust v 17}}]|[{{rjust v 17 pad=\".\"}}]", input, StringHelpers.class)
                .rendersTo("[  Handlebars.java]|[..Handlebars.java]");
        template("[{{rjust v 3}}]", input, StringHelpers.class).rendersTo("[Handlebars.java]");
    }

    @HandlebarsTest
    void cutAndReplace() {
        template("{{cut v}}|{{cut v \"i\"}}|{{cut missing}}", mapOf("v", "String with spaces"), StringHelpers.class)
                .rendersTo("Stringwithspaces|Strng wth spaces|");
        template("{{replace v \"...\" \"rocks\"}}", mapOf("v", "Handlebars ..."), StringHelpers.class)
                .rendersTo("Handlebars rocks");
    }

    @HandlebarsTest
    void defaultIfEmpty() {
        template(
                        "{{defaultIfEmpty a \"nothing\"}}|{{defaultIfEmpty b \"nothing\"}}|{{defaultIfEmpty c \"nothing\"}}|{{defaultIfEmpty d}}",
                        mapOf("a", "", "b", "x", "c", null),
                        StringHelpers.class)
                .rendersTo("nothing|x|nothing|");
    }

    @HandlebarsTest
    void join() {
        var input = mapOf(
                "list",
                List.of("a", "b", "c"),
                "ints",
                new int[] {1, 2, 3},
                "empty",
                List.of(),
                "nulls",
                java.util.Arrays.asList("a", null, "c"));
        template("{{join list \" // \"}}", input, StringHelpers.class).rendersTo("a // b // c");
        template("{{join list \", \" prefix=\"[\" suffix=\"]\"}}", input, StringHelpers.class)
                .rendersTo("[a, b, c]");
        template("{{join ints \"-\"}}", input, StringHelpers.class).rendersTo("1-2-3");
        template("{{join \"a\" \"b\" \"c\" \"/\"}}", input, StringHelpers.class).rendersTo("a/b/c");
        template("{{join empty \",\"}}|{{join missing \",\"}}|{{join nulls \",\"}}", input, StringHelpers.class)
                .rendersTo("||a,,c");
    }

    @HandlebarsTest
    void substringLowerUpper() {
        var input = mapOf("v", "Handlebars.java");
        template("{{substring v 11}}|{{substring v 0 10}}", input, StringHelpers.class)
                .rendersTo("java|Handlebars");
        template("{{lower v}}|{{upper v}}|{{lower missing}}", input, StringHelpers.class)
                .rendersTo("handlebars.java|HANDLEBARS.JAVA|");
    }

    @HandlebarsTest
    void slugify() {
        template("{{slugify v}}", mapOf("v", "  Joel is a slug "), StringHelpers.class)
                .rendersTo("joel-is-a-slug");
        template("{{slugify v}}", mapOf("v", "Top 10 - my_best  tips!"), StringHelpers.class)
                .rendersTo("top-10-my_best-tips");
        template("{{slugify v}}", mapOf("v", "Top 10 tips"), StringHelpers.class)
                .rendersTo("top-10-tips");
        template("{{slugify v}}", mapOf("v", "snake_case v2"), StringHelpers.class)
                .rendersTo("snake_case-v2");
    }

    @HandlebarsTest
    void stringFormatAndStripTags() {
        template("{{stringFormat \"Hello %s, %d\" name 7}}", mapOf("name", "handlebars.java"), StringHelpers.class)
                .rendersTo("Hello handlebars.java, 7");
        template("{{{stripTags v}}}", mapOf("v", "<p>Hello <b>world</b></p>"), StringHelpers.class)
                .rendersTo("Hello world");
    }

    @HandlebarsTest
    void abbreviateAndWordWrap() {
        template("{{abbreviate v 13}}|{{abbreviate v 40}}", mapOf("v", "Handlebars rocks"), StringHelpers.class)
                .rendersTo("Handlebars...|Handlebars rocks");
        template("{{wordWrap v 5}}", mapOf("v", "Joel is a slug"), StringHelpers.class)
                .rendersTo("Joel\nis a\nslug");
        template("{{wordWrap v 3}}", mapOf("v", "unbreakable word"), StringHelpers.class)
                .rendersTo("unbreakable\nword");
    }

    @HandlebarsTest
    void yesno() {
        template(
                        "{{yesno t}}|{{yesno f}}|{{yesno n}}|{{yesno t yes=\"si\"}}|{{yesno n maybe=\"?\"}}",
                        mapOf("t", true, "f", false, "n", null),
                        StringHelpers.class)
                .rendersTo("yes|no|maybe|si|?");
    }

    @HandlebarsTest
    void dateFormat() {
        var input = mapOf("date", LocalDate.of(2012, 6, 19));
        template(
                        "{{dateFormat date \"yyyy/MM/dd\"}}|{{dateFormat date format=\"dd.MM.yyyy\"}}",
                        input,
                        StringHelpers.class)
                .rendersTo("2012/06/19|19.06.2012");
        template(
                        "{{dateFormat date \"short\" \"en_US\"}}|{{dateFormat date \"medium\" \"en_US\"}}",
                        input,
                        StringHelpers.class)
                .rendersTo("6/19/12|Jun 19, 2012");
        template("{{dateFormat date \"full\" locale=\"en-US\"}}", input, StringHelpers.class)
                .rendersTo("Tuesday, June 19, 2012");
        template("{{dateFormat date \"long\" \"de\"}}", input, StringHelpers.class)
                .rendersTo("19. Juni 2012");
    }

    @HandlebarsTest
    void dateFormatTypesAndZones() {
        var instant = ZonedDateTime.of(2012, 6, 19, 22, 30, 0, 0, ZoneOffset.UTC);
        var calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        calendar.setTime(Date.from(instant.toInstant()));
        var input = mapOf(
                "date",
                Date.from(instant.toInstant()),
                "calendar",
                calendar,
                "zdt",
                instant,
                "local",
                LocalDateTime.of(2012, 6, 19, 22, 30));
        template("{{dateFormat date \"yyyy-MM-dd HH:mm\" tz=\"UTC\"}}", input, StringHelpers.class)
                .rendersTo("2012-06-19 22:30");
        template("{{dateFormat calendar \"yyyy-MM-dd HH:mm\" tz=\"GMT+2\"}}", input, StringHelpers.class)
                .rendersTo("2012-06-20 00:30");
        template("{{dateFormat zdt \"HH:mm\"}}", input, StringHelpers.class).rendersTo("22:30");
        template("{{dateFormat local \"short\" \"en_US\" time=\"short\"}}", input, StringHelpers.class)
                .rendersTo("6/19/12, 10:30\u202fPM");
        template("{{dateFormat missing \"short\"}}", input, StringHelpers.class).rendersTo("");
    }

    @HandlebarsTest
    void dateFormatVariants() {
        var instant = Instant.parse("2024-03-05T10:15:30Z");
        var model = new HashMap<String, Object>();
        model.put("i", instant);
        model.put("d", Date.from(instant));
        var calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        calendar.setTime(Date.from(instant));
        model.put("c", calendar);
        model.put("z", ZonedDateTime.ofInstant(instant, ZoneOffset.UTC));
        model.put("ld", LocalDate.of(2024, 3, 5));
        model.put("zone", ZoneId.of("UTC"));
        model.put("tz", TimeZone.getTimeZone("UTC"));
        model.put("bad", 12);

        template("{{dateFormat i 'yyyy-MM-dd' tz='UTC'}}", model, StringHelpers.class)
                .rendersTo("2024-03-05");
        template("{{dateFormat d 'yyyy' tz=zone}}", model, StringHelpers.class).rendersTo("2024");
        template("{{dateFormat c 'yyyy' tz=tz}}", model, StringHelpers.class).rendersTo("2024");
        template("{{dateFormat z 'yyyy-MM-dd HH'}}", model, StringHelpers.class).rendersTo("2024-03-05 10");
        template("{{dateFormat ld 'yyyy'}}", model, StringHelpers.class).rendersTo("2024");
        template("{{dateFormat i 'short' 'en'}}", model, StringHelpers.class).rendersToAnyOf("3/5/24");
        template("{{dateFormat i 'full' 'en' time='short' tz='UTC'}}", model, StringHelpers.class)
                .rendersTo("Tuesday, March 5, 2024, 10:15\u202fAM");
        template("{{dateFormat i 'long' time='bogus' tz='UTC'}}", model, StringHelpers.class)
                .rendersTo("March 5, 2024");
        template("{{dateFormat i tz='UTC'}}", model, StringHelpers.class).rendersTo("Mar 5, 2024");
        template("{{dateFormat i '' tz='UTC'}}", model, StringHelpers.class).rendersTo("Mar 5, 2024");
        template("[{{dateFormat nothing}}]", model, StringHelpers.class).rendersTo("[]");
        template("{{dateFormat value=i format='yyyy' tz='UTC'}}", model, StringHelpers.class)
                .rendersTo("2024");
        assertThatThrownBy(() -> template("{{dateFormat bad}}", model, StringHelpers.class)
                        .rendersTo(""))
                .hasMessageContaining("TemporalAccessor");
        template("{{now 'yyyy' tz='UTC'}}", model, StringHelpers.class)
                .rendersToAnyOf(String.valueOf(java.time.Year.now().getValue()));
        template("{{now format='yyyy' locale='en'}}", model, StringHelpers.class)
                .rendersToAnyOf(String.valueOf(java.time.Year.now().getValue()));
    }

    @HandlebarsTest
    void numberFormatVariants() {
        var model = new HashMap<String, Object>();
        model.put("n", 1234.567);
        model.put("s", "x");
        template("{{numberFormat n locale='en'}}", model, StringHelpers.class).rendersTo("1,234.567");
        template("{{numberFormat n 'integer' 'en'}}", model, StringHelpers.class)
                .rendersTo("1,235");
        template("{{numberFormat n 'percent' 'en'}}", model, StringHelpers.class)
                .rendersTo("123,457%");
        template("{{numberFormat n 'currency' 'en_US'}}", model, StringHelpers.class)
                .rendersTo("$1,234.57");
        template("{{numberFormat n '#.#' 'en'}}", model, StringHelpers.class).rendersTo("1234.6");
        template("{{numberFormat n ' ' 'en'}}", model, StringHelpers.class).rendersTo("1,234.567");
        template(
                        "{{numberFormat n 'default' 'en' groupingUsed=false maximumFractionDigits=1"
                                + " maximumIntegerDigits=3 minimumFractionDigits=1 minimumIntegerDigits=1"
                                + " parseIntegerOnly=true roundingMode='down'}}",
                        model,
                        StringHelpers.class)
                .rendersTo("234.5");
        template("[{{numberFormat nothing}}]", model, StringHelpers.class).rendersTo("[]");
        template("{{numberFormat value=n locale='en'}}", model, StringHelpers.class)
                .rendersTo("1,234.567");
        assertThatThrownBy(() -> template("{{numberFormat s}}", model, StringHelpers.class)
                        .rendersTo(""))
                .hasMessageContaining("expected 'number'");
    }

    @HandlebarsTest
    void i18nBranches() {
        MessageSource messages = (key, locale) -> key.equals("hi") ? "Hi {0}" : null;
        template("{{i18n 'hi' 'Ana'}}", Map.of(), I18nHelpers.class)
                .withMessages(messages)
                .rendersTo("Hi Ana");
        template("{{i18n 'hi'}}", Map.of(), I18nHelpers.class)
                .withMessages(messages)
                .rendersTo("Hi {0}");
        template("{{i18n 'nope' default='dflt'}}", Map.of(), I18nHelpers.class)
                .withMessages(messages)
                .rendersTo("dflt");
        template("{{i18n 'nope'}}", Map.of(), I18nHelpers.class)
                .withMessages(messages)
                .rendersTo("???nope???");
        template("{{i18n 'nope'}}", Map.of(), I18nHelpers.class).rendersTo("???nope???");
        template("{{i18n 'nope' default='d'}}", Map.of(), I18nHelpers.class).rendersTo("d");
        assertThatThrownBy(() -> template("{{i18n}}", Map.of(), I18nHelpers.class)
                        .withMessages(messages)
                        .rendersTo(""))
                .hasMessageContaining("expected 'key'");
        assertThatThrownBy(() -> template("{{i18n ''}}", Map.of(), I18nHelpers.class)
                        .withMessages(messages)
                        .rendersTo(""))
                .hasMessageContaining("expected 'key'");
        assertThatThrownBy(() -> template("{{i18n 3}}", Map.of(), I18nHelpers.class)
                        .withMessages(messages)
                        .rendersTo(""))
                .hasMessageContaining("expected 'key'");
    }

    @HandlebarsTest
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

    @HandlebarsTest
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
        assertThatThrownBy(() -> template("{{log 'a' level='bogus'}}", Map.of(), LogHelpers.class)
                        .rendersTo(""))
                .hasMessageContaining("expected 'level'");
        template("{{log 'a' 1 level='DEBUG' logger='t'}}", Map.of(), LogHelpers.class)
                .rendersTo("");
    }

    @HandlebarsTest
    void now() {
        var year = String.valueOf(java.time.Year.now().getValue());
        template("{{now \"yyyy\"}}|{{now format=\"yyyy\"}}", Map.of(), StringHelpers.class)
                .rendersTo(year + "|" + year);
    }

    @HandlebarsTest
    void numberFormat() {
        var input = mapOf("n", 1234.5, "p", 0.25, "i", 1234567, "nothing", null);
        template(
                        "{{numberFormat n \"default\" \"en_US\"}}|{{numberFormat n locale=\"de\"}}",
                        input,
                        StringHelpers.class)
                .rendersTo("1,234.5|1.234,5");
        template(
                        "{{numberFormat n \"currency\" \"en_US\"}}|{{numberFormat p \"percent\" \"en_US\"}}",
                        input,
                        StringHelpers.class)
                .rendersTo("$1,234.50|25%");
        template(
                        "{{numberFormat n \"integer\" \"en_US\"}}|{{numberFormat n \"#,##0.00\" \"en_US\"}}",
                        input,
                        StringHelpers.class)
                .rendersTo("1,234|1,234.50");
        template("{{numberFormat i \"integer\" \"en_US\" groupingUsed=false}}", input, StringHelpers.class)
                .rendersTo("1234567");
        template(
                        "{{numberFormat n locale=\"en_US\" maximumFractionDigits=0 roundingMode=\"half_up\"}}|{{numberFormat 3.14159 locale=\"en_US\" maximumFractionDigits=2 minimumFractionDigits=2}}",
                        input,
                        StringHelpers.class)
                .rendersTo("1,235|3.14");
        template("{{numberFormat nothing}}", input, StringHelpers.class).rendersTo("");
    }

    @HandlebarsTest
    void trimAndTests() {
        var input = mapOf("v", "  Handlebars.java  ");
        template("[{{trim v}}]|[{{trim missing}}]", input, StringHelpers.class).rendersTo("[Handlebars.java]|[]");
        template(
                        "{{startsWith v \"  Hand\"}}|{{startsWith v \"Hand\"}}|{{endsWith v \"java  \"}}|{{endsWith v \"x\"}}",
                        input,
                        StringHelpers.class)
                .rendersTo("true|false|true|false");
    }

    @HandlebarsTest
    void repeat() {
        template(
                        "{{repeat \"ab\" 3}}|{{repeat \"ab\" 3 separator=\"-\"}}|{{repeat \"ab\" 0}}|{{repeat missing 2}}",
                        Map.of(),
                        StringHelpers.class)
                .rendersTo("ababab|ab-ab-ab||");
    }

    @HandlebarsTest
    void split() {
        var input = mapOf("csv", "a,b,,c,,", "path", "x::y::z", "empty", "");
        template("{{#each (split csv)}}[{{this}}]{{/each}}", input, StringHelpers.class)
                .rendersTo("[a][b][][c]");
        template("{{#each (split path \"::\")}}[{{this}}]{{/each}}", input, StringHelpers.class)
                .rendersTo("[x][y][z]");
        template("{{#each (split empty)}}x{{/each}}|{{#each (split missing)}}x{{/each}}", input, StringHelpers.class)
                .rendersTo("|");
        template("{{#each (split \"a.b\" \".\")}}[{{this}}]{{/each}}", input, StringHelpers.class)
                .rendersTo("[a][b]");
    }

    @HandlebarsTest
    void truncate() {
        var input = mapOf("v", "Handlebars is a rocking template engine");
        template("{{truncate v 20}}", input, StringHelpers.class).rendersTo("Handlebars is a...");
        template("{{truncate v 20 ellipsis=\"…\"}}", input, StringHelpers.class).rendersTo("Handlebars is a…");
        template("{{truncate v 100}}|{{truncate v 8}}", input, StringHelpers.class)
                .rendersTo("Handlebars is a rocking template engine|Handl...");
        template("{{truncate v 12 ellipsis=\"\"}}", input, StringHelpers.class).rendersTo("Handlebars");
        template("{{truncate missing 5}}", input, StringHelpers.class).rendersTo("");
    }

    @HandlebarsTest
    void urlEncode() {
        template("{{urlEncode v}}|{{urlEncode missing}}", mapOf("v", "a b&c=d/é"), StringHelpers.class)
                .rendersTo("a+b%26c%3Dd%2F%C3%A9|");
    }

    @HandlebarsTest
    void escapeJs() {
        template("{{escapeJs v}}", mapOf("v", "it's \"x\" \\ </script>\n&`${a}`"), StringHelpers.class)
                .rendersTo("it\\u0027s \\u0022x\\u0022 \\\\ \\u003c\\/script\\u003e\\n\\u0026\\u0060\\u0024{a}\\u0060");
        template(
                        "{{escapeJs v}}|{{escapeJs missing}}|{{escapeJs plain}}",
                        mapOf("v", "a\u2028b\u0001", "plain", "héllo"),
                        StringHelpers.class)
                .rendersTo("a\\u2028b\\u0001||héllo");
    }

    @HandlebarsTest
    void escapeCsv() {
        template(
                        "{{escapeCsv a}}|{{escapeCsv b}}|{{escapeCsv c}}|{{escapeCsv d}}|{{escapeCsv missing}}",
                        mapOf("a", "plain", "b", "x,y", "c", "say \"hi\"", "d", "l1\nl2"),
                        StringHelpers.class)
                .rendersTo("plain|\"x,y\"|\"say \"\"hi\"\"\"|\"l1\nl2\"|");
    }

    @org.junit.jupiter.api.Test
    void escapingStrategies() {
        org.assertj.core.api.Assertions.assertThat(StandardEscapingStrategy.CSV.escape(""))
                .hasToString("");
        org.assertj.core.api.Assertions.assertThat(StandardEscapingStrategy.CSV.escape(null))
                .isNull();
        org.assertj.core.api.Assertions.assertThat(StandardEscapingStrategy.JS.escape(new StringBuilder("a'b")))
                .hasToString("a\\u0027b");
        org.assertj.core.api.Assertions.assertThat(StandardEscapingStrategy.JS.escape("safe"))
                .hasToString("safe");
    }
}
