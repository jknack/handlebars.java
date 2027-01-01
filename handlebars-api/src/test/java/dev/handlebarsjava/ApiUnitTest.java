/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.Test;

public class ApiUnitTest {
    public static class NoDefaultInstance {
        public NoDefaultInstance(String x) {}

        public String value() {
            return "v";
        }
    }

    public static class Throws {
        public Throws() {
            throw new IllegalStateException("ctor");
        }

        public String value() {
            return "v";
        }
    }

    @Test
    void helperFactoryDefault() {
        assertThat(HelperFactory.DEFAULT.create(StringBuilder.class)).isNotNull();
        assertThatThrownBy(() -> HelperFactory.DEFAULT.create(Throws.class))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("ctor");
        assertThatThrownBy(() -> HelperFactory.DEFAULT.create(NoDefaultInstance.class))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void safeString() {
        var safe = new Handlebars.SafeString("hello");
        assertThat(safe.length()).isEqualTo(5);
        assertThat(safe.charAt(1)).isEqualTo('e');
        assertThat(safe.subSequence(1, 3).toString()).isEqualTo("el");
        assertThat(safe).hasToString("hello");
        assertThatThrownBy(() -> new Handlebars.SafeString(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void eachIterator() {
        var empty = Handlebars.Utils.eachIterator(List.of());
        assertThat(empty.isEmpty()).isTrue();
        assertThat(empty.next()).isFalse();
        var items = Handlebars.Utils.eachIterator(List.of("a", "b"));
        assertThat(items.isEmpty()).isFalse();
        assertThat(items.next()).isTrue();
        assertThat(items.isEmpty()).isFalse();
        assertThat(items.first()).isTrue();
        assertThat(items.last()).isFalse();
        assertThat(items.value()).isEqualTo("a");
        assertThat(items.key()).isEqualTo(0);
        assertThat(items.index()).isZero();
        assertThat(items.next()).isTrue();
        assertThat(items.last()).isTrue();
        assertThat(items.next()).isFalse();
        var map = Handlebars.Utils.eachIterator(Map.of("k", "v"));
        assertThat(map.next()).isTrue();
        assertThat(map.key()).isEqualTo("k");
        assertThat(map.value()).isEqualTo("v");
    }

    public record Point(int x, String y) {}

    static class Hidden {
        public String getName() {
            return "n";
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void asIterator() {
        assertThat(Handlebars.Utils.asIterator(null).hasNext()).isFalse();
        assertThat(Handlebars.Utils.asIterator(List.of(1).iterator()).next()).isEqualTo(1);
        assertThat(Handlebars.Utils.asIterator(Map.of("a", 1)).next()).isInstanceOf(Map.Entry.class);
        assertThat(Handlebars.Utils.asIterator("str").next()).isEqualTo("str");
        assertThat(Handlebars.Utils.asIterator(new Hidden()).hasNext()).isFalse();

        var props = Handlebars.Utils.<Map.Entry<String, Object>>asIterator(new Point(1, "y"));
        var entries = new ArrayList<Map.Entry<String, Object>>();
        props.forEachRemaining(entries::add);
        assertThat(entries).hasSize(2);
        assertThat(entries.get(0).getKey()).isEqualTo("x");
        assertThatThrownBy(props::next).isInstanceOf(NoSuchElementException.class);

        Object[] arrays = {
            new String[] {"a"},
            new int[] {1},
            new long[] {2L},
            new float[] {3f},
            new double[] {4d},
            new byte[] {5},
            new boolean[] {true},
            new char[] {'c'},
        };
        for (var array : arrays) {
            var it = Handlebars.Utils.asIterator(array);
            assertThat(it.hasNext()).isTrue();
            assertThat(it.next()).isNotNull();
            assertThat(it.hasNext()).isFalse();
            assertThatThrownBy(it::next).isInstanceOf(NoSuchElementException.class);
        }
    }

    enum Color {
        RED,
        BLUE
    }

    @Test
    void utilsCompareAndTruthy() {
        var u = Handlebars.Utils.class;
        assertThat(u).isNotNull();
        assertThat(Handlebars.Utils.compare(null, null)).isZero();
        assertThat(Handlebars.Utils.compare(null, 1)).isNegative();
        assertThat(Handlebars.Utils.compare(1, null)).isPositive();
        assertThat(Handlebars.Utils.compare(0, 0.0)).isZero();
        assertThat(Handlebars.Utils.compare(Color.RED, "RED")).isZero();
        assertThat(Handlebars.Utils.compare("RED", Color.RED)).isZero();
        assertThat(Handlebars.Utils.compare("a", "b")).isNegative();
        assertThatThrownBy(() -> Handlebars.Utils.compare("a", new java.util.Date()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("incompatible");
        assertThatThrownBy(() -> Handlebars.Utils.compare(new Object(), new Object()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Comparable");
        assertThatThrownBy(() -> Handlebars.Utils.compare("a", new Object()))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(Handlebars.Utils.escapeExpression("<")).hasToString("&lt;");
        assertThat(Handlebars.Utils.escapeExpression(null)).isNull();
        assertThat(Handlebars.Utils.isFalsy(null)).isTrue();
        assertThat(Handlebars.Utils.isTruthy(null)).isFalse();
        assertThat(Handlebars.Utils.isTruthy(true)).isTrue();
        assertThat(Handlebars.Utils.isTruthy("")).isFalse();
        assertThat(Handlebars.Utils.isTruthy(List.of())).isFalse();
        assertThat(Handlebars.Utils.isTruthy(Map.of())).isFalse();
        assertThat(Handlebars.Utils.isTruthy(0)).isFalse();
        assertThat(Handlebars.Utils.isTruthy(new Object[0])).isFalse();
        assertThat(Handlebars.Utils.isTruthy(new int[0])).isFalse();
        assertThat(Handlebars.Utils.isTruthy(new int[1])).isTrue();
        assertThat(Handlebars.Utils.isTruthy((Iterable<Object>) () -> List.of().iterator()))
                .isFalse();
        assertThat(Handlebars.Utils.isTruthy(new Object())).isTrue();
    }

    @Test
    void numericTruthiness() {
        assertThat(Handlebars.Utils.isTruthy(Double.NaN)).isFalse();
        assertThat(Handlebars.Utils.isTruthy(Float.NaN)).isFalse();
        assertThat(Handlebars.Utils.isTruthy(0.0)).isFalse();
        assertThat(Handlebars.Utils.isTruthy(-0.0)).isFalse();
        assertThat(Handlebars.Utils.isTruthy(2.5)).isTrue();
        assertThat(Handlebars.Utils.isTruthy(Double.POSITIVE_INFINITY)).isTrue();
        assertThat(Handlebars.Utils.isTruthy(Double.NEGATIVE_INFINITY)).isTrue();
    }

    @Test
    void utilsMapOf() {
        assertThat(Handlebars.Utils.mapOf()).isEmpty();
        assertThat(Handlebars.Utils.mapOf("a", 1)).containsEntry("a", 1);
        assertThat(Handlebars.Utils.mapOf("a", null)).containsEntry("a", null);
        assertThat(Handlebars.Utils.mapOf("a", 1, "b", null)).hasSize(2);
        assertThat(Handlebars.Utils.mapOf("a", 1, "b", 2, "c", 3)).hasSize(3);
        assertThat(Handlebars.Utils.mapOf("a", 1, "b", 2, "c", 3, "d", 4)).hasSize(4);
        assertThat(Handlebars.Utils.mapOf("a", 1, "b", 2, "c", 3, "d", 4, "e", 5))
                .hasSize(5);
        assertThat(Handlebars.Utils.mapOf("a", 1, "b", 2, "c", 3, "d", 4, "e", 5, "f", 6))
                .hasSize(6);
        assertThat(Handlebars.Utils.mapOf((Object[]) new String[] {"a", "b"})).hasSize(1);
        assertThatThrownBy(() -> Handlebars.Utils.mapOf("a")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Handlebars.Utils.sneakyThrow(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Handlebars.Utils.sneakyThrow(new java.io.IOException("x")))
                .isInstanceOf(java.io.IOException.class);
    }

    @Test
    void renderSequenceBuilder() {
        var builder = RenderSequence.builder();
        assertThat(builder.build().toString()).isEmpty();
        var one = RenderSequence.builder().append((CharSequence) "x").build();
        assertThat(one).hasToString("x");
        var two = RenderSequence.builder()
                .append((Object) null)
                .append((Object) 1)
                .append((CharSequence) null)
                .append(new StringBuilder("sb"))
                .append(one)
                .build();
        assertThat(two).hasToString("null1nullsbx");
        assertThat(two.length()).isEqualTo(12);
        assertThat(two.charAt(0)).isEqualTo('n');
        assertThat(two.subSequence(0, 4).toString()).isEqualTo("null");
        assertThat(two.isEmpty()).isFalse();
    }
}
