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
}
