/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.Handlebars.Utils.mapOf;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.handlebarsjava.fixtures.NullableHelperContext;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.test.HandlebarsTest;
import dev.handlebarsjava.test.HandlebarsTest.Engine;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;

public class AotHelperBindingTest {
    public record PrimitiveModel(
            int integer, long longValue, float floatValue, double doubleValue, boolean enabled, char character) {}

    @HandlebarsTest
    void generatedPrimitiveFormattingPreservesDefaultAndCustomPolicies() {
        var model = new PrimitiveModel(12, 1234567890123L, 1.25f, -2.5d, true, '<');
        var template = """
            {{@model dev.handlebarsjava.AotHelperBindingTest$PrimitiveModel}}
            {{integer}}|{{longValue}}|{{floatValue}}|{{doubleValue}}|{{enabled}}|{{character}}\
            """;

        expectTemplate(template).withInput(model).rendersTo("12|1234567890123|1.25|-2.5|true|&lt;");
        expectTemplate(template)
                .withInput(model)
                .withFormatter(value -> "[" + value.getClass().getSimpleName() + ":" + value + "]")
                .withEscapingStrategy(value -> "<" + value + ">")
                .rendersTo("<[Integer:12]>|<[Long:1234567890123]>|<[Float:1.25]>|"
                        + "<[Double:-2.5]>|<[Boolean:true]>|<[Character:<]>");
    }

    public static class PredicateHelpers {
        public static boolean even(int index) {
            return index % 2 == 0;
        }

        public static Boolean enabled() {
            return false;
        }

        public static String label() {
            return "label";
        }
    }

    @Helper.Provider(prefix = "$math.")
    public static class NamespacedHelpers {
        @Helper.Method("sin")
        public static double sin(double radians) {
            return Math.sin(radians);
        }

        @Helper.Method("abs")
        public static int abs(int value) {
            return Math.abs(value);
        }

        @Helper.Method("max")
        public static int max(int a, int b) {
            return Math.max(a, b);
        }

        @Helper.Method("abs")
        public static long abs(long value) {
            return Math.abs(value);
        }

        @Helper.Method("abs")
        public static double abs(double value) {
            return Math.abs(value);
        }
    }

    @Helper.Provider(prefix = "$format.")
    public static class InstanceOverloadedHelpers {
        @Helper.Method("value")
        public String value(String value) {
            return "text:" + value;
        }

        @Helper.Method("value")
        public String value(Number value) {
            return "number:" + value;
        }

        @Helper.Method("value")
        public void value(Boolean value) {}
    }

    @Helper.Provider(prefix = "$ambiguous.")
    public static class AmbiguousOverloadedHelpers {
        @Helper.Method("choose")
        public static String choose(CharSequence value) {
            return value.toString();
        }

        @Helper.Method("choose")
        public static String choose(java.io.Serializable value) {
            return value.toString();
        }
    }

    @HandlebarsTest
    void shouldBindNamespacedHelpersInRuntimeAndAotTemplates() {
        expectTemplate("{{ $math.sin radians }}")
                .withInput(Map.of("radians", 0.0))
                .withHelpers(NamespacedHelpers.class)
                .rendersTo("0.0");
        expectTemplate("{{ $math.max a b }}")
                .withInput(Map.of("a", 5, "b", 2))
                .withHelpers(NamespacedHelpers.class)
                .rendersTo("5");
        expectTemplate("{{ $math.abs value }}")
                .withInput(Map.of("value", -3))
                .withHelpers(NamespacedHelpers.class)
                .rendersTo("3");
        expectTemplate("{{ $math.abs value }}")
                .withInput(Map.of("value", -3L))
                .withHelpers(NamespacedHelpers.class)
                .rendersTo("3");
        expectTemplate("{{ $math.abs value }}")
                .withInput(Map.of("value", -3.5))
                .withHelpers(NamespacedHelpers.class)
                .rendersTo("3.5");
        expectTemplate("{{ $format.value value }}")
                .withInput(Map.of("value", "hello"))
                .withHelpers(InstanceOverloadedHelpers.class)
                .rendersTo("text:hello");
        expectTemplate("{{ $format.value value }}")
                .withInput(Map.of("value", 42))
                .withHelpers(InstanceOverloadedHelpers.class)
                .rendersTo("number:42");
        expectTemplate("before{{ $format.value value }}after")
                .withInput(Map.of("value", true))
                .withHelpers(InstanceOverloadedHelpers.class)
                .rendersTo("beforeafter");
    }

