/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.NoSuchElementException;
import org.junit.jupiter.api.Test;

class HandlebarsUtilsTest {
    @Test
    void iteratesAllArrayTypes() {
        var iterator1 = Handlebars.Utils.asIterator(new Object[] {"a", "b"});
        assertThat(iterator1).toIterable().containsExactly("a", "b");
        assertThatThrownBy(iterator1::next).isInstanceOf(NoSuchElementException.class);
        var iterator2 = Handlebars.Utils.asIterator(new int[] {1, 2});
        assertThat(iterator2).toIterable().containsExactly(1, 2);
        assertThatThrownBy(iterator2::next).isInstanceOf(NoSuchElementException.class);
        var iterator3 = Handlebars.Utils.asIterator(new long[] {1L, 2L});
        assertThat(iterator3).toIterable().containsExactly(1L, 2L);
        assertThatThrownBy(iterator3::next).isInstanceOf(NoSuchElementException.class);
        var iterator4 = Handlebars.Utils.asIterator(new float[] {1.5f, 2.5f});
        assertThat(iterator4).toIterable().containsExactly(1.5f, 2.5f);
        assertThatThrownBy(iterator4::next).isInstanceOf(NoSuchElementException.class);
        var iterator5 = Handlebars.Utils.asIterator(new double[] {1.5, 2.5});
        assertThat(iterator5).toIterable().containsExactly(1.5, 2.5);
        assertThatThrownBy(iterator5::next).isInstanceOf(NoSuchElementException.class);
        var iterator6 = Handlebars.Utils.asIterator(new byte[] {1, 2});
        assertThat(iterator6).toIterable().containsExactly((byte) 1, (byte) 2);
        assertThatThrownBy(iterator6::next).isInstanceOf(NoSuchElementException.class);
        var iterator7 = Handlebars.Utils.asIterator(new short[] {1, 2});
        assertThat(iterator7).toIterable().containsExactly((short) 1, (short) 2);
        assertThatThrownBy(iterator7::next).isInstanceOf(NoSuchElementException.class);
        var iterator8 = Handlebars.Utils.asIterator(new char[] {'a', 'b'});
        assertThat(iterator8).toIterable().containsExactly('a', 'b');
        assertThatThrownBy(iterator8::next).isInstanceOf(NoSuchElementException.class);
        var iterator9 = Handlebars.Utils.asIterator(new boolean[] {true, false});
        assertThat(iterator9).toIterable().containsExactly(true, false);
        assertThatThrownBy(iterator9::next).isInstanceOf(NoSuchElementException.class);
    }
}
