/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.Handlebars.Utils.mapOf;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.assertj.core.api.Assertions.assertThat;

import dev.handlebarsjava.helper.StringHelpers;
import dev.handlebarsjava.helper.i18n.I18nHelpers;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.test.HandlebarsTest;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Locale;
import org.junit.jupiter.api.Test;

public class I18nHelpersTest {
    private static final MessageSource MESSAGES = MessageSource.bundle("i18n/messages");

    @HandlebarsTest
    void formatsWithArguments() {
        expectTemplate("{{i18n 'hello' name}}")
                .withHelpers(I18nHelpers.class)
                .withHelpers(StringHelpers.class)
                .withMessages(MESSAGES)
                .withInput(mapOf("name", "Ana", "amount", 1234.5))
                .withLocale(Locale.ROOT)
                .rendersTo("Hello Ana!");
    }

    @HandlebarsTest
    void usesBuilderLocale() {
        expectTemplate("{{i18n 'hello' name}}")
                .withHelpers(I18nHelpers.class)
                .withHelpers(StringHelpers.class)
                .withMessages(MESSAGES)
                .withInput(mapOf("name", "Ana", "amount", 1234.5))
                .withLocale(Locale.of("es"))
                .rendersTo("¡Hola Ana!");
    }

    @HandlebarsTest
    void renderLocaleOverridesBuilderLocale() {
        expectTemplate("{{i18n 'hello' name}}")
                .withHelpers(I18nHelpers.class)
                .withHelpers(StringHelpers.class)
                .withMessages(MESSAGES)
                .withInput(mapOf("name", "Ana", "amount", 1234.5))
                .withLocale(Locale.ROOT)
                .withRenderLocale(Locale.of("es"))
                .rendersTo("¡Hola Ana!");
    }

    @HandlebarsTest
    void localeHashOverridesRenderLocale() {
        expectTemplate("{{i18n 'hello' name locale='en'}}")
                .withHelpers(I18nHelpers.class)
                .withHelpers(StringHelpers.class)
                .withMessages(MESSAGES)
                .withInput(mapOf("name", "Ana", "amount", 1234.5))
                .withLocale(Locale.of("es"))
                .withRenderLocale(Locale.of("es"))
                .rendersTo("Hello Ana!");
    }

    @HandlebarsTest
    void fallsBackToDefaultBundle() {
        expectTemplate("{{i18n 'plain'}}")
                .withHelpers(I18nHelpers.class)
                .withHelpers(StringHelpers.class)
                .withMessages(MESSAGES)
                .withInput(mapOf("name", "Ana", "amount", 1234.5))
                .withLocale(Locale.ROOT)
                .withRenderLocale(Locale.of("es"))
                .rendersTo("It&#x27;s plain");
    }

    @HandlebarsTest
    void formatsNumbersWithTheLocale() {
        expectTemplate("{{i18n 'total' amount}}")
                .withHelpers(I18nHelpers.class)
                .withHelpers(StringHelpers.class)
                .withMessages(MESSAGES)
                .withInput(mapOf("name", "Ana", "amount", 1234.5))
                .withLocale(Locale.ROOT)
                .withRenderLocale(Locale.GERMANY)
                .rendersTo("Total: 1.234,50");
        expectTemplate("{{i18n 'total' amount}}")
                .withHelpers(I18nHelpers.class)
                .withHelpers(StringHelpers.class)
                .withMessages(MESSAGES)
                .withInput(mapOf("name", "Ana", "amount", 1234.5))
                .withLocale(Locale.ROOT)
                .withRenderLocale(Locale.US)
                .rendersTo("Total: 1,234.50");
    }

    @HandlebarsTest
    void missingMessage() {
        expectTemplate("{{i18n 'nope'}}")
                .withHelpers(I18nHelpers.class)
                .withHelpers(StringHelpers.class)
                .withMessages(MESSAGES)
                .withInput(mapOf("name", "Ana", "amount", 1234.5))
                .withLocale(Locale.ROOT)
                .rendersTo("???nope???");
        expectTemplate("{{i18n 'nope' default='Fallback'}}")
                .withHelpers(I18nHelpers.class)
                .withHelpers(StringHelpers.class)
                .withMessages(MESSAGES)
                .withInput(mapOf("name", "Ana", "amount", 1234.5))
                .withLocale(Locale.ROOT)
                .rendersTo("Fallback");
    }

    @HandlebarsTest
    void exposesTheLocaleAsData() {
        expectTemplate("{{@locale}}")
                .withHelpers(I18nHelpers.class)
                .withHelpers(StringHelpers.class)
                .withMessages(MESSAGES)
                .withInput(mapOf("name", "Ana", "amount", 1234.5))
                .withLocale(Locale.ROOT)
                .withRenderLocale(Locale.CANADA_FRENCH)
                .rendersTo("fr-CA");
    }

