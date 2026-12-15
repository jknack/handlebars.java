/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.helper.i18n;

import dev.handlebarsjava.MessageSource;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * Converts the {@link ResourceBundle}s of a project into client side files, one per locale or merged into one. It is
 * the engine of the Maven and Gradle {@code i18njs} plugins.
 *
 * <p>Bundles are discovered as {@code <bundle>.properties} and {@code <bundle>_<locale>.properties} files inside the
 * class path directories.
 */
public final class I18nJsGenerator {

    /**
     * Generator options.
     *
     * @param bundle the bundle name, like {@code messages}, {@code com.acme.messages} or {@code i18n/messages}
     * @param classpath the directories holding the bundles
     * @param output the directory where files are saved
     * @param merge whether all locales are merged into a single file named after the bundle: with the {@code json}
     *     format, an i18next {@code resources} object keyed by language and namespace
     * @param encoding the encoding of generated files
     * @param rootLanguage the language the root bundle ({@code messages.properties}) is registered under
     * @param settings the export settings
     */
    public record Options(
            String bundle,
            List<Path> classpath,
            Path output,
            boolean merge,
            Charset encoding,
            String rootLanguage,
            I18nJs.Settings settings) {

        /**
         * Creates options with the defaults: bundle {@code messages}, no merge, UTF-8, root language {@code en} and
         * {@link I18nJs.Settings#defaults()}.
         *
         * @param classpath the directories holding the bundles
         * @param output the directory where files are saved
         * @return the options
         */
        public static Options of(List<Path> classpath, Path output) {
            return new Options(
                    "messages", classpath, output, false, StandardCharsets.UTF_8, "en", I18nJs.Settings.defaults());
        }
    }

    private I18nJsGenerator() {}

    /**
     * Generates the files.
     *
     * @param options the generator options
     * @return the generated files, empty when no bundle was found
     * @throws IOException if a file cannot be read or written
     * @throws IllegalArgumentException if the options are inconsistent, or nested keys conflict
     */
    public static List<Path> generate(Options options) throws IOException {
        var settings = options.settings();
        var json = settings.format().equals("json");
        var path = options.bundle().replace('.', '/').replace("//", "/");
        var slash = path.lastIndexOf('/');
        var base = path.substring(slash + 1);
        var bundles = new TreeMap<String, Locale>();
        for (var dir : options.classpath()) {
            var folder = slash < 0 ? dir : dir.resolve(path.substring(0, slash));
            if (!Files.isDirectory(folder)) continue;
            try (var files = Files.list(folder)) {
                for (var file : (Iterable<Path>) files::iterator) {
                    var name = file.getFileName().toString();
                    if (!name.endsWith(".properties") || !name.startsWith(base)) continue;
                    var id = name.substring(0, name.length() - ".properties".length());
                    var suffix = id.substring(base.length());
                    if (suffix.isEmpty()) {
                        bundles.put(id, Locale.ROOT);
                    } else if (suffix.startsWith("_") && suffix.length() > 1) {
                        bundles.put(
                                id, Locale.forLanguageTag(suffix.substring(1).replace('_', '-')));
                    }
                }
            }
        }
        if (bundles.isEmpty()) return List.of();
        Files.createDirectories(options.output());

        var urls = new ArrayList<URL>();
        for (var dir : options.classpath()) urls.add(dir.toUri().toURL());
        var written = new ArrayList<Path>();
        try (var loader = new URLClassLoader(urls.toArray(URL[]::new), ClassLoader.getPlatformClassLoader())) {
            var messages = source(options.bundle().replace('.', '/'), loader);
            var merged = new StringBuilder();
            var languages = new HashSet<String>();
            var script = withoutWrap(settings);
            for (var entry : bundles.entrySet()) {
                var locale = entry.getValue();
                var language = locale.equals(Locale.ROOT) ? options.rootLanguage() : locale.toLanguageTag();
                if (json && options.merge()) {
                    if (!languages.add(language)) {
                        throw new IllegalArgumentException("duplicated language '" + language + "' in bundle '"
                                + options.bundle() + "', is the root language also a bundle?");
                    }
                    merged.append(merged.isEmpty() ? "\n" : ",\n")
                            .append("  ")
                            .append(I18nJs.quote(language))
                            .append(": {\n    ")
                            .append(I18nJs.quote(settings.namespace()))
                            .append(": ")
                            .append(I18nJs.export(messages, locale, language, settings)
                                    .replace("\n", "\n    "))
                            .append("\n  }");
                    continue;
                }
                if (json) {
                    var file = options.output().resolve(entry.getKey() + ".json");
                    Files.writeString(file, I18nJs.export(messages, locale, language, settings), options.encoding());
                    written.add(file);
                    continue;
                }
                var code = I18nJs.export(messages, locale, language, script);
                if (options.merge()) {
                    merged.append(code).append('\n');
                } else {
                    var file = options.output().resolve(entry.getKey() + ".js");
                    Files.writeString(file, wrap(code), options.encoding());
                    written.add(file);
                }
            }
            if (options.merge()) {
                var file = options.output().resolve(base + (json ? ".json" : ".js"));
                Files.writeString(file, json ? "{" + merged + "\n}" : wrap(merged), options.encoding());
                written.add(file);
            }
        }
        return Collections.unmodifiableList(written);
    }

    private static I18nJs.Settings withoutWrap(I18nJs.Settings s) {
        return new I18nJs.Settings(s.target(), s.format(), s.namespace(), s.nested(), false);
    }

    private static String wrap(CharSequence body) {
        return "(function() {\n" + body + "})();\n";
    }

    // No fallback to the JVM default locale: each bundle only holds its own messages and its parents'.
    private static MessageSource source(String baseName, ClassLoader loader) {
        var control = ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES);
        return new MessageSource() {
            @Override
            public @Nullable String message(String key, Locale locale) {
                var bundle = bundle(locale);
                return bundle != null && bundle.containsKey(key) ? bundle.getString(key) : null;
            }

            @Override
            public List<String> keys(Locale locale) {
                var bundle = bundle(locale);
                if (bundle == null) return List.of();
                var keys = new ArrayList<>(bundle.keySet());
                Collections.sort(keys);
                return keys;
            }

            private @Nullable ResourceBundle bundle(Locale locale) {
                try {
                    return ResourceBundle.getBundle(baseName, locale, loader, control);
                } catch (MissingResourceException e) {
                    return null;
                }
            }
        };
    }
}
