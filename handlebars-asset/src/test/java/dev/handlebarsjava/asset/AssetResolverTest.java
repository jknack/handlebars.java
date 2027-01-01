/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.asset;

import static org.assertj.core.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

class AssetResolverTest {
    @SuppressWarnings("unchecked")
    private static final JsonDecoder DECODER = json -> JsonMapper.shared().readValue(json, Map.class);

    private static ByteArrayInputStream stream(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void viteCollectsTransitiveResourcesInDependencyOrderAndGuardsCycles() {
        String json = """
            {
              "src/main.ts": {"file":"assets/main.js","imports":["shared","other"],
                "dynamicImports":["lazy"],"css":["entry.css"]},
              "shared": {"file":"assets/shared.js","imports":["leaf","src/main.ts"],"css":["shared.css"]},
              "other": {"file":"assets/other.js","imports":["leaf"],"css":["shared.css","other.css"]},
              "leaf": {"file":"assets/leaf.js","css":["leaf.css"]},
              "lazy": {"file":"assets/lazy.js","css":["lazy.css"]},
              "logo.svg": {"file":"assets/logo.svg"}
            }
            """;
        var resolver = AssetResolver.vite(stream(json), DECODER)
                .baseUrl("https://cdn.example/assets/")
                .build();
        var asset = resolver.resolve("./src/main.ts").orElseThrow();
        assertThat(asset.path()).isEqualTo("https://cdn.example/assets/assets/main.js");
        assertThat(asset.css())
                .containsExactly(
                        "https://cdn.example/assets/leaf.css",
                        "https://cdn.example/assets/shared.css",
                        "https://cdn.example/assets/other.css",
                        "https://cdn.example/assets/entry.css");
        assertThat(asset.preloads())
                .containsExactly(
                        "https://cdn.example/assets/assets/leaf.js",
                        "https://cdn.example/assets/assets/shared.js",
                        "https://cdn.example/assets/assets/other.js");
        assertThat(asset.module()).isTrue();
        assertThat(resolver.resolve("/logo.svg").orElseThrow().module()).isFalse();
    }

    @Test
    void esbuildIndexesEntriesOutputsAndOnlyInternalStaticImports() {
        String json = """
            {"outputs":{
              "dist/main.js":{"entryPoint":"./src/main.ts","cssBundle":"dist/main.css","imports":[
                {"path":"dist/chunk.js","kind":"import-statement"},
                {"path":"./chunk.js","kind":"import-statement"},
                {"path":"dist/extensionless","kind":"import-statement"},
                {"path":"dist/lazy.js","kind":"dynamic-import"},
                {"path":"external.js","kind":"import-statement","external":true}]},
              "dist/chunk.js":{},"dist/lazy.js":{}
            }}
            """;
        var resolver = AssetResolver.esbuild(stream(json), DECODER)
                .outDir("./dist/")
                .baseUrl("/static/")
                .module(false)
                .build();
        var asset = resolver.resolve("/src/main.ts").orElseThrow();
        assertThat(asset.path()).isEqualTo("/static/main.js");
        assertThat(asset.css()).containsExactly("/static/main.css");
        assertThat(asset.preloads()).containsExactly("/static/chunk.js", "/static/extensionless");
        assertThat(asset.module()).isFalse();
        assertThat(resolver.resolve("dist/main.js")).contains(asset);
    }

    @Test
    void flatJsonSupportsIntegrityAndAbsoluteUrls() {
        var resolver =
                AssetResolver.json(stream("""
                {"a.js":"a-123.js","b.css":{"file":"https://cdn.example/b.css","integrity":"sha384-abc"}}
                """), DECODER).baseUrl("/assets").build();
        assertThat(resolver.resolve("/a.js").orElseThrow().path()).isEqualTo("/assets/a-123.js");
        var css = resolver.resolve("./b.css").orElseThrow();
        assertThat(css.path()).isEqualTo("https://cdn.example/b.css");
        assertThat(css.integrity()).isEqualTo("sha384-abc");
    }

    @Test
    void missingPoliciesAndComposites() {
        var first = AssetResolver.json(stream("{\"first\":\"1.js\"}"), DECODER).build();
        var second =
                AssetResolver.json(stream("{\"second\":\"2.js\"}"), DECODER).build();
        assertThatThrownBy(() -> first.resolve("missing")).isInstanceOf(java.util.NoSuchElementException.class);
        assertThat(AssetResolver.composite(first, second)
                        .resolve("second")
                        .orElseThrow()
                        .path())
                .isEqualTo("2.js");
        assertThat(AssetResolver.composite(first, second).resolve("missing")).isEmpty();
        var passthrough = AssetResolver.json(stream("{}"), DECODER)
                .baseUrl("/static/")
                .missingPolicy(MissingAssetPolicy.PASSTHROUGH)
                .build();
        assertThat(passthrough.resolve("./missing.js").orElseThrow().path()).isEqualTo("/static/missing.js");
        assertThat(AssetResolver.passthrough("https://example.test/")
                        .resolve("/a")
                        .orElseThrow()
                        .path())
                .isEqualTo("https://example.test/a");
    }

    @Test
    void devServerPreambleAndRefresh() {
        var dev = AssetResolver.viteDevServer("http://localhost:5173/")
                .reactRefresh(true)
                .build();
        var asset = dev.resolve("./src/main.ts").orElseThrow();
        assertThat(asset.path()).isEqualTo("http://localhost:5173/src/main.ts");
        assertThat(asset.module()).isTrue();
        assertThat(dev.preambleTags()).hasSize(2);
        assertThat(dev.preambleTags().get(0)).contains("http://localhost:5173/@react-refresh", "$RefreshReg$");
        assertThat(dev.preambleTags().get(1))
                .isEqualTo("<script type=\"module\" src=\"http://localhost:5173/@vite/client\"></script>");
        assertThatThrownBy(() -> AssetResolver.viteDevServer("javascript:alert(1)"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void checkedDecoderExceptionIsRethrownUnchanged() {
        IOException failure = new IOException("decoder failed");
        assertThatThrownBy(() -> AssetResolver.json(stream("{}"), json -> {
                            throw failure;
                        })
                        .build())
                .isSameAs(failure);
    }

    @Test
    void reloadsChangedFilesAndPropagatesFailures(@TempDir Path temp) throws IOException {
        Path file = temp.resolve("manifest.json");
        Files.writeString(file, "{\"main\":\"first.js\"}");
        var resolver = AssetResolver.json(file, DECODER).autoReload(true).build();
        var fixed = AssetResolver.json(file, DECODER).build();
        assertThat(resolver.resolve("main").orElseThrow().path()).isEqualTo("first.js");
        FileTime original = Files.getLastModifiedTime(file);
        Files.writeString(file, "{\"main\":\"second.js\"}");
        Files.setLastModifiedTime(file, FileTime.fromMillis(original.toMillis() + 5000));
        assertThat(resolver.resolve("main").orElseThrow().path()).isEqualTo("second.js");
        assertThat(fixed.resolve("main").orElseThrow().path()).isEqualTo("first.js");
        Files.delete(file);
        assertThatThrownBy(() -> resolver.resolve("main")).isInstanceOf(IOException.class);
    }

    @Test
    void classpathAndInvalidShapes() {
        var resolver =
                AssetResolver.jsonFromClasspath("/asset-manifest.json", DECODER).build();
        assertThat(resolver.resolve("main.js").orElseThrow().path()).isEqualTo("main.123.js");
        assertThatThrownBy(() -> AssetResolver.jsonFromClasspath("missing-manifest.json", DECODER))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AssetResolver.vite(stream("{\"x\":{\"file\":12}}"), DECODER)
                        .build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AssetResolver.json(stream("{}"), DECODER).autoReload(true))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void viteNormalizesImportNamesAndRejectsBrokenManifests() {
        var resolver = AssetResolver.vite(stream("""
                {"main.ts":{"file":"main.js","imports":["./chunk"]},
                 "chunk":{"file":"chunk.js","css":["dep.css"]}}
                """), DECODER);
        assertThat(resolver.resolve("main.ts").orElseThrow().preloads()).containsExactly("chunk.js");
        assertThat(resolver.resolve("main.ts").orElseThrow().css()).containsExactly("dep.css");

        assertInvalidVite("{\"main\":{\"file\":\"a.js\",\"imports\":[\"absent\"]}}", "Vite import not found");
        assertInvalidVite("{\"main\":{\"file\":\"a.js\",\"imports\":\"chunk\"}}", "imports must be a list");
        assertInvalidVite("{\"main\":{\"file\":\"a.js\",\"css\":[42]}}", "css must contain strings");
        assertInvalidVite("{\"main\":{\"css\":[]}}", "Missing string field: file");
        assertInvalidVite("{\"main\":false}", "Vite entry main must be an object");
    }

    private static void assertInvalidVite(String json, String message) {
        assertThatThrownBy(() -> AssetResolver.vite(stream(json), DECODER).build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(message);
    }

    @Test
    void esbuildDefaultsToModulesAndValidatesImports() {
        var resolver =
                AssetResolver.esbuild(stream("""
                {"outputs":{
                  "main.js":{"entryPoint":"src/main.js","imports":[{"kind":"import-statement","path":"./chunk.js"}]},
                  "image.svg":{},
                  "elsewhere/plain.css":{"entryPoint":"src/style.css"}
                }}
                """), DECODER).outDir("dist/").baseUrl("/");
        assertThat(resolver.resolve("src/main.js").orElseThrow().module()).isTrue();
        assertThat(resolver.resolve("src/main.js").orElseThrow().preloads()).containsExactly("/chunk.js");
        assertThat(resolver.resolve("image.svg").orElseThrow().module()).isFalse();
        assertThat(resolver.resolve("src/style.css").orElseThrow().path()).isEqualTo("/elsewhere/plain.css");

        assertThatThrownBy(() -> AssetResolver.esbuild(stream("{\"outputs\":{\"main.js\":{\"imports\":{}}}}"), DECODER)
                        .build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("imports must be a list");
        assertThatThrownBy(() -> AssetResolver.esbuild(stream("{}"), DECODER).build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("esbuild outputs must be an object");
        assertThatThrownBy(() -> AssetResolver.esbuild(stream("{}"), json -> Map.of("outputs", Map.of(42, Map.of())))
                        .build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("output key must be a string");
    }

    @Test
    void fileAndClasspathFactoriesSupportBothManifestFormats(@TempDir Path temp) throws IOException {
        Path viteFile = temp.resolve("vite.json");
        Path esbuildFile = temp.resolve("esbuild.json");
        Files.writeString(viteFile, "{\"main.ts\":{\"file\":\"main.js\"}}");
        Files.writeString(esbuildFile, "{\"outputs\":{\"dist/main.js\":{\"entryPoint\":\"main.ts\"}}}");
        assertThat(AssetResolver.vite(viteFile, DECODER)
                        .resolve("main.ts")
                        .orElseThrow()
                        .path())
                .isEqualTo("main.js");
        assertThat(AssetResolver.esbuild(esbuildFile, DECODER)
                        .outDir("dist")
                        .resolve("main.ts")
                        .orElseThrow()
                        .path())
                .isEqualTo("main.js");
        assertThat(AssetResolver.viteFromClasspath("vite-manifest.json", DECODER)
                        .resolve("main.ts")
                        .orElseThrow()
                        .path())
                .isEqualTo("main.js");
        assertThat(AssetResolver.esbuildFromClasspath("esbuild-metafile.json", DECODER)
                        .resolve("main.ts")
                        .orElseThrow()
                        .path())
                .isEqualTo("dist/main.js");
    }

    @Test
    void classpathFallsBackToModuleClassLoader() {
        Thread thread = Thread.currentThread();
        ClassLoader original = thread.getContextClassLoader();
        try {
            thread.setContextClassLoader(null);
            assertThat(AssetResolver.jsonFromClasspath("asset-manifest.json", DECODER)
                            .resolve("main.js")
                            .orElseThrow()
                            .path())
                    .isEqualTo("main.123.js");
        } finally {
            thread.setContextClassLoader(original);
        }
    }

    @Test
    void streamReadErrorsAndDecoderNullArePropagated() {
        IOException error = new IOException("cannot read");
        InputStream broken = new InputStream() {
            @Override
            public int read() throws IOException {
                throw error;
            }
        };
        assertThatThrownBy(() -> AssetResolver.json(broken, DECODER)).isSameAs(error);
        assertThatThrownBy(() -> AssetResolver.json(stream("{}"), json -> null).build())
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("JSON decoder returned null");
    }

    @Test
    void builderReconfiguresItsCachedResolverWithoutChangingBuiltInstances() {
        var builder =
                AssetResolver.json(stream("{\"app\":\"app.js\"}"), DECODER).autoReload(false);
        var snapshot = builder.baseUrl("/one").build();
        assertThat(builder.resolve("app").orElseThrow().path()).isEqualTo("/one/app.js");
        builder.baseUrl("/two").missingPolicy(MissingAssetPolicy.PASSTHROUGH);
        assertThat(builder.resolve("app").orElseThrow().path()).isEqualTo("/two/app.js");
        assertThat(builder.resolve("other").orElseThrow().path()).isEqualTo("/two/other");
        assertThat(snapshot.resolve("app").orElseThrow().path()).isEqualTo("/one/app.js");
    }

    @Test
    void devServerValidatesOriginAndHandlesDifferentAssetExtensions() {
        for (String invalid : List.of(
                "ftp://localhost",
                "http:///missing-host",
                "http://localhost/?query=1",
                "http://localhost/#fragment",
                "http://user@localhost")) {
            assertThatThrownBy(() -> AssetResolver.viteDevServer(invalid))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Vite origin");
        }
        var dev = AssetResolver.viteDevServer("https://localhost:5173");
        assertThat(dev.preambleTags()).hasSize(1);
        for (String path : List.of("a.mjs", "a.mts", "a.tsx", "a.jsx", "a.js?v=1#x", "a.ts#x")) {
            assertThat(dev.resolve(path).orElseThrow().module()).as(path).isTrue();
        }
        assertThat(dev.resolve("a.cjs").orElseThrow().module()).isFalse();
        assertThat(dev.resolve("a.css").orElseThrow().module()).isFalse();
        assertThat(dev.resolve("logo.svg").orElseThrow().module()).isFalse();
    }

    @Test
    void compositeCollectsUniquePreamblesAndContinuesPastEmptyResults() {
        AssetResolver empty = path -> Optional.empty();
        var dev = AssetResolver.viteDevServer("http://localhost:5173").build();
        var composite = AssetResolver.composite(empty, dev, dev);
        assertThat(composite.resolve("main.ts").orElseThrow().path()).isEqualTo("http://localhost:5173/main.ts");
        assertThat(composite.preambleTags()).containsExactlyElementsOf(dev.preambleTags());
    }

    @Test
    void missingAssetsUsePublicExceptionAndNullPassthroughBaseFailsImmediately() {
        var resolver = AssetResolver.json(stream("{}"), DECODER).build();
        assertThatThrownBy(() -> resolver.resolve("missing"))
                .isInstanceOf(AssetNotFoundException.class)
                .isInstanceOf(java.util.NoSuchElementException.class)
                .hasMessage("Asset not found: missing");
        AssetResolver custom = path -> {
            throw new AssetNotFoundException(path);
        };
        assertThat(AssetResolver.composite(custom, AssetResolver.passthrough("/static"))
                        .resolve("main.js")
                        .orElseThrow()
                        .path())
                .isEqualTo("/static/main.js");
        assertThatThrownBy(() -> AssetResolver.passthrough(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("baseUrl");
    }

    @Test
    void acceptsJacksonMethodReferencesForEveryManifestSource(@TempDir Path temp) throws IOException {
        var mapper = JsonMapper.shared();
        String vite = "{\"main.ts\":{\"file\":\"main.js\"}}";
        String esbuild = "{\"outputs\":{\"dist/main.js\":{\"entryPoint\":\"main.ts\"}}}";
        String json = "{\"main.js\":\"main.123.js\"}";
        Path viteFile = temp.resolve("vite.json");
        Path esbuildFile = temp.resolve("esbuild.json");
        Path jsonFile = temp.resolve("assets.json");
        Files.writeString(viteFile, vite);
        Files.writeString(esbuildFile, esbuild);
        Files.writeString(jsonFile, json);

        assertThat(AssetResolver.vite(viteFile, mapper::readValue)
                        .resolve("main.ts")
                        .orElseThrow()
                        .path())
                .isEqualTo("main.js");
        assertThat(AssetResolver.vite(stream(vite), mapper::readValue)
                        .resolve("main.ts")
                        .orElseThrow()
                        .path())
                .isEqualTo("main.js");
        assertThat(AssetResolver.viteFromClasspath("vite-manifest.json", mapper::readValue)
                        .resolve("main.ts")
                        .orElseThrow()
                        .path())
                .isEqualTo("main.js");
        assertThat(AssetResolver.esbuild(esbuildFile, mapper::readValue)
                        .resolve("main.ts")
                        .orElseThrow()
                        .path())
                .isEqualTo("dist/main.js");
        assertThat(AssetResolver.esbuild(stream(esbuild), mapper::readValue)
                        .resolve("main.ts")
                        .orElseThrow()
                        .path())
                .isEqualTo("dist/main.js");
        assertThat(AssetResolver.esbuildFromClasspath("esbuild-metafile.json", mapper::readValue)
                        .resolve("main.ts")
                        .orElseThrow()
                        .path())
                .isEqualTo("dist/main.js");
        assertThat(AssetResolver.json(jsonFile, mapper::readValue)
                        .resolve("main.js")
                        .orElseThrow()
                        .path())
                .isEqualTo("main.123.js");
        assertThat(AssetResolver.json(stream(json), mapper::readValue)
                        .resolve("main.js")
                        .orElseThrow()
                        .path())
                .isEqualTo("main.123.js");
        assertThat(AssetResolver.jsonFromClasspath("asset-manifest.json", mapper::readValue)
                        .resolve("main.js")
                        .orElseThrow()
                        .path())
                .isEqualTo("main.123.js");
    }

    @Test
    void classDecoderReceivesMapClassAndPropagatesCheckedExceptions() {
        IOException failure = new IOException("decoder failed");
        assertThatThrownBy(() -> AssetResolver.json(stream("{}"), (json, type) -> {
                            assertThat(type).isEqualTo(Map.class);
                            throw failure;
                        })
                        .build())
                .isSameAs(failure);
        assertThatThrownBy(() -> AssetResolver.json(stream("{}"), (JsonMapDecoder) null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("decoder");
    }

    @Test
    void passthroughAndDevResolversRejectTraversalAndAbsoluteLogicalPaths() {
        var fallback = AssetResolver.json(stream("{}"), DECODER)
                .baseUrl("/static")
                .missingPolicy(MissingAssetPolicy.PASSTHROUGH)
                .build();
        var resolvers = List.of(
                AssetResolver.passthrough("/static"),
                fallback,
                AssetResolver.viteDevServer("http://localhost:5173").build());
        var unsafe = List.of(
                "../uploads/payload.js",
                "assets/../../payload.js",
                "assets\\..\\payload.js",
                "%2e%2e/payload.js",
                ".%2E%2fpayload.js",
                "%252e%252e%252fpayload.js",
                "%25%32%65%25%32%65%2fpayload.js",
                "%2e%2e%5cpayload.js",
                "..;ignored/payload.js",
                "%2e%2e%3bignored/payload.js",
                "http://example.test/payload.js",
                "//example.test/payload.js",
                "\\\\example.test\\payload.js",
                "%2f%2fexample.test/payload.js",
                "%68ttp%3a%2f%2fexample.test/payload.js",
                "java%73cript:payload",
                " \thttps://example.test/payload.js",
                "dir/.\n./payload.js");
        for (var resolver : resolvers) {
            for (String path : unsafe) {
                assertThatThrownBy(() -> resolver.resolve(path))
                        .as(path)
                        .isInstanceOf(IllegalArgumentException.class)
                        .hasMessageContaining("Unsafe asset path");
            }
        }
    }

    @Test
    void relativeAssetPathsKeepSafeNamesAndQueries() {
        var resolver = AssetResolver.passthrough("/static/");
        assertThat(resolver.resolve("./src/main.js").orElseThrow().path()).isEqualTo("/static/src/main.js");
        assertThat(resolver.resolve("/img/a%20b%2Epng").orElseThrow().path()).isEqualTo("/static/img/a%20b%2Epng");
        assertThat(resolver.resolve("vendor..min.js?next=../file#../fragment")
                        .orElseThrow()
                        .path())
                .isEqualTo("/static/vendor..min.js?next=../file#../fragment");
        assertThat(resolver.resolve("main%25name.js").orElseThrow().path()).isEqualTo("/static/main%25name.js");
        assertThat(resolver.resolve("vendor;version=..%2Fmain.js").orElseThrow().path())
                .isEqualTo("/static/vendor;version=..%2Fmain.js");
        String deeplyEncoded = "%" + "25".repeat(17) + "2e%2e/file.js";
        assertThatThrownBy(() -> resolver.resolve(deeplyEncoded))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("too many encoding layers");
    }

    @Test
    void manifestRelativeUrlsCannotEscapeTheBaseButAbsoluteCdnUrlsStillWork() {
        assertThatThrownBy(() -> AssetResolver.json(stream("{}"), json -> Map.of("main", "../uploads/main.js"))
                        .baseUrl("/static")
                        .build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unsafe asset path");
        var resolver = AssetResolver.json(stream("{}"), json -> Map.of("main", "https://cdn.example.test/main.js"))
                .baseUrl("/static")
                .build();
        assertThat(resolver.resolve("main").orElseThrow().path()).isEqualTo("https://cdn.example.test/main.js");
    }
}
