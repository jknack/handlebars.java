/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.precompile;

import static java.util.Objects.requireNonNull;

import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.Helper;
import dev.handlebarsjava.runtime.TemplateLoader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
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
 * <p>The {@code strict}, {@code assumeObjects}, {@code noEscape}, {@code compat} and {@code knownHelpersOnly} hashes
 * are given to handlebars.js as compile options. The output is not HTML-escaped.
 *
 * <pre>{@code
 * Handlebars.builder().withHelper(new PrecompileHelpers(loader, RhinoPrecompiler.fromPath(handlebarsJs)));
 * }</pre>
 */
@Helper.Provider
public class PrecompileHelpers {

    private final TemplateLoader loader;
    private final JsPrecompiler precompiler;

    /**
     * Creates a precompile helper provider.
     *
     * @param loader template loader used to resolve template sources by name
     * @param precompiler JavaScript precompiler running {@code Handlebars.precompile}
     */
    public PrecompileHelpers(TemplateLoader loader, JsPrecompiler precompiler) {
        this.loader = requireNonNull(loader, "The template loader is required.");
        this.precompiler = requireNonNull(precompiler, "The JavaScript precompiler is required.");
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
            @Helper.Hash("knownHelpersOnly") @Nullable Boolean knownHelpersOnly) {
        requireNonNull(name, "A template name is required.");
        var style = wrapper == null || wrapper.isEmpty() ? "default" : wrapper;
        if (!style.equals("default") && !style.equals("none")) {
            throw new IllegalArgumentException("Unknown wrapper '" + style + "', expected default or none");
        }
        String source;
        try {
            source = loader.load(name);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (source == null) {
            throw new IllegalArgumentException("Template not found: " + name);
        }
        var options = new LinkedHashMap<String, Object>();
        put(options, "strict", strict);
        put(options, "assumeObjects", assumeObjects);
        put(options, "noEscape", noEscape);
        put(options, "compat", compat);
        put(options, "knownHelpersOnly", knownHelpersOnly);
        // Template text ends up in JS string literals, where these sequences are valid escapes and harmless in HTML.
        var spec = precompiler.precompile(source, options).replace("</", "<\\/").replace("<!--", "<\\!--");
        return new Handlebars.SafeString(
                switch (style) {
                    case "none" -> spec;
                    default ->
                        "(function() {\n"
                                + "  var template = Handlebars.template, templates = Handlebars.templates = Handlebars.templates || {};\n"
                                + "  templates[" + quote(name) + "] = template(" + spec + ");\n"
                                + "})();";
                });
    }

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
