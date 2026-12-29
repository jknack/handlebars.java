/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.compiler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.testing.compile.JavaFileObjects;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.parser.HandlebarsParser;
import java.io.*;
import java.util.*;
import java.util.function.Consumer;
import javax.annotation.processing.*;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.TypeElement;
import org.junit.jupiter.api.Test;

class ProcessingCompilerTest {
    private static final Set<CompilerOption> OPTIONS = Set.of(CompilerOption.KNOWN_HELPERS_ONLY);

    @Test
    void generatesFragmentEnumsForRegistryAccessors() throws Exception {
        var generated = new LinkedHashMap<String, String>();
        var success = javac(
                Map.of(
                        "sample.Model", "package sample; public record Model() {}",
                        "sample.Consumer", """
                        package sample;
                        import dev.handlebarsjava.TemplateFragment;
                        import dev.handlebarsjava.generated.Templates;
                        class Consumer {
                          TemplateFragment kebab = Templates.User.ARCHIVE_ACTIONS;
                          String snake = Templates.User.OTHER_ACTIONS.fragmentName();
                          String camel = Templates.User.CAMEL_CASE.fragmentName();
                          String dot = Templates.User.PROFILE_CARD.fragmentName();
                          String digit = Templates.User._9LIVES.fragmentName();
                          String acronym = Templates.User.HTTP_SERVER.fragmentName();
                          String symbols = Templates.User.__.fragmentName();
                          String unicode = Templates.User.NA\u00cfVE.fragmentName();
                          TemplateFragment namedTemplate = Templates.Template.ITEM;
                          TemplateFragment namedContract = Templates.TemplateFragment.ITEM;
                          TemplateFragment namedString = Templates.String.ITEM;
                          TemplateFragment namedObject = Templates.Object.ITEM;
                          String inline = SampleTemplates.Model.ARCHIVE_ACTIONS.fragmentName();
                          dev.handlebarsjava.ExecutableTemplate<Model> model = SampleTemplates.model();
                        }
                        """),
                environment -> {
                    var compiler = HandlebarsCompiler.forProcessing(environment, List.of(), OPTIONS);
                    var parser = new HandlebarsParser();
                    var user = parser.parse(
                            "user",
                            "{{#fragment \"archive-actions\"}}a{{/fragment}}"
                                    + "{{#fragment \"other_actions\"}}b{{/fragment}}"
                                    + "{{#fragment \"camelCase\"}}c{{/fragment}}"
                                    + "{{#fragment \"profile.card\"}}d{{/fragment}}"
                                    + "{{#fragment \"9lives\"}}e{{/fragment}}"
                                    + "{{#fragment \"HTTPServer\"}}f{{/fragment}}"
                                    + "{{#fragment \"!!!\"}}g{{/fragment}}"
                                    + "{{#fragment \"na\u00efve\"}}h{{/fragment}}",
                            OPTIONS);
                    var inline = parser.parse(
                            "inline",
                            "{{@model sample.Model}}\n{{#fragment \"archiveActions\"}}x{{/fragment}}",
                            OPTIONS);
                    var plain = parser.parse("plain", "plain", OPTIONS);
                    var namedTemplate = parser.parse("template", "{{#fragment \"item\"}}i{{/fragment}}", OPTIONS);
                    var namedContract =
                            parser.parse("template-fragment", "{{#fragment \"item\"}}i{{/fragment}}", OPTIONS);
                    var namedString = parser.parse("string", "{{#fragment \"item\"}}i{{/fragment}}", OPTIONS);
                    var namedObject = parser.parse("object", "{{#fragment \"item\"}}i{{/fragment}}", OPTIONS);
                    generated.put("dev.handlebarsjava.generated.UserTemplate", compiler.compile(user));
                    generated.put("dev.handlebarsjava.generated.PlainTemplate", compiler.compile(plain));
                    generated.put("dev.handlebarsjava.generated.Template", compiler.compile(namedTemplate));
                    generated.put(
                            "dev.handlebarsjava.generated.TemplateFragmentTemplate", compiler.compile(namedContract));
                    generated.put("dev.handlebarsjava.generated.StringTemplate", compiler.compile(namedString));
                    generated.put("dev.handlebarsjava.generated.ObjectTemplate", compiler.compile(namedObject));
                    generated.put(
                            "dev.handlebarsjava.generated.Templates",
                            compiler.compileRegistry(
                                    List.of(user, plain, namedTemplate, namedContract, namedString, namedObject)));
                    generated.put("sample.ModelTemplate", compiler.compileInlineTemplate("sample.Model", inline));
                    generated.put(
                            "sample.SampleTemplates",
                            compiler.compileInlineRegistry("sample", List.of(inline), ignored -> "sample.Model"));
                },
                generated);
        assertThat(success).isTrue();
        assertThat(generated.get("dev.handlebarsjava.generated.Templates"))
                .contains(
                        "ARCHIVE_ACTIONS(\"archive-actions\")",
                        "OTHER_ACTIONS(\"other_actions\")",
                        "CAMEL_CASE(\"camelCase\")",
                        "PROFILE_CARD(\"profile.card\")",
                        "_9LIVES(\"9lives\")",
                        "HTTP_SERVER(\"HTTPServer\")",
                        "__(\"!!!\")",
                        "NA\u00cfVE(\"na\u00efve\")")
                .doesNotContain("enum Plain");
        assertThat(generated.get("sample.SampleTemplates")).contains("ARCHIVE_ACTIONS(\"archiveActions\")");
    }

