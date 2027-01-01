/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.asset;

import dev.handlebarsjava.Handlebars.SafeString;
import dev.handlebarsjava.Helper;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** Template helpers backed by an {@link AssetResolver}. */
@Helper.Provider
public final class AssetHelpers {
    private final AssetResolver resolver;

    /** @param resolver asset resolver */
    public AssetHelpers(AssetResolver resolver) {
        this.resolver = Objects.requireNonNull(resolver, "resolver");
    }

    /**
     * Resolves a URL. The base option prefixes relative resolved paths; fallback is used only on a miss.
     * @param path logical asset path, or {@code null} to use the fallback
     * @param base optional URL prefix
     * @param fallback optional fallback path
     * @return resolved URL
     */
    @Helper.Method("asset")
    public String asset(
            @Nullable String path,
            @Helper.Hash("base") @Nullable String base,
            @Helper.Hash("fallback") @Nullable String fallback) {
        return resolve(path, base, fallback).path();
    }

    /**
     * Renders stylesheets, preloads, and a script for an asset.
     * @param path logical path, or {@code null} to use the fallback
     * @param base optional URL prefix
     * @param fallback optional fallback path
     * @param nonce CSP nonce
     * @param crossorigin crossorigin attribute
     * @param media stylesheet media
     * @param preload whether to emit preloads
     * @param preamble whether to emit preamble tags
     * @param defer whether to defer the script
     * @param async whether to load the script asynchronously
     * @return safe HTML
     */
    @Helper.Method("asset-tags")
    public SafeString assetTags(
            @Nullable String path,
            @Helper.Hash("base") @Nullable String base,
            @Helper.Hash("fallback") @Nullable String fallback,
            @Helper.Hash("nonce") @Nullable String nonce,
            @Helper.Hash("crossorigin") @Nullable String crossorigin,
            @Helper.Hash("media") @Nullable String media,
            @Helper.Hash("preload") @Nullable Boolean preload,
            @Helper.Hash("preamble") @Nullable Boolean preamble,
            @Helper.Hash("defer") @Nullable Boolean defer,
            @Helper.Hash("async") @Nullable Boolean async) {
        return render(path, base, fallback, nonce, crossorigin, media, preload, preamble, defer, async, true, true);
    }

    /**
     * Renders stylesheets only.
     * @param path logical path, or {@code null} to use the fallback
     * @param base optional URL prefix
     * @param fallback optional fallback path
     * @param nonce CSP nonce
     * @param crossorigin crossorigin attribute
     * @param media stylesheet media
     * @return safe HTML
     */
    @Helper.Method("asset-css")
    public SafeString assetCss(
            @Nullable String path,
            @Helper.Hash("base") @Nullable String base,
            @Helper.Hash("fallback") @Nullable String fallback,
            @Helper.Hash("nonce") @Nullable String nonce,
            @Helper.Hash("crossorigin") @Nullable String crossorigin,
            @Helper.Hash("media") @Nullable String media) {
        return render(path, base, fallback, nonce, crossorigin, media, null, null, null, null, true, false);
    }

    /**
     * Renders preamble, preloads, and a script.
     * @param path logical path, or {@code null} to use the fallback
     * @param base optional URL prefix
     * @param fallback optional fallback path
     * @param nonce CSP nonce
     * @param crossorigin crossorigin attribute
     * @param preload whether to emit preloads
     * @param preamble whether to emit preamble tags
     * @param defer whether to defer the script
     * @param async whether to load the script asynchronously
     * @return safe HTML
     */
    @Helper.Method("asset-js")
    public SafeString assetJs(
            @Nullable String path,
            @Helper.Hash("base") @Nullable String base,
            @Helper.Hash("fallback") @Nullable String fallback,
            @Helper.Hash("nonce") @Nullable String nonce,
            @Helper.Hash("crossorigin") @Nullable String crossorigin,
            @Helper.Hash("preload") @Nullable Boolean preload,
            @Helper.Hash("preamble") @Nullable Boolean preamble,
            @Helper.Hash("defer") @Nullable Boolean defer,
            @Helper.Hash("async") @Nullable Boolean async) {
        return render(path, base, fallback, nonce, crossorigin, null, preload, preamble, defer, async, false, true);
    }

    private Asset resolve(@Nullable String path, @Nullable String base, @Nullable String fallback) {
        Asset asset = null;
        if (path != null) {
            try {
                asset = resolver.resolve(path).orElse(null);
            } catch (AssetNotFoundException e) {
                if (fallback == null) throw e;
            }
        }
        if (asset == null) {
            if (fallback == null) throw new AssetNotFoundException(path);
            asset = new Asset(fallback, List.of(), List.of(), null, AssetPaths.mjs(fallback));
        }
        String prefix = base == null ? "" : base;
        return new Asset(
                AssetPaths.join(prefix, asset.path()),
                asset.css().stream().map(url -> AssetPaths.join(prefix, url)).toList(),
                asset.preloads().stream()
                        .map(url -> AssetPaths.join(prefix, url))
                        .toList(),
                asset.integrity(),
                asset.module());
    }

