---
title: Runtime engine
weight: 2
---

While build-time templates give you maximum speed and compile-time safety, there are plenty of times when you need to load templates dynamically—such as reading files from disk, rendering user-provided templates, or prototyping without a build step. That is where `handlebars-runtime` comes in.

Add the runtime dependency to your project:

{{< tabs >}}

{{< tab name="Maven" >}}
```xml
<dependency>
  <groupId>dev.handlebarsjava</groupId>
  <artifactId>handlebars-runtime</artifactId>
  <version>%VERSION%</version>
</dependency>
```
{{< /tab >}}

{{< tab name="Gradle" >}}
```groovy
dependencies {
    implementation 'dev.handlebarsjava:handlebars-runtime:%VERSION%'
}
```
{{< /tab >}}

{{< /tabs >}}

Here is a quick look at setting up an engine and rendering templates:

```java
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.runtime.TemplateLoader;
import java.util.Map;

var handlebars = RuntimeHandlebars.builder()
    .withLoader(TemplateLoader.classpath("/templates", ".hbs"))
    .build();

var model = Map.of("name", "World");

String output = handlebars.render("greeting", model);
byte[] bytes = handlebars.renderBytes("greeting", model);
```

## Loading templates

`RuntimeHandlebars` extends `Handlebars` and loads templates on demand via `getTemplate(name)`. Out of the box, you can load files from the classpath or the local filesystem:

- `TemplateLoader.classpath("/templates", ".hbs")`
- `TemplateLoader.filesystem("/path/to/templates", ".hbs")`

You can look up templates with or without the file extension—asking for `"greeting"` or `"greeting.hbs"` resolves to the exact same file. That makes it seamless to mix runtime templates with precompiled registries, which key templates by filename.

Need to check multiple locations? Pass several loaders to `withLoader(a, b, ...)` and Handlebars will use the first one that finds a match.

If you have a template string in memory and just want to render it once without registering it as a partial, call `getInlineTemplate(source)`.

## Caching

By default, named and model templates are stored in a thread-safe, unbounded `ConcurrentHashMap` cache tied to your `RuntimeHandlebars` instance. Inline templates are **not** cached, so hold on to the returned `ExecutableTemplate` if you plan to reuse it.

You can hold a reference to the built-in cache if you want to evict entries manually:

```java
var cache = TemplateCache.concurrentMap();
var handlebars = RuntimeHandlebars.builder()
    .withLoader(loader)
    .withCache(cache)
    .build();

cache.invalidate(TemplateCache.Key.named("pages/home"));
```

### Custom caches (Caffeine)

`TemplateCache` is a single-method contract (`ExecutableTemplate<?> get(Key key, Supplier<@Nullable ExecutableTemplate<?>> factory)`), making it straightforward to plug in an external cache with size limits or TTL expiration such as Caffeine:

```java
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import dev.handlebarsjava.ExecutableTemplate;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.runtime.TemplateCache;
import java.time.Duration;

Cache<TemplateCache.Key, ExecutableTemplate<?>> caffeine = Caffeine.newBuilder()
    .maximumSize(500)
    .expireAfterAccess(Duration.ofMinutes(30))
    .build();

var handlebars = RuntimeHandlebars.builder()
    .withLoader(loader)
    // caffeine as a TemplateCache
    .withCache(caffeine::get)
    .build();
```

Caffeine's `Cache#get` automatically skips storing entries when the mapping function returns `null` or throws an exception, matching `TemplateCache`'s requirement that missing templates and compilation failures are never cached.

A few caching rules to keep in mind:
- **Disable caching:** Pass `TemplateCache.NOOP` to `withCache(...)` (handy in development).
- **Keep environments isolated:** Do not share a `TemplateCache` instance across different `RuntimeHandlebars` environments.
- **No negative caching:** Missing templates (`null`) and compilation errors are never cached.
- **Build-time templates win:** If a template exists in a build-time `TemplateRegistry`, Handlebars uses it directly and bypasses the runtime cache.

