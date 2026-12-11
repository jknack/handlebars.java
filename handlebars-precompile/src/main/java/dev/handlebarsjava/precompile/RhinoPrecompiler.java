/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.precompile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.RhinoException;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;

/**
 * A {@link JsPrecompiler} that runs a user supplied handlebars.js on <a href="https://github.com/mozilla/rhino">Rhino</a>.
 *
 * <pre>{@code
 * var precompiler = RhinoPrecompiler.fromPath(Path.of("handlebars.min.js"));
 * var spec = precompiler.precompile("Hello {{name}}!");
 * }</pre>
 *
 * <p>Use the full {@code handlebars.js} build, not {@code handlebars.runtime.js}: only the full build has the compiler.
 * Templates are untrusted input as far as the engine is concerned, so the script scope is created with {@link
 * Context#initSafeStandardObjects()}: it has no access to Java classes. Rhino runs in interpreted mode, which avoids
 * bytecode size limits and works the same on any JVM.
 */
public final class RhinoPrecompiler implements JsPrecompiler {

    private final ScriptableObject scope;
    private final Function precompile;
    private final @Nullable Function parse;
    private final Scriptable handlebars;

    /**
     * Evaluates the given {@code handlebars.js} source and binds {@code Handlebars.precompile}.
     *
     * @param handlebarsJs full {@code handlebars.js} compiler script source
     * @throws IllegalArgumentException if evaluating the script fails or {@code Handlebars.precompile} is missing
     */
    public RhinoPrecompiler(String handlebarsJs) {
        Objects.requireNonNull(handlebarsJs, "handlebars.js source");
        try (var context = enter()) {
            this.scope = context.initSafeStandardObjects();
            context.evaluateString(scope, handlebarsJs, "handlebars.js", 1, null);
            if (!(ScriptableObject.getProperty(scope, "Handlebars") instanceof Scriptable hbs)
                    || !(ScriptableObject.getProperty(hbs, "precompile") instanceof Function fn)) {
                throw new IllegalArgumentException(
                        "Not a full handlebars.js build: Handlebars.precompile is not defined");
            }
            this.handlebars = hbs;
            this.precompile = fn;
            this.parse = ScriptableObject.getProperty(hbs, "parse") instanceof Function parser ? parser : null;
        } catch (RhinoException e) {
            throw new IllegalArgumentException("Cannot evaluate handlebars.js: " + e.details(), e);
        }
    }

    /**
     * Reads a UTF-8 {@code handlebars.js} file from disk and creates a precompiler.
     *
     * @param path path to the {@code handlebars.js} file
     * @return precompiler initialized from {@code path}
     * @throws UncheckedIOException if reading the file fails
     */
    public static RhinoPrecompiler fromPath(Path path) {
        try {
            return new RhinoPrecompiler(Files.readString(Objects.requireNonNull(path, "Path"), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Reads a UTF-8 {@code handlebars.js} classpath resource and creates a precompiler.
     *
     * @param classLoader class loader used to locate the resource
     * @param resource classpath resource path
     * @return precompiler initialized from the resource
     * @throws IllegalArgumentException if the resource cannot be found
     * @throws UncheckedIOException if reading the resource fails
     */
    public static RhinoPrecompiler fromResource(ClassLoader classLoader, String resource) {
        Objects.requireNonNull(classLoader, "Class loader");
        Objects.requireNonNull(resource, "Resource");
        try (var input = classLoader.getResourceAsStream(resource)) {
            if (input == null) {
                throw new IllegalArgumentException("Resource not found: " + resource);
            }
            return new RhinoPrecompiler(new String(input.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // A Rhino scope is not safe for concurrent writes and handlebars.js keeps internal state.
    @Override
    public synchronized String precompile(String template, Map<String, Object> options) {
        Objects.requireNonNull(template, "Template");
        Objects.requireNonNull(options, "Options");
        try (var context = enter()) {
            var jsOptions = context.newObject(scope);
            options.forEach(
                    (name, value) -> ScriptableObject.putProperty(jsOptions, name, Context.javaToJS(value, scope)));
            var result = precompile.call(context, scope, handlebars, new Object[] {template, jsOptions});
            return Context.toString(result);
        } catch (RhinoException e) {
            throw new IllegalArgumentException(e.details(), e);
        }
    }

    @Override
    public synchronized List<String> partialNames(String template) {
        Objects.requireNonNull(template, "Template");
        if (parse == null) {
            throw new UnsupportedOperationException("Handlebars.parse is not available in this handlebars.js build");
        }
        try (var context = enter()) {
            var ast = parse.call(context, scope, handlebars, new Object[] {template});
            var names = new LinkedHashSet<String>();
            var seen = Collections.newSetFromMap(new IdentityHashMap<Scriptable, Boolean>());
            collectPartialNames(ast, names, seen);
            return List.copyOf(names);
        } catch (RhinoException e) {
            throw new IllegalArgumentException(e.details(), e);
        }
    }

    private static void collectPartialNames(Object value, Set<String> names, Set<Scriptable> seen) {
        if (!(value instanceof Scriptable node) || !seen.add(node)) {
            return;
        }
        var type = ScriptableObject.getProperty(node, "type");
        if ("PartialStatement".equals(type) || "PartialBlockStatement".equals(type)) {
            var name = ScriptableObject.getProperty(node, "name");
            if (!(name instanceof Scriptable nameNode)) {
                throw new IllegalArgumentException("Cannot determine partial name from Handlebars AST (missing name)");
            }
            var nameType = ScriptableObject.getProperty(nameNode, "type");
            var property = "StringLiteral".equals(nameType) ? "value" : "original";
            if (!"StringLiteral".equals(nameType) && !"PathExpression".equals(nameType)) {
                throw new IllegalArgumentException(
                        "Cannot bundle dynamic partial reference (name expression type: " + nameType + ")");
            }
            var partialName = ScriptableObject.getProperty(nameNode, property);
            if (!(partialName instanceof CharSequence)) {
                throw new IllegalArgumentException(
                        "Cannot determine partial name from Handlebars AST (name expression type: " + nameType + ")");
            }
            names.add(partialName.toString());
        }
        for (var id : node.getIds()) {
            var child = id instanceof Number index ? node.get(index.intValue(), node) : node.get(id.toString(), node);
            collectPartialNames(child, names, seen);
        }
    }

    private static Context enter() {
        var context = Context.enter();
        context.setOptimizationLevel(-1);
        context.setLanguageVersion(Context.VERSION_ES6);
        return context;
    }
}
