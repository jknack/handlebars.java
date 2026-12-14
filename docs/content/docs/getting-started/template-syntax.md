---
title: Template syntax
weight: 3
---

Handlebars.java implements the full **Handlebars.js** language and the **Mustache v1.3** specification, so any existing Handlebars or Mustache template works out of the box.

Because the core syntax follows the upstream standards, you can use the official language guides directly:

- [Handlebars language guide](https://handlebarsjs.com/guide/) — expressions, paths, blocks, helpers, and whitespace control
- [Built-in helpers](https://handlebarsjs.com/guide/builtin-helpers.html) — `if`, `unless`, `each`, `with`, `lookup`, and `log` (see also [Built-in helpers reference]({{< ref "/docs/reference/built-in-helpers" >}}) for extra helpers included in Handlebars.java)
- [Block helpers and hash arguments](https://handlebarsjs.com/guide/block-helpers.html) — custom blocks, block parameters, and named arguments
- [Partials](https://handlebarsjs.com/guide/partials.html) — standard partials, dynamic partials, inline partials, and partial blocks
- [Mustache manual](https://mustache.github.io/mustache.5.html) — logicless tags, sections, inverted sections, and delimiter changes (optionally use [`TemplatePolicy.mustache()`]({{< ref "/docs/guides/template-policy" >}}) to enforce Mustache syntax **only**)

## Handlebars.java extensions

Beyond the standard Handlebars and Mustache syntax, Handlebars.java adds a few JVM-focused features:

- **Model directive (`{{@model ...}}`):** Declare the expected Java type at the top of a template, such as `{{@model com.example.HomeModel}}`. Both engines support it, and the build-time engine uses it to generate statically typed code and catch invalid property bindings at compile time. See [Model templates]({{< ref "/docs/guides/model-templates" >}}).
- **Template policy:** Lock down what templates are allowed to access or execute—useful when rendering untrusted templates. See [Template policy]({{< ref "/docs/guides/template-policy" >}}).
- **Fragments (`{{#fragment "name"}}...{{/fragment}}`):** Mark reusable slices inside a larger template so you can render just that section on its own—ideal for htmx or partial page updates.
- **Helper providers & method calls:** Expose plain Java methods as helpers, including namespaced calls like `{{ $math.sin radians }}`. See [Helper providers]({{< ref "/docs/helpers/providers" >}}).
- **Runtime lambdas:** Pass Mustache-style `Lambda` functions directly inside your data model when using the runtime engine. See [Runtime engine]({{< ref "/docs/engines/runtime" >}}).

## See also

- [Built-in helpers]({{< ref "/docs/reference/built-in-helpers" >}}) — All standard Handlebars and Handlebars.java helpers
- [Custom helpers]({{< ref "/docs/helpers/custom-helpers" >}}) — Write your own inline and block helpers
- [Model templates]({{< ref "/docs/guides/model-templates" >}}) — Use the `{{@model}}` directive for typed templates
- [Template policy]({{< ref "/docs/guides/template-policy" >}}) — Restrict what templates may access or execute
