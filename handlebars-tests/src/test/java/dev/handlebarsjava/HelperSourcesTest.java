/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.test.HandlebarsTest;
import dev.handlebarsjava.test.HandlebarsTest.Engine;
import java.util.HashMap;
import java.util.Map;

public class HelperSourcesTest {
    private static String render(Object provider, String template, Object model) {
        var builder = RuntimeHandlebars.builder();
        if (provider instanceof Class<?> type) builder.withHelpers(type);
        else builder.withHelpers(provider);
        var handlebars = builder.build();
        return handlebars.render(handlebars.getInlineTemplate(template), model);
    }

    public static class Typed {
        @Helper.Method("typed")
        public static String typed(
                Object value, @Helper.Hash("pretty") Boolean pretty, @Helper.Hash("limit") int limit) {
            return value + ":" + pretty + ":" + limit;
        }
    }

    @org.junit.jupiter.api.Test
    void rejectsUnknownOptions() {
        assertThat(render(Typed.class, "{{typed this pretty=true limit=2}}", "x"))
                .isEqualTo("x:true:2");
        assertThatThrownBy(() -> render(Typed.class, "{{typed this prettier=true}}", "x"))
                .hasMessageContaining("Unknown option 'prettier'")
                .hasMessageContaining("pretty");
    }

    public static class Overloaded {
        public static String over(String value, @Helper.Hash("a") Boolean a) {
            return "s";
        }

        public static String over(Number value, @Helper.Hash("b") Boolean b) {
            return "n";
        }
    }

    @org.junit.jupiter.api.Test
    void checksOptionsOfOverloadedHelpers() {
        assertThat(render(Overloaded.class, "{{over \"x\" a=true}}{{over 1 b=true}}", "x"))
                .isEqualTo("sn");
        assertThatThrownBy(() -> render(Overloaded.class, "{{over \"x\" c=true}}", "x"))
                .hasMessageContaining("Unknown option 'c'");
    }

    public static class Numbers {
        public static String n(byte v) {
            return "byte";
        }

        public static String n(short v) {
            return "short";
        }

        public static String n(int v) {
            return "int";
        }

        public static String n(long v) {
            return "long";
        }

        public static String n(float v) {
            return "float";
        }

        public static String n(double v) {
            return "double";
        }

        public static String w(long v) {
            return "w-long";
        }

        public static String f(float v) {
            return "f-float";
        }

        public static String d(double v) {
            return "d-double";
        }

        public static String c(char v) {
            return "char";
        }

        public static String c(int v) {
            return "c-int";
        }

        public static String b(boolean v) {
            return "bool";
        }

        public static String s(String v) {
            return "string";
        }

        public static String s(int v) {
            return "s-int";
        }
    }

    @HandlebarsTest(Engine.RUNTIME)
    void primitiveOverloadsAreSelectedByWideningDistance() {
        assertThat(render(Numbers.class, "{{n v}}", Map.of("v", (byte) 1))).isEqualTo("byte");
        assertThat(render(Numbers.class, "{{n v}}", Map.of("v", (short) 1))).isEqualTo("short");
        assertThat(render(Numbers.class, "{{n v}}", Map.of("v", 1))).isEqualTo("int");
        assertThat(render(Numbers.class, "{{n v}}", Map.of("v", 1L))).isEqualTo("long");
        assertThat(render(Numbers.class, "{{n v}}", Map.of("v", 1f))).isEqualTo("float");
        assertThat(render(Numbers.class, "{{n v}}", Map.of("v", 1d))).isEqualTo("double");
        assertThat(render(Numbers.class, "{{n v}}", Map.of("v", 'x'))).isEqualTo("int");
        assertThat(render(Numbers.class, "{{w v}}", Map.of("v", (byte) 1))).isEqualTo("w-long");
        assertThat(render(Numbers.class, "{{w v}}", Map.of("v", (short) 1))).isEqualTo("w-long");
        assertThat(render(Numbers.class, "{{w v}}", Map.of("v", 'x'))).isEqualTo("w-long");
        assertThat(render(Numbers.class, "{{w v}}", Map.of("v", 1))).isEqualTo("w-long");
        assertThat(render(Numbers.class, "{{f v}}", Map.of("v", 1L))).isEqualTo("f-float");
        assertThat(render(Numbers.class, "{{d v}}", Map.of("v", 1f))).isEqualTo("d-double");
        assertThat(render(Numbers.class, "{{c v}}", Map.of("v", 'x'))).isEqualTo("char");
        assertThat(render(Numbers.class, "{{c v}}", Map.of("v", 3))).isEqualTo("c-int");
        assertThat(render(Numbers.class, "{{b v}}", Map.of("v", true))).isEqualTo("bool");
        assertThat(render(Numbers.class, "{{s v}}", Map.of("v", "x"))).isEqualTo("string");
        assertThat(render(Numbers.class, "{{s v}}", new HashMap<String, Object>()))
                .isEqualTo("string");
    }

