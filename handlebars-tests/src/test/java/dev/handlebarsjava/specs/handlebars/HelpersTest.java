/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.specs.handlebars;

import static dev.handlebarsjava.Handlebars.Utils.mapOf;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.handlebarsjava.*;
import dev.handlebarsjava.TemplateException;
import dev.handlebarsjava.test.HandlebarsTest;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;

/** https://github.com/handlebars-lang/handlebars.js/blob/master/spec/helpers.js */
@DisplayName("helpers")
public class HelpersTest {

    @Helper.Provider
    public static class ComplexLookupHelper {
        public static String link(String prefix, Options options) {
            Map<String, Object> ctx = options.context(Map.class);
            return "<a href=\"" + prefix + "/" + ctx.get("url") + "\">" + ctx.get("text") + "</a>";
        }
    }

    @HandlebarsTest
    @DisplayName("helper with complex lookup")
    void helperWithComplexLookup() {
        expectTemplate("{{#goodbyes}}{{{link ../prefix}}}{{/goodbyes}}")
                .withHelpers(ComplexLookupHelper.class)
                .withInput(Map.of("prefix", "/root", "goodbyes", List.of(Map.of("text", "Goodbye", "url", "goodbye"))))
                .rendersTo("<a href=\"/root/goodbye\">Goodbye</a>");
    }

    @Helper.Provider
    public static class Helper00 {
        public static CharSequence raw(Options options) {
            return options.fn();
        }
    }

    @HandlebarsTest
    @DisplayName("helper for raw block gets raw content")
    void helperForRawBlockGetsRawContent() {
        expectTemplate("{{{{raw}}}} {{test}} {{{{/raw}}}}")
                .withHelpers(Helper00.class)
                .withInput(Map.of("test", "hello"))
                .rendersTo(" {{test}} ");
    }

    @Helper.Provider
    public static class Helper01 {
        public static CharSequence raw(int a, int b, int c, Options options) {
            return options.fn().toString() + a + b + c;
        }
    }

    @HandlebarsTest
    @DisplayName("helper for raw block gets parameters")
    void helperForRawBlockGetsParameters() {
        expectTemplate("{{{{raw 1 2 3}}}} {{test}} {{{{/raw}}}}")
                .withHelpers(Helper01.class)
                .withInput(Map.of("test", "hello"))
                .rendersTo(" {{test}} 123");
    }

    @Helper.Provider
    public static class Helper02 {
        public static CharSequence identity(Options options) {
            return options.fn();
        }
    }

    @HandlebarsTest
    @DisplayName("helper for nested raw block gets raw content")
    void helperForNestedRawBlockGetsRawContent() {
        expectTemplate("{{{{identity}}}} {{{{b}}}} {{{{/b}}}} {{{{/identity}}}}")
                .withHelpers(Helper02.class)
                .rendersTo(" {{{{b}}}} {{{{/b}}}} ");
    }

    @HandlebarsTest
    @DisplayName("helper for nested raw block works with empty content")
    void helperfornestedrawblockworkswithemptycontent() {
        expectTemplate("{{{{identity}}}}{{{{/identity}}}}")
                .withHelpers(Helper02.class)
                .rendersTo("");
    }

    @HandlebarsTest
    @DisplayName("helper for nested raw block closes after first matching close")
    void helperfornestedrawblockclosesafterfirstmatchingclose() {
        expectTemplate("{{{{identity}}}}abc{{{{/identity}}}} {{{{identity}}}}abc{{{{/identity}}}}")
                .withHelpers(Helper02.class)
                .rendersTo("abc abc");
    }

    @HandlebarsTest
    @DisplayName("helper for nested raw block throw exception when with missing closing braces")
    void helperfornestedrawblockthrowexceptionwhenwithmissingclosingbraces() {
        assertThrows(
                TemplateException.class,
                () -> expectTemplate("{{{{a}}}} {{{{/a").rendersTo("abc abc"));
    }

    @Helper.Provider
    public static class Helper03 {
        public static String goodbyes(Options options) throws Exception {
            var out = new StringBuilder();
            String[] byes = {"Goodbye", "goodbye", "GOODBYE"};
            for (String bye : byes) {
                out.append(bye).append(" ").append(options.fn()).append("! ");
            }
            return out.toString();
        }
    }

