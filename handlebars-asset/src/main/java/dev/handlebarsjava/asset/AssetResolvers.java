/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.asset;

import dev.handlebarsjava.Handlebars;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

final class AssetResolvers {
    private AssetResolvers() {}

    static AssetResolver composite(List<AssetResolver> resolvers) {
        return new AssetResolver() {
            @Override
            public Optional<Asset> resolve(String path) {
                for (AssetResolver resolver : resolvers) {
                    try {
                        Optional<Asset> result = resolver.resolve(path);
                        if (result.isPresent()) return result;
                    } catch (AssetNotFoundException ignored) {
                        // Continue to the next manifest.
                    }
                }
                return Optional.empty();
            }

            @Override
            public List<String> preambleTags() {
                return resolvers.stream()
                        .flatMap(resolver -> resolver.preambleTags().stream())
                        .distinct()
                        .toList();
            }
        };
    }

    static AssetResolver dev(String origin, boolean refresh) {
        String client = "<script type=\"module\" src=\"" + AssetPaths.escape(AssetPaths.join(origin, "@vite/client"))
                + "\"></script>";
        String refreshUrl = AssetPaths.join(origin, "@react-refresh")
                .replace("\\", "\\\\")
                .replace("'", "\\'")
                .replace("<", "\\u003c")
                .replace(">", "\\u003e")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
        String preamble = "<script type=\"module\">import RefreshRuntime from '" + refreshUrl
                + "'; RefreshRuntime.injectIntoGlobalHook(window);"
                + " window.$RefreshReg$ = () => {}; window.$RefreshSig$ = () => (type) => type;"
                + " window.__vite_plugin_react_preamble_installed__ = true;</script>";
        return new AssetResolver() {
            @Override
            public Optional<Asset> resolve(String path) {
                return Optional.of(new Asset(
                        AssetPaths.joinRelative(origin, path),
                        List.of(),
                        List.of(),
                        null,
                        AssetPaths.viteModule(path)));
            }

            @Override
            public List<String> preambleTags() {
                return refresh ? List.of(preamble, client) : List.of(client);
            }
        };
    }

    static final class Manifest implements AssetResolver {
        private final AssetResolverBuilder.Format format;
        private final @Nullable Path path;
        private final @Nullable String json;
        private final JsonDecoder decoder;
        private final String base;
        private final String outDir;
        private final MissingAssetPolicy policy;
        private final boolean reload;
        private final boolean module;
        private volatile Snapshot snapshot;

        private record Snapshot(@Nullable FileTime modified, Map<String, Asset> assets) {}

        Manifest(
                AssetResolverBuilder.Format format,
                @Nullable Path path,
                @Nullable String json,
                JsonDecoder decoder,
                String base,
                String outDir,
                MissingAssetPolicy policy,
                boolean reload,
                boolean module) {
            this.format = format;
            this.path = path;
            this.json = json;
            this.decoder = decoder;
            this.base = base;
            this.outDir = outDir;
            this.policy = policy;
            this.reload = reload;
            this.module = module;
            snapshot = load();
        }

        private Snapshot load() {
            try {
                FileTime modified = path == null ? null : Files.getLastModifiedTime(path);
                String text =
                        path == null ? Objects.requireNonNull(json) : Files.readString(path, StandardCharsets.UTF_8);
                Map<String, ?> decoded = Objects.requireNonNull(decoder.decode(text), "JSON decoder returned null");
                Map<String, Asset> assets = switch (format) {
                    case VITE -> vite(decoded, base);
                    case ESBUILD -> esbuild(decoded, base, outDir, module);
                    case JSON -> flat(decoded, base);
                    default -> throw new IllegalStateException("Not a manifest format: " + format);
                };
                return new Snapshot(modified, Map.copyOf(assets));
            } catch (Exception e) {
                throw Handlebars.Utils.sneakyThrow(e);
            }
        }

        @Override
        public Optional<Asset> resolve(String logicalPath) {
            Objects.requireNonNull(logicalPath, "logicalPath");
            Snapshot current = snapshot;
            if (reload) {
                try {
                    if (!Files.getLastModifiedTime(Objects.requireNonNull(path)).equals(current.modified())) {
                        synchronized (this) {
                            current = snapshot;
                            if (!Files.getLastModifiedTime(path).equals(current.modified()))
                                snapshot = current = load();
                        }
                    }
                } catch (Exception e) {
                    throw Handlebars.Utils.sneakyThrow(e);
                }
            }
            Asset asset = current.assets().get(logicalPath);
            if (asset == null) asset = current.assets().get(AssetPaths.normalize(logicalPath));
            if (asset != null) return Optional.of(asset);
            if (policy == MissingAssetPolicy.PASSTHROUGH) {
                return Optional.of(
                        new Asset(AssetPaths.joinRelative(base, logicalPath), List.of(), List.of(), null, false));
            }
            throw new AssetNotFoundException(logicalPath);
        }
    }

    private static Map<String, Asset> flat(Map<String, ?> manifest, String base) {
        Map<String, Asset> result = new LinkedHashMap<>();
        manifest.forEach((key, value) -> {
            String file;
            String integrity = null;
            if (value instanceof String text) {
                file = text;
            } else {
                Map<?, ?> entry = object(value, "asset " + key);
                file = requiredString(entry, "file");
                integrity = optionalString(entry, "integrity");
            }
            put(result, key, new Asset(AssetPaths.join(base, file), List.of(), List.of(), integrity, false));
        });
        return result;
    }

