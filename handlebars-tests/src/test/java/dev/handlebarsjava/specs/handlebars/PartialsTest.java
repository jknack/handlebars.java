/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.specs.handlebars;

import static dev.handlebarsjava.Handlebars.Utils.mapOf;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.Helper;
import dev.handlebarsjava.RenderContext;
import dev.handlebarsjava.TemplateException;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.test.HandlebarsTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;

/** https://github.com/handlebars-lang/handlebars.js/blob/master/spec/partials.js */
@DisplayName("partials")
public class PartialsTest {

    @HandlebarsTest
    @DisplayName("basic partials")
    void basicpartials() {
        var string = "Dudes: {{#dudes}}{{> dude}}{{/dudes}}";
        var partial = "{{name}} ({{url}}) ";
        var hash = mapOf(
                "dudes",
                List.of(mapOf("name", "Yehuda", "url", "http://yehuda"), mapOf("name", "Alan", "url", "http://alan")));
        expectTemplate(string)
                .withInput(hash)
                .withPartial("dude", partial)
                .rendersTo("Dudes: Yehuda (http://yehuda) Alan (http://alan) ");
    }

    @HandlebarsTest
    @DisplayName("dynamic partials")
    void dynamicpartials() {
        var string = "Dudes: {{#dudes}}{{> (partial)}}{{/dudes}}";
        var partial = "{{name}} ({{url}}) ";
        var hash = mapOf(
                "dudes",
                List.of(mapOf("name", "Yehuda", "url", "http://yehuda"), mapOf("name", "Alan", "url", "http://alan")));
        Map<String, Helper> helpers = Map.of("partial", (Helper) (options) -> {
            return "dude";
        });
        expectTemplate(string)
                .withInput(hash)
                .withPartial("dude", partial)
                .withHelpers(helpers)
                .rendersTo("Dudes: Yehuda (http://yehuda) Alan (http://alan) ");
    }

    @HandlebarsTest
    @DisplayName("failing dynamic partials")
    void failingdynamicpartials() {
        var string = "Dudes: {{#dudes}}{{> (partial)}}{{/dudes}}";
        var partial = "{{name}} ({{url}}) ";
        var hash = mapOf(
                "dudes",
                List.of(mapOf("name", "Yehuda", "url", "http://yehuda"), mapOf("name", "Alan", "url", "http://alan")));
        Map<String, Helper> helpers = Map.of("partial", (Helper) (options) -> "missing");

        assertThrows(
                TemplateException.class,
                () -> expectTemplate(string)
                        .withInput(hash)
                        .withPartial("dude", partial)
                        .withHelpers(helpers)
                        .rendersTo((String) null));
    }

    @HandlebarsTest
    @DisplayName("partials with context")
    void partialswithcontext() {
        var string = "Dudes: {{>dude dudes}}";
        var partial = "{{#this}}{{name}} ({{url}}) {{/this}}";
        var hash = mapOf(
                "dudes",
                List.of(mapOf("name", "Yehuda", "url", "http://yehuda"), mapOf("name", "Alan", "url", "http://alan")));
        Map<String, Helper> helpers = Map.of("partial", (Helper) (options) -> "missing");

        expectTemplate(string)
                .withInput(hash)
                .withPartial("dude", partial)
                .withHelpers(helpers)
                .rendersTo("Dudes: Yehuda (http://yehuda) Alan (http://alan) ");
    }

    @HandlebarsTest
    @DisplayName("partials with no context")
    void partialswithnocontext() {
        var string = "Dudes: {{#dudes}}{{>dude}}{{/dudes}}";
        var partial = "{{name}} ({{url}}) ";
        var hash = mapOf(
                "dudes",
                List.of(mapOf("name", "Yehuda", "url", "http://yehuda"), mapOf("name", "Alan", "url", "http://alan")));
        Map<String, Helper> helpers = Map.of("partial", (Helper) (options) -> "missing");

        expectTemplate(string)
                .withInput(hash)
                .withPartial("dude", partial)
                .withOption(CompilerOption.EXPLICIT_PARTIAL_CONTEXT)
                .withHelpers(helpers)
                .rendersTo("Dudes:  ()  () ");

        expectTemplate("Dudes: {{#dudes}}{{>dude name=\"foo\"}}{{/dudes}}")
                .withInput(hash)
                .withPartial("dude", partial)
                .withOption(CompilerOption.EXPLICIT_PARTIAL_CONTEXT)
                .withHelpers(helpers)
                .rendersTo("Dudes: foo () foo () ");
    }