    @HandlebarsTest(Engine.RUNTIME)
    void incompatibleArgumentsAreRejected() {
        assertThatThrownBy(() -> render(Numbers.class, "{{w v}}", Map.of("v", 1.5d)))
                .hasMessageContaining("w");
        assertThatThrownBy(() -> render(Numbers.class, "{{n v}}", Map.of("v", true)))
                .hasMessageContaining("No applicable overload");
        assertThatThrownBy(() -> render(Numbers.class, "{{n v}}", Map.of("v", "str")))
                .hasMessageContaining("No applicable overload");
        assertThatThrownBy(() -> render(Numbers.class, "{{n}}", Map.of()))
                .hasMessageContaining("No applicable overload");
        assertThatThrownBy(() -> render(Numbers.class, "{{w v}}", Map.of("v", 1f)))
                .hasMessageContaining("w");
        assertThatThrownBy(() -> render(Numbers.class, "{{f v}}", Map.of("v", 1d)))
                .hasMessageContaining("f");
        assertThatThrownBy(() -> render(Numbers.class, "{{w v}}", Map.of("v", "str")))
                .hasMessageContaining("w");
    }

    public static class Ambiguous {
        public static String a(int x, long y) {
            return "il";
        }

        public static String a(long x, int y) {
            return "li";
        }

        public static String r(CharSequence v) {
            return "cs";
        }

        public static String r(java.io.Serializable v) {
            return "ser";
        }

        public static String t(Object a, String b) {
            return "os";
        }

        public static String t(String a, Object b) {
            return "so";
        }

        public static String len(Object a) {
            return "one";
        }

        public static String len(Object a, Object b) {
            return "two";
        }

        public static String sp(Object a) {
            return "obj";
        }

        public static String sp(String a) {
            return "str";
        }

        public static String sp(CharSequence a) {
            return "cs";
        }
    }

    @HandlebarsTest(Engine.RUNTIME)
    void ambiguousAndSpecificOverloads() {
        assertThatThrownBy(() -> render(Ambiguous.class, "{{a x y}}", Map.of("x", 1, "y", 2)))
                .hasMessageContaining("Ambiguous overload");
        assertThatThrownBy(() -> render(Ambiguous.class, "{{r v}}", Map.of("v", "s")))
                .hasMessageContaining("Ambiguous overload");
        assertThatThrownBy(() -> render(Ambiguous.class, "{{t a b}}", Map.of("a", "s", "b", "s")))
                .hasMessageContaining("Ambiguous overload");
        assertThat(render(Ambiguous.class, "{{len a}}|{{len a b}}", Map.of("a", 1, "b", 2)))
                .isEqualTo("one|two");
        assertThat(render(Ambiguous.class, "{{sp a}}", Map.of("a", "s"))).isEqualTo("str");
        assertThat(render(Ambiguous.class, "{{sp a}}", Map.of("a", new StringBuilder("x"))))
                .isEqualTo("cs");
        assertThat(render(Ambiguous.class, "{{sp a}}", Map.of("a", 5))).isEqualTo("obj");
    }

    public static class Binding {
        public static String ctx(@Helper.Context Object ctx, String a) {
            return ctx + ":" + a;
        }

        public static String hash(String a, @Helper.Hash("k") String k, @Helper.Hash String other) {
            return a + k + other;
        }

        public static String pos(String a, String b) {
            return a + "," + b;
        }

        public static String join(String sep, String... parts) {
            return String.join(sep, parts);
        }

        public static String arr(Object[] all) {
            return "n" + all.length;
        }

        public static String prim(int a, int b) {
            return a + "/" + b;
        }

        public static void nothing() {}

        public static String boom(String a) {
            throw new IllegalStateException("boom " + a);
        }

        public static String plain(String a) {
            return "plain:" + a;
        }

        public static Object blk(Options options) {
            return options.fn();
        }

        public static Object inv(TemplateBlock fn, TemplateBlock inverse) {
            return inverse.apply(null);
        }
    }