    @Test
    void rejectsCollidingFragmentConstantsAndRegistryEnumNames() throws Exception {
        javac(
                Map.of("sample.Unused", "package sample; public class Unused {}"),
                environment -> {
                    var compiler = HandlebarsCompiler.forProcessing(environment, List.of(), OPTIONS);
                    var parser = new HandlebarsParser();
                    var collisions = parser.parse(
                            "user",
                            "{{#fragment \"archive-actions\"}}a{{/fragment}}"
                                    + "{{#fragment \"archiveActions\"}}b{{/fragment}}",
                            OPTIONS);
                    assertThatThrownBy(() -> compiler.compileRegistry(List.of(collisions)))
                            .isInstanceOf(IllegalArgumentException.class)
                            .hasMessageContaining("fragment constant name collision")
                            .hasMessageContaining("archive-actions")
                            .hasMessageContaining("archiveActions");
                    var single = parser.parse("user", "{{#fragment \"item\"}}a{{/fragment}}", OPTIONS);
                    assertThatThrownBy(() -> compiler.compileRegistry("User", List.of(single)))
                            .isInstanceOf(IllegalArgumentException.class)
                            .hasMessageContaining("fragment enum name collision");
                },
                new LinkedHashMap<>());
    }

    @Test
    void requiresAstParsingOnlyWhenGenerationIsEnabled() throws Exception {
        javac(
                Map.of("sample.Unused", "package sample; public class Unused {}"),
                environment -> {
                    var parser = new HandlebarsParser();
                    var template = parser.parse("invoice.hbs", "{{name}}", Set.of());
                    var enabled = HandlebarsCompiler.forProcessing(
                            environment, List.of(), Set.of(CompilerOption.GENERATE_AST));
                    assertThatThrownBy(() -> enabled.compileRegistry(List.of(template)))
                            .isInstanceOf(IllegalArgumentException.class)
                            .hasMessageContaining("parse with GENERATE_AST enabled");
                    var disabled = HandlebarsCompiler.forProcessing(environment, List.of(), Set.of());
                    assertThat(disabled.compileRegistry(List.of(template)))
                            .doesNotContain("Tree", "dev.handlebarsjava.ast");
                },
                new LinkedHashMap<>());
    }

