/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.fixtures;

import dev.handlebarsjava.AotHelperBindingTest.MethodHelpers;
import org.jspecify.annotations.Nullable;

public final class NullableHelperContext {
    public final @Nullable MethodHelpers helper;

    public NullableHelperContext(@Nullable MethodHelpers helper) {
        this.helper = helper;
    }
}
