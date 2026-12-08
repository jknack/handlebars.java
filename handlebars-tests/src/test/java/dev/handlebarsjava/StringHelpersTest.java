/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.Handlebars.Utils.mapOf;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;

import dev.handlebarsjava.helper.StringHelpers;
import dev.handlebarsjava.test.HandlebarsTest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

public class StringHelpersTest {

    private static void assertRenders(String template, Object input, String expected) {
        expectTemplate(template)
                .withHelpers(StringHelpers.class)
                .withInput(input)
                .rendersTo(expected);
    }

    @HandlebarsTest
    void capitalizeFirst() {
        assertRenders(
                "{{capitalizeFirst v}}|{{capitalizeFirst e}}|{{capitalizeFirst n}}",
                mapOf("v", "handlebars.java", "e", "", "n", null),
                "Handlebars.java||");
    }

    @HandlebarsTest
    void capitalize() {
        assertRenders(
                "{{capitalize v}}|{{capitalize v fully=true}}",
                mapOf("v", "my fIRST  post"),
                "My FIRST  Post|My First  Post");
    }

    @HandlebarsTest
    void padding() {
        var input = mapOf("v", "Handlebars.java");
        assertRenders("[{{center v size=19}}]", input, "[  Handlebars.java  ]");
        assertRenders("[{{center v 18 pad=\"*\"}}]", input, "[*Handlebars.java**]");
        assertRenders(
                "[{{ljust v 17}}]|[{{ljust v size=17 pad=\"ab\"}}]", input, "[Handlebars.java  ]|[Handlebars.javaab]");
        assertRenders("[{{rjust v 17}}]|[{{rjust v 17 pad=\".\"}}]", input, "[  Handlebars.java]|[..Handlebars.java]");
        assertRenders("[{{rjust v 3}}]", input, "[Handlebars.java]");
    }

    @HandlebarsTest
    void cutAndReplace() {
        assertRenders(
                "{{cut v}}|{{cut v \"i\"}}|{{cut missing}}",
                mapOf("v", "String with spaces"),
                "Stringwithspaces|Strng wth spaces|");
        assertRenders("{{replace v \"...\" \"rocks\"}}", mapOf("v", "Handlebars ..."), "Handlebars rocks");
    }

    @HandlebarsTest
    void defaultIfEmpty() {
        assertRenders(
                "{{defaultIfEmpty a \"nothing\"}}|{{defaultIfEmpty b \"nothing\"}}|{{defaultIfEmpty c \"nothing\"}}|{{defaultIfEmpty d}}",
                mapOf("a", "", "b", "x", "c", null),
                "nothing|x|nothing|");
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
        assertRenders("{{join list \" // \"}}", input, "a // b // c");
        assertRenders("{{join list \", \" prefix=\"[\" suffix=\"]\"}}", input, "[a, b, c]");
        assertRenders("{{join ints \"-\"}}", input, "1-2-3");
        assertRenders("{{join \"a\" \"b\" \"c\" \"/\"}}", input, "a/b/c");
        assertRenders("{{join empty \",\"}}|{{join missing \",\"}}|{{join nulls \",\"}}", input, "||a,,c");
    }

    @HandlebarsTest
    void substringLowerUpper() {
        var input = mapOf("v", "Handlebars.java");
        assertRenders("{{substring v 11}}|{{substring v 0 10}}", input, "java|Handlebars");
        assertRenders("{{lower v}}|{{upper v}}|{{lower missing}}", input, "handlebars.java|HANDLEBARS.JAVA|");
    }

    @HandlebarsTest
    void slugify() {
        assertRenders("{{slugify v}}", mapOf("v", "  Joel is a slug "), "joel-is-a-slug");
        assertRenders("{{slugify v}}", mapOf("v", "Top 10 - my_best  tips!"), "top-10-my_best-tips");
        assertRenders("{{slugify v}}", mapOf("v", "Top 10 tips"), "top-10-tips");
        assertRenders("{{slugify v}}", mapOf("v", "snake_case v2"), "snake_case-v2");
    }

