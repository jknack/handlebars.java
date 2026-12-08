/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.Test;

class HandlebarsUtilsTest {
    @Test
    void iteratesAllArrayTypes() {
        assertArrayIterator(Handlebars.Utils.asIterator(new Object[] {"a", "b"}), "a", "b");
        assertArrayIterator(Handlebars.Utils.asIterator(new int[] {1, 2}), 1, 2);
        assertArrayIterator(Handlebars.Utils.asIterator(new long[] {1L, 2L}), 1L, 2L);
        assertArrayIterator(Handlebars.Utils.asIterator(new float[] {1.5f, 2.5f}), 1.5f, 2.5f);
        assertArrayIterator(Handlebars.Utils.asIterator(new double[] {1.5, 2.5}), 1.5, 2.5);
        assertArrayIterator(Handlebars.Utils.asIterator(new byte[] {1, 2}), (byte) 1, (byte) 2);
        assertArrayIterator(Handlebars.Utils.asIterator(new short[] {1, 2}), (short) 1, (short) 2);
        assertArrayIterator(Handlebars.Utils.asIterator(new char[] {'a', 'b'}), 'a', 'b');
        assertArrayIterator(Handlebars.Utils.asIterator(new boolean[] {true, false}), true, false);
    }

    private static void assertArrayIterator(Iterator<?> iterator, Object... values) {
        var actual = new ArrayList<>();
        iterator.forEachRemaining(actual::add);
        assertThat(actual).containsExactlyElementsOf(List.of(values));
        assertThatThrownBy(iterator::next).isInstanceOf(NoSuchElementException.class);
    }
}
