/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.helper.i18n;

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
     * interpolated with {@code i18next.t("key", {arg0: value})}. In a message with placeholders {@code ''} becomes
     * {@code '}, as {@code i18n} renders it.
     *
     * <p>{@code format="script"} (default) renders a {@code script} tag calling {@code i18next.addResourceBundle}, which
     * requires i18next on the page. {@code format="json"} renders a JSON object of key/message pairs, for bundlers or
     * endpoints. Dotted keys ({@code user.name}) become nested objects, the default of i18next's {@code keySeparator}, and fail when a
     * key is both a message and a parent of other keys ({@code user} and {@code user.name}); {@code nested=false} keeps
     * them flat. The legacy {@code wrap=false} renders the script without the {@code script} tag.
     *
     * @param options the helper options: optional locale argument (or the usual locale resolution), and the
     *     {@code target}, {@code format}, {@code nested}, {@code namespace} and {@code wrap} hash parameters
     * @return the exported messages
     * @throws IllegalArgumentException if {@code target} or {@code format} is unknown, or nested keys conflict
     */
    @Helper.Method("i18njs")
    public static Handlebars.SafeString i18njs(Options options) {
        var args = options.arguments;
        var locale = options.locale(args.length == 0 ? options.hash("locale") : args[0]);
        var settings = new I18nJs.Settings(
                options.hash("target", "i18next"),
                options.hash("format", "script"),
                options.hash("namespace", "translation"),
                options.hash("nested", true),
                options.hash("wrap", true));
        MessageSource messages = options.messages();
        if (messages == null) messages = (key, l) -> null;
        return new Handlebars.SafeString(I18nJs.export(messages, locale, locale.toLanguageTag(), settings));
    }
}