    @HandlebarsTest(Engine.RUNTIME)
    void shouldRegisterHelpersWithAnExplicitPrefix() {
        var handlebars =
                RuntimeHandlebars.builder().withHelpers("$math.", Math.class).build();

        var template = handlebars.getInlineTemplate(
                "{{ $math.sin(degrees) }}|{{ $math.abs(integer) }}|{{ $math.abs(decimal) }}|"
                        + "{{ $math.max left right }}");
        var context = Map.of(
                "degrees", 0.0,
                "integer", -3,
                "decimal", -3.5,
                "left", 2,
                "right", 5);

        assertThat(handlebars.render(template, context)).isEqualTo("0.0|3|3.5|5");
    }

    @HandlebarsTest(Engine.RUNTIME)
    void shouldReportAmbiguousHelperOverloads() {
        var handlebars = RuntimeHandlebars.builder()
                .withHelper(AmbiguousOverloadedHelpers.class)
                .build();
        var template = handlebars.getInlineTemplate("{{ $ambiguous.choose(value) }}");

        assertThatThrownBy(() -> handlebars.render(template, Map.of("value", "hello")))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Ambiguous overload for helper '$ambiguous.choose'");
    }

    @HandlebarsTest(Engine.BUILD_TIME)
    void shouldRenderKnownHelperResultsWithoutSelectingBlockBranches() {
        var template = """
            {{#even 0}}even{{else}}odd{{/even}}|\
            {{#even 1}}even{{else}}odd{{/even}}|\
            {{#enabled}}yes{{else}}no{{/enabled}}|\
            {{#label}}body{{else}}empty{{/label}}\
            """;

        expectTemplate(template).withHelpers(PredicateHelpers.class).rendersTo("true|false|false|label");
        expectTemplate(template)
                .withHelpers(PredicateHelpers.class)
                .withOption(CompilerOption.KNOWN_HELPERS_ONLY)
                .rendersTo("true|false|false|label");
    }

    @HandlebarsTest
    void shouldLetHelperBindingsSelectBlockBranches() {
        expectTemplate("{{#each this}}{{#even @index}}even{{else}}odd{{/even}}{{/each}}")
                .withInput(List.of("first", "second"))
                .withHelper("even", options -> options.<Integer>argument(0) % 2 == 0 ? options.fn() : options.inverse())
                .rendersTo("evenodd");
    }

    public static class InjectedBlockHelpers {
        public static String pick(int index, @Helper.Context Object ctx, TemplateBlock fn, TemplateBlock inverse) {
            return index + ":" + (fn != TemplateBlock.NOOP) + ":" + (inverse != TemplateBlock.NOOP);
        }
    }

    public static class SequenceBlockHelpers {
        public static RenderSequence seq(@Helper.Context Object ctx, TemplateBlock fn, TemplateBlock inverse) {
            return fn.apply(ctx);
        }
    }

    @HandlebarsTest
    void shouldApplyTemplateBlockAsSequence() {
        expectTemplate("{{#seq}}A{{/seq}}")
                .withHelpers(SequenceBlockHelpers.class)
                .rendersTo("A");
    }

    @HandlebarsTest
    void shouldInjectTemplateBlocks() {
        expectTemplate("{{#each this}}{{#pick @index}}A{{else}}B{{/pick}}|{{#pick 1}}A{{/pick}}{{/each}}")
                .withInput(List.of("x"))
                .withHelpers(InjectedBlockHelpers.class)
                .rendersTo("0:true:true|1:true:false");
    }

    @HandlebarsTest
    void shouldUseBooleanHelperBindingsAsIfConditions() {
        expectTemplate("{{#each this}}{{#if (even @index)}}even{{else}}odd{{/if}}{{/each}}")
                .withInput(List.of("first", "second"))
                .withHelper("even", options -> options.<Integer>argument(0) % 2 == 0)
                .rendersTo("evenodd");
    }

    @Helper.Provider
    public static class StaticHelpers {

        @Helper.Method("superBlock")
        public static RenderSequence executeSuperBlock(
                String greeting, // Role: POSITIONAL (Index 0)
                int repeatCount, // Role: POSITIONAL (Index 1)
                String punctuation, // Role: HASH
                Options options) {
            var output = RenderSequence.builder().append(greeting).append(" ");

            if (repeatCount > 0) {
                for (int i = 0; i < repeatCount; i++) {
                    // We bounce the exact strongly-typed context back to the block!
                    output.append(options.fn());
                }
            } else {
                output.append(options.inverse());
            }

            return output.append(punctuation != null ? punctuation : "").build();
        }

        @Helper.Method("bold")
        public static CharSequence bold(Developer developer) {
            return new Handlebars.SafeString(developer.name() + ": <bold>" + developer.role() + "</bold>!");
        }

