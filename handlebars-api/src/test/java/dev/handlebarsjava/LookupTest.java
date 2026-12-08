/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.handlebarsjava.lookup.DefaultPropertyLookup;
import dev.handlebarsjava.lookup.PropertyLookup;
import dev.handlebarsjava.lookup.ReflectionCache;
import dev.handlebarsjava.lookup.ReflectionCache.Invoker;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

public class LookupTest {
    public static class Bean {
        public String getName() {
            return "n";
        }

        public boolean isActive() {
            return true;
        }

        public String get() {
            return "bare-get";
        }

        public String is() {
            return "bare-is";
        }

        public String plain() {
            return "plain";
        }

        public String getBoom() {
            throw new IllegalStateException("boom");
        }

        public String withArg(String a) {
            return a;
        }

        public static String staticOne() {
            return "s";
        }
    }

    static class Hidden {
        public String getName() {
            return "hidden";
        }
    }

    public record Rec(String a, int b) {}

    private static Invoker inv(Class<?>... types) {
        return new Invoker(null, types, false);
    }

    @Test
    void invokerAccepts() {
        assertThat(inv(int.class).accepts(new Object[] {})).isFalse();
        assertThat(inv(String.class).accepts(new Object[] {null})).isTrue();
        assertThat(inv(String.class).accepts(new Object[] {1})).isFalse();
        assertThat(inv(String.class).accepts(new Object[] {"x"})).isTrue();
        assertThat(inv(int.class).accepts(new Object[] {null})).isFalse();
        assertThat(inv(boolean.class).accepts(new Object[] {true})).isTrue();
        assertThat(inv(boolean.class).accepts(new Object[] {1})).isFalse();
        assertThat(inv(char.class).accepts(new Object[] {'c'})).isTrue();
        assertThat(inv(char.class).accepts(new Object[] {1})).isFalse();
        assertThat(inv(int.class).accepts(new Object[] {'c'})).isTrue();
        assertThat(inv(boolean.class, int.class).accepts(new Object[] {true, 'c'}))
                .isTrue();
        assertThat(inv(byte.class).accepts(new Object[] {'c'})).isFalse();
        assertThat(inv(int.class).accepts(new Object[] {"s"})).isFalse();

        Class<?>[] all = {byte.class, short.class, int.class, long.class, float.class, double.class};
        boolean[][] expected = {
            // byte, short, int, long, float, double
            {true, true, true, true, true, true}, // Byte
            {false, true, true, true, true, true}, // Short
            {false, false, true, true, true, true}, // Integer
            {false, false, false, true, true, true}, // Long
            {false, false, false, false, true, true}, // Float
            {false, false, false, false, false, true}, // Double
        };
        Object[] values = {(byte) 1, (short) 1, 1, 1L, 1f, 1d};
        for (int v = 0; v < values.length; v++) {
            for (int p = 0; p < all.length; p++) {
                assertThat(inv(all[p]).accepts(new Object[] {values[v]}))
                        .as(values[v].getClass() + " -> " + all[p])
                        .isEqualTo(expected[v][p]);
            }
        }
        assertThat(inv(int.class).accepts(new Object[] {new java.math.BigDecimal(1)}))
                .isFalse();
    }

    @Test
    void typeInfo() {
        var info = ReflectionCache.of(Bean.class);
        var props = info.properties();
        assertThat(props).containsKeys("name", "active", "get", "is", "plain", "boom");
        assertThat(props).doesNotContainKey("withArg").doesNotContainKey("staticOne");
        assertThat(info.entries()).extracting(ReflectionCache.Property::name).contains("name", "active", "boom");
        assertThat(info.entries()).extracting(ReflectionCache.Property::name).doesNotContain("plain");
        var boom = java.util.Arrays.stream(info.entries())
                .filter(p -> p.name().equals("boom"))
                .findFirst()
                .orElseThrow();
        assertThatThrownBy(() -> boom.get(new Bean())).isInstanceOf(IllegalStateException.class);
        var name = java.util.Arrays.stream(info.entries())
                .filter(p -> p.name().equals("name"))
                .findFirst()
                .orElseThrow();
        assertThat(name.get(new Bean())).isEqualTo("n");

        assertThat(ReflectionCache.of(Hidden.class).properties()).isEmpty();
        assertThat(ReflectionCache.of(Hidden.class).entries()).isEmpty();

        var rec = ReflectionCache.of(Rec.class);
        assertThat(rec.entries()).extracting(ReflectionCache.Property::name).containsExactly("a", "b");
        assertThat(rec.properties()).containsKeys("a", "b");
    }