    @Test
    void wrapsLongNestedHelperExpressions() throws Exception {
        var generated = new LinkedHashMap<String, String>();
        var success = javac(
                Map.of("sample.Model", "package sample; public record Model() {}"),
                environment -> {
                    var compiler = HandlebarsCompiler.forProcessing(environment, List.of(), Set.of());
                    var template =
                            new HandlebarsParser().parse("nested", "{{blog baz.bat (equal a b) baz.bar}}", Set.of());
                    generated.put("dev.handlebarsjava.generated.NestedTemplate", compiler.compile(template));
                },
                generated);

        assertThat(success).isTrue();
        assertThat(generated.get("dev.handlebarsjava.generated.NestedTemplate"))
                .contains(
                        "engine.invokeHelper(\"blog\", new Options(engine, \"blog\", depth0,\n",
                        ", engine.invokeHelper(\"equal\", new Options(engine, \"equal\", depth0,\n");
    }

    @Test
    void reusesFallbackVariableNamesAcrossSiblingBlocks() throws Exception {
        var generated = new LinkedHashMap<String, String>();
        var success = javac(
                Map.of("sample.Model", "package sample; public record Model() {}"),
                environment -> {
                    var compiler = HandlebarsCompiler.forProcessing(environment, List.of(), Set.of());
                    var template = new HandlebarsParser()
                            .parse(
                                    "sibling-blocks",
                                    "{{#hasThings}}yes{{/hasThings}}{{^hasThings}}no{{/hasThings}}",
                                    Set.of());
                    generated.put("dev.handlebarsjava.generated.SiblingBlocksTemplate", compiler.compile(template));
                },
                generated);

        assertThat(success).isTrue();
        assertThat(generated.get("dev.handlebarsjava.generated.SiblingBlocksTemplate"))
                .contains("Object hasThings =")
                .doesNotContain("hasThings1");
    }

    @Test
    void reusesBlockExpressionsWithoutAliasVariables() throws Exception {
        var generated = new LinkedHashMap<String, String>();
        var success = javac(
                Map.of("sample.Model", "package sample; public record Model(String helper) {}"),
                environment -> {
                    var parser = new HandlebarsParser();
                    var strict = Set.of(CompilerOption.KNOWN_HELPERS_ONLY, CompilerOption.STRICT);
                    var compiler = HandlebarsCompiler.forProcessing(environment, List.of(), strict);
                    generated.put(
                            "dev.handlebarsjava.generated.LookupTemplate",
                            compiler.compile(
                                    parser.parse("lookup", "{{#helper}}{{this}}{{/helper}}{{helper}}", strict)));
                    generated.put(
                            "dev.handlebarsjava.generated.TypedTemplate",
                            compiler.compile(parser.parse(
                                    "typed", "{{@model sample.Model}}\n{{#helper}}{{this}}{{/helper}}", strict)));
                    for (var option : List.of(Set.<CompilerOption>of(), Set.of(CompilerOption.STRICT))) {
                        var dynamicCompiler = HandlebarsCompiler.forProcessing(environment, List.of(), option);
                        var name = option.isEmpty() ? "Dynamic" : "Strict";
                        generated.put(
                                "dev.handlebarsjava.generated." + name + "Template",
                                dynamicCompiler.compile(parser.parse(
                                        name.toLowerCase(), "{{#this.helper}}{{this}}{{/this.helper}}", option)));
                    }
                },
                generated);
        assertThat(success).isTrue();
        assertThat(generated.get("dev.handlebarsjava.generated.LookupTemplate"))
                .contains(
                        "var helper = engine.lookupProperty(depth0, \"helper\", STRICT)",
                        "engine.blockHelperMissing(\"helper\", helper, depth0")
                .doesNotContain("helper1", "Object helper =");
        assertThat(generated.get("dev.handlebarsjava.generated.TypedTemplate"))
                .contains("var helper = depth0.helper()", "engine.blockHelperMissing(\"helper\", helper, depth0")
                .doesNotContain("helper1", "Object helper =");
        assertThat(generated.get("dev.handlebarsjava.generated.DynamicTemplate"))
                .contains(
                        "var thishelper = engine.lookupProperty(depth0, \"helper\", DEFAULT)",
                        "if (thishelper == null)")
                .doesNotContain("thishelperProp", "Object thishelper =");
        assertThat(generated.get("dev.handlebarsjava.generated.StrictTemplate"))
                .contains("var thishelper = engine.lookupProperty(depth0, \"helper\", STRICT)")
                .doesNotContain("thishelperProp", "Object thishelper =");
    }

