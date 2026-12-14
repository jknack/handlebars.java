/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import org.jspecify.annotations.Nullable;

/** Source of localized messages, used by the {@code i18n} helper. */
@FunctionalInterface
public interface MessageSource {

    /**
     * Returns the message pattern for the key and locale, or {@code null} when there is none.
     *
     * @param key the message key
     * @param locale the target locale
     * @return the localized message pattern, or {@code null} if not found
     */
    @Nullable
    String message(String key, Locale locale);

    /**
     * Returns the known message keys for the locale, used by helpers that export messages (like
     * {@code i18njs}). Defaults to an empty list.
     *
     * @param locale the target locale
     * @return the message keys, never {@code null}
     */
    default List<String> keys(Locale locale) {
        return List.of();
    }

    /**
     * Creates a message source backed by {@link ResourceBundle}s with the given base name, using
     * the thread context class loader.
     *
     * @param baseName the base name of the resource bundle
     * @return a message source backed by the resource bundle
     */
    static MessageSource bundle(String baseName) {
        var loader = Thread.currentThread().getContextClassLoader();
        return bundle(baseName, loader == null ? MessageSource.class.getClassLoader() : loader);
    }

    /**
     * Creates a message source backed by {@link ResourceBundle}s with the given base name, loaded
     * from the supplied class loader.
     *
     * @param baseName the base name of the resource bundle
     * @param loader the class loader used to load resource bundles
     * @return a message source backed by the resource bundle
     */
    static MessageSource bundle(String baseName, ClassLoader loader) {
        return new MessageSource() {
            @Override
            public @Nullable String message(String key, Locale locale) {
                try {
                    var bundle = ResourceBundle.getBundle(baseName, locale, loader);
                    return bundle.containsKey(key) ? bundle.getString(key) : null;
                } catch (MissingResourceException e) {
                    return null;
                }
            }

            @Override
            public List<String> keys(Locale locale) {
                try {
                    var keys = new ArrayList<>(
                            ResourceBundle.getBundle(baseName, locale, loader).keySet());
                    Collections.sort(keys);
                    return keys;
                } catch (MissingResourceException e) {
                    return List.of();
                }
            }
        };
    }
}