    @HandlebarsTest
    @DisplayName("partials with string context")
    void partialswithstringcontext() {
        expectTemplate("Dudes: {{>dude \"dudes\"}}")
                .withPartial("dude", "{{.}}")
                .rendersTo("Dudes: dudes");
    }

    @HandlebarsTest
    @DisplayName("partials with undefined context")
    void partialswithundefinedcontext() {
        expectTemplate("Dudes: {{>dude dudes}}")
                .withPartial("dude", "{{foo}} Empty")
                .rendersTo("Dudes:  Empty");
    }

    @HandlebarsTest
    @DisplayName("partials with duplicate parameters")
    void partialswithduplicateparameters() {
        assertThrows(
                TemplateException.class,
                () -> expectTemplate("Dudes: {{>dude dudes foo bar=baz}}")
                        .withPartial("dude", "{{foo}} Empty")
                        .rendersTo(""));
    }

    @HandlebarsTest
    @DisplayName("partials with parameters")
    void partialswithparameters() {
        expectTemplate("Dudes: {{#dudes}}{{> dude others=..}}{{/dudes}}")
                .withPartial("dude", "{{others.foo}}{{name}} ({{url}}) ")
                .withInput(mapOf(
                        "foo",
                        "bar",
                        "dudes",
                        List.of(
                                mapOf("name", "Yehuda", "url", "http://yehuda"),
                                mapOf("name", "Alan", "url", "http://alan"))))
                .rendersTo("Dudes: barYehuda (http://yehuda) barAlan (http://alan) ");
    }

    @HandlebarsTest
    @DisplayName("partials with parameters and a context without properties")
    void partialsWithParametersAndPlainContext() {
        var input = mapOf("names", List.of("Yehuda", "Alan"), "count", 2);
        expectTemplate("{{#each names}}{{> dude title='Mr'}}{{/each}}")
                .withPartial("dude", "{{#if this}}{{title}} {{/if}}")
                .withInput(input)
                .rendersTo("Mr Mr ");
        expectTemplate("{{> dude count title='Mr'}}")
                .withPartial("dude", "{{#each this}}{{@key}}={{this}} {{/each}}")
                .withInput(input)
                .rendersTo("title=Mr ");
        expectTemplate("{{> dude names title='Mr'}}")
                .withPartial("dude", "{{#each this}}{{@key}}={{this}} {{/each}}")
                .withInput(input)
                .rendersTo("0=Yehuda 1=Alan title=Mr ");
        expectTemplate("{{#each names}}{{#> dude title='Mr'}}{{title}}{{#with this}} {{/with}}{{/dude}}{{/each}}")
                .withPartial("dude", "{{> @partial-block}}")
                .withInput(input)
                .rendersTo("Mr Mr ");
    }

    @HandlebarsTest
    @DisplayName("partial in a partial")
    void partialinpartial() {
        expectTemplate("Dudes: {{#dudes}}{{>dude}}{{/dudes}}")
                .withPartial("dude", "{{name}} {{> url}} ")
                .withPartial("url", "<a href=\"{{url}}\">{{url}}</a>")
                .withInput(mapOf(
                        "dudes",
                        List.of(
                                mapOf("name", "Yehuda", "url", "http://yehuda"),
                                mapOf("name", "Alan", "url", "http://alan"))))
                .rendersTo("Dudes: Yehuda <a href=\"http://yehuda\">http://yehuda</a> Alan <a"
                        + " href=\"http://alan\">http://alan</a> ");
    }

    @HandlebarsTest
    @DisplayName("rendering undefined partial throws an exception")
    void renderingundefinedpartialthrowsanexception() {
        assertThrows(
                TemplateException.class, () -> expectTemplate("{{> whatever}}").rendersTo(""));
    }

    @HandlebarsTest
    @DisplayName("a partial preceding a selector")
    void apartialprecedingaselector() {
        expectTemplate("Dudes: {{>dude}} {{anotherDude}}")
                .withPartial("dude", "{{name}}")
                .withInput(mapOf("name", "Jeepers", "anotherDude", "Creepers"))
                .rendersTo("Dudes: Jeepers Creepers");
    }

    @HandlebarsTest
    @DisplayName("Partials with slash paths")
    void partialswithslashpaths() {
        expectTemplate("Dudes: {{> shared/dude}}")
                .withPartial("shared/dude", "{{name}}")
                .withInput(mapOf("name", "Jeepers", "anotherDude", "Creepers"))
                .rendersTo("Dudes: Jeepers");
    }

    @HandlebarsTest
    @DisplayName("Partials with slash and point paths")
    void partialswithslashandpointpaths() {
        expectTemplate("Dudes: {{> shared/dude.thing}}")
                .withPartial("shared/dude.thing", "{{name}}")
                .withInput(mapOf("name", "Jeepers", "anotherDude", "Creepers"))
                .rendersTo("Dudes: Jeepers");
    }

