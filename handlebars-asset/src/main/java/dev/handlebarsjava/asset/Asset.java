/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.asset;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A resolved asset and its related resources.
 * @param path asset URL
 * @param css stylesheet URLs
 * @param preloads static dependency URLs
 * @param integrity optional integrity metadata for the primary asset
 * @param module whether the script is an ES module
 */
public record Asset(
        String path,
        List<String> css,
        List<String> preloads,
        @Nullable String integrity,
        boolean module) {
    /** Copies resource lists to make the value immutable. */
    public Asset {
        Objects.requireNonNull(path, "path");
        css = List.copyOf(css);
        preloads = List.copyOf(preloads);
    }
}
