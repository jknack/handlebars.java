/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.internal.compiler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.testing.compile.Compiler;
import com.google.testing.compile.JavaFileObjects;
import dev.handlebarsjava.compiler.UnresolvedTypeException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.TypeElement;
import javax.tools.JavaFileObject;
import org.junit.jupiter.api.Test;

class ProcessingTypesTest {
    private static final Map<String, String> SOURCES = Map.ofEntries(
            Map.entry("nm.package-info", "@org.jspecify.annotations.NullMarked package nm;"),
            Map.entry("nm.Marked", "package nm; public class Marked { public String text() { return \"\"; } }"),
            Map.entry("sample.Hidden", "package sample; class Hidden {}"),
            Map.entry("sample.Outer", """
                package sample;
                public class Outer {
                    public static class Inner { public String name; }
                    static class Secret { public String name; }
                    public static Secret secret() { return null; }
                }
                """),
            Map.entry("sample.Plain", "package sample; public class Plain { void hidden() {} }"),
            Map.entry("sample.Generic", """
                package sample;
                import java.util.*;
                public class Generic<T extends Number, U> {
                    public T bound() { return null; }
                    public U free() { return null; }
                    public List<? extends T> upper() { return null; }
                    public List<? super T> lower() { return null; }
                    public List<?> any() { return null; }
                    public T field;
                }
                """),
            Map.entry("sample.Props", """
                package sample;
                import java.util.*;
                import org.jspecify.annotations.*;
                public class Props {
                    public @Nullable String nullableMethod() { return null; }
                    public @NonNull String nonNullMethod() { return ""; }
                    public @Nullable String typeUse() { return null; }
                    public String getPrefixed() { return ""; }
                    public boolean isActive() { return true; }
                    public void voided() {}
                    public String withArgument(String x) { return x; }
                    String packagePrivate() { return ""; }
                    public String publicField;
                    String hiddenField;
                    public @Nullable String nullableField;
                    @Nullable public String annotatedField;
                    public int primitive;
                    @Nullable String backing;
                    public String backing() { return backing; }
                }
                """),
            Map.entry("sample.Rec", """
                package sample;
                import org.jspecify.annotations.*;
                public record Rec(@Nullable String nick, @NonNull String name, String plain) {}
                """),
            Map.entry("sample.Marked", """
                package sample;
                import org.jspecify.annotations.*;
                @NullMarked public class Marked { public String text() { return ""; } }
                """),
            Map.entry("sample.Iter", """
                package sample;
                import java.util.*;
                public class Iter {
                    public static class Strings extends ArrayList<String> {}
                    public static class Raw implements Iterable { public Iterator iterator() { return null; } }
                    public static class Values extends HashMap<String, Integer> {}
                    public static class RawMap extends HashMap {}
                }
                """),
            Map.entry("sample.Helpers", """
                package sample;
                import dev.handlebarsjava.*;
                public class Helpers {
                    public static String plain(String a, int b) { return a; }
                    public static void blocks(TemplateBlock a, TemplateBlock b, TemplateBlock c) {}
                    public static String ctx(@Helper.Context Object c, @Helper.Hash String x, @Helper.Hash("y") String y) {
                        return x;
                    }
                    public static String opts(Options options) { return ""; }
                    @Override public boolean equals(Object o) { return false; }
                    public boolean equals(Helpers o) { return false; }
                    public int hashCode() { return 1; }
                }
                """),
            Map.entry("sample.Annotated", """
                package sample;
                import dev.handlebarsjava.*;
                @Helper.Provider(prefix = "a.")
                public class Annotated {
                    @Helper.Method("one") public static String first() { return ""; }
                    @Helper.Method("") public static String second() { return ""; }
                    public static String third() { return ""; }
                }
                """),
            Map.entry("sample.Colors", """
                package sample;
                import dev.handlebarsjava.*;
                @Helper.Provider(prefix = "c.")
                public enum Colors implements Helper {
                    RED, @Helper.Method("  ") BLUE, @Helper.Method("green") GREEN;
                    public Object apply(Options options) { return null; }
                }
                """),
            Map.entry("sample.NotHelper", "package sample; public enum NotHelper { A }"),
            Map.entry("sample.Empty", "package sample; public class Empty { }"),
            Map.entry(
                    "sample.Param",
                    "package sample; public class Param<T> { public static String x() { return \"\"; } }"));