    @HandlebarsTest
    @DisplayName("Partials with integer path")
    void partialswithintegerpath() {
        expectTemplate("Dudes: {{> 404}}")
                .withPartial("404", "{{name}}")
                .withInput(mapOf("name", "Jeepers", "anotherDude", "Creepers"))
                .rendersTo("Dudes: Jeepers");
    }

    @HandlebarsTest
    @DisplayName("Partials with complex path")
    void partialswithcomplexpath() {
        expectTemplate("Dudes: {{> 404/asdf?.bar}}")
                .withPartial("404/asdf?.bar", "{{name}}")
                .withInput(mapOf("name", "Jeepers", "anotherDude", "Creepers"))
                .rendersTo("Dudes: Jeepers");
    }

    @HandlebarsTest
    @DisplayName("Partials with escaped")
    void Partialswithescaped() {
        expectTemplate("Dudes: {{> [+404/asdf?.bar]}}")
                .withPartial("+404/asdf?.bar", "{{name}}")
                .withInput(mapOf("name", "Jeepers", "anotherDude", "Creepers"))
                .rendersTo("Dudes: Jeepers");
    }

    @HandlebarsTest
    @DisplayName("Partials with string")
    void Partialswithstring() {
        expectTemplate("Dudes: {{> '+404/asdf?.bar'}}")
                .withPartial("+404/asdf?.bar", "{{name}}")
                .withInput(mapOf("name", "Jeepers", "anotherDude", "Creepers"))
                .rendersTo("Dudes: Jeepers");

        expectTemplate("Dudes: {{> \"+404/asdf?.bar\"}}")
                .withPartial("+404/asdf?.bar", "{{name}}")
                .withInput(mapOf("name", "Jeepers", "anotherDude", "Creepers"))
                .rendersTo("Dudes: Jeepers");
    }

    @HandlebarsTest
    @DisplayName("should handle empty partial")
    void shouldhandleemptypartial() {
        expectTemplate("Dudes: {{#dudes}}{{> dude}}{{/dudes}}")
                .withPartial("dude", "")
                .withInput(mapOf(
                        "dudes",
                        List.of(
                                mapOf("name", "Yehuda", "url", "http://yehuda"),
                                mapOf("name", "Alan", "url", "http://alan"))))
                .rendersTo("Dudes: ");
    }

    @HandlebarsTest
    @DisplayName("should render partial block as default")
    void shouldrenderpartialblockasdefault() {
        expectTemplate("{{#> dude}}success{{/dude}}").rendersTo("success");
    }

    @HandlebarsTest
    @DisplayName("should execute default block with proper context")
    void shouldexecutedefaultblockwithpropercontext() {
        expectTemplate("{{#> dude context}}{{value}}{{/dude}}")
                .withInput(mapOf("context", mapOf("value", "success")))
                .rendersTo("success");
    }

    @HandlebarsTest
    @DisplayName("should propagate block parameters to default block")
    void shouldpropagateblockparameterstodefaultblock() {
        expectTemplate("{{#with context as |me|}}{{#> dude}}{{me.value}}{{/dude}}{{/with}}")
                .withInput(mapOf("context", mapOf("value", "success")))
                .rendersTo("success");
    }

    @HandlebarsTest
    @DisplayName("should not use partial block if partial exists")
    void shouldnotusepartialblockifpartialexists() {
        expectTemplate("{{#> dude}}fail{{/dude}}")
                .withPartial("dude", "success")
                .rendersTo("success");
    }

    @HandlebarsTest
    @DisplayName("should render block from partial")
    void shouldrenderblockfrompartial() {
        expectTemplate("{{#> dude}}success{{/dude}}")
                .withPartial("dude", "{{> @partial-block }}")
                .rendersTo("success");
    }

    @HandlebarsTest
    @DisplayName("should be able to render the partial-block twice")
    void shouldbeabletorenderthepartialblocktwice() {
        expectTemplate("{{#> dude}}success{{/dude}}")
                .withPartial("dude", "{{> @partial-block }} {{> @partial-block }}")
                .rendersTo("success success");
    }

    @HandlebarsTest
    @DisplayName("should render block from partial with context")
    void shouldrenderblockfrompartialwithcontext() {
        expectTemplate("{{#> dude}}{{value}}{{/dude}}")
                .withPartial("dude", "{{#with context}}{{> @partial-block }}{{/with}}")
                .withInput(mapOf("context", mapOf("value", "success")))
                .rendersTo("success");
    }

