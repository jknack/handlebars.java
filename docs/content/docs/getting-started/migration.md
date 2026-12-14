---
title: Migration from 4.x
weight: 4
---

Handlebars.java 5.0 is a ground-up modernization built on Java 21+ with immutable engines, zero transitive dependencies in core, an annotation-driven build-time compiler, and a slimmer runtime contract.

## Maven coordinates and packages

The Maven `groupId` and root Java package changed across all modules, and the monolithic `handlebars` artifact is split into `handlebars-api` (shared contracts and build-time runtime) and `handlebars-runtime` (dynamic template loading and parsing):

{{< tabs >}}

{{< tab name="4.x" >}}
```xml
<dependency>
  <groupId>com.github.jknack</groupId>
  <artifactId>handlebars</artifactId>
  <version>4.6.0</version>
</dependency>

<dependency>
<groupId>com.github.jknack</groupId>
<artifactId>handlebars-jackson</artifactId>
<version>4.6.0</version>
</dependency>
```
{{< /tab >}}

{{< tab name="5.x" >}}
```xml
<!-- Runtime template loading and parsing (brings in handlebars-api) -->
<dependency>
  <groupId>dev.handlebarsjava</groupId>
  <artifactId>handlebars-runtime</artifactId>
  <version>%VERSION%</version>
</dependency>

    <!-- Or build-time-only rendering with handlebars-processor -->
<dependency>
<groupId>dev.handlebarsjava</groupId>
<artifactId>handlebars-api</artifactId>
<version>%VERSION%</version>
</dependency>

    <!-- Jackson 3 integration -->
<dependency>
<groupId>dev.handlebarsjava</groupId>
<artifactId>handlebars-jackson</artifactId>
<version>%VERSION%</version>
</dependency>
```
{{< /tab >}}

{{< /tabs >}}

- **Root package:** `com.github.jknack.handlebars` → `dev.handlebarsjava` (with subpackages `.runtime`, `.helper`, `.ast`, `.lint`, `.jackson`, `.spring`, and `.test`).
- **Zero transitive dependencies in core:** `commons-lang3`, `commons-text`, `slf4j-api`, and `nashorn-core` are no longer pulled in by core modules.
- **Provided/optional third-party dependencies:** Integration modules (`handlebars-jackson`, `handlebars-spring-*`, `handlebars-junit5`, `handlebars-precompile`) declare external libraries as `provided`—declare your own Jackson, Spring, JUnit, or Rhino versions in your application build.

## Engine construction and immutability

In 4.x, `Handlebars` was mutable (`new Handlebars(loader).registerHelper(...)`). In 5.x, both `Handlebars` (build-time) and `RuntimeHandlebars` (runtime) are immutable and configured via builders:

{{< tabs >}}

{{< tab name="4.x" >}}
```java
import com.github.jknack.handlebars.Handlebars;
import com.github.jknack.handlebars.io.ClassPathTemplateLoader;

Handlebars handlebars = new Handlebars(new ClassPathTemplateLoader("/templates", ".hbs"))
        .prettyPrint(true)
        .stringParams(true);

handlebars.registerHelper("shout", (context, options) -> context.toString().toUpperCase());
        handlebars.registerHelpers(StringHelpers.class);

Template template = handlebars.compile("greeting.hbs");
String output = template.apply(user);
```
{{< /tab >}}

{{< tab name="5.x" >}}
```java
import dev.handlebarsjava.helper.StringHelpers;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.TemplateLoader;

RuntimeHandlebars handlebars = RuntimeHandlebars.builder()
        .withLoader(TemplateLoader.classpath("templates", ".hbs"))
        .withHelper("shout", options -> options.context.toString().toUpperCase())
        .withHelpers(StringHelpers.class)
        .build();

String output = handlebars.render("greeting.hbs", user);
```
{{< /tab >}}

{{< /tabs >}}

- **`TemplateLoader` factories:** `ClassPathTemplateLoader`, `FileTemplateLoader`, `URLTemplateLoader`, and `CompositeTemplateLoader` are replaced by static factories on `dev.handlebarsjava.TemplateLoader` (`TemplateLoader.classpath(...)`, `TemplateLoader.directory(...)`, `TemplateLoader.composite(...)`).
- **Model wrapping (`Context`):** `Context.newBuilder(...)` is removed. Pass domain objects, records, or `Map`s directly to `render(name, model)`, and pass `@data` variables via `Builder#withData(...)` or `Renderer#data(...)`.
- **Exceptions:** `HandlebarsException` is renamed to `dev.handlebarsjava.TemplateException`.

## Removed and migrated `Handlebars` options

Several mutable configuration flags on 4.x `Handlebars` have either moved to `CompilerOption` (configured via `RuntimeHandlebars.builder().withOptions(...)` or `-Ahandlebars.compilerOptions=...`) or been removed in 5.x:

