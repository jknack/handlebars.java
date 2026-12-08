/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.compiler;

/** A model or helper type is not yet available in the current annotation-processing round. */
public class UnresolvedTypeException extends IllegalArgumentException {
    /**
     * Qualified name of the unresolved model or helper type.
     *
     * @serial
     */
    private final String typeName;

    /**
     * Creates an exception indicating that {@code typeName} could not yet be resolved.
     *
     * @param typeName qualified Java type name
     */
    public UnresolvedTypeException(String typeName) {
        super("Cannot resolve type '" + typeName + "'. Ensure its source or dependency is available to javac.");
        this.typeName = typeName;
    }

    /**
     * Returns the qualified name of the unresolved type.
     *
     * @return qualified Java type name
     */
    public String typeName() {
        return typeName;
    }
}