    @HandlebarsTest
    @DisplayName("should be able to access the @data frame from a partial-block")
    void shouldbeabletoaccessthedataframefromapartialblock() {
        expectTemplate("{{#> dude}}in-block: {{@root/value}}{{/dude}}")
                .withPartial("dude", "<code>before-block: {{@root/value}} {{>   @partial-block }}</code>")
                .withInput(mapOf("value", "success"))
                .rendersTo("<code>before-block: success in-block: success</code>");
    }

    @HandlebarsTest
    @DisplayName("should allow the #each-helper to be used along with partial-blocks")
    void shouldallowtheeachhelpertobeusedalongwithpartialblocks() {
        expectTemplate("<template>{{#> list value}}value = {{.}}{{/list}}</template>")
                .withPartial("list", "<list>{{#each .}}<item>{{> @partial-block}}</item>{{/each}}</list>")
                .withInput(mapOf("value", List.of("a", "b", "c")))
                .rendersTo("<template><list><item>value = a</item><item>value = b</item><item>value ="
                        + " c</item></list></template>");
    }

    @HandlebarsTest
    @DisplayName("should render block from partial with context (twice)")
    void shouldrenderblockfrompartialwithcontexttwice() {
        expectTemplate("{{#> dude}}{{value}}{{/dude}}")
                .withPartial("dude", "{{#with context}}{{> @partial-block }} {{> @partial-block }}{{/with}}")
                .withInput(mapOf("context", mapOf("value", "success")))
                .rendersTo("success success");
    }

    @HandlebarsTest
    @DisplayName("should render block from partial with block params")
    void shouldrenderblockfrompartialwithblockparams() {
        expectTemplate("{{#with context as |me|}}{{#> dude}}{{me.value}}{{/dude}}{{/with}}")
                .withPartial("dude", "{{> @partial-block }}")
                .withInput(mapOf("context", mapOf("value", "success")))
                .rendersTo("success");
    }

    @HandlebarsTest
    @DisplayName("should render nested partial blocks")
    void shouldrendernestedpartialblocks() {
        expectTemplate("<template>{{#> outer}}{{value}}{{/outer}}</template>")
                .withPartial(
                        "outer",
                        "<outer>{{#> nested}}<outer-block>{{>" + " @partial-block}}</outer-block>{{/nested}}</outer>")
                .withPartial("nested", "<nested>{{> @partial-block}}</nested>")
                .withInput(mapOf("value", "success"))
                .rendersTo("<template><outer><nested><outer-block>success</outer-block></nested></outer></template>");
    }

    @HandlebarsTest
    @DisplayName("should render nested partial blocks at different nesting levels")
    void shouldrendernestedpartialblocksatdifferentnestinglevels() {
        expectTemplate("<template>{{#> outer}}{{value}}{{/outer}}</template>")
                .withPartial(
                        "outer",
                        "<outer>{{#> nested}}<outer-block>{{>" + " @partial-block}}</outer-block>{{/nested}}</outer>")
                .withPartial("nested", "<nested>{{> @partial-block}}</nested>")
                .withInput(mapOf("value", "success"))
                .rendersTo("<template><outer><nested><outer-block>success</outer-block></nested></outer></template>");
    }

    @HandlebarsTest
    @DisplayName("should render nested partial blocks at different nesting levels (twice)")
    void shouldrendernestedpartialblocksatdifferentnestinglevelstwice() {
        expectTemplate("<template>{{#> outer}}{{value}}{{/outer}}</template>")
                .withPartial(
                        "outer",
                        "<outer>{{#> nested}}<outer-block>{{> @partial-block}} {{>"
                                + " @partial-block}}</outer-block>{{/nested}}{{> @partial-block}}+{{>"
                                + " @partial-block}}</outer>")
                .withPartial("nested", "<nested>{{> @partial-block}}</nested>")
                .withInput(mapOf("value", "success"))
                .rendersTo("<template><outer><nested><outer-block>success"
                        + " success</outer-block></nested>success+success</outer></template>");
    }

    @HandlebarsTest
    @DisplayName("should render nested partial blocks (twice at each level)")
    void shouldrendernestedpartialblockstwiceateachlevel() {
        expectTemplate("<template>{{#> outer}}{{value}}{{/outer}}</template>")
                .withPartial(
                        "outer",
                        "<outer>{{#> nested}}<outer-block>{{> @partial-block}} {{>"
                                + " @partial-block}}</outer-block>{{/nested}}</outer>")
                .withPartial("nested", "<nested>{{> @partial-block}}{{> @partial-block}}</nested>")
                .withInput(mapOf("value", "success"))
                .rendersTo("<template><outer><nested><outer-block>success"
                        + " success</outer-block><outer-block>success"
                        + " success</outer-block></nested></outer></template>");
    }

