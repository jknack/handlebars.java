/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.assertj.core.api.Assertions.*;

import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.runtime.Lambda;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.test.HandlebarsTest;
import dev.handlebarsjava.test.HandlebarsTest.Engine;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class LambdaTest {
    @HandlebarsTest(Engine.RUNTIME)
    void expandsInterpolationResultsAndEscapesAtTheCallSite() {
        Lambda value = () -> "<b>{{name}}</b>";
        expectTemplate("{{lambda}}/{{{lambda}}}")
                .withInput(Map.of("name", "Ada", "lambda", value))
                .rendersTo("&lt;b&gt;Ada&lt;/b&gt;/<b>Ada</b>");
        expectTemplate("{{= | | =}}|lambda|")
                .withInput(Map.of("name", "Ada", "lambda", value))
                .rendersTo("&lt;b&gt;Ada&lt;/b&gt;");
    }

    @HandlebarsTest(Engine.RUNTIME)
    void expandsInTheExistingContextWithParentsDataBlockParametersAndPartials() {
        Lambda value = () -> "{{user.name}}/{{../name}}/{{@index}}/{{@root.name}}/{{> card}}";
        expectTemplate("{{#each users as |user|}}{{{lambda}}};{{/each}}")
                .withOption(CompilerOption.COMPAT)
                .withPartial("card", "{{name}}")
                .withInput(Map.of("name", "root", "users", List.of(Map.of("name", "Ada")), "lambda", value))
                .rendersTo("Ada/root/0/root/Ada;");
    }

    @HandlebarsTest(Engine.RUNTIME)
    void preservesRawSectionWhitespaceAndDoesNotCacheCalls() {
        var calls = new AtomicInteger();
        Lambda.Section value = text -> calls.incrementAndGet() + "[" + text + "]";
        expectTemplate("{{#lambda}} \n{{name}}\n {{/lambda}}/{{#lambda}}{{/lambda}}")
                .withInput(Map.of("name", "Ada", "lambda", value))
                .rendersTo("1[ \nAda\n ]/2[]");
        assertThat(calls).hasValue(2);
    }

    @HandlebarsTest(Engine.RUNTIME)
    void invertedSectionsTreatLambdasAsTruthyWithoutInvokingThem() {
        Lambda.Section value = text -> {
            throw new AssertionError("Inverted lambda must not be invoked");
        };
        expectTemplate("{{^lambda}}no{{else}}yes{{/lambda}}")
                .withInput(Map.of("lambda", value))
                .rendersTo("yes");
        expectTemplate("{{#fragment 'card'}}{{^lambda}}no{{/lambda}}{{/fragment}}")
                .withFragment("card")
                .withInput(Map.of("lambda", value))
                .rendersTo("");
    }

    @HandlebarsTest(Engine.RUNTIME)
    void sectionExpansionsKeepOpeningDelimitersIncludingForNestedLambdas() {
        Lambda.Section outer = text -> "|#inner|x|/inner|";
        Lambda.Section inner = text -> text + "|name|";
        expectTemplate("{{= | | =}}|#outer|unused|/outer|")
                .withInput(Map.of("name", "Ada", "outer", outer, "inner", inner))
                .rendersTo("xAda");
        expectTemplate("{{#lambda}}{{= | | =}}unused|/lambda|")
                .withInput(Map.of("name", "Ada", "lambda", (Lambda.Section) text -> "{{name}}"))
                .rendersTo("Ada");
    }

    @HandlebarsTest(Engine.RUNTIME)
    void supportsNestedPathsNestedExpansionAndIndentedPartials() {
        Lambda value = () -> "{{other}}";
        expectTemplate("{{nested.lambda}}")
                .withInput(Map.of("nested", Map.of("lambda", value), "other", (Lambda) () -> "{{name}}", "name", "Ada"))
                .rendersTo("Ada");
        expectTemplate("  {{> card}}")
                .withPartial("card", "{{{lambda}}}\nafter\n")
                .withInput(Map.of("lambda", (Lambda) () -> "one\ntwo"))
                .rendersTo("  one\n  two\n  after\n");
    }

    @HandlebarsTest(Engine.RUNTIME)
    void expansionsKeepTheIndentationOfTheLineTheyAreWrittenTo() {
        expectTemplate("  {{> card}}\nend\n")
                .withPartial("card", "first\n{{{lambda}}}after\n")
                .withInput(Map.of("lambda", (Lambda) () -> "one\n"))
                .rendersTo("  first\n  one\nafter\nend\n");
        expectTemplate("  {{> card}}\nend\n")
                .withPartial("card", "first\n{{{lambda}}}\nafter\n")
                .withInput(Map.of("lambda", (Lambda) () -> "one"))
                .rendersTo("  first\n  one\n  after\nend\n");
        expectTemplate("  {{> card}}\nend\n")
                .withPartial("card", "first\n{{#lambda}}\nunused\n{{/lambda}}\nafter\n")
                .withInput(Map.of("lambda", (Lambda.Section) text -> "one\ntwo\n"))
                .rendersTo("  first\n  one\n  two\n  after\nend\n");
        expectTemplate("  {{> card}}\nend\n")
                .withPartial("card", "first\n{{{lambda}}}")
                .withInput(Map.of("lambda", (Lambda) () -> ""))
                .rendersTo("  first\nend\n");
    }

    @HandlebarsTest(Engine.RUNTIME)
    void supportsNullResultsAndRegisteredHelperPrecedence() {
        Lambda value = () -> null;
        expectTemplate("{{lambda}}/{{#lambda}}ignored{{/lambda}}")
                .withInput(Map.of("lambda", value))
                .rendersTo("/");
        expectTemplate("{{lambda}}/{{#lambda}}ignored{{/lambda}}")
                .withInput(Map.of("lambda", value))
                .withHelper("lambda", options -> "helper")
                .rendersTo("helper/helper");
    }

    @HandlebarsTest(Engine.RUNTIME)
    void callbackFailuresRetainTheirCauseAndCallSite() {
        Lambda value = () -> {
            throw new IOException("lambda failed");
        };
        assertThatThrownBy(() -> expectTemplate("line\n{{lambda}}")
                        .withInput(Map.of("lambda", value))
                        .rendersTo(""))
                .isInstanceOfSatisfying(TemplateException.class, error -> {
                    assertThat(error.getTemplateName()).isEqualTo("callbackFailuresRetainTheirCauseAndCallSite.hbs");
                    assertThat(error.getLine()).isEqualTo(2);
                    assertThat(error.getTag()).isEqualTo("{{lambda}}");
                    assertThat(error.getCause()).isInstanceOf(IOException.class).hasMessage("lambda failed");
                });
    }

    @Test
    void expansionFailuresRestoreOutputFramesAndTrace() {
        var runtime = RuntimeHandlebars.builder()
                .withOptions(Set.of(CompilerOption.STRICT))
                .build();
        var template = runtime.getInlineTemplate("outer.hbs", "before {{lambda}}");
        var engine = runtime.newSession();
        try (var output = engine.buffer()) {
            assertThatThrownBy(() -> template.render(engine, Map.of("lambda", (Lambda) () -> "discard {{missing}}")))
                    .isInstanceOfSatisfying(TemplateException.class, error -> {
                        assertThat(error.getTemplateName()).isEqualTo("outer.hbs#lambda");
                        assertThat(error.getTag()).isEqualTo("{{missing}}");
                    });
            assertThat(engine.buffer()).isSameAs(output);
            assertThat(output.toString()).isEqualTo("before ");
            assertThat(((RenderContext) engine).peekFrame()).isNull();
            assertThat(((RenderContext) engine).getTag()).isEqualTo("{{lambda}}");
            runtime.getInlineTemplate("ok").render(engine, Map.of());
            assertThat(output.toString()).isEqualTo("before ok");
        }
    }
}
