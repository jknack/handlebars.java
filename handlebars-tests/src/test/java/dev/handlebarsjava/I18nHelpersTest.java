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

    private static void render(String template, Locale builderLocale, Locale renderLocale, String expected) {
        var assertion = expectTemplate(template)
                .withHelpers(I18nHelpers.class)
                .withHelpers(StringHelpers.class)
                .withMessages(MESSAGES)
                .withInput(mapOf("name", "Ana", "amount", 1234.5));
        if (builderLocale != null) assertion.withLocale(builderLocale);
        if (renderLocale != null) assertion.withRenderLocale(renderLocale);
        assertion.rendersTo(expected);
    }

    @HandlebarsTest
    void exportsI18next() {
        render(
                "{{i18njs 'es' wrap=false}}",
                Locale.ROOT,
                null,
                "  i18next.addResourceBundle(\"es\", \"translation\", {\n"
                        + "    \"hello\": \"¡Hola {{arg0}}!\",\n"
                        + "    \"plain\": \"It's plain\",\n"
                        + "    \"total\": \"Total: {{arg0, number(minimumFractionDigits: 2; maximumFractionDigits: 2)}}\"\n"
                        + "  }, true, true);\n");
    }

    @HandlebarsTest
    void exportsJson() {
        render(
                "{{i18njs 'es' format='json'}}",
                Locale.ROOT,
                null,
                "{\n"
                        + "  \"hello\": \"¡Hola {{arg0}}!\",\n"
                        + "  \"plain\": \"It's plain\",\n"
                        + "  \"total\": \"Total: {{arg0, number(minimumFractionDigits: 2; maximumFractionDigits: 2)}}\"\n"
                        + "}");
    }

    private static MessageSource source(java.util.Map<String, String> map) {
        return new MessageSource() {
            @Override
            public String message(String key, Locale locale) {
                return map.get(key);
            }

            @Override
            public java.util.List<String> keys(Locale locale) {
                return java.util.List.copyOf(map.keySet());
            }
        };
    }

    @HandlebarsTest
    void exportsFlatJson() {
        expectTemplate("{{i18njs format='json' nested=false}}")
                .withHelpers(I18nHelpers.class)
                .withMessages(source(new java.util.LinkedHashMap<>(java.util.Map.of("user.greeting", "Hi {0}"))))
                .withLocale(Locale.ROOT)
                .rendersTo("{\n  \"user.greeting\": \"Hi {{arg0}}\"\n}");
    }

    @HandlebarsTest
    void exportsNestedJson() {
        expectTemplate("{{i18njs format='json'}}")
                .withHelpers(I18nHelpers.class)
                .withMessages(source(new java.util.LinkedHashMap<>(java.util.Map.of("user.greeting", "Hi {0}"))))
                .withLocale(Locale.ROOT)
                .rendersTo("{\n  \"user\": {\n    \"greeting\": \"Hi {{arg0}}\"\n  }\n}");
    }

    @Test
    void nestedKeyConflictFails() {
        var hbs = Handlebars.builder()
                .withHelpers("", I18nHelpers.class)
                .withMessages(source(java.util.Map.of("user", "U", "user.name", "N")))
                .withLocale(Locale.ROOT)
                .build();
        var template = (ExecutableTemplate<Object>) (session, context) -> {
            var hash = new java.util.LinkedHashMap<String, Object>();
            hash.put("format", "json");
            var options = new Options(session, "i18njs", context, new Object[0], hash, null, null, false);
            session.write(I18nHelpers.i18njs(options));
        };
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> hbs.render(template, null))
                .hasMessageContaining("key conflict");
    }

    @HandlebarsTest
    void formatsWithArguments() {
        render("{{i18n 'hello' name}}", Locale.ROOT, null, "Hello Ana!");
    }

    @HandlebarsTest
    void usesBuilderLocale() {
        render("{{i18n 'hello' name}}", Locale.of("es"), null, "¡Hola Ana!");
    }

    @HandlebarsTest
    void renderLocaleOverridesBuilderLocale() {
        render("{{i18n 'hello' name}}", Locale.ROOT, Locale.of("es"), "¡Hola Ana!");
    }

    @HandlebarsTest
    void localeHashOverridesRenderLocale() {
        render("{{i18n 'hello' name locale='en'}}", Locale.of("es"), Locale.of("es"), "Hello Ana!");
    }

    @HandlebarsTest
    void fallsBackToDefaultBundle() {
        render("{{i18n 'plain'}}", Locale.ROOT, Locale.of("es"), "It&#x27;s plain");
    }

    @HandlebarsTest
    void formatsNumbersWithTheLocale() {
        render("{{i18n 'total' amount}}", Locale.ROOT, Locale.GERMANY, "Total: 1.234,50");
        render("{{i18n 'total' amount}}", Locale.ROOT, Locale.US, "Total: 1,234.50");
    }

    @HandlebarsTest
    void missingMessage() {
        render("{{i18n 'nope'}}", Locale.ROOT, null, "???nope???");
        render("{{i18n 'nope' default='Fallback'}}", Locale.ROOT, null, "Fallback");
    }

    @HandlebarsTest
    void exposesTheLocaleAsData() {
        render("{{@locale}}", Locale.ROOT, Locale.CANADA_FRENCH, "fr-CA");
    }

    @HandlebarsTest
    void numberFormatUsesTheRenderLocale() {
        render("{{numberFormat amount}}", Locale.ROOT, Locale.GERMANY, "1.234,5");
        render("{{numberFormat amount locale='en'}}", Locale.ROOT, Locale.GERMANY, "1,234.5");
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
