/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import java.util.Collection;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Resolves compiled or runtime-loaded {@link ExecutableTemplate} instances by logical name.
 */
public interface TemplateRegistry {
    /**
     * Resolves a template by its logical name, returning {@code null} if it is not present.
     *
     * @param name the logical template name
     * @return the executable template, or {@code null} if not found
     */
    @Nullable
    ExecutableTemplate<?> getTemplate(String name);

    /**
     * Helper provider types whose instance methods are called by this registry's templates. Handlebars builders
     * require a {@link HelperFactory}, or a public no-argument constructor, for each of them. Providers that are
     * known but not used by any template are not listed.
     *
     * @return the helper provider classes referenced by this registry
     */
    default Collection<Class<?>> helperProviders() {
        return List.of();
    }
}