    @Test
    void specializesStaticBlocksWithoutCallbacks() throws Exception {
        var generated = new LinkedHashMap<String, String>();
        var success = javac(
                Map.of("sample.Model", "package sample; public record Model(String value) {}"),
                environment -> {
                    var compiler = HandlebarsCompiler.forProcessing(environment, List.of(), OPTIONS);
                    var parser = new HandlebarsParser();
                    generated.put(
                            "dev.handlebarsjava.generated.StaticTemplate",
                            compiler.compile(parser.parse(
                                    "static",
                                    "{{#each this as |item|}}even{{! source}}{{else}}odd{{/each}}",
                                    OPTIONS)));
                    generated.put(
                            "dev.handlebarsjava.generated.MixedTemplate",
                            compiler.compile(
                                    parser.parse("mixed", "{{#with this}}{{value}}{{else}}odd{{/with}}", OPTIONS)));
                },
                generated);
        assertThat(success).isTrue();
        assertThat(generated.get("dev.handlebarsjava.generated.StaticTemplate"))
                .contains("Utils.eachIterator(")
                .doesNotContain("even{{! source}}", "TemplateBlock.staticText(", "TemplateBlock.create(", "this::")
                .contains("engine.write(TEXT_");
        assertThat(generated.get("dev.handlebarsjava.generated.MixedTemplate"))
                .contains("TemplateBlock.staticText(", "TemplateBlock.create(", "this::");
    }

    @Test
    void resolvesDynamicHelpersOnceAndHoistsConstants() throws Exception {
        var generated = new LinkedHashMap<String, String>();
        var success = javac(
                Map.of("sample.Unused", "package sample; public class Unused {}"),
                environment -> {
                    var compiler = HandlebarsCompiler.forProcessing(environment, List.of(), Set.of());
                    generated.put(
                            "dev.handlebarsjava.generated.DynamicTemplate",
                            compiler.compile(new HandlebarsParser()
                                    .parse(
                                            "dynamic",
                                            "{{name}}{{#block}}x{{/block}}"
                                                    + "{{#eq 123456789012345678901234567890 this}}a{{/eq}}"
                                                    + "{{#eq 123456789012345678901234567890 this}}b{{/eq}}",
                                            Set.of())));
                },
                generated);
        assertThat(success).isTrue();
        var source = generated.get("dev.handlebarsjava.generated.DynamicTemplate");
        assertThat(source)
                .contains(
                        "engine.getHelper(\"name\")",
                        "engine.getHelper(\"block\")",
                        "engine.getHelper(\"helperMissing\")")
                .doesNotContain("hasHelper(", "engine.invokeHelper(\"");
        assertThat(source.split("new BigInteger\\(", -1)).hasSize(2);
        assertThat(source).contains("private static final BigInteger BIG_INTEGER_0");
    }