    @HandlebarsTest
    @DisplayName("helper block with identical context")
    void helperBlockWithIdenticalContext() {
        expectTemplate("{{#goodbyes}}{{name}}{{/goodbyes}}")
                .withHelpers(Helper03.class)
                .withInput(Map.of("name", "Alan"))
                .rendersTo("Goodbye Alan! goodbye Alan! GOODBYE Alan! ");
    }

    @Helper.Provider
    public static class Helper04 {
        public static String goodbyes(Options options) throws Exception {
            var out = new StringBuilder();
            String[] byes = {"Goodbye", "goodbye", "GOODBYE"};
            for (String bye : byes) {
                out.append(bye).append(" ").append(options.fn(Map.of())).append("! ");
            }
            return out.toString();
        }
    }

    @HandlebarsTest
    @DisplayName("helper block with complex lookup expression")
    void helperBlockWithComplexLookupExpression() {
        expectTemplate("{{#goodbyes}}{{../name}}{{/goodbyes}}")
                .withHelpers(Helper04.class)
                .withInput(Map.of("name", "Alan"))
                .rendersTo("Goodbye Alan! goodbye Alan! GOODBYE Alan! ");
    }

    @Helper.Provider
    public static class Helper05 {
        public static String link(String prefix, Options options) {
            Map<String, Object> ctx = options.context(Map.class);
            return "<a href=\"" + prefix + "/" + ctx.get("url") + "\">" + options.fn(ctx) + "</a>";
        }
    }

    @HandlebarsTest
    @DisplayName("helper with complex lookup and nested template")
    void helperWithComplexLookupAndNestedTemplate() {
        expectTemplate("{{#goodbyes}}{{#link ../prefix}}{{text}}{{/link}}{{/goodbyes}}")
                .withHelpers(Helper05.class)
                .withInput(Map.of("prefix", "/root", "goodbyes", List.of(Map.of("text", "Goodbye", "url", "goodbye"))))
                .rendersTo("<a href=\"/root/goodbye\">Goodbye</a>");
    }

    @Helper.Provider
    public static class Helper06 {
        public static String link(String prefix, Options options) {
            Map<String, Object> ctx = options.context(Map.class);
            return "<a href=\"" + prefix + "/" + ctx.get("url") + "\">" + options.fn(ctx) + "</a>";
        }
    }

    @HandlebarsTest
    @DisplayName("helper with complex lookup and nested template in VM+Compiler")
    void helperwithcomplexlookupandnestedtemplateinVMCompiler() {
        expectTemplate("{{#goodbyes}}{{#link ../prefix}}{{text}}{{/link}}{{/goodbyes}}")
                .withHelpers(Helper06.class)
                .withInput(Map.of("prefix", "/root", "goodbyes", List.of(Map.of("text", "Goodbye", "url", "goodbye"))))
                .rendersTo("<a href=\"/root/goodbye\">Goodbye</a>");
    }

    @Helper.Provider
    public static class Helper07 {
        public static Object nothere(Options options) {
            return null;
        }
    }

    @HandlebarsTest
    @DisplayName("helper returning undefined value")
    void helperReturningUndefinedValue() {
        expectTemplate(" {{nothere}}").withHelpers(Helper07.class).rendersTo(" ");

        expectTemplate(" {{#nothere}}{{/nothere}}").withHelpers(Helper07.class).rendersTo("");
    }

    @HandlebarsTest
    @DisplayName("block helper executed")
    void blockHelper() {
        expectTemplate("{{#goodbyes}}{{text}}! {{/goodbyes}}cruel {{world}}!")
                .withInput(Map.of("world", "world"))
                .withHelper("goodbyes", (options) -> options.fn(Map.of("text", "GOODBYE")))
                .rendersTo("GOODBYE! cruel world!");
    }

    @Helper.Provider
    public static class Helper08 {
        public static String form(Options options) throws Exception {
            return "<form>" + options.fn() + "</form>";
        }
    }