    private static Map<String, Asset> vite(Map<String, ?> manifest, String base) {
        Map<String, Map<?, ?>> entries = new LinkedHashMap<>();
        manifest.forEach((key, value) -> {
            Map<?, ?> entry = object(value, "Vite entry " + key);
            entries.put(key, entry);
            entries.putIfAbsent(AssetPaths.normalize(key), entry);
        });
        Map<String, Asset> result = new LinkedHashMap<>();
        manifest.forEach((key, value) -> {
            Map<?, ?> entry = entries.get(key);
            String file = requiredString(entry, "file");
            Set<String> css = new LinkedHashSet<>();
            Set<String> preloads = new LinkedHashSet<>();
            Set<Map<?, ?>> visited = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            viteVisit(entry, entries, base, visited, css, preloads, false);
            put(
                    result,
                    key,
                    new Asset(
                            AssetPaths.join(base, file),
                            List.copyOf(css),
                            List.copyOf(preloads),
                            optionalString(entry, "integrity"),
                            AssetPaths.js(key) || AssetPaths.js(file)));
        });
        return result;
    }

    private static void viteVisit(
            Map<?, ?> entry,
            Map<String, Map<?, ?>> entries,
            String base,
            Set<Map<?, ?>> visited,
            Set<String> css,
            Set<String> preloads,
            boolean imported) {
        if (!visited.add(entry)) return;
        for (String name : strings(entry.get("imports"), "imports")) {
            Map<?, ?> dependency = entries.get(name);
            if (dependency == null) dependency = entries.get(AssetPaths.normalize(name));
            if (dependency == null) throw new IllegalArgumentException("Vite import not found: " + name);
            viteVisit(dependency, entries, base, visited, css, preloads, true);
        }
        for (String stylesheet : strings(entry.get("css"), "css")) css.add(AssetPaths.join(base, stylesheet));
        String file = requiredString(entry, "file");
        if (imported && AssetPaths.js(file)) preloads.add(AssetPaths.join(base, file));
    }

    private static Map<String, Asset> esbuild(Map<String, ?> manifest, String base, String outDir, boolean module) {
        Map<?, ?> outputs = object(manifest.get("outputs"), "esbuild outputs");
        Map<String, Map<?, ?>> indexed = new LinkedHashMap<>();
        outputs.forEach((key, value) -> {
            if (!(key instanceof String name))
                throw new IllegalArgumentException("esbuild output key must be a string");
            indexed.put(AssetPaths.normalize(name), object(value, "esbuild output " + name));
        });
        Map<String, Asset> result = new LinkedHashMap<>();
        indexed.forEach((output, entry) -> {
            List<String> css = new ArrayList<>();
            String bundle = optionalString(entry, "cssBundle");
            if (bundle != null) css.add(AssetPaths.join(base, strip(bundle, outDir)));
            Set<String> preloads = new LinkedHashSet<>();
            Object imports = entry.get("imports");
            if (imports != null) {
                if (!(imports instanceof List<?> list)) throw new IllegalArgumentException("imports must be a list");
                for (Object value : list) {
                    Map<?, ?> item = object(value, "esbuild import");
                    if (!"import-statement".equals(item.get("kind")) || Boolean.TRUE.equals(item.get("external")))
                        continue;
                    String target = requiredString(item, "path");
                    String normalized = AssetPaths.normalize(target);
                    if (!indexed.containsKey(normalized) && (target.startsWith("./") || target.startsWith("../"))) {
                        Path parent = Path.of(output).getParent();
                        if (parent != null)
                            normalized = AssetPaths.normalize(
                                    parent.resolve(target).normalize().toString());
                    }
                    preloads.add(AssetPaths.join(base, strip(normalized, outDir)));
                }
            }
            String url = AssetPaths.join(base, strip(output, outDir));
            Asset asset = new Asset(url, css, List.copyOf(preloads), null, module && AssetPaths.js(output));
            put(result, output, asset);
            String entryPoint = optionalString(entry, "entryPoint");
            if (entryPoint != null) put(result, entryPoint, asset);
        });
        return result;
    }

    private static String strip(String path, String outDir) {
        String normalized = AssetPaths.normalize(path);
        String prefix = outDir;
        while (prefix.endsWith("/")) prefix = prefix.substring(0, prefix.length() - 1);
        return !prefix.isEmpty() && normalized.startsWith(prefix + "/")
                ? normalized.substring(prefix.length() + 1)
                : normalized;
    }

    private static void put(Map<String, Asset> result, String key, Asset asset) {
        result.put(key, asset);
        result.putIfAbsent(AssetPaths.normalize(key), asset);
    }

    private static Map<?, ?> object(@Nullable Object value, String description) {
        if (value instanceof Map<?, ?> map) return map;
        throw new IllegalArgumentException(description + " must be an object");
    }

    private static String requiredString(Map<?, ?> map, String key) {
        String value = optionalString(map, key);
        if (value == null) throw new IllegalArgumentException("Missing string field: " + key);
        return value;
    }

    private static @Nullable String optionalString(Map<?, ?> map, String key) {
        Object value = map.get(key);
        if (value == null) return null;
        if (value instanceof String text) return text;
        throw new IllegalArgumentException(key + " must be a string");
    }

    private static List<String> strings(@Nullable Object value, String field) {
        if (value == null) return List.of();
        if (!(value instanceof List<?> list)) throw new IllegalArgumentException(field + " must be a list");
        List<String> result = new ArrayList<>();
        for (Object element : list) {
            if (!(element instanceof String text)) throw new IllegalArgumentException(field + " must contain strings");
            result.add(text);
        }
        return result;
    }
}