    @Test
    void emitsOptionsFreeBuiltinBlocksOnlyWithoutHash() throws Exception {
        record Block(String helper, String type, String method, String constant) {}
        var blocks = List.of(
                new Block("each", "Each", "each", "EACH"),
                new Block("if", "If", "condition", "IF"),
                new Block("unless", "Unless", "condition", "UNLESS"),
                new Block("with", "With", "with", "WITH"));
        var generated = new LinkedHashMap<String, String>();
        var success = javac(
                Map.of("sample.Helpers", """
                        package sample;
                        import dev.handlebarsjava.*;
                        public class Helpers {
                          @Helper.Method("each")
                          public static Object customEach(Options options) { return null; }
                          @Helper.Method("if")
                          public static Object customIf(Options options) { return null; }
                          @Helper.Method("unless")
                          public static Object customUnless(Options options) { return null; }
                          @Helper.Method("with")
                          public static Object customWith(Options options) { return null; }
                        }
                        """),
                environment -> {
                    var parser = new HandlebarsParser();
                    var compiler = HandlebarsCompiler.forProcessing(environment, List.of(), OPTIONS);
                    var customCompiler =
                            HandlebarsCompiler.forProcessing(environment, List.of("sample.Helpers"), OPTIONS);
                    generated.put(
                            "dev.handlebarsjava.generated.EachBlockParamsTemplate",
                            compiler.compile(parser.parse(
                                    "each-block-params",
                                    "{{#each this as |item key|}}{{item}}:{{key}}:{{@index}}{{/each}}",
                                    OPTIONS)));
                    for (var block : blocks) {
                        var open = "{{#" + block.helper() + " this";
                        var close = "{{/" + block.helper() + "}}";
                        generated.put(
                                "dev.handlebarsjava.generated." + block.type() + "Template",
                                compiler.compile(parser.parse(
                                        block.helper(), open + "}}{{@index}}item{{else}}empty" + close, OPTIONS)));
                        generated.put(
                                "dev.handlebarsjava.generated.Hash" + block.type() + "Template",
                                compiler.compile(parser.parse(
                                        "hash-" + block.helper(),
                                        open + " ignored=true}}{{@index}}item" + close,
                                        OPTIONS)));
                        generated.put(
                                "dev.handlebarsjava.generated.Custom" + block.type() + "Template",
                                customCompiler.compile(parser.parse(
                                        "custom-" + block.helper(), open + "}}{{@index}}item" + close, OPTIONS)));
                    }
                },
                generated);
        assertThat(success).isTrue();
        for (var block : blocks) {
            var direct = "BuiltinHelper." + block.method() + "(";
            var apply = "BuiltinHelper." + block.constant() + ".apply(";
            var source = generated.get("dev.handlebarsjava.generated." + block.type() + "Template");
            if (block.helper().equals("each")) {
                assertThat(source)
                        .contains("Utils.eachIterator(", "engine.pushEachFrame(")
                        .doesNotContain("BuiltinHelper.each(", "new Options(", apply);
            } else {
                assertThat(source).contains(direct).doesNotContain("new Options(", apply);
            }
            if (block.method().equals("condition")) {
                // if/unless branch inline and call generated methods without TemplateBlock wrappers.
                assertThat(source).doesNotContain("TemplateBlock.create(", "TemplateBlock.staticText(", "this::");
            }
            assertThat(generated.get("dev.handlebarsjava.generated.Hash" + block.type() + "Template"))
                    .contains(apply, "new Options(", "\"ignored\"")
                    .doesNotContain(direct);
            assertThat(generated.get("dev.handlebarsjava.generated.Custom" + block.type() + "Template"))
                    .contains("Helpers.custom" + block.type() + "(", "new Options(")
                    .doesNotContain(direct);
        }
        assertThat(generated.get("dev.handlebarsjava.generated.EachTemplate"))
                .contains("while (each.next())", "engine.pushEachFrame(each)", "engine.popFrame()")
                .doesNotContain("formatRaw(null)", "while (true)")
                .doesNotContain("BuiltinHelper.each(", "TemplateBlock.create(", "this::");
        assertThat(generated.get("dev.handlebarsjava.generated.EachBlockParamsTemplate"))
                .contains("engine.pushEachFrame(each, \"item\", \"key\")");
    }