    @HandlebarsTest
    @DisplayName("block helper staying in the same context")
    void blockHelperStayingInTheSameContext() {
        expectTemplate("{{#form}}<p>{{name}}</p>{{/form}}")
                .withHelpers(Helper08.class)
                .withInput(Map.of("name", "Yehuda"))
                .rendersTo("<form><p>Yehuda</p></form>");
    }

    public record View00(String name, int id) {
        public String link() {
            return "<a href=\"/people/" + id + "\">" + name + "</a>";
        }
    }

    public record View01(List<View00> people) {}

    public record Model00(String name, int id) {}

    public record Model01(List<Model00> people) {}

    @Helper.Provider
    public record Helper09() {
        public static String link(Model00 self, Options options) {
            return "<a href=\"/people/" + self.id + "\">" + options.fn(self) + "</a>";
        }
    }

    @HandlebarsTest
    @DisplayName("block helper should have context in this")
    void blockhelpershouldhavecontextinthis() {
        expectTemplate("<ul>{{#people}}<li>{{#link}}{{name}}{{/link}}</li>{{/people}}</ul>")
                .withHelper(
                        "link",
                        (Options options) -> RenderSequence.builder()
                                .append("<a href=\"/people/")
                                .append(((Map<?, ?>) options.context).get("id"))
                                .append("\">")
                                .append(options.fn())
                                .append("</a>")
                                .build())
                .withInput(mapOf("people", List.of(mapOf("name", "Alan", "id", 1), mapOf("name", "Yehuda", "id", 2))))
                .rendersTo("<ul><li><a href=\"/people/1\">Alan</a></li><li><a"
                        + " href=\"/people/2\">Yehuda</a></li></ul>");

        // Type-Safe Alternative #1
        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.HelpersTest$View01}}
            <ul>{{#people}}<li>{{{link}}}</li>{{/people}}</ul>\
            """)
                .withInput(new View01(List.of(new View00("Alan", 1), new View00("Yehuda", 2))))
                .rendersTo("<ul><li><a href=\"/people/1\">Alan</a></li><li><a"
                        + " href=\"/people/2\">Yehuda</a></li></ul>");
        // Type-Safe Alternative #2
        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.HelpersTest$Model01}}
            <ul>{{#people}}<li>{{#link}}{{name}}{{/link}}</li>{{/people}}</ul>\
            """)
                .withInput(new Model01(List.of(new Model00("Alan", 1), new Model00("Yehuda", 2))))
                .withHelpers(Helper09.class)
                .rendersTo("<ul><li><a href=\"/people/1\">Alan</a></li><li><a"
                        + " href=\"/people/2\">Yehuda</a></li></ul>");
    }

    @HandlebarsTest
    @DisplayName("block helper for undefined value")
    void blockhelperforundefinedvalue() {
        expectTemplate("{{#empty}}shouldn't render{{/empty}}").rendersTo("");
    }

    @Helper.Provider
    public static class FormHelper01 {
        public static String form(Object context, Options options) throws Exception {
            return "<form>" + options.fn(context) + "</form>";
        }
    }

    @HandlebarsTest
    @DisplayName("block helper passing a new context")
    void blockHelperPassingExplicitContext() {
        expectTemplate("{{#form yehuda}}<p>{{name}}</p>{{/form}}")
                .withHelpers(FormHelper01.class)
                .withInput(Map.of("yehuda", Map.of("name", "Yehuda")))
                .rendersTo("<form><p>Yehuda</p></form>");
    }

    @HandlebarsTest
    @DisplayName("block helper passing a complex path context")
    void blockHelperPassingComplexPathContext() {
        expectTemplate("{{#form yehuda/cat}}<p>{{name}}</p>{{/form}}")
                .withHelpers(FormHelper01.class)
                .withInput(Map.of("yehuda", Map.of("name", "Yehuda", "cat", Map.of("name", "Harold"))))
                .rendersTo("<form><p>Harold</p></form>");
    }

    @HandlebarsTest
    @DisplayName("nested block helpers")
    void nestedblockhelpers() {
        expectTemplate("{{#form yehuda}}<p>{{name}}</p>{{#link}}Hello{{/link}}{{/form}}")
                .withHelper(
                        "link",
                        (options) -> "<a href=\"" + ((Map) options.context).get("name") + "\">" + options.fn() + "</a>")
                .withHelper("form", (options) -> "<form>" + options.fn(options.argument(0)) + "</form>")
                .withInput(mapOf("yehuda", Map.of("name", "Yehuda")))
                .rendersTo("<form><p>Yehuda</p><a href=\"Yehuda\">Hello</a></form>");
    }

    @Helper.Provider
    public static class Helper10 {
        public static String list(List<Map<String, Object>> list, Options options) throws Exception {
            if (!list.isEmpty()) {
                var out = new StringBuilder("<ul>");
                for (var item : list) {
                    out.append("<li>").append(options.fn(item)).append("</li>");
                }
                out.append("</ul>");
                return out.toString();
            } else {
                return "<p>" + options.inverse() + "</p>";
            }
        }
    }

    @HandlebarsTest
    @DisplayName("block helper inverted sections")
    void blockHelperInvertedSections() {
        var template = "{{#list people}}{{name}}{{^}}<em>Nobody's here</em>{{/list}}";

        expectTemplate(template)
                .withHelpers(Helper10.class)
                .withInput(Map.of("people", List.of(Map.of("name", "Alan"), Map.of("name", "Yehuda"))))
                .rendersTo("<ul><li>Alan</li><li>Yehuda</li></ul>");

        expectTemplate(template)
                .withHelpers(Helper10.class)
                .withInput(Map.of("people", List.of()))
                .rendersTo("<p><em>Nobody's here</em></p>");

        expectTemplate("{{#list people}}Hello{{^}}{{message}}{{/list}}")
                .withHelpers(Helper10.class)
                .withInput(Map.of("people", List.of(), "message", "Nobody's here"))
                .rendersTo("<p>Nobody&#x27;s here</p>");
    }

    public record Model03(String helper, Model03 hash) {}

    @HandlebarsTest
    @DisplayName("pathed lambas with parameters")
    void pathedlambaswithparameters() {
        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.HelpersTest$Model03}}
            {{./helper 1}}\
            """)
                .withHelper("./helper", (options) -> "fail")
                .withInput(new Model03("winning", null))
                .rendersTo("winning");

        expectTemplate("""
            {{./helper 1}}\
            """)
                .withHelper("./helper", (options) -> "fail")
                .withInput(mapOf("helper", "winning"))
                .rendersTo("winning");

        expectTemplate("""
            {{@model dev.handlebarsjava.specs.handlebars.HelpersTest$Model03}}
            {{hash/helper 1}}\
            """)
                .withHelper("./helper", (options) -> "fail")
                .withInput(new Model03(null, new Model03("winning", null)))
                .rendersTo("winning");

        expectTemplate("""
            {{hash/helper 1}}\
            """)
                .withHelper("./helper", (options) -> "fail")
                .withInput(mapOf("hash", mapOf("helper", "winning")))
                .rendersTo("winning");
    }

    @HandlebarsTest
    @DisplayName("providing a helpers hash")
    void providingahelpershash() {
        expectTemplate("Goodbye {{cruel}} {{world}}!")
                .withHelper("world", (options) -> "world")
                .withInput(mapOf("cruel", "cruel"))
                .rendersTo("Goodbye cruel world!");

        expectTemplate("Goodbye {{#iter}}{{cruel}} {{world}}{{/iter}}!")
                .withHelper("world", (options) -> "world")
                .withInput(mapOf("iter", List.of(mapOf("cruel", "cruel"))))
                .rendersTo("Goodbye cruel world!");
    }

    @HandlebarsTest
    @DisplayName("in cases of conflict, helpers win")
    void incasesofconflicthelperswin() {
        expectTemplate("{{{search}}}")
                .withHelper("search", (options) -> "helpers")
                .withInput(mapOf("search", "Explicit"))
                .rendersTo("helpers");

        expectTemplate("{{search}}")
                .withHelper("search", (options) -> "helpers")
                .withInput(mapOf("search", "Explicit"))
                .rendersTo("helpers");

        expectTemplate("{{& search}}")
                .withHelper("search", (options) -> "helpers")
                .withInput(mapOf("search", "Explicit"))
                .rendersTo("helpers");
    }

    @HandlebarsTest
    @DisplayName("the helpers hash is available is nested contexts")
    void thehelpershashisavailableisnestedcontexts() {
        expectTemplate("{{#outer}}{{#inner}}{{helper}}{{/inner}}{{/outer}}")
                .withHelper("helper", (options) -> "helper")
                .withInput(mapOf("outer", mapOf("inner", mapOf("unused", new Object[0]))))
                .rendersTo("helper");
    }

    @HandlebarsTest
    @DisplayName("the helper hash should augment the global hash")
    void thehelperhashshouldaugmenttheglobalhash() {
        expectTemplate("{{test_helper}} {{#if cruel}}Goodbye {{cruel}} {{world}}!{{/if}}")
                .withHelper("test_helper", (options) -> "found it!")
                .withHelper("world", (options) -> "world!")
                .withInput(mapOf("cruel", "cruel"))
                .rendersTo("found it! Goodbye cruel world!!");
    }

    @Helper.Provider
    public static class Helper11 {
        public static String hello(Double times, Double times2) {
            String t1 = times == null ? "NaN" : times.toString();
            String t2 = times2 == null ? "NaN" : times2.toString();
            return "Hello " + t1 + " " + t2 + " times";
        }

        public static String helloPrimitives(double times, double times2) {
            return "Hello " + times + " " + times2 + " times";
        }

        public static String num(Number times) {
            String t1 = times == null ? "NaN" : times.toString();
            return "Hello " + t1 + " times";
        }
    }

    @HandlebarsTest
    @DisplayName("decimal number literals work")
    void decimalAndNegativeNumberLiteralsWork() {
        expectTemplate("Message: {{hello -1.2 1.2}}")
                .withHelpers(Helper11.class)
                .rendersTo("Message: Hello -1.2 1.2 times");

        expectTemplate("Message: {{helloPrimitives -1.2 1.2}}")
                .withHelpers(Helper11.class)
                .rendersTo("Message: Hello -1.2 1.2 times");

        expectTemplate("Message: {{num -12}}").withHelpers(Helper11.class).rendersTo("Message: Hello -12 times");
    }

    @Helper.Provider
    public static class LiteralHelper01 {
        public static String hello(String param, Number times, Boolean bool1, Boolean bool2) {
            String t = times == null ? "NaN" : times.toString();
            return "Hello " + param + " " + t + " times: " + bool1 + " " + bool2;
        }
    }

    @HandlebarsTest
    @DisplayName("simple literals work")
    void simpleliteralswork() {
        expectTemplate("Message: {{hello \"world\" 12 true false}}")
                .withHelpers(LiteralHelper01.class)
                .rendersTo("Message: Hello world 12 times: true false");
    }

    @HandlebarsTest
    @DisplayName("using a quote in the middle of a parameter raises an error")
    void usingaquoteinthemiddleofaparameterraisesanerror() {
        assertThrows(
                TemplateException.class,
                () -> expectTemplate("Message: {{hello wo\"rld\"}}").rendersTo(""));
    }

    @HandlebarsTest
    @DisplayName("escaping a String is possible")
    void escapingaStringispossible() {
        expectTemplate("Message: {{{hello \"\\\"world\\\"\"}}}")
                .withHelper("hello", (options) -> "Hello " + options.argument(0))
                .rendersTo("Message: Hello \"world\"");
    }

    @HandlebarsTest
    @DisplayName("it works with ' marks")
    void itworkswithmarks() {
        expectTemplate("Message: {{{hello \"Alan's world\"}}}")
                .withHelper("hello", (options) -> "Hello " + options.argument(0))
                .rendersTo("Message: Hello Alan's world");
    }

    @Helper.Provider
    public static class HashHelper {
        public static String goodbye(Options options) throws Exception {
            Boolean print = options.hash("print");

            if (print != null) {
                if (print) {
                    return "GOODBYE " + options.hash("cruel") + " " + options.hash("world");
                } else {
                    return "NOT PRINTING";
                }
            }

            return "GOODBYE "
                    + options.hash("cruel")
                    + " "
                    + options.hash("world")
                    + " "
                    + options.hash("times")
                    + " TIMES";
        }

        public static String blockGoodbye(Options options) throws Exception {
            Boolean print = options.hash("print");
            if (print != null) {
                if (print) {
                    return "GOODBYE " + options.hash("cruel") + " " + options.fn();
                } else {
                    return "NOT PRINTING";
                }
            }
            return "GOODBYE " + options.hash("cruel") + " " + options.fn() + " " + options.hash("times") + " TIMES";
        }
    }

    @HandlebarsTest
    @DisplayName("helpers can take an optional hash")
    void helpersCanTakeAnOptionalHash() {
        expectTemplate("{{goodbye cruel=\"CRUEL\" world=\"WORLD\" times=12}}")
                .withHelpers(HashHelper.class)
                .rendersTo("GOODBYE CRUEL WORLD 12 TIMES");

        expectTemplate("{{goodbye cruel=\"CRUEL\" world=\"WORLD\" print=true}}")
                .withHelpers(HashHelper.class)
                .rendersTo("GOODBYE CRUEL WORLD");

        expectTemplate("{{goodbye cruel=\"CRUEL\" world=\"WORLD\" print=false}}")
                .withHelpers(HashHelper.class)
                .rendersTo("NOT PRINTING");
    }

    @HandlebarsTest
    @DisplayName("block helpers can take an optional hash")
    void blockHelpersCanTakeAnOptionalHash() {
        expectTemplate("{{#blockGoodbye cruel=\"CRUEL\" times=12}}world{{/blockGoodbye}}")
                .withHelpers(HashHelper.class)
                .rendersTo("GOODBYE CRUEL world 12 TIMES");

        expectTemplate("{{#blockGoodbye cruel=\"CRUEL\" print=true}}world{{/blockGoodbye}}")
                .withHelpers(HashHelper.class)
                .rendersTo("GOODBYE CRUEL world");

        expectTemplate("{{#blockGoodbye cruel=\"CRUEL\" print=false}}world{{/blockGoodbye}}")
                .withHelpers(HashHelper.class)
                .rendersTo("NOT PRINTING");
    }

    @HandlebarsTest
    @DisplayName("if a context is not found, helperMissing is used")
    void ifacontextisnotfoundhelperMissingisused() {
        assertThrows(
                TemplateException.class,
                () -> expectTemplate("{{hello}} {{link_to world}}").rendersTo(""));
    }

    @HandlebarsTest
    @DisplayName("if a context is not found, custom helperMissing is used")
    void ifacontextisnotfoundcustomhelperMissingisused() {
        expectTemplate("{{hello}} {{link_to world}}")
                .withHelper("helperMissing", (options) -> {
                    if (options.name.equals("link_to")) {
                        return new Handlebars.SafeString("<a>" + options.argument(0) + "</a>");
                    }
                    return null;
                })
                .withInput(mapOf("world", "world", "hello", "Hello"))
                .rendersTo("Hello <a>world</a>");
    }

    @HandlebarsTest
    @DisplayName("if a value is not found, custom helperMissing is used")
    void ifavalueisnotfoundcustomhelperMissingisused() {
        expectTemplate("{{hello}} {{link_to}}")
                .withHelper("helperMissing", (options) -> {
                    if (options.name.equals("link_to")) {
                        return new Handlebars.SafeString("<a>winning</a>");
                    }
                    return null;
                })
                .withInput(mapOf("world", "world", "hello", "Hello"))
                .rendersTo("Hello <a>winning</a>");
    }

    @HandlebarsTest
    @DisplayName("helperMissing")
    void helperMissing() {
        Map<String, Helper> helpers = Map.of(
                "helperMissing",
                (options) -> new Handlebars.SafeString("Missing: "
                        + options.name
                        + Stream.of(options.arguments)
                                .map(Object::toString)
                                .collect(Collectors.joining(",", "(", ")"))),
                "blockHelperMissing",
                (options) -> {
                    var args = Stream.of(options.arguments)
                            .map(Object::toString)
                            .collect(Collectors.joining(",", "(", ")"));
                    return new Handlebars.SafeString("Block Missing: " + options.name + args);
                });

        expectTemplate("{{#foo}}{{/foo}}").withHelpers(helpers).rendersTo("Block Missing: foo(Missing: foo())");

        expectTemplate("{{foo}}").withHelpers(helpers).rendersTo("Missing: foo()");

        expectTemplate("{{foo true}}").withHelpers(helpers).rendersTo("Missing: foo(true)");

        expectTemplate("{{foo 2 true}}").withHelpers(helpers).rendersTo("Missing: foo(2,true)");

        expectTemplate("""
            some_{{foo}}mustache
            some_{{#foo}}abc{{/foo}}block
            """).rendersTo("""
            some_mustache
            some_block
            """);

        expectTemplate("""
            {{#person}}
              {{firstname}} {{lastname}}
            {{/person}}
            """)
                .withData(mapOf("person", mapOf("firstname", "Yehuda", "lastname", "Katz")))
                .withHelper(
                        "blockHelperMissing",
                        (options) -> "Helper '" + options.name + "' not found. " + "Printing block: " + options.fn())
                .rendersTo("Helper 'person' not found. Printing block:    \n");
    }

    @HandlebarsTest
    @DisplayName("name field")
    void nameField() {
        Map<String, Helper> helpers = Map.of(
                "helperMissing",
                (options) -> new Handlebars.SafeString("helper missing: " + options.name),
                "blockHelperMissing",
                (options) -> new Handlebars.SafeString("missing: " + options.name),
                "helper",
                (options) -> new Handlebars.SafeString("ran: " + options.name));

        expectTemplate("{{helper}}").withHelpers(helpers).rendersTo("ran: helper");

        expectTemplate("{{helper 1}}").withHelpers(helpers).rendersTo("ran: helper");

        expectTemplate("{{#helper}}{{/helper}}").withHelpers(helpers).rendersTo("ran: helper");

        expectTemplate("{{#./helper}}{{/./helper}}").withHelpers(helpers).rendersTo("missing: ./helper");

        expectTemplate("{{#helper 1}}{{/helper}}").withHelpers(helpers).rendersTo("ran: helper");

        expectTemplate("{{#foo.helper}}{{/foo.helper}}")
                .withHelpers(helpers)
                .withInput(mapOf("foo", Map.of()))
                .rendersTo("missing: foo.helper");

        expectTemplate("{{#foo.helper bar=baz}}{{/foo.helper}}")
                .withHelpers(helpers)
                .withInput(mapOf("foo", Map.of()))
                .rendersTo("helper missing: foo.helper");
    }

    @Helper.Provider
    public static class NameConflictHelper {
        public static String goodbye(Options options) {
            Map<String, Object> ctx = options.context(Map.class);
            return ctx.get("goodbye").toString().toUpperCase();
        }

        public static String cruel(String world) {
            return "cruel " + world.toUpperCase();
        }
    }

    @HandlebarsTest
    @DisplayName("name conflicts: helpers take precedence over same-named context properties")
    void helperstakeprecedenceoversamenamedcontextproperties() {
        expectTemplate("{{goodbye}} {{cruel world}}")
                .withHelpers(NameConflictHelper.class)
                .withInput(Map.of("goodbye", "goodbye", "world", "world"))
                .rendersTo("GOODBYE cruel WORLD");
    }

    @HandlebarsTest
    @DisplayName("name conflicts: helpers take precedence over same-named context properties$")
    void helperstakeprecedenceoversamenamedcontextproperties$() {
        expectTemplate("{{#goodbye}} {{cruel world}}{{/goodbye}}")
                .withHelper(
                        "goodbye",
                        (options) -> options.context(Map.class)
                                        .get("goodbye")
                                        .toString()
                                        .toUpperCase()
                                + options.fn())
                .withHelper(
                        "cruel",
                        (options) -> "cruel " + options.argument(0).toString().toUpperCase())
                .withInput(Map.of("goodbye", "goodbye", "world", "world"))
                .rendersTo("GOODBYE cruel WORLD");
    }

    @HandlebarsTest
    @DisplayName("name conflicts: Scoped names take precedence over helpers")
    void scopednamestakeprecedenceoverhelpers() {
        expectTemplate("{{this.goodbye}} {{cruel world}} {{cruel this.goodbye}}")
                .withHelper(
                        "goodbye",
                        (options) -> options.context(Map.class)
                                .get("goodbye")
                                .toString()
                                .toUpperCase())
                .withHelper(
                        "cruel",
                        (options) -> "cruel " + options.argument(0).toString().toUpperCase())
                .withInput(Map.of("goodbye", "goodbye", "world", "world"))
                .rendersTo("goodbye cruel WORLD cruel GOODBYE");
    }

    @HandlebarsTest
    @DisplayName("name conflicts: Scoped names take precedence over block helpers")
    void Scopednamestakeprecedenceoverblockhelpers() {
        expectTemplate("{{#goodbye}} {{cruel world}}{{/goodbye}} {{this.goodbye}}")
                .withHelper(
                        "goodbye",
                        (options) -> options.context(Map.class)
                                        .get("goodbye")
                                        .toString()
                                        .toUpperCase()
                                + options.fn())
                .withHelper(
                        "cruel",
                        (options) -> "cruel " + options.argument(0).toString().toUpperCase())
                .withInput(Map.of("goodbye", "goodbye", "world", "world"))
                .rendersTo("GOODBYE cruel WORLD goodbye");
    }

    @HandlebarsTest
    @DisplayName("block params: should take presedence over context values")
    void shouldtakepresedenceovercontextvalues() {
        expectTemplate("{{#goodbyes as |value|}}{{value}}{{/goodbyes}}{{value}}")
                .withHelper("goodbyes", (options) -> {
                    return options.fn(Map.of("value", "bar"), new BlockScope(Map.of(), 1, 2));
                })
                .withInput(Map.of("value", "foo"))
                .rendersTo("1foo");
    }

    @HandlebarsTest
    @DisplayName("block params: should take presedence over context values")
    void shouldtakepresedenceovercontextvalues2() {
        expectTemplate("{{#goodbyes as |value|}}{{value}}{{/goodbyes}}|{{value}}")
                .withHelper("goodbyes", (options) -> List.of("a", "b", "c"))
                .withInput(Map.of("value", "foo", "me", "fail"))
                .rendersTo("[a, b, c]|foo");

        expectTemplate("{{#goodbyes as |me|}}{{me}}{{/goodbyes}}|{{value}}")
                .withHelper("goodbyes", (options) -> List.of("a", "b", "c"))
                .withInput(Map.of("value", "foo", "me", "fail"))
                .rendersTo("[a, b, c]|foo");

        expectTemplate("{{#goodbyes as |value|}}{{value}}{{/goodbyes}}|{{value}}")
                .withInput(Map.of("value", "foo", "goodbyes", List.of("a", "b", "c")))
                .rendersTo("abc|foo");
    }

    @HandlebarsTest
    @DisplayName("built-in helpers malformed arguments")
    void builtinhelpersmalformedarguments() {
        assertThat(assertThrows(
                                TemplateException.class,
                                () -> expectTemplate("{{#if}}{{/if}}").rendersTo((String) null))
                        .getMessage())
                .isEqualTo("""
                    built-in helpers malformed arguments.hbs:[1,2]: '#if' requires exactly one argument:
                       1 | {{#if}}{{/if}}
                         |   ^^""");

        assertThrows(
                TemplateException.class,
                () -> expectTemplate("{{#if test \"string\"}}{{/if}}").rendersTo((String) null));

        assertThrows(
                TemplateException.class,
                () -> expectTemplate("{{#if test null}}{{/if}}").rendersTo((String) null));

        assertThrows(
                TemplateException.class,
                () -> expectTemplate("{{#unless}}{{/unless}}").rendersTo((String) null));

        assertThrows(
                TemplateException.class,
                () -> expectTemplate("{{#unless test \"string\"}}{{/unless}}").rendersTo((String) null));

        assertThrows(
                TemplateException.class,
                () -> expectTemplate("{{#unless test null}}{{/unless}}").rendersTo((String) null));

        assertThrows(
                TemplateException.class,
                () -> expectTemplate("{{#with}}{{/with}}").rendersTo((String) null));

        assertThrows(
                TemplateException.class,
                () -> expectTemplate("{{#with test b}}{{/with}}").rendersTo((String) null));

        assertThrows(
                TemplateException.class,
                () -> expectTemplate("{{#each}}{{/each}}").rendersTo((String) null));

        assertThrows(
                TemplateException.class,
                () -> expectTemplate("{{#each x y}}{{/each}}").rendersTo((String) null));
    }
}