    @HandlebarsTest
    @DisplayName("should define inline partials for template")
    void shoulddefineinlinepartialsfortemplate() {
        expectTemplate("{{#*inline \"myPartial\"}}success{{/inline}}{{> myPartial}}")
                .rendersTo("success");
    }

    @HandlebarsTest
    @DisplayName("should overwrite multiple partials in the same template")
    void shouldoverwritemultiplepartialsinthesametemplate() {
        expectTemplate("{{#*inline \"myPartial\"}}fail{{/inline}}{{#*inline"
                        + " \"myPartial\"}}success{{/inline}}{{> myPartial}}")
                .rendersTo("success");
    }

    @HandlebarsTest
    @DisplayName("should define inline partials for block")
    void shoulddefineinlinepartialsforblock() {
        expectTemplate("{{#with .}}{{#*inline \"myPartial\"}}success{{/inline}}{{> myPartial}}{{/with}}")
                // We don't have a global truthy context, so we need to use something
                .withInput(true)
                .rendersTo("success");

        assertThrows(
                TemplateException.class,
                () -> expectTemplate(
                                "{{#with .}}{{#*inline \"myPartial\"}}success{{/inline}}{{/with}}{{>" + " myPartial}}")
                        .rendersTo(""));
    }

    @HandlebarsTest
    @DisplayName("should override global partials")
    void shouldoverrideglobalpartials() {
        expectTemplate("{{#*inline \"myPartial\"}}success{{/inline}}{{> myPartial}}")
                .withPartial("myPartial", "fail")
                .rendersTo("success");
    }

    @HandlebarsTest
    @DisplayName("should override template partials")
    void shouldoverridetemplatepartials() {
        expectTemplate("{{#*inline \"myPartial\"}}fail{{/inline}}{{#with .}}{{#*inline"
                        + " \"myPartial\"}}success{{/inline}}{{> myPartial}}{{/with}}")
                // We don't have a global truthy context, so we need to use something
                .withInput(true)
                .rendersTo("success");
    }

    @HandlebarsTest
    @DisplayName("should override partials down the entire stack")
    void shouldoverridepartialsdowntheentirestack() {
        expectTemplate("{{#with .}}{{#*inline \"myPartial\"}}success{{/inline}}{{#with .}}{{#with .}}{{>"
                        + " myPartial}}{{/with}}{{/with}}{{/with}}")
                // We don't have a global truthy context, so we need to use something
                .withInput(true)
                .rendersTo("success");
    }

    @HandlebarsTest
    @DisplayName("should define inline partials for partial call")
    void shoulddefineinlinepartialsforpartialcall() {
        expectTemplate("{{#*inline \"myPartial\"}}success{{/inline}}{{> dude}}")
                .withPartial("dude", "{{> myPartial}}")
                .rendersTo("success");
    }

    @HandlebarsTest
    @DisplayName("should render the block of the caller instead of the default of @partial-block")
    void shouldrendertheblockofthecallerinsteadofthedefaultofpartialblock() {
        expectTemplate("{{#> card}}custom{{/card}} {{> card}}")
                .withPartial("card", "[{{#> @partial-block}}default{{/@partial-block}}]")
                .rendersTo("[custom] [default]");
    }

    @HandlebarsTest
    @DisplayName("should not render the enclosing partial block for a missing partial")
    void shouldnotrendertheenclosingpartialblockforamissingpartial() {
        var error = assertThrows(
                TemplateException.class,
                () -> expectTemplate("{{#> card}}body{{/card}}")
                        .withPartial("card", "{{> @partial-block}}{{> missing}}")
                        .rendersTo("body"));
        assertThat(error.getMessage()).contains("missing", "could not be found");
    }

    @HandlebarsTest
    @DisplayName("should not expose @partial-block to partials called after a partial block")
    void shouldnotexposepartialblocktopartialscalledafterapartialblock() {
        expectTemplate("{{#> card}}body{{/card}} {{> card}}")
                .withPartial("card", "{{#if @partial-block}}[{{> @partial-block}}]{{else}}none{{/if}}")
                .rendersTo("[body] none");
    }

    @HandlebarsTest
    @DisplayName("should render nothing on empty partial block")
    void shouldRenderNothingOnEmptyPartialBlock() {
        expectTemplate("{{#> missing}}{{/missing}}").rendersTo("");
    }