## Combining with build-time templates

You can use runtime and build-time templates side by side. Pass your generated `TemplateRegistry` to `withRegistry(...)` when building `RuntimeHandlebars`. Whenever Handlebars resolves a template name or a `{{> partial}}`, it checks the build-time registry first before falling back to your runtime loaders.

## Mustache lambdas

`Lambda` and `Lambda.Section` implement Mustache-style lambdas for compatibility with the **Mustache v1.3 specification**. Because lambdas compile and evaluate returned strings dynamically on every render, they are only supported by the runtime engine (build-time generated templates ignore them).

{{< callout type="info" >}}
For standard Handlebars templates, prefer [custom helpers]({{< ref "/docs/helpers/custom-helpers" >}}). Helpers keep executable logic out of your data models, avoid dynamic string compilation at render time, work with `KNOWN_HELPERS_ONLY` and template policies, and run on both engines.
{{< /callout >}}

Use `Lambda` for standard variables and `Lambda.Section` when you need access to the raw, unrendered block inside a section:

```java
import dev.handlebarsjava.runtime.Lambda;
import java.util.Map;

Lambda greeting = () -> "Hello, {{name}}!";
Lambda.Section wrap = text -> "<b>" + text + "</b>";

var model = Map.of(
    "name", "Ada",
    "greeting", greeting,
    "wrap", wrap
);

// {{greeting}}               -> Hello, Ada!
// {{#wrap}}{{name}}{{/wrap}} -> <b>Ada</b>
```

Whatever string a lambda returns is compiled and evaluated in the current context. Standard `{{lambda}}` tags HTML-escape their result (use `{{{lambda}}}` for raw output), whereas section lambdas emit unescaped output.

## Compiler options

Compiler options tweak how Handlebars parses and evaluates your templates. Enable them via `withOptions(...)` on the builder:

```java
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.runtime.TemplateLoader;

var handlebars = RuntimeHandlebars.builder()
    .withOptions(CompilerOption.STRICT, CompilerOption.KEEP_SOURCE)
    .withLoader(TemplateLoader.classpath("/templates", ".hbs"))
    .build();
```

Most options match their counterparts in Handlebars.js:

- **`COMPAT_MODE`**: Searches parent contexts when a variable isn't found in the current scope—useful inside `{{#each}}` loops that reference outer properties.
- **`EXPLICIT_PARTIAL_CONTEXT`**: Restricts partials so they only see data explicitly passed to them (like `{{> card user}}`). By default, `{{> card}}` inherits the caller's context.
- **`GENERATE_AST`**: Retains the parsed AST on each template so tooling can inspect it (for example, to extract variable names). Leave this off unless you need it, as it uses extra memory.
- **`IGNORE_STAND_ALONE`**: Preserves blank spaces and line breaks around standalone block tags (`{{#if}}`, `{{> partial}}`) instead of trimming the entire line.
- **`KEEP_SOURCE`**: Retains the original template text so `toString()` prints the template source rather than just its name—helpful when debugging.
- **`KNOWN_HELPERS_ONLY`**: At render time, throws on calls with arguments to helpers that aren't built-in or registered on the engine, and treats a bare `{{foo}}` as a plain property lookup, skipping `helperMissing`.
- **`PREVENT_INDENT`**: Stops Handlebars from auto-indenting multi-line partials to match the indentation level where they were called.
- **`STRICT`**: At render time, throws `'name' not defined` (with template name, tag, line, and column) when a path, block parameter, or `@data` variable can't be resolved, instead of rendering an empty string, and skips the `helperMissing` fallback.

## See also

- [Build-time engine]({{< ref "build-time" >}}) — Compile templates to Java classes during your build
- [Model templates]({{< ref "model-templates" >}}) — Declare templates directly on Java types with `@ModelTemplate`
- [Custom helpers]({{< ref "/docs/helpers/custom-helpers" >}}) — Write and register your own Java helpers