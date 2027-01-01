/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.asset;

import dev.handlebarsjava.Handlebars;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** Configures a manifest or Vite development server resolver. */
public final class AssetResolverBuilder implements AssetResolver {
    enum Format {
        VITE,
        ESBUILD,
        JSON,
        DEV
    }

    private final Format format;
    private final @Nullable Path path;
    private final @Nullable String json;
    private final @Nullable JsonDecoder decoder;
    private String baseUrl = "";
    private String outDir = "";
    private MissingAssetPolicy missingPolicy = MissingAssetPolicy.THROW;
    private boolean autoReload;
    private boolean module = true;
    private boolean reactRefresh;
    private volatile @Nullable AssetResolver resolver;

    private AssetResolverBuilder(
            Format format, @Nullable Path path, @Nullable String json, @Nullable JsonDecoder decoder) {
        this.format = format;
        this.path = path;
        this.json = json;
        this.decoder = decoder;
    }

    static AssetResolverBuilder file(Format format, Path path, JsonDecoder decoder) {
        return new AssetResolverBuilder(format, Objects.requireNonNull(path), null, Objects.requireNonNull(decoder));
    }

    static AssetResolverBuilder stream(Format format, InputStream stream, JsonDecoder decoder) {
        Objects.requireNonNull(decoder, "decoder");
        try (stream) {
            return new AssetResolverBuilder(
                    format, null, new String(stream.readAllBytes(), StandardCharsets.UTF_8), decoder);
        } catch (IOException e) {
            throw Handlebars.Utils.sneakyThrow(e);
        }
    }

    static AssetResolverBuilder classpath(Format format, String resource, JsonDecoder decoder) {
        Objects.requireNonNull(decoder, "decoder");
        String name = AssetPaths.normalize(Objects.requireNonNull(resource));
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        if (loader == null) loader = AssetResolverBuilder.class.getClassLoader();
        InputStream input = loader.getResourceAsStream(name);
        if (input == null) throw new IllegalArgumentException("Classpath resource not found: " + resource);
        return stream(format, input, decoder);
    }

    static AssetResolverBuilder dev(String origin) {
        URI uri = URI.create(Objects.requireNonNull(origin));
        if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                || uri.getHost() == null
                || uri.getRawQuery() != null
                || uri.getRawFragment() != null
                || uri.getRawUserInfo() != null) {
            throw new IllegalArgumentException(
                    "Vite origin must be an HTTP(S) URL without credentials, query, or fragment");
        }
        var builder = new AssetResolverBuilder(Format.DEV, null, null, null);
        builder.baseUrl = origin;
        return builder;
    }

    /** @param baseUrl URL prefix for asset paths
     * @return this builder
     */
    public AssetResolverBuilder baseUrl(String baseUrl) {
        this.baseUrl = Objects.requireNonNull(baseUrl);
        resolver = null;
        return this;
    }

    /** @param policy behavior for missing manifest keys
     * @return this builder
     */
    public AssetResolverBuilder missingPolicy(MissingAssetPolicy policy) {
        missingPolicy = Objects.requireNonNull(policy);
        resolver = null;
        return this;
    }

    /** @param enabled reload a filesystem manifest when its modification time changes
     * @return this builder
     */
    public AssetResolverBuilder autoReload(boolean enabled) {
        if (enabled && path == null) throw new IllegalStateException("autoReload requires a filesystem manifest");
        autoReload = enabled;
        resolver = null;
        return this;
    }

    /** @param outDir esbuild output directory prefix to remove
     * @return this builder
     */
    public AssetResolverBuilder outDir(String outDir) {
        this.outDir = AssetPaths.normalize(Objects.requireNonNull(outDir));
        resolver = null;
        return this;
    }

    /** @param module whether esbuild scripts are modules (default true)
     * @return this builder
     */
    public AssetResolverBuilder module(boolean module) {
        this.module = module;
        resolver = null;
        return this;
    }

    /** @param enabled include the Vite React Refresh preamble
     * @return this builder
     */
    public AssetResolverBuilder reactRefresh(boolean enabled) {
        reactRefresh = enabled;
        resolver = null;
        return this;
    }

    /**
     * Builds an independent resolver. File reads and decoder errors propagate unchanged.
     * @return configured resolver
     */
    public AssetResolver build() {
        if (format == Format.DEV) return AssetResolvers.dev(baseUrl, reactRefresh);
        return new AssetResolvers.Manifest(
                format,
                path,
                json,
                Objects.requireNonNull(decoder),
                baseUrl,
                outDir,
                missingPolicy,
                autoReload,
                module);
    }

    private AssetResolver current() {
        AssetResolver result = resolver;
        if (result == null) {
            synchronized (this) {
                result = resolver;
                if (result == null) resolver = result = build();
            }
        }
        return result;
    }

    @Override
    public Optional<Asset> resolve(String logicalPath) {
        return current().resolve(logicalPath);
    }

    @Override
    public java.util.List<String> preambleTags() {
        return current().preambleTags();
    }
}
