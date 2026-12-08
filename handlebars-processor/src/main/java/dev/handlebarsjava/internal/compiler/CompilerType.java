/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.internal.compiler;

import com.palantir.javapoet.TypeName;
import java.util.List;

/** Type information used by source generation, independent of class loading. */
public interface CompilerType {
    record Accessor(String name, boolean method, CompilerType owner, CompilerType type, Boolean nullable) {}

    TypeName typeName();

    boolean isPrimitive();

    boolean isArray();

    CompilerType componentType();

    boolean isAssignableTo(String qualifiedName);

    boolean isAssignableTo(CompilerType target);

    CompilerType iterableType();

    Accessor accessor(String property);

    /** Returns the value type when this is a {@code java.util.Optional<T>}, otherwise {@code null}. */
    default @org.jspecify.annotations.Nullable CompilerType optionalValue() {
        return null;
    }

    List<CompilerHelper> helpers();

    default boolean is(String name) {
        return typeName().toString().equals(name);
    }
}
