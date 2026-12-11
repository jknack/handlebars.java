---
title: Template policy
weight: 3
---

A `TemplatePolicy` restricts which Handlebars language constructs, helpers, and partials a template may use. Plain member placeholders (`{{name}}`, `{{user.email}}`) and comments (`{{! ... }}`) are always allowed; everything else is opt-in.

Policies are enforced at parse time—both in `RuntimeHandlebars` and in the build-time annotation processor—so disallowed constructs fail early with an exact source location before rendering begins.

```java
import dev.handlebarsjava.TemplatePolicy;
import dev.handlebarsjava.TemplatePolicy.Feature;
import dev.handlebarsjava.runtime.RuntimeHandlebars;

var engine = RuntimeHandlebars.builder()
        .withPolicy(TemplatePolicy.builder()
                .allowBuiltinHelpers()                 // if, each, eq, ...
                .allowHelpers("markdown")              // plus custom helpers by name
                .allowPartials("header", "footer")     // partial allowlist
                .allow(Feature.SECTIONS, Feature.SUBEXPRESSIONS)
                .build())
        .build();
```

## Presets

`TemplatePolicy` provides four built-in presets, each available both in Java and via the `-Ahandlebars.policy` annotation processor flag:

- **`TemplatePolicy.trusted()`** (default; processor value `trusted`): No restrictions. Every feature, helper, and partial is allowed.
- **`TemplatePolicy.placeholders()`** (processor value `placeholders`): Allows only member placeholders (such as `{{user.name}}`) and comments. Disables all helpers, partials, and [features](#features).
- **`TemplatePolicy.mustache()`** (processor value `mustache`): Allows Mustache-style sections and inverted sections (for example `{{#feature}}...{{/feature}}`), static and dynamic partials, unescaped output, delimiter changes, and context output. No helpers are allowed, so Handlebars helper syntax such as `{{#if feature}}...{{/if}}` and `{{#each items}}...{{/each}}` is rejected. Subexpressions, inline partials, decorators, and fragments remain disabled.
- **`TemplatePolicy.builtinsOnly()`** (processor value `builtins`): Allows placeholders plus the built-in logic and control-flow helpers (`if`, `unless`, `with`, `each`, `lookup`, `eq`, `neq`, `lt`, `lte`, `gt`, `gte`, `and`, `or`, `not`) and the `SECTIONS`, `SUBEXPRESSIONS`, `FRAGMENTS`, `DELIMITER_CHANGES`, and `CONTEXT_OUTPUT` features. Disables all partials and custom helpers.

To configure a preset during build-time compilation:

```xml
<compilerArgs>
  <arg>-Ahandlebars.policy=mustache</arg>
</compilerArgs>
```

For custom rules, `TemplatePolicy.builder()` starts from `placeholders()` so you explicitly enable only the helpers, partials, and features your templates need.

## Features

Enable individual language constructs on `TemplatePolicy.Builder` using `Feature` flags:

| Feature | Allows |
|---|---|
| `SECTIONS` | Blocks over a plain property, such as `{{#items}}...{{/items}}` and the inverse `{{^items}}`. Blocks of allowed helpers (`{{#if}}`, `{{#each}}`) do not require this flag. |
| `SUBEXPRESSIONS` | Nested helper calls, such as `{{#if (eq a b)}}`. |
| `PARTIALS` | Static partials (`{{> name}}`, `{{#> name}}`, and `{{</* name */>}}`). Names must also match the `allowPartials(...)` allowlist. |
| `DYNAMIC_PARTIALS` | Partials selected dynamically by an expression, such as `{{> (lookup . "layout")}}`. Resolved names are checked against the allowlist at render time. |
| `INLINE_PARTIALS` | Partials declared inside the template via `{{#*inline "name"}}`. |
| `DECORATORS` | Decorators other than `inline`. |
| `UNESCAPED_OUTPUT` | Output expressions that bypass HTML escaping (`{{{x}}}` and `{{&x}}`). |
| `MODEL_METHODS` | Public methods on the current context object invoked with helper syntax, such as `{{#method}}` or `{{method arg}}`. |
| `DELIMITER_CHANGES` | Changing tag delimiters inside a template, such as `{{=<% %>=}}`. |
| `FRAGMENTS` | `{{#fragment "name"}}` blocks (which can also be rendered individually via `Renderer#fragment`). |
| `CONTEXT_OUTPUT` | Printing the entire current context via `{{this}}` or `{{.}}` (nested member paths remain allowed without this flag). |

## Behavior under a restricted policy

- **No helper shadowing:** A disallowed helper never shadows a context property—`{{shout}}` evaluates as a lookup for the `shout` property rather than failing as a disallowed helper call.
- **Model method isolation:** Public methods on context objects cannot be called using helper syntax unless `MODEL_METHODS` is explicitly enabled.
- **Runtime checks for dynamic content:** Dynamic partial names are validated against the partial allowlist at render time, and strings returned by lambda helpers are parsed under the same `TemplatePolicy`.
- **Automatic `KNOWN_HELPERS_ONLY` at build time:** Setting `-Ahandlebars.policy` to `placeholders`, `mustache`, or `builtins` automatically enables `KNOWN_HELPERS_ONLY` in the annotation processor.

{{< callout type="warning" >}}
**Security boundary:** `TemplatePolicy` restricts template syntax, not JVM execution. Registered helpers and model objects remain trusted Java code, zero-argument property lookups (such as `{{user.delete}}`) still execute through your configured `PropertyLookup`, and policies do not enforce resource limits on loop iterations, recursion depth, or output size.
{{< /callout >}}

## See also

- [Runtime engine]({{< ref "/docs/engines/runtime" >}}) — Configure `PropertyLookup`, `TemplateCache`, and `RuntimeHandlebars`
- [Build-time engine]({{< ref "/docs/engines/build-time" >}}) — Configure annotation processor arguments in Maven and Gradle
- [Template linter]({{< ref "/docs/reference/linter" >}}) — Report policy violations as static diagnostics
- [Processor options]({{< ref "/docs/reference/processor-options" >}}) — Set `-Ahandlebars.policy` and related compiler flags