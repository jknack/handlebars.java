---
title: Frontend Assets
weight: 3
---

The `handlebars-asset` module resolves hashed frontend assets from **Vite**, **esbuild**, and **Webpack / flat JSON** manifests, and renders the `<link>` and `<script>` tags your templates need without requiring a particular JSON library.

## Installation

Add `dev.handlebarsjava:handlebars-asset` to your build:

{{< tabs >}}
{{< tab name="Maven" >}}
```xml
<dependency>
  <groupId>dev.handlebarsjava</groupId>
  <artifactId>handlebars-asset</artifactId>
  <version>%VERSION%</version>
</dependency>
```

{{< /tab >}}

{{< tab name="Gradle" >}}

```groovy
dependencies {
    implementation 'dev.handlebarsjava:handlebars-asset:%VERSION%'
}
```

{{< /tab >}}

{{< /tabs >}}

## Usage

`handlebars-asset` has zero runtime JSON dependencies. Supply a decoder that produces standard Java maps and lists using whichever JSON library your project already includes, configure an `AssetResolver`, and register `AssetHelpers`:

```java
// Jackson (for Gson, pass gson::fromJson instead)
AssetResolver assets = AssetResolver.vite(Path.of("dist/.vite/manifest.json"), mapper::readValue)
                .baseUrl("/static")
                .autoReload(true)
                .build();

var handlebars = Handlebars.builder()
        .withHelpers(new AssetHelpers(assets))
        .build();
```

You can pass the method reference directly, as above, or reuse a `JsonMapDecoder` with any
manifest factory. The original single-argument `JsonDecoder` remains available for custom decoders.

Use the helpers in your templates:

```handlebars
<head>
    {{asset-tags "src/main.ts" nonce=cspNonce crossorigin="anonymous"}}
</head>
<body>
<img src="{{asset "src/logo.svg"}}" alt="Logo">
</body>
```

Given a Vite manifest where `src/main.ts` imports CSS and a shared vendor chunk, `{{asset-tags "src/main.ts"}}` renders:

```html
<link rel="stylesheet" href="/static/assets/vendor-44a1.css" nonce="..." crossorigin="anonymous">
<link rel="stylesheet" href="/static/assets/main-9f2c1.css" nonce="..." crossorigin="anonymous">
<link rel="modulepreload" href="/static/assets/vendor-k3p9.js" nonce="..." crossorigin="anonymous">
<script type="module" src="/static/assets/main-Bx81a.js" nonce="..." crossorigin="anonymous"></script>
```

## Helpers

### `asset`

Resolves a logical path to its final URL (`String`). Use it when you write the HTML element yourself, such as `<img>`, `<link rel="icon">`, or inline styles.

```handlebars
<img src="{{asset "src/logo.svg"}}" alt="Logo">
```

Output:

```html
<img src="/static/assets/logo-8c4a2.svg" alt="Logo">
```

### `asset-tags`

Renders all HTML tags (`SafeString`) needed for an entry point: development preamble tags (if any), associated `<link rel="stylesheet">` tags, `<link rel="modulepreload">` tags, and the `<script>` tag. Ideal as a single call inside `<head>` for ES module entry points.

```handlebars
{{asset-tags "src/main.ts"}}
```

Output:

```html
<link rel="stylesheet" href="/static/assets/vendor-44a1.css">
<link rel="stylesheet" href="/static/assets/main-9f2c1.css">
<link rel="modulepreload" href="/static/assets/vendor-k3p9.js">
<script type="module" src="/static/assets/main-Bx81a.js"></script>
```

### `asset-css`

Renders only the `<link rel="stylesheet">` tags (`SafeString`) for an entry point or standalone stylesheet. Useful when you want stylesheets in `<head>` and scripts at the bottom of `<body>`.

```handlebars
{{asset-css "src/main.ts" media="screen"}}
```

Output:

```html
<link rel="stylesheet" href="/static/assets/vendor-44a1.css" media="screen">
<link rel="stylesheet" href="/static/assets/main-9f2c1.css" media="screen">
```

### `asset-js`

Renders development preamble tags (if any), `<link rel="modulepreload">` tags, and the `<script>` tag (`SafeString`) without stylesheets. Typically paired with `asset-css` at the bottom of `<body>`.

```handlebars
{{asset-js "src/main.ts" preload=false}}
```

Output:

```html
<script type="module" src="/static/assets/main-Bx81a.js"></script>
```

## Bundler resolvers

Manifest resolvers load once by default. Calling `.autoReload(true)` checks the file's modification time on each lookup and propagates read or decoding failures unchanged. Builders can be used directly as `AssetResolver` instances, or `.build()` can be called to obtain an independent snapshot.

### Vite

Vite manifests (`.vite/manifest.json`) are traversed recursively through static `imports` to collect associated CSS and `modulepreload` chunks; `dynamicImports` are not preloaded.

