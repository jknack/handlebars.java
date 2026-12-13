/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.precompile;

import static java.util.Objects.requireNonNull;

import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.Helper;
import dev.handlebarsjava.TemplateLoader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The {@code precompile} helper: renders a named template as Handlebars.js precompiled JavaScript.
 *
 * <pre>{@code
 * <script>{{precompile "users/profile"}}</script>
 * <script>var spec = {{precompile "users/profile" wrapper="none" strict=true}};</script>
 * }</pre>
 *
 * <p>The {@code wrapper} hash selects the output shape:
 *
 * <ul>
 *   <li>{@code default}: registers {@code Handlebars.templates['name']}, to be used with {@code handlebars.runtime.js};
 *   <li>{@code none}: the bare template specification, to be passed to {@code Handlebars.template(...)}.
 * </ul>
 *
 * <p>Set {@code includePartials=true} to recursively precompile statically named partials and register them in
 * {@code Handlebars.partials}. This option requires the default wrapper; dynamic partial names cannot be bundled.
 *
 * <p>Handlebars.js compile options such as {@code strict}, {@code assumeObjects}, {@code noEscape},
 * {@code compat}, {@code knownHelpersOnly}, {@code data}, {@code explicitPartialContext}, {@code ignoreStandalone}
 * and {@code preventIndent} are passed through. The output is not HTML-escaped.
 *
 * <pre>{@code
 * Handlebars.builder().withHelpers(new PrecompileHelper(loader, RhinoPrecompiler.fromPath(handlebarsJs)));
 * }</pre>
 */
@Helper.Provider
public class PrecompileHelper {

    private final TemplateLoader loader;
    private final JsPrecompiler precompiler;

    /**
     * Creates a precompile helper provider.
     *
     * @param loader template loader used to resolve template sources by name
     * @param precompiler JavaScript precompiler running {@code Handlebars.precompile}
     */
    public PrecompileHelper(TemplateLoader loader, JsPrecompiler precompiler) {
        this.loader = requireNonNull(loader, "The template loader is required.");
        this.precompiler = requireNonNull(precompiler, "The JavaScript precompiler is required.");
    }

    /**
     * Loads and precompiles the named template to JavaScript, returning an unescaped {@link Handlebars.SafeString}.
     *
     * @param name logical template name passed to the {@link TemplateLoader}
     * @param wrapper output wrapper style: {@code "default"} or {@code "none"}
     * @param strict optional {@code strict} compiler flag passed to handlebars.js
     * @param assumeObjects optional {@code assumeObjects} compiler flag passed to handlebars.js
     * @param noEscape optional {@code noEscape} compiler flag passed to handlebars.js
     * @param compat optional {@code compat} compiler flag passed to handlebars.js
     * @param knownHelpersOnly optional {@code knownHelpersOnly} compiler flag passed to handlebars.js
     * @return {@link Handlebars.SafeString} containing the generated JavaScript
     */
    public Object precompile(
            String name,
            @Nullable String wrapper,
            @Nullable Boolean strict,
            @Nullable Boolean assumeObjects,
            @Nullable Boolean noEscape,
            @Nullable Boolean compat,
            @Nullable Boolean knownHelpersOnly) {
        return precompile(name, wrapper, strict, assumeObjects, noEscape, compat, knownHelpersOnly, null);
    }

