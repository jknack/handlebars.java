/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.handlebarsjava.helper.StringHelpers;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class StringHelpersTest {
    @Test
    void nullsAndDefaults() {
        assertThat(StringHelpers.capitalizeFirst(null)).isNull();
        assertThat(StringHelpers.capitalize(null, null)).isNull();
        assertThat(StringHelpers.capitalize("a b", false)).isEqualTo("A B");
        assertThat(StringHelpers.capitalize("\uD83D\uDE00 x", true)).isEqualTo("\uD83D\uDE00 X");
        assertThat(StringHelpers.center(null, 5, null)).isNull();
        assertThat(StringHelpers.center("abcdef", 3, null)).isEqualTo("abcdef");
        assertThat(StringHelpers.center("ab", 7, "xy")).isEqualTo("xyabxyx");
        assertThat(StringHelpers.center("ab", 6, "")).isEqualTo("  ab  ");
        assertThat(StringHelpers.ljust(null, 3, null)).isNull();
        assertThat(StringHelpers.ljust("a", 3, null)).isEqualTo("a  ");
        assertThat(StringHelpers.ljust("a", 3, "-")).isEqualTo("a--");
        assertThat(StringHelpers.rjust(null, 3, null)).isNull();
        assertThat(StringHelpers.rjust("a", 3, "")).isEqualTo("  a");
        assertThat(StringHelpers.rjust("abc", 1, "-")).isEqualTo("abc");
        assertThatThrownBy(() -> StringHelpers.rjust("a", null, null)).isInstanceOf(NullPointerException.class);
        assertThat(StringHelpers.cut(null, "a")).isEmpty();
        assertThat(StringHelpers.cut("a b a", null)).isEqualTo("aba");
        assertThat(StringHelpers.cut("a b a", "a")).isEqualTo(" b ");
        assertThat(StringHelpers.defaultIfEmpty(null, null)).isEmpty();
        assertThat(StringHelpers.defaultIfEmpty("", "x")).isEqualTo("x");
        assertThat(StringHelpers.defaultIfEmpty("v", "x")).isEqualTo("v");
        assertThat(StringHelpers.defaultIfEmpty(new BigDecimal("1E-400"), "missing"))
                .isEqualTo("1E-400");
        assertThat(StringHelpers.defaultIfEmpty(new BigDecimal("0.000"), "missing"))
                .isEqualTo("missing");
        assertThat(StringHelpers.trim(null)).isNull();
        assertThat(StringHelpers.trim(" a ")).isEqualTo("a");
    }

    @Test
    void join() {
        assertThat(StringHelpers.join(new Object[0], null, null)).isEmpty();
        assertThat(StringHelpers.join(new Object[] {null, ","}, null, null)).isEmpty();
        assertThat(StringHelpers.join(new Object[] {List.of(1, 2), ","}, "<", ">"))
                .isEqualTo("<1,2>");
        assertThat(StringHelpers.join(new Object[] {List.of(), ","}, "<", ">")).isEqualTo("<>");
        assertThat(StringHelpers.join(new Object[] {Arrays.asList(1, null).iterator(), "-"}, null, null))
                .isEqualTo("1-");
        assertThat(StringHelpers.join(new Object[] {new int[] {1, 2}, "-"}, null, null))
                .isEqualTo("1-2");
        assertThat(StringHelpers.join(new Object[] {"a", null, "c", ","}, null, null))
                .isEqualTo("a,,c");
        assertThatThrownBy(() -> StringHelpers.join(new Object[] {"a"}, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> StringHelpers.join(new Object[] {"a", 1}, null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("found '1'");
    }

    @Test
    void searching() {
        assertThat(StringHelpers.startsWith(null, "a")).isFalse();
        assertThat(StringHelpers.startsWith("abc", "a")).isTrue();
        assertThat(StringHelpers.endsWith(null, "a")).isFalse();
        assertThat(StringHelpers.endsWith("abc", "c")).isTrue();
        assertThatThrownBy(() -> StringHelpers.startsWith("a", null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> StringHelpers.endsWith("a", null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void repeatSplitTruncate() {
        assertThat(StringHelpers.repeat(null, 2, null)).isNull();
        assertThat(StringHelpers.repeat("a", 3, null)).isEqualTo("aaa");
        assertThat(StringHelpers.repeat("a", 3, "")).isEqualTo("aaa");
        assertThat(StringHelpers.repeat("a", 3, "-")).isEqualTo("a-a-a");
        assertThatThrownBy(() -> StringHelpers.repeat("a", null, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> StringHelpers.repeat("a", -1, null)).isInstanceOf(IllegalArgumentException.class);

        assertThat(StringHelpers.split(null, null)).isEmpty();
        assertThat(StringHelpers.split("", null)).isEmpty();
        assertThat(StringHelpers.split("   ", null)).isEmpty();
        assertThat(StringHelpers.split("\t\n", ",")).isEmpty();
        assertThat(StringHelpers.split("a,b,,", null)).containsExactly("a", "b");
        assertThat(StringHelpers.split("a,b", "")).containsExactly("a", "b");
        assertThat(StringHelpers.split("a::b", "::")).containsExactly("a", "b");
        assertThat(StringHelpers.split(",,", ",")).isEmpty();

        assertThat(StringHelpers.truncate(null, 3, null)).isNull();
        assertThatThrownBy(() -> StringHelpers.truncate("a", null, null)).isInstanceOf(NullPointerException.class);
        assertThat(StringHelpers.truncate("short", 10, null)).isEqualTo("short");
        assertThat(StringHelpers.truncate("short", "short".length(), null)).isEqualTo("short");
        assertThat(StringHelpers.truncate("hello wonderful world", 14, null)).isEqualTo("hello...");
        assertThat(StringHelpers.truncate("helloworldwide", 8, null)).isEqualTo("hello...");
        assertThat(StringHelpers.truncate("hello world", 8, "~")).isEqualTo("hello~");
        assertThat(StringHelpers.truncate("hello wor", 8, ">")).isEqualTo("hello>");
        assertThat(StringHelpers.truncate("abcdefgh", 2, "...")).isEqualTo("...");
    }

    @Test
    void paddingUsesCompleteCodePoints() {
        var circle = "\uD83D\uDFE2";
        assertThat(StringHelpers.ljust("X", 2, circle)).isEqualTo("X" + circle);
        assertThat(StringHelpers.rjust(circle, 3, "ab")).isEqualTo("ab" + circle);
        assertThat(StringHelpers.center("X", 4, circle + "a")).isEqualTo(circle + "X" + circle + "a");
        assertThat(StringHelpers.ljust(circle, 1, "-")).isEqualTo(circle);
        assertThat(StringHelpers.rjust("", 3, circle + "a")).isEqualTo(circle + "a" + circle);
    }

    @Test
    void truncatePreservesSurrogatePairs() {
        var text = "Hi\uD83D\uDE00world";
        assertThat(StringHelpers.truncate(text, 6, null)).isEqualTo("Hi...");
        assertThat(StringHelpers.truncate(text, 7, null)).isEqualTo("Hi\uD83D\uDE00...");
        assertThat(StringHelpers.truncate(text, 3, "")).isEqualTo("Hi");
        assertThat(StringHelpers.truncate("\uD83D\uDE00hello", 4, null)).isEqualTo("...");
        assertThat(StringHelpers.truncate("hello \uD83D\uDE00\uD83D\uDE00 world", 10, null))
                .isEqualTo("hello...");
    }

    @Test
    void abbreviatePreservesSurrogatePairs() {
        var text = "Hi\uD83D\uDE00world";
        assertThat(StringHelpers.abbreviate(text, 6)).isEqualTo("Hi...");
        assertThat(StringHelpers.abbreviate(text, 7)).isEqualTo("Hi\uD83D\uDE00...");
    }

    @Test
    void escapingAndEncoding() {
        assertThat(StringHelpers.escapeJs(null)).isNull();
        assertThat(StringHelpers.escapeCsv(null)).isNull();
        assertThat(StringHelpers.escapeCsv("a,b").toString()).isEqualTo("\"a,b\"");
        assertThat(StringHelpers.escapeJs("a'b").toString()).isEqualTo("a\\u0027b");
        assertThat(StringHelpers.urlEncode(null)).isNull();
        assertThat(StringHelpers.urlEncode("a b")).isEqualTo("a+b");
    }

    @Test
    void miscStrings() {
        assertThat(StringHelpers.substring(null, 1, null)).isNull();
        assertThat(StringHelpers.substring("hello", 1, null)).isEqualTo("ello");
        assertThat(StringHelpers.substring("hello", 1, 3)).isEqualTo("el");
        assertThatThrownBy(() -> StringHelpers.substring("hello", null, null)).isInstanceOf(NullPointerException.class);
        assertThat(StringHelpers.lower(null)).isNull();
        assertThat(StringHelpers.lower("AB")).isEqualTo("ab");
        assertThat(StringHelpers.upper(null)).isNull();
        assertThat(StringHelpers.upper("ab")).isEqualTo("AB");
        assertThat(StringHelpers.slugify(null)).isNull();
        assertThat(StringHelpers.slugify("  Joel -- is a_slug!  ")).isEqualTo("joel-is-a_slug");
        assertThat(StringHelpers.slugify("- a")).isEqualTo("a");
        assertThat(StringHelpers.slugify("hello !")).isEqualTo("hello");
        assertThat(StringHelpers.slugify("\uD801\uDC00abc def")).isEqualTo("\uD801\uDC28abc-def");
        assertThat(StringHelpers.stringFormat(null)).isNull();
        assertThat(StringHelpers.stringFormat("%s-%s", "a", 1)).isEqualTo("a-1");
        assertThat(StringHelpers.stripTags(null)).isNull();
        assertThat(StringHelpers.stripTags("<b>a</b>")).isEqualTo("a");
        assertThat(StringHelpers.abbreviate(null, 5)).isNull();
        assertThatThrownBy(() -> StringHelpers.abbreviate("a", null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> StringHelpers.abbreviate("abcdef", 3)).isInstanceOf(IllegalArgumentException.class);
        assertThat(StringHelpers.abbreviate("abc", 5)).isEqualTo("abc");
        assertThat(StringHelpers.abbreviate("abcdefghij", 6)).isEqualTo("abc...");
        assertThat(StringHelpers.replace(null, "a", "b")).isNull();
        assertThat(StringHelpers.replace("aa", "a", "b")).isEqualTo("bb");
        assertThatThrownBy(() -> StringHelpers.replace("a", null, "b")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> StringHelpers.replace("a", "a", null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void wordWrap() {
        assertThat(StringHelpers.wordWrap(null, 3)).isNull();
        assertThatThrownBy(() -> StringHelpers.wordWrap("a", null)).isInstanceOf(NullPointerException.class);
        assertThat(StringHelpers.wordWrap("  aaa bbb ccc", 5)).isEqualTo("aaa\nbbb\nccc");
        assertThat(StringHelpers.wordWrap("aaaaaaaa bb", 3)).isEqualTo("aaaaaaaa\nbb");
        assertThat(StringHelpers.wordWrap("aaaaaaaa", 3)).isEqualTo("aaaaaaaa");
        assertThat(StringHelpers.wordWrap("aaaaaaaa bbbbbbbb cc", 0)).isEqualTo("aaaaaaaa\nbbbbbbbb\ncc");
        assertThat(StringHelpers.wordWrap("aaaaaaaa bbbbbbbb", 3)).isEqualTo("aaaaaaaa\nbbbbbbbb");
        assertThat(StringHelpers.wordWrap("ab cd", 10)).isEqualTo("ab cd");
    }

    @Test
    void yesno() {
        assertThat(StringHelpers.yesno(null, null, null, null)).isEqualTo("maybe");
        assertThat(StringHelpers.yesno(null, null, null, "?")).isEqualTo("?");
        assertThat(StringHelpers.yesno(true, null, null, null)).isEqualTo("yes");
        assertThat(StringHelpers.yesno(true, "y", null, null)).isEqualTo("y");
        assertThat(StringHelpers.yesno(false, null, null, null)).isEqualTo("no");
        assertThat(StringHelpers.yesno(false, null, "n", null)).isEqualTo("n");
        assertThatThrownBy(() -> StringHelpers.yesno("x", null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void valueFormatterDefault() {
        var f = ValueFormatter.DEFAULT;
        assertThat(f.format(null)).isNull();
        assertThat(f.format("s").toString()).isEqualTo("s");
        assertThat(f.format(new int[] {1}).toString()).isEqualTo("[1]");
        assertThat(f.format(new long[] {1}).toString()).isEqualTo("[1]");
        assertThat(f.format(new double[] {1}).toString()).isEqualTo("[1.0]");
        assertThat(f.format(new float[] {1}).toString()).isEqualTo("[1.0]");
        assertThat(f.format(new char[] {'a'}).toString()).isEqualTo("[a]");
        assertThat(f.format(new boolean[] {true}).toString()).isEqualTo("[true]");
        assertThat(f.format(new byte[] {1}).toString()).isEqualTo("[1]");
        assertThat(f.format(new short[] {1}).toString()).isEqualTo("[1]");
        assertThat(f.format(new String[] {"a"}).toString()).isEqualTo("[a]");
        assertThat(f.format(new Integer[] {1}).toString()).isEqualTo("[1]");
        assertThat(f.format(5).toString()).isEqualTo("5");
    }
}