    @Test
    void resolvesTypeSignatures() {
        javac(types -> {
            assertThat(types.resolve("sample.Plain").typeName().toString()).isEqualTo("sample.Plain");
            assertThat(types.resolve(" java.util.Map < java.lang.String , ? extends java.lang.Number > ")
                            .typeName()
                            .toString())
                    .isEqualTo("java.util.Map<java.lang.String, ? extends java.lang.Number>");
            assertThat(types.resolve("java.util.List<? super java.lang.Integer>")
                            .typeName()
                            .toString())
                    .contains("? super java.lang.Integer");
            assertThat(types.resolve("java.util.List<?>").typeName().toString()).contains("?");
            assertThat(types.resolve("int[]").isArray()).isTrue();
            assertThat(types.resolve("int[][]").componentType().isArray()).isTrue();
            assertThat(types.resolve("java.lang.String[]")
                            .componentType()
                            .typeName()
                            .toString())
                    .isEqualTo("java.lang.String");
            assertThat(types.resolve("sample.Outer.Inner").typeName().toString())
                    .isEqualTo("sample.Outer.Inner");
            assertThat(types.resolve("sample.Outer$Inner").typeName().toString())
                    .isEqualTo("sample.Outer.Inner");
            assertThat(types.resolve("java.util.Map<java.lang.String, java.util.List<java.lang.String>>"))
                    .isNotNull();
            for (var bad : List.of(
                    "",
                    " ",
                    "sample.Plain<",
                    "java.util.List<java.lang.String",
                    "java.util.List<java.lang.String,>",
                    "java.util.List<>",
                    "int[",
                    "int[x]",
                    "java.lang.String[",
                    "java.lang.String extra",
                    "? extends",
                    "?",
                    ".",
                    "1abc",
                    "int",
                    "boolean",
                    "double",
                    "<")) {
                assertThatThrownBy(() -> types.resolve(bad)).as(bad).isInstanceOf(IllegalArgumentException.class);
            }
            assertThatThrownBy(() -> types.resolve(null)).isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> types.resolve("sample.Nope")).isInstanceOf(UnresolvedTypeException.class);
            assertThatThrownBy(() -> types.resolve("sample.Hidden"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("must be public");
            assertThatThrownBy(() -> types.resolve("sample.Outer.Secret")).isInstanceOf(IllegalArgumentException.class);
            for (var primitive :
                    List.of("boolean[]", "byte[]", "short[]", "int[]", "long[]", "char[]", "float[]", "double[]")) {
                assertThat(types.resolve(primitive).isArray()).isTrue();
            }
        });
    }

    @Test
    void readsAccessorsAndNullability() {
        javac(types -> {
            var props = types.resolve("sample.Props");
            assertThat(props.accessor("nullableMethod").nullable()).isTrue();
            assertThat(props.accessor("nonNullMethod").nullable()).isFalse();
            assertThat(props.accessor("typeUse").nullable()).isTrue();
            assertThat(props.accessor("prefixed").name()).isEqualTo("getPrefixed");
            assertThat(props.accessor("prefixed").method()).isTrue();
            assertThat(props.accessor("active").name()).isEqualTo("isActive");
            assertThat(props.accessor("primitive").nullable()).isFalse();
            assertThat(props.accessor("publicField").method()).isFalse();
            assertThat(props.accessor("publicField").nullable()).isNull();
            assertThat(props.accessor("nullableField").nullable()).isTrue();
            assertThat(props.accessor("annotatedField").nullable()).isTrue();
            assertThat(props.accessor("backing").nullable()).isTrue();
            assertThat(props.accessor("voided")).isNull();
            assertThat(props.accessor("withArgument")).isNull();
            assertThat(props.accessor("packagePrivate")).isNull();
            assertThat(props.accessor("hiddenField")).isNull();
            assertThat(props.accessor("missing")).isNull();
            assertThat(props.accessor("")).isNull();
            assertThat(props.accessor(null)).isNull();
            assertThat(types.resolve("java.lang.Object").accessor("x")).isNull();
            assertThat(types.resolve("int[]").accessor("length")).isNull();

            var record = types.resolve("sample.Rec");
            assertThat(record.accessor("nick").nullable()).isTrue();
            assertThat(record.accessor("name").nullable()).isFalse();
            assertThat(record.accessor("plain").nullable()).isNull();
            assertThat(types.resolve("sample.Marked").accessor("text").nullable())
                    .isFalse();
            assertThat(types.resolve("nm.Marked").accessor("text").nullable()).isFalse();

            var generic = types.resolve("sample.Generic");
            assertThat(generic.accessor("bound").type().typeName().toString()).isEqualTo("java.lang.Number");
            assertThat(generic.accessor("free").type().typeName().toString()).isEqualTo("java.lang.Object");
            assertThat(generic.accessor("field").type().typeName().toString()).isEqualTo("java.lang.Number");
            assertThat(generic.accessor("upper")
                            .type()
                            .iterableType()
                            .typeName()
                            .toString())
                    .isEqualTo("java.lang.Object");
            assertThat(generic.accessor("lower")
                            .type()
                            .iterableType()
                            .typeName()
                            .toString())
                    .isEqualTo("java.lang.Object");
            assertThat(generic.accessor("any").type().iterableType().typeName().toString())
                    .isEqualTo("java.lang.Object");
            var parameterized = types.resolve("sample.Generic<java.lang.Integer, java.lang.String>");
            assertThat(parameterized.accessor("bound").type().typeName().toString())
                    .isEqualTo("java.lang.Integer");
            assertThat(parameterized.accessor("free").type().typeName().toString())
                    .isEqualTo("java.lang.String");
        });
    }

    @Test
    void describesTypeRelationships() {
        javac(types -> {
            var string = types.resolve("java.lang.String");
            assertThat(string.isPrimitive()).isFalse();
            assertThat(types.resolve("int[]").componentType().isPrimitive()).isTrue();
            assertThat(string.isAssignableTo("java.lang.CharSequence")).isTrue();
            assertThat(string.isAssignableTo("java.lang.Number")).isFalse();
            assertThat(string.isAssignableTo("sample.Nope")).isFalse();
            assertThat(string.isAssignableTo(types.resolve("java.lang.Object"))).isTrue();
            assertThat(string.isAssignableTo(types.resolve("java.lang.Number"))).isFalse();
            assertThat(string.isAssignableTo(foreignType())).isFalse();
            assertThat(string.is("java.lang.String")).isTrue();
            assertThat(string.iterableType().typeName().toString()).isEqualTo("java.lang.Object");
            assertThat(types.resolve("java.lang.String[]")
                            .iterableType()
                            .typeName()
                            .toString())
                    .isEqualTo("java.lang.String");
            assertThat(types.resolve("java.util.List<java.lang.Integer>")
                            .iterableType()
                            .typeName()
                            .toString())
                    .isEqualTo("java.lang.Integer");
            assertThat(types.resolve("java.util.Map<java.lang.String, java.lang.Long>")
                            .iterableType()
                            .typeName()
                            .toString())
                    .isEqualTo("java.lang.Long");
            assertThat(types.resolve("sample.Iter.Strings")
                            .iterableType()
                            .typeName()
                            .toString())
                    .isEqualTo("java.lang.String");
            assertThat(types.resolve("sample.Iter.Values")
                            .iterableType()
                            .typeName()
                            .toString())
                    .isEqualTo("java.lang.Integer");
            assertThat(types.resolve("sample.Iter.Raw")
                            .iterableType()
                            .typeName()
                            .toString())
                    .isEqualTo("java.lang.Object");
            assertThat(types.resolve("sample.Iter.RawMap")
                            .iterableType()
                            .typeName()
                            .toString())
                    .isEqualTo("java.lang.Object");
            assertThat(types.resolve("java.util.Iterator<java.lang.String>")
                            .iterableType()
                            .typeName()
                            .toString())
                    .isEqualTo("java.lang.Object");
            assertThat(types.resolve("int[]").helpers()).isEmpty();
            assertThat(types.resolve("java.lang.Object").helpers()).isEmpty();
        });
    }

    @Test
    void discoversHelpers() {
        javac(types -> {
            var all = types.helpers(List.of("sample.Helpers", "sample.Annotated", "sample.Colors"));
            assertThat(all)
                    .extracting(CompilerHelper::helperName)
                    .contains("if", "plain", "blocks", "ctx", "opts", "a.one", "a.second", "c.red", "c.blue", "c.green")
                    .doesNotContain("a.third", "hashCode");
            var plain = byName(all, "plain");
            assertThat(plain.isStatic()).isTrue();
            assertThat(plain.isBlockHelper()).isFalse();
            assertThat(plain.parameters())
                    .extracting(CompilerHelper.Parameter::positionalIndex)
                    .containsExactly(0, 1);
            assertThat(plain.parameters().getFirst().isPositional()).isTrue();
            var blocks = byName(all, "blocks");
            assertThat(blocks.isBlockHelper()).isTrue();
            assertThat(blocks.parameters())
                    .extracting(CompilerHelper.Parameter::role)
                    .containsExactly(CompilerHelper.Role.FN, CompilerHelper.Role.INVERSE, CompilerHelper.Role.ARGUMENT);
            var ctx = byName(all, "ctx");
            assertThat(ctx.parameters())
                    .extracting(CompilerHelper.Parameter::role)
                    .containsExactly(
                            CompilerHelper.Role.CONTEXT, CompilerHelper.Role.ARGUMENT, CompilerHelper.Role.ARGUMENT);
            assertThat(ctx.parameters())
                    .extracting(CompilerHelper.Parameter::name)
                    .containsExactly(null, "x", "y");
            assertThat(ctx.parameters().get(1).isPositional()).isFalse();
            assertThat(byName(all, "c.red").enumConstant()).isEqualTo("RED");
            assertThat(types.helpers(List.of("sample.Helpers.plain")))
                    .filteredOn(h -> h.sourceType().is("sample.Helpers"))
                    .extracting(CompilerHelper::helperName)
                    .containsExactly("plain");
            assertThat(types.helpers(List.of("sample.Colors.GREEN")))
                    .extracting(CompilerHelper::helperName)
                    .contains("c.green")
                    .doesNotContain("c.red");
            assertThat(types.helpers(List.of("sample.Annotated.third")))
                    .extracting(CompilerHelper::helperName)
                    .contains("a.third");
            assertThat(types.helpers(List.of("sample.Helpers", "sample.Helpers")))
                    .extracting(CompilerHelper::helperName)
                    .contains("plain");
            assertThatThrownBy(() -> types.helpers(List.of("sample.NotHelper")))
                    .hasMessageContaining("No public helper methods");
            assertThatThrownBy(() -> types.helpers(List.of("sample.Empty")))
                    .hasMessageContaining("No public helper methods");
            assertThatThrownBy(() -> types.helpers(List.of("sample.Helpers.nope")))
                    .hasMessageContaining("No public helper methods");
            assertThatThrownBy(() -> types.helpers(List.of("sample.Param<java.lang.String>")))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> types.helpers(List.of("sample.Nope"))).isInstanceOf(UnresolvedTypeException.class);
            assertThatThrownBy(() -> types.helpers(List.of("sample.Nope.method")))
                    .isInstanceOf(UnresolvedTypeException.class);
            assertThatThrownBy(() -> types.helpers(List.of(".x"))).isInstanceOf(IllegalArgumentException.class);
        });
    }

