/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.runtime;

import static org.assertj.core.api.Assertions.*;

import dev.handlebarsjava.*;
import dev.handlebarsjava.TemplateException;
import dev.handlebarsjava.TemplateLoader;
import dev.handlebarsjava.lookup.PropertyLookup;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.parser.TemplateOpCode;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class HandlebarsRuntimeTest {
    @Test
    void retainsFullSourceOnlyWhenRequested() throws Exception {
        var source = "{{echo name}}";
        var parsed = new dev.handlebarsjava.parser.HandlebarsParser().parse("memory.hbs", source, Set.of());
        var template = new dev.handlebarsjava.internal.runtime.RuntimeTemplate(parsed, Set.of());
        assertThat(template.toString()).isEqualTo("memory.hbs");
        assertThat(parsed.errorReporter().getTemplateSource()).isEqualTo(source);
        var field = template.getClass().getDeclaredField("source");
        field.setAccessible(true);
        assertThat(field.get(template)).isNull();
        var call = (dev.handlebarsjava.parser.TemplateOpCode.InvokeHelper)
                parsed.instructions().getFirst();
        assertThat(call.call().positionalArgs().getFirst().symbol()).isEqualTo(new TemplateOpCode.Symbol("name", 1, 6));
        assertThat(RuntimeHandlebars.builder()
                        .withOptions(Set.of(CompilerOption.KEEP_SOURCE))
                        .build()
                        .getInlineTemplate("memory.hbs", source)
                        .getSource())
                .isEqualTo(source);
    }

    public record User(String name, int age) {}

    @ModelTemplate("Hello {{name}}.")
    public record TemplatedUser(String name) {}

    @ModelTemplate(startDelimiter = "<%", endDelimiter = "%>", value = "Hi <% name %> {{name}}.")
    public record AngleUser(String name) {}

    public static class SelectedHelpers {
        private SelectedHelpers() {}

        @Helper.Method("selected")
        public static String selected() {
            return "selected";
        }

        public static String ignored() {
            return "ignored";
        }
    }

    public static class InstanceHelpers {
        private final String prefix;

        public InstanceHelpers() {
            this("instance");
        }

        public InstanceHelpers(String prefix) {
            this.prefix = prefix;
        }

        public String greet(String name) {
            return prefix + " " + name;
        }
    }

    public static class NoDefaultConstructorHelpers {
        private final String dependency;

        public NoDefaultConstructorHelpers(String dependency) {
            this.dependency = dependency;
        }

        public String greet(String name) {
            return dependency + " " + name;
        }
    }

    public static class PerRenderHelpers {
        private static final AtomicInteger NEXT_ID = new AtomicInteger();
        private final int id = NEXT_ID.incrementAndGet();

        public int instance() {
            return id;
        }
    }

    public enum EnumHelpers implements Helper {
        @Helper.Method("first")
        FIRST {
            @Override
            public Object apply(Options options) {
                return "one";
            }
        },
        SECOND {
            @Override
            public Object apply(Options options) {
                return "two";
            }
        }
    }

    public static class Bean {
        public String getName() {
            return "Bean";
        }
    }

    public record GreetingModel(String name) {
        public String greet(String value) {
            return "model " + value;
        }

        public String nullable(String value) {
            return null;
        }
    }

    public record OverloadedModel(String prefix) {
        public String choose(String value) {
            return prefix + ":string:" + value;
        }

        public String choose(Number value) {
            return prefix + ":number:" + value;
        }

        public String section(Options options) {
            return prefix + ":" + options.fn();
        }

        public String widen(long value) {
            return prefix + ":" + value;
        }

        public String primitive(boolean value) {
            return prefix + ":" + value;
        }
    }

    public static class BrokenBean {
        public String getStatus() {
            throw new IllegalStateException("No status");
        }
    }

    static Stream<Arguments> templates() {
        return Stream.of(
                Arguments.of("Hello {{name}}!", Map.of("name", "World"), "Hello World!"),
                Arguments.of("{{name}}|{{{name}}}|{{& name}}", Map.of("name", "<b>"), "&lt;b&gt;|<b>|<b>"),
                Arguments.of("{{name}}", Map.of("name", new Handlebars.SafeString("<b>")), "<b>"),
                Arguments.of("{{user.name}}/{{user.age}}", Map.of("user", new User("Ada", 37)), "Ada/37"),
                Arguments.of("{{name}}", new Bean(), "Bean"),
                Arguments.of("{{this}}/{{.}}", "self", "self/self"),
                Arguments.of("{{missing.deep}}", Map.of(), ""),
                Arguments.of(
                        "{{[a.b]}}/{{items.[1]}}/{{items.length}}",
                        Map.of("a.b", "key", "items", List.of("a", "b")),
                        "key/b/2"),
                Arguments.of("{{#if ok}}yes{{else}}no{{/if}}", Map.of("ok", true), "yes"),
                Arguments.of(
                        "{{#if ok}}yes{{else if other}}other{{else}}no{{/if}}",
                        Map.of("ok", false, "other", true),
                        "other"),
                Arguments.of("{{#if n includeZero=true}}zero{{/if}}", Map.of("n", 0), "zero"),
                Arguments.of("{{#unless ok}}no{{else}}yes{{/unless}}", Map.of("ok", false), "no"),
                Arguments.of(
                        "{{#with user as |u|}}{{u.name}}/{{../name}}/{{@root.name}}{{/with}}",
                        Map.of("name", "root", "user", new User("Ada", 37)),
                        "Ada/root/root"),
                Arguments.of(
                        "{{#each items as |v k|}}{{@index}}:{{k}}={{v}}/{{@first}}/{{@last}};{{/each}}",
                        Map.of("items", List.of("a", "b")),
                        "0:0=a/true/false;1:1=b/false/true;"),
                Arguments.of("{{#each items}}{{@key}}={{this}};{{/each}}", Map.of("items", Map.of("a", "A")), "a=A;"),
                Arguments.of("{{#each items}}{{this}}{{else}}empty{{/each}}", Map.of("items", List.of()), "empty"),
                Arguments.of("{{#each items}}{{this}}{{/each}}", Map.of("items", new int[] {1, 2}), "12"),
                Arguments.of("{{#user}}{{name}}{{/user}}", Map.of("user", new User("Ada", 37)), "Ada"),
                Arguments.of("{{#items}}{{this}}{{/items}}", Map.of("items", List.of("a", "b")), "ab"),
                Arguments.of("{{^ok}}no{{else}}yes{{/ok}}", Map.of("ok", false), "no"),
                Arguments.of("{{^ok}}no{{else}}yes{{/ok}}", Map.of("ok", true), "yes"),
                Arguments.of("{{lookup user 'name'}}", Map.of("user", Map.of("name", "Ada")), "Ada"),
                Arguments.of("{{#if (and (eq n 2) (not nope))}}yes{{/if}}", Map.of("n", 2), "yes"),
                Arguments.of(
                        "{{eq 1 1.0}}/{{neq 1 2}}/{{lt 1 2}}/{{lte 2 2}}/{{gt 3 2}}/{{gte 2 2}}/{{or false true}}",
                        Map.of(),
                        "true/true/true/true/true/true/true"),
                Arguments.of("a {{~name~}} b", Map.of("name", "X"), "aXb"),
                Arguments.of("a\n{{! comment}}\nb", Map.of(), "a\nb"),
                Arguments.of("{{=<% %>=}}<%name%>", Map.of("name", "Ada"), "Ada"));
    }

    @ParameterizedTest
    @MethodSource("templates")
    void rendersInstructions(String source, Object model, String expected) throws Exception {
        var runtime = RuntimeHandlebars.builder().build();
        assertThat(render(
                        runtime.getInlineTemplate(source), Handlebars.builder().build(), model))
                .isEqualTo(expected);
    }

    @Test
    void builtinHelperNamesDoNotDependOnDefaultLocale() throws Exception {
        var defaultLocale = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        try {
            var runtime = RuntimeHandlebars.builder().build();
            assertThat(render(
                            runtime.getInlineTemplate("{{#if ok}}yes{{/if}} {{#with user}}{{name}}{{/with}}"),
                            Handlebars.builder().build(),
                            Map.of("ok", true, "user", new User("Ada", 37))))
                    .isEqualTo("yes Ada");
        } finally {
            Locale.setDefault(defaultLocale);
        }
    }

    @Test
    void modelTemplatesCanDeclareDelimiters() {
        var runtime = RuntimeHandlebars.builder().build();
        assertThat(runtime.renderModel(new AngleUser("Ada"))).isEqualTo("Hi Ada {{name}}.");
        var custom = RuntimeHandlebars.builder().withDelimiters("[[", "]]").build();
        assertThat(custom.renderModel(new TemplatedUser("Ada"))).isEqualTo("Hello {{name}}.");
        assertThat(custom.renderModel(new AngleUser("Ada"))).isEqualTo("Hi Ada {{name}}.");
    }

    @Test
    void supportsHelpersAndDecorators() throws Exception {
        var runtime = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.KEEP_SOURCE))
                .build();
        var handlebars = Handlebars.builder()
                .withHelper("wrap", o -> o.hash("prefix", "") + o.argument(0) + o.hash("suffix", ""))
                .withHelper("twice", o -> o.fn().toString() + o.fn().toString())
                .withDecorator("setup", o -> o.setData("greeting", "Hello"))
                .withDecorator("body", o -> o.setData("body", o.fn.toString()))
                .build();
        assertThat(render(
                        runtime.getInlineTemplate("{{@greeting}} {{wrap (wrap name prefix='[') suffix=']'}}"
                                + "{{#twice}}!{{/twice}}{{*setup}}{{#*body}}raw{{/body}}/{{@body}}"),
                        handlebars,
                        Map.of("name", "Ada")))
                .isEqualTo("Hello [Ada]!!/raw");
    }

    @Test
    void registersClassInstanceAndEnumHelperSources() {
        var selected =
                RuntimeHandlebars.builder().withHelpers(SelectedHelpers.class).build();
        assertThat(selected.render(selected.getInlineTemplate("{{selected}}/{{ignored}}"), Map.of()))
                .isEqualTo("selected/");

        var instance = RuntimeHandlebars.builder()
                .withHelpers(new InstanceHelpers("hello"))
                .build();
        assertThat(instance.render(instance.getInlineTemplate("{{greet 'Ada'}}"), Map.of()))
                .isEqualTo("hello Ada");

        var enums = RuntimeHandlebars.builder().withHelpers(EnumHelpers.class).build();
        assertThat(enums.render(enums.getInlineTemplate("{{first}}/{{second}}"), Map.of()))
                .isEqualTo("one/two");
    }

    @Test
    void usesCustomHelperFactoryForProvidersWithoutDefaultConstructor() {
        var created = new AtomicInteger();
        var runtime = RuntimeHandlebars.builder()
                .withHelperFactory(new HelperFactory() {
                    @Override
                    public <T> T create(Class<T> type) {
                        created.incrementAndGet();
                        return type.cast(new NoDefaultConstructorHelpers("di"));
                    }
                })
                .withHelpers(NoDefaultConstructorHelpers.class)
                .build();
        var template = runtime.getInlineTemplate("{{greet 'Ada'}}/{{greet 'Bob'}}");
        assertThat(runtime.render(template, Map.of())).isEqualTo("di Ada/di Bob");
        assertThat(created).hasValue(1);
        runtime.render(template, Map.of());
        assertThat(created).hasValue(2);
    }

    @Test
    void failsWithoutFactoryWhenInstanceProviderHasNoDefaultConstructor() {
        var builder = RuntimeHandlebars.builder().withHelpers(NoDefaultConstructorHelpers.class);
        assertThatThrownBy(builder::build)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("public no-argument constructor");
    }

    @Test
    void failsBuildWhenRegistryRequiresProviderWithoutFactoryOrDefaultConstructor() {
        var registry = new TemplateRegistry() {
            @Override
            public ExecutableTemplate<?> getTemplate(String name) {
                return null;
            }

            @Override
            public Collection<Class<?>> helperProviders() {
                return List.of(NoDefaultConstructorHelpers.class);
            }
        };
        assertThatThrownBy(
                        () -> RuntimeHandlebars.builder().withRegistry(registry).build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("public no-argument constructor");
        assertThat(RuntimeHandlebars.builder()
                        .withRegistry(registry)
                        .withHelperFactory(new HelperFactory() {
                            @Override
                            public <T> T create(Class<T> type) {
                                return type.cast(new NoDefaultConstructorHelpers("di"));
                            }
                        })
                        .build())
                .isNotNull();
    }

    @Test
    void registeredInstancesTakePrecedenceOverTheFactory() {
        var runtime = RuntimeHandlebars.builder()
                .withHelperFactory(new HelperFactory() {
                    @Override
                    public <T> T create(Class<T> type) {
                        throw new AssertionError("Factory must not be used");
                    }
                })
                .withHelpers(new InstanceHelpers("hello"))
                .build();
        assertThat(runtime.render(runtime.getInlineTemplate("{{greet 'Ada'}}"), Map.of()))
                .isEqualTo("hello Ada");
    }

    @Test
    void registersAllPublicMethodsWhenProviderHasNoMarkedMethods() {
        var runtime =
                RuntimeHandlebars.builder().withHelpers(new InstanceHelpers()).build();
        assertThat(runtime.render(runtime.getInlineTemplate("{{greet 'Ada'}}"), Map.of()))
                .isEqualTo("instance Ada");
    }

    @Test
    void createsClassProviderInstancesPerRender() {
        var runtime =
                RuntimeHandlebars.builder().withHelpers(PerRenderHelpers.class).build();
        var template = runtime.getInlineTemplate("{{instance}}");
        assertThat(runtime.render(template, Map.of())).isNotEqualTo(runtime.render(template, Map.of()));
    }

    @Test
    void helperOverridesPropertyButExplicitContextDoesNot() throws Exception {
        var handlebars = Handlebars.builder().withHelper("name", o -> "helper").build();
        assertThat(render(
                        RuntimeHandlebars.builder().build().getInlineTemplate("{{name}}/{{this.name}}/{{./name}}"),
                        handlebars,
                        Map.of("name", "model")))
                .isEqualTo("helper/model/model");
    }

    @Test
    void modelMethodsOverrideHelpersButPropertiesDoNot() throws Exception {
        var runtime = RuntimeHandlebars.builder().build();
        var handlebars = Handlebars.builder()
                .withHelper("greet", o -> "helper")
                .withHelper("nullable", o -> "fallback")
                .withHelper("name", o -> "helper name")
                .withHelper("echo", o -> o.argument(0))
                .build();
        var model = new GreetingModel("Ada");
        assertThat(render(
                        runtime.getInlineTemplate("{{greet name}}/{{echo (greet name)}}/"
                                + "{{#greet name}}unused{{/greet}}/{{nullable name}}/{{name}}"),
                        handlebars,
                        model))
                .isEqualTo("model Ada/model Ada/model Ada//helper name");
        assertThat(render(runtime.getInlineTemplate("{{greet 1}}"), handlebars, model))
                .isEqualTo("helper");
    }

    @Test
    void cachedMethodCandidatesRetainOverloadAndHelperPrecedence() {
        var runtime = RuntimeHandlebars.builder()
                .withHelper("choose", o -> "helper")
                .withHelper("section", o -> "helper section")
                .build();
        var template = runtime.getInlineTemplate("{{target.choose value}}/{{choose value}}/"
                + "{{#target.section}}{{value}}{{/target.section}}/{{#section}}{{value}}{{/section}}");
        for (int repeat = 0; repeat < 3; repeat++) {
            for (var value : List.of("Ada", 7)) {
                var kind = value instanceof String ? "string" : "number";
                var model = new OverloadedModel("model" + repeat);
                assertThat(runtime.render(template, Map.of("target", model, "value", value)))
                        .isEqualTo(model.prefix() + ":" + kind + ":" + value + "/helper/" + model.prefix() + ":" + value
                                + "/helper section");
            }
        }
    }

    @Test
    void cachedMethodMissesDoNotHideMethodsOnOtherModelClasses() {
        var runtime =
                RuntimeHandlebars.builder().withHelper("greet", o -> "helper").build();
        var template = runtime.getInlineTemplate("{{greet name}}");
        assertThat(runtime.render(template, Map.of("name", "Ada"))).isEqualTo("helper");
        assertThat(runtime.render(template, new GreetingModel("Ada"))).isEqualTo("model Ada");
        assertThat(runtime.render(template, new GreetingModel("Grace"))).isEqualTo("model Grace");
        assertThat(runtime.render(template, Map.of("name", "Grace"))).isEqualTo("helper");
    }

    @Test
    void modelMethodHandlesPreservePrimitiveWideningAndOptions() {
        var runtime = RuntimeHandlebars.builder().build();
        var template = runtime.getInlineTemplate("{{target.widen value}}/{{target.primitive flag}}/"
                + "{{#target.section}}{{value}}{{/target.section}}");
        var model = new OverloadedModel("model");
        assertThat(runtime.render(template, Map.of("target", model, "value", 7, "flag", true)))
                .isEqualTo("model:7/model:true/model:7");
    }

    @Test
    void builtInFastPathsRespectOverridesAndHashArguments() {
        var runtime = RuntimeHandlebars.builder()
                .withHelper("each", options -> "custom each")
                .build();
        assertThat(runtime.render(
                        runtime.getInlineTemplate("{{#each items}}ignored{{/each}}"), Map.of("items", List.of(1))))
                .isEqualTo("custom each");
        assertThat(runtime.render(
                        runtime.getInlineTemplate("{{#if value includeZero=true}}yes{{/if}}"), Map.of("value", 0)))
                .isEqualTo("yes");
    }

    @Test
    void cachedPathsRespectCurrentModelLookupAndBlockScope() throws Exception {
        var runtime = RuntimeHandlebars.builder().build();
        var template = runtime.getInlineTemplate(
                "{{#each items as |v|}}{{v.[a.b]}}/{{#with v.child}}{{[a.b]}}/{{@../index}}/{{../../title}}{{/with}};{{/each}}");
        for (var title : List.of("first", "second")) {
            var model = Map.of("title", title, "items", List.of(Map.of("a.b", title, "child", Map.of("a.b", title))));
            assertThat(runtime.render(template, model)).isEqualTo(title + "/" + title + "/0/" + title + ";");
        }
        var property = runtime.getInlineTemplate("{{name}}");
        var first = Handlebars.builder()
                .withPropertyLookup(new dev.handlebarsjava.lookup.DefaultPropertyLookup() {
                    @Override
                    public Object lookup(Object scope, String name, FallbackMode mode) {
                        return "first";
                    }
                })
                .build();
        var second = Handlebars.builder()
                .withPropertyLookup(new dev.handlebarsjava.lookup.DefaultPropertyLookup() {
                    @Override
                    public Object lookup(Object scope, String name, FallbackMode mode) {
                        return "second";
                    }
                })
                .build();
        assertThat(first.render(property, new User("Ada", 37))).isEqualTo("first");
        assertThat(second.render(property, new User("Ada", 37))).isEqualTo("second");
    }

    @Test
    void preparedHelperLookupsRespectEachRenderingEnvironment() {
        var template = RuntimeHandlebars.builder()
                .build()
                .getInlineTemplate("{{name}}/{{greet name}}/{{#pick value}}body{{else}}empty{{/pick}}/{{missing}}");
        var first = Handlebars.builder()
                .withHelper("name", o -> "helper")
                .withHelper("greet", o -> "first " + o.argument(0))
                .withHelper("pick", o -> o.argument(0))
                .withHelper("helperMissing", o -> "missing:" + o.name)
                .build();
        var second = Handlebars.builder()
                .withHelper("greet", o -> "second " + o.argument(0))
                .withHelper("pick", o -> "direct")
                .build();
        for (var name : List.of("Ada", "Grace")) {
            var model = Map.of("name", name, "value", "selected");
            assertThat(first.render(template, model)).isEqualTo("helper/first " + name + "/selected/missing:missing");
            assertThat(second.render(template, model)).isEqualTo(name + "/second " + name + "/direct/");
        }
    }

    @Test
    void preparedInterpolationsRenderRegisteredHelpers() {
        var runtime = RuntimeHandlebars.builder()
                .withHelper("value", options -> "value")
                .build();
        assertThat(runtime.render(runtime.getInlineTemplate("{{value}}/{{value 'argument'}}"), Map.of()))
                .isEqualTo("value/value");
    }

    @Test
    void preparedBlocksEvaluateFreshArgumentsAndHashValuesForEveryInvocation() {
        var runtime = RuntimeHandlebars.builder()
                .withHelper("echo", options -> {
                    String name = options.argument(0);
                    var result = name + options.<String>hash("suffix");
                    options.arguments[0] = "changed";
                    options.hash.put("suffix", "changed");
                    return result;
                })
                .build();
        var template = runtime.getInlineTemplate("{{#each items as |item index|}}{{#with item as |selected|}}"
                + "{{index}}:{{echo selected.name suffix='!'}}/{{@index}}/{{@root.title}};"
                + "{{/with}}{{/each}}");
        for (var title : List.of("first", "second")) {
            var model = Map.of("title", title, "items", List.of(Map.of("name", "Ada"), Map.of("name", "Grace")));
            assertThat(runtime.render(template, model)).isEqualTo("0:Ada!/0/" + title + ";1:Grace!/1/" + title + ";");
        }
    }

    @Test
    void preparedInlinePartialsAndLambdaExpansionsKeepLoopBindings() {
        var runtime = RuntimeHandlebars.builder().build();
        var template = runtime.getInlineTemplate("{{#each items as |item|}}{{> cell}}"
                + "{{#*inline 'cell'}}{{item.name}}/{{@index}}/{{@root.title}}/{{{item.lambda}}}{{/inline}};"
                + "{{/each}}");
        Lambda value = () -> "{{item.name}}";
        for (var title : List.of("first", "second")) {
            var model = Map.of(
                    "title",
                    title,
                    "items",
                    List.of(Map.of("name", "Ada", "lambda", value), Map.of("name", "Grace", "lambda", value)));
            assertThat(runtime.render(template, model))
                    .isEqualTo("Ada/0/" + title + "/Ada;Grace/1/" + title + "/Grace;");
        }
    }

    @Test
    void preparedBlocksDoNotShareMutableParameterNamesBetweenInvocations() {
        var runtime = RuntimeHandlebars.builder()
                .withHelper("alias", options -> {
                    var result = options.fn(options.context, new BlockScope(Map.of(), options.<Object>argument(0)))
                            .toString();
                    options.fn.blockParams[0] = "changed";
                    return result;
                })
                .build();
        var template =
                runtime.getInlineTemplate("{{#each items}}{{#alias this as |value|}}{{value}}{{/alias}}{{/each}}");
        assertThat(runtime.render(template, Map.of("items", List.of("a", "b")))).isEqualTo("ab");
        assertThat(runtime.render(template, Map.of("items", List.of("c", "d")))).isEqualTo("cd");
    }

    @Test
    void supportsMissingHelpers() throws Exception {
        var handlebars = Handlebars.builder()
                .withHelper("helperMissing", o -> "missing:" + o.name)
                .build();
        assertThat(render(
                        RuntimeHandlebars.builder().build().getInlineTemplate("{{unknown}}/{{unknown 'x'}}"),
                        handlebars,
                        Map.of()))
                .isEqualTo("missing:unknown/missing:unknown");
        assertThat(render(
                        RuntimeHandlebars.builder()
                                .build()
                                .getInlineTemplate("{{#unknown}}section{{else}}inverse{{/unknown}}"),
                        handlebars,
                        Map.of()))
                .isEqualTo("section");
    }

    @Test
    void supportsPartialsAndDynamicNames() throws Exception {
        var runtime = runtime(Map.of(
                "card", "{{name}}/{{extra}}",
                "main", "{{> card user extra='x'}}|{{> (selected) user}}|{{> (lookup . 'selected') user}}"));
        var handlebars = runtime;
        assertThat(render(
                        handlebars.getTemplate("main"),
                        handlebars,
                        Map.of("user", new User("Ada", 37), "selected", "card")))
                .isEqualTo("Ada/x|Ada/|Ada/");
    }

    @Test
    void hoistsAndScopesInlinePartials() throws Exception {
        var runtime = runtime(Map.of("p", "outer"));
        var handlebars = runtime;
        assertThat(render(
                        runtime.getInlineTemplate(
                                "{{#with user}}{{> p}}{{#*inline 'p'}}{{name}}{{/inline}}{{/with}}|{{> p}}"),
                        handlebars,
                        Map.of("user", new User("Ada", 37))))
                .isEqualTo("Ada|outer");
    }

    @Test
    void supportsPartialBlocksAndFallback() throws Exception {
        var runtime = runtime(Map.of("layout", "<{{> @partial-block}}>"));
        var handlebars = runtime;
        assertThat(render(
                        runtime.getInlineTemplate(
                                "{{#> layout}}{{name}}{{/layout}}|{{#> missing}}fallback{{/missing}}"),
                        handlebars,
                        Map.of("name", "Ada")))
                .isEqualTo("<Ada>|fallback");
    }

    @Test
    void supportsInheritanceAndOverrides() throws Exception {
        var runtime = runtime(Map.of("layout", "A{{$title}}default{{/title}}Z"));
        var handlebars = runtime;
        assertThat(render(
                        runtime.getInlineTemplate("{{<layout}}{{$title}}{{name}}{{/title}}{{/layout}}"),
                        handlebars,
                        Map.of("name", "Ada")))
                .isEqualTo("AAdaZ");
        assertThat(render(runtime.getInlineTemplate("{{> layout}}"), handlebars, Map.of()))
                .isEqualTo("AdefaultZ");
    }

    @Test
    void supportsPartialIndentation() throws Exception {
        var runtime = runtime(Map.of("p", "a\nb\n"));
        var handlebars = runtime;
        assertThat(render(runtime.getInlineTemplate("X\n  {{> p}}\nY"), handlebars, Map.of()))
                .isEqualTo("X\n  a\n  b\nY");
        var noIndent = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.PREVENT_INDENT))
                .build();
        assertThat(render(noIndent.getInlineTemplate("X\n  {{> p}}\nY"), handlebars, Map.of()))
                .isEqualTo("X\n  a\nb\nY");
    }

    @Test
    void supportsCompilerOptions() throws Exception {
        var model = Map.of("name", "root", "user", Map.of("value", 1));
        var handlebars = Handlebars.builder().build();
        var compat = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.COMPAT))
                .build();
        assertThat(render(compat.getInlineTemplate("{{#with user}}{{name}}/{{this.name}}{{/with}}"), handlebars, model))
                .isEqualTo("root/");
        var standalone = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.IGNORE_STAND_ALONE))
                .build();
        assertThat(render(standalone.getInlineTemplate("a\n{{! x}}\nb"), handlebars, model))
                .isEqualTo("a\n\nb");
        var runtime = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.EXPLICIT_PARTIAL_CONTEXT))
                .withLoader(name -> name.equals("p") ? "{{name}}" : null)
                .build();
        assertThat(render(runtime.getInlineTemplate("{{> p}}|{{> p this}}"), runtime, model))
                .isEqualTo("|root");
    }

    @Test
    void supportsVarargCompilerOptions() throws Exception {
        var handlebars = Handlebars.builder().build();
        var standalone = RuntimeHandlebars.builder()
                .withOptions(CompilerOption.IGNORE_STAND_ALONE, CompilerOption.COMPAT)
                .build();
        assertThat(render(standalone.getInlineTemplate("a\n{{! x}}\nb"), handlebars, Map.of()))
                .isEqualTo("a\n\nb");
    }

    @Test
    void strictModeReportsSourceAndRestoresFrame() {
        var template = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.STRICT))
                .build()
                .getInlineTemplate("broken", "line\n{{missing}}");
        var engine = Handlebars.builder().build().newSession();
        try (var out = engine.buffer()) {
            assertThatThrownBy(() -> template.render(engine, Map.of()))
                    .isInstanceOfSatisfying(TemplateException.class, e -> {
                        assertThat(e.getTemplateName()).isEqualTo("broken");
                        assertThat(e.getLine()).isEqualTo(2);
                        assertThat(e.getColumn()).isEqualTo(1);
                        assertThat(e.getTag()).isEqualTo("{{missing}}");
                        assertThat(e.getCause()).hasMessageContaining("'missing' not defined");
                    });
            assertThat(((RenderContext) engine).peekFrame()).isNull();
        }
    }

    @Test
    void strictModeRelaxesUnlessAndHashArguments() throws Exception {
        var runtime = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.STRICT))
                .build();
        var handlebars = Handlebars.builder()
                .withHelper("hash", o -> o.hash.containsKey("value"))
                .build();
        assertThat(render(
                        runtime.getInlineTemplate("{{#unless absent}}yes{{/unless}}/{{hash value=absent}}"),
                        handlebars,
                        Map.of()))
                .isEqualTo("yes/true");
        assertThat(render(runtime.getInlineTemplate("{{hash value=(eq absent null)}}"), handlebars, Map.of()))
                .isEqualTo("true");
    }

    @Test
    void strictModeDoesNotUseMissingHelperFallback() throws Exception {
        var runtime = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.STRICT))
                .build();
        var handlebars = Handlebars.builder()
                .withHelper("helperMissing", o -> "fallback")
                .build();
        assertThatThrownBy(() -> render(runtime.getInlineTemplate("{{unknown 1}}"), handlebars, Map.of()))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("'unknown' not defined");
        var model = new HashMap<String, Object>();
        model.put("value", null);
        assertThat(render(runtime.getInlineTemplate("{{value}}"), handlebars, model))
                .isEmpty();
    }

    @Test
    void buildTimeRegistryFeedsRuntimeTemplatesAndPartials() throws Exception {
        ExecutableTemplate<Object> precompiled = (engine, model) -> {
            engine.write("AOT:");
            ((RenderContext) engine).invokePartial("runtime", model, Map.of(), null);
        };
        var handlebars = RuntimeHandlebars.builder()
                .withRegistry(name -> name.equals("aot") || name.equals("shadowed") ? precompiled : null)
                .withLoader(Map.of("runtime", "{{name}}", "shadowed", "loader")::get)
                .build();
        assertThat(handlebars.getTemplate("aot")).isSameAs(precompiled);
        assertThat(handlebars.getTemplate("shadowed")).isSameAs(precompiled);
        assertThat(render(handlebars.getInlineTemplate("main", "{{> aot}}"), handlebars, Map.of("name", "Ada")))
                .isEqualTo("AOT:Ada");
    }

    @Test
    void multipleLoadersAreComposedInOrder() throws Exception {
        TemplateLoader first = Map.of("a", "first-a")::get;
        TemplateLoader second = Map.of("a", "second-a", "b", "second-b")::get;
        var handlebars = RuntimeHandlebars.builder().withLoader(first, second).build();
        assertThat(render(handlebars.getTemplate("a"), handlebars, Map.of())).isEqualTo("first-a");
        assertThat(render(handlebars.getTemplate("b"), handlebars, Map.of())).isEqualTo("second-b");
        assertThatThrownBy(() -> handlebars.getTemplate("c")).isInstanceOf(TemplateException.NotFound.class);
        assertThat(TemplateLoader.composite(first)).isSameAs(first);
        assertThatThrownBy(TemplateLoader::composite).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void knownHelpersOnlyRejectsUnknownHelpers() throws Exception {
        var runtime = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.KNOWN_HELPERS_ONLY))
                .build();
        var handlebars = Handlebars.builder()
                .withHelper("helperMissing", o -> "fallback")
                .build();
        assertThat(render(runtime.getInlineTemplate("{{eq 1 1}}/{{missing}}"), handlebars, Map.of()))
                .isEqualTo("true/");
        assertThatThrownBy(() -> render(runtime.getInlineTemplate("{{missing 1}}"), handlebars, Map.of()))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Unknown helper");
    }

    @Test
    void supportsCustomLookupAndFormatting() throws Exception {
        var handlebars = Handlebars.builder()
                .withPropertyLookup(new PropertyLookup() {
                    public boolean supports(Object scope) {
                        return scope instanceof Integer;
                    }

                    public Object lookup(Object scope, String name, FallbackMode mode) {
                        return scope;
                    }
                })
                .withFormatter(value -> value == null ? null : "[" + value + "]")
                .withEscapingStrategy(value -> value)
                .build();
        assertThat(render(RuntimeHandlebars.builder().build().getInlineTemplate("{{value}}"), handlebars, 42))
                .isEqualTo("[42]");
    }

    @Test
    void cachesSuccessfullyLoadedTemplates() throws Exception {
        var runtime = runtime(Map.of("p", "original"));
        var first = runtime.getTemplate("p");
        assertThat(runtime.getTemplate("p")).isSameAs(first);
        assertThat(render(first, Handlebars.builder().build(), null)).isEqualTo("original");
        assertThatThrownBy(() -> runtime.getTemplate("missing"))
                .isInstanceOf(TemplateException.NotFound.class)
                .hasMessageContaining("Template not found: missing");
    }

    @Test
    void loadsTemplatesFromFilesystemAndClasspath(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tempDir)
            throws Exception {
        var file = tempDir.resolve("one.hbs");
        java.nio.file.Files.writeString(file, "File {{name}}");
        var fs = RuntimeHandlebars.builder()
                .withLoader(TemplateLoader.filesystem(tempDir, ".hbs"))
                .build();
        var handlebars = fs;
        assertThat(render(fs.getTemplate("one"), handlebars, Map.of("name", "Ada")))
                .isEqualTo("File Ada");
        assertThat(render(fs.getTemplate("one"), handlebars, Map.of("name", "Bob")))
                .isEqualTo("File Bob");

        var classpath = RuntimeHandlebars.builder()
                .withLoader(TemplateLoader.classpath("templates", ".hbs"))
                .build();
        assertThat(render(classpath.getTemplate("classpath-example"), handlebars, Map.of("name", "Ada")))
                .isEqualTo("Classpath Ada\n");
    }

    @Test
    void inlineTemplatesCanBeNamedForDiagnostics() {
        var handlebars = RuntimeHandlebars.builder().build();
        assertThatThrownBy(() -> handlebars.getInlineTemplate("emails/welcome", "{{#if}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("emails/welcome");
    }

    @Test
    void runtimeBuilderPreservesSharedBuilderConfiguration() throws Exception {
        var handlebars = RuntimeHandlebars.builder()
                .withData("app", "site")
                .withHelper("decorate", o -> "[" + o.argument(0) + "]")
                .withEscapingStrategy(value -> value)
                .build();
        assertThat(render(
                        handlebars.getInlineTemplate("{{@app}}/{{decorate name}}"), handlebars, Map.of("name", "Ada")))
                .isEqualTo("site/[Ada]");
    }

    @Test
    void runtimeOptionsRemainIndependentOfCallerAndBuilderChanges() {
        var options = EnumSet.of(CompilerOption.STRICT);
        var builder = RuntimeHandlebars.builder().withOptions(options);
        options.clear();
        var strict = builder.build();
        var relaxed = builder.withOptions(Set.of()).build();

        assertThatThrownBy(() -> strict.render(strict.getInlineTemplate("{{missing}}"), Map.of()))
                .isInstanceOf(TemplateException.class);
        assertThat(relaxed.render(relaxed.getInlineTemplate("{{missing}}"), Map.of()))
                .isEmpty();
    }

    @Test
    void runtimeHandlebarsIsTheRenderingEnvironment() throws Exception {
        var handlebars = RuntimeHandlebars.builder().build();
        assertThat(render(handlebars.getInlineTemplate("Hello {{name}}"), handlebars, Map.of("name", "Ada")))
                .isEqualTo("Hello Ada");
    }

    @Test
    void rendersModelTemplateAtRuntime() {
        var handlebars = RuntimeHandlebars.builder().build();
        var user = new TemplatedUser("Ada");
        assertThat(handlebars.renderModel(user)).isEqualTo("Hello Ada.");
        var template = handlebars.getModelTemplate(TemplatedUser.class);
        assertThat(handlebars.getModelTemplate(TemplatedUser.class)).isSameAs(template);
        assertThat(handlebars.renderBytes(template, user)).isEqualTo("Hello Ada.".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void resolvesModelTemplateFromRegistryByName() {
        TemplateRegistry registry =
                name -> "templated-user.hbs".equals(name) ? (ExecutableTemplate<Object>) (session, model) -> {} : null;
        var handlebars = RuntimeHandlebars.builder().withRegistry(registry).build();
        assertThat(handlebars.getModelTemplate(TemplatedUser.class)).isNotNull();
        assertThat(ModelTemplate.Names.resolve(TemplatedUser.class.getAnnotation(ModelTemplate.class), "HTMLPage"))
                .isEqualTo("html-page.hbs");
    }

    @Test
    void rejectsUnannotatedModelTemplateLookup() {
        var handlebars = RuntimeHandlebars.builder().build();
        assertThatThrownBy(() -> handlebars.getModelTemplate(User.class))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("@ModelTemplate not found")
                .hasMessageContaining(User.class.getName());
    }

    @Test
    void rejectsTemplateNamesOutsideConfiguredRoots(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tempDir) {
        var filesystem = RuntimeHandlebars.builder()
                .withLoader(TemplateLoader.filesystem(tempDir, ".hbs"))
                .build();
        assertThatThrownBy(() -> filesystem.getTemplate("../outside"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid filesystem template name");
        var classpath = RuntimeHandlebars.builder()
                .withLoader(TemplateLoader.classpath("templates", ".hbs"))
                .build();
        assertThatThrownBy(() -> classpath.getTemplate("../outside"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid classpath template name");
    }

    @Test
    void filesystemLoaderDoesNotFollowSymlinksOutsideRoot(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tempDir)
            throws Exception {
        var root = java.nio.file.Files.createDirectory(tempDir.resolve("templates"));
        var outside = java.nio.file.Files.writeString(tempDir.resolve("outside.hbs"), "outside");
        java.nio.file.Files.createSymbolicLink(root.resolve("escape.hbs"), outside);
        var filesystem = RuntimeHandlebars.builder()
                .withLoader(TemplateLoader.filesystem(root, ".hbs"))
                .build();

        assertThatThrownBy(() -> filesystem.getTemplate("escape"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("escapes the configured root");
    }

    @Test
    void rejectsInvalidDeclarations() {
        var runtime = RuntimeHandlebars.builder().build();
        assertThatThrownBy(() -> runtime.getInlineTemplate("{{#fragment name}}x{{/fragment}}"))
                .isInstanceOf(TemplateException.class);
        assertThatThrownBy(() ->
                        runtime.getInlineTemplate("{{#fragment 'x'}}a{{/fragment}}{{#fragment 'x'}}b{{/fragment}}"))
                .isInstanceOf(TemplateException.class);
        assertThatThrownBy(() -> runtime.getInlineTemplate("{{#*inline name}}x{{/inline}}"))
                .isInstanceOf(TemplateException.class);
    }

    @Test
    void rendersFragmentsAndReportsMissingOnes() throws Exception {
        var template = RuntimeHandlebars.builder()
                .build()
                .getInlineTemplate("A{{#fragment 'greeting'}}Hello {{name}}{{/fragment}}Z");
        var handlebars = Handlebars.builder().build();
        assertThat(render(template, handlebars, Map.of("name", "Ada"))).isEqualTo("AHello AdaZ");
        var engine = handlebars.newSession();
        try (var out = engine.buffer()) {
            template.renderFragment("greeting", engine, Map.of("name", "Ada"));
            assertThat(text(engine)).isEqualTo("Hello Ada");
            assertThatThrownBy(() -> template.renderFragment("missing", engine, Map.of()))
                    .isInstanceOf(TemplateException.class);
            assertThat(((RenderContext) engine).peekFrame()).isNull();
        }
    }

    @Test
    void normalizesFragmentWhitespaceWithoutStrippingModelValues() throws Exception {
        var template = RuntimeHandlebars.builder()
                .build()
                .getInlineTemplate(
                        "{{#fragment 'content'}}\n    start\n    {{#if ok}}\n    {{value}}\n    {{/if}}\n    end\n{{/fragment}}");
        var engine = Handlebars.builder().build().newSession();
        try (var out = engine.buffer()) {
            template.renderFragment("content", engine, Map.of("ok", true, "value", "  model\n  whitespace"));
            assertThat(text(engine)).isEqualTo("start\n  model\n  whitespace\nend");
        }
    }

    @Test
    void dynamicPartialHelpersRetainWhitespaceInsideArguments() throws Exception {
        var handlebars = RuntimeHandlebars.builder()
                .withLoader(Map.of("partial with spaces", "yes")::get)
                .withHelper("choose", o -> o.argument(0))
                .build();
        assertThat(render(handlebars.getInlineTemplate("{{> (choose 'partial with spaces')}}"), handlebars, Map.of()))
                .isEqualTo("yes");
    }

    @Test
    void rejectsArgumentsOnContextReferencesDuringPreparation() throws Exception {
        var runtime = RuntimeHandlebars.builder().build();
        for (var source : List.of(
                "{{this foo}}",
                "{{. foo}}",
                "{{this key=foo}}",
                "{{. key=foo}}",
                "{{#this foo}}unused{{/this}}",
                "{{helper (this foo)}}",
                "{{helper key=(. foo)}}",
                "{{> card (this foo)}}",
                "{{> card key=(this foo)}}",
                "{{> (this foo)}}",
                "{{*decorator key=(this foo)}}")) {
            assertThatThrownBy(() -> runtime.getInlineTemplate("invalid", source))
                    .isInstanceOf(TemplateException.class)
                    .hasMessageContaining("Cannot pass arguments to context reference");
        }
        assertThat(render(runtime.getInlineTemplate("{{this}}/{{.}}"), runtime, "context"))
                .isEqualTo("context/context");
    }

    @Test
    void unknownHelpersAndPartialsFailExplicitly() {
        var handlebars = Handlebars.builder().build();
        var runtime = RuntimeHandlebars.builder().build();
        assertThatThrownBy(() -> render(runtime.getInlineTemplate("{{unknown 1}}"), handlebars, Map.of()))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Missing helper");
        assertThatThrownBy(() -> render(runtime.getInlineTemplate("{{> missing}}"), handlebars, Map.of()))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("could not be found");
        assertThatThrownBy(() -> runtime.getInlineTemplate("{{#each}}x{{/each}}"))
                .isInstanceOf(TemplateException.class)
                .hasMessageContaining("Must pass iterator to '#each'");
    }

    @Test
    void reportsPartialErrorsAtTheirOwnSource() {
        var runtime = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.STRICT))
                .withLoader(name -> name.equals("p") ? "{{missing}}" : null)
                .build();
        var handlebars = runtime;
        assertThatThrownBy(() -> render(runtime.getInlineTemplate("main", "{{> p}}"), handlebars, Map.of()))
                .isInstanceOfSatisfying(
                        TemplateException.class,
                        e -> assertThat(e.getTemplateName()).isEqualTo("p"));
    }

    @Test
    void getterFailuresPreserveTheirCauseAndPartialLocation() {
        for (var options : List.of(Set.<CompilerOption>of(), Set.of(CompilerOption.STRICT))) {
            var runtime = RuntimeHandlebars.builder()
                    .withOptions(options)
                    .withLoader(name -> name.equals("shared/card") ? "Card:\n{{project.status}}" : null)
                    .build();
            var engine = runtime.newSession();
            try (var out = engine.buffer()) {
                assertThatThrownBy(() -> runtime.getInlineTemplate("main", "{{> shared/card}}")
                                .render(engine, Map.of("project", new BrokenBean())))
                        .isInstanceOfSatisfying(TemplateException.class, e -> {
                            assertThat(e.getTemplateName()).isEqualTo("shared/card");
                            assertThat(e.getLine()).isEqualTo(2);
                            assertThat(e.getColumn()).isEqualTo(1);
                            assertThat(e.getTag()).isEqualTo("{{project.status}}");
                            assertThat(e.getCause())
                                    .isInstanceOf(IllegalStateException.class)
                                    .hasMessage("No status");
                        });
                assertThat(((RenderContext) engine).peekFrame()).isNull();
            }
        }
    }

    @Test
    void reusesTemplatesConcurrentlyWithIndependentEngines() throws Exception {
        var runtime = RuntimeHandlebars.builder().build();
        var template = runtime.getInlineTemplate("{{#each items as |v|}}{{v}}/{{../name}};{{/each}}");
        var handlebars = Handlebars.builder().build();
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var tasks = IntStream.range(0, 40)
                    .<java.util.concurrent.Callable<String>>mapToObj(i ->
                            () -> render(template, handlebars, Map.of("name", i, "items", List.of("a", "b"))))
                    .toList();
            var results = pool.invokeAll(tasks);
            for (int i = 0; i < results.size(); i++) {
                assertThat(results.get(i).get()).isEqualTo("a/" + i + ";b/" + i + ";");
            }
        }
    }

    @Test
    void preparedLoopBlocksRemainLocalToConcurrentRenders() throws Exception {
        var runtime = RuntimeHandlebars.builder().build();
        var template = runtime.getInlineTemplate(
                "{{#each items}}{{#if enabled}}{{name}}{{else}}off{{/if}}" + "/{{../title}}/{{@index}};{{/each}}");
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var tasks = IntStream.range(0, 40)
                    .<java.util.concurrent.Callable<String>>mapToObj(i -> () -> runtime.render(
                            template,
                            Map.of(
                                    "title",
                                    i,
                                    "items",
                                    List.of(
                                            Map.of("name", "a" + i, "enabled", true),
                                            Map.of("enabled", false),
                                            Map.of("name", "b" + i, "enabled", true)))))
                    .toList();
            var results = pool.invokeAll(tasks);
            for (int i = 0; i < results.size(); i++) {
                assertThat(results.get(i).get())
                        .isEqualTo("a" + i + "/" + i + "/0;off/" + i + "/1;b" + i + "/" + i + "/2;");
            }
        }
    }

    @Test
    void cachesMethodMetadataConcurrentlyWithoutSharingModelValues() throws Exception {
        var runtime = RuntimeHandlebars.builder()
                .withHelper("greet", o -> "helper " + o.argument(0))
                .build();
        var template = runtime.getInlineTemplate("{{greet name}}");
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var tasks = IntStream.range(0, 40)
                    .<java.util.concurrent.Callable<String>>mapToObj(i -> () -> runtime.render(
                            template, i % 2 == 0 ? new GreetingModel("name" + i) : Map.of("name", "name" + i)))
                    .toList();
            var results = pool.invokeAll(tasks);
            for (int i = 0; i < results.size(); i++) {
                assertThat(results.get(i).get()).isEqualTo((i % 2 == 0 ? "model " : "helper ") + "name" + i);
            }
        }
    }

    @Test
    void bindsBlockParametersEvenWhenContextDoesNotChange() throws Exception {
        var handlebars = Handlebars.builder()
                .withHelper("alias", o -> o.fn(o.context, new BlockScope(Map.of(), "bound")))
                .build();
        assertThat(render(
                        RuntimeHandlebars.builder().build().getInlineTemplate("{{#alias as |v|}}{{v}}{{/alias}}"),
                        handlebars,
                        Map.of()))
                .isEqualTo("bound");
    }

    @Test
    void nullBlockParameterShadowsOuterBinding() throws Exception {
        var handlebars = Handlebars.builder()
                .withHelper("alias", o -> o.fn(o.context, new BlockScope(Map.of(), o.<Object>argument(0))))
                .build();
        assertThat(render(
                        RuntimeHandlebars.builder()
                                .build()
                                .getInlineTemplate(
                                        "{{#alias 'outer' as |v|}}{{v}}/{{#alias null as |v|}}{{v}}{{/alias}}/{{v}}{{/alias}}"),
                        handlebars,
                        Map.of()))
                .isEqualTo("outer//outer");
    }

    private static RuntimeHandlebars runtime(Map<String, String> templates) {
        return RuntimeHandlebars.builder().withLoader(templates::get).build();
    }

    private static String render(ExecutableTemplate<Object> template, Handlebars handlebars, Object model)
            throws Exception {
        var engine = handlebars.newSession();
        try (var out = engine.buffer()) {
            template.render(engine, model);
            return text(engine);
        }
    }

    private static String text(RenderSession engine) throws Exception {
        var bytes = new ByteArrayOutputStream();
        engine.buffer().writeTo(bytes);
        return bytes.toString(StandardCharsets.UTF_8);
    }
}