        @Helper.Method("dynamic")
        public static CharSequence dynamic(Options options) {
            var sb = new StringBuilder();
            for (var i = 0; i < options.arguments.length; i++) {
                sb.append((Object) options.argument(i)).append(", ");
            }
            for (var value : options.hash.values()) {
                sb.append(value).append(", ");
            }
            if (sb.isEmpty()) return "";
            sb.setLength(sb.length() - 2);
            return sb;
        }

        @Helper.Method("render")
        public static Object render(Options ctx) {
            return ctx.context;
        }

        @Helper.Method("template-block")
        public static Object templateBlock(Options options) {
            return "fn: "
                    + options.fn.toString().trim()
                    + ", inverse: "
                    + options.inverse.toString().trim();
        }

        @Helper.Method
        public static String methodNameFallback(String value) {
            return value;
        }

        @Helper.Method("")
        public static String emptyMethodNameFallback(String value) {
            return value;
        }

        @Helper.Method("hash-name-fallback")
        public static String hashNameFallback(@Helper.Hash String suffix) {
            return suffix;
        }

        @Helper.Method("empty-hash-fallback")
        public static String emptyHashFallback(@Helper.Hash("") String suffix) {
            return suffix;
        }

        //    @Helper.Method("else-chain")
        //    public static void elseChain(TemplateBlock fn, TemplateBlock ifNone, TemplateBlock
        // fallback) {
        //      out.write(
        //          "fn: "
        //              + fn.toString().trim()
        //              + ", if-none: "
        //              + ifNone.toString().trim()
        //              + ", fallback: "
        //              + fallback.toString().trim());
        //    }
    }

    @HandlebarsTest
    void shouldAcceptJustContextMap() {
        expectTemplate("{{bold}}")
                .withInput(Map.of("name", "Stembars", "role", "rock", "bold", -1))
                .withHelper(
                        "bold",
                        (options) -> new Handlebars.SafeString(((Map) options.context).get("name")
                                + ": <bold>"
                                + ((Map) options.context).get("role")
                                + "</bold>!"))
                .rendersTo("Stembars: <bold>rock</bold>!");
    }

    @HandlebarsTest
    void shouldSupportDynamicArgs() {
        expectTemplate("{{ dynamic }}").withHelpers(StaticHelpers.class).rendersTo("");

        expectTemplate("{{ dynamic 1 2 3}}").withHelpers(StaticHelpers.class).rendersTo("1, 2, 3");

        expectTemplate("{{ dynamic 1 2 3 foo = bar}}")
                .withHelpers(StaticHelpers.class)
                .rendersTo("1, 2, 3, null");

        expectTemplate("{{ dynamic 1 2 3 foo = 4}}")
                .withHelpers(StaticHelpers.class)
                .rendersTo("1, 2, 3, 4");

        expectTemplate("{{ dynamic 1 2 3 foo = bar}}")
                .withHelpers(StaticHelpers.class)
                .withInput(Map.of("bar", "4"))
                .rendersTo("1, 2, 3, 4");
    }

    @HandlebarsTest
    void shouldInjectRenderContext() {
        expectTemplate("{{& render }}")
                .withHelpers(StaticHelpers.class)
                .withInput(Map.of("ctx", true))
                .rendersTo("{ctx=true}");
    }

    @HandlebarsTest
    void shouldInjectTemplateBlock() {
        expectTemplate("""
            {{#template-block}}
            good
            {{else}}
            bad
            {{/template-block}}\
            """)
                .withOption(CompilerOption.KEEP_SOURCE)
                .withHelpers(StaticHelpers.class)
                .rendersTo("fn: good, inverse: bad");

        expectTemplate("""
            {{#template-block}}
            good
            {{/template-block}}\
            """)
                .withOption(CompilerOption.KEEP_SOURCE)
                .withHelpers(StaticHelpers.class)
                .rendersTo("fn: good, inverse: ");
    }

    @Helper.Provider
    public static class ElseChainHelpers {
        @Helper.Method("else-chain")
        public static String elseChain(Options options) {
            return "fn: "
                    + options.fn(options.context).toString().trim()
                    + ", fallback: "
                    + options.inverse().toString().trim();
        }
    }

    @HandlebarsTest
    @DisplayName("else-chain naturally evaluates nested else-if logic in the inverse block")
    void shouldInjectElseChainBlock() {
        var template = """
        {{#else-chain}}
        then
        {{else if none}}
        else-chain-1
        {{else}}
        *
        {{/else-chain}}\
        """;

        // Scenario 1: The 'none' condition is TRUE.
        // The inverse block evaluates the 'if none' helper and returns "else-chain-1"
        expectTemplate(template)
                .withHelpers(ElseChainHelpers.class)
                .withInput(Map.of("none", true))
                .rendersTo("fn: then, fallback: else-chain-1");

        // Scenario 2: The 'none' condition is FALSE.
        // The inverse block evaluates the 'if none' helper, it fails, and falls back to "*"
        expectTemplate(template)
                .withHelpers(ElseChainHelpers.class)
                .withInput(Map.of("none", false))
                .rendersTo("fn: then, fallback: *");
    }

