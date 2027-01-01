/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.asset;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

final class AssetPaths {
    private static final Pattern SCHEME = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*:");

    private AssetPaths() {}

    static String normalize(String path) {
        String result = path.replace('\\', '/');
        while (result.startsWith("/") || result.startsWith("./")) {
            result = result.startsWith("./") ? result.substring(2) : result.substring(1);
        }
        return result;
    }

    static boolean absolute(String path) {
        return path.regionMatches(true, 0, "http://", 0, 7)
                || path.regionMatches(true, 0, "https://", 0, 8)
                || path.startsWith("//");
    }

    static String join(String base, String path) {
        Objects.requireNonNull(path, "path");
        if (absolute(path)) return path;
        validateRelative(path);
        return joinValidated(base, path);
    }

    static String joinRelative(String base, String path) {
        validateRelative(Objects.requireNonNull(path, "path"));
        return joinValidated(base, path);
    }

    private static String joinValidated(String base, String path) {
        if (base.isEmpty()) return path;
        if (base.equals("/")) return "/" + normalize(path);
        int end = base.length();
        while (end > 0 && base.charAt(end - 1) == '/') end--;
        return base.substring(0, end) + "/" + normalize(path);
    }

    private static void validateRelative(String path) {
        int end = path.length();
        int query = path.indexOf('?');
        int fragment = path.indexOf('#');
        if (query >= 0) end = Math.min(end, query);
        if (fragment >= 0) end = Math.min(end, fragment);
        String decoded = decodePath(path.substring(0, end));
        if (!decoded.isEmpty() && (decoded.charAt(0) <= ' ' || decoded.charAt(decoded.length() - 1) <= ' ')) {
            throw new IllegalArgumentException("Unsafe asset path: " + path);
        }
        for (int i = 0; i < decoded.length(); i++) {
            char ch = decoded.charAt(i);
            if (ch < 32 || ch == 127) throw new IllegalArgumentException("Unsafe asset path: " + path);
        }
        String normalized = decoded.replace('\\', '/');
        if (normalized.startsWith("//") || SCHEME.matcher(normalized).find()) {
            throw new IllegalArgumentException("Unsafe asset path: " + path);
        }
        for (String segment : normalized.split("/", -1)) {
            int parameter = segment.indexOf(';');
            String name = parameter < 0 ? segment : segment.substring(0, parameter);
            if (name.equals("..")) throw new IllegalArgumentException("Unsafe asset path: " + path);
        }
    }

    private static String decodePath(String path) {
        String decoded = path;
        for (int pass = 0; pass < 16; pass++) {
            StringBuilder result = new StringBuilder(decoded.length());
            boolean changed = false;
            for (int i = 0; i < decoded.length(); i++) {
                char ch = decoded.charAt(i);
                if (ch == '%' && i + 2 < decoded.length()) {
                    int high = Character.digit(decoded.charAt(i + 1), 16);
                    int low = Character.digit(decoded.charAt(i + 2), 16);
                    if (high >= 0 && low >= 0) {
                        result.append((char) ((high << 4) | low));
                        i += 2;
                        changed = true;
                        continue;
                    }
                }
                result.append(ch);
            }
            if (!changed) return decoded;
            decoded = result.toString();
        }
        throw new IllegalArgumentException("Asset path has too many encoding layers: " + path);
    }

    static boolean css(String path) {
        return extension(path, ".css");
    }

    static boolean js(String path) {
        return extension(path, ".js")
                || extension(path, ".mjs")
                || extension(path, ".cjs")
                || extension(path, ".ts")
                || extension(path, ".mts")
                || extension(path, ".tsx")
                || extension(path, ".jsx");
    }

    static boolean viteModule(String path) {
        return js(path) && !extension(path, ".cjs");
    }

    static boolean mjs(String path) {
        return extension(path, ".mjs");
    }

    private static boolean extension(String path, String extension) {
        String lower = path.toLowerCase(Locale.ROOT);
        int end = lower.length();
        int query = lower.indexOf('?');
        int fragment = lower.indexOf('#');
        if (query >= 0) end = Math.min(end, query);
        if (fragment >= 0) end = Math.min(end, fragment);
        return lower.substring(0, end).endsWith(extension);
    }

    static String escape(String text) {
        return text.replace("&", "&amp;")
                .replace("\"", "&quot;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }
}
