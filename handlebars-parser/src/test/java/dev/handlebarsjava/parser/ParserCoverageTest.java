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

    private static void accepts(TemplatePolicy policy, String source) {
        assertThatCode(() -> parse(policy, source)).as(source).doesNotThrowAnyException();
    }

    private static void rejects(TemplatePolicy policy, String source, String message) {
        assertThatThrownBy(() -> parse(policy, source)).as(source).hasMessageContaining(message);
    }

    @Test
    void policyRejectsDelimiterChangesUnlessAllowed() {
        rejects(policy().build(), "{{=<% %>=}}", "Delimiter changes");
        accepts(policy(Feature.DELIMITER_CHANGES).build(), "{{=<% %>=}}");
    }

    @Test
    void policyCollectsInlinePartialsFromNestedConstructs() {
        var policy = policy(Feature.INLINE_PARTIALS, Feature.PARTIALS, Feature.SUBEXPRESSIONS, Feature.FRAGMENTS)
                .allowHelpers("if")
                .allowPartials("known")
                .build();
        accepts(
                policy,
                "{{#if x}}{{#*inline \"a\"}}A{{/inline}}{{else}}{{#*inline \"b\"}}B{{/inline}}{{/if}}{{> a}}{{> b}}");
        accepts(policy, "{{#> known}}{{#*inline \"c\"}}C{{/inline}}{{/known}}{{> c}}");
        accepts(policy, "{{#*inline \"d\"}}{{#*inline \"e\"}}E{{/inline}}{{/inline}}{{> d}}{{> e}}");
        accepts(policy, "{{#*inline \"f\"}}F{{/inline}}{{#> known}}{{> f}}{{/known}}");
        accepts(policy, "{{> @partial-block}}");
        rejects(policy, "{{> unknown}}", "Partial 'unknown'");
        rejects(policy, "{{#*inline foo}}x{{/inline}}", "string literal");
    }

    @Test
    void policyChecksNestedPartialConstructs() {
        var policy = policy(Feature.PARTIALS, Feature.INLINE_PARTIALS)
                .allowHelpers("if")
                .build();
        rejects(policy, "{{#> p}}{{{x}}}{{/p}}", "Unescaped output");
        rejects(policy, "{{#> p}}{{> a (foo 1)}}{{/p}}", "Subexpressions");
        rejects(policy, "{{#if x}}{{{x}}}{{/if}}", "Unescaped output");
        rejects(policy, "{{#*inline \"p\"}}{{{x}}}{{/inline}}", "Unescaped output");
        rejects(policy, "{{#> p}}{{*dec}}{{/p}}", "Decorators are not allowed");
        rejects(policy, "{{#> p}}{{#*dec}}x{{/dec}}{{/p}}", "Decorators are not allowed");
    }

    @Test
    void policyChecksInheritedAndDefinedBlocks() {
        var policy = policy(Feature.PARTIALS).build();
        rejects(policy, "{{<layout}}{{$title}}{{{x}}}{{/title}}{{/layout}}", "Unescaped output");
        rejects(policy, "{{$title}}{{{x}}}{{/title}}", "Unescaped output");
        accepts(policy, "{{<layout}}{{$title}}{{x}}{{/title}}{{/layout}}");
        rejects(policy().build(), "{{<layout}}x{{/layout}}", "Partials are not allowed");
        rejects(policy().build(), "{{#> layout}}x{{/layout}}", "Partials are not allowed");
        rejects(policy().build(), "{{> layout}}", "Partials are not allowed");
    }

    @Test
    void policyChecksOutputAndContext() {
        rejects(policy().build(), "{{{x}}}", "Unescaped output");
        rejects(policy().build(), "{{&x}}", "Unescaped output");
        rejects(policy().build(), "{{{x 1}}}", "Unescaped output");
        accepts(policy(Feature.UNESCAPED_OUTPUT).build(), "{{{x}}}");
        rejects(policy().build(), "{{this}}", "Printing the context");
        rejects(policy().build(), "{{.}}", "Printing the context");
        accepts(policy(Feature.CONTEXT_OUTPUT).build(), "{{this}}{{.}}");
        accepts(policy().build(), "{{this.x}}");
    }

    @Test
    void policyChecksBlocksAndSections() {
        var none = policy().build();
        rejects(none, "{{#items}}x{{/items}}", "Sections are not allowed");
        rejects(none, "{{#items a=1}}x{{/items}}", "Helper 'items' is not allowed");
        rejects(none, "{{#items 1}}x{{/items}}", "Helper 'items' is not allowed");
        accepts(policy(Feature.SECTIONS).build(), "{{#items}}x{{/items}}");
        rejects(policy(Feature.SECTIONS).build(), "{{#items 1}}x{{/items}}", "Helper 'items'");
        accepts(policy().allowHelpers("items").build(), "{{#items 1}}x{{/items}}");
        rejects(none, "{{#fragment \"a\"}}x{{/fragment}}", "Fragments are not allowed");
        accepts(policy(Feature.FRAGMENTS).build(), "{{#fragment \"a\"}}x{{/fragment}}");
        accepts(policy(Feature.FRAGMENTS).allowHelpers("fragment").build(), "{{#fragment \"a\"}}x{{/fragment}}");
        rejects(none, "{{fragment \"a\"}}", "Fragment");
        rejects(none, "{{foo 1}}", "Helper 'foo' is not allowed");
    }

    @Test
    void policyChecksDecorators() {
        rejects(policy().build(), "{{*dec}}", "Decorators are not allowed");
        rejects(policy().build(), "{{#*dec}}x{{/dec}}", "Decorators are not allowed");
        rejects(policy().build(), "{{#*inline \"a\"}}x{{/inline}}", "Inline partials are not allowed");
        accepts(policy(Feature.DECORATORS).build(), "{{*dec}}");
        accepts(policy(Feature.DECORATORS).build(), "{{#*dec}}x{{/dec}}");
        rejects(policy(Feature.DECORATORS).build(), "{{*dec (foo)}}", "Subexpressions");
    }

    @Test
    void policyChecksPartialsAndArguments() {
        var partials = policy(Feature.PARTIALS, Feature.DYNAMIC_PARTIALS, Feature.SUBEXPRESSIONS)
                .allowHelpers("lookup", "up")
                .allowPartials("ok")
                .build();
        accepts(partials, "{{> ok}}");
        accepts(partials, "{{> ok ctx a=1}}");
        accepts(partials, "{{> (lookup . 'p') ctx}}");
        accepts(partials, "{{> (up (lookup . 'p') 1)}}");
        rejects(partials, "{{> (nope .)}}", "Helper 'nope' is not allowed");
        rejects(partials, "{{> ok (nope 1)}}", "Helper 'nope' is not allowed");
        rejects(partials, "{{> ok a=(nope 1)}}", "Helper 'nope' is not allowed");
        rejects(partials, "{{up (nope 1)}}", "Helper 'nope' is not allowed");
        rejects(partials, "{{up a=(nope 1)}}", "Helper 'nope' is not allowed");
        rejects(partials, "{{up (lookup (nope 1) 2)}}", "Helper 'nope' is not allowed");
        rejects(policy(Feature.PARTIALS).build(), "{{> (lookup . 'p')}}", "Dynamic partials");
        rejects(policy(Feature.PARTIALS).allowHelpers("up").build(), "{{up (up 1)}}", "Subexpressions");
        accepts(policy(Feature.PARTIALS).build(), "{{> anything}}");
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
                Set.of(CompilerOption.COMPAT_MODE, CompilerOption.EXPLICIT_PARTIAL_CONTEXT, CompilerOption.STRICT));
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
