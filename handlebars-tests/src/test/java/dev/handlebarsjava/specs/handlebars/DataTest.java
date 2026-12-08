/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.specs.handlebars;

import static dev.handlebarsjava.Handlebars.Utils.mapOf;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.handlebarsjava.BlockScope;
import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.Helper;
import dev.handlebarsjava.Options;
import dev.handlebarsjava.RenderSequence;
import dev.handlebarsjava.TemplateException;
import dev.handlebarsjava.test.HandlebarsTest;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;

/** https://github.com/handlebars-lang/handlebars.js/blob/master/spec/data.js */
@DisplayName("data")
public class DataTest {

    @Helper.Provider
    public static class Helper00 {
        public static String hello(Map<String, Object> input, Options options) {
            return options.data("adjective") + " " + input.get("noun");
        }
    }

    @HandlebarsTest
    @DisplayName("passing in data to a compiled function that expects data - works with helpers")
    void passingindatatoacompiledfunctionthatexpectsdataworkswithhelpers() {
        expectTemplate("{{hello}}")
                .withHelpers(Helper00.class)
                .withData("adjective", "happy")
                .withInput(mapOf("noun", "cat"))
                .rendersTo("happy cat");
    }

    @HandlebarsTest
    @DisplayName("data can be looked up via @foo")
    void datacanbelookedupviafoo() {
        expectTemplate("{{@hello}}")
                .withHelpers(Helper00.class)
                .withData("hello", "hello")
                .rendersTo("hello");
    }

    @Helper.Provider
    public static class Let {
        public static RenderSequence let(Options options) {
            return options.fn(options.context, new BlockScope(options.hash));
        }
    }

    @HandlebarsTest
    @DisplayName("deep @foo triggers automatic top-level data")
    void deeptriggersautomatictopleveldata() {
        expectTemplate("{{#let world=\"world\"}}{{#if foo}}{{#if foo}}Hello {{@world}}{{/if}}{{/if}}{{/let}}")
                .withHelpers(Let.class)
                .withInput(mapOf("foo", true))
                .rendersTo("Hello world");
    }

    @Helper.Provider
    public static class Helper02 {
        public static String hello(String noun) {
            return "Hello " + noun;
        }
    }

    @HandlebarsTest
    @DisplayName("parameter data can be looked up via @foo")
    void parameterdatacanbelookedupviafoo() {
        expectTemplate("{{hello @world}}")
                .withHelpers(Helper02.class)
                .withData("world", "world")
                .rendersTo("Hello world");
    }

    @Helper.Provider
    public static class Helper03 {
        public static String hello(Options options) {
            return "Hello " + options.hash("noun");
        }
    }

    @HandlebarsTest
    @DisplayName("hash values can be looked up via @foo")
    void hashvaluescanbelookedupviafoo() {
        expectTemplate("{{ hello noun=@world }}")
                .withHelpers(Helper03.class)
                .withData("world", "world")
                .rendersTo("Hello world");
    }

    @HandlebarsTest
    @DisplayName("nested parameter data can be looked up via @foo.bar")
    void nestedparameterdatacanbelookedupviafoobar() {
        expectTemplate("{{hello @world.bar}}")
                .withHelpers(Helper02.class)
                .withData("world", mapOf("bar", "world"))
                .rendersTo("Hello world");
    }

    @HandlebarsTest
    @DisplayName("nested parameter data does not fail with @world.bar")
    void nestedparameterdatadoesnotfailwithworldbar() {
        expectTemplate("{{hello @world.bar}}")
                .withHelpers(Helper02.class)
                .withData("foo", mapOf("bar", "world"))
                .rendersTo("Hello null");
    }

    @HandlebarsTest
    @DisplayName("parameter data throws when using complex scope references")
    void parameterdatathrowswhenusingcomplexscopereferences() {
        assertThrows(
                TemplateException.class,
                () -> expectTemplate("{{#goodbyes}}{{text}} cruel {{@foo/../name}}! {{/goodbyes}}")
                        .rendersTo(""));
    }

