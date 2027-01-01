/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.asset;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Resolves logical asset names to URLs and associated resources. */
@FunctionalInterface
public interface AssetResolver {
    /**
     * Resolves a logical path.
     * @param logicalPath manifest key or entry point
     * @return the asset, or an empty optional if this resolver does not contain it
     * @throws AssetNotFoundException when a manifest is configured to throw on a missing asset
     */
    Optional<Asset> resolve(String logicalPath);

    /**
     * Returns markup to emit before scripts.
     * @return preamble markup
     */
    default List<String> preambleTags() {
        return List.of();
    }

    /** @param path manifest file
     * @param decoder JSON decoder
     * @return Vite resolver builder
     */
    static AssetResolverBuilder vite(Path path, JsonDecoder decoder) {
        return AssetResolverBuilder.file(AssetResolverBuilder.Format.VITE, path, decoder);
    }

    /** @param path manifest file
     * @param decoder JSON decoder accepting a map class
     * @return Vite resolver builder
     */
    static AssetResolverBuilder vite(Path path, JsonMapDecoder decoder) {
        return vite(path, adapt(decoder));
    }

    /** @param stream manifest stream, consumed and closed by this factory
     * @param decoder JSON decoder
     * @return Vite resolver builder
     */
    static AssetResolverBuilder vite(InputStream stream, JsonDecoder decoder) {
        return AssetResolverBuilder.stream(AssetResolverBuilder.Format.VITE, stream, decoder);
    }

    /** @param stream manifest stream, consumed and closed by this factory
     * @param decoder JSON decoder accepting a map class
     * @return Vite resolver builder
     */
    static AssetResolverBuilder vite(InputStream stream, JsonMapDecoder decoder) {
        return vite(stream, adapt(decoder));
    }

    /** @param resource classpath resource name
     * @param decoder JSON decoder
     * @return Vite resolver builder
     */
    static AssetResolverBuilder viteFromClasspath(String resource, JsonDecoder decoder) {
        return AssetResolverBuilder.classpath(AssetResolverBuilder.Format.VITE, resource, decoder);
    }

    /** @param resource classpath resource name
     * @param decoder JSON decoder accepting a map class
     * @return Vite resolver builder
     */
    static AssetResolverBuilder viteFromClasspath(String resource, JsonMapDecoder decoder) {
        return viteFromClasspath(resource, adapt(decoder));
    }

    /** @param origin development server origin
     * @return development server builder
     */
    static AssetResolverBuilder viteDevServer(String origin) {
        return AssetResolverBuilder.dev(origin);
    }

    /** @param path metafile path
     * @param decoder JSON decoder
     * @return esbuild resolver builder
     */
    static AssetResolverBuilder esbuild(Path path, JsonDecoder decoder) {
        return AssetResolverBuilder.file(AssetResolverBuilder.Format.ESBUILD, path, decoder);
    }

    /** @param path metafile path
     * @param decoder JSON decoder accepting a map class
     * @return esbuild resolver builder
     */
    static AssetResolverBuilder esbuild(Path path, JsonMapDecoder decoder) {
        return esbuild(path, adapt(decoder));
    }

    /** @param stream metafile stream, consumed and closed by this factory
     * @param decoder JSON decoder
     * @return esbuild resolver builder
     */
    static AssetResolverBuilder esbuild(InputStream stream, JsonDecoder decoder) {
        return AssetResolverBuilder.stream(AssetResolverBuilder.Format.ESBUILD, stream, decoder);
    }

    /** @param stream metafile stream, consumed and closed by this factory
     * @param decoder JSON decoder accepting a map class
     * @return esbuild resolver builder
     */
    static AssetResolverBuilder esbuild(InputStream stream, JsonMapDecoder decoder) {
        return esbuild(stream, adapt(decoder));
    }

    /** @param resource classpath resource name
     * @param decoder JSON decoder
     * @return esbuild resolver builder
     */
    static AssetResolverBuilder esbuildFromClasspath(String resource, JsonDecoder decoder) {
        return AssetResolverBuilder.classpath(AssetResolverBuilder.Format.ESBUILD, resource, decoder);
    }

    /** @param resource classpath resource name
     * @param decoder JSON decoder accepting a map class
     * @return esbuild resolver builder
     */
    static AssetResolverBuilder esbuildFromClasspath(String resource, JsonMapDecoder decoder) {
        return esbuildFromClasspath(resource, adapt(decoder));
    }

    /** @param path manifest path
     * @param decoder JSON decoder
     * @return flat JSON resolver builder
     */
    static AssetResolverBuilder json(Path path, JsonDecoder decoder) {
        return AssetResolverBuilder.file(AssetResolverBuilder.Format.JSON, path, decoder);
    }

    /** @param path manifest path
     * @param decoder JSON decoder accepting a map class
     * @return flat JSON resolver builder
     */
    static AssetResolverBuilder json(Path path, JsonMapDecoder decoder) {
        return json(path, adapt(decoder));
    }

    /** @param stream manifest stream, consumed and closed by this factory
     * @param decoder JSON decoder
     * @return flat JSON resolver builder
     */
    static AssetResolverBuilder json(InputStream stream, JsonDecoder decoder) {
        return AssetResolverBuilder.stream(AssetResolverBuilder.Format.JSON, stream, decoder);
    }

    /** @param stream manifest stream, consumed and closed by this factory
     * @param decoder JSON decoder accepting a map class
     * @return flat JSON resolver builder
     */
    static AssetResolverBuilder json(InputStream stream, JsonMapDecoder decoder) {
        return json(stream, adapt(decoder));
    }

    /** @param resource classpath resource name
     * @param decoder JSON decoder
     * @return flat JSON resolver builder
     */
    static AssetResolverBuilder jsonFromClasspath(String resource, JsonDecoder decoder) {
        return AssetResolverBuilder.classpath(AssetResolverBuilder.Format.JSON, resource, decoder);
    }

    /** @param resource classpath resource name
     * @param decoder JSON decoder accepting a map class
     * @return flat JSON resolver builder
     */
    static AssetResolverBuilder jsonFromClasspath(String resource, JsonMapDecoder decoder) {
        return jsonFromClasspath(resource, adapt(decoder));
    }

    @SuppressWarnings("unchecked")
    private static JsonDecoder adapt(JsonMapDecoder decoder) {
        Objects.requireNonNull(decoder, "decoder");
        return json -> (Map<String, ?>) decoder.decode(json, Map.class);
    }

    /**
     * Resolves relative paths under a URL prefix. Traversal segments and absolute URLs are rejected.
     * @param baseUrl URL prefix
     * @return resolver returning each path under the prefix
     */
    static AssetResolver passthrough(String baseUrl) {
        Objects.requireNonNull(baseUrl, "baseUrl");
        return path ->
                Optional.of(new Asset(AssetPaths.joinRelative(baseUrl, path), List.of(), List.of(), null, false));
    }

    /**
     * Tries resolvers in order; a passthrough resolver should therefore come last.
     * @param resolvers resolvers to search
     * @return composite resolver
     */
    static AssetResolver composite(AssetResolver... resolvers) {
        return AssetResolvers.composite(List.of(resolvers));
    }
}
