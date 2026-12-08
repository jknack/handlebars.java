/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.handlebarsjava.helper.CollectionHelpers;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CollectionHelpersTest {
    @Test
    void firstAndLast() {
        assertThat(CollectionHelpers.first(null)).isNull();
        assertThat(CollectionHelpers.last(null)).isNull();
        assertThat(CollectionHelpers.first(List.of())).isNull();
        assertThat(CollectionHelpers.last(List.of())).isNull();
        assertThat(CollectionHelpers.first(List.of("a", "b"))).isEqualTo("a");
        assertThat(CollectionHelpers.last(Set.of("a"))).isEqualTo("a");
        assertThat(CollectionHelpers.last((Iterable<?>) List.of("a", "b"))).isEqualTo("b");
    }

    @Test
    void contains() {
        assertThat(CollectionHelpers.contains(null, "a")).isFalse();
        assertThat(CollectionHelpers.contains(List.of("a", "b"), "b")).isTrue();
        assertThat(CollectionHelpers.contains(Set.of("a", "b"), "c")).isFalse();
        assertThat(CollectionHelpers.contains(Map.of("a", 1), "a")).isTrue();
        assertThat(CollectionHelpers.contains(Map.of("a", 1), 1)).isFalse();
        assertThatThrownBy(() -> CollectionHelpers.contains("abc", "a"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("expected an Iterable or Map");
    }

    @Test
    void mapViewsAreOrderedSnapshots() {
        var map = new LinkedHashMap<String, Object>();
        map.put("first", 1);
        map.put("second", null);

        List<Object> keys = new ArrayList<>(CollectionHelpers.keys(map));
        List<Object> values = new ArrayList<>(CollectionHelpers.values(map));
        assertThat(keys).containsExactly("first", "second");
        assertThat(values).containsExactly(1, null);
        assertThat(CollectionHelpers.entries(map))
                .containsExactly(
                        Map.entry("first", 1), new java.util.AbstractMap.SimpleImmutableEntry<>("second", null));
        assertThat(CollectionHelpers.entries(map).getFirst())
                .isExactlyInstanceOf(java.util.AbstractMap.SimpleImmutableEntry.class);
        assertThat(CollectionHelpers.keys(null)).isEmpty();
        assertThat(CollectionHelpers.values(null)).isEmpty();
        assertThat(CollectionHelpers.entries(null)).isEmpty();
    }
}
