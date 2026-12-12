/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.helper;

import static java.util.Objects.requireNonNull;

import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.Helper;
import dev.handlebarsjava.Options;
import dev.handlebarsjava.TemplateLoader;
import java.io.IOException;

/**
 * The {@code embedded} helper: embeds a template's source in a {@code <script type="text/x-handlebars">} tag, so it
 * can be compiled in the browser.
 *
 * <pre>{@code
 * {{embedded "user/profile"}}
 * {{embedded "user/profile" "my-id"}}
 * }</pre>
 *
 * <p>The script id defaults to the template name with {@code /} and {@code .} replaced by {@code -}. The output is not
 * HTML-escaped.
 *
 * <pre>{@code
 * Handlebars.builder().withHelper(new EmbeddedHelpers(loader));
 * }</pre>
 */
@Helper.Provider
public class EmbeddedHelpers {

    private final TemplateLoader loader;

    /**
     * Creates an embedded helper provider.
     *
     * @param loader template loader used to resolve template sources by name
     */
    public EmbeddedHelpers(TemplateLoader loader) {
        this.loader = requireNonNull(loader, "The template loader is required.");
    }

    /**
     * Renders the named template's source inside a script tag.
     *
     * @param path logical template name passed to the {@link TemplateLoader}
     * @param options the helper options; an optional first extra argument sets the script id
     * @return {@link Handlebars.SafeString} containing the script tag
     */
    @Helper.Method("embedded")
    public Object embedded(String path, Options options) {
        if (path == null || path.isEmpty()) {
            throw new IllegalArgumentException("found '" + path + "', expected 'partial's name'");
        }
        String content;
        try {
            content = loader.load(path);
        } catch (IOException e) {
            throw Handlebars.Utils.sneakyThrow(e);
        }
        if (content == null) {
            throw new IllegalArgumentException("Template not found: " + path);
        }
        var defaultId = path.replace('/', '-').replace('.', '-');
        Object id = options.arguments != null && options.arguments.length > 1 ? options.arguments[1] : null;
        var scriptId = id == null ? defaultId : id.toString();
        var script = new StringBuilder()
                .append("<script id=\"")
                .append(escapeAttribute(scriptId))
                .append("\" type=\"text/x-handlebars\">\n")
                .append(content)
                .append("\n</script>");
        return new Handlebars.SafeString(script);
    }

    private static String escapeAttribute(String value) {
        return value.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;");
    }
}