    public record Developer(String name, String role, int bold) {}

    @HandlebarsTest
    void shouldAcceptJustContext() {
        var model = new Developer("Stembars", "rock", -1);

        expectTemplate("""
            {{@model dev.handlebarsjava.AotHelperBindingTest$Developer}}
            {{bold}}\
            """).withInput(model).withHelpers(StaticHelpers.class).rendersTo("Stembars: <bold>rock</bold>!");

        expectTemplate("""
            {{@model dev.handlebarsjava.AotHelperBindingTest$Developer}}
            {{bold .}}\
            """).withInput(model).withHelpers(StaticHelpers.class).rendersTo("Stembars: <bold>rock</bold>!");

        expectTemplate("""
            {{@model dev.handlebarsjava.AotHelperBindingTest$Developer}}
            {{bold this}}\
            """).withInput(model).withHelpers(StaticHelpers.class).rendersTo("Stembars: <bold>rock</bold>!");
    }

    @HandlebarsTest
    void shouldFallbackToMethodAndParameterNamesForEmptyMetadata() {
        expectTemplate("{{methodNameFallback \"method\"}}|{{emptyMethodNameFallback \"empty\"}}|"
                        + "{{hash-name-fallback suffix=\"hash\"}}|{{empty-hash-fallback suffix=\"blank\"}}")
                .withHelpers(StaticHelpers.class)
                .rendersTo("method|empty|hash|blank");
    }

    @HandlebarsTest
    void shouldBindAllArgumentsForJavaBeanContext() {
        expectTemplate("""
            {{@model dev.handlebarsjava.AotHelperBindingTest$Developer}}
            {{~#superBlock "Welcome" 2 punctuation="!!!"~}}
              [{{name}} as {{role}}]
            {{~else~}}
              [No Developers]
            {{~/superBlock~}}
            """)
                .withHelpers(StaticHelpers.class)
                .withInput(new Developer("Stembars", "Architect", -1))
                .rendersTo("Welcome [Stembars as Architect][Stembars as Architect]!!!");
    }

    @HandlebarsTest
    void shouldBindAllArgumentsForMapContext() {
        expectTemplate("""
            {{~#superBlock "Greetings" 0 punctuation="???"~}}
              [{{name}}]
            {{~else~}}
              [Fallback Triggered]
            {{~/superBlock~}}
            """)
                .withInput(Map.of("name", "DynamicMapUser"))
                .withHelpers(StaticHelpers.class)
                .rendersTo("Greetings [Fallback Triggered]???");
    }

    @HandlebarsTest
    void shouldGracefullyOmitMissingHashArguments() {
        expectTemplate("""
            {{~#superBlock "Hello" 1~}}
              [{{name}}]
            {{~else~}}
              [Fallback]
            {{~/superBlock~}}
            """)
                .withHelpers(StaticHelpers.class)
                .withInput(mapOf("name", "Stembars"))
                .rendersTo("Hello [Stembars]");
    }

    public static class MethodHelpers {
        public String label = "field";

        public String getGreeting() {
            return "getter";
        }

        public boolean isActive() {
            return true;
        }

        public int count() {
            return 3;
        }

        public String echo(String text) {
            return text;
        }

        public RenderSequence write(String text, Options options) {
            return RenderSequence.builder().append(text).build();
        }

        public static RenderSequence writeStatic(String text, Options options) {
            return RenderSequence.builder().append(text).build();
        }
    }

    @HandlebarsTest(Engine.BUILD_TIME)
    void shouldPreserveTypedAccessAndSkipMethodsOnNullReceivers() {
        var template = """
            {{@model dev.handlebarsjava.fixtures.NullableHelperContext}}
            {{helper.label}}|{{helper.greeting}}|{{helper.active}}|{{helper.count}}|{{helper.echo 'x'}}|{{helper.write 'y'}}\
            """;

        expectTemplate(template)
                .withInput(new NullableHelperContext(new MethodHelpers()))
                .rendersTo("field|getter|true|3|x|y");
        expectTemplate(template).withInput(new NullableHelperContext(null)).rendersTo("|||||");
    }

    @HandlebarsTest
    void shouldInvokeStaticHelpersReturningSequences() {
        expectTemplate("before {{writeStatic 'x'}} after")
                .withHelpers(MethodHelpers.class)
                .rendersTo("before x after");
    }
}