During development, use `AssetResolver.viteDevServer(...)` to resolve source URLs directly against the dev server and emit the `@vite/client` preamble (with optional `.reactRefresh(true)` for React projects):

```java
AssetResolver assets = isDev
    ? AssetResolver.viteDevServer("http://localhost:5173")
        .reactRefresh(true)
        .build()
    : AssetResolver.viteFromClasspath("static/.vite/manifest.json", mapper::readValue)
        .baseUrl("/static")
        .build();
```

> **Development server note:** Preamble tags are emitted by `asset-tags` and `asset-js` when scripts or module preloads are rendered. Use `preamble=false` on subsequent entries to avoid duplicating them.

### esbuild

Reads an esbuild `--metafile` JSON output. Set `.outDir("dist")` to strip the output directory prefix from resolved URLs, and `.module(false)` for non-module bundles:

```java
AssetResolver assets = AssetResolver.esbuild(Path.of("dist/meta.json"), mapper::readValue)
    .outDir("dist")
    .baseUrl("/assets")
    .module(false)
    .build();
```

### Flat JSON (Webpack, Rspack, custom)

Accepts either simple string values (`{ "app.js": "app.1a2b3c.js" }`) or objects containing `file` and optional `integrity` (`{ "app.js": { "file": "app.1a2b3c.js", "integrity": "sha384-..." } }`). Absolute `http(s)://` URLs in manifests are not prefixed by `baseUrl`.

```java
AssetResolver assets = AssetResolver.json(Path.of("dist/manifest.json"), mapper::readValue)
    .baseUrl("/static")
    .build();
```

## Missing assets, passthrough, and composition

Missing manifest entries throw `AssetNotFoundException` by default. You can customize fallback behavior as needed:

* **Per tag:** Pass `fallback="/static/default.png"` to any helper call.
* **Per resolver:** Set `.missingPolicy(MissingAssetPolicy.PASSTHROUGH)` to return the logical path under the configured `baseUrl`.
* **Static prefix only:** Use `AssetResolver.passthrough("/static")` to always pass paths through under a prefix.
* **Chained resolvers:** Use `AssetResolver.composite(first, second, ...)` to try resolvers in order. Manifest misses fall through to the next resolver and return an empty `Optional` if none match, while decoder exceptions propagate unchanged. Place passthrough resolvers last:

```java
AssetResolver assets = AssetResolver.composite(
    AssetResolver.vite(Path.of("dist/.vite/manifest.json"), mapper::readValue).baseUrl("/assets").build(),
    AssetResolver.passthrough("/static")
);
```

Relative asset URLs containing `..` path segments are rejected, including percent-encoded and
backslash-separated forms. Passthrough and Vite dev resolvers also reject absolute logical paths.
Absolute URLs supplied by a manifest or custom resolver remain supported and bypass `baseUrl`;
use trusted manifests, resolver output, and helper `base` and `fallback` values.

## Hash options

All attribute values are HTML-escaped. Integrity metadata, when present in a manifest, applies only to the primary asset tag and not to its associated CSS or preload resources.

| Option | Type | Default | Applies to | Description |
| :--- | :--- | :--- | :--- | :--- |
| `base` | `String` | — | All helpers | Prefixes relative resolved URLs (absolute `http(s)://` URLs are left unchanged). |
| `fallback` | `String` | — | All helpers | Fallback path used when resolution misses or the path is null; `.mjs` fallbacks render as modules. |
| `nonce` | `String` | — | Tag helpers | Adds `nonce="..."` to emitted tags (including dev preamble tags) for CSP. |
| `crossorigin` | `String` | — | Tag helpers | Adds `crossorigin="..."` (for example, `"anonymous"`), except on inline preamble scripts. |
| `media` | `String` | — | `asset-tags`, `asset-css` | Adds `media="..."` to `<link rel="stylesheet">` tags. |
| `preload` | `Boolean` | `true` | `asset-tags`, `asset-js` | Set `false` to omit `<link rel="modulepreload">` tags. |
| `preamble` | `Boolean` | `true` | `asset-tags`, `asset-js` | Set `false` to omit preamble tags for this entry. |
| `defer` | `Boolean` | `false` | `asset-tags`, `asset-js` | Adds `defer` to classic scripts; module scripts are deferred by default. |
| `async` | `Boolean` | `false` | `asset-tags`, `asset-js` | Adds `async` to the `<script>` tag. |

```handlebars
<head>
  {{asset-css "src/main.ts" media="screen"}}
</head>
<body>
  <img src="{{asset "src/logo.svg" fallback="/static/default-logo.svg"}}" alt="Logo">
  {{asset-js "src/main.ts" preload=false defer=true}}
  {{asset-js "src/analytics.ts" preamble=false}}
</body>
```
