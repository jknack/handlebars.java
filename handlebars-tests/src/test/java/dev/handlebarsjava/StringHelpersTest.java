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

import dev.handlebarsjava.helper.StringHelpers;
import dev.handlebarsjava.helper.i18n.I18nHelpers;
import dev.handlebarsjava.test.HandlebarsTest;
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

    @HandlebarsTest
    void capitalizeFirst() {
        expectTemplate("{{capitalizeFirst v}}|{{capitalizeFirst e}}|{{capitalizeFirst n}}")
                .withInput(mapOf("v", "handlebars.java", "e", "", "n", null))
                .withHelpers(StringHelpers.class)
                .rendersTo("Handlebars.java||");
    }

    @HandlebarsTest
    void capitalize() {
        expectTemplate("{{capitalize v}}|{{capitalize v fully=true}}")
                .withInput(mapOf("v", "my fIRST  post"))
                .withHelpers(StringHelpers.class)
                .rendersTo("My FIRST  Post|My First  Post");
    }

    @HandlebarsTest
    void paddingPreservesSupplementaryCharacters() {
        var circle = "\uD83D\uDFE2";
        expectTemplate("[{{ljust v 2 pad=pad}}]|[{{rjust v 2 pad=pad}}]|[{{center v 3 pad=pad}}]")
                .withInput(mapOf("v", "X", "pad", circle))
                .withHelpers(StringHelpers.class)
                .rendersTo("[X" + circle + "]|[" + circle + "X]|[" + circle + "X" + circle + "]");
    }

    @HandlebarsTest
    void padding() {
        var input = mapOf("v", "Handlebars.java");
        expectTemplate("[{{center v size=19}}]")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("[  Handlebars.java  ]");
        expectTemplate("[{{center v 18 pad=\"*\"}}]")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("[*Handlebars.java**]");
        expectTemplate("[{{ljust v 17}}]|[{{ljust v size=17 pad=\"ab\"}}]")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("[Handlebars.java  ]|[Handlebars.javaab]");
        expectTemplate("[{{rjust v 17}}]|[{{rjust v 17 pad=\".\"}}]")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("[  Handlebars.java]|[..Handlebars.java]");
        expectTemplate("[{{rjust v 3}}]")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("[Handlebars.java]");
    }

    @HandlebarsTest
    void cutAndReplace() {
        expectTemplate("{{cut v}}|{{cut v \"i\"}}|{{cut missing}}")
                .withInput(mapOf("v", "String with spaces"))
                .withHelpers(StringHelpers.class)
                .rendersTo("Stringwithspaces|Strng wth spaces|");
        expectTemplate("{{replace v \"...\" \"rocks\"}}")
                .withInput(mapOf("v", "Handlebars ..."))
                .withHelpers(StringHelpers.class)
                .rendersTo("Handlebars rocks");
    }

    @HandlebarsTest
    void defaultIfEmpty() {
        expectTemplate(
                        "{{defaultIfEmpty a \"nothing\"}}|{{defaultIfEmpty b \"nothing\"}}|{{defaultIfEmpty c \"nothing\"}}|{{defaultIfEmpty d}}")
                .withInput(mapOf("a", "", "b", "x", "c", null))
                .withHelpers(StringHelpers.class)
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
        expectTemplate("{{join list \" // \"}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("a // b // c");
        expectTemplate("{{join list \", \" prefix=\"[\" suffix=\"]\"}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("[a, b, c]");
        expectTemplate("{{join ints \"-\"}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("1-2-3");
        expectTemplate("{{join \"a\" \"b\" \"c\" \"/\"}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("a/b/c");
        expectTemplate("{{join empty \",\"}}|{{join missing \",\"}}|{{join nulls \",\"}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("||a,,c");
    }

    @HandlebarsTest
    void substringLowerUpper() {
        var input = mapOf("v", "Handlebars.java");
        expectTemplate("{{substring v 11}}|{{substring v 0 10}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("java|Handlebars");
        expectTemplate("{{lower v}}|{{upper v}}|{{lower missing}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("handlebars.java|HANDLEBARS.JAVA|");
    }

    @HandlebarsTest
    void slugify() {
        expectTemplate("{{slugify v}}")
                .withInput(mapOf("v", "  Joel is a slug "))
                .withHelpers(StringHelpers.class)
                .rendersTo("joel-is-a-slug");
        expectTemplate("{{slugify v}}")
                .withInput(mapOf("v", "Top 10 - my_best  tips!"))
                .withHelpers(StringHelpers.class)
                .rendersTo("top-10-my_best-tips");
        expectTemplate("{{slugify v}}")
                .withInput(mapOf("v", "Top 10 tips"))
                .withHelpers(StringHelpers.class)
                .rendersTo("top-10-tips");
        expectTemplate("{{slugify v}}")
                .withInput(mapOf("v", "snake_case v2"))
                .withHelpers(StringHelpers.class)
                .rendersTo("snake_case-v2");
    }

    @HandlebarsTest
    void stringFormatAndStripTags() {
        expectTemplate("{{stringFormat \"Hello %s, %d\" name 7}}")
                .withInput(mapOf("name", "handlebars.java"))
                .withHelpers(StringHelpers.class)
                .rendersTo("Hello handlebars.java, 7");
        expectTemplate("{{{stripTags v}}}")
                .withInput(mapOf("v", "<p>Hello <b>world</b></p>"))
                .withHelpers(StringHelpers.class)
                .rendersTo("Hello world");
    }

    @HandlebarsTest
    void abbreviateAndWordWrap() {
        expectTemplate("{{abbreviate v 13}}|{{abbreviate v 40}}")
                .withInput(mapOf("v", "Handlebars rocks"))
                .withHelpers(StringHelpers.class)
                .rendersTo("Handlebars...|Handlebars rocks");
        expectTemplate("{{wordWrap v 5}}")
                .withInput(mapOf("v", "Joel is a slug"))
                .withHelpers(StringHelpers.class)
                .rendersTo("Joel\nis a\nslug");
        expectTemplate("{{wordWrap v 3}}")
                .withInput(mapOf("v", "unbreakable word"))
                .withHelpers(StringHelpers.class)
                .rendersTo("unbreakable\nword");
    }

    @HandlebarsTest
    void yesno() {
        expectTemplate("{{yesno t}}|{{yesno f}}|{{yesno n}}|{{yesno t yes=\"si\"}}|{{yesno n maybe=\"?\"}}")
                .withInput(mapOf("t", true, "f", false, "n", null))
                .withHelpers(StringHelpers.class)
                .rendersTo("yes|no|maybe|si|?");
    }

    @HandlebarsTest
    void dateFormat() {
        var input = mapOf("date", LocalDate.of(2012, 6, 19));
        expectTemplate("{{dateFormat date format=\"yyyy/MM/dd\"}}|{{dateFormat date format=\"dd.MM.yyyy\"}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("2012/06/19|19.06.2012");
        expectTemplate(
                        "{{dateFormat date format=\"short\" locale=\"en_US\"}}|{{dateFormat date format=\"medium\" locale=\"en_US\"}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("6/19/12|Jun 19, 2012");
        expectTemplate("{{dateFormat date format=\"full\" locale=\"en-US\"}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("Tuesday, June 19, 2012");
        expectTemplate("{{dateFormat date format=\"long\" locale=\"de\"}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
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
        expectTemplate("{{dateFormat date format=\"yyyy-MM-dd HH:mm\" tz=\"UTC\"}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("2012-06-19 22:30");
        expectTemplate("{{dateFormat calendar format=\"yyyy-MM-dd HH:mm\" tz=\"GMT+2\"}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("2012-06-20 00:30");
        expectTemplate("{{dateFormat date format=\"yyyy-MM-dd HH:mm\" tz=\"+02:00\"}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("2012-06-20 00:30");
        expectTemplate("{{dateFormat date format=\"HH:mm\" tz=\"-05:00\"}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("17:30");
        expectTemplate("{{dateFormat zdt format=\"HH:mm\"}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("22:30");
        expectTemplate("{{dateFormat local format=\"short\" locale=\"en_US\" time=\"short\"}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("6/19/12, 10:30\u202fPM");
        expectTemplate("{{dateFormat missing format=\"short\"}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("");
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

        assertThatThrownBy(() -> expectTemplate("{{dateFormat i foo='yyyy-MM-dd'}}")
                        .withInput(model)
                        .withHelpers(StringHelpers.class)
                        .rendersTo("2024-03-05"))
                .hasMessageContaining("Unknown option 'foo'");

        expectTemplate("{{dateFormat i 'yyyy-MM-dd' tz='UTC'}}")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersTo("2024-03-05");
        expectTemplate("{{dateFormat d format='yyyy' tz=zone}}")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersTo("2024");
        expectTemplate("{{dateFormat c format='yyyy' tz=tz}}")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersTo("2024");
        expectTemplate("{{dateFormat z format='yyyy-MM-dd HH'}}")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersTo("2024-03-05 10");
        expectTemplate("{{dateFormat ld format='yyyy'}}")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersTo("2024");
        expectTemplate("{{dateFormat i format='short' locale='en'}}")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersToAnyOf("3/5/24");
        expectTemplate("{{dateFormat i format='full' locale='en' time='short' tz='UTC'}}")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersTo("Tuesday, March 5, 2024, 10:15\u202fAM");
        expectTemplate("{{dateFormat i format='long' time='bogus' tz='UTC'}}")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersTo("March 5, 2024");
        expectTemplate("{{dateFormat i tz='UTC'}}")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersTo("Mar 5, 2024");
        expectTemplate("{{dateFormat i '' tz='UTC'}}")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersTo("Mar 5, 2024");
        expectTemplate("[{{dateFormat nothing}}]")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersTo("[]");
        expectTemplate("{{dateFormat value=i format='yyyy' tz='UTC'}}")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersTo("2024");
        assertThatThrownBy(() -> expectTemplate("{{dateFormat bad}}")
                        .withInput(model)
                        .withHelpers(StringHelpers.class)
                        .rendersTo(""))
                .hasMessageContaining("TemporalAccessor");
        expectTemplate("{{now 'yyyy' tz='UTC'}}")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersToAnyOf(String.valueOf(java.time.Year.now().getValue()));
        expectTemplate("{{now format='yyyy' locale='en'}}")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersToAnyOf(String.valueOf(java.time.Year.now().getValue()));
    }

    @HandlebarsTest
    void numberFormatVariants() {
        var model = new HashMap<String, Object>();
        model.put("n", 1234.567);
        model.put("s", "x");
        expectTemplate("{{numberFormat n locale='en'}}")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersTo("1,234.567");
        expectTemplate("{{numberFormat n 'integer' 'en'}}")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersTo("1,235");
        expectTemplate("{{numberFormat n format='percent' locale='en'}}")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersTo("123,457%");
        expectTemplate("{{numberFormat n format='currency' locale='en_US'}}")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersTo("$1,234.57");
        expectTemplate("{{numberFormat n format='#.#' locale='en'}}")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersTo("1234.6");
        expectTemplate("{{numberFormat n locale='en'}}")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersTo("1,234.567");
        expectTemplate("{{numberFormat n locale='en' groupingUsed=false maximumFractionDigits=1"
                        + " maximumIntegerDigits=3 minimumFractionDigits=1 minimumIntegerDigits=1"
                        + " parseIntegerOnly=true roundingMode='down'}}")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersTo("234.5");
        expectTemplate("[{{numberFormat nothing}}]")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersTo("[]");
        expectTemplate("{{numberFormat value=n locale='en'}}")
                .withInput(model)
                .withHelpers(StringHelpers.class)
                .rendersTo("1,234.567");
        assertThatThrownBy(() -> expectTemplate("{{numberFormat s}}")
                        .withInput(model)
                        .withHelpers(StringHelpers.class)
                        .rendersTo(""))
                .satisfiesAnyOf(
                        e -> assertThat(e)
                                .hasMessageContaining(
                                        "class java.lang.String cannot be cast to class java.lang.Number"),
                        e -> assertThat(e).hasMessageContaining("Cannot cast java.lang.String to java.lang.Number"));
    }

    @HandlebarsTest
    void i18nBranches() {
        MessageSource messages = (key, locale) -> key.equals("hi") ? "Hi {0}" : null;
        expectTemplate("{{i18n 'hi' 'Ana'}}")
                .withInput(Map.of())
                .withHelpers(I18nHelpers.class)
                .withMessages(messages)
                .rendersTo("Hi Ana");
        expectTemplate("{{i18n 'hi'}}")
                .withInput(Map.of())
                .withHelpers(I18nHelpers.class)
                .withMessages(messages)
                .rendersTo("Hi {0}");
        expectTemplate("{{i18n 'nope' default='dflt'}}")
                .withInput(Map.of())
                .withHelpers(I18nHelpers.class)
                .withMessages(messages)
                .rendersTo("dflt");
        expectTemplate("{{i18n 'nope'}}")
                .withInput(Map.of())
                .withHelpers(I18nHelpers.class)
                .withMessages(messages)
                .rendersTo("???nope???");
        expectTemplate("{{i18n 'nope'}}")
                .withInput(Map.of())
                .withHelpers(I18nHelpers.class)
                .rendersTo("???nope???");
        expectTemplate("{{i18n 'nope' default='d'}}")
                .withInput(Map.of())
                .withHelpers(I18nHelpers.class)
                .rendersTo("d");
        assertThatThrownBy(() -> expectTemplate("{{i18n}}")
                        .withInput(Map.of())
                        .withHelpers(I18nHelpers.class)
                        .withMessages(messages)
                        .rendersTo(""))
                .hasMessageContaining("expected 'key'");
        assertThatThrownBy(() -> expectTemplate("{{i18n ''}}")
                        .withInput(Map.of())
                        .withHelpers(I18nHelpers.class)
                        .withMessages(messages)
                        .rendersTo(""))
                .hasMessageContaining("expected 'key'");
        assertThatThrownBy(() -> expectTemplate("{{i18n 3}}")
                        .withInput(Map.of())
                        .withHelpers(I18nHelpers.class)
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
    void now() {
        var year = String.valueOf(java.time.Year.now().getValue());
        expectTemplate("{{now \"yyyy\"}}|{{now format=\"yyyy\"}}")
                .withInput(Map.of())
                .withHelpers(StringHelpers.class)
                .rendersTo(year + "|" + year);
    }

    @HandlebarsTest
    void numberFormat() {
        var input = mapOf("n", 1234.5, "p", 0.25, "i", 1234567, "nothing", null);
        expectTemplate("{{numberFormat n format=\"default\" locale=\"en_US\"}}|{{numberFormat n locale=\"de\"}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("1,234.5|1.234,5");
        expectTemplate(
                        "{{numberFormat n format=\"currency\" locale=\"en_US\"}}|{{numberFormat p format=\"percent\" locale=\"en_US\"}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("$1,234.50|25%");
        expectTemplate(
                        "{{numberFormat n format=\"integer\" locale=\"en_US\"}}|{{numberFormat n format=\"#,##0.00\" locale=\"en_US\"}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("1,234|1,234.50");
        expectTemplate("{{numberFormat i format=\"integer\" locale=\"en_US\" groupingUsed=false}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("1234567");
        expectTemplate(
                        "{{numberFormat n locale=\"en_US\" maximumFractionDigits=0 roundingMode=\"half_up\"}}|{{numberFormat 3.14159 locale=\"en_US\" maximumFractionDigits=2 minimumFractionDigits=2}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("1,235|3.14");
        expectTemplate("{{numberFormat nothing}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("");
    }

    @HandlebarsTest
    void trimAndTests() {
        var input = mapOf("v", "  Handlebars.java  ");
        expectTemplate("[{{trim v}}]|[{{trim missing}}]")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("[Handlebars.java]|[]");
        expectTemplate(
                        "{{startsWith v \"  Hand\"}}|{{startsWith v \"Hand\"}}|{{endsWith v \"java  \"}}|{{endsWith v \"x\"}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("true|false|true|false");
    }

    @HandlebarsTest
    void repeat() {
        expectTemplate(
                        "{{repeat \"ab\" 3}}|{{repeat \"ab\" 3 separator=\"-\"}}|{{repeat \"ab\" 0}}|{{repeat missing 2}}")
                .withInput(Map.of())
                .withHelpers(StringHelpers.class)
                .rendersTo("ababab|ab-ab-ab||");
    }

    @HandlebarsTest
    void split() {
        var input = mapOf("csv", "a,b,,c,,", "path", "x::y::z", "empty", "");
        expectTemplate("{{#each (split csv)}}[{{this}}]{{/each}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("[a][b][][c]");
        expectTemplate("{{#each (split path \"::\")}}[{{this}}]{{/each}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("[x][y][z]");
        expectTemplate("{{#each (split empty)}}x{{/each}}|{{#each (split missing)}}x{{/each}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("|");
        expectTemplate("{{#each (split \"a.b\" \".\")}}[{{this}}]{{/each}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("[a][b]");
    }

    @HandlebarsTest
    void truncate() {
        var input = mapOf("v", "Handlebars is a rocking template engine");
        expectTemplate("{{truncate v 20}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("Handlebars is a...");
        expectTemplate("{{truncate v 20 ellipsis=\"…\"}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("Handlebars is a…");
        expectTemplate("{{truncate v 100}}|{{truncate v 8}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("Handlebars is a rocking template engine|Handl...");
        expectTemplate("{{truncate v 12 ellipsis=\"\"}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("Handlebars");
        expectTemplate("{{truncate missing 5}}")
                .withInput(input)
                .withHelpers(StringHelpers.class)
                .rendersTo("");
    }

    @HandlebarsTest
    void urlEncode() {
        expectTemplate("{{urlEncode v}}|{{urlEncode missing}}")
                .withInput(mapOf("v", "a b&c=d/é"))
                .withHelpers(StringHelpers.class)
                .rendersTo("a+b%26c%3Dd%2F%C3%A9|");
    }

    @HandlebarsTest
    void escapeJs() {
        expectTemplate("{{escapeJs v}}")
                .withInput(mapOf("v", "it's \"x\" \\ </script>\n&`${a}`"))
                .withHelpers(StringHelpers.class)
                .rendersTo("it\\u0027s \\u0022x\\u0022 \\\\ \\u003c\\/script\\u003e\\n\\u0026\\u0060\\u0024{a}\\u0060");
        expectTemplate("{{escapeJs v}}|{{escapeJs missing}}|{{escapeJs plain}}")
                .withInput(mapOf("v", "a\u2028b\u0001", "plain", "héllo"))
                .withHelpers(StringHelpers.class)
                .rendersTo("a\\u2028b\\u0001||héllo");
    }

    @HandlebarsTest
    void escapeCsv() {
        expectTemplate("{{escapeCsv a}}|{{escapeCsv b}}|{{escapeCsv c}}|{{escapeCsv d}}|{{escapeCsv missing}}")
                .withInput(mapOf("a", "plain", "b", "x,y", "c", "say \"hi\"", "d", "l1\nl2"))
                .withHelpers(StringHelpers.class)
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