    @HandlebarsTest
    void stringFormatAndStripTags() {
        assertRenders(
                "{{stringFormat \"Hello %s, %d\" name 7}}",
                mapOf("name", "handlebars.java"), "Hello handlebars.java, 7");
        assertRenders("{{{stripTags v}}}", mapOf("v", "<p>Hello <b>world</b></p>"), "Hello world");
    }

    @HandlebarsTest
    void abbreviateAndWordWrap() {
        assertRenders(
                "{{abbreviate v 13}}|{{abbreviate v 40}}",
                mapOf("v", "Handlebars rocks"),
                "Handlebars...|Handlebars rocks");
        assertRenders("{{wordWrap v 5}}", mapOf("v", "Joel is a slug"), "Joel\nis a\nslug");
        assertRenders("{{wordWrap v 3}}", mapOf("v", "unbreakable word"), "unbreakable\nword");
    }

    @HandlebarsTest
    void yesno() {
        assertRenders(
                "{{yesno t}}|{{yesno f}}|{{yesno n}}|{{yesno t yes=\"si\"}}|{{yesno n maybe=\"?\"}}",
                mapOf("t", true, "f", false, "n", null),
                "yes|no|maybe|si|?");
    }

    @HandlebarsTest
    void dateFormat() {
        var input = mapOf("date", LocalDate.of(2012, 6, 19));
        assertRenders(
                "{{dateFormat date \"yyyy/MM/dd\"}}|{{dateFormat date format=\"dd.MM.yyyy\"}}",
                input,
                "2012/06/19|19.06.2012");
        assertRenders(
                "{{dateFormat date \"short\" \"en_US\"}}|{{dateFormat date \"medium\" \"en_US\"}}",
                input,
                "6/19/12|Jun 19, 2012");
        assertRenders("{{dateFormat date \"full\" locale=\"en-US\"}}", input, "Tuesday, June 19, 2012");
        assertRenders("{{dateFormat date \"long\" \"de\"}}", input, "19. Juni 2012");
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
        assertRenders("{{dateFormat date \"yyyy-MM-dd HH:mm\" tz=\"UTC\"}}", input, "2012-06-19 22:30");
        assertRenders("{{dateFormat calendar \"yyyy-MM-dd HH:mm\" tz=\"GMT+2\"}}", input, "2012-06-20 00:30");
        assertRenders("{{dateFormat zdt \"HH:mm\"}}", input, "22:30");
        assertRenders("{{dateFormat local \"short\" \"en_US\" time=\"short\"}}", input, "6/19/12, 10:30\u202fPM");
        assertRenders("{{dateFormat missing \"short\"}}", input, "");
    }

    @HandlebarsTest
    void now() {
        var year = String.valueOf(java.time.Year.now().getValue());
        assertRenders("{{now \"yyyy\"}}|{{now format=\"yyyy\"}}", Map.of(), year + "|" + year);
    }

    @HandlebarsTest
    void numberFormat() {
        var input = mapOf("n", 1234.5, "p", 0.25, "i", 1234567, "nothing", null);
        assertRenders(
                "{{numberFormat n \"default\" \"en_US\"}}|{{numberFormat n locale=\"de\"}}", input, "1,234.5|1.234,5");
        assertRenders(
                "{{numberFormat n \"currency\" \"en_US\"}}|{{numberFormat p \"percent\" \"en_US\"}}",
                input,
                "$1,234.50|25%");
        assertRenders(
                "{{numberFormat n \"integer\" \"en_US\"}}|{{numberFormat n \"#,##0.00\" \"en_US\"}}",
                input,
                "1,234|1,234.50");
        assertRenders("{{numberFormat i \"integer\" \"en_US\" groupingUsed=false}}", input, "1234567");
        assertRenders(
                "{{numberFormat n locale=\"en_US\" maximumFractionDigits=0 roundingMode=\"half_up\"}}|{{numberFormat 3.14159 locale=\"en_US\" maximumFractionDigits=2 minimumFractionDigits=2}}",
                input,
                "1,235|3.14");
        assertRenders("{{numberFormat nothing}}", input, "");
    }