    @HandlebarsTest
    @DisplayName("data is inherited downstream")
    void dataisinheriteddownstream() {
        expectTemplate("{{#let foo=1 bar=2}}{{#let foo=bar.baz}}{{@bar}}{{@foo}}{{/let}}{{@foo}}{{/let}}")
                .withHelpers(Let.class)
                .withInput(mapOf("bar", mapOf("baz", "hello world")))
                .rendersTo("2hello world1");
    }

    @HandlebarsTest
    @DisplayName("passing in data to a compiled function that expects data - works with helpers in partials")
    void passingindatatoacompiledfunctionthatexpectsdataworkswithhelpersinpartials() {
        expectTemplate("{{>myPartial}}")
                .withHelpers(Helper00.class)
                .withPartial("myPartial", "{{hello}}")
                .withInput(mapOf("noun", "cat"))
                .withData("adjective", "happy")
                .rendersTo("happy cat");
    }

    @Helper.Provider
    public static class Helper04 {
        public static String hello(Object noun, Options options) {
            return options.data("adjective")
                    + " "
                    + noun
                    + (Handlebars.Utils.isTruthy(options.context(Map.class).get("exclaim")) ? "!" : "");
        }
    }

    @HandlebarsTest
    @DisplayName("passing in data to a compiled function that expects data - works with helpers and" + " parameters")
    void passingindatatoacompiledfunctionthatexpectsdataworkswithhelpersandparameters() {
        expectTemplate("{{hello world}}")
                .withHelpers(Helper04.class)
                .withInput(mapOf("exclaim", true, "world", "world"))
                .withData("adjective", "happy")
                .rendersTo("happy world!");
    }

    @Helper.Provider
    public static class Helper05 {
        public static String world(Map<String, Object> input, Options options) {
            return options.data("adjective") + " world" + (Handlebars.Utils.isTruthy(input.get("exclaim")) ? "!" : "");
        }

        public static RenderSequence hello(Options options) {
            return options.fn();
        }
    }

    @HandlebarsTest
    @DisplayName("passing in data to a compiled function that expects data - works with block helpers")
    void passingindatatoacompiledfunctionthatexpectsdataworkswithblockhelpers() {
        expectTemplate("{{#hello}}{{world}}{{/hello}}")
                .withHelpers(Helper05.class)
                .withInput(mapOf("exclaim", true))
                .withData("adjective", "happy")
                .rendersTo("happy world!");
    }

    @Helper.Provider
    public static class Helper06 {
        public static String world(Object thing, Options options) {
            return options.data("adjective")
                    + " "
                    + thing
                    + options.context(Map.class).getOrDefault("exclaim", "");
        }

        public static RenderSequence hello(Options options) {
            return options.fn(Map.of("exclaim", "?"));
        }
    }

    @HandlebarsTest
    @DisplayName("passing in data to a compiled function that expects data - works with block helpers that use" + " ..")
    void passingindatatoacompiledfunctionthatexpectsdataworkswithblockhelpersthatuse() {
        expectTemplate("{{#hello}}{{world ../zomg}}{{/hello}}")
                .withHelpers(Helper06.class)
                .withInput(mapOf("exclaim", true, "zomg", "world"))
                .withData("adjective", "happy")
                .rendersTo("happy world?");
    }

    @Helper.Provider
    public static class Helper07 {
        public static String world(Object thing, Options options) {
            return options.data("adjective")
                    + " "
                    + thing
                    + options.context(Map.class).getOrDefault("exclaim", "");
        }

        public static RenderSequence hello(Options options) {
            return options.fn(Map.of("exclaim", "?"));
        }
    }

    @HandlebarsTest
    @DisplayName("passing in data to a compiled function that expects data - data is passed to with block"
            + " helpers where children use ..")
    void passingindatatoacompiledfunctionthatexpectsdatadataispassedtowithblockhelperswherechildrenuse() {
        expectTemplate("{{#hello}}{{world ../zomg}}{{/hello}}")
                .withHelpers(Helper07.class)
                .withInput(mapOf("exclaim", true, "zomg", "world"))
                .withData("adjective", "happy")
                .rendersTo("happy world?");
    }