    @HandlebarsTest
    void numberFormatUsesTheRenderLocale() {
        expectTemplate("{{numberFormat amount}}")
                .withHelpers(I18nHelpers.class)
                .withHelpers(StringHelpers.class)
                .withMessages(MESSAGES)
                .withInput(mapOf("name", "Ana", "amount", 1234.5))
                .withLocale(Locale.ROOT)
                .withRenderLocale(Locale.GERMANY)
                .rendersTo("1.234,5");
        expectTemplate("{{numberFormat amount locale='en'}}")
                .withHelpers(I18nHelpers.class)
                .withHelpers(StringHelpers.class)
                .withMessages(MESSAGES)
                .withInput(mapOf("name", "Ana", "amount", 1234.5))
                .withLocale(Locale.ROOT)
                .withRenderLocale(Locale.GERMANY)
                .rendersTo("1,234.5");
    }

    @Test
    void renderApiAcceptsOptions() {
        var hbs = Handlebars.builder()
                .withHelpers("", I18nHelpers.class)
                .withMessages(MESSAGES)
                .withLocale(Locale.ROOT)
                .build();
        var template = (ExecutableTemplate<Object>) (session, context) -> {
            var options = new Options(session, "i18n", context, new Object[] {"hello", "Ana"}, null, null, null, false);
            session.write(I18nHelpers.i18n(options));
        };
        assertThat(hbs.render(template, null)).isEqualTo("Hello Ana!");
        assertThat(hbs.renderer(template).locale(Locale.of("es")).render(null)).isEqualTo("¡Hola Ana!");
    }

    private static final Instant INSTANT = Instant.parse("2026-12-01T02:30:00Z");

    @HandlebarsTest
    void renderDataIsMergedOverGlobals() {
        expectTemplate("{{@user}}|{{@tenant}}|{{@root.name}}")
                .withData("user", "global")
                .withData("tenant", "acme")
                .withRenderData(mapOf("user", "request"))
                .withInput(mapOf("name", "Ana"))
                .rendersTo("request|acme|Ana");
    }

    @HandlebarsTest
    void timeZoneFromRendererBuilderAndHash() {
        expectTemplate("{{@timeZone}}").withTimeZone(ZoneId.of("Asia/Tokyo")).rendersTo("Asia/Tokyo");
        expectTemplate("{{@timeZone}}")
                .withTimeZone(ZoneId.of("Asia/Tokyo"))
                .withRenderTimeZone(ZoneId.of("UTC"))
                .rendersTo("UTC");
        expectTemplate("{{dateFormat when 'yyyy-MM-dd HH:mm z'}}")
                .withHelpers(StringHelpers.class)
                .withRenderTimeZone(ZoneId.of("UTC"))
                .withInput(mapOf("when", INSTANT))
                .rendersTo("2026-12-01 02:30 UTC");
        expectTemplate("{{dateFormat when 'yyyy-MM-dd HH:mm z' tz='Asia/Tokyo'}}")
                .withHelpers(StringHelpers.class)
                .withRenderTimeZone(ZoneId.of("UTC"))
                .withInput(mapOf("when", INSTANT))
                .rendersTo("2026-12-01 11:30 JST");
    }

    @HandlebarsTest
    void clockDrivesNow() {
        var clock = Clock.fixed(INSTANT, ZoneId.of("UTC"));
        expectTemplate("{{now 'yyyy-MM-dd HH:mm'}}")
                .withHelpers(StringHelpers.class)
                .withClock(clock)
                .rendersTo("2026-12-01 02:30");
        expectTemplate("{{now 'yyyy-MM-dd HH:mm'}}")
                .withHelpers(StringHelpers.class)
                .withClock(Clock.fixed(INSTANT, ZoneId.of("UTC")))
                .withRenderTimeZone(ZoneId.of("America/Sao_Paulo"))
                .rendersTo("2026-11-30 23:30");
        expectTemplate("{{now 'yyyy-MM-dd HH:mm'}}")
                .withHelpers(StringHelpers.class)
                .withClock(Clock.fixed(Instant.EPOCH, ZoneId.of("UTC")))
                .withRenderClock(clock)
                .rendersTo("2026-12-01 02:30");
    }

    @Test
    void rendererIsImmutableAndRendersFragments() throws Exception {
        var hbs = RuntimeHandlebars.builder().build();
        var template = hbs.getInlineTemplate("a{{@x}}{{#fragment \"f\"}}F{{@x}}{{/fragment}}");
        var base = hbs.renderer(template);
        var withData = base.data(mapOf("x", "1"));
        assertThat(base.render(null)).isEqualTo("aF");
        assertThat(withData.render(null)).isEqualTo("a1F1");
        assertThat(withData.fragment("f").render(null)).isEqualTo("F1");
        var out = new StringWriter();
        withData.fragment("f").to(null, out);
        assertThat(out).hasToString("F1");
        assertThat(withData.toBytes(null)).isEqualTo("a1F1".getBytes(StandardCharsets.UTF_8));
    }
}
