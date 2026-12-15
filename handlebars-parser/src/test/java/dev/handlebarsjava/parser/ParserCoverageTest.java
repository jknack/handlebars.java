/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.parser;

import static org.assertj.core.api.Assertions.*;

import dev.handlebarsjava.parser.TemplatePolicy.Feature;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ParserCoverageTest {
    private static TemplatePolicy.Builder policy(Feature... features) {
        return TemplatePolicy.builder().allow(features);
    }

    private static ParsedTemplate parse(TemplatePolicy policy, String source) {
        return new HandlebarsParser().parse("t.hbs", source, Set.of(), policy, "{{", "}}");
    }

    @Test
    void policyRejectsDelimiterChangesUnlessAllowed() {
        assertThatThrownBy(() -> parse(policy().build(), "{{=<% %>=}}"))
                .as("{{=<% %>=}}")
                .hasMessageContaining("Delimiter changes");
        assertThatCode(() -> parse(policy(Feature.DELIMITER_CHANGES).build(), "{{=<% %>=}}"))
                .as("{{=<% %>=}}")
                .doesNotThrowAnyException();
    }

    @Test
    void policyCollectsInlinePartialsFromNestedConstructs() {
        var policy = policy(Feature.INLINE_PARTIALS, Feature.PARTIALS, Feature.SUBEXPRESSIONS, Feature.FRAGMENTS)
                .allowHelpers("if")
                .allowPartials("known")
                .build();
        assertThatCode(
                        () -> parse(
                                policy,
                                "{{#if x}}{{#*inline \"a\"}}A{{/inline}}{{else}}{{#*inline \"b\"}}B{{/inline}}{{/if}}{{> a}}{{> b}}"))
                .doesNotThrowAnyException();
        assertThatCode(() -> parse(policy, "{{#> known}}{{#*inline \"c\"}}C{{/inline}}{{/known}}{{> c}}"))
                .doesNotThrowAnyException();
        assertThatCode(() -> parse(policy, "{{#*inline \"d\"}}{{#*inline \"e\"}}E{{/inline}}{{/inline}}{{> d}}{{> e}}"))
                .doesNotThrowAnyException();
        assertThatCode(() -> parse(policy, "{{#*inline \"f\"}}F{{/inline}}{{#> known}}{{> f}}{{/known}}"))
                .doesNotThrowAnyException();
        assertThatCode(() -> parse(policy, "{{> @partial-block}}"))
                .as("{{> @partial-block}}")
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> parse(policy, "{{> unknown}}"))
                .as("{{> unknown}}")
                .hasMessageContaining("Partial 'unknown'");
        assertThatThrownBy(() -> parse(policy, "{{#*inline foo}}x{{/inline}}"))
                .as("{{#*inline foo}}x{{/inline}}")
                .hasMessageContaining("string literal");
    }

    @Test
    void policyChecksNestedPartialConstructs() {
        var policy = policy(Feature.PARTIALS, Feature.INLINE_PARTIALS)
                .allowHelpers("if")
                .build();
        assertThatThrownBy(() -> parse(policy, "{{#> p}}{{{x}}}{{/p}}"))
                .as("{{#> p}}{{{x}}}{{/p}}")
                .hasMessageContaining("Unescaped output");
        assertThatThrownBy(() -> parse(policy, "{{#> p}}{{> a (foo 1)}}{{/p}}"))
                .as("{{#> p}}{{> a (foo 1)}}{{/p}}")
                .hasMessageContaining("Subexpressions");
        assertThatThrownBy(() -> parse(policy, "{{#if x}}{{{x}}}{{/if}}"))
                .as("{{#if x}}{{{x}}}{{/if}}")
                .hasMessageContaining("Unescaped output");
        assertThatThrownBy(() -> parse(policy, "{{#*inline \"p\"}}{{{x}}}{{/inline}}"))
                .as("{{#*inline \"p\"}}{{{x}}}{{/inline}}")
                .hasMessageContaining("Unescaped output");
        assertThatThrownBy(() -> parse(policy, "{{#> p}}{{*dec}}{{/p}}"))
                .as("{{#> p}}{{*dec}}{{/p}}")
                .hasMessageContaining("Decorators are not allowed");
        assertThatThrownBy(() -> parse(policy, "{{#> p}}{{#*dec}}x{{/dec}}{{/p}}"))
                .as("{{#> p}}{{#*dec}}x{{/dec}}{{/p}}")
                .hasMessageContaining("Decorators are not allowed");
    }

    @Test
    void policyChecksInheritedAndDefinedBlocks() {
        var policy = policy(Feature.PARTIALS).build();
        assertThatThrownBy(() -> parse(policy, "{{<layout}}{{$title}}{{{x}}}{{/title}}{{/layout}}"))
                .as("{{<layout}}{{$title}}{{{x}}}{{/title}}{{/layout}}")
                .hasMessageContaining("Unescaped output");
        assertThatThrownBy(() -> parse(policy, "{{$title}}{{{x}}}{{/title}}"))
                .as("{{$title}}{{{x}}}{{/title}}")
                .hasMessageContaining("Unescaped output");
        assertThatCode(() -> parse(policy, "{{<layout}}{{$title}}{{x}}{{/title}}{{/layout}}"))
                .as("{{<layout}}{{$title}}{{x}}{{/title}}{{/layout}}")
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> parse(policy().build(), "{{<layout}}x{{/layout}}"))
                .as("{{<layout}}x{{/layout}}")
                .hasMessageContaining("Partials are not allowed");
        assertThatThrownBy(() -> parse(policy().build(), "{{#> layout}}x{{/layout}}"))
                .as("{{#> layout}}x{{/layout}}")
                .hasMessageContaining("Partials are not allowed");
        assertThatThrownBy(() -> parse(policy().build(), "{{> layout}}"))
                .as("{{> layout}}")
                .hasMessageContaining("Partials are not allowed");
    }

    @Test
    void policyChecksOutputAndContext() {
        assertThatThrownBy(() -> parse(policy().build(), "{{{x}}}"))
                .as("{{{x}}}")
                .hasMessageContaining("Unescaped output");
        assertThatThrownBy(() -> parse(policy().build(), "{{&x}}"))
                .as("{{&x}}")
                .hasMessageContaining("Unescaped output");
        assertThatThrownBy(() -> parse(policy().build(), "{{{x 1}}}"))
                .as("{{{x 1}}}")
                .hasMessageContaining("Unescaped output");
        assertThatCode(() -> parse(policy(Feature.UNESCAPED_OUTPUT).build(), "{{{x}}}"))
                .as("{{{x}}}")
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> parse(policy().build(), "{{this}}"))
                .as("{{this}}")
                .hasMessageContaining("Printing the context");
        assertThatThrownBy(() -> parse(policy().build(), "{{.}}"))
                .as("{{.}}")
                .hasMessageContaining("Printing the context");
        assertThatCode(() -> parse(policy(Feature.CONTEXT_OUTPUT).build(), "{{this}}{{.}}"))
                .as("{{this}}{{.}}")
                .doesNotThrowAnyException();
        assertThatCode(() -> parse(policy().build(), "{{this.x}}"))
                .as("{{this.x}}")
                .doesNotThrowAnyException();
    }

    @Test
    void policyChecksBlocksAndSections() {
        var none = policy().build();
        assertThatThrownBy(() -> parse(none, "{{#items}}x{{/items}}"))
                .as("{{#items}}x{{/items}}")
                .hasMessageContaining("Sections are not allowed");
        assertThatThrownBy(() -> parse(none, "{{#items a=1}}x{{/items}}"))
                .as("{{#items a=1}}x{{/items}}")
                .hasMessageContaining("Helper 'items' is not allowed");
        assertThatThrownBy(() -> parse(none, "{{#items 1}}x{{/items}}"))
                .as("{{#items 1}}x{{/items}}")
                .hasMessageContaining("Helper 'items' is not allowed");
        assertThatCode(() -> parse(policy(Feature.SECTIONS).build(), "{{#items}}x{{/items}}"))
                .as("{{#items}}x{{/items}}")
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> parse(policy(Feature.SECTIONS).build(), "{{#items 1}}x{{/items}}"))
                .as("{{#items 1}}x{{/items}}")
                .hasMessageContaining("Helper 'items'");
        assertThatCode(() -> parse(policy().allowHelpers("items").build(), "{{#items 1}}x{{/items}}"))
                .as("{{#items 1}}x{{/items}}")
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> parse(none, "{{#fragment \"a\"}}x{{/fragment}}"))
                .as("{{#fragment \"a\"}}x{{/fragment}}")
                .hasMessageContaining("Fragments are not allowed");
        assertThatCode(() -> parse(policy(Feature.FRAGMENTS).build(), "{{#fragment \"a\"}}x{{/fragment}}"))
                .as("{{#fragment \"a\"}}x{{/fragment}}")
                .doesNotThrowAnyException();
        assertThatCode(() -> parse(
                        policy(Feature.FRAGMENTS).allowHelpers("fragment").build(),
                        "{{#fragment \"a\"}}x{{/fragment}}"))
                .as("{{#fragment \"a\"}}x{{/fragment}}")
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> parse(none, "{{fragment \"a\"}}"))
                .as("{{fragment \"a\"}}")
                .hasMessageContaining("Fragment");
        assertThatThrownBy(() -> parse(none, "{{foo 1}}"))
                .as("{{foo 1}}")
                .hasMessageContaining("Helper 'foo' is not allowed");
    }

    @Test
    void policyChecksDecorators() {
        assertThatThrownBy(() -> parse(policy().build(), "{{*dec}}"))
                .as("{{*dec}}")
                .hasMessageContaining("Decorators are not allowed");
        assertThatThrownBy(() -> parse(policy().build(), "{{#*dec}}x{{/dec}}"))
                .as("{{#*dec}}x{{/dec}}")
                .hasMessageContaining("Decorators are not allowed");
        assertThatThrownBy(() -> parse(policy().build(), "{{#*inline \"a\"}}x{{/inline}}"))
                .as("{{#*inline \"a\"}}x{{/inline}}")
                .hasMessageContaining("Inline partials are not allowed");
        assertThatCode(() -> parse(policy(Feature.DECORATORS).build(), "{{*dec}}"))
                .as("{{*dec}}")
                .doesNotThrowAnyException();
        assertThatCode(() -> parse(policy(Feature.DECORATORS).build(), "{{#*dec}}x{{/dec}}"))
                .as("{{#*dec}}x{{/dec}}")
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> parse(policy(Feature.DECORATORS).build(), "{{*dec (foo)}}"))
                .as("{{*dec (foo)}}")
                .hasMessageContaining("Subexpressions");
    }

    @Test
    void policyChecksPartialsAndArguments() {
        var partials = policy(Feature.PARTIALS, Feature.DYNAMIC_PARTIALS, Feature.SUBEXPRESSIONS)
                .allowHelpers("lookup", "up")
                .allowPartials("ok")
                .build();
        assertThatCode(() -> parse(partials, "{{> ok}}")).as("{{> ok}}").doesNotThrowAnyException();
        assertThatCode(() -> parse(partials, "{{> ok ctx a=1}}"))
                .as("{{> ok ctx a=1}}")
                .doesNotThrowAnyException();
        assertThatCode(() -> parse(partials, "{{> (lookup . 'p') ctx}}"))
                .as("{{> (lookup . 'p') ctx}}")
                .doesNotThrowAnyException();
        assertThatCode(() -> parse(partials, "{{> (up (lookup . 'p') 1)}}"))
                .as("{{> (up (lookup . 'p') 1)}}")
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> parse(partials, "{{> (nope .)}}"))
                .as("{{> (nope .)}}")
                .hasMessageContaining("Helper 'nope' is not allowed");
        assertThatThrownBy(() -> parse(partials, "{{> ok (nope 1)}}"))
                .as("{{> ok (nope 1)}}")
                .hasMessageContaining("Helper 'nope' is not allowed");
        assertThatThrownBy(() -> parse(partials, "{{> ok a=(nope 1)}}"))
                .as("{{> ok a=(nope 1)}}")
                .hasMessageContaining("Helper 'nope' is not allowed");
        assertThatThrownBy(() -> parse(partials, "{{up (nope 1)}}"))
                .as("{{up (nope 1)}}")
                .hasMessageContaining("Helper 'nope' is not allowed");
        assertThatThrownBy(() -> parse(partials, "{{up a=(nope 1)}}"))
                .as("{{up a=(nope 1)}}")
                .hasMessageContaining("Helper 'nope' is not allowed");
        assertThatThrownBy(() -> parse(partials, "{{up (lookup (nope 1) 2)}}"))
                .as("{{up (lookup (nope 1) 2)}}")
                .hasMessageContaining("Helper 'nope' is not allowed");
        assertThatThrownBy(() -> parse(policy(Feature.PARTIALS).build(), "{{> (lookup . 'p')}}"))
                .as("{{> (lookup . 'p')}}")
                .hasMessageContaining("Dynamic partials");
        assertThatThrownBy(
                        () -> parse(policy(Feature.PARTIALS).allowHelpers("up").build(), "{{up (up 1)}}"))
                .as("{{up (up 1)}}")
                .hasMessageContaining("Subexpressions");
        assertThatCode(() -> parse(policy(Feature.PARTIALS).build(), "{{> anything}}"))
                .as("{{> anything}}")
                .doesNotThrowAnyException();
    }

    @Test
    void policyApiBehavior() {
        var custom = policy(Feature.SECTIONS)
                .allowBuiltinHelpers()
                .allowPartials(List.of("a"))
                .build();
        assertThat(custom.isTrusted()).isFalse();
        assertThat(custom.allowsPartial("a")).isTrue();
        assertThat(custom.allowsPartial("b")).isFalse();
        assertThat(custom.allowsHelper("if")).isTrue();
        assertThat(custom.allowsHelper("zzz")).isFalse();
        assertThat(custom.restrictsPartials()).isTrue();
        assertThat(custom.toString()).contains("features").contains("partials=[a]");
        assertThat(TemplatePolicy.trusted().isTrusted()).isTrue();
        assertThat(TemplatePolicy.trusted().toString()).contains("trusted");
        assertThat(TemplatePolicy.trusted().allowsPartial("x")).isTrue();
        assertThat(TemplatePolicy.trusted().restrictsPartials()).isFalse();
        assertThat(TemplatePolicy.trusted().allowsHelper("x")).isTrue();
        assertThat(TemplatePolicy.placeholders().isTrusted()).isFalse();
        assertThat(TemplatePolicy.builtinsOnly().allowsHelper("if")).isTrue();
        assertThat(TemplatePolicy.builtinsOnly().allowsHelper("custom")).isFalse();
        assertThat(TemplatePolicy.BUILTIN_HELPERS).contains("if", "each");
        assertThat(policy(Feature.SECTIONS).allowAllHelpers().build().toString())
                .contains("helpers=*")
                .contains("partials=*");
        var all = policy(Feature.values())
                .allowAllHelpers()
                .allowHelpers(List.of("x"))
                .build();
        assertThat(all.isTrusted()).isTrue();
        assertThat(all).isSameAs(TemplatePolicy.trusted());
        assertThat(custom)
                .isEqualTo(policy(Feature.SECTIONS)
                        .allowBuiltinHelpers()
                        .allowPartials("a")
                        .build())
                .hasSameHashCodeAs(policy(Feature.SECTIONS)
                        .allowBuiltinHelpers()
                        .allowPartials("a")
                        .build())
                .isNotEqualTo(policy(Feature.SECTIONS).build())
                .isNotEqualTo(policy(Feature.SECTIONS).allowBuiltinHelpers().build())
                .isNotEqualTo(policy(Feature.SECTIONS)
                        .allowBuiltinHelpers()
                        .allowPartials("b")
                        .build())
                .isNotEqualTo(policy(Feature.SECTIONS, Feature.DECORATORS)
                        .allowBuiltinHelpers()
                        .allowPartials("a")
                        .build())
                .isNotEqualTo("policy");
    }

    @Test
    void pathExpressionEdgeCases() {
        assertThat(PathExpression.parse(".x")).isEqualTo(new PathExpression(0, "x", true, false));
        assertThat(PathExpression.parse("..")).isEqualTo(new PathExpression(1, "", true, false));
        assertThat(PathExpression.parse("this/x")).isEqualTo(new PathExpression(0, "x", true, false));
        assertThat(PathExpression.parse("this.x")).isEqualTo(new PathExpression(0, "x", true, false));
        assertThat(PathExpression.parse("this")).isEqualTo(new PathExpression(0, "", true, false));
        assertThat(PathExpression.parse(".")).isEqualTo(new PathExpression(0, "", true, false));
        assertThat(PathExpression.parse("thing")).isEqualTo(new PathExpression(0, "thing", false, false));
        for (var id : new String[] {"[a", "a]", "x-y"}) {
            assertThat(PathExpression.isSimpleId(id)).as(id).isTrue();
        }
        for (var id : new String[] {"a.b", "a/b", "@a", "[a]", "1.2.3"}) {
            assertThat(PathExpression.isSimpleId(id)).as(id).isFalse();
        }
        assertThat(PathExpression.isNamespacedHelperId("$a.b")).isTrue();
        for (var id : new String[] {"$", "$a", "$.a", "$a.b/c", "a.b", ""}) {
            assertThat(PathExpression.isNamespacedHelperId(id)).as(id).isFalse();
        }
        assertThat(PathExpression.stripBrackets("[a")).isEqualTo("[a");
        assertThat(PathExpression.stripBrackets("a]")).isEqualTo("a]");
        assertThat(PathExpression.stripBrackets("[]")).isEmpty();
        assertThat(PathExpression.lastSeparator("")).isEqualTo(-1);
        assertThat(PathExpression.lastSeparator("a.b")).isEqualTo(1);
        assertThat(PathExpression.segments("a..b")).containsExactly("a", "b");
        assertThat(PathExpression.segments(".a")).containsExactly(".", "a");
        assertThat(PathExpression.segments("a.")).containsExactly("a");
        assertThat(PathExpression.segments("1.")).containsExactly("1");
        assertThat(PathExpression.segments("a.1")).containsExactly("a", "1");
        assertThat(PathExpression.segments("1.a")).containsExactly("1", "a");
        assertThat(PathExpression.segments("[a].b")).containsExactly("[a]", "b");
        assertThat(PathExpression.segments("a[b].c")).containsExactly("a[b]", "c");
        assertThat(PathExpression.segments("a/1.5/b")).containsExactly("a", "1.5", "b");
    }

    @Test
    void errorReporterRendersSnippetsAndModelDirective() {
        var empty = new HandlebarsErrorReporter("e.hbs", "");
        assertThat(empty.createSyntaxException("bad", "x", 1, 0).getMessage()).contains("<Source unavailable>");
        var reporter = new HandlebarsErrorReporter("e.hbs", "one\ntwo");
        assertThat(reporter.createSyntaxException("bad", "x", 9, 0).getMessage())
                .contains("<Source unavailable>");
        assertThat(reporter.createSyntaxException("bad", "x", 0, 0).getMessage())
                .contains("<Source unavailable>");
        assertThat(reporter.createSyntaxException("bad", "<EOF>", 1, 0).getMessage())
                .contains("1 | one")
                .contains("2 | two");
        assertThat(reporter.createSyntaxException("bad", null, 2, 1).getMessage())
                .contains("2 | two");
        assertThat(reporter.createSyntaxException("bad", "a-very-long-text", 2, 1)
                        .getMessage())
                .contains("^^");
        assertThat(new HandlebarsErrorReporter("m", "{{@model Foo}}\nbody").getTemplateSource())
                .isEqualTo("body");
        assertThat(new HandlebarsErrorReporter("m", "{{@model Foo}}   \n\nbody").getTemplateSource())
                .isEqualTo("\nbody");
        assertThat(new HandlebarsErrorReporter("m", "{{@model Foo}}  body").getTemplateSource())
                .isEqualTo("body");
        assertThat(new HandlebarsErrorReporter("m", "{{@model Foo}}").getTemplateSource())
                .isEmpty();
        assertThat(new HandlebarsErrorReporter("m", "{{@model Foo").getTemplateSource())
                .isEqualTo("{{@model Foo");
        assertThat(new HandlebarsErrorReporter("m", "plain").getTemplateSource())
                .isEqualTo("plain");
    }

    @Test
    void parsedTemplateConstructorsDefaultOptionalParts() {
        var reporter = new HandlebarsErrorReporter("p.hbs", "x");
        var instructions = List.<TemplateOpCode>of(TemplateOpCode.WriteStatic.fromText("x"));
        var six = new ParsedTemplate("p.hbs", instructions, reporter, "T", Map.of(), Map.of("f", instructions));
        assertThat(six.ast()).isNull();
        assertThat(six.fragments()).containsKey("f");
        var five = new ParsedTemplate("p.hbs", instructions, reporter, "T", Map.of());
        assertThat(five.ast()).isNull();
        assertThat(five.fragments()).isEmpty();
    }

    @Test
    void parserReadsFilesRelativeToRoot(@TempDir Path root) throws Exception {
        var file = Files.createDirectories(root.resolve("sub")).resolve("a.hbs");
        Files.writeString(file, "Hi {{name}}");
        var parser = new HandlebarsParser();
        assertThat(parser.parse(root, file, Set.of()).templateName()).isEqualTo("sub/a.hbs");
        assertThat(parser.parse(root, file, Set.of(), "<%", "%>").templateName())
                .isEqualTo("sub/a.hbs");
        assertThat(parser.parse("x", "a<% b %>", Set.of(), "<%", "%>").instructions())
                .hasSize(2);
    }

    @Test
    void staticTextProgramsCombine() {
        var text = TemplateOpCode.WriteStatic.fromText("a");
        var comment = new TemplateOpCode.Comment("c", false, false);
        var path = new TemplateOpCode.ResolvePath("p", true, false, false, new TemplateOpCode.Tag("{{p}}", 1, 0));
        assertThat(TemplateOpCode.WriteStatic.fromProgram(List.of(
                        text, comment, new TemplateOpCode.SetDelimiter(), TemplateOpCode.WriteStatic.fromText("b"))))
                .isEqualTo(TemplateOpCode.WriteStatic.fromText("ab"));
        assertThat(TemplateOpCode.WriteStatic.fromProgram(List.of(text, path))).isNull();
        assertThat(text).isNotEqualTo("a").hasSameHashCodeAs(TemplateOpCode.WriteStatic.fromText("a"));
        assertThat(text.toString()).isEqualTo("WriteStatic[a]");
        assertThat(text).isNotEqualTo(TemplateOpCode.WriteStatic.fromText("b"));
    }

    @Test
    void snippetWithoutSourceIsUnavailable() {
        assertThat(HandlebarsErrorReporter.buildVisualSnippet(1, 0, "x", null)).contains("<Source unavailable>");
    }

    private static final List<String> WHITESPACE_SOURCES = List.of(
            "  {{#if a}}\n  x\n  {{else}}\n  y\n  {{/if}}\n",
            "  {{#if a}}\r\n  x\r\n  {{else}}\r\n  y\r\n  {{/if}}\r\n",
            "{{~#if a~}} x {{~else~}} y {{~/if~}}",
            "{{#if a}}\n{{else if b}}\nz\n{{else}}\n{{/if}}\ntail",
            "{{#each xs}}\n  {{this}}\n{{/each}}\n",
            "  {{#each xs}}{{this}}{{/each}}  \n",
            "  {{! comment }}\n  text\n",
            "  {{~! comment ~}}\n  text",
            "a\n  {{> p}}\nb",
            "a\n  {{> p ctx}}  \nb\n",
            "a\n  {{> p}}",
            "  {{#> p}}\n  default\n  {{/p}}\n",
            "  {{#> p}}default{{/p}}\nz",
            "  {{#> p}}\n{{#*inline \"x\"}}\nX\n{{/inline}}\n  {{/p}}\n",
            "  {{<p}}\n  {{$a}}\nA\n  {{/a}}\nrest\n  {{$b}}B{{/b}}\n  {{/p}}\n",
            "{{<p}}{{$a}}A{{/a}}\n{{$b}}B{{/b}}\n{{/p}}",
            "{{<p}}{{$a}}A{{/a}}\r\n{{$b}}B{{/b}}\r\n{{/p}}",
            "{{<p}}{{$a}}A{{/a}}x{{/p}}",
            "  {{$a}}\n  default\n  {{/a}}\n",
            "{{$a}}x{{/a}}  \n",
            "  {{*dec}}\n  text",
            "  {{#*inline \"x\"}}\n  body\n  {{/inline}}\n",
            "  {{#*dec}}\n  body\n  {{/dec}}\nlast",
            "{{=<% %>=}}\n<% a %>\n  <%={{ }}=%>\nx",
            "  {{=<% %>=}}  \nx",
            "{{{a}}} {{&b}} {{~a~}}",
            "{{#a}}\n{{^}}\n{{/a}}",
            "{{^a}}\nx\n{{/a}}\n",
            "  {{^a}}x{{else}}y{{/a}}  \n",
            "{{#a}}x{{/a}}{{#b}}y{{/b}}\n  {{#c}}\nz\n  {{/c}}",
            "{{#a}}\n{{#b}}\n  {{c}}\n{{/b}}\n{{/a}}",
            "{{#a as |x y|}}{{x}}{{/a}}",
            "{{a b=1 c='s' d=true e=null f=undefined g=(h 1)}}",
            "{{@root.x}} {{@index}} {{../x}} {{this.x}} {{[a b]}} {{a.[b c].d}} {{1.5}}",
            "{{#fragment \"f\"}}\n  body\n{{/fragment}}",
            "{{#fragment \"f\"}}{{#if a}}{{fragment 'g'}}{{/if}}{{/fragment}}",
            "{{> (lookup . 'p') ctx a=1}}",
            "{{> p a=1 b=c}}",
            "{{@model Foo}}\nbody {{x}}",
            "\\{{x}} \\\\{{x}}",
            "{{{{raw}}}} {{x}} {{{{/raw}}}}",
            "{{x",
            "{{#if}}",
            "{{/if}}",
            "{{#a}}{{/b}}",
            "{{> }}",
            "{{#> p}}",
            "{{#*}}",
            "{{a.}}",
            "{{(a)}}",
            "{{a (b}}",
            "{{a 'unterminated}}",
            "{{! unterminated",
            "{{!-- unterminated",
            "{{=}}",
            "{{=<% %>}}",
            "{{else}}",
            "{{^}}",
            "{{#each a}}{{else}}{{else}}{{/each}}",
            "{{$a}}",
            "{{<p}}",
            "{{#*inline}}x{{/inline}}",
            "{{#*inline 'a' 'b'}}x{{/inline}}",
            "{{a=1}}",
            "{{a b=}}",
            "{{a b=1 c}}",
            "{{@}}",
            "{{@@}}",
            "{{..}}",
            "{{../..}}",
            "{{#../x}}{{/../x}}",
            "{{a/b/c}} {{a/../b}}",
            "{{[}}",
            "{{]}}",
            "{{'a'}} {{\"b\"}} {{1}} {{true}} {{null}}",
            "{{#if a}}x{{else unless b}}y{{/if}}",
            "{{#if a}}x{{else}}y{{else}}z{{/if}}",
            "{{#a}}{{else if}}{{/a}}",
            "\n\n  \n{{a}}\n\n",
            "\ufeff{{a}}",
            "{{a}}\t{{b}}\r{{c}}",
            "");

    @Test
    void parsesWhitespaceSyntaxAndErrorCorpusUnderEveryOptionSet() {
        var optionSets = List.of(
                Set.<CompilerOption>of(),
                Set.of(CompilerOption.IGNORE_STAND_ALONE),
                Set.of(CompilerOption.PREVENT_INDENT),
                Set.of(CompilerOption.KEEP_SOURCE, CompilerOption.GENERATE_AST),
                Set.of(CompilerOption.COMPAT, CompilerOption.EXPLICIT_PARTIAL_CONTEXT, CompilerOption.STRICT));
        var parser = new HandlebarsParser();
        for (var options : optionSets) {
            for (var source : WHITESPACE_SOURCES) {
                try {
                    var parsed = parser.parse("c.hbs", source, options);
                    assertThat(parsed.instructions()).isNotNull();
                } catch (dev.handlebarsjava.TemplateException expected) {
                    assertThat(expected.getMessage()).contains("c.hbs");
                }
                try {
                    parser.parse("c.hbs", source, options, "<%", "%>");
                } catch (dev.handlebarsjava.TemplateException expected) {
                    assertThat(expected.getMessage()).contains("c.hbs");
                }
            }
        }
    }
}
