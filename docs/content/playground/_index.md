---
title: Playground
description: Try Handlebars.java templates in your browser and compare output with Handlebars.js.
layout: wide
---

Test Handlebars.java templates side by side with Handlebars.js — everything compiles and runs locally in your browser.

{{< playground >}}

## Quick tips

- **First load:** The initial visit takes a few seconds while CheerpJ downloads and boots the Java 21 runtime in your browser (plus a brief pause the first time you compile custom Java helpers). Repeat visits are cached.
- **Java helpers:** Write plain Java methods directly (no class wrapper needed). They are compiled inside a `@Helper.Provider` class, and hash parameters can use `@Helper.Hash`.
- **JavaScript helpers:** Register helpers with `Handlebars.registerHelper(...)`.
- **Partials:** Add named partials under **Partials** and call them with `{{> name}}`.
- **Sharing:** Use **Copy share link** to share all inputs in a compressed URL. Anyone with the link can read them, so don't include secrets. Review shared helpers before rendering; links can become long for large inputs.
- **Reporting issues:** When the current Java and JavaScript outputs differ, use **Report issue on GitHub** to prefill the template issue form with the Java output as actual and the JavaScript output as expected. Review the details before submitting; large inputs may need to be copied manually.
- **Fragments:** Fragment selection applies to Handlebars.java only; Handlebars.js always renders the full template.
- **Template policy:** Choose a [template policy]({{< ref "/docs/guides/template-policy" >}}) beside the template to restrict Java rendering and diagnostics. The policy also applies to partials when used, including nested and dynamic partials; unused partials are not checked. Handlebars.js is unaffected; policies restrict template syntax, not JVM execution.
- **Model templates:** Build-time model templates are not supported here; the playground renders templates with the runtime engine against JSON input.
