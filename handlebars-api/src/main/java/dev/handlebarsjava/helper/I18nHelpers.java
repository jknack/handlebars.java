/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.helper;

import static java.util.Arrays.*;

import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.Helper;
import dev.handlebarsjava.MessageSource;
import dev.handlebarsjava.Options;
import dev.handlebarsjava.Renderer;
import java.text.MessageFormat;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * The {@code i18n} helper: {@code {{i18n "key" arg0 arg1 [default="text"] [locale="es"]}}}.
 *
 * <p>Messages come from {@link Handlebars.Builder#withMessages(MessageSource)}. The locale is the {@code locale} hash,
 * then the one given to the render call ({@link Renderer#locale(Locale)}), then {@link Handlebars.Builder#withLocale(Locale)},
 * then {@link Locale#getDefault()}. Arguments are applied with {@link MessageFormat}, and only when there are any.
 * A missing message renders {@code default}, or {@code ???key???} without it.
 */
@Helper.Provider
public final class I18nHelpers {
    private I18nHelpers() {}

    /**
     * {@code {{i18n "greeting" name}}} looks up {@code greeting} and formats it with the arguments.
     *
     * @param options the helper invocation options containing the message key, optional formatting
     *     arguments, and optional {@code default}/{@code locale} hash parameters
     * @return the resolved and formatted message, the {@code default} fallback, or {@code ???key???}
     * @throws IllegalArgumentException if the message key argument is missing, non-string, or empty
     */
    @Helper.Method("i18n")
    public static @Nullable String i18n(Options options) {
        var args = options.arguments;
        var key = args.length == 0 ? null : args[0];
        if (!(key instanceof String name) || name.isEmpty()) {
            throw new IllegalArgumentException("found '" + key + "', expected 'key' at param[0]");
        }
        var resolved = options.locale(options.hash("locale"));
        var messages = options.messages();
        String pattern = messages == null ? null : messages.message(name, resolved);
        if (pattern == null) pattern = options.hash("default");
        if (pattern == null) return "???" + name + "???";
        return args.length == 1
                ? pattern
                : new MessageFormat(pattern, resolved).format(copyOfRange(args, 1, args.length));
    }

    /**
     * {@code {{i18njs [locale] [target="i18next"] [format="script"] [namespace="translation"]}}} exports the messages
     * of a locale for a client side i18n library.
     *
     * <p>{@code target} selects the {@link MessageConverter} (only {@code i18next} for now), see
     * <a href="https://www.i18next.com/">i18next</a>: arguments like {@code {0}} become {@code {{arg0}}}, so they are
     * interpolated with {@code i18next.t("key", {arg0: value})}.
     *
     * <p>{@code format="script"} (default) renders a {@code script} tag calling {@code i18next.addResourceBundle}, which
     * requires i18next on the page. {@code format="json"} renders a JSON object of key/message pairs, for bundlers or
     * endpoints. The legacy {@code wrap=false} renders the script without the {@code script} tag.
     *
     * @param options the helper options: optional locale argument (or the usual locale resolution), and the
     *     {@code target}, {@code format}, {@code namespace} and {@code wrap} hash parameters
     * @return the exported messages
     * @throws IllegalArgumentException if {@code target} or {@code format} is unknown
     */
    @Helper.Method("i18njs")
    public static Handlebars.SafeString i18njs(Options options) {
        var args = options.arguments;
        var locale = options.locale(args.length == 0 ? options.hash("locale") : args[0]);
        String target = options.hash("target", "i18next");
        String format = options.hash("format", "script");
        String namespace = options.hash("namespace", "translation");
        Boolean wrap = options.hash("wrap", true);
        var converter = switch (target) {
            case "i18next" -> MessageConverter.I18NEXT;
            default -> throw new IllegalArgumentException("unknown target '" + target + "', expected 'i18next'");
        };
        if (!format.equals("script") && !format.equals("json")) {
            throw new IllegalArgumentException("unknown format '" + format + "', expected 'script' or 'json'");
        }
        var json = format.equals("json");
        var messages = options.messages();
        var out = new StringBuilder();
        if (!json && wrap) out.append("<script type='text/javascript'>\n");
        if (!json) {
            out.append("  i18next.addResourceBundle(")
                    .append(quote(locale.toLanguageTag()))
                    .append(", ")
                    .append(quote(namespace))
                    .append(", ");
        }
        out.append("{");
        var first = true;
        if (messages != null) {
            for (var key : messages.keys(locale)) {
                var pattern = messages.message(key, locale);
                if (pattern == null) continue;
                out.append(first ? "\n" : ",\n");
                first = false;
                out.append(json ? "  " : "    ")
                        .append(quote(key))
                        .append(": ")
                        .append(quote(converter.convert(pattern)));
            }
        }
        out.append(first ? "}" : json ? "\n}" : "\n  }");
        if (!json) out.append(", true, true);\n");
        if (!json && wrap) out.append("</script>\n");
        return new Handlebars.SafeString(out);
    }

    private static String quote(String value) {
        var out = new StringBuilder("\"");
        for (var i = 0; i < value.length(); i++) {
            var c = value.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                case '<' -> out.append("\\u003c");
                case '\u2028' -> out.append("\\u2028");
                case '\u2029' -> out.append("\\u2029");
                default -> {
                    if (c < 0x20) out.append(String.format("\\u%04x", (int) c));
                    else out.append(c);
                }
            }
        }
        return out.append('"').toString();
    }
}
