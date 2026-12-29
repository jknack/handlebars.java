/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import dev.handlebarsjava.lookup.PropertyLookup;
import java.time.Clock;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** Helper arguments and render-scoped block results; does not expose the output session. */
public class Options {
    private static final Object[] NO_ARG = new Object[0];

    /** The current context object for this helper or decorator invocation, or {@code null}. */
    public final @Nullable Object context;

    /** The helper or decorator name used in the template. */
    public final String name;

    /** Positional arguments passed to the helper or decorator. */
    public final Object @Nullable [] arguments;

    /** Named hash arguments passed to the helper or decorator. */
    public final Map<String, @Nullable Object> hash;

    /** Whether this invocation is a block helper ({@code {{#name}}...{{/name}}}). */
    public final boolean isBlockHelper;

    /*package*/ final RenderContext renderContext;

    /** The main block body, or {@link TemplateBlock#NOOP} for mustache/inline invocations. */
    public final TemplateBlock fn;

    /** The inverse ({@code {{else}}}) block body, or {@link TemplateBlock#NOOP} when absent. */
    public final TemplateBlock inverse;

    /**
     * Creates invocation options for a helper or decorator call.
     *
     * @param session the active render session
     * @param name the invoked helper or decorator name
     * @param context the current template context object, or {@code null}
     * @param arguments positional arguments, or {@code null} for none
     * @param hash named hash arguments, or {@code null} for an empty map
     * @param fn the main template block, or {@code null} for {@link TemplateBlock#NOOP}
     * @param inverse the inverse template block, or {@code null} for {@link TemplateBlock#NOOP}
     * @param isBlockHelper {@code true} for block helper invocations
     */
    public Options(
            RenderSession session,
            String name,
            @Nullable Object context,
            @Nullable Object @Nullable [] arguments,
            @Nullable Map<String, @Nullable Object> hash,
            @Nullable TemplateBlock fn,
            @Nullable TemplateBlock inverse,
            boolean isBlockHelper) {
        this.renderContext = (RenderContext) session;
        this.context = context;
        this.name = name;
        this.arguments = arguments == null ? NO_ARG : arguments;
        this.hash = hash == null ? Map.of() : hash;
        this.isBlockHelper = isBlockHelper;
        this.fn = fn == null ? TemplateBlock.NOOP : fn;
        this.inverse = inverse == null ? TemplateBlock.NOOP : inverse;
    }

    /**
     * Returns the positional argument at {@code index}, or {@code null} if missing or null.
     *
     * @param <T> the expected argument type
     * @param index zero-based argument index
     * @return the argument value, or {@code null}
     */
    public <T> @Nullable T argument(int index) {
        return argument(index, null);
    }

    /**
     * Returns the positional argument at {@code index}, or {@code defaultValue} if out of bounds
     * or {@code null}.
     *
     * @param <T> the expected argument type
     * @param index zero-based argument index
     * @param defaultValue fallback value when the argument is missing or {@code null}
     * @return the argument value or {@code defaultValue}
     */
    @SuppressWarnings("unchecked")
    public <T> @Nullable T argument(int index, @Nullable T defaultValue) {
        if (index < 0 || index >= arguments.length) {
            return defaultValue;
        }
        var val = arguments[index];
        return val != null ? (T) val : defaultValue;
    }

    /**
     * The locale of the current render, see {@link Renderer#locale}.
     *
     * @return the active locale
     */
    public Locale locale() {
        return renderContext.locale();
    }

    /**
     * Resolves a locale given in a template: a {@link Locale}, or text like {@code en}, {@code en_GB} or
     * {@code en-GB}, or a language tag with a script like {@code zh-Hant-TW}. A {@code null} or blank value gives {@link #locale()}.
     *
     * @param value a {@link Locale}, language tag string, or {@code null}
     * @return the resolved locale
     * @throws IllegalArgumentException if {@code value} is not a valid locale representation
     */
    public Locale locale(@Nullable Object value) {
        if (value instanceof Locale locale) return locale;
        if (value == null || value.toString().isBlank()) return locale();
        var text = value.toString().trim();
        var tag = text.replace('_', '-');
        var locale = Locale.forLanguageTag(tag);
        if (locale.toLanguageTag().equalsIgnoreCase(tag)) return locale;
        // Not a well-formed language tag, like the variant in no_NO_NY
        var parts = text.split("[_-]", 3);
        if (parts[0].isEmpty() || parts[0].length() > 8) {
            throw new IllegalArgumentException("Invalid locale format: " + value);
        }
        return Locale.of(parts[0], parts.length > 1 ? parts[1] : "", parts.length > 2 ? parts[2] : "");
    }

    /**
     * The time zone of the current render, see {@link Renderer#timeZone}.
     *
     * @return the active time zone
     */
    public ZoneId timeZone() {
        return renderContext.timeZone();
    }

    /**
     * The clock of the current render, see {@link Renderer#clock}.
     *
     * @return the active clock
     */
    public Clock clock() {
        return renderContext.clock();
    }