| 4.x `Handlebars` option | 5.x status | Notes |
|---|---|---|
| `preventIndent` | `CompilerOption.PREVENT_INDENT` | Moved to `CompilerOption` |
| `explicitPartialContext` | `CompilerOption.EXPLICIT_PARTIAL_CONTEXT` | Moved to `CompilerOption` |
| `prettyPrint` | Removed | Standalone block/partial line trimming is enabled by default (disable with `CompilerOption.IGNORE_STAND_ALONE`) |
| `stringParams` | Removed | Helper arguments and hash values are always evaluated; pass quoted string literals when a helper needs a literal string |
| `infiniteLoops` | Removed | No longer configurable on the engine |
| `deletePartialAfterMerge` | Removed | No longer supported |
| `parentScopeResolution` | Removed | Unqualified paths resolve only in the current scope; update templates to use explicit `../` paths (avoid `COMPAT` where possible) |
| `preEvaluatePartialBlocks` | Removed | Partial blocks are always evaluated lazily in the active render context |
| `maxPartialDepth` | Removed | No partial nesting depth limit is enforced by the engine |

Configure migrated options at runtime with `withOptions(...)` (or at build time with `-Ahandlebars.compilerOptions`):

```java
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.runtime.RuntimeHandlebars;

var handlebars = RuntimeHandlebars.builder()
    .withLoader(loader)
    .withOptions(CompilerOption.PREVENT_INDENT, CompilerOption.EXPLICIT_PARTIAL_CONTEXT)
    .build();
```

See [Processor options]({{< ref "/docs/reference/processor-options" >}}) for the full list of `CompilerOption` values.

## Context scoping and parent property lookup

In 4.x (following Mustache rules), an unqualified expression like `{{customerName}}` inside `{{#each}}` or `{{#with}}` walked up enclosing context frames automatically whenever the property was not found on the current object.

In 5.0, unqualified paths resolve **strictly against the current context frame**, matching standard Handlebars.js semantics. If a template needs a value from an outer scope, reference it explicitly with `../` (or `@root`):

```handlebars
{{! 4.x: implicitly walked up to the parent context }}
{{#each orders}}
  Order #{{id}} for {{customerName}}
{{/each}}

{{! 5.x: explicitly navigates to the parent context }}
{{#each orders}}
  Order #{{id}} for {{../customerName}}
{{/each}}
```

{{< callout type="warning" >}}
**Avoid `CompilerOption.COMPAT`:** Although `CompilerOption.COMPAT` restores recursive parent-frame lookup for legacy templates, we strongly recommend updating templates to use explicit `../` paths instead. Recursive parent lookups obscure which model owns a property, can silently mask missing properties or typos on the current scope, and weaken compile-time type validation in `handlebars-processor`.
{{< /callout >}}

## `Template` → `ExecutableTemplate`

The 4.x `Template` interface combined rendering, source inspection, AST traversal, and JavaScript compilation. In 5.x, compiled templates implement `dev.handlebarsjava.ExecutableTemplate<T>`, which is strictly an execution contract:

- **Rendering:** Render via `handlebars.render(template, model)`, `handlebars.renderBytes(template, model)`, or `handlebars.renderer(template)` (see [Rendering & output APIs]({{< ref "/docs/guides/rendering" >}})).
- **Source retention (`KEEP_SOURCE` / `KEEP_BLOCK_SOURCE`):** 4.x always retained template source (`template.text()`). In 5.x, source is discarded by default to reduce memory usage—enable `CompilerOption.KEEP_SOURCE` if you need `template.getSource()` to return the full original source (which automatically enables `KEEP_BLOCK_SOURCE` as well), or enable `CompilerOption.KEEP_BLOCK_SOURCE` alone to retain only the source chunks for `TemplateBlock` instances.
- **AST & metadata analysis (`GENERATE_AST`):** 4.x exposed tag and variable collection directly on `Template` (`collect(...)`, `collectReferenceParameters()`). In 5.x, AST retention is disabled by default; enable `CompilerOption.GENERATE_AST` and query `TemplateNode` via `handlebars-ast` (see [Template analysis]({{< ref "/docs/guides/template-analysis" >}})).

## Helpers and `Options`

### `Helper` signature and `Options` fields

{{< tabs >}}

{{< tab name="4.x" >}}
```java
handlebars.registerHelper("repeat", (Object context, Options options) -> {
int times = options.param(0, 1);
StringBuilder out = new StringBuilder();
    for (int i = 0; i < times; i++) {
        out.append(options.fn(context));
        }
        return out.toString();
});
```
{{< /tab >}}

{{< tab name="5.x" >}}
```java
// Functional Helper interface
builder.withHelper("repeat", options -> {
int times = options.argument(0, 1);
    for (int i = 0; i < times; i++) {
        options.fn.accept(options.context);
    }
            return null;
            });

// Or typed @Helper.Provider method
@Helper.Method("repeat")
public static void repeat(Object context, int times, Options options) {
    for (int i = 0; i < times; i++) {
        options.fn.accept(context);
    }
}
```
{{< /tab >}}