    private SafeString render(
            @Nullable String path,
            @Nullable String base,
            @Nullable String fallback,
            @Nullable String nonce,
            @Nullable String crossorigin,
            @Nullable String media,
            @Nullable Boolean preload,
            @Nullable Boolean preamble,
            @Nullable Boolean defer,
            @Nullable Boolean async,
            boolean includeCss,
            boolean includeJs) {
        Asset asset = resolve(path, base, fallback);
        List<String> tags = new ArrayList<>();
        boolean emitScript =
                includeJs && (asset.module() || AssetPaths.js(asset.path()) || (path != null && AssetPaths.js(path)));
        boolean emitPreloads =
                includeJs && !Boolean.FALSE.equals(preload) && !asset.preloads().isEmpty();
        if ((emitScript || emitPreloads) && !Boolean.FALSE.equals(preamble)) {
            for (String tag : resolver.preambleTags()) tags.add(preamble(tag, nonce, crossorigin));
        }
        if (includeCss) {
            var styles = new LinkedHashSet<>(asset.css());
            if (AssetPaths.css(asset.path()) || (path != null && AssetPaths.css(path))) styles.add(asset.path());
            for (String style : styles) {
                StringBuilder tag = new StringBuilder("<link rel=\"stylesheet\"");
                attr(tag, "href", style);
                attr(tag, "nonce", nonce);
                attr(tag, "crossorigin", crossorigin);
                attr(tag, "media", media);
                if (style.equals(asset.path())) attr(tag, "integrity", asset.integrity());
                tags.add(tag.append(">").toString());
            }
        }
        if (includeJs) {
            if (emitPreloads) {
                for (String url : asset.preloads()) {
                    StringBuilder tag = new StringBuilder("<link rel=\"modulepreload\"");
                    attr(tag, "href", url);
                    attr(tag, "nonce", nonce);
                    attr(tag, "crossorigin", crossorigin);
                    tags.add(tag.append(">").toString());
                }
            }
            if (emitScript) {
                StringBuilder tag = new StringBuilder("<script");
                if (asset.module()) attr(tag, "type", "module");
                attr(tag, "src", asset.path());
                attr(tag, "nonce", nonce);
                attr(tag, "crossorigin", crossorigin);
                attr(tag, "integrity", asset.integrity());
                if (!asset.module() && Boolean.TRUE.equals(defer)) tag.append(" defer");
                if (Boolean.TRUE.equals(async)) tag.append(" async");
                tags.add(tag.append("></script>").toString());
            }
        }
        return new SafeString(String.join("", tags));
    }

    private static void attr(StringBuilder tag, String name, @Nullable String value) {
        if (value != null)
            tag.append(' ')
                    .append(name)
                    .append("=\"")
                    .append(AssetPaths.escape(value))
                    .append('"');
    }

    private static String preamble(String tag, @Nullable String nonce, @Nullable String crossorigin) {
        tag = tag.stripLeading();
        if (nonce == null && crossorigin == null) return tag;
        int end = 1;
        while (end < tag.length() && Character.isLetterOrDigit(tag.charAt(end))) end++;
        if (!tag.startsWith("<") || end == 1) {
            throw new IllegalArgumentException("Preamble must start with an HTML tag when attributes are supplied");
        }
        StringBuilder attributes = new StringBuilder();
        attr(attributes, "nonce", nonce);
        if (!tag.regionMatches(true, 1, "script", 0, 6) || end != 7 || hasSrc(tag, end)) {
            attr(attributes, "crossorigin", crossorigin);
        }
        return tag.substring(0, end) + attributes + tag.substring(end);
    }

    private static boolean hasSrc(String tag, int index) {
        while (index < tag.length()) {
            while (index < tag.length() && Character.isWhitespace(tag.charAt(index))) index++;
            if (index == tag.length() || tag.charAt(index) == '>' || tag.charAt(index) == '/') return false;
            int start = index;
            while (index < tag.length()
                    && !Character.isWhitespace(tag.charAt(index))
                    && tag.charAt(index) != '='
                    && tag.charAt(index) != '>'
                    && tag.charAt(index) != '/') index++;
            if (index == start) return false;
            boolean src = tag.regionMatches(true, start, "src", 0, 3) && index - start == 3;
            while (index < tag.length() && Character.isWhitespace(tag.charAt(index))) index++;
            if (index < tag.length() && tag.charAt(index) == '=') {
                if (src) return true;
                index++;
                while (index < tag.length() && Character.isWhitespace(tag.charAt(index))) index++;
                if (index < tag.length() && (tag.charAt(index) == '"' || tag.charAt(index) == '\'')) {
                    char quote = tag.charAt(index++);
                    while (index < tag.length() && tag.charAt(index) != quote) index++;
                    if (index < tag.length()) index++;
                } else {
                    while (index < tag.length()
                            && !Character.isWhitespace(tag.charAt(index))
                            && tag.charAt(index) != '>') index++;
                }
            }
        }
        return false;
    }
}