    @HandlebarsTest
    void trimAndTests() {
        var input = mapOf("v", "  Handlebars.java  ");
        assertRenders("[{{trim v}}]|[{{trim missing}}]", input, "[Handlebars.java]|[]");
        assertRenders(
                "{{contains v \"bars\"}}|{{contains v \"x\"}}|{{contains missing \"x\"}}"
                        + "|{{startsWith v \"  Hand\"}}|{{startsWith v \"Hand\"}}|{{endsWith v \"java  \"}}|{{endsWith v \"x\"}}",
                input,
                "true|false|false|true|false|true|false");
        assertRenders("{{#if (contains v \"java\")}}yes{{else}}no{{/if}}", input, "yes");
    }

    @HandlebarsTest
    void repeat() {
        assertRenders(
                "{{repeat \"ab\" 3}}|{{repeat \"ab\" 3 separator=\"-\"}}|{{repeat \"ab\" 0}}|{{repeat missing 2}}",
                Map.of(),
                "ababab|ab-ab-ab||");
    }

    @HandlebarsTest
    void split() {
        var input = mapOf("csv", "a,b,,c,,", "path", "x::y::z", "empty", "");
        assertRenders("{{#each (split csv)}}[{{this}}]{{/each}}", input, "[a][b][][c]");
        assertRenders("{{#each (split path \"::\")}}[{{this}}]{{/each}}", input, "[x][y][z]");
        assertRenders("{{#each (split empty)}}x{{/each}}|{{#each (split missing)}}x{{/each}}", input, "|");
        assertRenders("{{#each (split \"a.b\" \".\")}}[{{this}}]{{/each}}", input, "[a][b]");
    }

    @HandlebarsTest
    void truncate() {
        var input = mapOf("v", "Handlebars is a rocking template engine");
        assertRenders("{{truncate v 20}}", input, "Handlebars is a...");
        assertRenders("{{truncate v 20 ellipsis=\"…\"}}", input, "Handlebars is a…");
        assertRenders("{{truncate v 100}}|{{truncate v 8}}", input, "Handlebars is a rocking template engine|Handl...");
        assertRenders("{{truncate v 12 ellipsis=\"\"}}", input, "Handlebars");
        assertRenders("{{truncate missing 5}}", input, "");
    }

    @HandlebarsTest
    void urlEncode() {
        assertRenders("{{urlEncode v}}|{{urlEncode missing}}", mapOf("v", "a b&c=d/é"), "a+b%26c%3Dd%2F%C3%A9|");
    }

    @HandlebarsTest
    void escapeJs() {
        assertRenders(
                "{{escapeJs v}}",
                mapOf("v", "it's \"x\" \\ </script>\n&`${a}`"),
                "it\\u0027s \\u0022x\\u0022 \\\\ \\u003c\\/script\\u003e\\n\\u0026\\u0060\\u0024{a}\\u0060");
        assertRenders(
                "{{escapeJs v}}|{{escapeJs missing}}|{{escapeJs plain}}",
                mapOf("v", "a\u2028b\u0001", "plain", "héllo"),
                "a\\u2028b\\u0001||héllo");
    }

    @HandlebarsTest
    void escapeCsv() {
        assertRenders(
                "{{escapeCsv a}}|{{escapeCsv b}}|{{escapeCsv c}}|{{escapeCsv d}}|{{escapeCsv missing}}",
                mapOf("a", "plain", "b", "x,y", "c", "say \"hi\"", "d", "l1\nl2"),
                "plain|\"x,y\"|\"say \"\"hi\"\"\"|\"l1\nl2\"|");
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