    @HandlebarsTest
    @DisplayName("should define inline partials in partial block call")
    void shoulddefineinlinepartialsinpartialblockcall() {
        expectTemplate("{{#> dude}}{{#*inline \"myPartial\"}}success{{/inline}}{{/dude}}")
                .withPartial("dude", "{{> myPartial}}")
                .rendersTo("success");
    }

    @HandlebarsTest
    @DisplayName("should not leak inline partials of a partial block into later partials")
    void shouldnotleakinlinepartialsofapartialblockintolaterpartials() {
        expectTemplate("{{#> layout}}{{#*inline \"nav\"}}custom{{/inline}}{{/layout}} {{#> layout}}{{/layout}}")
                .withPartial("layout", "[{{#> nav}}default{{/nav}}]")
                .rendersTo("[custom] [default]");
    }

    @HandlebarsTest
    @DisplayName("should restore the inline partial that a partial block overrides")
    void shouldrestoretheinlinepartialthatapartialblockoverrides() {
        expectTemplate("{{#*inline \"nav\"}}outer{{/inline}}"
                        + "{{#> layout}}{{#*inline \"nav\"}}inner{{/inline}}{{/layout}} {{> nav}}")
                .withPartial("layout", "[{{> nav}}]")
                .rendersTo("[inner] outer");
    }

    @HandlebarsTest
    @DisplayName("should render nested inline partials")
    void shouldrendernestedinlinepartials() {
        expectTemplate("{{#*inline"
                        + " \"outer\"}}{{#>inner}}<outer-block>{{>@partial-block}}</outer-block>{{/inner}}{{/inline}}{{#*inline"
                        + " \"inner\"}}<inner>{{>@partial-block}}</inner>{{/inline}}"
                        + "{{#>outer}}{{value}}{{/outer}}")
                .withInput(mapOf("value", "success"))
                .rendersTo("<inner><outer-block>success</outer-block></inner>");
    }

    @HandlebarsTest
    @DisplayName("should render nested inline partials with partial-blocks on different nesting levels")
    void shouldrendernestedinlinepartialswithpartialblocksondifferentnestinglevels() {
        expectTemplate("{{#*inline"
                        + " \"outer\"}}{{#>inner}}<outer-block>{{>@partial-block}}</outer-block>{{/inner}}{{>@partial-block}}{{/inline}}{{#*inline"
                        + " \"inner\"}}<inner>{{>@partial-block}}</inner>{{/inline}}"
                        + "{{#>outer}}{{value}}{{/outer}}")
                .withInput(mapOf("value", "success"))
                .rendersTo("<inner><outer-block>success</outer-block></inner>success");
    }

    @HandlebarsTest
    @DisplayName("should render nested inline partials (twice at each level)")
    void shouldrendernestedinlinepartialstwiceateachlevel() {
        expectTemplate("{{#*inline \"outer\"}}{{#>inner}}<outer-block>{{>@partial-block}}"
                        + " {{>@partial-block}}</outer-block>{{/inner}}{{/inline}}{{#*inline"
                        + " \"inner\"}}<inner>{{>@partial-block}}{{>@partial-block}}</inner>{{/inline}}"
                        + "{{#>outer}}{{value}}{{/outer}}")
                .withInput(mapOf("value", "success"))
                .rendersTo("<inner><outer-block>success success</outer-block><outer-block>success"
                        + " success</outer-block></inner>");
    }

    @HandlebarsTest
    @DisplayName("indented partials")
    void indentedpartials() {
        expectTemplate("Dudes:\n{{#dudes}}\n  {{>dude}}\n{{/dudes}}")
                .withInput(mapOf(
                        "dudes",
                        List.of(
                                mapOf("name", "Yehuda", "url", "http://yehuda"),
                                mapOf("name", "Alan", "url", "http://alan"))))
                .withPartial("dude", "{{name}}\n")
                .rendersTo("Dudes:\n  Yehuda\n  Alan\n");
    }

    @HandlebarsTest
    @DisplayName("nested indented partials")
    void nestedindentedpartials() {
        expectTemplate("Dudes:\n{{#dudes}}\n  {{>dude}}\n{{/dudes}}")
                .withInput(mapOf(
                        "dudes",
                        List.of(
                                mapOf("name", "Yehuda", "url", "http://yehuda"),
                                mapOf("name", "Alan", "url", "http://alan"))))
                .withPartial("dude", "{{name}}\n {{> url}}")
                .withPartial("url", "{{url}}!\n")
                .rendersTo("Dudes:\n  Yehuda\n   http://yehuda!\n  Alan\n   http://alan!\n");
    }