    private static CompilerType foreignType() {
        return new CompilerType() {
            public com.palantir.javapoet.TypeName typeName() {
                return null;
            }

            public boolean isPrimitive() {
                return false;
            }

            public boolean isArray() {
                return false;
            }

            public CompilerType componentType() {
                return null;
            }

            public boolean isAssignableTo(String qualifiedName) {
                return false;
            }

            public boolean isAssignableTo(CompilerType target) {
                return false;
            }

            public CompilerType iterableType() {
                return null;
            }

            public Accessor accessor(String property) {
                return null;
            }

            public List<CompilerHelper> helpers() {
                return List.of();
            }
        };
    }

    private static CompilerHelper byName(List<CompilerHelper> helpers, String name) {
        return helpers.stream()
                .filter(helper -> helper.helperName().equals(name))
                .findFirst()
                .orElseThrow();
    }

    private void javac(Consumer<ProcessingTypes> action) {
        var failure = new Throwable[1];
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
                    try {
                        action.accept(new ProcessingTypes(processingEnv));
                    } catch (Throwable e) {
                        failure[0] = e;
                    }
                }
                return false;
            }
        };
        List<JavaFileObject> files = SOURCES.entrySet().stream()
                .map(entry -> JavaFileObjects.forSourceString(entry.getKey(), entry.getValue()))
                .toList();
        var compilation = Compiler.javac().withProcessors(processor).compile(files);
        assertThat(compilation.diagnostics().stream()
                        .filter(d -> d.getKind() == javax.tools.Diagnostic.Kind.ERROR)
                        .toList())
                .isEmpty();
        if (failure[0] != null) {
            if (failure[0] instanceof Error error) throw error;
            throw new AssertionError(failure[0]);
        }
    }
}
