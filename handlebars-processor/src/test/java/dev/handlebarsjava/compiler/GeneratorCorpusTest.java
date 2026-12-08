/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.compiler;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.testing.compile.Compilation;
import com.google.testing.compile.Compiler;
import com.google.testing.compile.JavaFileObjects;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.parser.HandlebarsParser;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.TypeElement;
import javax.tools.Diagnostic;
import org.junit.jupiter.api.Test;

/** Compiles a broad corpus of templates against a rich model and helper set under every option family. */
class GeneratorCorpusTest {
    private static final Map<String, String> SOURCES = new LinkedHashMap<>();

    static {
        SOURCES.put("sample.Item", """
            package sample;
            import java.util.*;
            import dev.handlebarsjava.*;
            import org.jspecify.annotations.Nullable;
            public class Item {
                public String title;
                public int qty;
                public Item next;
                public List<String> tags;
                public String getLabel() { return title; }
                public boolean isActive() { return true; }
                public @Nullable String nick() { return null; }
                public String format(String value) { return value; }
                public void touch() {}
                public void touchWith(String value) {}
                public Object upper(Options options) { return null; }
                public Object between(TemplateBlock fn, TemplateBlock inverse) { return null; }
                public String ctx(@Helper.Context Object context, @Helper.Hash("sep") String sep, long n) { return ""; }
                public String size() { return ""; }
            }
            """);
        SOURCES.put("sample.Box", """
            package sample;
            public class Box<T extends Comparable<T>> {
                public T value() { return null; }
                public java.util.List<? extends T> many() { return null; }
                public java.util.List<? super T> sink() { return null; }
            }
            """);
        SOURCES.put("sample.Model", """
            package sample;
            import java.util.*;
            import org.jspecify.annotations.NonNull;
            import org.jspecify.annotations.Nullable;
            public record Model(
                String name,
                int count,
                boolean flag,
                long big,
                double ratio,
                char ch,
                List<Item> items,
                Map<String, Item> map,
                Item[] arr,
                Item item,
                @Nullable Item maybe,
                @NonNull Item sure,
                Object any,
                Optional<String> opt,
                Set<String> set,
                List<?> wild,
                int[] nums,
                Boolean boxed,
                Box<String> box,
                Map<String, List<Item>> groups,
                Collection<Item> all) {
                public String upper(String value) { return value; }
                public static String stat() { return ""; }
                public String class_() { return ""; }
            }
            """);
        SOURCES.put("sample.Helpers", """
            package sample;
            import dev.handlebarsjava.*;
            public class Helpers {
                public static String shout(String s) { return s; }
                public String inst(String s) { return s; }
                public static String joined(String... parts) { return ""; }
                public static String optionsHelper(Options options) { return ""; }
                public static Object wrap(TemplateBlock fn, TemplateBlock inverse, String x) { return null; }
                public static Object wrapOne(TemplateBlock fn, String x) { return null; }
                public static String ctx(@Helper.Context Object c, String x) { return x; }
                public static String hashed(@Helper.Hash("sep") String sep, @Helper.Hash String other, String x) {
                    return x;
                }
                public static void log(String x) {}
                public static void voidBlock(Options options) {}
                public static int add(int a, long b, double c, boolean d, char e, float f, short g, byte h) {
                    return 0;
                }
                public static String over(String a) { return a; }
                public static String over(String a, String b) { return a; }
                public static String noargs() { return ""; }
                public static String objarg(Object o) { return ""; }
                public static String num(Number n, java.math.BigInteger b) { return ""; }
                public static String hasThings() { return ""; }
            }
            """);
        SOURCES.put("sample.Fancy", """
            package sample;
            import dev.handlebarsjava.*;
            public enum Fancy implements Helper {
                UP, @Helper.Method("loud") DOWN;
                public Object apply(Options options) { return null; }
            }
            """);
        SOURCES.put("sample.Prefixed", """
            package sample;
            import dev.handlebarsjava.*;
            @Helper.Provider(prefix = "x.")
            public class Prefixed {
                @Helper.Method("pre") public static String pre(String s) { return s; }
                @Helper.Method public static String other() { return ""; }
                public static String hidden() { return ""; }
            }
            """);
        SOURCES.put("sample.Dollar", """
            package sample;
            import dev.handlebarsjava.*;
            @Helper.Provider(prefix = "$")
            public class Dollar {
                public static String up(String s) { return s; }
            }
            """);
        SOURCES.put("sample.Other", """
            package sample;
            public class Other {
                public static String over(String a) { return a; }
                public static String shout(String a) { return a; }
            }
            """);
    }