    @HandlebarsTest(Engine.RUNTIME)
    void parameterRolesAndArguments() {
        var model = Map.of("a", "A", "b", "B", "z", "Z");
        assertThat(render(Binding.class, "{{ctx a}}", model)).contains(":A");
        assertThat(render(Binding.class, "{{hash a k='K' other='O'}}", model)).isEqualTo("AKO");
        assertThat(render(Binding.class, "{{hash a}}", model)).isEqualTo("Anullnull");
        assertThat(render(Binding.class, "{{pos a}}", model)).isEqualTo("A,null");
        assertThat(render(Binding.class, "{{pos a b}}", model)).isEqualTo("A,B");
        assertThat(render(Binding.class, "{{join '-' a b z}}", model)).isEqualTo("A-B-Z");
        assertThat(render(Binding.class, "{{join '-'}}", model)).isEqualTo("");
        assertThat(render(Binding.class, "{{arr a b z}}", model)).isEqualTo("n3");
        assertThat(render(Binding.class, "{{arr}}", model)).isEqualTo("n0");
        assertThat(render(Binding.class, "{{prim 1}}", model)).isEqualTo("1/0");
        assertThat(render(Binding.class, "{{prim 1 2}}", model)).isEqualTo("1/2");
        assertThat(render(Binding.class, "x{{nothing}}y", model)).isEqualTo("xy");
        assertThat(render(Binding.class, "{{plain a}}", model)).isEqualTo("plain:A");
        assertThat(render(Binding.class, "{{#plain a}}body{{/plain}}", model)).isNotNull();
        assertThat(render(Binding.class, "{{#blk}}body{{/blk}}", model)).isEqualTo("body");
        assertThat(render(Binding.class, "{{#inv}}body{{else}}other{{/inv}}", model))
                .isEqualTo("other");
        assertThatThrownBy(() -> render(Binding.class, "{{boom a}}", model)).hasMessageContaining("boom A");
    }

    public enum Constants implements Helper {
        FIRST,
        @Helper.Method("renamed")
        SECOND,
        @Helper.Method(" ")
        THIRD;

        @Override
        public Object apply(Options options) {
            return name();
        }
    }

    public enum NotAHelper {
        ONE
    }

    public static class NoMethods {}

    public static class Annotated {
        @Helper.Method("only")
        public static String one() {
            return "one";
        }

        public static String ignored() {
            return "ignored";
        }

        @Helper.Method
        public static String blankAlias() {
            return "blank";
        }
    }

    public static class Instance {
        private final String tag;

        public Instance() {
            this("default");
        }

        public Instance(String tag) {
            this.tag = tag;
        }

        public String tag() {
            return tag;
        }

        public String hashCode(String x) {
            return "hc" + x;
        }
    }

    abstract static class AbstractInstance {
        public abstract String value();
    }

    public static class NoDefault {
        public NoDefault(String x) {}

        public String value() {
            return "v";
        }
    }

    @Helper.Provider(prefix = "pre_")
    public static class Prefixed {
        public static String hello() {
            return "hello";
        }
    }

    static class PackagePrivate {
        public static String hidden() {
            return "hidden";
        }
    }

    @HandlebarsTest(Engine.RUNTIME)
    void registrationVariants() {
        assertThat(render(Constants.class, "{{first}}|{{renamed}}|{{third}}", Map.of()))
                .isEqualTo("FIRST|SECOND|THIRD");
        assertThat(render(Constants.FIRST, "{{first}}", Map.of())).isEqualTo("FIRST");
        assertThatThrownBy(() -> render(NotAHelper.class, "x", Map.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must implement Helper");
        assertThatThrownBy(() -> render(NoMethods.class, "x", Map.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("No public helper methods");
        assertThat(render(Annotated.class, "{{only}}{{blankAlias}}", Map.of())).isEqualTo("oneblank");
        assertThat(render(Annotated.class, "{{ignored}}", Map.of())).isEmpty();
        assertThat(render(new Instance("custom"), "{{tag}}", Map.of())).isEqualTo("custom");
        assertThat(render(Instance.class, "{{tag}}", Map.of())).isEqualTo("default");
        assertThat(render(Prefixed.class, "{{pre_hello}}", Map.of())).isEqualTo("hello");
        assertThat(render(Prefixed.class, "{{pre_hello}}", Map.of())).isEqualTo("hello");
        assertThatThrownBy(() -> render(AbstractInstance.class, "x", Map.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("public no-argument constructor");
        assertThatThrownBy(() -> render(NoDefault.class, "x", Map.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("public no-argument constructor");
        assertThat(render(PackagePrivate.class, "{{hidden}}", Map.of())).isEqualTo("hidden");
    }

    @HandlebarsTest(Engine.RUNTIME)
    void registrationWithExplicitPrefixAndObjects() {
        var handlebars = RuntimeHandlebars.builder()
                .withHelpers("a_", Prefixed.class)
                .withHelpers("b_", new Instance("obj"))
                .withHelpers("c_", Constants.THIRD)
                .withHelpers("d_", (Object) Annotated.class)
                .build();
        var template = handlebars.getInlineTemplate("{{a_hello}}|{{b_tag}}|{{c_third}}|{{d_only}}");
        assertThat(handlebars.render(template, Map.of())).isEqualTo("hello|obj|THIRD|one");
    }
}
