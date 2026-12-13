/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.specs.handlebars;

import static dev.handlebarsjava.Handlebars.Utils.mapOf;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;

import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.HandlebarsDifference;
import dev.handlebarsjava.Helper;
import dev.handlebarsjava.test.HandlebarsTest;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.DisplayName;

/** https://github.com/handlebars-lang/handlebars.js/blob/master/spec/subexpressions.js */
@DisplayName("subexpressions")
public class SubexpressionsTest {
    @HandlebarsTest
    @DisplayName("arg-less helper")
    void arglesshelper() {
        expectTemplate("{{foo (bar)}}!")
                .withHelper("foo", (options) -> options.argument(0).toString() + options.argument(0))
                .withHelper("bar", (options) -> "LOL")
                .rendersTo("LOLLOL!");
    }

    @Helper.Provider
    public static class Sub00 {
        public static boolean equal(Object a, Object b) {
            return Objects.equals(a, b);
        }

        public static String blog(Object value) {
            return "val is " + value;
        }
    }

    @HandlebarsTest
    @DisplayName("helper w args")
    void helperwargs() {
        expectTemplate("{{blog (equal a b)}}")
                .withHelper("blog", (options) -> "val is " + options.argument(0))
                .withHelper("equal", (options) -> Objects.equals(options.argument(0), options.argument(1)))
                .withInput(mapOf("bar", "LOL"))
                .rendersTo("val is true");

        expectTemplate("{{blog (equal a b)}}")
                .withHelpers(Sub00.class)
                .withInput(mapOf("bar", "LOL"))
                .rendersTo("val is true");
    }

    @Helper.Provider
    public static class Sub01 {
        public static boolean equal(Object a, Object b) {
            return Objects.equals(a, b);
        }

        public static String blog(Object val, Object that, Object theOther) {
            return "val is " + val + ", " + that + " and " + theOther;
        }
    }

    public record Model00(String bat, String bar) {}

    public record Model01(String bar, Model00 baz) {}