    private static final List<String> HELPERS = List.of(
            "sample.Helpers", "sample.Fancy", "sample.Prefixed", "sample.Dollar", "sample.Other", "sample.Helpers.log");

    private static final List<String> TEMPLATES = List.of(
            "plain text",
            "",
            "{{! comment}}text",
            "{{!-- multi\nline --}}x",
            "{{=<% %>=}}<% name %>",
            "{{name}} {{{name}}} {{&name}}",
            "{{item.title}} {{item.next.next.title}} {{maybe.title}} {{sure.title}}",
            "{{this}} {{.}} {{this.name}} {{./name}} {{[name]}} {{items.[0].title}} {{items.0.title}}",
            "{{arr.length}} {{items.size}} {{items.length}} {{nums.length}} {{nums.size}} {{set.size}}",
            "{{missing}} {{a.b.c}} {{count}} {{flag}} {{big}} {{ratio}} {{ch}} {{boxed}} {{opt}}",
            "{{@root.name}} {{@index}} {{@key}} {{@first}} {{@foo.bar}} {{@root.item.title}}",
            "{{box.value}} {{box.many}} {{box.sink}} {{groups.x}} {{class}} {{item.default}} {{new}}",
            "{{shout name}} {{shout \"lit\"}} {{shout 1}} {{shout -1.5}} {{shout null}} {{shout undefined}}",
            "{{add 1 2 3.5 true 'a' 1 2 3}} {{add}} {{add 1}}",
            "{{shout 123456789012345678901234567890}} {{shout 1e400}}",
            "{{joined \"a\" name \"c\"}} {{joined}} {{hashed \"x\" sep=\", \" other=name}} {{hashed \"x\"}}",
            "{{ctx \"x\"}} {{log \"x\"}} {{log name}} {{noargs}} {{inst name}} {{over \"a\"}} {{over \"a\" \"b\"}}",
            "{{shout (shout name)}} {{shout (log name)}}",
            "{{loud name}} {{up name}} {{x.pre name}} {{$up name}} {{x.other}} {{hidden}}",
            "{{runtimeOne name}} {{runtimeOne}} {{runtimeOne a=1}} {{shout (runtimeOne)}}",
            "{{item.format \"x\"}} {{item.touch}} {{item.getLabel}} {{item.touchWith \"x\"}} {{item.nick}}",
            "{{item.ctx \"a\" sep=\"b\"}} {{item.upper}} {{item.between}} {{item.size}} {{item.format}}",
            "{{unknown 1 2}} {{unknown a=1}} {{unknown}} {{a.b 1}} {{items.size 1}}",
            "{{upper name}} {{stat}} {{upper}} {{objarg name}} {{objarg item}} {{num 1 2}}",
            "{{num count name}} {{num item.qty 5}} {{shout item.title}} {{shout item.qty}} {{shout (shout 1)}}",
            "{{#if flag}}a{{else}}b{{/if}}",
            "{{#if flag}}a{{/if}}",
            "{{#if flag}}{{else}}b{{/if}}",
            "{{#if flag}}{{/if}}",
            "{{#if flag}}{{name}}{{else}}{{count}}{{/if}}",
            "{{#unless flag}}a{{else}}b{{/unless}}{{#unless flag}}x{{/unless}}{{#unless item}}{{name}}{{/unless}}",
            "{{^flag}}x{{/flag}}{{^items}}none{{/items}}{{^name}}{{name}}{{/name}}",
            "{{#if a}}x{{else if b}}y{{else}}z{{/if}}",
            "{{#if (eq count 1)}}x{{/if}} {{#if (shout name)}}x{{/if}} {{#if item.title}}x{{/if}} {{#if ../flag}}x{{/if}}",
            "{{#each items}}{{title}}{{@index}}{{qty}}{{/each}}",
            "{{#each items as |i n|}}{{i.title}}{{n}}{{/each}}{{#each items as |i|}}{{i.title}}{{/each}}",
            "{{#each map}}{{@key}}{{title}}{{else}}empty{{/each}}",
            "{{#each arr}}x{{/each}}{{#each nums}}{{this}}{{/each}}{{#each items}}x{{else}}y{{/each}}",
            "{{#each items}}{{else}}y{{/each}}{{#each items}}{{/each}}{{#each wild}}{{this}}{{/each}}",
            "{{#each opt}}x{{/each}}{{#each set}}{{this}}{{/each}}{{#each groups}}{{#each this}}{{title}}{{/each}}{{/each}}",
            "{{#each all}}{{title}}{{/each}}{{#each box.many}}{{this}}{{/each}}{{#each any}}{{x}}{{/each}}",
            "{{#each name}}x{{/each}}{{#each count}}x{{/each}}{{#each (shout name)}}x{{/each}}",
            "{{#each items hash=1}}x{{/each}}{{#each}}x{{/each}}",
            "{{#with item}}{{title}}{{/with}}{{#with item as |it|}}{{it.title}}{{/with}}",
            "{{#with item}}{{title}}{{else}}no{{/with}}{{#with maybe}}x{{/with}}{{#with name}}{{this}}{{/with}}",
            "{{#with item.next}}{{../name}}{{title}}{{/with}}{{#with items}}{{this}}{{/with}}",
            "{{#items}}{{title}}{{/items}}{{#item}}{{title}}{{/item}}{{#flag}}x{{/flag}}{{#name}}x{{/name}}",
            "{{#boxed}}x{{/boxed}}{{#count}}x{{/count}}{{#arr}}{{title}}{{/arr}}{{#map}}x{{/map}}{{#any}}x{{/any}}",
            "{{#eq count 1}}a{{else}}b{{/eq}}{{#neq count 1}}a{{/neq}}{{#lt count 1}}a{{/lt}}{{#lte 1 2}}a{{/lte}}",
            "{{#gt count 1}}a{{/gt}}{{#gte count 1}}a{{else}}c{{/gte}}{{#eq count}}a{{/eq}}{{#eq 1 2 3}}a{{/eq}}",
            "{{#eq count 1}}{{/eq}}{{#eq count 1}}{{else}}x{{/eq}}{{#and flag flag}}x{{/and}}{{#or flag flag}}x{{/or}}",
            "{{#not flag}}x{{/not}}{{#lookup item \"title\"}}x{{/lookup}}{{#hasThings}}x{{/hasThings}}",
            "{{#unknown 1}}x{{/unknown}}{{#unknown}}x{{/unknown}}{{#unknown a=1}}x{{/unknown}}",
            "{{#optionsHelper}}x{{/optionsHelper}}{{#wrap name}}x{{else}}y{{/wrap}}{{#wrapOne name}}x{{/wrapOne}}",
            "{{#voidBlock}}x{{/voidBlock}}{{#runtimeOne}}x{{/runtimeOne}}{{#runtimeOne a}}x{{/runtimeOne}}",
            "{{#item.format \"x\"}}y{{/item.format}}{{#item.upper}}y{{/item.upper}}{{#item.touch}}y{{/item.touch}}",
            "{{#each items}}{{#each tags}}{{../title}}{{../../name}}{{@../index}}{{/each}}{{/each}}",
            "{{#each items}}{{#if @first}}a{{/if}}{{#if @last}}b{{/if}}{{this.title}}{{.}}{{/each}}",
            "{{#each items as |i|}}{{#with i as |j|}}{{j.title}}{{i.title}}{{/with}}{{lookup i \"x\"}}{{i}}{{/each}}",
            "{{#each items as |i|}}{{#i.tags}}x{{/i.tags}}{{#i}}x{{/i}}{{#if i.qty}}x{{/if}}{{shout i.title}}{{/each}}",
            "{{#with item}}{{#each tags}}{{../title}}{{this}}{{/each}}{{../name}}{{../../name}}{{/with}}",
            "{{> foo}} {{> foo item}} {{> foo a=1 b=name}} {{> foo item a=1}} {{> (shout name)}}",
            "{{> (lookup . name)}} {{> (shout name) item}} {{> (runtimeOne)}} {{> [dyn name]}} {{> (dyn)}}",
            "{{> @partial-block}} {{> foo.bar}} {{> ../foo}} {{> \"quoted\"}}",
            "{{#> layout}}content{{/layout}}{{#> layout item}}x{{/layout}}{{#> layout a=1}}{{name}}{{/layout}}",
            "{{#> layout item}}{{#*inline \"x\"}}in{{/inline}}tail{{/layout}}",
            "{{#> layout}}{{/layout}}{{#> (shout name)}}x{{/shout}}{{#> layout}}{{! c}}{{/layout}}",
            "{{#*inline \"my\"}}hi{{name}}{{/inline}}{{> my}}{{#*inline \"e\"}}{{/inline}}",
            "{{* deco}}{{* deco a=1 \"x\"}}{{#* deco}}body{{/deco}}{{#*deco x}}{{name}}{{/deco}}{{#*deco}}{{/deco}}",
            "{{#*deco a=name}}b{{/deco}}text",
            "{{<parent}}{{$block}}override{{/block}}{{/parent}}",
            "{{<parent}}{{$block}}{{name}}{{/block}}{{$other}}{{/other}}text{{/parent}}",
            "{{<parent}}{{/parent}}{{<parent}}{{* deco}}{{#*deco}}b{{/deco}}{{$b}}x{{/b}}{{/parent}}",
            "{{$block}}default{{/block}}{{$empty}}{{/empty}}",
            "  {{$block}}\n  x\n  {{/block}}\n",
            "<div>\n  {{$block}}\n  x\n  {{name}}\n  {{/block}}\n</div>\n  {{$b2}}{{/b2}}",
            "{{#fragment \"row\"}}<tr>{{name}}</tr>{{/fragment}}tail",
            "{{#fragment \"a-b\"}}x{{/fragment}}{{#fragment \"1x\"}}{{#each items}}{{title}}{{/each}}{{/fragment}}",
            "{{#fragment \"!!\"}}x{{/fragment}}",
            "{{~name~}} {{~#if flag~}} x {{~else~}} y {{~/if~}}",
            "   {{#if flag}}\n x\n {{/if}}\n  {{name}}  \n{{! c }}\n  {{> foo}}\n",
            "line1\nline2\n{{name}}\nline3 {{name}}\n",
            "{{{{raw}}}} {{x}} {{{{/raw}}}}{{{{raw}}}}{{{{/raw}}}}",
            "{{class}}{{new}}{{this.class}}{{item.class}}{{items.class}}{{#class}}x{{/class}}{{#new}}x{{/new}}",
            "quote \" back \\ tab \t cr \r nl \n \u2028 \u0001 end",
            "{{shout \"quote \\\" back \\\\\"}} {{shout 'it'}}",
            "{{#if (shout name a=1 b=(shout name))}}x{{/if}}{{shout name a=1}}",
            "{{lookup item \"title\"}} {{lookup items 0}} {{eq count 1}} {{and flag flag}} {{not flag}}",
            "{{#each items}}{{lookup ../groups title}}{{/each}}",
            "{{#each items}}{{#with next}}{{title}}{{../title}}{{/with}}{{/each}}",
            "{{#with sure}}{{title}}{{/with}}{{#with box}}{{value}}{{/with}}{{#each box.many}}x{{/each}}",
            "{{#if item}}{{item.title}}{{item.title}}{{item.next.title}}{{/if}}{{item.title}}{{item.title}}",
            "{{name}}{{name}}{{#if flag}}{{name}}{{/if}}{{#each items}}{{name}}{{/each}}",
            "{{@root.name}}{{#each items}}{{@root.name}}{{@../root}}{{@index}}{{/each}}",
            "{{@data.name}}{{../name}}{{../../name}}{{this/name}}{{item/title}}{{item.[title]}}",
            "{{#each items as |i|}}{{@index}}{{@key}}{{@../index}}{{i.[title]}}{{/each}}",
            "{{blockParams}}{{#with item as |blockParams|}}{{blockParams.title}}{{/with}}",
            "{{#with item as |a|}}{{#with a as |b|}}{{#with b as |c|}}{{c.title}}{{/with}}{{/with}}{{/with}}",
            "{{#> p}}{{#> q}}{{#> r}}x{{/r}}{{/q}}{{/p}}",
            "{{#if flag}}{{> foo}}{{else}}{{> bar}}{{/if}}",
            "{{#each items}}{{> row this}}{{/each}}",
            "{{#if (eq name \"x\")}}{{#with item}}{{title}}{{/with}}{{/if}}",
            "{{#and flag (eq count 1)}}x{{else}}y{{/and}}",
            "{{unknownHelper (unknownHelper2 1) a=(unknownHelper3 name)}}",
            "{{#unknownHelper (unknownHelper2 1)}}x{{else}}y{{/unknownHelper}}",
            "{{a.b.c}}{{#a.b.c}}x{{/a.b.c}}{{#a.b.c 1}}x{{/a.b.c}}{{#../a}}x{{/../a}}{{#@root.a}}x{{/@root.a}}",
            "{{#each items}}{{#unknown}}{{/unknown}}{{/each}}",
            "{{>a}}{{>b}}{{>c}}{{>d}}",
            "{{#*inline \"a\"}}x{{/inline}}{{#*inline \"b\"}}{{> a}}{{/inline}}{{> b}}",
            "{{#*inline name}}x{{/inline}}",
            "{{#with (shout name) as |x|}}{{x}}{{/with}}{{#each (shout name) as |x y|}}{{x}}{{/each}}",
            "{{else}}",
            "{{#if}}x{{/if}}",
            "{{#unless}}x{{/unless}}",
            "{{#with}}x{{/with}}",
            "{{#if flag}}x{{/foo}}",
            "{{name",
            "{{> }}",
            "{{@model sample.Nope}}x",
            "{{@model sample.Item}}\n{{title}}{{label}}{{active}}{{nick}}{{format \"x\"}}{{touch}}{{next.title}}",
            "{{@model sample.Box<java.lang.String>}}\n{{value}}{{many}}{{#each many}}{{this}}{{/each}}",
            "{{@model java.util.List<sample.Item>}}\n{{size}}{{#each this}}{{title}}{{/each}}{{#this}}{{title}}{{/this}}",
            "{{@model java.util.Map<java.lang.String, sample.Item>}}\n{{#each this}}{{title}}{{@key}}{{/each}}",
            "{{@model sample.Item[]}}\n{{length}}{{size}}{{#each this}}{{title}}{{/each}}",
            "{{@model sample.Model}}\n{{name}}{{#with item}}{{title}}{{../name}}{{/with}}",
            "{{@model java.lang.Object}}\n{{name}}",
            "{{@model ? extends sample.Item}}\n{{title}}",
            "{{@model int}}\n{{x}}",
            "{{@model sample.Item<>}}\n{{x}}",
            "a".repeat(19999) + "\uD83D\uDE00" + "b".repeat(30000) + "{{name}}",
            "c".repeat(25000) + "{{name}}",
            "ctl\u0001\u2028\u2029\b\f\r\t\"\\\n{{name}}",
            "{{#if flag}}a\nb\nc\nd\ne\n{{/if}}",
            "{{#each items}}" + "z".repeat(200) + "{{/each}}",
            "{{shout 123456789012345678901234567890}}{{shout 1e999}}{{shout -1e999}}{{shout 1.5}}{{shout 12}}",
            "{{shout (log name)}}{{#if (log name)}}x{{/if}}{{> (log name)}}",
            "{{!-- multi\nline --}}{{! single }}x",
            "{{#> layout}}{{#*inline \"a\"}}x{{/inline}}{{> a}}{{/layout}}{{> (shout name) name}}",
            "{{#each items as |a b|}}{{#each a as |c|}}{{c}}{{b}}{{../x}}{{@root.name}}{{/each}}{{/each}}",
            "{{#if flag}}" + "z".repeat(200) + "{{else}}" + "y".repeat(200) + "{{/if}}");

