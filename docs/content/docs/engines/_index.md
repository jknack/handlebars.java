---
title: Engines
weight: 3
---

Both engines share the same Handlebars template syntax, helpers, and rendering API. They only differ in **when** templates are compiled and **how** the engine is configured and booted.

{{< cards >}}
{{< card link="build-time" icon="cube" title="Build-time engine" subtitle="Compile templates to Java code via annotation processing" >}}
{{< card link="runtime" icon="refresh" title="Runtime engine" subtitle="Load, cache, and evaluate templates dynamically on the fly" >}}
{{< /cards >}}