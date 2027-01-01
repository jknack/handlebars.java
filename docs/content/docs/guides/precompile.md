---
title: Precompiling for the browser
weight: 10
---

The `handlebars-precompile` module provides the `{{precompile "name"}}` helper, which compiles a Handlebars template into JavaScript so you can share the same `.hbs` templates between the JVM and browser clients.

## Installation

`handlebars-precompile` ships neither a JavaScript engine nor `handlebars.js`. Add `handlebars-precompile` alongside Rhino (`org.mozilla:rhino`, declared as `provided` by the module) and download the full `handlebars.js` compiler build (not `handlebars.runtime.js`) from the [Handlebars.js installation guide](https://handlebarsjs.com/guide/installation/#downloading-handlebars) into your resources or filesystem:

{{< tabs >}}

{{< tab name="Maven" >}}
```xml
<dependency>
  <groupId>dev.handlebarsjava</groupId>
  <artifactId>handlebars-precompile</artifactId>
  <version>%VERSION%</version>
</dependency>
<dependency>
  <groupId>org.mozilla</groupId>
  <artifactId>rhino</artifactId>
  <version>1.8.0</version>
</dependency>
```
{{< /tab >}}

{{< tab name="Gradle" >}}
```groovy
dependencies {
  implementation 'dev.handlebarsjava:handlebars-precompile:%VERSION%'
  implementation 'org.mozilla:rhino:1.8.0'
}
```
{{< /tab >}}

{{< /tabs >}}

## Setup and usage

Create a `RhinoPrecompiler` pointing to the full `handlebars.js` compiler script, then register `PrecompileHelper` with the `TemplateLoader` that resolves your templates:

```java
import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.precompile.PrecompileHelper;
import dev.handlebarsjava.precompile.RhinoPrecompiler;
import dev.handlebarsjava.TemplateLoader;

var loader = TemplateLoader.classpath("templates", ".hbs");
var precompiler = RhinoPrecompiler.fromResource(loader, "handlebars.js"); // or RhinoPrecompiler.fromPath(...)

var handlebars = Handlebars.builder()
    .withHelpers(new PrecompileHelper(loader, precompiler))
    .build();
```

Invoke `{{precompile "template-name"}}` inside an inline `<script>` tag to emit the compiled JavaScript function:

```handlebars
<script>
  {{precompile "user-card"}}
</script>
```

The helper's output is marked safe for inline `<script>` tags and works with standard `{{...}}` interpolation. On the client side, the browser only needs the lightweight `handlebars.runtime.js` build (available on the same [Handlebars.js downloads page](https://handlebarsjs.com/guide/installation/#downloading-handlebars)) to execute `Handlebars.templates['user-card'](context)`.

## Hash options

Pass Handlebars.js compiler flags as hash arguments to `{{precompile}}`:

| Option | Values / Type | Description |
|---|---|---|
| `wrapper` | `"default"` or `"none"` | `"default"` registers the compiled template in `Handlebars.templates`; `"none"` emits the bare template specification |
| `strict` | `boolean` | Compiles the template in Handlebars.js strict mode (throws on missing properties) |
| `assumeObjects` | `boolean` | Generates faster property lookups assuming intermediate path objects always exist |
| `noEscape` | `boolean` | Disables HTML escaping in the compiled JavaScript template |
| `compat` | `boolean` | Enables recursive field lookup compatibility with Mustache |
| `knownHelpersOnly` | `boolean` | Optimizes output assuming only declared known helpers are used |
| `includePartials` | `boolean` | Recursively precompiles statically named partials and registers them in `Handlebars.partials`; requires the default wrapper |
| `data` | `boolean` | Enables or disables data variables such as `@index` |
| `explicitPartialContext` | `boolean` | Makes partials without an explicit context use an empty context |
| `ignoreStandalone` | `boolean` | Disables standalone-line whitespace handling |
| `preventIndent` | `boolean` | Disables indentation of standalone partials |

```handlebars
<script>
    const cardSpec = {{precompile "user-card" wrapper="none" strict=true}};
</script>
```

For templates that reference other templates, enable partial bundling so the browser runtime has those partials registered:

```handlebars
<script>
  {{precompile "user-card" includePartials=true}}
</script>
```

The helper discovers references from the Handlebars.js AST and loads each partial through the configured `TemplateLoader`.
This requires a full Handlebars.js compiler build with `Handlebars.parse`. Dynamic partial references cannot be bundled,
and missing referenced partials are reported as errors. `includePartials=true` cannot be combined with `wrapper="none"`.

## Execution notes and custom JS engines

- **Sandboxed Rhino execution:** `RhinoPrecompiler` runs `handlebars.js` inside Rhino's safe scope with no access to Java classes or host APIs.
- **No built-in caching:** `{{precompile}}` invokes the JavaScript compiler on every render. In production, cache the rendered script output or serve it behind HTTP cache headers.
- **Alternative JS engines (`JsPrecompiler`):** Implement the `JsPrecompiler` SPI to run precompilation on another JavaScript runtime, such as GraalJS. To support `includePartials=true`, also implement `partialNames` using that runtime's Handlebars parser.

## See also

- [JSON support]({{< ref "json" >}}) — Embed HTML-safe initial state payloads alongside precompiled templates
- [Rendering & output APIs]({{< ref "rendering" >}}) — Stream or buffer rendered responses
- [Runtime engine]({{< ref "/docs/engines/runtime" >}}) — Configure `TemplateLoader` for classpath and filesystem templates