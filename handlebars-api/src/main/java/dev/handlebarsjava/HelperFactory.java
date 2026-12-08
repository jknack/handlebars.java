/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import java.lang.reflect.InvocationTargetException;

/**
 * Creates helper provider instances, bridging to dependency-injection containers.
 *
 * <p>Instances are requested at most once per provider type for each render, so the factory decides the lifecycle
 * (singleton, per-request, ...).
 */
@FunctionalInterface
public interface HelperFactory {

    /** Default factory: invokes the public no-argument constructor. */
    HelperFactory DEFAULT = new HelperFactory() {
        @Override
        public <T> T create(Class<T> type) {
            try {
                return type.getConstructor().newInstance();
            } catch (InvocationTargetException e) {
                throw Handlebars.Utils.sneakyThrow(e.getCause());
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(
                        "Could not instantiate helper provider " + type.getName()
                                + ": a public no-argument constructor is required",
                        e);
            }
        }
    };

    /**
     * Returns an instance of the requested helper provider class.
     *
     * @param <T> the helper provider type
     * @param type the helper provider class
     * @return an instance of {@code type}
     */
    <T> T create(Class<T> type);
}