    /**
     * Loads and precompiles the named template to JavaScript, returning an unescaped {@link Handlebars.SafeString}.
     *
     * @param name logical template name passed to the {@link TemplateLoader}
     * @param wrapper output wrapper style: {@code "default"} or {@code "none"} (defaults to {@code "default"})
     * @param strict optional {@code strict} compiler flag passed to handlebars.js
     * @param assumeObjects optional {@code assumeObjects} compiler flag passed to handlebars.js
     * @param noEscape optional {@code noEscape} compiler flag passed to handlebars.js
     * @param compat optional {@code compat} compiler flag passed to handlebars.js
     * @param knownHelpersOnly optional {@code knownHelpersOnly} compiler flag passed to handlebars.js
     * @param includePartials whether to recursively precompile and register statically named partials
     * @return {@link Handlebars.SafeString} containing the generated JavaScript
     */
    public Object precompile(
            String name,
            @Helper.Hash("wrapper") @Nullable String wrapper,
            @Helper.Hash("strict") @Nullable Boolean strict,
            @Helper.Hash("assumeObjects") @Nullable Boolean assumeObjects,
            @Helper.Hash("noEscape") @Nullable Boolean noEscape,
            @Helper.Hash("compat") @Nullable Boolean compat,
            @Helper.Hash("knownHelpersOnly") @Nullable Boolean knownHelpersOnly,
            @Helper.Hash("includePartials") @Nullable Boolean includePartials) {
        return precompile(
                name,
                wrapper,
                strict,
                assumeObjects,
                noEscape,
                compat,
                knownHelpersOnly,
                includePartials,
                null,
                null,
                null,
                null);
    }

    /**
     * Loads and precompiles the named template to JavaScript, returning an unescaped {@link Handlebars.SafeString}.
     *
     * @param name logical template name passed to the {@link TemplateLoader}
     * @param wrapper output wrapper style: {@code "default"} or {@code "none"} (defaults to {@code "default"})
     * @param strict optional {@code strict} compiler flag passed to handlebars.js
     * @param assumeObjects optional {@code assumeObjects} compiler flag passed to handlebars.js
     * @param noEscape optional {@code noEscape} compiler flag passed to handlebars.js
     * @param compat optional {@code compat} compiler flag passed to handlebars.js
     * @param knownHelpersOnly optional {@code knownHelpersOnly} compiler flag passed to handlebars.js
     * @param includePartials whether to recursively precompile and register statically named partials
     * @param data optional {@code data} compiler flag passed to handlebars.js
     * @param explicitPartialContext optional {@code explicitPartialContext} compiler flag passed to handlebars.js
     * @param ignoreStandalone optional {@code ignoreStandalone} compiler flag passed to handlebars.js
     * @param preventIndent optional {@code preventIndent} compiler flag passed to handlebars.js
     * @return {@link Handlebars.SafeString} containing the generated JavaScript
     */
    @Helper.Method("precompile")
    public Object precompile(
            String name,
            @Helper.Hash("wrapper") @Nullable String wrapper,
            @Helper.Hash("strict") @Nullable Boolean strict,
            @Helper.Hash("assumeObjects") @Nullable Boolean assumeObjects,
            @Helper.Hash("noEscape") @Nullable Boolean noEscape,
            @Helper.Hash("compat") @Nullable Boolean compat,
            @Helper.Hash("knownHelpersOnly") @Nullable Boolean knownHelpersOnly,
            @Helper.Hash("includePartials") @Nullable Boolean includePartials,
            @Helper.Hash("data") @Nullable Boolean data,
            @Helper.Hash("explicitPartialContext") @Nullable Boolean explicitPartialContext,
            @Helper.Hash("ignoreStandalone") @Nullable Boolean ignoreStandalone,
            @Helper.Hash("preventIndent") @Nullable Boolean preventIndent) {
        requireNonNull(name, "A template name is required.");
        var style = wrapper == null || wrapper.isEmpty() ? "default" : wrapper;
        if (!style.equals("default") && !style.equals("none")) {
            throw new IllegalArgumentException("Unknown wrapper '" + style + "', expected default or none");
        }
        var bundlePartials = Boolean.TRUE.equals(includePartials);
        if (bundlePartials && style.equals("none")) {
            throw new IllegalArgumentException("includePartials=true requires the default wrapper");
        }
        var bundle = loadSources(name, bundlePartials);
        var sources = bundle.sources();
        var options = new LinkedHashMap<String, Object>();
        put(options, "strict", strict);
        put(options, "assumeObjects", assumeObjects);
        put(options, "noEscape", noEscape);
        put(options, "compat", compat);
        put(options, "knownHelpersOnly", knownHelpersOnly);
        put(options, "data", data);
        put(options, "explicitPartialContext", explicitPartialContext);
        put(options, "ignoreStandalone", ignoreStandalone);
        put(options, "preventIndent", preventIndent);
        var specs = new LinkedHashMap<String, String>();
        sources.forEach((templateName, source) -> {
            try {
                specs.put(templateName, safeSpec(precompiler.precompile(source, options)));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(
                        "Cannot precompile template '" + templateName + "': " + e.getMessage(), e);
            }
        });
        if (style.equals("none")) {
            return new Handlebars.SafeString(specs.get(name));
        }
        var js = new StringBuilder("(function() {\n")
                .append(
                        "  var template = Handlebars.template, templates = Handlebars.templates = Handlebars.templates || {};");
        if (bundlePartials) {
            js.append("\n  var partials = Handlebars.partials = Handlebars.partials || {};");
            specs.forEach((templateName, spec) -> {
                if (bundle.partials().contains(templateName)) {
                    js.append("\n  partials[")
                            .append(quote(templateName))
                            .append("] = template(")
                            .append(spec)
                            .append(");");
                }
            });
        }
        js.append("\n  templates[")
                .append(quote(name))
                .append("] = template(")
                .append(specs.get(name))
                .append(");\n})();");
        return new Handlebars.SafeString(js.toString());
    }