{{< /tabs >}}

- **`Helper.apply(Options)`:** The context parameter is removed from `Helper#apply`; read `options.context` instead (or declare typed parameters on `@Helper.Method` methods—see [Custom helpers]({{< ref "/docs/helpers/custom-helpers" >}})).
- **`Options.params` → `Options.arguments`:** Positional arguments are accessed via `options.arguments` and `options.argument(...)`.
- **`Options.fn` / `Options.inverse` → `TemplateBlock`:** Block bodies are `dev.handlebarsjava.TemplateBlock` instances. Stream directly into the active buffer with `options.fn.accept(ctx)` / `options.inverse.accept(ctx)`, or capture output as a `CharSequence` via `options.apply(options.fn, ctx)`.
- **`SafeString`:** `Handlebars.SafeString` is now a Java `record SafeString(CharSequence content)` in `dev.handlebarsjava.Handlebars.SafeString`.
- **JavaScript helpers removed:** Loading `.js` helper files via Nashorn or Rhino (`handlebars.registerHelpers(File/URI/String)`) is removed; write helpers in Java.

### Built-in helper registration changes

- **Registered automatically:** Core control-flow (`if`, `unless`, `with`, `each`, `lookup`, `blockHelperMissing`) and conditional helpers (`eq`, `neq`, `lt`, `lte`, `gt`, `gte`, `and`, `or`, `not`) are registered automatically on every engine.
- **`StringHelpers`:** `StringHelpers.register(handlebars)` is replaced by `builder.withHelpers(StringHelpers.class)` (see [Built-in helpers]({{< ref "/docs/reference/built-in-helpers" >}})).
- **`LogHelper`:** `{{log}}` is no longer registered by default; register `builder.withHelpers(LogHelper.class)` explicitly. SLF4J is detected reflectively without a hard dependency.
- **`i18n` & `i18nJs`:** `{{i18n}}` requires configuring a `MessageSource` via `builder.withMessages(...)` (see [Internationalization (i18n)]({{< ref "/docs/guides/i18n" >}})). `{{i18nJs}}` is removed.

## Caching (`TemplateCache`)

The `handlebars-caffeine` and `handlebars-guava-cache` modules are removed. `RuntimeHandlebars` caches parsed templates through the single-method `dev.handlebarsjava.runtime.TemplateCache` interface:

```java
@FunctionalInterface
public interface TemplateCache {
    @Nullable ExecutableTemplate<?> get(Key key, Function<Key, @Nullable ExecutableTemplate<?>> factory);
}
```

- **Default:** `RuntimeHandlebars` defaults to `TemplateCache.concurrentMap()` (use `TemplateCache.NOOP` to disable caching).
- **Custom caches (Caffeine / Guava):** Adapt any cache library with a lambda, such as `.withCache(caffeineCache::get)`.

## Property lookup and JSON

- **`ValueResolver` → `PropertyLookup`:** `ValueResolver` (`MapValueResolver`, `JavaBeanValueResolver`, `FieldValueResolver`, `MethodValueResolver`) is replaced by `dev.handlebarsjava.lookup.PropertyLookup`. `DefaultPropertyLookup` handles records, JavaBeans, public fields, `Map`s, lists, and arrays out of the box; register custom lookups via `builder.withPropertyLookup(...)`.
- **`JsonNodeValueResolver` removed:** There is no direct `PropertyLookup` replacement for Jackson `JsonNode`. Convert JSON payloads to `Map` / `List` structures before rendering (see [JSON support]({{< ref "/docs/guides/json" >}})).

## Browser precompilation and build plugins

- **Browser precompilation (`handlebars-precompile`):** `PrecompileHelper` in the optional `handlebars-precompile` module registers the `{{precompile}}` helper. Register it with an explicit `TemplateLoader` and a `JsPrecompiler`; applications must also provide Rhino and the full `handlebars.js` compiler script (see [Precompiling for the browser]({{< ref "/docs/guides/precompile" >}})).
- **Maven plugin goals:** The 4.x `precompile` and `i18nJs` Maven goals are removed. `handlebars-maven-plugin` now provides the `lint` goal for static template analysis (see [Template linter]({{< ref "/docs/reference/linter" >}})), while Java template compilation runs through `handlebars-processor`.

## See also

- [Handlebars API]({{< ref "/docs/reference/handlebars-api" >}}) — Full reference for `Handlebars` and `RuntimeHandlebars`
- [Processor options]({{< ref "/docs/reference/processor-options" >}}) — `CompilerOption` flags (`KEEP_SOURCE`, `GENERATE_AST`, `STRICT`, and more)
- [Template analysis]({{< ref "/docs/guides/template-analysis" >}}) — Query parsed AST trees with `handlebars-ast`
- [Precompiling for the browser]({{< ref "/docs/guides/precompile" >}}) — Configure `handlebars-precompile` with Rhino