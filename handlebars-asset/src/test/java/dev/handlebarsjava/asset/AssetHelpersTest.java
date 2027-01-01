/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.asset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.handlebarsjava.runtime.RuntimeHandlebars;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class AssetHelpersTest {
    private static String render(AssetResolver resolver, String template, Map<String, ?> model) {
        var handlebars = RuntimeHandlebars.builder()
                .withHelpers(new AssetHelpers(resolver))
                .build();
        return handlebars.render(handlebars.getInlineTemplate(template), model);
    }

    @Test
    void rendersAllHelpersWithEscapedAttributes() {
        AssetResolver resolver = path -> Optional.of(
                new Asset("main&\"<>.js", List.of("style&\"<>.css"), List.of("chunk&\"<>.js"), "sha&\"<>", true));
        String template = """
                {{asset "main.js"}}|{{asset-css "main.js" nonce=n crossorigin=c media=m}}|\
                {{asset-js "main.js" nonce=n crossorigin=c defer=true async=true}}|\
                {{asset-tags "main.js" nonce=n crossorigin=c media=m preload=false}}
                """;
        String escaped = "&amp;&quot;&lt;&gt;";
        String common = " nonce=\"n" + escaped + "\" crossorigin=\"c" + escaped + "\"";
        String css =
                "<link rel=\"stylesheet\" href=\"style" + escaped + ".css\"" + common + " media=\"m" + escaped + "\">";
        String script =
                "<script type=\"module\" src=\"main" + escaped + ".js\"" + common + " integrity=\"sha" + escaped + "\"";
        assertThat(render(resolver, template, Map.of("n", "n&\"<>", "c", "c&\"<>", "m", "m&\"<>")))
                .isEqualTo("main&amp;&quot;&lt;&gt;.js|" + css
                        + "|<link rel=\"modulepreload\" href=\"chunk" + escaped + ".js\"" + common + ">"
                        + script + " async></script>|" + css + script + "></script>\n");
    }

    @Test
    void stylesheetAssetsIntegrityFallbackAndBase() {
        AssetResolver resolver = path -> path.equals("style")
                ? Optional.of(new Asset("app.css", List.of(), List.of(), "hash", false))
                : Optional.empty();
        assertThat(render(resolver, "{{asset-tags \"style\" base=\"/static/\"}}", Map.of()))
                .isEqualTo("<link rel=\"stylesheet\" href=\"/static/app.css\" integrity=\"hash\">");
        assertThat(render(resolver, "{{asset \"missing\" fallback=\"other.js\" base=\"/static\"}}", Map.of()))
                .isEqualTo("/static/other.js");
        assertThatThrownBy(() -> render(resolver, "{{asset \"missing\"}}", Map.of()))
                .hasMessageContaining("Asset not found: missing");
    }

    @Test
    void preamblesReceiveOptionsAndCssHelperOmitsThem() {
        var resolver = AssetResolver.viteDevServer("http://localhost:5173")
                .reactRefresh(true)
                .build();
        String result = render(
                resolver, "{{asset-js \"src/main.ts\" nonce=n crossorigin=c}}", Map.of("n", "n&\"", "c", "anonymous"));
        assertThat(result)
                .contains("<script nonce=\"n&amp;&quot;\" type=\"module\">")
                .contains(
                        "<script nonce=\"n&amp;&quot;\" crossorigin=\"anonymous\" type=\"module\" src=\"http://localhost:5173/@vite/client\">")
                .contains("<script type=\"module\" src=\"http://localhost:5173/src/main.ts\" nonce=\"n&amp;&quot;\"");
        assertThat(render(resolver, "{{asset-css \"src/main.ts\"}}", Map.of())).isEmpty();
    }

    @Test
    void fallbackHandlesThrowingManifestsAndOpaqueAssetUrls() {
        var empty =
                AssetResolver.json(new ByteArrayInputStream("{}".getBytes(StandardCharsets.UTF_8)), json -> Map.of());
        assertThat(render(empty, "{{asset-js \"missing.js\" fallback=\"backup.js\"}}", Map.of()))
                .isEqualTo("<script src=\"backup.js\"></script>");
        AssetResolver opaque = path -> Optional.of(new Asset("/opaque", List.of(), List.of(), null, true));
        assertThat(render(opaque, "{{asset-js \"entry\"}}", Map.of()))
                .isEqualTo("<script type=\"module\" src=\"/opaque\"></script>");
        assertThat(render(opaque, "{{asset-css \"entry.css\"}}", Map.of()))
                .isEqualTo("<link rel=\"stylesheet\" href=\"/opaque\">");
    }

    @Test
    void basePrefixesAssociatedResourcesAndPreservesAbsoluteUrls() {
        AssetResolver resolver = path -> Optional.of(
                new Asset("https://cdn.example/main.js", List.of("style.css"), List.of("chunk.js"), null, false));
        assertThat(render(resolver, "{{asset-tags \"main.js\" base=\"/static\"}}", Map.of()))
                .isEqualTo("<link rel=\"stylesheet\" href=\"/static/style.css\">"
                        + "<link rel=\"modulepreload\" href=\"/static/chunk.js\">"
                        + "<script src=\"https://cdn.example/main.js\"></script>");
    }

    @Test
    void throwsManifestMissWhenNoFallbackAndDoesNotRenderNonScriptAssets() {
        var empty =
                AssetResolver.json(new ByteArrayInputStream("{}".getBytes(StandardCharsets.UTF_8)), json -> Map.of());
        assertThatThrownBy(() -> render(empty, "{{asset \"missing\"}}", Map.of()))
                .hasMessageContaining("Asset not found: missing");
        AssetResolver image = path -> Optional.of(new Asset("logo.svg", List.of(), List.of(), null, false));
        assertThat(render(image, "{{asset-tags \"logo.svg\"}}", Map.of())).isEmpty();
    }

    @Test
    void preamblesArePreservedWithoutOptionsAndInvalidTagsAreRejected() {
        AssetResolver resolver = new AssetResolver() {
            @Override
            public Optional<Asset> resolve(String path) {
                return Optional.of(new Asset("main.js", List.of(), List.of(), null, false));
            }

            @Override
            public List<String> preambleTags() {
                return List.of("not a tag");
            }
        };
        assertThat(render(resolver, "{{asset-js \"main.js\"}}", Map.of()))
                .isEqualTo("not a tag<script src=\"main.js\"></script>");
        assertThatThrownBy(() -> render(resolver, "{{asset-js \"main.js\" nonce=\"abc\"}}", Map.of()))
                .hasMessageContaining("Preamble must start with an HTML tag");
    }

    @Test
    void devPreamblesAreOnlyEmittedForScriptsOrEnabledPreloads() {
        var dev = AssetResolver.viteDevServer("http://localhost:5173").build();
        assertThat(render(dev, "{{asset-tags \"src/styles.css\"}}", Map.of()))
                .isEqualTo("<link rel=\"stylesheet\" href=\"http://localhost:5173/src/styles.css\">");
        assertThat(render(dev, "{{asset-tags \"src/logo.svg\"}}", Map.of())).isEmpty();
        assertThat(render(dev, "{{asset-js \"src/styles.css\"}}", Map.of())).isEmpty();

        AssetResolver stylesheetWithPreloads = new AssetResolver() {
            @Override
            public Optional<Asset> resolve(String path) {
                return Optional.of(new Asset("main.css", List.of(), List.of("chunk.js"), null, false));
            }

            @Override
            public List<String> preambleTags() {
                return List.of("<script src=\"client.js\"></script>");
            }
        };
        assertThat(render(stylesheetWithPreloads, "{{asset-tags \"main.css\"}}", Map.of()))
                .isEqualTo("<script src=\"client.js\"></script><link rel=\"stylesheet\" href=\"main.css\">"
                        + "<link rel=\"modulepreload\" href=\"chunk.js\">");
        assertThat(render(stylesheetWithPreloads, "{{asset-tags \"main.css\" preload=false}}", Map.of()))
                .isEqualTo("<link rel=\"stylesheet\" href=\"main.css\">");
        assertThat(render(stylesheetWithPreloads, "{{asset-tags \"main.css\" preamble=false}}", Map.of()))
                .isEqualTo("<link rel=\"stylesheet\" href=\"main.css\">"
                        + "<link rel=\"modulepreload\" href=\"chunk.js\">");
    }

    @Test
    void preambleCanBeDisabledForIndividualEntriesIncludingCompositeResolvers() {
        var dev = AssetResolver.viteDevServer("http://localhost:5173").build();
        var resolver = AssetResolver.composite(dev, AssetResolver.passthrough("/static"));
        String result = render(
                resolver,
                "{{asset-js \"main.ts\"}}{{asset-js \"analytics.ts\" preamble=false}}"
                        + "{{asset-tags \"extra.ts\" preamble=false}}",
                Map.of());
        assertThat(result)
                .isEqualTo("<script type=\"module\" src=\"http://localhost:5173/@vite/client\"></script>"
                        + "<script type=\"module\" src=\"http://localhost:5173/main.ts\"></script>"
                        + "<script type=\"module\" src=\"http://localhost:5173/analytics.ts\"></script>"
                        + "<script type=\"module\" src=\"http://localhost:5173/extra.ts\"></script>");
    }

    @Test
    void nullPathsUseFallbackWithoutInvokingResolver() {
        AssetResolver resolver = path -> {
            throw new AssertionError("resolver should not be called");
        };
        assertThat(render(resolver, "{{asset missing fallback=\"/backup.css\"}}", Map.of()))
                .isEqualTo("/backup.css");
        assertThat(render(resolver, "{{asset-tags missing fallback=\"/backup.css\"}}", Map.of()))
                .isEqualTo("<link rel=\"stylesheet\" href=\"/backup.css\">");
        assertThat(render(resolver, "{{asset-js missing fallback=\"backup.MJS?v=1\"}}", Map.of()))
                .isEqualTo("<script type=\"module\" src=\"backup.MJS?v=1\"></script>");
        assertThatThrownBy(() -> render(resolver, "{{asset missing}}", Map.of()))
                .hasMessageContaining("Asset not found: null");
    }

    @Test
    void fallbackMjsIsAModuleAndClassicScriptsCanStillDefer() {
        AssetResolver missing = path -> Optional.empty();
        assertThat(render(missing, "{{asset-js \"missing\" fallback=\"backup.mjs\" defer=true async=true}}", Map.of()))
                .isEqualTo("<script type=\"module\" src=\"backup.mjs\" async></script>");
        assertThat(render(missing, "{{asset-js \"missing\" fallback=\"backup.js\" defer=true}}", Map.of()))
                .isEqualTo("<script src=\"backup.js\" defer></script>");
    }

    @Test
    void preamblesAcceptLeadingWhitespaceAndCrossoriginOnlyOnExternalScripts() {
        AssetResolver resolver = new AssetResolver() {
            @Override
            public Optional<Asset> resolve(String path) {
                return Optional.of(new Asset("main.js", List.of(), List.of(), null, false));
            }

            @Override
            public List<String> preambleTags() {
                return List.of(
                        "\n  <script data-example=\"src='fake'\">console.log('src=foo')</script>",
                        " <SCRIPT data-text=\"a > b\" SRC = 'client.js'></SCRIPT>",
                        " <link rel=\"preload\" href=\"x\">");
            }
        };
        assertThat(render(resolver, "{{asset-js \"main.js\" nonce=\"abc\" crossorigin=\"anonymous\"}}", Map.of()))
                .isEqualTo("<script nonce=\"abc\" data-example=\"src='fake'\">console.log('src=foo')</script>"
                        + "<SCRIPT nonce=\"abc\" crossorigin=\"anonymous\" data-text=\"a > b\" SRC = 'client.js'></SCRIPT>"
                        + "<link nonce=\"abc\" crossorigin=\"anonymous\" rel=\"preload\" href=\"x\">"
                        + "<script src=\"main.js\" nonce=\"abc\" crossorigin=\"anonymous\"></script>");
    }

    @Test
    void preambleScriptAttributesRecognizeUnquotedAndBooleanAttributes() {
        AssetResolver resolver = new AssetResolver() {
            @Override
            public Optional<Asset> resolve(String path) {
                return Optional.of(new Asset("main.js", List.of(), List.of(), null, false));
            }

            @Override
            public List<String> preambleTags() {
                return List.of(
                        "<script defer data-mode=dev src=client.js></script>",
                        "<script data-mode=dev>inline()</script>",
                        "<script src>inline()</script>",
                        "<script data-src=client.js>inline()</script>");
            }
        };
        assertThat(render(resolver, "{{asset-js \"main.js\" crossorigin=\"anonymous\"}}", Map.of()))
                .isEqualTo("<script crossorigin=\"anonymous\" defer data-mode=dev src=client.js></script>"
                        + "<script data-mode=dev>inline()</script>"
                        + "<script src>inline()</script>"
                        + "<script data-src=client.js>inline()</script>"
                        + "<script src=\"main.js\" crossorigin=\"anonymous\"></script>");
    }

    @Test
    void preambleScriptAttributesDistinguishSrcFromOtherAttributes() {
        AssetResolver resolver = new AssetResolver() {
            @Override
            public Optional<Asset> resolve(String path) {
                return Optional.of(new Asset("main.js", List.of(), List.of(), null, false));
            }

            @Override
            public List<String> preambleTags() {
                return List.of(
                        "<script srcset='not-src' src = \"client.js\"></script>",
                        "<script data-value='src=not-an-attribute' SRC='client.js'></script>",
                        "<script srcset=client.js></script>",
                        "<script data-value=https://example.test/script.js></script>",
                        "<script data-empty='' src=''></script>",
                        "<script data-mode =  'dev' src='client.js'></script>",
                        "<script async/>",
                        "<script/>");
            }
        };
        assertThat(render(resolver, "{{asset-js \"main.js\" crossorigin=\"anonymous\"}}", Map.of()))
                .isEqualTo("<script crossorigin=\"anonymous\" srcset='not-src' src = \"client.js\"></script>"
                        + "<script crossorigin=\"anonymous\" data-value='src=not-an-attribute' SRC='client.js'></script>"
                        + "<script srcset=client.js></script>"
                        + "<script data-value=https://example.test/script.js></script>"
                        + "<script crossorigin=\"anonymous\" data-empty='' src=''></script>"
                        + "<script crossorigin=\"anonymous\" data-mode =  'dev' src='client.js'></script>"
                        + "<script async/>"
                        + "<script/>"
                        + "<script src=\"main.js\" crossorigin=\"anonymous\"></script>");
    }

    @Test
    void truncatedPreambleScriptAttributesDoNotReadPastTheEnd() {
        for (String tag : List.of(
                "<script",
                "<script ",
                "<script /",
                "<script =",
                "<script disabled",
                "<script src",
                "<script data=",
                "<script data=unquoted",
                "<script data=\"unterminated",
                "<script data='unterminated")) {
            AssetResolver resolver = new AssetResolver() {
                @Override
                public Optional<Asset> resolve(String path) {
                    return Optional.of(new Asset("main.js", List.of(), List.of(), null, false));
                }

                @Override
                public List<String> preambleTags() {
                    return List.of(tag);
                }
            };
            assertThat(render(resolver, "{{asset-js \"main.js\" crossorigin=\"anonymous\"}}", Map.of()))
                    .as(tag)
                    .isEqualTo(tag + "<script src=\"main.js\" crossorigin=\"anonymous\"></script>");
        }
    }

    @Test
    void nullPathFallbackSupportsClassicScriptsAndMissingCss() {
        AssetResolver resolver = path -> {
            throw new AssertionError("resolver should not be called");
        };
        assertThat(render(resolver, "{{asset-js missing fallback=\"backup.js\"}}", Map.of()))
                .isEqualTo("<script src=\"backup.js\"></script>");
        assertThat(render(resolver, "{{asset-css missing fallback=\"backup.css\"}}", Map.of()))
                .isEqualTo("<link rel=\"stylesheet\" href=\"backup.css\">");
    }

    @Test
    void helpersRejectTraversalInPassthroughFallbackAndCustomAssets() {
        var passthrough = AssetResolver.passthrough("/static");
        assertThatThrownBy(() -> render(passthrough, "{{asset-js path}}", Map.of("path", "../uploads/payload.js")))
                .hasMessageContaining("Unsafe asset path");
        AssetResolver missing = path -> Optional.empty();
        assertThatThrownBy(() -> render(
                        missing, "{{asset missing fallback=backup}}", Map.of("backup", "%252e%252e%252fpayload.js")))
                .hasMessageContaining("Unsafe asset path");
        for (var asset : List.of(
                new Asset("../payload.js", List.of(), List.of(), null, false),
                new Asset("main.js", List.of("../payload.css"), List.of(), null, false),
                new Asset("main.js", List.of(), List.of("../payload.js"), null, false))) {
            AssetResolver custom = path -> Optional.of(asset);
            assertThatThrownBy(() -> render(custom, "{{asset-tags \"main.js\"}}", Map.of()))
                    .hasMessageContaining("Unsafe asset path");
        }
    }
}
