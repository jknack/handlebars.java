---
title: Template analysis
weight: 8
---

The `handlebars-ast` module (Java module `dev.handlebarsjava.ast`) provides an immutable syntax model and query API for inspecting templates. It has no parser or rendering-engine dependencies and represents template syntax rather than predicted runtime behavior.

## Installation

Add `handlebars-ast` to your application dependencies whenever you inspect template documents at build time or runtime (for JPMS modular applications, add `requires dev.handlebarsjava.ast;`):

{{< tabs >}}

{{< tab name="Maven" >}}
```xml
<dependency>
  <groupId>dev.handlebarsjava</groupId>
  <artifactId>handlebars-ast</artifactId>
  <version>%VERSION%</version>
</dependency>
```
{{< /tab >}}

{{< tab name="Gradle" >}}
```groovy
dependencies {
  implementation 'dev.handlebarsjava:handlebars-ast:%VERSION%'
}
```
{{< /tab >}}

{{< /tabs >}}

## Build-time documents

AST retention is **disabled by default**. Enable it during compilation with `-Ahandlebars.compilerOptions=GENERATE_AST` (combine multiple options with commas, such as `GENERATE_AST,STRICT`):

```xml
<compilerArgs>
  <arg>-Ahandlebars.compilerOptions=GENERATE_AST</arg>
</compilerArgs>
```

When `GENERATE_AST` is active and `handlebars-ast` is on the application classpath, the generated registry adds a `<template>Tree()` accessor alongside each `<template>()` method:

```java
var template = Templates.invoice();
var document = Templates.invoiceTree();
```

- **Lazy initialization:** Generated document trees are constructed lazily on first access and reused across subsequent calls.
- **Programmatic compilation:** If you invoke the parser and code generator programmatically instead of via `javac`, pass `CompilerOption.GENERATE_AST` to both the parser and the compiler.

## Runtime documents

Enable `CompilerOption.GENERATE_AST` on `RuntimeHandlebars.builder()` and call `inspect(...)` to obtain both the executable template and its parsed AST document:

```java
import dev.handlebarsjava.CompilerOption;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import java.util.Set;

var runtime = RuntimeHandlebars.builder()
    .withOptions(Set.of(CompilerOption.GENERATE_AST))
    .withLoader(loader)
    .build();

var inspected = runtime.inspect("invoice.hbs");
var template = inspected.template();
var document = inspected.document();
```

### Caching and inspection rules

- **Shared cache entries:** `getTemplate(name)` and `inspect(name)` share the same template resolution and cache entry.
- **Joint invalidation:** Invalidating a cache entry removes both the executable template and its AST document together.
- **No-op cache:** When configured with `TemplateCache.NOOP`, neither the executable template nor the AST document is retained.
- **Model and inline templates:** `runtime.inspectModel(type)` shares the model template cache, whereas `runtime.inspectInline(name, source)` parses and inspects without caching.
- **Option requirement:** Calling `inspect(...)`, `inspectModel(...)`, or `inspectInline(...)` fails if `CompilerOption.GENERATE_AST` is not enabled.
- **Precompiled precedence:** Templates registered through a build-time `TemplateRegistry` keep precedence over runtime loaders; inspect them via their generated `Templates.<name>Tree()` accessor.

### Standalone parsing without an engine

To analyze template syntax without configuring a runtime or build-time engine, call `HandlebarsParser#analyze` directly (requires the parser module and ANTLR runtime):

```java
var document = new HandlebarsParser().analyze("invoice.hbs", source);
```

## Querying nodes, references, and spans

Import `Node` and `Reference` from `dev.handlebarsjava.ast` to query structural elements, variable references, and source locations:

```java
import dev.handlebarsjava.ast.Node;
import dev.handlebarsjava.ast.Reference;

// Find all block constructs ({{#if}}, {{#each}}, custom blocks, etc.)
var blocks = document.nodes(Node.BlockNode.class).toList();

// Find all unescaped interpolations ({{{...}}} or {{& ...}})
var unescaped = document.nodes(Node.OutputNode.class)
    .filter(output -> !output.escaped())
    .toList();

// Collect positional arguments and hash values in source order
var arguments = document.references().stream()
    .filter(reference -> reference.kind() == Reference.Kind.ARGUMENT
                      || reference.kind() == Reference.Kind.HASH_VALUE)
    .toList();
```

- **Reference ordering:** `document.references()` preserves exact source order, including duplicate references.
- **Source locations (`SourceSpan`):** Every node and reference carries a `SourceSpan` using UTF-16 code unit offsets (inclusive start, exclusive end), 1-based line numbers, and 0-based column numbers. Use the span offsets to slice exact snippets from `document.source()`.

## See also

- [Testing templates]({{< ref "testing" >}}) — Assert AST structure in JUnit 5 tests with `hasDocument(Consumer<TemplateNode>)`
- [Build-time engine]({{< ref "/docs/engines/build-time" >}}) — Configure annotation processor compiler options
- [Runtime engine]({{< ref "/docs/engines/runtime" >}}) — Configure `TemplateCache` and `RuntimeHandlebars` options
- [Template linter]({{< ref "/docs/reference/linter" >}}) — Run static checks built on the parsed AST