    @HandlebarsTest
    @DisplayName("prevent nested indented partials")
    void preventnestedindentedpartials() {
        expectTemplate("Dudes:\n{{#dudes}}\n  {{>dude}}\n{{/dudes}}")
                .withInput(mapOf(
                        "dudes",
                        List.of(
                                mapOf("name", "Yehuda", "url", "http://yehuda"),
                                mapOf("name", "Alan", "url", "http://alan"))))
                .withPartial("dude", "{{name}}\n {{> url}}")
                .withPartial("url", "{{url}}!\n")
                .withOption(CompilerOption.PREVENT_INDENT)
                .rendersTo("Dudes:\n  Yehuda\n http://yehuda!\n  Alan\n http://alan!\n");
    }

    @HandlebarsTest
    @DisplayName("indented partials with a loop")
    void indentedPartialsWithLoop() {
        expectTemplate("services:\n  {{> services}}\nend\n")
                .withInput(mapOf("services", List.of("web", "db", "cache")))
                .withPartial("services", "{{#each services}}\n- {{this}}\n{{/each}}\n")
                .rendersTo("services:\n  - web\n  - db\n  - cache\nend\n");
    }

    @HandlebarsTest
    @DisplayName("indented partials with text after a block")
    void indentedPartialsWithTextAfterBlock() {
        expectTemplate("def f():\n    {{> body}}\n")
                .withInput(mapOf("debug", true))
                .withPartial("body", "{{#if debug}}\nlog()\n{{/if}}\nreturn 1\n")
                .rendersTo("def f():\n    log()\n    return 1\n");
    }

    @HandlebarsTest
    @DisplayName("indented partials ending with an empty block")
    void indentedPartialsEndingWithEmptyBlock() {
        expectTemplate("  {{> p}}\nend\n")
                .withInput(mapOf("more", false))
                .withPartial("p", "one\n{{#if more}}\ntwo\n{{/if}}\n")
                .rendersTo("  one\nend\n");
    }

    @HandlebarsTest
    @DisplayName("indented partials with nested blocks")
    void indentedPartialsWithNestedBlocks() {
        expectTemplate("  {{> rows}}\nend\n")
                .withInput(mapOf("rows", List.of(mapOf("id", 1, "on", true), mapOf("id", 2, "on", false))))
                .withPartial(
                        "rows", "{{#each rows}}\n{{#if on}}\n{{id}}\n{{on}}\n{{else}}\n\noff\n{{/if}}\n{{/each}}\n")
                .rendersTo("  1\n  true\n  \n  off\nend\n");
    }

    @HandlebarsTest
    @DisplayName("indented partials with CRLF and without a final line break")
    void indentedPartialsWithCrLf() {
        expectTemplate("  {{> p}}\r\nend")
                .withInput(mapOf("items", List.of("a", "b")))
                .withPartial("p", "{{#each items}}\r\n- {{this}}\r\n{{/each}}\r\nlast")
                .rendersTo("  - a\r\n  - b\r\n  lastend");
    }

    @HandlebarsTest
    @DisplayName("indented partials calling partials without indentation")
    void indentedPartialsCallingUnindentedPartials() {
        expectTemplate("  {{> list}}\nend\n")
                .withInput(mapOf("items", List.of("a", "b")))
                .withPartial("list", "{{#each items}}\n{{> item}}\n{{/each}}\nlast\n")
                .withPartial("item", "- id: {{this}}\n  ok: true\n")
                .rendersTo("  - id: a\n    ok: true\n  - id: b\n    ok: true\n  last\nend\n");

        expectTemplate("  {{> page}}\nend\n")
                .withInput(mapOf("items", List.of("a", "b")))
                .withPartial(
                        "page",
                        "{{#*inline \"row\"}}\n- {{this}}\n  ok\n{{/inline}}\n{{#each items}}\n{{> row}}\n{{/each}}\n")
                .rendersTo("  - a\n    ok\n  - b\n    ok\nend\n");
    }

    @HandlebarsTest
    @DisplayName("preserves trailing static text")
    void shouldNotDropTrailingStaticText() {
        expectTemplate("text\n").rendersTo("text\n");
        expectTemplate("  {{> partial}}\n").withPartial("partial", "text\n").rendersTo("  text\n");

        var text = "text\n".getBytes(UTF_8);
        try (var session = Handlebars.builder().build().newSession()) {
            var context = (RenderContext) session;
            context.writeStatic(text, RenderContext.lineEnds(text), "  ".getBytes(UTF_8), true);
            assertThat(context.buffer().toString()).isEqualTo("text\n");
        }
    }

