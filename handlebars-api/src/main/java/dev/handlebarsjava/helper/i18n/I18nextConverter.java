/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.helper.i18n;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class I18nextConverter {
    private static final Pattern ARGUMENT = Pattern.compile("\\{(\\d+)(?:\\s*,\\s*(\\w+)(?:\\s*,\\s*([^}]*))?)?\\s*}");

    private I18nextConverter() {}

    static String convert(String pattern) {
        // {{i18n}} formats a message through MessageFormat only when it gets arguments. The export cannot see that,
        // so it takes a placeholder as the sign and leaves a message without one as written.
        if (!ARGUMENT.matcher(pattern).find()) return pattern;
        var converted = ARGUMENT.matcher(pattern).replaceAll(m -> {
            var name = "arg" + m.group(1);
            var format = m.group(3) == null ? "" : m.group(3).trim();
            var spec = switch (m.group(2) == null ? "" : m.group(2)) {
                case "number" -> numberFormat(format);
                case "date" -> dateStyle("dateStyle", format);
                case "time" -> dateStyle("timeStyle", format);
                default -> "";
            };
            return Matcher.quoteReplacement("{{" + name + spec + "}}");
        });
        // MessageFormat renders '' as one quote
        return converted.replace("''", "'");
    }

    private static String numberFormat(String format) {
        return switch (format) {
            case "", "number" -> ", number";
            case "integer" -> ", number(maximumFractionDigits: 0)";
            case "percent" -> ", number(style: percent)";
            case "currency" -> ", number(style: currency)";
            default -> {
                var dot = format.indexOf('.');
                if (dot < 0) yield ", number(maximumFractionDigits: 0)";
                var fraction = format.substring(dot + 1).replaceAll("[^0#]", "");
                var min = (int) fraction.chars().filter(c -> c == '0').count();
                yield ", number(minimumFractionDigits: " + min + "; maximumFractionDigits: " + fraction.length() + ")";
            }
        };
    }

    private static String dateStyle(String option, String format) {
        return switch (format) {
            case "short", "medium", "long", "full" -> ", datetime(" + option + ": " + format + ")";
            default -> ", datetime";
        };
    }
}
