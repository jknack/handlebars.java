---
title: Choose an engine
weight: 2
---

Handlebars.java gives you two ways to run your templates: a **build-time compiler** and a **runtime interpreter**. Both require **Java 21 or newer**, support the exact same template syntax, helpers, and `{{@model }}` directive, and use the same `Handlebars` rendering API—they only differ in *when* templates are compiled and *how* the engine is configured.

| | Build-time (`handlebars-processor`) | Runtime (`handlebars-runtime`) |
|---|---|---|
| **Best for** | Production web apps, APIs, GraalVM native images, and Android | Dynamic or user-supplied templates, CMS content, and quick prototyping |
| **When templates compile** | During `javac` compilation | On first lookup (or when parsing inline strings) |
| **Runtime dependencies** | `handlebars-api` only (zero parser or ANTLR overhead) | `handlebars-runtime` (includes `handlebars-parser` and ANTLR) |
| **Key advantages** | Statically typed codegen and compile-time `@model` checks | Dynamic loaders, inline templates, hot reload, and runtime `Lambda`s |

## Under the hood: why both produce identical output

You don't have to worry about subtle behavioral differences between the two engines. Both share the same front end (`handlebars-parser`) and follow the exact same pipeline up until execution:

1. **Parse:** Your template is parsed into a syntax tree (`TemplateNode`) and validated. Syntax errors, invalid blocks, and [template policy]({{< ref "/docs/guides/template-policy" >}}) violations are caught here with the exact template name, line, and column. (You can also keep this tree for [template analysis]({{< ref "/docs/guides/template-analysis" >}}).)
2. **Lower to opcodes:** The syntax tree is flattened into a sequence of backend-independent instructions (`TemplateOpCode`)—such as text chunks, variable outputs, helper calls, and blocks—and optimized (for example, merging adjacent static text).
3. **Execute:** This is the only step where the two engines diverge:
   - **Build-time** translates those opcodes into Java source files that `javac` compiles right alongside your application code.
   - **Runtime** turns those opcodes into an immutable in-memory execution plan once per template and interprets it on each render.

Because both backends execute the exact same validated opcodes, they render the exact same output.

## When to choose Build-time

Pick the build-time engine when your templates live inside your codebase and you want maximum performance and compile-time safety:

- **Static typing and compile-time checks:** While both engines support the `{{@model }}` directive, the build-time engine uses that type information to generate statically typed code and—when paired with the `STRICT` compiler option—catch typos or missing properties during compilation instead of at runtime.
- **Tiny runtime footprint:** Your deployed application only needs `handlebars-api`—no parser, ANTLR runtime, or dynamic code generation at startup.
- **Native-image friendly:** Because templates are plain compiled Java classes, they work out of the box with GraalVM native images and Android with zero template reflection.

Read the [Build-time engine]({{< ref "/docs/engines/build-time" >}}) guide to set it up.

## When to choose Runtime

Pick the runtime engine when templates aren't fixed at build time or you want a faster edit-refresh loop:

- **Load templates from anywhere:** Read `.hbs` files from the classpath, the filesystem, a database, or custom loaders, or parse ad-hoc template strings in memory.
- **Instant feedback in development:** Edit `.hbs` files on disk and reload them without recompiling your Java project.
- **Runtime lambdas:** Pass dynamic `Lambda` functions directly inside your data model.
- **No annotation processor setup:** Just add a single dependency and build a `RuntimeHandlebars` instance.

Read the [Runtime engine]({{< ref "/docs/engines/runtime" >}}) guide to set it up.

## Why not both?

You don't have to lock yourself into a single choice. You can register a build-time `TemplateRegistry` on a `RuntimeHandlebars` instance via `withRegistry(...)`. Handlebars checks your precompiled templates first and seamlessly falls back to your runtime loaders for everything else—handy when your core UI is precompiled, but user-customizable email or notification templates are loaded dynamically.

## Next steps

- [Build-time engine]({{< ref "/docs/engines/build-time" >}}) — Compile templates to Java code via annotation processing
- [Runtime engine]({{< ref "/docs/engines/runtime" >}}) — Load, cache, and evaluate templates dynamically
