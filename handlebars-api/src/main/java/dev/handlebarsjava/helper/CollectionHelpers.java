/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.helper;

import dev.handlebarsjava.Helper;
import dev.handlebarsjava.Options;
import java.util.*;
import org.jspecify.annotations.Nullable;

/**
 * Optional collection and map helpers. They are not registered by default:
 *
 * <pre>{@code
 * Handlebars.builder().withHelpers("", CollectionHelpers.class);
 * }</pre>
 *
 * <p>For build-time templates, add the provider to
 * {@code -Ahandlebars.knownHelpers=dev.handlebarsjava.helper.CollectionHelpers}.
 */
@Helper.Provider
public final class CollectionHelpers {
    private CollectionHelpers() {}

    /**
     * {@code {{first values}}} returns the first value in an {@link Iterable}, or the first character of a
     * {@link CharSequence}.
     *
     * @param values the values to inspect, or {@code null}
     * @return the first value, or {@code null} when the value is empty or null
     */
    @Helper.Method
    public static @Nullable Object first(@Nullable Iterable<?> values) {
        if (values == null) return null;
        var iterator = values.iterator();
        return iterator.hasNext() ? iterator.next() : null;
    }

    /**
     * {@code {{first text}}} returns the first character of a string.
     *
     * @param text the text to inspect, or {@code null}
     * @return the first character, or {@code null} when the text is empty or null
     */
    @Helper.Method
    public static @Nullable String first(@Nullable CharSequence text) {
        return text == null || text.isEmpty() ? null : Character.toString(Character.codePointAt(text, 0));
    }

    /**
     * {@code {{last values}}} returns the last value in an {@link Iterable}, or the last character of a
     * {@link CharSequence}.
     *
     * @param values the values to inspect, or {@code null}
     * @return the last value, or {@code null} when the value is empty or null
     */
    @Helper.Method
    public static @Nullable Object last(@Nullable Iterable<?> values) {
        if (values == null) return null;
        var iterator = values.iterator();
        if (!iterator.hasNext()) return null;
        var result = iterator.next();
        while (iterator.hasNext()) {
            result = iterator.next();
        }
        return result;
    }

    /**
     * {@code {{last text}}} returns the last character of a string.
     *
     * @param text the text to inspect, or {@code null}
     * @return the last character, or {@code null} when the text is empty or null
     */
    @Helper.Method
    public static @Nullable String last(@Nullable CharSequence text) {
        return text == null || text.isEmpty()
                ? null
                : Character.toString(Character.codePointBefore(text, text.length()));
    }

    /**
     * {@code {{contains values item}}} tests an iterable for an item, a map for a key, or a string for a substring.
     * As a block helper it renders the main block when the value is found, or the inverse block otherwise.
     *
     * @param values an iterable, map or string to inspect, or {@code null}
     * @param item the item, map key or substring to find
     * @param options the helper options
     * @return {@code true} when {@code values} contains {@code item}
     */
    @Helper.Method("contains")
    public static @Nullable Object contains(@Nullable Object values, @Nullable Object item, Options options) {
        var contains = containsCondition(values, item);
        if (options.isBlockHelper) {
            if (contains) {
                options.fn.accept(options.context);
            } else {
                options.inverse.accept(options.context);
            }
            return null;
        } else {
            return contains;
        }
    }

    /*package*/ static boolean containsCondition(@Nullable Object values, @Nullable Object item) {
        if (values == null) return false;
        if (values instanceof CharSequence text) {
            Objects.requireNonNull(item, "found 'null', expected 'item'");
            return text.toString().contains(item.toString());
        }
        try {
            if (values instanceof Map<?, ?> map) return map.containsKey(item);
            if (values instanceof Set<?> set) return set.contains(item);
        } catch (NullPointerException | ClassCastException x) {
            // Map.of, Set.of and sorted collections throw for a null or incompatible item: it can't be there
            return false;
        }
        if (values instanceof Iterable<?> iterable) {
            for (var value : iterable) {
                if (Objects.equals(value, item)) return true;
            }
            return false;
        }
        throw unsupported(values);
    }

    private static IllegalArgumentException unsupported(Object values) {
        return new IllegalArgumentException("expected an Iterable, Map or String, found '"
                + values.getClass().getName() + "'");
    }

    /**
     * {@code {{keys values}}} returns a snapshot of a map's keys.
     *
     * @param values the map to inspect, or {@code null}
     * @return the map's keys in iteration order, or an empty list when the map is null
     */
    @Helper.Method("keys")
    public static List<?> keys(@Nullable Map<?, ?> values) {
        return values == null ? List.of() : new ArrayList<>(values.keySet());
    }

    /**
     * {@code {{values values}}} returns a snapshot of a map's values.
     *
     * @param values the map to inspect, or {@code null}
     * @return the map's values in iteration order, or an empty list when the map is null
     */
    @Helper.Method("values")
    public static List<?> values(@Nullable Map<?, ?> values) {
        return values == null ? List.of() : new ArrayList<>(values.values());
    }

    /**
     * {@code {{entries values}}} returns map entries in iteration order. Entries are copied so the result does not
     * expose mutable map-entry views.
     *
     * @param values the map to inspect, or {@code null}
     * @return a snapshot of the map's entries, or an empty list when the map is null
     */
    @Helper.Method("entries")
    public static List<Map.Entry<?, ?>> entries(@Nullable Map<?, ?> values) {
        if (values == null || values.isEmpty()) return List.of();
        var result = new ArrayList<Map.Entry<?, ?>>(values.size());
        values.forEach((key, value) -> result.add(new AbstractMap.SimpleImmutableEntry<>(key, value)));
        return result;
    }
}