    @Helper.Provider
    public static class Helper08 {
        public static String hello(Options options) {
            return options.data("accessData") + " " + options.fn(Map.of("exclaim", "?"));
        }

        public static String world(String thing, Options options) {
            return options.data("adjective")
                    + " "
                    + thing
                    + options.context(Map.class).getOrDefault("exclaim", "");
        }
    }

    @HandlebarsTest
    @DisplayName("passing in data to a compiled function that expects data - data is passed to with block"
            + " helpers where children use ..")
    void passingindatatoacompiledfunctionthatexpectsdatadataispassedtowithblockhelperswherechildrenuse2() {
        expectTemplate("{{#hello}}{{world ../zomg}}{{/hello}}")
                .withHelpers(Helper08.class)
                .withInput(mapOf("exclaim", true, "zomg", "world"))
                .withData(mapOf("adjective", "happy", "accessData", "#win"))
                .rendersTo("#win happy world?");
    }

    @Helper.Provider
    public static class Helper09 {
        public static CharSequence hello(Options options) {
            return options.fn(Map.of("exclaim", "?", "zomg", "world"), new BlockScope(Map.of("adjective", "sad")));
        }

        public static String world(String thing, Options options) {
            return options.data("adjective")
                    + " "
                    + thing
                    + options.context(Map.class).getOrDefault("exclaim", "");
        }
    }

    @HandlebarsTest
    @DisplayName("you can override inherited data when invoking a helper")
    void youcanoverrideinheriteddatawheninvokingahelper() {
        expectTemplate("{{#hello}}{{world zomg}}{{/hello}}")
                .withHelpers(Helper09.class)
                .withInput(mapOf("exclaim", true, "zomg", "planet"))
                .withData("adjective", "happy")
                .rendersTo("sad world?");
    }

    @Helper.Provider
    public static class Helper10 {
        public static CharSequence hello(Options options) {
            return options.fn(Map.of("exclaim", "?"), new BlockScope(Map.of("adjective", "sad")));
        }

        public static String world(String thing, Options options) {
            return options.data("adjective")
                    + " "
                    + thing
                    + options.context(Map.class).getOrDefault("exclaim", "");
        }
    }

    @HandlebarsTest
    @DisplayName("you can override inherited data when invoking a helper with depth")
    void youcanoverrideinheriteddatawheninvokingahelperwithdepth() {
        expectTemplate("{{#hello}}{{world ../zomg}}{{/hello}}")
                .withHelpers(Helper10.class)
                .withInput(mapOf("exclaim", true, "zomg", "world"))
                .withData("adjective", "happy")
                .rendersTo("sad world?");
    }

    @HandlebarsTest
    @DisplayName("the root context can be looked up via @root")
    void therootcontextcanbelookedupviaroot() {
        expectTemplate("{{@root.foo}}")
                .withHelpers(Helper10.class)
                .withInput(mapOf("foo", "hello"))
                .withData(Map.of())
                .rendersTo("hello");
    }

    @HandlebarsTest
    @DisplayName("passed root values take priority")
    void passedrootvaluestakepriority() {
        expectTemplate("{{@root.foo}}")
                .withInput(mapOf("foo", "should not be used"))
                .withData(Map.of("root", mapOf("foo", "hello")))
                .rendersTo("hello");
    }

    @HandlebarsTest
    @DisplayName("nesting the root context can be looked up via @root")
    void nestingtherootcontextcanbelookedupviaroot() {
        expectTemplate("{{#helper}}{{#helper}}{{@./depth}} {{@../depth}}" + " {{@../../depth}}{{/helper}}{{/helper}}")
                .withInput(mapOf("foo", "hello"))
                .withHelper("helper", (options) -> {
                    int depth = options.data("depth");
                    return options.fn(options.context, new BlockScope(Map.of("depth", depth + 1)));
                })
                .withData(Map.of("depth", 0))
                .rendersTo("2 1 0");
    }
}
