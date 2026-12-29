/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.internal.compiler;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

public class LexicalScope {
    private final Map<String, AtomicInteger> variableCounters;
    private final Set<String> usedNames;
    private final Map<String, String> expressionCache = new HashMap<>();
    private final Map<String, String> reusableNames = new HashMap<>();

    private static final Set<String> JAVA_KEYWORDS = Set.of(
            "abstract",
            "continue",
            "for",
            "new",
            "switch",
            "assert",
            "default",
            "goto",
            "package",
            "synchronized",
            "boolean",
            "do",
            "if",
            "private",
            "this",
            "break",
            "double",
            "implements",
            "protected",
            "throw",
            "byte",
            "else",
            "import",
            "public",
            "throws",
            "case",
            "enum",
            "instanceof",
            "return",
            "transient",
            "catch",
            "extends",
            "int",
            "short",
            "try",
            "char",
            "final",
            "interface",
            "static",
            "void",
            "class",
            "finally",
            "long",
            "strictfp",
            "volatile",
            "const",
            "float",
            "native",
            "super",
            "while",
            "var",
            "record",
            "yield",
            "true",
            "false",
            "null");

    public LexicalScope() {
        variableCounters = new HashMap<>();
        usedNames = new HashSet<>(Set.of("depth0", "context"));
        variableCounters.put("depth0", new AtomicInteger(1));
        variableCounters.put("context", new AtomicInteger(1));
    }

    /** Shares Java local names with the containing scope, but not expression caches. */
    LexicalScope(LexicalScope containingScope) {
        variableCounters = containingScope.variableCounters;
        usedNames = containingScope.usedNames;
    }

    public String generateStaticName(String name) {
        return allocateName(name, true);
    }

    public String generateName(String parentVarName, String rawSegment) {
        var cleanSegment = sanitize(rawSegment);
        if (cleanSegment.matches("\\d+")) cleanSegment = "item";
        if (cleanSegment.isEmpty()) cleanSegment = "val";

        String proposedName;
        if (parentVarName == null || parentVarName.isEmpty() || parentVarName.equals("depth0")) {
            proposedName = toCamelCase(cleanSegment);
        } else {
            proposedName = parentVarName + capitalize(cleanSegment);
        }

        if (JAVA_KEYWORDS.contains(proposedName)) {
            proposedName += "Prop";
        }

        return allocateName(proposedName, false);
    }

    private String allocateName(String base, boolean numbered) {
        var counter = variableCounters.computeIfAbsent(base, ignored -> new AtomicInteger());
        String candidate;
        do {
            int count = counter.getAndIncrement();
            candidate = count == 0 && !numbered ? base : base + count;
        } while (!usedNames.add(candidate));
        return candidate;
    }

    public String generateReusableName(String rawSegment) {
        return reusableNames.computeIfAbsent(rawSegment, name -> generateName(null, name));
    }

    public boolean isCached(String astPath) {
        return expressionCache.containsKey(astPath);
    }

    public String getCachedVariable(String astPath) {
        return expressionCache.get(astPath);
    }

    public void cacheVariable(String astPath, String javaVariableName) {
        expressionCache.put(astPath, javaVariableName);
    }

    private String sanitize(String input) {
        var safe = input.replaceAll("[^a-zA-Z0-9_]", "");
        if (safe.isEmpty()) {
            safe = "variable";
        } else if (Character.isDigit(safe.charAt(0))) {
            safe = "a" + safe;
        }
        return safe;
    }

    private String toCamelCase(String input) {
        if (input.isEmpty()) return input;
        return Character.toLowerCase(input.charAt(0)) + input.substring(1);
    }

    private String capitalize(String input) {
        if (input.isEmpty()) return input;
        return Character.toUpperCase(input.charAt(0)) + input.substring(1);
    }
}
