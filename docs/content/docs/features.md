---
title: What's new in 5.0
weight: 1
---

Handlebars.java 5.0 combines a zero-dependency Java 21+ core with build-time template compilation, type-safe model bindings, and built-in static analysis.

## Build-time compilation (`handlebars-processor`)

Compile `.hbs` templates into plain Java classes at build time via `javac` annotation processing—eliminating runtime parsing, reflection overhead, and missing-property surprises when paired with `STRICT` mode.

→ [Build-time engine]({{< ref "/docs/engines/build-time" >}})

## Type-safe `@ModelTemplate` bindings

Annotate Java records or classes with `@ModelTemplate` to bind templates directly to strongly typed models with compile-time path validation.

→ [Model templates]({{< ref "/docs/guides/model-templates" >}})

## Fragment rendering and flexible output targets

Render named `{{#fragment "name"}}` blocks independently (ideal for HTMX, Turbo, or partial page updates) and write directly to `String`, UTF-8 `byte[]`, `OutputStream`, `Writer`, `WritableByteChannel`, or `ByteBuffer` using pooled buffers.

→ [Fragment rendering]({{< ref "/docs/guides/fragments" >}}) · [Rendering & output APIs]({{< ref "/docs/guides/rendering" >}})

## Exact whitespace preservation

Template whitespace, indentation, and line breaks are preserved verbatim by default—eliminating long-standing 4.x formatting surprises from implicit whitespace stripping—while following standard Handlebars.js and Mustache standalone-line rules, explicit `{{~...~}}` tilde whitespace control, and [`IGNORE_STAND_ALONE`]({{< ref "/docs/reference/processor-options#compiler-options" >}}).

→ [Template syntax]({{< ref "/docs/getting-started/template-syntax" >}})

## Current-scope property resolution

Unqualified paths resolve strictly against the current context frame rather than walking up parent context frames as 4.x and Mustache did—matching standard Handlebars.js semantics and preventing accidental parent-scope lookups. Use explicit `../` parent paths (such as `{{../company}}`), or enable [`COMPAT_MODE`]({{< ref "/docs/reference/processor-options#compiler-options" >}}) to restore recursive parent-frame lookup.

→ [Processor options]({{< ref "/docs/reference/processor-options#compiler-options" >}})

## Security policies (`TemplatePolicy`)

Lock down untrusted or user-authored templates with allowlists for helpers, partials, and language constructs (`SECTIONS`, `SUBEXPRESSIONS`, `UNESCAPED_OUTPUT`, `MODEL_METHODS`, and more), enforced at parse time.

→ [Template policy]({{< ref "/docs/guides/template-policy" >}})

## AST inspection (`handlebars-ast`)

Retain the parsed `TemplateNode` tree with `CompilerOption.GENERATE_AST` to inspect variables, helpers, partials, and block structures programmatically.

→ [Template analysis]({{< ref "/docs/guides/template-analysis" >}})

## Static linter (`handlebars-lint`)

Catch syntax errors, policy violations, unknown helpers, duplicate inline partials, and unused block parameters in CI or during builds via the Java API, Maven plugin, or Gradle plugin.

→ [Template linter]({{< ref "/docs/reference/linter" >}})

## Zero-dependency modular architecture

Core `handlebars-api` has zero transitive dependencies, while optional modules (`handlebars-jackson3`, `handlebars-spring`, `handlebars-junit5`, `handlebars-precompile`) keep external libraries `provided`/`optional` so your application controls its own dependency versions.

→ [Migration from 4.x]({{< ref "/docs/getting-started/migration" >}})

## See also

- [Getting Started]({{< ref "/docs/getting-started" >}}) — Install dependencies and render your first template
- [Choose an engine]({{< ref "/docs/getting-started/choose-an-engine" >}}) — Compare the build-time and runtime engines
- [Migration from 4.x]({{< ref "/docs/getting-started/migration" >}}) — Upgrade coordinates, APIs, and build setup
- [Handlebars API]({{< ref "/docs/reference/handlebars-api" >}}) — Full API reference