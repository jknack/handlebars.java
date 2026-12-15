/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.helper.i18n;

import dev.handlebarsjava.MessageSource;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Exports the messages of a {@link MessageSource} for a client side i18n library. It backs the {@code i18njs} helper
 * and the build plugins.
 */
public final class I18nJs {
    private I18nJs() {}

    /**
     * Export settings.
     *
     * @param target the client library, only {@code i18next} for now
     * @param format {@code script} for an {@code addResourceBundle} call, or {@code json} for a plain JSON object
     * @param namespace the i18next namespace, used by the {@code script} format
     * @param nested whether dotted keys become nested objects
     * @param wrap whether the {@code script} format is wrapped in a {@code script} tag
     */
    public record Settings(String target, String format, String namespace, boolean nested, boolean wrap) {
        /** Validates the settings. */
        public Settings {
            if (!"i18next".equals(target)) {
                throw new IllegalArgumentException("unknown target '" + target + "', expected 'i18next'");
            }
            if (!"script".equals(format) && !"json".equals(format)) {
                throw new IllegalArgumentException("unknown format '" + format + "', expected 'script' or 'json'");
            }
        }

        /**
         * Default settings: {@code i18next}, {@code script}, namespace {@code translation}, nested keys, wrapped.
         *
         * @return the default settings
         */
        public static Settings defaults() {
            return new Settings("i18next", "script", "translation", true, true);
        }
    }

    /**
     * Exports the messages of a locale.
     *
     * @param messages the message source, using {@link MessageSource#keys(Locale)} to list the keys
     * @param locale the locale to read messages from
     * @param language the language the resources are registered under, like {@code es-AR}
     * @param settings the export settings
     * @return the exported messages
     * @throws IllegalArgumentException if nested keys conflict
     */
    public static String export(MessageSource messages, Locale locale, String language, Settings settings) {
        var json = settings.format().equals("json");
        var converter = MessageConverter.I18NEXT;
        var tree = new LinkedHashMap<String, Object>();
        for (var key : messages.keys(locale)) {
            var pattern = messages.message(key, locale);
            if (pattern == null) continue;
            put(tree, key, converter.convert(pattern), settings.nested());
        }
        var out = new StringBuilder();
        if (!json && settings.wrap()) out.append("<script type='text/javascript'>\n");
        if (!json) {
            out.append("  i18next.addResourceBundle(")
                    .append(quote(language))
                    .append(", ")
                    .append(quote(settings.namespace()))
                    .append(", ");
        }
        render(out, tree, json ? 0 : 2);
        if (!json) out.append(", true, true);\n");
        if (!json && settings.wrap()) out.append("</script>\n");
        return out.toString();
    }

    @SuppressWarnings("unchecked")
    private static void put(Map<String, Object> tree, String key, String message, boolean nested) {
        if (!nested) {
            tree.put(key, message);
            return;
        }
        var parts = key.split("\\.", -1);
        var node = tree;
        var path = new StringBuilder();
        for (var i = 0; i < parts.length - 1; i++) {
            path.append(i == 0 ? "" : ".").append(parts[i]);
            var child = node.computeIfAbsent(parts[i], k -> new LinkedHashMap<String, Object>());
            if (!(child instanceof Map)) {
                throw new IllegalArgumentException(
                        "key conflict: '" + path + "' is a message and a parent of '" + key + "'");
            }
            node = (Map<String, Object>) child;
        }
        var last = parts[parts.length - 1];
        if (node.get(last) instanceof Map) {
            throw new IllegalArgumentException("key conflict: '" + key + "' is a message and a parent of other keys");
        }
        node.put(last, message);
    }

    @SuppressWarnings("unchecked")
    private static void render(StringBuilder out, Map<String, Object> node, int indent) {
        if (node.isEmpty()) {
            out.append("{}");
            return;
        }
        out.append("{");
        var first = true;
        for (var entry : node.entrySet()) {
            out.append(first ? "\n" : ",\n")
                    .append(" ".repeat(indent + 2))
                    .append(quote(entry.getKey()))
                    .append(": ");
            first = false;
            if (entry.getValue() instanceof Map<?, ?> child) {
                render(out, (Map<String, Object>) child, indent + 2);
            } else {
                out.append(quote((String) entry.getValue()));
            }
        }
        out.append("\n").append(" ".repeat(indent)).append("}");
    }

    static String quote(String value) {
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
