---
title: FAQ
weight: 7
---

Answers to common questions about Handlebars.java 5.0, architecture choices, and deployment.

## What Java version is required?

Handlebars.java 5.0 requires **Java 21 or newer**. The core `handlebars-api` module uses records, pattern matching, and modern JDK APIs with zero transitive dependencies.

## Why did the Maven `groupId` and package name change?

The move from `com.github.jknack` (`com.github.jknack.handlebars`) to `dev.handlebarsjava` marks the 5.0 architectural reset: modular artifacts (`handlebars-api`, `handlebars-processor`, `handlebars-runtime`, `handlebars-lint`), immutable thread-safe engines, and clean alignment with the Maven and Gradle plugins. See [Migration from 4.x]({{< ref "/docs/getting-started/migration" >}}) for the full coordinate mapping.

## Does Handlebars.java provide a BOM?

Yes. Import `dev.handlebarsjava:handlebars-bom` to manage versions for all `dev.handlebarsjava` modules in one place—letting you add `handlebars-api`, `handlebars-runtime`, `handlebars-processor`, `handlebars-jackson`, `handlebars-lint`, and integration modules without repeating version numbers or risking version mismatches:

{{< tabs >}}

{{< tab name="Maven" >}}
```xml
<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>dev.handlebarsjava</groupId>
      <artifactId>handlebars-bom</artifactId>
      <version>%VERSION%</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>

<dependencies>
  <dependency>
    <groupId>dev.handlebarsjava</groupId>
    <artifactId>handlebars-api</artifactId>
  </dependency>
  <dependency>
    <groupId>dev.handlebarsjava</groupId>
    <artifactId>handlebars-jackson</artifactId>
  </dependency>
</dependencies>
```
{{< /tab >}}

{{< tab name="Gradle" >}}
```groovy
dependencies {
  implementation platform('dev.handlebarsjava:handlebars-bom:%VERSION%')
  implementation 'dev.handlebarsjava:handlebars-runtime'
  implementation 'dev.handlebarsjava:handlebars-ast'
}
```
{{< /tab >}}

{{< /tabs >}}

## Can I mix build-time and runtime templates in the same application?

Yes. Pass your generated `TemplateRegistry` to `RuntimeHandlebars.builder().withRegistry(...)` alongside a `TemplateLoader`. Precompiled templates are resolved first, and the loader falls back to loading and caching any dynamic templates on demand. See [Runtime engine]({{< ref "/docs/engines/runtime" >}}).

## Does Handlebars.java 5.0 work with GraalVM Native Image?

Yes. The [build-time engine]({{< ref "/docs/engines/build-time" >}}) (`handlebars-processor`) compiles templates into standard Java classes during `javac`, requiring no runtime template parsing or dynamic bytecode generation. When paired with `@ModelTemplate` records or custom `PropertyLookup` implementations, templates execute without reflection.

## Is `Handlebars` thread-safe?

Yes. `Handlebars`, `RuntimeHandlebars`, `ExecutableTemplate`, and `Renderer` are all immutable and thread-safe once built. Build a single engine instance at startup and reuse it across concurrent requests. See [Handlebars API]({{< ref "/docs/reference/handlebars-api" >}}).

## How do I pass global or per-render `@data` variables?

Register application-wide values on `Handlebars.builder()` with `withData(...)`, and attach request- or render-specific values with `Renderer#data(...)`:

```java
var handlebars = Handlebars.builder()
    .withData("appName", "Acme")
    .build();

String html = handlebars.renderer("page.hbs")
    .data("user", currentUser)
    .render(model);
```

Access these values anywhere in your template as `{{@appName}}` and `{{@user.name}}`—even inside nested `{{#each}}` or `{{#with}}` blocks—without adding metadata fields to your domain models or using `../` parent paths. Per-render data is isolated to that single render and overrides matching keys in global data without mutating the shared engine (`@root` continues to refer to the root model passed to `render(...)`, unless overridden by a `"root"` entry in `@data`). See [Rendering & output APIs]({{< ref "/docs/guides/rendering#global-and-per-render-data-variables" >}}).

## Is `TemplatePolicy` a security sandbox for untrusted templates?

No. `TemplatePolicy` restricts template syntax, helpers, and partials at parse time, not JVM execution. Registered Java helpers and context objects remain trusted code, zero-argument property lookups still run through your configured `PropertyLookup`, and policies do not enforce CPU, loop, or memory limits. See [Template policy]({{< ref "/docs/guides/template-policy" >}}).

## Can I distinguish between the helper context and arguments?

Yes. In 4.x, `Helper#apply(context, options)` passed the first positional argument as `context` (defaulting to `this` when omitted) and placed the rest in `options.params`, making calls like `{{badge}}` and `{{badge this}}` indistinguishable. In 5.x, `Helper#apply(Options)` separates them cleanly: `options.context` is always the current context (`this`), while `options.arguments` holds every positional argument passed in the tag (`options.arguments.length == 0` when none are provided):

```java
builder.withHelper("badge", options -> {
Object target = options.arguments.length > 0 ? options.arguments[0] : options.context;
    return target.toString();
});
```

See [Custom helpers]({{< ref "/docs/helpers/custom-helpers" >}}) for positional and typed parameter binding.

## Why aren't parent context properties resolved automatically inside blocks?

In 5.0, unqualified paths resolve strictly against the current context frame rather than walking up parent context frames as 4.x and Mustache did—matching standard Handlebars.js semantics and preventing accidental parent-scope lookups. Reference parent frames explicitly with `../` (such as `{{../company}}`), or enable [`CompilerOption.COMPAT`]({{< ref "/docs/reference/processor-options#compiler-options" >}}) to restore recursive parent-frame lookup.

## Why aren't `StringHelpers` or `{{log}}` registered by default?

Keeping `StringHelpers` and `LogHelper` opt-in keeps the default engine lean, avoids unexpected helper-name collisions with your domain model's properties, and ensures SLF4J remains completely optional. Register them explicitly via `withHelpers(StringHelpers.class)` or `withHelpers(LogHelper.class)`. See [Built-in helpers]({{< ref "/docs/reference/built-in-helpers" >}}).

## How do I render JSON, CSV, or plain text instead of HTML?

Configure an alternative `StandardEscapingStrategy` on the engine builder—such as `StandardEscapingStrategy.JSON`, `StandardEscapingStrategy.CSV`, or `StandardEscapingStrategy.NONE`—or use triple-stash `{{{...}}}` for unescaped expressions. For mixed documents (such as JavaScript inside HTML), use `{{escapeJs}}` or `{{escapeCsv}}` from `StringHelpers`. See [`EscapingStrategy`]({{< ref "/docs/reference/handlebars-api#escapingstrategy" >}}).

## How do I render Jackson `JsonNode` objects in 5.0?

`JsonNodeValueResolver` was removed in 5.0. Convert JSON payloads into standard Java `Map` and `List` structures before rendering. See [JSON support]({{< ref "/docs/guides/json" >}}).