    @Test
    void compilesSameRoundModelsInheritedGenericsAndExplicitHelpers() throws Exception {
        var generated = new LinkedHashMap<String, String>();
        var sources = Map.of(
                "sample.Base",
                        "package sample; public class Base<T> { public java.util.List<T> getValues() { return null; } }",
                "sample.Model", "package sample; public class Model extends Base<Person> {}",
                "sample.Person", """
                        package sample;
                        public record Person(String name) {
                          public String greet(String suffix) { return name + suffix; }
                        }
                        """,
                "sample.Helpers", """
                        package sample;
                        import dev.handlebarsjava.Helper;
                        public class Helpers {
                          @Helper.Method("sum")
                          public static int sum(int... values) { return java.util.Arrays.stream(values).sum(); }
                          @Helper.Method("sayHi")
                          public static String sayHi(String name) { return "Hi " + name; }
                          @Helper.Method("hashOnly")
                          public static String hashOnly(@Helper.Hash("arg0") String arg0) { return arg0; }
                          @Helper.Method("decorate") public static String prefix(
                              @Helper.Context Model model, String value, @Helper.Hash("prefix") String prefix) {
                            return prefix + value;
                          }
                        }
                        """,
                "sample.EnumHelpers", """
                        package sample;
                        import dev.handlebarsjava.*;
                        public enum EnumHelpers implements Helper {
                          @Helper.Method("loud") UPPER;
                          public Object apply(Options options) { return "LOUD"; }
                        }
                        """);
        var success = javac(
                sources,
                environment -> {
                    var compiler = HandlebarsCompiler.forProcessing(
                            environment, List.of("sample.Helpers", "sample.EnumHelpers"), OPTIONS);
                    var template = new HandlebarsParser()
                            .parse(
                                    "people",
                                    "{{@model sample.Model}}\n{{#each values}}{{name}} {{this.greet name}} {{sayHi name}}{{/each}} {{sum 1 2}} {{loud}} {{decorate \"x\" prefix=\"!\"}} {{hashOnly arg0=\"ok\"}}",
                                    OPTIONS);
                    generated.put("dev.handlebarsjava.generated.PeopleTemplate", compiler.compile(template));
                    generated.put(
                            "dev.handlebarsjava.generated.Templates", compiler.compileRegistry(List.of(template)));
                    generated.put("example.Views", compiler.compileRegistry("example.Views", List.of(template)));
                },
                generated);
        assertThat(success).isTrue();
        assertThat(generated.get("dev.handlebarsjava.generated.PeopleTemplate"))
                .contains(
                        "depth0.getValues()",
                        "(Person) context",
                        ".name()",
                        ".greet(",
                        "Helpers.sayHi(name)",
                        "Helpers.sum(new int[]{",
                        "EnumHelpers.UPPER.apply(",
                        "Helpers.prefix(depth0,")
                .doesNotContain("lookupProperty", "lookupCompat", ".greet((String) (name))", "sayHi((String) (name))");
        assertThat(generated.get("dev.handlebarsjava.generated.Templates")).contains("ExecutableTemplate<Model>");
        assertThat(generated.get("example.Views")).contains("package example;", "case \"people\"");
    }

    @Test
    void handlesParameterizedRootAndDependencyTypes() throws Exception {
        var generated = new LinkedHashMap<String, String>();
        var success = javac(
                Map.of("sample.Person", "package sample; public record Person(String name) {}"),
                environment -> {
                    var compiler = HandlebarsCompiler.forProcessing(environment, List.of(), OPTIONS);
                    var template = new HandlebarsParser()
                            .parse(
                                    "list",
                                    "{{@model java.util.List<sample.Person>}}\n"
                                            + "{{#each this}}{{name}}{{else}}{{this}}{{/each}}",
                                    OPTIONS);
                    generated.put("dev.handlebarsjava.generated.ListTemplate", compiler.compile(template));
                    generated.put(
                            "dev.handlebarsjava.generated.Templates", compiler.compileRegistry(List.of(template)));
                },
                generated);
        assertThat(success).isTrue();
        assertThat(generated.get("dev.handlebarsjava.generated.ListTemplate"))
                .contains("ExecutableTemplate<List<Person>>", "(Person) context", ".name()", "(List<Person>) depth0");
        assertThat(generated.get("dev.handlebarsjava.generated.Templates"))
                .contains("ExecutableTemplate<List<Person>>");
    }

