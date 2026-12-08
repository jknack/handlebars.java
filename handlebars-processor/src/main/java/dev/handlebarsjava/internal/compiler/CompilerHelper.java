/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.internal.compiler;

import java.util.List;

public record CompilerHelper(
        String helperName,
        CompilerType sourceType,
        String methodName,
        CompilerType returnType,
        Boolean nullable,
        String enumConstant,
        boolean isBlockHelper,
        boolean isStatic,
        List<Parameter> parameters) {
    public enum Role {
        OPTIONS,
        CONTEXT,
        FN,
        INVERSE,
        ARGUMENT
    }

    public record Parameter(Role role, CompilerType type, int positionalIndex, String name) {
        public boolean isPositional() {
            return positionalIndex >= 0;
        }
    }
}