    @HandlebarsTest
    @DisplayName("indented partials calling indented partials")
    void indentedPartialsCallingIndentedPartials() {
        expectTemplate("  {{> list}}\nend\n")
                .withInput(mapOf("items", List.of("a", "b")))
                .withPartial("list", "{{#each items}}\n- {{this}}\n  {{> details}}\n{{/each}}\n  {{> details}}\nlast\n")
                .withPartial("details", "x: 1\ny: 2\n")
                .rendersTo("  - a\n    x: 1\n    y: 2\n  - b\n    x: 1\n    y: 2\n    x: 1\n    y: 2\n  last\nend\n");

        expectTemplate("root:\n  {{> page}}\nend\n")
                .withPartial("page", "{{> service}}\nlast\n")
                .withPartial("service", "service:\n    {{> ports}}\n    tls: true\n")
                .withPartial("ports", "http: 80\nhttps: 443\n")
                .rendersTo("root:\n  service:\n      http: 80\n      https: 443\n      tls: true\n  last\nend\n");
    }

    @HandlebarsTest
    @DisplayName("indented partials with a partial block")
    void indentedPartialsWithPartialBlock() {
        expectTemplate("  {{> page}}\nend\n")
                .withInput(mapOf("items", List.of("a", "b")))
                .withPartial("page", "{{#> layout}}\n{{#each items}}\n{{this}}\n{{/each}}\n{{/layout}}\nlast\n")
                .withPartial("layout", "open\n{{> @partial-block}}\nclose\n")
                .rendersTo("  open\n  a\n  b\n  close\n  last\nend\n");
    }

    @HandlebarsTest
    @DisplayName("prevent indented partials with a loop")
    void preventIndentedPartialsWithLoop() {
        expectTemplate("  {{> p}}\nend\n")
                .withInput(mapOf("items", List.of("a", "b")))
                .withPartial("p", "{{#each items}}\n- {{this}}\n{{/each}}\nlast\n")
                .withOption(CompilerOption.PREVENT_INDENT)
                .rendersTo("  - a\n- b\nlast\nend\n");
    }

    /** Unlike handlebars.js, the Mustache specification does not indent the line breaks of a value. */
    @HandlebarsTest
    @DisplayName("indented partials do not indent the lines of a value")
    void indentedPartialsWithMultilineValue() {
        expectTemplate("  {{> p}}\nend\n")
                .withInput(mapOf("items", List.of("a\nb\n", "c\n")))
                .withPartial("p", "{{#each items}}\n{{{this}}}|\n{{/each}}\n")
                .rendersTo("  a\nb\n|\n  c\n|\nend\n");
    }

    @HandlebarsTest
    @DisplayName("indented partials with Mustache blocks")
    void indentedPartialsWithMustacheBlocks() {
        expectTemplate("  {{<parent}}{{$block}}\none\ntwo\n{{/block}}{{/parent}}\nend\n")
                .withPartial("parent", "Hi,\n  {{$block}}{{/block}}\nafter\n")
                .rendersTo("  Hi,\n    one\n    two\n  after\nend\n");
    }

    @HandlebarsTest
    @DisplayName("indented Mustache blocks with partials")
    void indentedMustacheBlocksWithPartials() {
        expectTemplate("  {{$block}}\n  {{> item}}\n  {{name}}\n  last\n  {{/block}}\nend\n")
                .withInput(mapOf("name", "c"))
                .withPartial("item", "a\nb\n")
                .rendersTo("  a\n  b\n  c\n  last\nend\n");
        expectTemplate("  {{$block}}\none\n{{> empty}}\n{{$nested}}{{/nested}}\ntwo\n  {{/block}}\nend\n")
                .withPartial("empty", "")
                .rendersTo("  one\n  two\nend\n");
    }

    @HandlebarsTest
    @DisplayName("validate *inline usage")
    void validateInlineUsage() {
        assertThat(assertThrows(
                        TemplateException.class,
                        () -> expectTemplate("{{#*inline}}success{{/inline}}").rendersTo("")))
                .hasMessageContaining("'#inline' requires exactly one argument");
        assertThat(assertThrows(
                        TemplateException.class,
                        () -> expectTemplate("{{#*inline reference}}success{{/inline}}")
                                .rendersTo("")))
                .hasMessageContaining("'#inline' requires a string literal as a partial name");
    }

    @HandlebarsTest
    @DisplayName("*inline partial overrides real partial")
    void inlinePartialOverridesRealPartial() {
        expectTemplate("{{#*inline \"myPartial\"}}before{{/inline}}{{> myPartial}}")
                .withPartial("myPartial", "real")
                .rendersTo("before");

        expectTemplate("{{> myPartial}}{{#*inline \"myPartial\"}}after{{/inline}}")
                .withPartial("myPartial", "real")
                .rendersTo("after");
    }
}
