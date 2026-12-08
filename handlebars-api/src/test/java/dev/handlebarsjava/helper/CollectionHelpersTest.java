/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.helper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CollectionHelpersTest {
    @Test
    void firstAndLast() {
        assertThat(CollectionHelpers.first((Iterable<?>) null)).isNull();
        assertThat(CollectionHelpers.last((Iterable<?>) null)).isNull();
        assertThat(CollectionHelpers.first(List.of())).isNull();
        assertThat(CollectionHelpers.last(List.of())).isNull();
        assertThat(CollectionHelpers.first(List.of("a", "b"))).isEqualTo("a");
        assertThat(CollectionHelpers.last(Set.of("a"))).isEqualTo("a");
        assertThat(CollectionHelpers.last(List.of("a", "b"))).isEqualTo("b");
        assertThat(CollectionHelpers.first("abc")).isEqualTo("a");
        assertThat(CollectionHelpers.last("abc")).isEqualTo("c");
        assertThat(CollectionHelpers.first("")).isNull();
        assertThat(CollectionHelpers.last("")).isNull();
    }

    @Test
    void contains() {
        assertThat(CollectionHelpers.containsCondition(null, "a")).isFalse();
        assertThat(CollectionHelpers.containsCondition(List.of("a", "b"), "b")).isTrue();
        assertThat(CollectionHelpers.containsCondition(Set.of("a", "b"), "c")).isFalse();
        assertThat(CollectionHelpers.containsCondition(Map.of("a", 1), "a")).isTrue();
        assertThat(CollectionHelpers.containsCondition(Map.of("a", 1), 1)).isFalse();
        assertThat(CollectionHelpers.containsCondition("abc", "b")).isTrue();
        assertThat(CollectionHelpers.containsCondition("abc", "x")).isFalse();
        assertThatThrownBy(() -> CollectionHelpers.containsCondition("abc", null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> CollectionHelpers.containsCondition(1, "a"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("expected an Iterable, Map or String");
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