    private Bundle loadSources(String name, boolean includePartials) {
        var sources = new LinkedHashMap<String, String>();
        sources.put(name, load(name, null));
        if (!includePartials) {
            return new Bundle(sources, new LinkedHashSet<>());
        }
        var names = new ArrayList<>(partialNames(name, sources.get(name)));
        var partials = new LinkedHashSet<>(names);
        var parents = new LinkedHashMap<String, String>();
        names.forEach(partialName -> parents.put(partialName, name));
        for (var i = 0; i < names.size(); i++) {
            var partialName = names.get(i);
            var source = sources.get(partialName);
            if (source == null) {
                source = load(partialName, parents.get(partialName));
                sources.put(partialName, source);
            }
            for (var nested : partialNames(partialName, source)) {
                if (partials.add(nested)) {
                    names.add(nested);
                    parents.put(nested, partialName);
                }
            }
        }
        return new Bundle(sources, partials);
    }

    private List<String> partialNames(String templateName, String source) {
        try {
            return precompiler.partialNames(source);
        } catch (IllegalArgumentException | UnsupportedOperationException e) {
            throw new IllegalArgumentException(
                    "Cannot discover partials in template '" + templateName + "': " + e.getMessage(), e);
        }
    }

    private String load(String name, @Nullable String referencedBy) {
        String source;
        try {
            source = loader.load(name);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot load template '" + name + "'", e);
        }
        if (source == null) {
            throw new IllegalArgumentException(
                    referencedBy == null
                            ? "Template not found: " + name
                            : "Partial not found: " + name + " (referenced by " + referencedBy + ")");
        }
        return source;
    }

    private static String safeSpec(String spec) {
        // Template text ends up in JS string literals, where these sequences are valid escapes and harmless in HTML.
        return spec.replace("</", "<\\/").replace("<!--", "<\\!--");
    }

    private record Bundle(LinkedHashMap<String, String> sources, LinkedHashSet<String> partials) {}

    private static void put(LinkedHashMap<String, Object> options, String name, @Nullable Boolean value) {
        if (value != null) {
            options.put(name, value);
        }
    }

    /** A JavaScript string literal that is safe inside an inline {@code <script>}. */
    private static String quote(String value) {
        var out = new StringBuilder("'");
        for (var i = 0; i < value.length(); i++) {
            var c = value.charAt(i);
            switch (c) {
                case '\'' -> out.append("\\'");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '<', '>', '&', '\u2028', '\u2029' -> out.append(String.format("\\u%04x", (int) c));
                default -> out.append(c);
            }
        }
        return out.append('\'').toString();
    }
}