    @Test
    void invokersAndInaccessible() {
        var invokers = ReflectionCache.of(Bean.class).invokers();
        assertThat(invokers).containsKey("withArg");
        assertThat(invokers.get("withArg")[0].withOptions()).isFalse();
        assertThat(invokers).doesNotContainKey("staticOne");
        // Public method inherited from a non-public declaring class cannot be unreflected.
        var map = ReflectionCache.of(
                java.util.Collections.unmodifiableMap(new HashMap<>()).getClass());
        assertThat(map.invokers()).isNotNull();
        assertThat(ReflectionCache.of(Hidden.class).invokers()).isNotNull();
    }

    @Test
    void defaultLookup() {
        var lookup = new DefaultPropertyLookup();
        assertThat(lookup.supports(null)).isTrue();
        var strict = PropertyLookup.STRICT;
        var dflt = PropertyLookup.DEFAULT;
        assertThat(lookup.lookup(null, "x", dflt)).isNull();
        assertThat(lookup.lookup(new Object(), null, dflt)).isNull();
        assertThat(lookup.lookup(new Object(), "", dflt)).isNull();
        assertThatThrownBy(() -> lookup.lookup(null, "x", strict)).isInstanceOf(IllegalArgumentException.class);

        var map = new HashMap<String, Object>();
        map.put("nul", null);
        map.put("k", 1);
        assertThat(lookup.lookup(map, "k", dflt)).isEqualTo(1);
        assertThat(lookup.lookup(map, "nul", strict)).isNull();
        assertThat(lookup.lookup(map, "missing", dflt)).isNull();
        assertThatThrownBy(() -> lookup.lookup(map, "missing", strict)).isInstanceOf(IllegalArgumentException.class);

        var list = List.of("a", "b");
        assertThat(lookup.lookup(list, "length", dflt)).isEqualTo(2);
        assertThat(lookup.lookup(list, "size", dflt)).isEqualTo(2);
        assertThat(lookup.lookup(list, "1", dflt)).isEqualTo("b");
        assertThat(lookup.lookup(list, "5", dflt)).isNull();
        assertThat(lookup.lookup(list, "x", dflt)).isNull();
        assertThat(lookup.lookup(list, "1x", dflt)).isNull();
        assertThatThrownBy(() -> lookup.lookup(list, "9", strict)).isInstanceOf(IllegalArgumentException.class);

        var objs = new String[] {"p", "q"};
        assertThat(lookup.lookup(objs, "length", dflt)).isEqualTo(2);
        assertThat(lookup.lookup(objs, "size", dflt)).isEqualTo(2);
        assertThat(lookup.lookup(objs, "1", dflt)).isEqualTo("q");
        assertThat(lookup.lookup(objs, "7", dflt)).isNull();
        assertThat(lookup.lookup(objs, "z", dflt)).isNull();
        var ints = new int[] {10, 20};
        assertThat(lookup.lookup(ints, "length", dflt)).isEqualTo(2);
        assertThat(lookup.lookup(ints, "1", dflt)).isEqualTo(20);
        assertThat(lookup.lookup(ints, "7", dflt)).isNull();
        assertThat(lookup.lookup(ints, "z", dflt)).isNull();

        assertThat(lookup.lookup(new Bean(), "name", dflt)).isEqualTo("n");
        assertThat(lookup.lookup(new Bean(), "nope", dflt)).isNull();
        assertThatThrownBy(() -> lookup.lookup(new Bean(), "nope", strict))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> lookup.lookup(new Bean(), "boom", dflt)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void chain() {
        PropertyLookup only = new PropertyLookup() {
            @Override
            public boolean supports(Object scope) {
                return "special".equals(scope);
            }

            @Override
            public Object lookup(Object scope, String path, FallbackMode mode) {
                return "special:" + path;
            }
        };
        var def = new DefaultPropertyLookup();
        var two = PropertyLookup.chain(only, def);
        assertThat(two.supports("special")).isTrue();
        assertThat(two.supports("other")).isTrue();
        assertThat(two.lookup("special", "x", PropertyLookup.DEFAULT)).isEqualTo("special:x");
        assertThat(two.lookup(Map.of("a", 1), "a", PropertyLookup.DEFAULT)).isEqualTo(1);

        var onlyTwo = PropertyLookup.chain(only, only);
        assertThat(onlyTwo.supports("nope")).isFalse();

        var many = PropertyLookup.chain(List.of(only));
        assertThat(many.supports("special")).isTrue();
        assertThat(many.supports("x")).isFalse();
        assertThat(many.lookup("special", "y", PropertyLookup.DEFAULT)).isEqualTo("special:y");
        assertThat(many.lookup("x", "y", PropertyLookup.DEFAULT)).isNull();
        assertThatThrownBy(() -> many.lookup("x", "y", PropertyLookup.STRICT))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