    private static final List<Set<CompilerOption>> OPTION_SETS = List.of(
            Set.of(),
            Set.of(CompilerOption.STRICT),
            Set.of(CompilerOption.KNOWN_HELPERS_ONLY),
            Set.of(CompilerOption.KNOWN_HELPERS_ONLY, CompilerOption.STRICT),
            Set.of(CompilerOption.COMPAT_MODE, CompilerOption.KEEP_SOURCE, CompilerOption.EXPLICIT_PARTIAL_CONTEXT),
            Set.of(CompilerOption.IGNORE_STAND_ALONE, CompilerOption.PREVENT_INDENT, CompilerOption.GENERATE_AST),
            Set.of(CompilerOption.COMPAT_MODE, CompilerOption.STRICT, CompilerOption.KNOWN_HELPERS_ONLY));

    @Test
    void compilesTemplateCorpusUnderEveryOptionFamily() throws Exception {
        var generated = new LinkedHashMap<String, String>();
        var failures = new ArrayList<String>();
        var success = javac(environment -> {
            var typed = "{{@model sample.Model}}\n";
            var parser = new HandlebarsParser();
            var counter = 0;
            for (var options : OPTION_SETS) {
                for (var runtime : List.of(List.<String>of(), List.of("runtimeOne", "dyn", "foo"))) {
                    var compiler = HandlebarsCompiler.forProcessing(environment, HELPERS, options, runtime);
                    for (var source : TEMPLATES) {
                        for (var prefix : List.of("", typed)) {
                            var name = "t" + counter++;
                            try {
                                var parsed = parser.parse(name, prefix + source, options);
                                var code = compiler.compile(parsed);
                                if (prefix.isEmpty() && runtime.isEmpty() && options.isEmpty()) {
                                    generated.put("dev.handlebarsjava.generated." + toName(name), code);
                                }
                                compiler.compileRegistry(List.of(parsed));
                            } catch (RuntimeException e) {
                                failures.add(e.getClass().getSimpleName());
                            }
                        }
                    }
                }
            }
        });
        assertThat(success).isTrue();
        assertThat(generated).hasSizeGreaterThan(100);
        assertThat(failures).isNotEmpty();
    }

    private static String toName(String name) {
        return HandlebarsCompiler.toClassName(name + ".hbs") + "Template";
    }

    private boolean javac(java.util.function.Consumer<ProcessingEnvironment> action) {
        var processor = new AbstractProcessor() {
            private boolean processed;

            @Override
            public Set<String> getSupportedAnnotationTypes() {
                return Set.of("*");
            }

            @Override
            public SourceVersion getSupportedSourceVersion() {
                return SourceVersion.latestSupported();
            }

            @Override
            public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
                if (!processed && !round.processingOver()) {
                    processed = true;
                    action.accept(processingEnv);
                }
                return false;
            }
        };
        var files = SOURCES.entrySet().stream()
                .map(entry -> JavaFileObjects.forSourceString(entry.getKey(), entry.getValue()))
                .toList();
        var compilation = Compiler.javac().withProcessors(processor).compile(files);
        assertThat(compilation.diagnostics().stream()
                        .filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.ERROR)
                        .toList())
                .as("javac diagnostics")
                .isEmpty();
        return compilation.status() == Compilation.Status.SUCCESS;
    }
}
