/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.jackson;

import static java.util.Objects.requireNonNull;

import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.Helper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.SerializableString;
import tools.jackson.core.io.CharacterEscapes;
import tools.jackson.core.util.DefaultIndenter;
import tools.jackson.core.util.DefaultPrettyPrinter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * The {@code json} helper, backed by Jackson 3.
 *
 * <pre>{@code
 * {{json model}}
 * {{json model default="{}"}}
 * {{json model view="foo.MyView"}}
 * {{json model htmlSafe=false}}
 * {{json model pretty=true}}
 * {{#each (parseJson payload)}}...{{/each}}
 * {{jsonPath model "/user/name"}}
 * {{#each (jsonKeys model)}}{{this}}{{/each}}
 * }</pre>
 *
 * <p>The provider works as is: without registration, the engine creates it with a default {@link
 * ObjectMapper}. To share the application's mapper, register an instance:
 *
 * <pre>{@code
 * Handlebars.builder().withHelper(new JsonHelpers(objectMapper));
 * }</pre>
 *
 * <p>A {@code null} model renders the {@code default} option, or an empty string. The engine does not HTML-escape the
 * output; instead, {@code < > & '} inside JSON strings are unicode-escaped by default, so it is safe to embed in HTML.
 * Use {@code htmlSafe=false} to disable it.
 */
@Helper.Provider
public class JsonHelpers {

    /** Two-space indentation with {@code \n} regardless of platform, so output is identical on Windows. */
    private static final DefaultIndenter PRETTY_INDENTER = new DefaultIndenter("  ", "\n");

    /** Escapes {@code < > & '} as unicode escapes, so the JSON can be embedded in HTML. */
    @SuppressWarnings("serial")
    private static final class HtmlEscapes extends CharacterEscapes {
        private static final HtmlEscapes INSTANCE = new HtmlEscapes();

        private final int[] escapeTable = CharacterEscapes.standardAsciiEscapesForJSON();

        private HtmlEscapes() {
            escapeTable['<'] = CharacterEscapes.ESCAPE_STANDARD;
            escapeTable['>'] = CharacterEscapes.ESCAPE_STANDARD;
            escapeTable['&'] = CharacterEscapes.ESCAPE_STANDARD;
            escapeTable['\''] = CharacterEscapes.ESCAPE_STANDARD;
        }

        @Override
        public int[] getEscapeCodesForAscii() {
            return escapeTable;
        }

        @Override
        public @Nullable SerializableString getEscapeSequence(int ch) {
            return null;
        }
    }

    private final Map<String, Class<?>> aliases = new ConcurrentHashMap<>();
    private final ObjectMapper mapper;

    /** Creates a helper provider backed by a default {@link ObjectMapper}. */
    public JsonHelpers() {
        this(JsonMapper.builder().build());
    }

    /**
     * Creates a helper provider backed by the given mapper.
     *
     * @param objectMapper Jackson mapper used to serialize and inspect values
     */
    public JsonHelpers(ObjectMapper objectMapper) {
        this.mapper = requireNonNull(objectMapper, "The object mapper is required.");
    }

    /**
     * Serializes a model value to JSON as a {@link Handlebars.SafeString}. A {@code null} value renders
     * {@code defaultValue}, or an empty string when omitted.
     *
     * @param value value to serialize, or {@code null}
     * @param defaultValue fallback text rendered when {@code value} is {@code null}
     * @param view optional Jackson view class name or registered alias
     * @param htmlSafe whether to unicode-escape {@code <}, {@code >}, {@code &}, and {@code '}; defaults to {@code true}
     * @param pretty whether to pretty-print JSON output; defaults to {@code false}
     * @return {@link Handlebars.SafeString} containing the rendered JSON
     */
    @Helper.Method("json")
    public Object json(
            @Nullable Object value,
            @Helper.Hash("default") @Nullable Object defaultValue,
            @Helper.Hash("view") @Nullable String view,
            @Helper.Hash("htmlSafe") @Nullable Boolean htmlSafe,
            @Helper.Hash("pretty") @Nullable Boolean pretty) {
        if (value == null) {
            return new Handlebars.SafeString(defaultValue == null ? "" : defaultValue.toString());
        }
        var writer = view == null || view.isEmpty() ? mapper.writer() : mapper.writerWithView(viewClass(view));
        if (Boolean.TRUE.equals(pretty)) {
            writer = writer.with(new DefaultPrettyPrinter().withObjectIndenter(PRETTY_INDENTER));
        }
        if (!Boolean.FALSE.equals(htmlSafe)) {
            writer = writer.with(HtmlEscapes.INSTANCE);
        }
        return new Handlebars.SafeString(writer.writeValueAsString(value));
    }

    /**
     * Parses a JSON string into maps, lists, and scalars so templates can navigate it. Blank or {@code null} input
     * yields {@code null}.
     *
     * @param value JSON string value, or {@code null}
     * @return parsed Java object graph, or {@code null} when input is {@code null} or blank
     */
    @Helper.Method("parseJson")
    public @Nullable Object parseJson(@Nullable Object value) {
        if (value == null) {
            return null;
        }
        var text = value.toString();
        return text.isBlank() ? null : mapper.readValue(text, Object.class);
    }

    /**
     * Extracts a value using a JSON pointer (for example {@code /user/name}). The model may be a JSON string or any
     * serializable value.
     *
     * @param value JSON string or serializable model object
     * @param pointer RFC 6901 JSON pointer expression
     * @return matched value converted to a Java object, or {@code null} when the pointer does not match
     */
    @Helper.Method("jsonPath")
    public @Nullable Object jsonPath(@Nullable Object value, String pointer) {
        var node = node(value).at(requireNonNull(pointer, "A JSON pointer is required."));
        return node.isMissingNode() ? null : mapper.treeToValue(node, Object.class);
    }

    /**
     * Returns the property names of a JSON object or the zero-based string indexes of an array.
     *
     * @param value JSON string or serializable model object
     * @return property names or array index strings, or an empty list for other values
     */
    @Helper.Method("jsonKeys")
    public List<String> jsonKeys(@Nullable Object value) {
        var keys = new ArrayList<String>();
        var node = node(value);
        if (node.isObject()) {
            node.propertyNames().forEach(keys::add);
        } else if (node.isArray()) {
            for (var i = 0; i < node.size(); i++) {
                keys.add(Integer.toString(i));
            }
        }
        return keys;
    }

    private JsonNode node(@Nullable Object value) {
        if (value instanceof CharSequence text) {
            return mapper.readTree(text.toString());
        }
        return mapper.valueToTree(value);
    }

    /**
     * Registers a short alias for a Jackson view class so templates can pass {@code view="alias"}.
     *
     * @param alias view alias used in templates
     * @param viewClass Jackson view class
     * @return this helper instance
     */
    public JsonHelpers viewAlias(String alias, Class<?> viewClass) {
        aliases.put(requireNonNull(alias, "A view alias is required."), requireNonNull(viewClass, "A view class."));
        return this;
    }

    private Class<?> viewClass(String name) {
        var alias = aliases.get(name);
        if (alias != null) {
            return alias;
        }
        try {
            return Class.forName(name, false, classLoader());
        } catch (ClassNotFoundException | NoClassDefFoundError e) {
            throw Handlebars.Utils.sneakyThrow(e);
        }
    }

    private static ClassLoader classLoader() {
        var context = Thread.currentThread().getContextClassLoader();
        return context != null ? context : JsonHelpers.class.getClassLoader();
    }
}