    /**
     * The configured message source, or {@code null}.
     *
     * @return the message source, or {@code null} if none was configured
     */
    public @Nullable MessageSource messages() {
        return renderContext.messages();
    }

    // --- Hash Arguments ---
    /**
     * Returns a named hash argument, or {@code null} if not present.
     *
     * @param <T> the expected hash value type
     * @param name the hash argument name
     * @return the hash argument value, or {@code null}
     */
    @SuppressWarnings("unchecked")
    public <T> @Nullable T hash(String name) {
        return (T) hash.get(name);
    }

    /**
     * Returns a named hash argument, or {@code defaultValue} if not present.
     *
     * @param <T> the expected hash value type
     * @param name the hash argument name
     * @param defaultValue fallback value when the key is absent
     * @return the hash argument value or {@code defaultValue}
     */
    public <T> @Nullable T hash(String name, @Nullable T defaultValue) {
        //noinspection unchecked
        return (T) hash.getOrDefault(name, defaultValue);
    }

    /**
     * Looks up a property on {@code context} using the engine's configured {@link PropertyLookup}.
     *
     * @param context the target context object, or {@code null}
     * @param name the property name
     * @return the resolved property value, or {@code null} if not found
     */
    public @Nullable Object lookupProperty(@Nullable Object context, String name) {
        return renderContext.lookupProperty(context, name, PropertyLookup.DEFAULT);
    }

    // --- Data Variables ---
    /**
     * Returns the {@code @data} variables visible in the current frame.
     *
     * @return the current data map
     */
    public Map<String, @Nullable Object> data() {
        return renderContext.data();
    }

    /**
     * Returns a {@code @data} variable from the current or enclosing frame.
     *
     * @param <T> the expected value type
     * @param name the data variable name (without {@code @})
     * @return the data value, or {@code null}
     */
    @SuppressWarnings("unchecked")
    public <T> @Nullable T data(String name) {
        return (T) renderContext.data(name);
    }

    /**
     * Returns a {@code @data} variable from the current or enclosing frame, or {@code defaultValue}
     * if missing or {@code null}.
     *
     * @param <T> the expected value type
     * @param name the data variable name (without {@code @})
     * @param defaultValue fallback value when missing or {@code null}
     * @return the data value or {@code defaultValue}
     */
    @SuppressWarnings("unchecked")
    public <T> @Nullable T data(String name, @Nullable T defaultValue) {
        var val = renderContext.data(name);
        return val != null ? (T) val : defaultValue;
    }

    /**
     * Sets a {@code @data} variable in the current frame.
     *
     * @param name the data variable name (without {@code @})
     * @param value the value to bind
     */
    public void setData(String name, @Nullable Object value) {
        renderContext.setData(name, value);
    }

    /**
     * Returns the current {@link #context} cast to {@code type}.
     *
     * @param <T> the expected context type
     * @param type the target class
     * @return the context cast to {@code type}, or {@code null} if {@link #context} is {@code null}
     */
    public <T> T context(Class<T> type) {
        return type.cast(context);
    }

    // --- Template Blocks ---
    /**
     * Prepares the main block ({@link #fn}) to render with {@code context}.
     *
     * @param context the context object for the block, or {@code null}
     * @return a render-scoped sequence that renders the main block
     */
    public RenderSequence fn(@Nullable Object context) {
        return fn(context, BlockScope.EMPTY);
    }

    /**
     * Prepares the main block ({@link #fn}) to render with {@code context} and {@code blockScope}.
     *
     * @param context the context object for the block, or {@code null}
     * @param blockScope additional data variables and block parameters for the block
     * @return a render-scoped sequence that renders the main block
     */
    public RenderSequence fn(@Nullable Object context, BlockScope blockScope) {
        return RenderSequence.block(renderContext, fn, context, blockScope);
    }

    /**
     * Prepares the main block ({@link #fn}) to render with the current {@link #context}.
     *
     * @return a render-scoped sequence that renders the main block
     */
    public RenderSequence fn() {
        return fn(context);
    }

    /**
     * Prepares the inverse block ({@link #inverse}) to render with {@code context}.
     *
     * @param context the context object for the inverse block, or {@code null}
     * @return a render-scoped sequence that renders the inverse block
     */
    public RenderSequence inverse(@Nullable Object context) {
        return inverse(context, BlockScope.EMPTY);
    }

    /**
     * Prepares the inverse block ({@link #inverse}) to render with {@code context} and {@code blockScope}.
     *
     * @param context the context object for the inverse block, or {@code null}
     * @param blockScope additional data variables and block parameters for the inverse block
     * @return a render-scoped sequence that renders the inverse block
     */
    public RenderSequence inverse(@Nullable Object context, BlockScope blockScope) {
        return RenderSequence.block(renderContext, inverse, context, blockScope);
    }

    /**
     * Prepares the inverse block ({@link #inverse}) to render with the current {@link #context}.
     *
     * @return a render-scoped sequence that renders the inverse block
     */
    public RenderSequence inverse() {
        return inverse(context);
    }
}