    @HandlebarsTest
    @DisplayName("mixed paths and helpers")
    void mixedpathsandhelpers() {
        expectTemplate("{{blog baz.bat (equal a b) baz.bar}}")
                .withHelper(
                        "blog",
                        (options) -> "val is "
                                + options.argument(0)
                                + ", "
                                + options.argument(1)
                                + " and "
                                + options.argument(2))
                .withHelper("equal", (options) -> Objects.equals(options.argument(0), options.argument(1)))
                .withInput(mapOf("bar", "LOL", "baz", mapOf("bat", "foo!", "bar", "bar!")))
                .rendersTo("val is foo!, true and bar!");

        // built-in eq
        expectTemplate("{{blog baz.bat (eq a b) baz.bar}}")
                .withHelper(
                        "blog",
                        (options) -> "val is "
                                + options.argument(0)
                                + ", "
                                + options.argument(1)
                                + " and "
                                + options.argument(2))
                .withInput(mapOf("bar", "LOL", "baz", mapOf("bat", "foo!", "bar", "bar!")))
                .rendersTo("val is foo!, true and bar!");

        expectTemplate("{{blog baz.bat (equal a b) baz.bar}}")
                .withHelpers(Sub01.class)
                .withInput(mapOf("bar", "LOL", "baz", mapOf("bat", "foo!", "bar", "bar!")))
                .rendersTo("val is foo!, true and bar!");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.SubexpressionsTest$Model01}}
            {{blog baz.bat (equal a b) baz.bar}}\
            """)
                .withHelpers(Sub01.class)
                .withInput(new Model01("LOL", new Model00("foo!", "bar!")))
                .rendersTo("val is foo!, true and bar!");
    }

    @HandlebarsTest
    @DisplayName("supports much nesting")
    void supportsmuchnesting() {
        expectTemplate("{{blog (equal (equal true true) true)}}")
                .withHelper("blog", (options) -> "val is " + options.argument(0))
                .withHelper("equal", (options) -> Objects.equals(options.argument(0), options.argument(1)))
                .withInput(mapOf("bar", "LOL"))
                .rendersTo("val is true");

        expectTemplate("{{blog (eq (eq true true) true)}}")
                .withHelper("blog", (options) -> "val is " + options.argument(0))
                .withInput(mapOf("bar", "LOL"))
                .rendersTo("val is true");

        expectTemplate("{{blog (equal (equal true true) true)}}")
                .withHelpers(Sub00.class)
                .withInput(mapOf("bar", "LOL"))
                .rendersTo("val is true");
    }

    @HandlebarsTest
    @DisplayName("Complex subexpressions")
    void complexsubexpressions() {
        var context = mapOf("a", "a", "b", "b", "c", mapOf("c", "c"), "d", "d", "e", mapOf("e", "e"));
        Map<String, Helper> helpers = Map.of(
                "dash", (options) -> options.argument(0) + "-" + options.argument(1),
                "concat", (options) -> options.argument(0).toString() + options.argument(1));
        expectTemplate("{{dash 'abc' (concat a b)}}")
                .withHelpers(helpers)
                .withInput(context)
                .rendersTo("abc-ab");

        expectTemplate("{{dash d (concat a b)}}")
                .withHelpers(helpers)
                .withInput(context)
                .rendersTo("d-ab");

        expectTemplate("{{dash c.c (concat a b)}}")
                .withInput(context)
                .withHelpers(helpers)
                .rendersTo("c-ab");

        expectTemplate("{{dash (concat a b) c.c}}")
                .withInput(context)
                .withHelpers(helpers)
                .rendersTo("ab-c");

        expectTemplate("{{dash (concat a e.e) c.c}}")
                .withInput(context)
                .withHelpers(helpers)
                .rendersTo("ae-c");
    }

    @HandlebarsTest
    @DisplayName("provides each nested helper invocation its own options hash")
    void provideseachnestedhelperinvocationitsownoptionshash() {
        var uniqueOptions = new HashSet<>();
        expectTemplate("{{equal (equal true true) true}}")
                .withHelper("equal", (options) -> {
                    if (!uniqueOptions.add(options)) {
                        throw new IllegalStateException("Duplicate options hash");
                    }
                    return Objects.equals(options.argument(0), options.argument(1));
                })
                .rendersTo("true");
    }

    @HandlebarsTest
    @DisplayName("with hashes")
    void withhashes() {
        expectTemplate("{{blog (equal (equal true true) true fun='yes')}}")
                .withHelper("blog", (options) -> "val is " + options.argument(0))
                .withHelper("equal", (options) -> Objects.equals(options.argument(0), options.argument(1)))
                .withInput(mapOf("bar", "LOL"))
                .rendersTo("val is true");
    }

    @Helper.Provider
    public static class Sub02 {
        public static boolean equal(Object a, Object b) {
            return Objects.equals(a, b);
        }

        public static String blog(Object fun) {
            return "val is " + fun;
        }
    }

    @HandlebarsTest
    @DisplayName("as hashes")
    void ashashes() {
        expectTemplate("{{blog fun=(equal (blog fun=1) 'val is 1')}}")
                .withHelper("blog", (options) -> "val is " + options.hash("fun"))
                .withHelper("equal", (options) -> Objects.equals(options.argument(0), options.argument(1)))
                .rendersTo("val is true");

        expectTemplate("{{blog fun=(equal (blog fun=1) 'val is 1')}}")
                .withHelpers(Sub02.class)
                .rendersTo("val is true");
    }

    @HandlebarsTest
    @DisplayName("multiple subexpressions in a hash")
    void multiplesubexpressionsinahash() {
        expectTemplate("{{input aria-label=(t \"Name\") placeholder=(t \"Example User\")}}")
                .withHelper("input", (options) -> {
                    var ariaLabel = Handlebars.Utils.escapeExpression(options.hash("aria-label"));
                    var placeholder = Handlebars.Utils.escapeExpression(options.hash("placeholder"));
                    return new Handlebars.SafeString(
                            "<input aria-label=\"" + ariaLabel + "\" placeholder=\"" + placeholder + "\" />");
                })
                .withHelper("t", (options) -> new Handlebars.SafeString(options.argument(0)))
                .rendersTo("<input aria-label=\"Name\" placeholder=\"Example User\" />");
    }

    @HandlebarsTest
    @DisplayName("multiple subexpressions in a hash with context")
    void multiplesubexpressionsinahashwithcontext() {
        expectTemplate("{{input aria-label=(t item.field) placeholder=(t item.placeholder)}}")
                .withHelper("input", (options) -> {
                    var ariaLabel = Handlebars.Utils.escapeExpression(options.hash("aria-label"));
                    var placeholder = Handlebars.Utils.escapeExpression(options.hash("placeholder"));
                    return new Handlebars.SafeString(
                            "<input aria-label=\"" + ariaLabel + "\" placeholder=\"" + placeholder + "\" />");
                })
                .withHelper("t", (options) -> new Handlebars.SafeString(options.argument(0)))
                .withInput(mapOf("item", mapOf("field", "Name", "placeholder", "Example User")))
                .rendersTo("<input aria-label=\"Name\" placeholder=\"Example User\" />");
    }

    public record Model02(String bar) {}

    @HandlebarsTest
    @DisplayName("subexpression functions on the context")
    void subexpressionfunctionsonthecontext() {
        // reflective
        expectTemplate("{{foo (bar)}}!")
                .withHelper("foo", (options) -> options.argument(0).toString() + options.argument(0))
                .withInput(new Model02("LOL"))
                .rendersTo("LOLLOL!");

        // static
        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.SubexpressionsTest$Model02}}
            {{foo (bar)}}!\
            """)
                .withHelper("foo", (options) -> options.argument(0).toString() + options.argument(0))
                .withInput(new Model02("LOL"))
                .rendersTo("LOLLOL!");
    }

    @HandlebarsTest
    @DisplayName("subexpressions can't just be property lookups")
    @HandlebarsDifference("""
            handlebars.js throws for "subexpressions can't just be property lookups" because a JS property is data and
            a function is callable. In Java a Map value or accessor is already the "function on the context", so a
            property that exists resolves.
            """)
    void subexpressionsCantJustBePropertyLookups() {
        // Map value resolves to the value, not a function call, so this is valid in Java.
        expectTemplate("{{foo (bar)}}!")
                .withHelper("foo", (options) -> options.argument(0).toString() + options.argument(0))
                .withInput(Map.of("bar", "LOL"))
                .rendersTo("LOLLOL!");
    }
}