    @Test
    void readsSourceAndTypeUseNullability() throws Exception {
        var generated = new LinkedHashMap<String, String>();
        var success = javac(
                Map.of(
                        "sample.Model", """
                        package sample;
                        import java.lang.annotation.*;
                        public record Model(@NotNull Person person, Person optional) {
                          @Retention(RetentionPolicy.SOURCE)
                          @Target({ElementType.TYPE_USE, ElementType.RECORD_COMPONENT, ElementType.METHOD})
                          private @interface NotNull {}
                        }
                        """,
                        "sample.Person", "package sample; public record Person(String name) {}"),
                environment -> {
                    var compiler = HandlebarsCompiler.forProcessing(environment, List.of(), OPTIONS);
                    var template = new HandlebarsParser()
                            .parse(
                                    "nullable",
                                    "{{@model sample.Model}}\n{{person.name}} {{optional.name}} {{#with person}}{{name}}{{/with}}",
                                    OPTIONS);
                    generated.put("dev.handlebarsjava.generated.NullableTemplate", compiler.compile(template));
                },
                generated);
        assertThat(success).isTrue();
        assertThat(generated.get("dev.handlebarsjava.generated.NullableTemplate"))
                .contains("person.name()", "optional != null ? optional.name() : null")
                .doesNotContain("person != null", "NotNull");
    }

    @Test
    void diagnosesUnresolvedInvalidAndUnlistedHelpers() throws Exception {
        javac(
                Map.of("sample.Model", "package sample; public record Model(String name) {}"),
                environment -> {
                    var compiler = HandlebarsCompiler.forProcessing(environment, List.of(), OPTIONS);
                    var parser = new HandlebarsParser();
                    assertThatThrownBy(() ->
                                    compiler.compile(parser.parse("missing", "{{@model sample.Missing}}\n", OPTIONS)))
                            .isInstanceOf(UnresolvedTypeException.class)
                            .hasMessageContaining("sample.Missing");
                    assertThatThrownBy(() -> HandlebarsCompiler.forProcessing(
                                            environment, List.of("sample.MissingHelpers"), OPTIONS)
                                    .compile(parser.parse("missing-helper", "", OPTIONS)))
                            .isInstanceOf(UnresolvedTypeException.class)
                            .hasMessageContaining("sample.MissingHelpers");
                    assertThatThrownBy(() -> compiler.compile(parser.parse(
                                    "invalid", "{{@model java.lang.String<java.lang.Integer>}}\n", OPTIONS)))
                            .hasMessageContaining("Invalid model")
                            .hasMessageContaining("invalid");
                    assertThatThrownBy(() -> compiler.compile(parser.parse("unknown", "{{sum 1 2}}", OPTIONS)))
                            .hasMessageContaining("unknown helper")
                            .hasMessageContaining("sum")
                            .hasMessageContaining("unknown");
                },
                new LinkedHashMap<>());
    }

