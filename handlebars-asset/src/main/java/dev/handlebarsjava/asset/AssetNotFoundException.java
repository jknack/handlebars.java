/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.asset;

import java.util.NoSuchElementException;
import org.jspecify.annotations.Nullable;

/** Indicates that a logical asset could not be resolved. */
public class AssetNotFoundException extends NoSuchElementException {
    /**
     * Creates an exception for a missing asset.
     * @param path missing logical path, or {@code null} if no path was supplied
     */
    public AssetNotFoundException(@Nullable String path) {
        super("Asset not found: " + path);
    }
}
