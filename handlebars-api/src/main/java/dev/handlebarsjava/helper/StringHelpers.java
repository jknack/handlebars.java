/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.helper;

import static java.util.Objects.requireNonNull;

import dev.handlebarsjava.EscapingStrategy;
import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.Helper;
import dev.handlebarsjava.Options;
import dev.handlebarsjava.StandardEscapingStrategy;
import java.lang.reflect.Array;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalQueries;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;
import java.util.TimeZone;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Optional string, date and number helpers. They are not registered by default:
 *
 * <pre>{@code
 * Handlebars.builder().withHelpers("", StringHelpers.class);
 * }</pre>
 *
 * <p>For build-time templates, add the provider to {@code -Ahandlebars.knownHelpers=dev.handlebarsjava.helper.StringHelpers}.
 *
 * <p>Helpers taking a value return {@code null} (rendered as empty) when it is {@code null}. Values can be passed
 * positionally or by name, for example {@code {{ljust value 20}}} and {@code {{ljust value size=20}}}.
 */
@Helper.Provider
public final class StringHelpers {
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]*>", Pattern.DOTALL);
    private static final Map<String, FormatStyle> FORMAT_STYLES = Map.of(
            "full", FormatStyle.FULL,
            "long", FormatStyle.LONG,
            "medium", FormatStyle.MEDIUM,
            "short", FormatStyle.SHORT);

    private StringHelpers() {}

    /**
     * {@code {{capitalizeFirst "handlebars.java"}}} gives {@code Handlebars.java}.
     *
     * @param value the input value, or {@code null}
     * @return the capitalized string, or {@code null} when {@code value} is {@code null}
     */
    @Helper.Method("capitalizeFirst")
    public static @Nullable String capitalizeFirst(@Nullable Object value) {
        if (value == null) return null;
        return capitalizeWord(value.toString());
    }

    /**
     * {@code {{capitalize "my first post" [fully=false]}}} gives {@code My First Post}.
     *
     * @param value the input value, or {@code null}
     * @param fully {@code true} to lowercase the string before capitalizing each word
     * @return the title-cased string, or {@code null} when {@code value} is {@code null}
     */
    @Helper.Method("capitalize")
    public static @Nullable String capitalize(@Nullable Object value, @Helper.Hash("fully") @Nullable Boolean fully) {
        if (value == null) return null;
        var text = value.toString();
        if (Boolean.TRUE.equals(fully)) {
            text = text.toLowerCase(Locale.ROOT);
        }
        var result = new StringBuilder(text.length());
        var capitalizeNext = true;
        for (var i = 0; i < text.length(); ) {
            var cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isWhitespace(cp)) {
                capitalizeNext = true;
            } else if (capitalizeNext) {
                cp = Character.toTitleCase(cp);
                capitalizeNext = false;
            }
            result.appendCodePoint(cp);
        }
        return result.toString();
    }

    /**
     * {@code {{center value size=19 [pad=" "]}}} centers the value in a field of the given width.
     *
     * @param value the input value, or {@code null}
     * @param size the target field width in Unicode code points
     * @param pad the padding string (defaults to a single space when {@code null} or empty)
     * @return the centered string, or {@code null} when {@code value} is {@code null}
     */
    @Helper.Method("center")
    public static @Nullable String center(@Nullable Object value, @Nullable Number size, @Nullable String pad) {
        if (value == null) return null;
        var text = value.toString();
        var missing = paddingNeeded(text, size);
        if (missing <= 0) return text;
        var left = missing / 2;
        return fill(left, pad) + text + fill(missing - left, pad);
    }

    /**
     * {@code {{ljust value 20 [pad=" "]}}} left-aligns the value in a field of the given width.
     *
     * @param value the input value, or {@code null}
     * @param size the target field width in Unicode code points
     * @param pad the padding string (defaults to a single space when {@code null} or empty)
     * @return the left-aligned string, or {@code null} when {@code value} is {@code null}
     */
    @Helper.Method("ljust")
    public static @Nullable String ljust(@Nullable Object value, @Nullable Number size, @Nullable String pad) {
        if (value == null) return null;
        var text = value.toString();
        return text + fill(paddingNeeded(text, size), pad);
    }

    /**
     * {@code {{rjust value 20 [pad=" "]}}} right-aligns the value in a field of the given width.
     *
     * @param value the input value, or {@code null}
     * @param size the target field width in Unicode code points
     * @param pad the padding string (defaults to a single space when {@code null} or empty)
     * @return the right-aligned string, or {@code null} when {@code value} is {@code null}
     */
    @Helper.Method("rjust")
    public static @Nullable String rjust(@Nullable Object value, @Nullable Number size, @Nullable String pad) {
        if (value == null) return null;
        var text = value.toString();
        return fill(paddingNeeded(text, size), pad) + text;
    }

    /**
     * {@code {{cut value [" "]}}} removes all occurrences of the argument.
     *
     * @param value the input value, or {@code null}
     * @param strip the substring to remove (defaults to a single space when {@code null})
     * @return the resulting string, or {@code ""} when {@code value} is {@code null}
     */
    @Helper.Method("cut")
    public static String cut(@Nullable Object value, @Nullable String strip) {
        if (value == null) return "";
        return value.toString().replace(strip == null ? " " : strip, "");
    }

    /**
     * {@code {{defaultIfEmpty value ["nothing"]}}} uses the fallback when the value is falsy.
     *
     * @param value the input value, or {@code null}
     * @param fallback the fallback value used when {@code value} is falsy
     * @return {@code value} as a string when truthy, or {@code fallback} (empty string if {@code null})
     */
    @Helper.Method("defaultIfEmpty")
    public static String defaultIfEmpty(@Nullable Object value, @Nullable Object fallback) {
        if (!Handlebars.Utils.isTruthy(value)) {
            return fallback == null ? "" : fallback.toString();
        }
        return String.valueOf(value);
    }

    /**
     * Joins an array, iterator or iterable ({@code {{join list ", " [prefix=""] [suffix=""]}}}), or the given
     * values ({@code {{join "a" "b" "c" ", "}}}). The separator is the last argument.
     *
     * @param args positional arguments ending with the separator string
     * @param prefix optional prefix prepended to the joined result
     * @param suffix optional suffix appended to the joined result
     * @return the joined string
     */
    @Helper.Method("join")
    public static String join(
            Object[] args,
            @Helper.Hash("prefix") @Nullable String prefix,
            @Helper.Hash("suffix") @Nullable String suffix) {
        prefix = prefix == null ? "" : prefix;
        suffix = suffix == null ? "" : suffix;
        var first = args.length == 0 ? null : args[0];
        if (first == null) return "";
        var last = args.length - 1;
        if (last == 0 || !(args[last] instanceof String separator)) {
            throw new IllegalArgumentException("found '" + (last == 0 ? null : args[last])
                    + "', expected 'separator' at param[" + Math.max(0, last - 1) + "]");
        }
        var joiner = new StringJoiner(separator, prefix, suffix);
        joiner.setEmptyValue(prefix + suffix);
        switch (first) {
            case Iterable<?> items -> items.forEach(item -> joiner.add(text(item)));
            case Iterator<?> items -> items.forEachRemaining(item -> joiner.add(text(item)));
            default -> {
                if (first.getClass().isArray()) {
                    for (var i = 0; i < Array.getLength(first); i++) {
                        joiner.add(text(Array.get(first, i)));
                    }
                } else {
                    for (var i = 0; i < last; i++) {
                        joiner.add(text(args[i]));
                    }
                }
            }
        }
        return joiner.toString();
    }

    /**
     * {@code {{trim value}}} removes leading and trailing whitespace.
     *
     * @param value the input value, or {@code null}
     * @return the trimmed string, or {@code null} when {@code value} is {@code null}
     */
    @Helper.Method("trim")
    public static @Nullable String trim(@Nullable Object value) {
        return value == null ? null : value.toString().strip();
    }

    /**
     * {@code {{startsWith value "text"}}}, usable as a subexpression.
     *
     * @param value the input value, or {@code null}
     * @param prefix the prefix to test
     * @return {@code true} if {@code value} is non-null and starts with {@code prefix}
     */
    @Helper.Method("startsWith")
    public static boolean startsWith(@Nullable Object value, @Nullable String prefix) {
        requireArgument(prefix, "prefix");
        return value != null && value.toString().startsWith(prefix);
    }

    /**
     * {@code {{endsWith value "text"}}}, usable as a subexpression.
     *
     * @param value the input value, or {@code null}
     * @param suffix the suffix to test
     * @return {@code true} if {@code value} is non-null and ends with {@code suffix}
     */
    @Helper.Method("endsWith")
    public static boolean endsWith(@Nullable Object value, @Nullable String suffix) {
        requireArgument(suffix, "suffix");
        return value != null && value.toString().endsWith(suffix);
    }

    /**
     * {@code {{repeat "-" 20 [separator=""]}}} repeats the value the given number of times.
     *
     * @param value the value to repeat, or {@code null}
     * @param count non-negative repetition count
     * @param separator optional separator placed between repetitions
     * @return the repeated string, or {@code null} when {@code value} is {@code null}
     */
    @Helper.Method("repeat")
    public static @Nullable String repeat(
            @Nullable Object value, @Nullable Number count, @Helper.Hash("separator") @Nullable String separator) {
        if (value == null) return null;
        requireArgument(count, "count");
        var times = count.intValue();
        if (times < 0) {
            throw new IllegalArgumentException("found " + times + ", expected a count of at least 0");
        }
        var text = value.toString();
        return separator == null || separator.isEmpty()
                ? text.repeat(times)
                : String.join(separator, java.util.Collections.nCopies(times, text));
    }

    /**
     * {@code {{split value [","]}}} splits on the literal separator (not a regex; default {@code ,}) into a list,
     * keeping empty items except trailing ones. Blank input gives an empty list.
     *
     * @param value the input value, or {@code null}
     * @param separator the literal delimiter (defaults to {@code ","} when {@code null} or empty)
     * @return the split list of parts
     */
    @Helper.Method("split")
    public static List<String> split(@Nullable Object value, @Nullable String separator) {
        var result = new ArrayList<String>();
        if (value == null) return result;
        var text = value.toString();
        if (text.isBlank()) return result;
        var delimiter = separator == null || separator.isEmpty() ? "," : separator;
        var offset = 0;
        for (var next = text.indexOf(delimiter); next >= 0; next = text.indexOf(delimiter, offset)) {
            result.add(text.substring(offset, next));
            offset = next + delimiter.length();
        }
        result.add(text.substring(offset));
        while (!result.isEmpty() && result.getLast().isEmpty()) {
            result.removeLast();
        }
        return result;
    }

    /**
     * {@code {{truncate value 20 [ellipsis="..."]}}} shortens to at most the given length, including the ellipsis,
     * cutting at a word boundary when there is one.
     *
     * @param value the input value, or {@code null}
     * @param length maximum target length
     * @param ellipsis suffix appended when truncated (defaults to {@code "..."})
     * @return the truncated string, or {@code null} when {@code value} is {@code null}
     */
    @Helper.Method("truncate")
    public static @Nullable String truncate(
            @Nullable Object value, @Nullable Number length, @Helper.Hash("ellipsis") @Nullable String ellipsis) {
        if (value == null) return null;
        requireArgument(length, "length");
        var text = value.toString();
        var max = length.intValue();
        if (text.length() <= max) return text;
        var suffix = ellipsis == null ? "..." : ellipsis;
        var keep = truncationIndex(text, Math.max(0, max - suffix.length()));
        var cut = text.substring(0, keep);
        if (!Character.isWhitespace(text.charAt(keep))) {
            var boundary = lastWhitespace(cut);
            if (boundary > 0) cut = cut.substring(0, boundary);
        }
        return cut.stripTrailing() + suffix;
    }

    /**
     * {@code {{escapeJs value}}} escapes for a JavaScript string or template literal, in a script block or a quoted
     * attribute, using {@link StandardEscapingStrategy#JS}. The result is already escaped, so the engine does not
     * HTML-escape it again.
     *
     * @param value the input value, or {@code null}
     * @return a {@link Handlebars.SafeString} containing the JS-escaped text, or {@code null}
     */
    @Helper.Method("escapeJs")
    public static Handlebars.@Nullable SafeString escapeJs(@Nullable Object value) {
        return escape(StandardEscapingStrategy.JS, value);
    }

    /**
     * {@code {{escapeCsv value}}} escapes a CSV field using {@link StandardEscapingStrategy#CSV}. The result is not
     * HTML-escaped by the engine, so only use it for CSV output.
     *
     * @param value the input value, or {@code null}
     * @return a {@link Handlebars.SafeString} containing the CSV-escaped field, or {@code null}
     */
    @Helper.Method("escapeCsv")
    public static Handlebars.@Nullable SafeString escapeCsv(@Nullable Object value) {
        return escape(StandardEscapingStrategy.CSV, value);
    }

    private static Handlebars.@Nullable SafeString escape(EscapingStrategy strategy, @Nullable Object value) {
        if (value == null) return null;
        return new Handlebars.SafeString(strategy.escape(value.toString()));
    }

    /**
     * {@code {{urlEncode value}}} encodes as UTF-8 for a URL query component; spaces become {@code +}.
     *
     * @param value the input value, or {@code null}
     * @return the URL-encoded string, or {@code null} when {@code value} is {@code null}
     */
    @Helper.Method("urlEncode")
    public static @Nullable String urlEncode(@Nullable Object value) {
        return value == null ? null : URLEncoder.encode(value.toString(), StandardCharsets.UTF_8);
    }

    /**
     * {@code {{substring value 11}}} or {@code {{substring value 0 10}}}.
     *
     * @param value the input value, or {@code null}
     * @param start inclusive zero-based start offset
     * @param end exclusive end offset, or {@code null} for the end of the string
     * @return the extracted substring, or {@code null} when {@code value} is {@code null}
     */
    @Helper.Method("substring")
    public static @Nullable String substring(@Nullable Object value, @Nullable Number start, @Nullable Number end) {
        if (value == null) return null;
        requireArgument(start, "start offset");
        var text = value.toString();
        return text.substring(start.intValue(), end == null ? text.length() : end.intValue());
    }

    /**
     * {@code {{lower value}}} converts the value to lower case using {@link Locale#ROOT}.
     *
     * @param value the input value, or {@code null}
     * @return the lower-cased string, or {@code null} when {@code value} is {@code null}
     */
    @Helper.Method("lower")
    public static @Nullable String lower(@Nullable Object value) {
        return value == null ? null : value.toString().toLowerCase(Locale.ROOT);
    }

    /**
     * {@code {{upper value}}} converts the value to upper case using {@link Locale#ROOT}.
     *
     * @param value the input value, or {@code null}
     * @return the upper-cased string, or {@code null} when {@code value} is {@code null}
     */
    @Helper.Method("upper")
    public static @Nullable String upper(@Nullable Object value) {
        return value == null ? null : value.toString().toUpperCase(Locale.ROOT);
    }

    /**
     * Lowercases, drops characters other than letters, digits and underscores, and converts whitespace runs to a
     * single hyphen: {@code {{slugify "Joel is a slug"}}} gives {@code joel-is-a-slug}.
     *
     * @param value the input value, or {@code null}
     * @return the slugified string, or {@code null} when {@code value} is {@code null}
     */
    @Helper.Method("slugify")
    public static @Nullable String slugify(@Nullable Object value) {
        if (value == null) return null;
        var text = value.toString().strip();
        var result = new StringBuilder(text.length());
        for (var i = 0; i < text.length(); ) {
            var cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isLetterOrDigit(cp) || cp == '_') {
                result.appendCodePoint(Character.toLowerCase(cp));
            } else if ((Character.isWhitespace(cp) || cp == '-')
                    && !result.isEmpty()
                    && result.charAt(result.length() - 1) != '-') {
                result.append('-');
            }
        }
        if (!result.isEmpty() && result.charAt(result.length() - 1) == '-') {
            result.setLength(result.length() - 1);
        }
        return result.toString();
    }

    /**
     * {@code {{stringFormat "Hello %s" name}}}, see {@link String#format(String, Object...)}.
     *
     * @param format the format string, or {@code null}
     * @param params format arguments
     * @return the formatted string, or {@code null} when {@code format} is {@code null}
     */
    @Helper.Method("stringFormat")
    public static @Nullable String stringFormat(@Nullable Object format, Object... params) {
        if (format == null) return null;
        return String.format(format.toString(), params);
    }

    /**
     * {@code {{stripTags value}}} removes all [X]HTML tags.
     *
     * @param value the input value, or {@code null}
     * @return the string without tags, or {@code null} when {@code value} is {@code null}
     */
    @Helper.Method("stripTags")
    public static @Nullable String stripTags(@Nullable Object value) {
        return value == null ? null : HTML_TAG.matcher(value.toString()).replaceAll("");
    }

    /**
     * {@code {{abbreviate value 13}}} truncates, ending with {@code ...}; the width must be at least 4.
     *
     * @param value the input value, or {@code null}
     * @param width maximum width (must be at least 4)
     * @return the abbreviated string, or {@code null} when {@code value} is {@code null}
     */
    @Helper.Method("abbreviate")
    public static @Nullable String abbreviate(@Nullable Object value, @Nullable Number width) {
        if (value == null) return null;
        requireArgument(width, "width");
        var text = value.toString();
        var max = width.intValue();
        if (max < 4) {
            throw new IllegalArgumentException("Minimum abbreviation width is 4, found " + max);
        }
        return text.length() <= max ? text : text.substring(0, truncationIndex(text, max - 3)) + "...";
    }

    /**
     * {@code {{wordWrap value 5}}} wraps at spaces using {@code \n}. Words longer than the width are not broken.
     *
     * @param value the input value, or {@code null}
     * @param length target line width
     * @return the wrapped string, or {@code null} when {@code value} is {@code null}
     */
    @Helper.Method("wordWrap")
    public static @Nullable String wordWrap(@Nullable Object value, @Nullable Number length) {
        if (value == null) return null;
        requireArgument(length, "length");
        var text = value.toString();
        var width = Math.max(1, length.intValue());
        var result = new StringBuilder();
        var offset = 0;
        while (offset < text.length()) {
            if (text.charAt(offset) == ' ') {
                offset++;
                continue;
            }
            if (text.length() - offset <= width) break;
            var wrapAt = text.lastIndexOf(' ', offset + width);
            if (wrapAt < offset) {
                wrapAt = text.indexOf(' ', offset + width);
            }
            if (wrapAt < 0) {
                result.append(text, offset, text.length());
                offset = text.length();
            } else {
                result.append(text, offset, wrapAt).append('\n');
                offset = wrapAt + 1;
            }
        }
        return result.append(text, offset, text.length()).toString();
    }

    /**
     * {@code {{replace value "..." "rocks"}}} replaces every literal occurrence.
     *
     * @param value the input value, or {@code null}
     * @param target the literal substring to replace
     * @param replacement the replacement string
     * @return the updated string, or {@code null} when {@code value} is {@code null}
     */
    @Helper.Method("replace")
    public static @Nullable String replace(
            @Nullable Object value, @Nullable String target, @Nullable String replacement) {
        if (value == null) return null;
        requireArgument(target, "target");
        requireArgument(replacement, "replacement");
        return value.toString().replace(target, replacement);
    }

    /**
     * {@code {{yesno value [yes="yes"] [no="no"] [maybe="maybe"]}}} maps true, false and null.
     *
     * @param value a {@link Boolean} or {@code null}
     * @param yes output when {@code value} is {@code true} (defaults to {@code "yes"})
     * @param no output when {@code value} is {@code false} (defaults to {@code "no"})
     * @param maybe output when {@code value} is {@code null} (defaults to {@code "maybe"})
     * @return the mapped string
     */
    @Helper.Method("yesno")
    public static String yesno(
            @Nullable Object value,
            @Helper.Hash("yes") @Nullable String yes,
            @Helper.Hash("no") @Nullable String no,
            @Helper.Hash("maybe") @Nullable String maybe) {
        if (value == null) return maybe == null ? "maybe" : maybe;
        if (!(value instanceof Boolean flag)) {
            throw new IllegalArgumentException("found '" + value + "', expected 'boolean'");
        }
        return flag ? (yes == null ? "yes" : yes) : (no == null ? "no" : no);
    }

    /**
     * {@code {{dateFormat date ["format"] ["locale"] [time="format"] [tz=zone]}}}. The format is {@code full},
     * {@code long}, {@code medium} (default), {@code short} or a {@link DateTimeFormatter} pattern; {@code time}
     * adds a time part using one of the named styles. Accepts temporal objects, {@link Date} and {@link Calendar}.
     *
     * @param value the date value, or {@code null}
     * @param format optional format
     * @param locale optional locale string
     * @param time optional time format style
     * @param tz optional time zone (string, {@link TimeZone} or {@link ZoneId})
     * @param options helper options containing the optional format, locale, {@code time}, and {@code tz}
     * @return the formatted date/time string, or {@code null} when the date value is {@code null}
     */
    @Helper.Method("dateFormat")
    public static @Nullable String dateFormat(
            @Nullable Object value,
            @Helper.Hash("format") @Nullable String format,
            @Helper.Hash("locale") @Nullable String locale,
            @Helper.Hash("time") @Nullable String time,
            @Helper.Hash("tz") @Nullable Object tz,
            Options options) {
        if (value == null) return null;
        return formatDate(
                temporal(value),
                options.timeZone(),
                options.argument(1, format),
                options.locale(options.argument(2, locale)),
                time,
                tz);
    }

    /**
     * {@code {{now ["format"] ["locale"] [time="format"] [tz=zone]}}}, see {@code dateFormat}.
     *
     * @param format optional format
     * @param locale optional locale string
     * @param time optional time format style
     * @param tz optional time zone (string, {@link TimeZone} or {@link ZoneId})
     * @param options helper options containing optional format, locale, {@code time}, and {@code tz}
     * @return the formatted current date/time from {@link Options#clock()}
     */
    @Helper.Method("now")
    public static String now(
            @Helper.Hash("format") @Nullable String format,
            @Helper.Hash("locale") @Nullable String locale,
            @Helper.Hash("time") @Nullable String time,
            @Helper.Hash("tz") @Nullable Object tz,
            Options options) {
        return formatDate(
                Instant.now(options.clock()),
                options.timeZone(),
                options.argument(0, format),
                options.locale(options.argument(1, locale)),
                time,
                tz);
    }

    /**
     * {@code {{numberFormat number ["format"] ["locale"] [groupingUsed=..] [maximumFractionDigits=..]
     * [maximumIntegerDigits=..] [minimumFractionDigits=..] [minimumIntegerDigits=..] [parseIntegerOnly=..]
     * [roundingMode="HALF_UP"]}}}. The format is {@code integer}, {@code percent}, {@code currency} or a
     * {@link DecimalFormat} pattern; the default is the locale's number format.
     *
     * @param value the number value, or {@code null}
     * @param format optional format string
     * @param locale optional locale string
     * @param groupingUsed optional grouping flag
     * @param maximumFractionDigits optional maximum fraction digits
     * @param maximumIntegerDigits optional maximum integer digits
     * @param minimumFractionDigits optional minimum fraction digits
     * @param minimumIntegerDigits optional minimum integer digits
     * @param parseIntegerOnly optional parse-integer-only flag
     * @param roundingMode optional rounding mode name
     * @param options helper options for locale resolution
     * @return the formatted number string, or {@code null} when the number value is {@code null}
     */
    @Helper.Method("numberFormat")
    public static @Nullable String numberFormat(
            @Nullable Number value,
            @Helper.Hash("format") @Nullable String format,
            @Helper.Hash("locale") @Nullable String locale,
            @Helper.Hash("groupingUsed") @Nullable Boolean groupingUsed,
            @Helper.Hash("maximumFractionDigits") @Nullable Number maximumFractionDigits,
            @Helper.Hash("maximumIntegerDigits") @Nullable Number maximumIntegerDigits,
            @Helper.Hash("minimumFractionDigits") @Nullable Number minimumFractionDigits,
            @Helper.Hash("minimumIntegerDigits") @Nullable Number minimumIntegerDigits,
            @Helper.Hash("parseIntegerOnly") @Nullable Boolean parseIntegerOnly,
            @Helper.Hash("roundingMode") @Nullable String roundingMode,
            Options options) {
        if (value == null) return null;
        var numberFormat = numberFormat(options.argument(1, format), options.locale(options.argument(2, locale)));
        if (groupingUsed != null) numberFormat.setGroupingUsed(groupingUsed);
        if (maximumFractionDigits != null) numberFormat.setMaximumFractionDigits(maximumFractionDigits.intValue());
        if (maximumIntegerDigits != null) numberFormat.setMaximumIntegerDigits(maximumIntegerDigits.intValue());
        if (minimumFractionDigits != null) numberFormat.setMinimumFractionDigits(minimumFractionDigits.intValue());
        if (minimumIntegerDigits != null) numberFormat.setMinimumIntegerDigits(minimumIntegerDigits.intValue());
        if (parseIntegerOnly != null) numberFormat.setParseIntegerOnly(parseIntegerOnly);
        if (roundingMode != null) {
            numberFormat.setRoundingMode(
                    RoundingMode.valueOf(roundingMode.trim().toUpperCase(Locale.ROOT)));
        }
        return numberFormat.format(value);
    }

    private static NumberFormat numberFormat(@Nullable String format, Locale locale) {
        var style =
                format == null || format.isBlank() ? "default" : format.trim().toLowerCase(Locale.ROOT);
        return switch (style) {
            case "default" -> NumberFormat.getInstance(locale);
            case "integer" -> NumberFormat.getIntegerInstance(locale);
            case "currency" -> NumberFormat.getCurrencyInstance(locale);
            case "percent" -> NumberFormat.getPercentInstance(locale);
            default -> new DecimalFormat(format, new DecimalFormatSymbols(locale));
        };
    }

    private static String formatDate(
            TemporalAccessor date,
            ZoneId defaultZone,
            @Nullable String format,
            Locale locale,
            @Nullable String time,
            @Nullable Object tz) {
        var pattern = format == null || format.isEmpty() ? "medium" : format;
        var dateStyle = FORMAT_STYLES.get(pattern);
        var timeStyle = time == null ? null : FORMAT_STYLES.get(time);
        DateTimeFormatter formatter;
        if (dateStyle == null) {
            formatter = DateTimeFormatter.ofPattern(pattern);
        } else if (timeStyle != null) {
            formatter = DateTimeFormatter.ofLocalizedDateTime(dateStyle, timeStyle);
        } else {
            formatter = DateTimeFormatter.ofLocalizedDate(dateStyle);
        }
        formatter = formatter.withLocale(locale);
        // Zoned values keep their own zone unless one is requested; other values use the render time zone.
        if (tz != null) {
            formatter = formatter.withZone(
                    switch (tz) {
                        case ZoneId zoneId -> zoneId;
                        case TimeZone timeZone -> timeZone.toZoneId();
                        default -> zone(tz.toString());
                    });
        } else if (date.query(TemporalQueries.zone()) == null) {
            formatter = formatter.withZone(defaultZone);
        }
        return formatter.format(date);
    }

    private static ZoneId zone(String id) {
        // TimeZone reads an ISO offset like +02:00 as GMT
        if (id.startsWith("+") || id.startsWith("-")) {
            return ZoneId.of(id);
        }
        return TimeZone.getTimeZone(id).toZoneId();
    }

    private static TemporalAccessor temporal(Object value) {
        return switch (value) {
            case TemporalAccessor temporal -> temporal;
            case Date date -> Instant.ofEpochMilli(date.getTime());
            case Calendar calendar -> calendar.toInstant();
            default ->
                throw new IllegalArgumentException(
                        "found instance of " + value.getClass().getSimpleName() + " with value '" + value
                                + "', but expected instance of TemporalAccessor");
        };
    }

    private static int truncationIndex(String text, int index) {
        if (index > 0
                && index < text.length()
                && Character.isSurrogatePair(text.charAt(index - 1), text.charAt(index))) {
            return index - 1;
        }
        return index;
    }

    private static int lastWhitespace(String text) {
        for (var i = text.length() - 1; i >= 0; i--) {
            if (Character.isWhitespace(text.charAt(i))) return i;
        }
        return -1;
    }

    private static int paddingNeeded(String text, @Nullable Number size) {
        requireArgument(size, "size");
        return Math.max(0, size.intValue()) - text.codePointCount(0, text.length());
    }

    /** Builds {@code count} characters by cycling over the pad string; a blank pad uses spaces. */
    private static String fill(int count, @Nullable String pad) {
        if (count <= 0) return "";
        var chars = pad == null || pad.isEmpty() ? " " : pad;
        var result = new StringBuilder(count);
        var offset = 0;
        for (var i = 0; i < count; i++) {
            var codePoint = chars.codePointAt(offset);
            result.appendCodePoint(codePoint);
            offset = (offset + Character.charCount(codePoint)) % chars.length();
        }
        return result.toString();
    }

    private static String capitalizeWord(String text) {
        if (text.isEmpty()) return text;
        var first = text.codePointAt(0);
        return new StringBuilder(text.length())
                .appendCodePoint(Character.toTitleCase(first))
                .append(text, Character.charCount(first), text.length())
                .toString();
    }

    private static String text(@Nullable Object value) {
        return value == null ? "" : value.toString();
    }

    private static void requireArgument(@Nullable Object value, String name) {
        requireNonNull(value, () -> "found 'null', expected '" + name + "'");
    }
}