    @Test
    void diagnosesUnknownHelperOptionsAndInvalidLiteralValues() throws Exception {
        javac(
                Map.of("sample.Helpers", """
                        package sample;
                        import dev.handlebarsjava.Helper;
                        public class Helpers {
                          @Helper.Method("over")
                          public static String over(String v, @Helper.Hash("a") Boolean a) { return ""; }
                          @Helper.Method("over")
                          public static String over(Number v, @Helper.Hash("b") Boolean b) { return ""; }
                          @Helper.Method("json")
                          public static String json(Object value, @Helper.Hash("pretty") Boolean pretty,
                              @Helper.Hash("limit") int limit, @Helper.Hash("view") String view) { return ""; }
                        }
                        """),
                environment -> {
                    var compiler = HandlebarsCompiler.forProcessing(environment, List.of("sample.Helpers"), OPTIONS);
                    var parser = new HandlebarsParser();
                    assertThat(compiler.compile(
                                    parser.parse("ok", "{{json this pretty=true limit=2 view=\"v\"}}", OPTIONS)))
                            .isNotNull();
                    assertThatThrownBy(() -> compiler.compile(parser.parse("over", "{{over 1 c=true}}", OPTIONS)))
                            .hasMessageContaining("Unknown option 'c'");
                    assertThatThrownBy(() ->
                                    compiler.compile(parser.parse("unknown", "{{json this prettier=true}}", OPTIONS)))
                            .hasMessageContaining("Unknown option 'prettier'")
                            .hasMessageContaining("pretty");
                    assertThatThrownBy(() ->
                                    compiler.compile(parser.parse("bool", "{{json this pretty=\"yes\"}}", OPTIONS)))
                            .hasMessageContaining("Invalid value")
                            .hasMessageContaining("expected boolean");
                    assertThatThrownBy(() -> compiler.compile(parser.parse("int", "{{json this limit=true}}", OPTIONS)))
                            .hasMessageContaining("expected integer");
                },
                new LinkedHashMap<>());
    }

    @Test
    void validatesInstanceHelperProvidersAndModelBounds() throws Exception {
        javac(
                Map.of(
                        "sample.Helpers",
                        "package sample; public class Helpers { private Helpers() {} public String hello() { return \"hi\"; } }",
                        "sample.Model",
                        "package sample; public class Model<T extends Number> {}",
                        "sample.Hidden",
                        "package sample; class Hidden {}"),
                environment -> {
                    var parser = new HandlebarsParser();
                    var helpers = HandlebarsCompiler.forProcessing(environment, List.of("sample.Helpers"), OPTIONS);
                    assertThat(helpers.compile(parser.parse("helpers", "{{hello}}", OPTIONS)))
                            .contains("engine.getHelper(Helpers.class)");
                    assertThat(helpers.compileRegistry(List.of(parser.parse("helpers", "{{hello}}", OPTIONS))))
                            .contains("helperProviders()", "Helpers.class");
                    var compiler = HandlebarsCompiler.forProcessing(environment, List.of(), OPTIONS);
                    assertThatThrownBy(() -> compiler.compile(
                                    parser.parse("bounds", "{{@model sample.Model<java.lang.String>}}\n", OPTIONS)))
                            .hasMessageContaining("bounds")
                            .hasMessageContaining("does not satisfy bound");
                    assertThatThrownBy(() ->
                                    compiler.compile(parser.parse("hidden", "{{@model sample.Hidden}}\n", OPTIONS)))
                            .hasMessageContaining("sample.Hidden")
                            .hasMessageContaining("must be public");
                },
                new LinkedHashMap<>());
    }

    private boolean javac(
            Map<String, String> sources, Consumer<ProcessingEnvironment> action, Map<String, String> generated)
            throws Exception {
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
                    generated.forEach((name, content) -> {
                        try (var writer =
                                processingEnv.getFiler().createSourceFile(name).openWriter()) {
                            writer.write(content);
                        } catch (IOException e) {
                            throw new UncheckedIOException(e);
                        }
                    });
                }
                return false;
            }
        };
        var files = sources.entrySet().stream()
                .map(entry -> JavaFileObjects.forSourceString(entry.getKey(), entry.getValue()))
                .toList();
        var compilation = com.google.testing.compile.Compiler.javac()
                .withProcessors(processor)
                .compile(files);
        assertThat(compilation.diagnostics().stream()
                        .filter(diagnostic -> diagnostic.getKind() == javax.tools.Diagnostic.Kind.ERROR)
                        .toList())
                .as("javac diagnostics")
                .isEmpty();
        return compilation.status() == com.google.testing.compile.Compilation.Status.SUCCESS;
    }
}
