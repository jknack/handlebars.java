/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.asset;

/** Behavior when an asset is absent from a manifest. */
public enum MissingAssetPolicy {
    /** Throw an exception. */
    THROW,
    /** Use the logical path as the asset path. */
    PASSTHROUGH
}
